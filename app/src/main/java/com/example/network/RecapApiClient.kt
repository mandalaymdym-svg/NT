package com.example.network

import com.example.audio.InvalidVoiceInputException
import com.example.audio.VoiceProviderUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.NaraVoicePreset
import com.example.model.PosterConcept
import com.example.model.TranscriptSegment
import com.example.model.VoiceGender
import com.example.model.WordTimestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs

class RecapApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        })
        .connectionPool(ConnectionPool(8, 2, TimeUnit.MINUTES))
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
) : VoiceSynthesizerGateway {

    private val lastHealthyNaraSpace = AtomicReference<String?>(null)
    private val naraSpaceCooldownUntilMs = ConcurrentHashMap<String, Long>()
    private val lastWorkingGeminiModel = ConcurrentHashMap<String, String>()
    private val lastWorkingGroqModel = ConcurrentHashMap<String, String>()
    private val proxyBaseUrl = AtomicReference(com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL)

    fun setProxyBaseUrl(rawUrl: String) {
        val normalized = rawUrl.trim()
        if (normalized.isEmpty()) {
            proxyBaseUrl.set("")
            return
        }
        val valid = runCatching { normalizeProxyBaseUrl(normalized) }.getOrDefault("")
        proxyBaseUrl.set(valid)
    }

    fun currentProxyBaseUrl(): String = proxyBaseUrl.get()

    companion object {
        const val NARA_PRIMARY_SPACE_URL = "https://ethanaung1-nara-tts.hf.space"
        const val NARA_MIRROR_SPACE_URL = "https://hugging-apps-nara-mini-v1-tts.hf.space"
        private const val NARA_SPACE_COOLDOWN_MS = 60_000L
        private const val TRANSLATION_CHUNK_SIZE = 18
        private const val TRANSLATION_MAX_CONCURRENCY = 2
        private const val GROQ_TRANSLATION_CONCURRENCY = 1
        private const val GROQ_CHUNK_PACING_MS = 450L
        private const val MAX_RETRY_AFTER_WAIT_MS = 6_000L

        val DEFAULT_GEMINI_MODELS = listOf(
            "gemini-3.8-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.5-flash",
            "gemini-2.5-flash"
        )

        val DEFAULT_GROQ_MODELS = listOf(
            "openai/gpt-oss-120b",
            "openai/gpt-oss-20b",
            "qwen/qwen3-32b",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant"
        )

        private val BLOCKED_LOCAL_HOSTS = setOf("localhost", "127.0.0.1", "0.0.0.0", "::1", "10.0.2.2")

        internal fun containsMyanmarScript(text: String): Boolean {
            return text.any { ch ->
                ch in '\u1000'..'\u109F' || ch in '\uAA60'..'\uAA7F' || ch in '\uA9E0'..'\uA9FF'
            }
        }

        internal fun needsBurmeseTranslation(originalText: String): Boolean {
            return originalText.any { ch -> ch.isLetter() } && !containsMyanmarScript(originalText)
        }

        internal fun findUntranslatedSegments(
            originalSegments: List<TranscriptSegment>,
            translatedSegments: List<TranscriptSegment>
        ): List<TranscriptSegment> {
            val byIndex = translatedSegments.associateBy { it.index }
            return originalSegments.filter { orig ->
                if (!needsBurmeseTranslation(orig.originalText)) return@filter false
                val translated = byIndex[orig.index]?.burmeseText.orEmpty().trim()
                translated.isEmpty() || !containsMyanmarScript(translated)
            }
        }

        /**
         * Filters out non-text/image/audio/embedding Gemini models and sorts newest Flash models first,
         * preferring stable flash-lite / flash variants ahead of preview/pro models.
         */
        internal fun rankGeminiModels(rawModelIds: List<String>): List<String> {
            val blockedTokens = listOf(
                "embedding", "imagen", "veo", "tts", "live", "audio",
                "robotics", "computer-use", "whisper", "aqa", "learnlm",
                "gemma-", "thinking-exp", "image"
            )
            return rawModelIds
                .map { it.removePrefix("models/").trim() }
                .filter { id ->
                    if (id.isBlank()) return@filter false
                    val lower = id.lowercase(Locale.US)
                    blockedTokens.none { lower.contains(it) }
                }
                .distinct()
                .sortedWith(
                    compareByDescending<String> { id ->
                        val lower = id.lowercase(Locale.US)
                        if (lower.contains("flash")) 1 else 0
                    }.thenByDescending { id ->
                        // Parse major.minor version (e.g. 3.5, 3.0, 2.5, 2.0)
                        val m = Regex("""gemini-(\d+)(?:\.(\d+))?""").find(id.lowercase(Locale.US))
                        val major = m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                        val minor = m?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                        major * 100 + minor
                    }.thenByDescending { id ->
                        val lower = id.lowercase(Locale.US)
                        when {
                            lower.endsWith("flash-lite") -> 4
                            lower.endsWith("flash") -> 3
                            lower.contains("flash-lite") -> 2
                            lower.contains("flash") -> 1
                            else -> 0
                        }
                    }.thenBy { id ->
                        val lower = id.lowercase(Locale.US)
                        if (lower.contains("preview") || lower.contains("exp")) 1 else 0
                    }
                )
        }

        private fun hashKeyScope(apiKey: String): String {
            return runCatching {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(apiKey.trim().toByteArray(Charsets.UTF_8))
                digest.take(8).joinToString("") { "%02x".format(it) }
            }.getOrDefault("default")
        }

        private val RELAY_ORIGIN_MAP = listOf(
            "https://generativelanguage.googleapis.com/" to "/gemini/",
            "https://api.groq.com/" to "/groq/",
            "https://api.assemblyai.com/" to "/assemblyai/"
        )

        private fun isPrivateOrLoopbackHost(rawHost: String): Boolean {
            val host = rawHost.lowercase(Locale.US).trim('[', ']')
            if (host.isBlank() || host in BLOCKED_LOCAL_HOSTS || host.endsWith(".local")) return true
            val ipv4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(host)
            if (ipv4 != null) {
                val a = ipv4.groupValues[1].toIntOrNull() ?: return true
                val b = ipv4.groupValues[2].toIntOrNull() ?: return true
                if (a == 0 || a == 10 || a == 127) return true
                if (a == 169 && b == 254) return true
                if (a == 192 && b == 168) return true
                if (a == 172 && b in 16..31) return true
            }
            return false
        }

        fun normalizeProxyBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            require(trimmed.startsWith("https://", ignoreCase = true)) {
                "Cloudflare Worker URL သည် https:// ဖြင့် စတင်ရပါမည်။"
            }
            val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
                ?: throw IllegalArgumentException("Cloudflare Worker URL ပုံစံ မမှန်ကန်ပါ။")
            require(parsed.userInfo.isNullOrEmpty() && parsed.query.isNullOrEmpty() && parsed.fragment.isNullOrEmpty()) {
                "Cloudflare Worker URL တွင် query သို့မဟုတ် credentials မပါဝင်ရပါ။"
            }
            val host = parsed.host?.lowercase(Locale.US).orEmpty()
            require(!isPrivateOrLoopbackHost(host)) {
                "Localhost သို့မဟုတ် Private Network URL ကို ခွင့်မပြုပါ။"
            }
            return trimmed
        }

        internal fun rewriteUrlWithProxy(directUrl: String, proxyBase: String): String {
            val cleanDirect = validateHttpsUrl(directUrl)
            val cleanProxy = proxyBase.trim().trimEnd('/')
            if (cleanProxy.isEmpty()) return cleanDirect
            val validProxy = normalizeProxyBaseUrl(cleanProxy)
            for ((origin, routePrefix) in RELAY_ORIGIN_MAP) {
                if (cleanDirect.startsWith(origin, ignoreCase = true)) {
                    return validProxy + routePrefix + cleanDirect.substring(origin.length)
                }
            }
            return cleanDirect
        }

        fun validateHttpsUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().trimEnd('/')
            require(trimmed.startsWith("https://", ignoreCase = true)) {
                "လုံခြုံမှုအတွက် HTTPS Endpoint ကိုသာ အသုံးပြုခွင့်ရှိပါသည်။"
            }
            val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
            val host = parsed?.host?.lowercase(Locale.US).orEmpty()
            require(!isPrivateOrLoopbackHost(host)) {
                "Localhost သို့မဟုတ် မမှန်ကန်သော Server URL ကို ခွင့်မပြုပါ။"
            }
            return trimmed
        }

        fun redactSecrets(message: String?, vararg rawKeys: String): String {
            var clean = message.orEmpty()
            if (clean.isBlank()) return ""
            for (k in rawKeys) {
                val trimmed = k.trim()
                if (trimmed.length >= 4) {
                    clean = clean.replace(trimmed, "[REDACTED]")
                }
            }
            clean = clean
                .replace(Regex("""Bearer\s+[A-Za-z0-9._\-]+""", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
                .replace(Regex("""gsk_[A-Za-z0-9_\-]{8,}"""), "[REDACTED]")
                .replace(Regex("""hf_[A-Za-z0-9_\-]{8,}"""), "[REDACTED]")
                .replace(Regex("""AIza[A-Za-z0-9_\-]{12,}"""), "[REDACTED]")
            return clean
        }

        private val EVERYDAY_SPOKEN_BURMESE_SYSTEM_PROMPT = """
            You are a native Burmese movie dubbing translator (မြန်မာ အသံသရုပ်ဆောင် စကားပြော ဘာသာပြန်သူ).
            Translate every movie dialogue line ONLY into authentic everyday spoken Myanmar Unicode (မြန်မာလူမျိုးတွေ နေ့စဉ်တကယ်ပြောနေကျ စကားပြောပုံစံ).
            Strict rules:
            - NEVER use literary, formal, news-anchor, or textbook Burmese words:
              NO သည်, ၏, ၌, တွင်, ဖြင့်, အား, မည်သို့, ဖြစ်သနည်း, ကျွန်ုပ်, သင်, သို့သော်, အလွန်, များစွာ, မဟုတ်ပါလား, မပြုလုပ်ပါနှင့်.
            - ALWAYS convert them to real daily spoken Burmese:
              * သည် → တယ် / ၏ → ရဲ့ / ၌, တွင် → မှာ / ဖြင့် → နဲ့ / အား → ကို
              * ကျွန်ုပ် → ငါ / ကျွန်တော် / ကျွန်မ (match character tone & relationship)
              * သင် → မင်း / နင် / ရှင် / ခင်ဗျား / အစ်ကို / အစ်မ / ဆရာ
              * မည်သို့ဖြစ်သနည်း → ဘာဖြစ်တာလဲ / မည်သို့ → ဘယ်လို
              * သို့သော် → ဒါပေမဲ့ / အလွန် → အရမ်း / များစွာ → အများကြီး
              * သင့်အား ချစ်ပါသည် → မင်းကို ချစ်တယ် / မဟုတ်ပါလား → မဟုတ်ဘူးလား
              * မပြုလုပ်ပါနှင့် → မလုပ်ပါနဲ့ / မသွားပါနှင့် → မသွားနဲ့ / ဘယ်မှာလဲ? → ဘယ်မှာလဲ
            - Avoid stiff word-for-word English translationese; rewrite naturally the way Burmese people actually react and talk in real life.
            - TRANSLATION ACCURACY RULES (CRITICAL):
              * Read the full sentence and surrounding dialogue context before translating so subjects, pronouns (he/she/they/we/you/I), and meanings are 100% accurate.
              * NEVER flip or drop negations (not, don't, never, can't, won't, no) — double-check every negative sentence.
              * Preserve numbers, names, relationships, questions vs statements, and key actions exactly without guessing or inventing words.
              * For idioms, slang, or sarcasm, translate the TRUE intended meaning into natural everyday Burmese (never literal gibberish).
              * Keep character emotion (anger, sadness, fear, humor, affection) faithful to the original line.
            - Use natural spoken endings (တယ်၊ ဘူး၊ ပြီ၊ မယ်၊ ပါ၊ နော်၊ လေ၊ ပေါ့၊ လား၊ လဲ၊ ကွာ၊ ဗျာ၊ ရှင့်) ONLY when they fit the character naturally.
            - MANDATORY: Translate EVERY single segment into Myanmar Unicode script. NEVER leave English/foreign dialogue untranslated.
            - Quick style examples:
              * "Where are you going?" -> "ဘယ်သွားမလို့လဲ?"
              * "Don't leave me alone!" -> "ငါ့ကို တစ်ယောက်တည်း ထားမသွားပါနဲ့!"
              * "I didn't know he lied to us." -> "သူ ငါတို့ကို လိမ်ခဲ့မှန်း ငါမသိခဲ့ဘူး။"
            - NEVER invent narration, speaker names, Speaker A/B labels, headings, markdown, or explanations.
            - Output valid JSON with pure Myanmar Unicode spoken dialogue ONLY.
        """.trimIndent()

        private fun isRegionBlockedMessage(detail: String): Boolean {
            val lower = detail.lowercase(Locale.US)
            return lower.contains("location is not supported") ||
                lower.contains("not available in your country") ||
                lower.contains("country, region, or territory") ||
                lower.contains("access denied") && lower.contains("region") ||
                lower.contains("geo") && lower.contains("restrict")
        }

        private fun parseRetryAfterMs(headerValue: String?): Long? {
            val trimmed = headerValue?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            val asSeconds = trimmed.toDoubleOrNull()
            if (asSeconds != null && asSeconds > 0.0) {
                return (asSeconds * 1000.0).toLong().coerceIn(500L, MAX_RETRY_AFTER_WAIT_MS)
            }
            return null
        }

        private fun formatHttpProviderError(providerName: String, code: Int, detail: String, keyUsed: String): String {
            val safeDetail = redactSecrets(detail, keyUsed).take(160)
            if (isRegionBlockedMessage(safeDetail)) {
                return "$providerName ($code): လက်ရှိ Network/ဒေသမှ ချိတ်ဆက်ခွင့် ကန့်သတ်ထားပါသည်။ ခဏစောင့်ပြီး ပြန်စမ်းပါ။"
            }
            return when (code) {
                401, 403 -> "$providerName ($code): မိမိ၏ API Key မမှန်ကန်ပါ သို့မဟုတ် ခွင့်ပြုချက် မရှိပါ။"
                429 -> "$providerName (429): မိမိ၏ API Quota / Rate Limit ပြည့်သွားပါသည်။ ခဏစောင့်ပြီး ပြန်စမ်းပါ သို့မဟုတ် Settings တွင် အခြား Key/Engine ပြောင်းပါ။"
                else -> "$providerName ($code): $safeDetail"
            }
        }
    }

    private class ProviderHttpException(
        val code: Int,
        message: String,
        val retryAfterMs: Long? = null
    ) : IllegalStateException(message)

    private fun resolveApiUrl(directUrl: String): String {
        return rewriteUrlWithProxy(directUrl, proxyBaseUrl.get())
    }

    suspend fun testProxyConnection(rawProxyUrl: String): String = withContext(Dispatchers.IO) {
        val cleanProxy = normalizeProxyBaseUrl(rawProxyUrl)
        val req = Request.Builder()
            .url("$cleanProxy/health")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Cloudflare Worker (${resp.code}): ချိတ်ဆက်၍ မရပါ။")
                }
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (json?.optBoolean("ok", false) != true) {
                    throw IllegalStateException("Cloudflare Worker URL မမှန်ကန်ပါ (health check မအောင်မြင်ပါ)။")
                }
                "Ready"
            }
        } catch (e: Exception) {
            throw IllegalStateException(e.message?.takeIf { it.isNotBlank() } ?: "Cloudflare Worker ချိတ်ဆက်မှု မအောင်မြင်ပါ။", e)
        }
    }

    // -------------------------------------------------------------------------
    // 1. Provider Connection Checks (AssemblyAI + Groq + Nara Mini v1)
    // -------------------------------------------------------------------------
    suspend fun testGroqConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("Groq ကိုယ်ပိုင် API Key ထည့်သွင်းထားခြင်း မရှိပါ။")
        val url = resolveApiUrl("https://api.groq.com/openai/v1/models")
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $key")
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpProviderError("Groq", resp.code, extractErrorMsg(raw, key), key))
                }
                "ချိတ်ဆက်ပြီး • အသင့်ဖြစ်ပါပြီ"
            }
        } catch (e: Exception) {
            throw IllegalStateException(redactSecrets(e.message, key).ifBlank { "Groq ချိတ်ဆက်မှု မအောင်မြင်ပါ။" }, e)
        }
    }

    suspend fun testGeminiConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("Gemini ကိုယ်ပိုင် API Key ထည့်သွင်းထားခြင်း မရှိပါ။")
        val url = resolveApiUrl("https://generativelanguage.googleapis.com/v1beta/models")
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", key)
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpProviderError("Gemini", resp.code, extractErrorMsg(raw, key), key))
                }
                "ချိတ်ဆက်ပြီး • အသင့်ဖြစ်ပါပြီ"
            }
        } catch (e: Exception) {
            throw IllegalStateException(redactSecrets(e.message, key).ifBlank { "Gemini ချိတ်ဆက်မှု မအောင်မြင်ပါ။" }, e)
        }
    }

    suspend fun testAssemblyAiConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("AssemblyAI ကိုယ်ပိုင် API Key ထည့်သွင်းထားခြင်း မရှိပါ။")
        val url = resolveApiUrl("https://api.assemblyai.com/v2/transcript?limit=1")
        val req = Request.Builder()
            .url(url)
            .header("Authorization", key)
            .get()
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpProviderError("AssemblyAI", resp.code, extractErrorMsg(raw, key), key))
                }
                "ချိတ်ဆက်ပြီး • အသင့်ဖြစ်ပါပြီ"
            }
        } catch (e: Exception) {
            throw IllegalStateException(redactSecrets(e.message, key).ifBlank { "AssemblyAI ချိတ်ဆက်မှု မအောင်မြင်ပါ။" }, e)
        }
    }

    suspend fun testNaraMiniConnection(
        huggingFaceToken: String = "",
        baseUrlOverride: String = ""
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = validateHttpsUrl(baseUrlOverride.trim().ifBlank { NARA_PRIMARY_SPACE_URL })
        val reqBuilder = Request.Builder()
            .url("$baseUrl/gradio_api/info")
            .get()
        if (huggingFaceToken.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${huggingFaceToken.trim()}")
        }
        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful || !raw.contains("generate")) {
                    throw IllegalStateException("မြန်မာအသံ စနစ် ယာယီမရနိုင်ပါ။")
                }
                "ချိတ်ဆက်ပြီး • အသင့်ဖြစ်ပါပြီ"
            }
        } catch (e: Exception) {
            throw IllegalStateException(
                redactSecrets(e.message, huggingFaceToken).ifBlank { "မြန်မာအသံ စနစ် ချိတ်ဆက်၍ မရပါ။" },
                e
            )
        }
    }

    // -------------------------------------------------------------------------
    // 2. Speech-to-Text: AssemblyAI (Speaker IDs + Utterances + Word Timestamps)
    // -------------------------------------------------------------------------
    suspend fun transcribeWithAssemblyAi(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            throw IllegalStateException("AssemblyAI ကိုယ်ပိုင် API Key မထည့်ရသေးပါ။ Settings တွင် ထည့်သွင်းပါ။")
        }

        onStatus("AssemblyAI သို့ အသံဖိုင် (${audioFile.length() / 1024} KB) ပေးပို့နေသည်...")
        val uploadReq = Request.Builder()
            .url(resolveApiUrl("https://api.assemblyai.com/v2/upload"))
            .header("Authorization", key)
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val uploadUrl = client.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(formatHttpProviderError("AssemblyAI Upload", resp.code, extractErrorMsg(raw, key), key))
            }
            JSONObject(raw).getString("upload_url")
        }

        onStatus("စကားပြောချိန်နှင့် Speaker များ စတင်ဖတ်ရှုနေသည်...")
        val createPayload = JSONObject().apply {
            put("audio_url", uploadUrl)
            put("speaker_labels", true)
            put("language_detection", true)
        }
        val createReq = Request.Builder()
            .url(resolveApiUrl("https://api.assemblyai.com/v2/transcript"))
            .header("Authorization", key)
            .post(createPayload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val transcriptId = client.newCall(createReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(formatHttpProviderError("AssemblyAI Transcript", resp.code, extractErrorMsg(raw, key), key))
            }
            JSONObject(raw).getString("id")
        }

        var completedJson: JSONObject? = null
        for (attempt in 0 until 120) {
            delay(if (attempt < 5) 1200L else 2000L)
            val pollReq = Request.Builder()
                .url(resolveApiUrl("https://api.assemblyai.com/v2/transcript/$transcriptId"))
                .header("Authorization", key)
                .get()
                .build()
            val statusObj = client.newCall(pollReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException(formatHttpProviderError("AssemblyAI Poll", resp.code, extractErrorMsg(raw, key), key))
                }
                JSONObject(raw)
            }
            val status = statusObj.optString("status")
            onStatus("AssemblyAI အခြေအနေ - $status (${attempt + 1})...")
            when (status) {
                "completed" -> {
                    completedJson = statusObj
                    break
                }
                "error" -> {
                    throw IllegalStateException("AssemblyAI ဖတ်ရှုမှု အမှား - ${statusObj.optString("error")}")
                }
            }
        }
        val completed = completedJson ?: throw IllegalStateException("AssemblyAI စောင့်ဆိုင်းချိန် ကျော်လွန်သွားပါသည်။")

        parseAssemblyAiTranscript(completed, transcriptId, key, onStatus)
    }

    // -------------------------------------------------------------------------
    // 2B. STT Backup 1: Groq Whisper (whisper-large-v3-turbo)
    // -------------------------------------------------------------------------
    suspend fun transcribeWithGroqWhisper(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalStateException("Groq API Key မထည့်ရသေးပါ။")
        onStatus("Groq Whisper (Backup) ဖြင့် အသံမှ စာသားပြောင်းနေသည်...")

        val body = okhttp3.MultipartBody.Builder()
            .setType(okhttp3.MultipartBody.FORM)
            .addFormDataPart(
                "file",
                audioFile.name.ifBlank { "audio.wav" },
                audioFile.asRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart("response_format", "verbose_json")
            .addFormDataPart("timestamp_granularities[]", "segment")
            .build()

        val req = Request.Builder()
            .url(resolveApiUrl("https://api.groq.com/openai/v1/audio/transcriptions"))
            .header("Authorization", "Bearer $key")
            .post(body)
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(formatHttpProviderError("Groq STT", resp.code, extractErrorMsg(raw, key), key))
            }
            val json = JSONObject(raw)
            val arr = json.optJSONArray("segments")
            val result = mutableListOf<TranscriptSegment>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val seg = arr.optJSONObject(i) ?: continue
                    val text = seg.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val startMs = (seg.optDouble("start", 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                    val endMs = (seg.optDouble("end", (startMs + 1500L) / 1000.0) * 1000.0).toLong()
                    result.add(
                        TranscriptSegment(
                            index = result.size,
                            startMs = startMs,
                            endMs = maxOf(endMs, startMs + 400L),
                            originalText = text
                        )
                    )
                }
            }
            if (result.isEmpty()) {
                val fullText = json.optString("text", "").trim()
                if (fullText.isNotEmpty()) {
                    result.add(TranscriptSegment(0, 0L, 4000L, fullText))
                }
            }
            result
        }
    }

    // -------------------------------------------------------------------------
    // 2C. STT Backup 2: Gemini Audio Transcription (Inline Audio)
    // -------------------------------------------------------------------------
    suspend fun transcribeWithGeminiAudio(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalStateException("Gemini API Key မထည့်ရသေးပါ။")
        if (audioFile.length() > 16L * 1024L * 1024L) {
            throw IllegalStateException("အသံဖိုင် အရမ်းကြီးနေသောကြောင့် Gemini Audio Backup မသုံးနိုင်ပါ။ AssemblyAI သို့မဟုတ် Groq Key ထည့်ပါ။")
        }
        onStatus("Gemini Audio (Backup) ဖြင့် စကားပြောဖတ်ရှုနေသည်...")
        val base64Audio = android.util.Base64.encodeToString(audioFile.readBytes(), android.util.Base64.NO_WRAP)
        val instruction = """
            Transcribe all spoken movie dialogue in this audio with accurate millisecond timestamps.
            Identify distinct speakers as "A", "B", "C", etc. if audible.
            Skip silence, background music, and sound effects.
            Return strictly valid JSON ONLY:
            { "segments": [ { "start_ms": 0, "end_ms": 2500, "speaker": "A", "text": "..." } ] }
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", instruction))
                    put(JSONObject().put("inlineData", JSONObject().apply {
                        put("mimeType", "audio/wav")
                        put("data", base64Audio)
                    }))
                })
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
            })
        }

        val keyHash = hashKeyScope(key)
        val queue = ArrayDeque<String>()
        lastWorkingGeminiModel[keyHash]?.let { queue.addLast(it) }
        DEFAULT_GEMINI_MODELS.forEach { if (!queue.contains(it)) queue.addLast(it) }

        var lastError: Exception? = null
        var discoveredAccountModels = false
        val triedModels = mutableSetOf<String>()
        var rawText = ""
        while (queue.isNotEmpty()) {
            val modelId = queue.removeFirst().removePrefix("models/").trim()
            if (!triedModels.add(modelId)) continue

            val req = Request.Builder()
                .url(resolveApiUrl("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"))
                .header("x-goog-api-key", key)
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val attempt = runCatching {
                client.newCall(req).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException(formatHttpProviderError("Gemini STT", resp.code, extractErrorMsg(raw, key), key))
                    }
                    val parts = JSONObject(raw).optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                    buildString {
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
                            }
                        }
                    }.trim()
                }
            }
            if (attempt.isSuccess && attempt.getOrThrow().isNotBlank()) {
                lastWorkingGeminiModel[keyHash] = modelId
                rawText = attempt.getOrThrow()
                break
            } else {
                val err = attempt.exceptionOrNull() as? Exception
                lastError = err
                val msg = err?.message.orEmpty()
                if (msg.contains("(401)") || msg.contains("(403)") || msg.contains("API key not valid", ignoreCase = true)) {
                    throw err!!
                }
                if (!discoveredAccountModels && (msg.contains("(404)") || msg.contains("no longer available", ignoreCase = true) || msg.contains("not found", ignoreCase = true) || msg.contains("(429)"))) {
                    discoveredAccountModels = true
                    fetchAvailableGeminiFlashModels(key).forEach { avail ->
                        if (!triedModels.contains(avail) && !queue.contains(avail)) queue.addLast(avail)
                    }
                }
            }
        }
        if (rawText.isBlank()) throw lastError ?: IllegalStateException("Gemini Audio မှ စာသား မရရှိပါ။")

        val json = JSONObject(extractJsonObjectText(rawText))
        val arr = json.optJSONArray("segments") ?: JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "").trim()
                if (text.isEmpty()) continue
                val startMs = obj.optLong("start_ms", 0L).coerceAtLeast(0L)
                val endMs = obj.optLong("end_ms", startMs + 1500L)
                val speaker = obj.optString("speaker", "").trim().takeIf { it.isNotBlank() }
                add(
                    TranscriptSegment(
                        index = size,
                        startMs = startMs,
                        endMs = maxOf(endMs, startMs + 400L),
                        originalText = text,
                        speakerLabel = speaker
                    )
                )
            }
        }
    }

    internal fun parseAssemblyAiTranscript(
        completed: JSONObject,
        transcriptId: String,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> {
        val segments = mutableListOf<TranscriptSegment>()
        val topLevelWords = parseWordArray(completed.optJSONArray("words"))
        val utterances = completed.optJSONArray("utterances")

        if (utterances != null && utterances.length() > 0) {
            for (i in 0 until utterances.length()) {
                val u = utterances.getJSONObject(i)
                val text = u.optString("text", "").trim()
                if (text.isEmpty()) continue
                val startMs = u.optLong("start", 0L).coerceAtLeast(0L)
                val endMs = u.optLong("end", startMs + 1500L)
                val speaker = u.optString("speaker", "").takeIf { it.isNotBlank() }

                val utteranceWordsArr = u.optJSONArray("words")
                val uWords = if (utteranceWordsArr != null && utteranceWordsArr.length() > 0) {
                    parseWordArray(utteranceWordsArr, defaultSpeaker = speaker)
                } else {
                    topLevelWords.filter { it.startMs >= startMs - 40L && it.endMs <= endMs + 40L }
                }

                if (endMs - startMs > 6500L && uWords.size > 4) {
                    splitWordsIntoTimedSegments(uWords, speaker, segments)
                } else {
                    segments.add(
                        TranscriptSegment(
                            index = segments.size,
                            startMs = startMs,
                            endMs = maxOf(endMs, startMs + 400L),
                            originalText = text,
                            speakerLabel = speaker,
                            words = uWords
                        )
                    )
                }
            }
        }

        if (segments.isEmpty() && transcriptId.isNotBlank() && apiKey.isNotBlank()) {
            onStatus("စာကြောင်းအချိန်မှတ်တမ်းများ ရယူနေသည်...")
            val sentencesReq = Request.Builder()
                .url(resolveApiUrl("https://api.assemblyai.com/v2/transcript/$transcriptId/sentences"))
                .header("Authorization", apiKey)
                .get()
                .build()
            runCatching {
                client.newCall(sentencesReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("sentences") ?: JSONArray()
                        for (i in 0 until arr.length()) {
                            val s = arr.getJSONObject(i)
                            val text = s.optString("text", "").trim()
                            if (text.isNotEmpty()) {
                                val start = s.optLong("start", 0L).coerceAtLeast(0L)
                                val end = s.optLong("end", start + 1500L)
                                val speaker = s.optString("speaker", "").takeIf { it.isNotBlank() }
                                val sWords = parseWordArray(s.optJSONArray("words"), defaultSpeaker = speaker)
                                    .ifEmpty { topLevelWords.filter { it.startMs >= start - 40L && it.endMs <= end + 40L } }
                                segments.add(
                                    TranscriptSegment(
                                        index = segments.size,
                                        startMs = start,
                                        endMs = maxOf(end, start + 400L),
                                        originalText = text,
                                        speakerLabel = speaker,
                                        words = sWords
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (segments.isEmpty()) {
            if (topLevelWords.isNotEmpty()) {
                splitWordsIntoTimedSegments(topLevelWords, null, segments)
            } else {
                val text = completed.optString("text", "").trim()
                if (text.isNotEmpty()) {
                    segments.add(TranscriptSegment(0, 0L, 4000L, text))
                }
            }
        }
        return segments
    }

    private fun parseWordArray(arr: JSONArray?, defaultSpeaker: String? = null): List<WordTimestamp> {
        if (arr == null || arr.length() == 0) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val w = arr.getJSONObject(i)
                val text = w.optString("text", "").trim()
                if (text.isEmpty()) continue
                val wStart = w.optLong("start", 0L).coerceAtLeast(0L)
                val wEnd = w.optLong("end", wStart + 250L).coerceAtLeast(wStart)
                val spk = w.optString("speaker", "").takeIf { it.isNotBlank() } ?: defaultSpeaker
                add(WordTimestamp(text = text, startMs = wStart, endMs = wEnd, speakerLabel = spk))
            }
        }
    }

    private fun splitWordsIntoTimedSegments(
        words: List<WordTimestamp>,
        speaker: String?,
        outSegments: MutableList<TranscriptSegment>
    ) {
        if (words.isEmpty()) return
        var chunkStart = words.first().startMs
        var chunkEnd = chunkStart
        val chunkWords = mutableListOf<WordTimestamp>()
        val sb = StringBuilder()

        for (w in words) {
            val shouldFlush = sb.isNotEmpty() && (
                (w.endMs - chunkStart > 4500L) ||
                    (sb.length > 65) ||
                    (w.startMs - chunkEnd > 900L)
                )
            if (shouldFlush) {
                outSegments.add(
                    TranscriptSegment(
                        index = outSegments.size,
                        startMs = chunkStart,
                        endMs = maxOf(chunkEnd, chunkStart + 400L),
                        originalText = sb.toString().trim(),
                        speakerLabel = speaker ?: chunkWords.firstNotNullOfOrNull { it.speakerLabel },
                        words = chunkWords.toList()
                    )
                )
                sb.clear()
                chunkWords.clear()
                chunkStart = w.startMs
            }
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(w.text)
            chunkWords.add(w)
            chunkEnd = w.endMs
        }
        if (sb.isNotEmpty()) {
            outSegments.add(
                TranscriptSegment(
                    index = outSegments.size,
                    startMs = chunkStart,
                    endMs = maxOf(chunkEnd, chunkStart + 400L),
                    originalText = sb.toString().trim(),
                    speakerLabel = speaker ?: chunkWords.firstNotNullOfOrNull { it.speakerLabel },
                    words = chunkWords.toList()
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 3. Natural Everyday Spoken Myanmar Unicode Localization (Groq ONLY)
    // -------------------------------------------------------------------------
    suspend fun translateDialogueWithGroq(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        translateSegmentsChunked(
            segments = segments,
            durationMs = durationMs,
            tone = tone,
            maxConcurrency = GROQ_TRANSLATION_CONCURRENCY,
            interChunkDelayMs = GROQ_CHUNK_PACING_MS
        ) { prompt ->
            executeGroqWithModelFallback(
                apiKey = key,
                systemPrompt = EVERYDAY_SPOKEN_BURMESE_SYSTEM_PROMPT,
                userPrompt = prompt,
                useJsonMode = true
            )
        }
    }

    suspend fun condenseBurmeseSegmentForWindow(
        segment: TranscriptSegment,
        maxWindowSec: Double,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Original line: "${segment.originalText}"
            Current Burmese translation: "${segment.burmeseText}"
            Strict maximum speaking time window: ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.

            Rewrite this Burmese dialogue line so that:
            - It is concise enough to be spoken comfortably within ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.
            - It keeps the exact original meaning and emotion.
            - It sounds 100% like authentic everyday spoken Myanmar (စကားပြောပုံစံ — မြန်မာလူမျိုးတွေ နေ့စဉ်တကယ်ပြောတဲ့ စကားမျိုးသာ).
            - NEVER use literary/bookish grammar (NO သည်/၏/၌/တွင်/ဖြင့်/ကျွန်ုပ်/သင်/မည်သို့/ဖြစ်သနည်း).
            - It has NO speaker labels, NO markdown, NO headings, NO explanation.
            Return strictly JSON: { "burmese": "..." }
        """.trimIndent()

        val raw = executeGroqWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = "You condense Burmese movie dialogue into short, natural everyday spoken Myanmar (စကားပြောပုံစံ only, zero literary/bookish words). Return valid JSON only.",
            userPrompt = prompt,
            useJsonMode = true
        )
        val json = JSONObject(extractJsonObjectText(raw))
        sanitizeBurmeseOutput(json.optString("burmese", segment.burmeseText))
            .ifEmpty { segment.burmeseText }
    }

    // -------------------------------------------------------------------------
    // 3B. Natural Everyday Spoken Myanmar Unicode Localization (Gemini)
    //     Uses Google AI Studio REST API with user-provided x-goog-api-key header.
    //     Chunked parallel execution + automatic retry for any missed lines.
    // -------------------------------------------------------------------------
    suspend fun translateDialogueWithGemini(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        translateSegmentsChunked(segments, durationMs, tone) { prompt ->
            executeGeminiWithModelFallback(
                apiKey = key,
                systemPrompt = EVERYDAY_SPOKEN_BURMESE_SYSTEM_PROMPT,
                userPrompt = prompt
            )
        }
    }

    private suspend fun translateSegmentsChunked(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD,
        maxConcurrency: Int = TRANSLATION_MAX_CONCURRENCY,
        interChunkDelayMs: Long = 0L,
        invokeModel: suspend (userPrompt: String) -> String
    ): List<TranscriptSegment> = coroutineScope {
        if (segments.isEmpty()) return@coroutineScope emptyList()
        val chunks = segments.chunked(TRANSLATION_CHUNK_SIZE)
        val effectiveConcurrency = maxConcurrency.coerceAtLeast(1)
        val semaphore = Semaphore(effectiveConcurrency)

        // Pass 1: translate compact chunks (sequentially when rate-limit sensitive, or bounded parallel).
        val translatedMap = ConcurrentHashMap<Int, String>()
        if (effectiveConcurrency == 1) {
            chunks.forEachIndexed { idx, chunk ->
                if (idx > 0 && interChunkDelayMs > 0L) {
                    delay(interChunkDelayMs)
                }
                val raw = invokeModel(buildTranslationPrompt(chunk, durationMs, tone))
                val parsed = parseTranslatedMap(raw, chunk)
                parsed.forEach { (segIdx, text) ->
                    if (text.isNotBlank()) translatedMap[segIdx] = text
                }
            }
        } else {
            chunks.map { chunk ->
                async {
                    semaphore.withPermit {
                        val raw = invokeModel(buildTranslationPrompt(chunk, durationMs, tone))
                        val parsed = parseTranslatedMap(raw, chunk)
                        parsed.forEach { (idx, text) ->
                            if (text.isNotBlank()) translatedMap[idx] = text
                        }
                    }
                }
            }.awaitAll()
        }

        var merged = segments.map { seg ->
            val mm = translatedMap[seg.index].orEmpty()
            if (mm.isNotBlank()) seg.copy(burmeseText = mm) else seg
        }

        // Pass 2: strictly retry any missing or non-Burmese dialogue lines so nothing stays untranslated.
        val missed = findUntranslatedSegments(segments, merged)
        if (missed.isNotEmpty()) {
            missed.chunked(10).map { retryChunk ->
                async {
                    semaphore.withPermit {
                        if (interChunkDelayMs > 0L) delay(interChunkDelayMs)
                        runCatching {
                            val retryPrompt = buildTranslationPrompt(retryChunk, durationMs, tone) +
                                "\n\nCRITICAL RETRY: Every segment above MUST be translated into pure Myanmar Unicode script (မြန်မာစာ). Do NOT return English."
                            val raw = invokeModel(retryPrompt)
                            val parsed = parseTranslatedMap(raw, retryChunk)
                            parsed.forEach { (idx, text) ->
                                if (containsMyanmarScript(text)) translatedMap[idx] = text
                            }
                        }
                    }
                }
            }.awaitAll()
            merged = segments.map { seg ->
                val mm = translatedMap[seg.index].orEmpty()
                if (mm.isNotBlank()) seg.copy(burmeseText = mm) else seg.copy(burmeseText = seg.originalText)
            }
        }

        merged.filter { it.burmeseText.isNotBlank() }
    }

    suspend fun condenseBurmeseSegmentForWindowWithGemini(
        segment: TranscriptSegment,
        maxWindowSec: Double,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Original line: "${segment.originalText}"
            Current Burmese translation: "${segment.burmeseText}"
            Strict maximum speaking time window: ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.

            Rewrite this Burmese dialogue line so that:
            - It is concise enough to be spoken comfortably within ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.
            - It keeps the exact original meaning and emotion.
            - It sounds 100% like authentic everyday spoken Myanmar (စကားပြောပုံစံ — မြန်မာလူမျိုးတွေ နေ့စဉ်တကယ်ပြောတဲ့ စကားမျိုးသာ).
            - NEVER use literary/bookish grammar (NO သည်/၏/၌/တွင်/ဖြင့်/ကျွန်ုပ်/သင်/မည်သို့/ဖြစ်သနည်း).
            - It has NO speaker labels, NO markdown, NO headings, NO explanation.
            Return strictly JSON: { "burmese": "..." }
        """.trimIndent()

        val raw = executeGeminiWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = "You condense Burmese movie dialogue into short, natural everyday spoken Myanmar (စကားပြောပုံစံ only, zero literary/bookish words). Return valid JSON only.",
            userPrompt = prompt
        )
        val json = JSONObject(extractJsonObjectText(raw))
        sanitizeBurmeseOutput(json.optString("burmese", segment.burmeseText))
            .ifEmpty { segment.burmeseText }
    }

    // -------------------------------------------------------------------------
    // 3C. AI TikTok Thumbnail Scene Picker + Top-Center Caption + Hashtags
    // -------------------------------------------------------------------------
    suspend fun generateTikTokPackWithGemini(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): com.example.media.TikTokPackResult = withContext(Dispatchers.IO) {
        val raw = executeGeminiWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = TIKTOK_PACK_SYSTEM_PROMPT,
            userPrompt = buildTikTokPackPrompt(segments, durationMs)
        )
        parseTikTokPackResponse(raw, segments, durationMs)
    }

    suspend fun generateTikTokPackWithGroq(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): com.example.media.TikTokPackResult = withContext(Dispatchers.IO) {
        val raw = executeGroqWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = TIKTOK_PACK_SYSTEM_PROMPT,
            userPrompt = buildTikTokPackPrompt(segments, durationMs),
            useJsonMode = true
        )
        parseTikTokPackResponse(raw, segments, durationMs)
    }

    private fun buildTikTokPackPrompt(
        segments: List<TranscriptSegment>,
        durationMs: Long
    ): String {
        val arr = JSONArray()
        segments.take(60).forEach { seg ->
            val text = seg.burmeseText.ifBlank { seg.originalText }.trim()
            if (text.isNotEmpty()) {
                arr.put(JSONObject().apply {
                    put("start_ms", seg.startMs)
                    put("end_ms", seg.endMs)
                    put("text", text)
                })
            }
        }
        return """
            Video duration: ${durationMs}ms (${String.format(Locale.US, "%.1f", durationMs / 1000.0)}s).
            Dialogue timeline JSON:
            $arr

            Tasks:
            1. Pick "best_timestamps_ms": an array of 4 DISTINCT, most interesting, dramatic, emotional, or curiosity-grabbing moments spread across the story (opening hook, rising conflict, twist/climax, emotional peak — each between 0 and $durationMs, spaced apart across the video so the user can choose their favorite TikTok cover frame).
            2. Write "caption": a short, punchy, scroll-stopping everyday spoken Myanmar Unicode hook headline (5 to 12 words MAX, NO hashtags, NO quotes, NO markdown) to place at the TOP-CENTER of the TikTok thumbnail.
            3. Write "post_caption": an engaging, story-aware everyday spoken Myanmar Unicode **TikTok Post Caption** (2 to 4 short natural lines, NO hashtags inside, NO quotes, NO markdown) written AFTER truly understanding this movie's plot, conflict, characters, and mood:
               - Line 1: Scroll-stopping curiosity hook related to the story.
               - Line 2-3: Smooth brief teaser/summary of the situation & emotion (without ruining the final twist!).
               - Last line: Warm natural TikTok engagement CTA (ask viewers what they think / comment / save / follow).
            4. Write "hashtags": 8 to 10 HIGHLY RELEVANT TikTok hashtags that genuinely match THIS specific story's plot, emotion, characters, and genre (MUST include "#Foryou" and "#fyp", and ONLY story-relevant Burmese & English tags — NO unrelated generic spam).

            Return strictly valid JSON:
            {
              "best_timestamps_ms": [3500, 12500, 26000, 41000],
              "caption": "...",
              "post_caption": "...",
              "hashtags": ["#Foryou", "#fyp", "#MyanmarRecap", "..."]
            }
        """.trimIndent()
    }

    private fun parseTikTokPackResponse(
        raw: String,
        segments: List<TranscriptSegment>,
        durationMs: Long
    ): com.example.media.TikTokPackResult {
        val fallback = com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(segments, durationMs)
        val json = runCatching { JSONObject(extractJsonObjectText(raw)) }.getOrNull() ?: return fallback
        val maxDur = durationMs.coerceAtLeast(1000L)
        val tsArr = json.optJSONArray("best_timestamps_ms")
        val parsedList = buildList {
            if (tsArr != null) {
                for (i in 0 until tsArr.length()) {
                    val v = tsArr.optLong(i, -1L)
                    if (v >= 0L) add(v.coerceIn(0L, maxDur))
                }
            }
            val single = json.optLong("best_timestamp_ms", -1L)
            if (single >= 0L && isEmpty()) add(single.coerceIn(0L, maxDur))
        }.distinct()
        val combinedTs = (parsedList + fallback.bestTimestampsMs).distinct().take(4)
        val cap = sanitizeBurmeseOutput(json.optString("caption", ""))
            .replace("\"", "")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .ifBlank { fallback.caption }
        val tagsArr = json.optJSONArray("hashtags")
        val rawTags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val t = tagsArr.optString(i, "").trim()
                    if (t.isNotBlank()) add(t)
                }
            }
        }
        val normalizedTags = com.example.media.ThumbnailGenerator.normalizeHashtags(
            if (rawTags.isNotEmpty()) rawTags else fallback.hashtags
        )
        val postCap = sanitizeBurmeseOutput(json.optString("post_caption", ""))
            .replace("\"", "")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .ifBlank { fallback.postCaption }
        return com.example.media.TikTokPackResult(
            bestTimestampMs = combinedTs.firstOrNull() ?: fallback.bestTimestampMs,
            bestTimestampsMs = combinedTs,
            caption = cap,
            hashtags = normalizedTags,
            postCaption = postCap
        )
    }

    private val TIKTOK_PACK_SYSTEM_PROMPT = """
        You are an expert Myanmar TikTok Movie Recap strategist.
        Read the entire story dialogue timeline deeply to understand the real plot, genre, conflict, twist, and emotional climax.
        Choose 4 DISTINCT peak timestamps spread across the story for 9:16 TikTok cover thumbnail options, write a short natural everyday spoken Myanmar Unicode hook caption for the thumbnail (no literary/bookish words, no quotes, no hashtags), write an engaging story-aware TikTok post caption (2-4 natural spoken Burmese lines, no hashtags inside, no literary words, no spoilers of the final ending), and write ONLY hashtags directly relevant to this specific story (plus #Foryou and #fyp).
        Return valid JSON ONLY.
    """.trimIndent()

    // -------------------------------------------------------------------------
    // Viral TikTok Promo Script + Cover Caption + Post Caption + Hashtags Generator
    // -------------------------------------------------------------------------
    data class PromoScriptPack(
        val script: String,
        val thumbnailCaption: String,
        val hashtags: List<String>,
        val postCaption: String = ""
    )

    suspend fun generateViralPromoScriptWithGemini(
        topic: String,
        apiKey: String,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): PromoScriptPack = withContext(Dispatchers.IO) {
        val raw = executeGeminiWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = PROMO_SCRIPT_SYSTEM_PROMPT,
            userPrompt = buildPromoScriptPrompt(topic, tone)
        )
        parsePromoScriptPackResponse(raw, topic)
    }

    suspend fun generateViralPromoScriptWithGroq(
        topic: String,
        apiKey: String,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): PromoScriptPack = withContext(Dispatchers.IO) {
        val raw = executeGroqWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = PROMO_SCRIPT_SYSTEM_PROMPT,
            userPrompt = buildPromoScriptPrompt(topic, tone),
            useJsonMode = true
        )
        parsePromoScriptPackResponse(raw, topic)
    }

    internal fun buildPromoScriptPrompt(
        topic: String,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): String = """
        User's promo topic & key points:
        "${topic.trim()}"

        Desired tone & delivery style: ${tone.label} (${tone.name})
        Tone guidance: ${tone.promptDirective}

        Write an in-depth, high-retention, viral-ready Myanmar TikTok voiceover promo package sized specifically for **1 minute minimum to 2 minutes maximum** when read aloud at a natural Burmese speaking pace:
        1. "script": **12 to 18 natural, rich, conversational everyday spoken Myanmar Unicode sentences** (approximately 1,000 to 1,750 Myanmar characters / ~220 to 360 Burmese words — NEVER short or summarized! Must take at least 60 seconds and at most 120 seconds when narrated by TTS).
           Structure it naturally like a real top Myanmar TikTok storyteller:
           - Hook (1–2 sentences): Scroll-stopping emotional or curiosity hook tailored directly to the topic so viewers stop immediately.
           - Problem & Empathy (2–3 sentences): Paint a vivid, relatable real-life situation showing why viewers struggle with the topic today.
           - Deep Value / Story / Walkthrough (6–9 sentences): Explain the solution, key features, real benefits, and practical step-by-step usage or tips in detail — give concrete examples rather than vague one-liners, keeping the tone warm, exciting, and easy to follow.
           - Extra Reason to Try / Social Proof Style Wrap (2 sentences): Highlight who benefits most and why it saves real time, money, or effort right now.
           - Strong TikTok CTA (1–2 sentences): Warmly invite viewers to Save, Share with friends who need this, Follow, and drop a specific comment.
           - STRICT: Use natural conversational spoken Burmese ONLY (NEVER formal literary words like သည်, ၏, ၍, ဖြစ်ပါသည်, ပြုလုပ်သည်။). NO timestamps, NO section labels, NO stage directions, NO brackets, NO emojis, NO bullet points, NO markdown. Return one smooth flowing script paragraph (or clean line breaks between natural beats).
        2. "caption": Short punchy everyday spoken Myanmar Unicode headline (4 to 10 words, NO hashtags, NO quotes) for the TOP-CENTER of the 9:16 TikTok cover thumbnail.
        3. "post_caption": Engaging everyday spoken Myanmar Unicode TikTok Post Caption (2 to 3 natural lines summarizing the topic/story with a hook & CTA, NO hashtags inside, NO quotes).
        4. "hashtags": 8 to 10 TikTok hashtags genuinely relevant to this topic (MUST include "#Foryou" and "#fyp").

        Return strictly valid JSON:
        {
          "script": "...",
          "caption": "...",
          "post_caption": "...",
          "hashtags": ["#Foryou", "#fyp", "#MyanmarTikTok", "..."]
        }
    """.trimIndent()

    internal fun parsePromoScriptPackResponse(raw: String, topic: String): PromoScriptPack {
        val defaultTags = com.example.media.ThumbnailGenerator.normalizeHashtags(
            listOf("#Foryou", "#fyp", "#MyanmarTikTok", "#NTRecap", "#ContentCreatorMyanmar", "#FreeAppMyanmar", "#VideoEditingMyanmar", "#TikTokMyanmar")
        )
        val defaultCaption = topic.trim().take(28).ifBlank { "ဒီနေ့ မသိသေးရင် နောင်တရမယ်!" }
        val json = runCatching { JSONObject(extractJsonObjectText(raw)) }.getOrNull()
        if (json == null) {
            val cleanedPlain = sanitizeBurmeseOutput(raw)
                .replace(Regex("```[a-zA-Z]*|```"), "")
                .trim()
            return PromoScriptPack(
                script = cleanedPlain,
                thumbnailCaption = defaultCaption,
                hashtags = defaultTags
            )
        }
        val script = sanitizeBurmeseOutput(json.optString("script", ""))
            .replace(Regex("""\[[^\]]*]"""), "")
            .replace("\"", "")
            .trim()
        val caption = sanitizeBurmeseOutput(json.optString("caption", ""))
            .replace("\"", "")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .ifBlank { defaultCaption }
        val tagsArr = json.optJSONArray("hashtags")
        val rawTags = buildList {
            if (tagsArr != null) {
                for (i in 0 until tagsArr.length()) {
                    val t = tagsArr.optString(i, "").trim()
                    if (t.isNotBlank()) add(t)
                }
            }
        }
        val tags = com.example.media.ThumbnailGenerator.normalizeHashtags(
            if (rawTags.isNotEmpty()) rawTags else defaultTags
        )
        val postCap = sanitizeBurmeseOutput(json.optString("post_caption", ""))
            .replace("\"", "")
            .replace(Regex("""#\S+"""), "")
            .trim()
            .ifBlank { "$caption\nအဆုံးထိ ကြည့်ပြီး ဘယ်လိုထင်လဲ Comment မှာ ပြောခဲ့ပါဦးနော်!" }
        return PromoScriptPack(
            script = script,
            thumbnailCaption = caption,
            hashtags = tags,
            postCaption = postCap
        )
    }

    private val PROMO_SCRIPT_SYSTEM_PROMPT = """
        You are a top viral Myanmar TikTok content strategist and storytelling copywriter.
        Write detailed, engaging, relatable everyday spoken Burmese Unicode voiceover scripts sized strictly for 1 to 2 minutes of narration (12 to 18 full conversational sentences) — never write brief summaries.
        Keep viewers hooked from start to finish with natural pacing, concrete examples, emotional relatability, and a strong CTA.
        Never use formal/literary Burmese words, section headers, timestamps, emojis, or stage directions.
        Return strictly valid JSON ONLY.
    """.trimIndent()

    private suspend fun executeGeminiWithModelFallback(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String
    ): String {
        if (apiKey.isBlank()) {
            throw IllegalStateException("Gemini ကိုယ်ပိုင် API Key မထည့်ရသေးပါ။ Settings တွင် ထည့်သွင်းပါ။")
        }
        val keyHash = hashKeyScope(apiKey)
        val queue = ArrayDeque<String>()
        lastWorkingGeminiModel[keyHash]
            ?.takeUnless { it.startsWith("gemini-2.0") || it.startsWith("gemini-1.") }
            ?.let { queue.addLast(it) }
        DEFAULT_GEMINI_MODELS.forEach { if (!queue.contains(it)) queue.addLast(it) }

        var lastError: Exception? = null
        var bestNon404Error: Exception? = null
        var discoveredAccountModels = false
        val triedModels = mutableSetOf<String>()

        while (queue.isNotEmpty()) {
            val modelId = queue.removeFirst().removePrefix("models/").trim()
            if (!triedModels.add(modelId)) continue

            val disableThinking = shouldDisableThinking(modelId)
            var result = tryGeminiGenerateContent(
                apiKey = apiKey,
                modelId = modelId,
                systemPrompt = systemPrompt,
                userPrompt = userPrompt,
                useJsonMime = true,
                disableThinking = disableThinking
            )
            // Retry once on transient 429/5xx with short backoff
            val firstErr = result.exceptionOrNull()
            if (firstErr is ProviderHttpException && firstErr.code in listOf(429, 500, 502, 503, 504)) {
                val waitMs = firstErr.retryAfterMs ?: if (firstErr.code == 429) 1_800L else 1_200L
                delay(waitMs.coerceAtMost(MAX_RETRY_AFTER_WAIT_MS))
                result = tryGeminiGenerateContent(
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    useJsonMime = true,
                    disableThinking = disableThinking
                )
            }
            if (result.isSuccess) {
                lastWorkingGeminiModel[keyHash] = modelId
                return result.getOrThrow()
            }

            val err = result.exceptionOrNull()!!
            lastError = err as? Exception ?: IllegalStateException(err.message)
            val msg = err.message.orEmpty()
            val httpCode = (err as? ProviderHttpException)?.code

            if (httpCode == 400 || (msg.contains("(400)") && !msg.contains("API key", ignoreCase = true))) {
                if (isRegionBlockedMessage(msg) || msg.contains("ဒေသမှ တိုက်ရိုက်ချိတ်ဆက်ခွင့်")) {
                    throw lastError
                }
                if (disableThinking) {
                    val retryNoThink = tryGeminiGenerateContent(
                        apiKey = apiKey,
                        modelId = modelId,
                        systemPrompt = systemPrompt,
                        userPrompt = userPrompt,
                        useJsonMime = true,
                        disableThinking = false
                    )
                    if (retryNoThink.isSuccess) {
                        lastWorkingGeminiModel[keyHash] = modelId
                        return retryNoThink.getOrThrow()
                    }
                }
                val retryPlain = tryGeminiGenerateContent(
                    apiKey = apiKey,
                    modelId = modelId,
                    systemPrompt = systemPrompt,
                    userPrompt = userPrompt,
                    useJsonMime = false,
                    disableThinking = false
                )
                if (retryPlain.isSuccess) {
                    lastWorkingGeminiModel[keyHash] = modelId
                    return retryPlain.getOrThrow()
                }
            }

            if (httpCode == 401 || httpCode == 403 || msg.contains("(401)") || msg.contains("(403)") ||
                msg.contains("API key not valid", ignoreCase = true) ||
                msg.contains("ဒေသမှ တိုက်ရိုက်ချိတ်ဆက်ခွင့်")
            ) {
                throw lastError
            }

            val isDeprecatedOrMissing = httpCode == 404 ||
                msg.contains("(404)") ||
                msg.contains("not found", ignoreCase = true) ||
                msg.contains("not supported", ignoreCase = true) ||
                msg.contains("no longer available", ignoreCase = true)

            if (!isDeprecatedOrMissing) {
                bestNon404Error = lastError
            }

            if (isDeprecatedOrMissing && lastWorkingGeminiModel[keyHash] == modelId) {
                lastWorkingGeminiModel.remove(keyHash)
            }

            if (!discoveredAccountModels && (isDeprecatedOrMissing || httpCode == 429 || msg.contains("(429)"))) {
                discoveredAccountModels = true
                fetchAvailableGeminiFlashModels(apiKey)
                    .filterNot { it.startsWith("gemini-2.0") || it.startsWith("gemini-1.") }
                    .forEach { avail ->
                        if (!triedModels.contains(avail) && !queue.contains(avail)) queue.addLast(avail)
                    }
            }
        }
        throw bestNon404Error ?: lastError ?: IllegalStateException("Gemini ဘာသာပြန်ဆိုမှု မအောင်မြင်ပါ။")
    }

    private fun shouldDisableThinking(modelId: String): Boolean {
        val lower = modelId.lowercase(Locale.US)
        return lower.contains("2.5-flash") || lower.contains("3.0-flash") ||
            lower.contains("3.5-flash") || lower.contains("3.8-flash")
    }

    private fun tryGeminiGenerateContent(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        useJsonMime: Boolean,
        disableThinking: Boolean
    ): Result<String> {
        val cleanModel = modelId.removePrefix("models/").trim()
        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.15)
                if (disableThinking) {
                    put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
                }
                if (useJsonMime) {
                    put("responseMimeType", "application/json")
                }
            })
        }
        val url = resolveApiUrl("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent")
        val req = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ProviderHttpException(
                        code = resp.code,
                        message = formatHttpProviderError("Gemini LLM", resp.code, extractErrorMsg(raw, apiKey), apiKey),
                        retryAfterMs = parseRetryAfterMs(resp.header("Retry-After"))
                    )
                }
                val candidates = JSONObject(raw).optJSONArray("candidates")
                val firstParts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val text = buildString {
                    if (firstParts != null) {
                        for (i in 0 until firstParts.length()) {
                            val partText = firstParts.optJSONObject(i)?.optString("text", "").orEmpty()
                            if (partText.isNotBlank()) append(partText)
                        }
                    }
                }.trim()
                if (text.isBlank()) {
                    throw IllegalStateException("Gemini မှ အဖြေစာသား ပြန်မရရှိပါ။")
                }
                text
            }
        }
    }

    private fun fetchAvailableGeminiFlashModels(apiKey: String): List<String> {
        return runCatching {
            val req = Request.Builder()
                .url(resolveApiUrl("https://generativelanguage.googleapis.com/v1beta/models"))
                .header("x-goog-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("models") ?: return emptyList()
                val rawIds = mutableListOf<String>()
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val id = m.optString("name", "").removePrefix("models/").trim()
                    val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
                    var supportsGen = false
                    for (j in 0 until methods.length()) {
                        if (methods.optString(j) == "generateContent") {
                            supportsGen = true
                            break
                        }
                    }
                    if (supportsGen && id.isNotBlank()) rawIds.add(id)
                }
                rankGeminiModels(rawIds)
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun executeGroqWithModelFallback(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        useJsonMode: Boolean
    ): String {
        val keyHash = hashKeyScope(apiKey)
        val queue = ArrayDeque<String>()
        lastWorkingGroqModel[keyHash]?.let { queue.addLast(it) }
        DEFAULT_GROQ_MODELS.forEach { if (!queue.contains(it)) queue.addLast(it) }

        var lastError: Exception? = null
        var bestNon404Error: Exception? = null
        var discoveredAccountModels = false
        val triedModels = mutableSetOf<String>()

        while (queue.isNotEmpty()) {
            val modelId = queue.removeFirst()
            if (!triedModels.add(modelId)) continue

            var result = tryGroqChatCompletion(apiKey, modelId, systemPrompt, userPrompt, useJsonMode)
            val firstErr = result.exceptionOrNull()
            // Retry once on transient 429/5xx with Retry-After / short backoff before rotating models.
            if (firstErr is ProviderHttpException && firstErr.code in listOf(429, 500, 502, 503, 504)) {
                val waitMs = firstErr.retryAfterMs ?: if (firstErr.code == 429) 1_600L else 1_100L
                delay(waitMs.coerceAtMost(MAX_RETRY_AFTER_WAIT_MS))
                result = tryGroqChatCompletion(apiKey, modelId, systemPrompt, userPrompt, useJsonMode)
            }
            if (result.isSuccess) {
                lastWorkingGroqModel[keyHash] = modelId
                return result.getOrThrow()
            }

            val err = result.exceptionOrNull()!!
            lastError = err as? Exception ?: IllegalStateException(err.message)
            val msg = err.message.orEmpty()
            val httpCode = (err as? ProviderHttpException)?.code

            if (httpCode == 400 && useJsonMode && !msg.contains("model", ignoreCase = true)) {
                val retryNoJson = tryGroqChatCompletion(apiKey, modelId, systemPrompt, userPrompt, false)
                if (retryNoJson.isSuccess) {
                    lastWorkingGroqModel[keyHash] = modelId
                    return retryNoJson.getOrThrow()
                }
            }

            if (httpCode == 401 || httpCode == 403 || msg.contains("(401)") || msg.contains("(403)") ||
                msg.contains("ဒေသမှ တိုက်ရိုက်ချိတ်ဆက်ခွင့်")
            ) {
                throw lastError
            }

            val isDeprecatedOrMissing = httpCode == 404 || msg.contains("(404)") ||
                msg.contains("does not exist", ignoreCase = true) ||
                msg.contains("decommissioned", ignoreCase = true)

            if (!isDeprecatedOrMissing) {
                bestNon404Error = lastError
            } else if (lastWorkingGroqModel[keyHash] == modelId) {
                lastWorkingGroqModel.remove(keyHash)
            }

            // On 404 OR 429, discover live active Groq chat models and continue trying alternate models
            // since Groq rate limits apply per model.
            if (!discoveredAccountModels && (isDeprecatedOrMissing || httpCode == 429 || msg.contains("(429)"))) {
                discoveredAccountModels = true
                fetchAvailableGroqChatModels(apiKey).forEach { avail ->
                    if (!triedModels.contains(avail) && !queue.contains(avail)) queue.addLast(avail)
                }
            }
        }
        throw bestNon404Error ?: lastError ?: IllegalStateException("Groq ဘာသာပြန်ဆိုမှု မအောင်မြင်ပါ။")
    }

    private fun tryGroqChatCompletion(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        useJsonMode: Boolean
    ): Result<String> {
        val payload = JSONObject().apply {
            put("model", modelId)
            put("temperature", 0.35)
            if (useJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", systemPrompt)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }
        val req = Request.Builder()
            .url(resolveApiUrl("https://api.groq.com/openai/v1/chat/completions"))
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ProviderHttpException(
                        code = resp.code,
                        message = formatHttpProviderError("Groq LLM", resp.code, extractErrorMsg(raw, apiKey), apiKey),
                        retryAfterMs = parseRetryAfterMs(resp.header("Retry-After"))
                    )
                }
                JSONObject(raw)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
    }

    private fun fetchAvailableGroqChatModels(apiKey: String): List<String> {
        return runCatching {
            val req = Request.Builder()
                .url(resolveApiUrl("https://api.groq.com/openai/v1/models"))
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val data = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return emptyList()
                buildList {
                    for (i in 0 until data.length()) {
                        val obj = data.getJSONObject(i)
                        val id = obj.optString("id", "")
                        val active = obj.optBoolean("active", true)
                        val lower = id.lowercase(Locale.US)
                        val nonChat = lower.contains("whisper") || lower.contains("tts") || lower.contains("guard")
                        if (active && id.isNotBlank() && !nonChat) add(id)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun buildTranslationPrompt(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        tone: com.example.model.ContentTone = com.example.model.ContentTone.STANDARD
    ): String {
        val segArray = JSONArray()
        segments.forEach { seg ->
            segArray.put(JSONObject().apply {
                put("index", seg.index)
                put("speaker_context", seg.speakerLabel ?: "character")
                put("start_sec", String.format(Locale.US, "%.2f", seg.startMs / 1000.0))
                put("end_sec", String.format(Locale.US, "%.2f", seg.endMs / 1000.0))
                put("duration_sec", String.format(Locale.US, "%.2f", (seg.endMs - seg.startMs) / 1000.0))
                put("text", seg.originalText)
            })
        }
        return """
            Video duration: ${String.format(Locale.US, "%.1f", durationMs / 1000.0)} seconds.
            Requested delivery tone: ${tone.label} (${tone.name})
            Tone guidance: ${tone.promptDirective}

            Translate each movie dialogue segment into 100% authentic everyday spoken Myanmar Unicode (မြန်မာလူမျိုးတွေ နေ့စဉ်တကယ်ပြောနေကျ စကားပြောပုံစံသာ):
            - Keep exact original meaning, dialogue sequence, and emotion (anger, sadness, fear, humor, affection), while flavoring phrasing naturally with the requested tone.
            - STRICTLY NO literary/formal/textbook Burmese (NO သည်/၏/၌/တွင်/ဖြင့်/အား/ကျွန်ုပ်/သင်/မည်သို့/ဖြစ်သနည်း/သို့သော်/အလွန်).
            - Rewrite naturally like Burmese movie dubbing (use တယ်/ရဲ့/မှာ/နဲ့/ကို/ဘာဖြစ်တာလဲ/ဘယ်လို/ဒါပေမဲ့/အရမ်း and natural spoken pronouns & endings such as ငါ/ကျွန်တော်/မင်း/နင်/ရှင်/ပါ/နော်/လေ/ပေါ့/လား/လဲ/ကွာ).
            - Trim only redundant filler words so it fits duration_sec naturally; NEVER invent new scenes or narration.
            - NEVER include speaker names, Speaker A/B labels, headings, markdown, or brackets.
            - Pure Myanmar Unicode spoken dialogue ONLY.

            Segments JSON:
            $segArray

            Return strictly valid JSON:
            {
              "segments": [{ "index": 0, "burmese": "..." }]
            }
        """.trimIndent()
    }

    private fun extractJsonObjectText(rawText: String): String {
        val stripped = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = stripped.indexOf('{')
        val lastBrace = stripped.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            stripped.substring(firstBrace, lastBrace + 1)
        } else {
            stripped
        }
    }

    internal fun sanitizeBurmeseOutput(raw: String): String {
        return raw
            .replace(Regex("""\[(?:Speaker|Character)\s*[A-Za-z0-9]+\]\s*:?\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:Speaker\s*[A-Za-z0-9]+|Character\s*[A-Za-z0-9]+|ဇာတ်ကောင်\s*[A-Za-z0-9]+|[A-Za-z])\s*:\s*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^[#*`>-]+\s*"""), "")
            .replace("**", "")
            .replace("`", "")
            .trim()
    }

    private fun parseTranslatedMap(
        rawJson: String,
        chunkSegments: List<TranscriptSegment>
    ): Map<Int, String> {
        val cleaned = extractJsonObjectText(rawJson)
        val json = runCatching { JSONObject(cleaned) }.getOrNull() ?: return emptyMap()
        val segArr = json.optJSONArray("segments") ?: return emptyMap()

        val translatedMap = mutableMapOf<Int, String>()
        for (i in 0 until segArr.length()) {
            val item = segArr.optJSONObject(i) ?: continue
            val mm = sanitizeBurmeseOutput(item.optString("burmese", ""))
            if (mm.isBlank()) continue
            val idx = if (item.has("index")) item.optInt("index", -1) else -1
            when {
                idx >= 0 -> translatedMap[idx] = mm
                i < chunkSegments.size -> translatedMap[chunkSegments[i].index] = mm
            }
        }
        // Fallback positional match if array length equals chunk size and any indices drifted.
        if (translatedMap.size < chunkSegments.size && segArr.length() == chunkSegments.size) {
            for (i in 0 until segArr.length()) {
                val targetIdx = chunkSegments[i].index
                if (!translatedMap.containsKey(targetIdx)) {
                    val mm = sanitizeBurmeseOutput(segArr.optJSONObject(i)?.optString("burmese", "").orEmpty())
                    if (mm.isNotBlank()) translatedMap[targetIdx] = mm
                }
            }
        }
        return translatedMap
    }

    private fun parseTranslatedSegments(
        rawJson: String,
        originalSegments: List<TranscriptSegment>
    ): List<TranscriptSegment> {
        val translatedMap = parseTranslatedMap(rawJson, originalSegments)
        return originalSegments.mapNotNull { seg ->
            val translated = translatedMap[seg.index].orEmpty().ifBlank { seg.originalText }
            if (translated.isBlank()) null else seg.copy(burmeseText = translated)
        }
    }

    // -------------------------------------------------------------------------
    // 4. Nara Mini v1 Myanmar TTS (YeeNyunn/nara-mini-v1 ONLY)
    //    No Gemini TTS, Edge TTS, StableTTS, or any other TTS fallback.
    // -------------------------------------------------------------------------
    /**
     * Best-effort lightweight ping to wake a sleeping Hugging Face Space before TTS begins.
     * Never throws; silently records the first healthy Space so Step 5 hits it immediately.
     */
    suspend fun warmUpNaraSpace(
        huggingFaceToken: String = "",
        baseUrlOverride: String = ""
    ) = withContext(Dispatchers.IO) {
        val primaryBase = runCatching {
            validateHttpsUrl(baseUrlOverride.trim().ifBlank { NARA_PRIMARY_SPACE_URL })
        }.getOrDefault(NARA_PRIMARY_SPACE_URL)
        val candidates = orderNaraEndpoints(primaryBase)
        for ((baseUrl, _, _) in candidates) {
            val ok = runCatching {
                val reqBuilder = Request.Builder()
                    .url("$baseUrl/gradio_api/info")
                    .get()
                if (huggingFaceToken.isNotBlank()) {
                    reqBuilder.header("Authorization", "Bearer ${huggingFaceToken.trim()}")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    resp.isSuccessful && resp.body?.string().orEmpty().contains("generate")
                }
            }.getOrDefault(false)
            if (ok) {
                markNaraSpaceHealthy(baseUrl)
                return@withContext
            } else {
                markNaraSpaceFailed(baseUrl)
            }
        }
    }

    internal fun orderNaraEndpoints(
        primaryBase: String,
        nowMs: Long = System.currentTimeMillis()
    ): List<Triple<String, String, Boolean>> {
        val raw = buildList {
            // Primary: YeeNyunn/nara-mini-v1 Gradio /generate_full (supports voice, normalize_numbers, and speed)
            add(Triple(primaryBase, "/generate_full", true))
            if (primaryBase != NARA_MIRROR_SPACE_URL) {
                // Mirror running the EXACT same YeeNyunn/nara-mini-v1 model (/generate)
                add(Triple(NARA_MIRROR_SPACE_URL, "/generate", false))
            }
        }
        val preferred = lastHealthyNaraSpace.get()
        return raw.sortedWith(
            compareBy<Triple<String, String, Boolean>> { (baseUrl, _, _) ->
                val cooldownUntil = naraSpaceCooldownUntilMs[baseUrl] ?: 0L
                if (cooldownUntil > nowMs) 1 else 0
            }.thenBy { (baseUrl, _, _) ->
                if (preferred != null && baseUrl == preferred) 0 else 1
            }
        )
    }

    internal fun markNaraSpaceHealthy(baseUrl: String) {
        lastHealthyNaraSpace.set(baseUrl)
        naraSpaceCooldownUntilMs.remove(baseUrl)
    }

    internal fun markNaraSpaceFailed(baseUrl: String, nowMs: Long = System.currentTimeMillis()) {
        naraSpaceCooldownUntilMs[baseUrl] = nowMs + NARA_SPACE_COOLDOWN_MS
        if (lastHealthyNaraSpace.get() == baseUrl) {
            lastHealthyNaraSpace.compareAndSet(baseUrl, null)
        }
    }

    override suspend fun synthesizeWithNaraMiniV1(
        text: String,
        gender: VoiceGender,
        speakingSpeed: Float,
        huggingFaceToken: String,
        baseUrlOverride: String,
        outputAudioFile: File,
        voiceIdOverride: String
    ): String = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Voiceover စာသား ဗလာဖြစ်နေပါသည်။")
        }

        val preset = if (voiceIdOverride.isNotBlank()) {
            NaraVoicePreset.fromVoiceId(voiceIdOverride)
        } else {
            NaraVoicePreset.forGender(gender)
        }
        val clampedSpeed = speakingSpeed.coerceIn(0.80f, 1.25f)
        val primaryBase = validateHttpsUrl(baseUrlOverride.trim().ifBlank { NARA_PRIMARY_SPACE_URL })
        val candidateEndpoints = orderNaraEndpoints(primaryBase)

        var lastError: Exception? = null
        for ((baseUrl, endpointPath, supportsSpeed) in candidateEndpoints) {
            try {
                val wavBytes = invokeNaraGradioEndpoint(
                    baseUrl = baseUrl,
                    endpointPath = endpointPath,
                    text = cleanText,
                    voiceId = preset.voiceId,
                    speed = clampedSpeed,
                    supportsSpeed = supportsSpeed,
                    huggingFaceToken = huggingFaceToken
                )
                validateNonSilentAudioBytes(wavBytes)
                outputAudioFile.parentFile?.mkdirs()
                FileOutputStream(outputAudioFile).use { it.write(wavBytes) }
                markNaraSpaceHealthy(baseUrl)
                return@withContext preset.voiceId
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Exception) {
                markNaraSpaceFailed(baseUrl)
                lastError = e
            }
        }

        throw VoiceProviderUnavailableException(
            "မြန်မာအသံ ထုတ်လုပ်၍ မရပါ - ${redactSecrets(lastError?.message, huggingFaceToken).ifBlank { "Server မအောင်မြင်ပါ" }}",
            lastError
        )
    }

    private fun invokeNaraGradioEndpoint(
        baseUrl: String,
        endpointPath: String,
        text: String,
        voiceId: String,
        speed: Float,
        supportsSpeed: Boolean,
        huggingFaceToken: String
    ): ByteArray {
        val dataArray = JSONArray().apply {
            put(text)
            put(voiceId)
            put(true) // normalize_numbers
            if (supportsSpeed) {
                put("") // custom_rules
                put(speed.toDouble())
                put("TikTok (55 လုံး)")
                put(false)
            }
        }
        val payload = JSONObject().put("data", dataArray)
        val postReqBuilder = Request.Builder()
            .url("$baseUrl/gradio_api/call$endpointPath")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
        if (huggingFaceToken.isNotBlank()) {
            postReqBuilder.header("Authorization", "Bearer ${huggingFaceToken.trim()}")
        }

        val eventId = client.newCall(postReqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("မြန်မာအသံ ထုတ်လုပ်မှု HTTP ${resp.code}: ${extractErrorMsg(raw, huggingFaceToken)}")
            }
            JSONObject(raw).optString("event_id", "").ifBlank {
                throw IllegalStateException("မြန်မာအသံ တောင်းဆိုမှု ပြန်လည်ရရှိခြင်း မရှိပါ။")
            }
        }

        val sseReqBuilder = Request.Builder()
            .url("$baseUrl/gradio_api/call$endpointPath/$eventId")
            .get()
        if (huggingFaceToken.isNotBlank()) {
            sseReqBuilder.header("Authorization", "Bearer ${huggingFaceToken.trim()}")
        }

        val sseBody = client.newCall(sseReqBuilder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("မြန်မာအသံ Stream HTTP ${resp.code}: ${extractErrorMsg(raw, huggingFaceToken)}")
            }
            raw
        }

        val audioUrl = validateHttpsUrl(parseGradioSseAudioUrl(sseBody, baseUrl))
        val dlReqBuilder = Request.Builder().url(audioUrl).get()
        if (huggingFaceToken.isNotBlank()) {
            dlReqBuilder.header("Authorization", "Bearer ${huggingFaceToken.trim()}")
        }
        return client.newCall(dlReqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("မြန်မာအသံ ဒေါင်းလုဒ် HTTP ${resp.code}")
            }
            resp.body?.bytes() ?: throw IllegalStateException("မြန်မာအသံ ဖိုင်ဗလာဖြစ်နေပါသည်။")
        }
    }

    internal fun parseGradioSseAudioUrl(sseBody: String, baseUrl: String): String {
        var currentEvent = ""
        var completeDataJson: String? = null
        var errorData: String? = null

        for (line in sseBody.lineSequence()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("event:") -> currentEvent = trimmed.removePrefix("event:").trim()
                trimmed.startsWith("data:") -> {
                    val dataVal = trimmed.removePrefix("data:").trim()
                    if (currentEvent == "complete") {
                        completeDataJson = dataVal
                    } else if (currentEvent == "error") {
                        errorData = dataVal
                    }
                }
            }
        }

        if (errorData != null) {
            throw IllegalStateException("မြန်မာအသံ ထုတ်လုပ်မှု အမှား - ${redactSecrets(errorData)}")
        }
        val jsonText = completeDataJson
            ?: throw IllegalStateException("အပြီးသတ် မြန်မာအသံ ရလဒ် မရရှိပါ။")

        val arr = JSONArray(jsonText)
        val firstObj = arr.optJSONObject(0)
            ?: throw IllegalStateException("မြန်မာအသံ ဒေတာ မမှန်ကန်ပါ။")
        val directUrl = firstObj.optString("url", "").trim()
        if (directUrl.isNotBlank()) return directUrl
        val path = firstObj.optString("path", "").trim()
        if (path.isNotBlank()) return "${baseUrl.trimEnd('/')}/gradio_api/file=$path"
        throw IllegalStateException("မြန်မာအသံ ဖိုင်လင့်ခ် မတွေ့ရှိပါ။")
    }

    internal fun validateNonSilentAudioBytes(bytes: ByteArray) {
        if (bytes.size <= 44) {
            throw IllegalStateException("ဗလာအသံဖိုင် (${bytes.size} bytes) ပြန်လာပါသည်။")
        }
        val isWav = bytes.size >= 44 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()
        if (!isWav) {
            // Non-WAV compressed audio must still have meaningful size
            if (bytes.size < 512) {
                throw IllegalStateException("မြန်မာအသံဖိုင် အရွယ်အစား မလုံလောက်ပါ။")
            }
            return
        }

        val dataOffset = findWavDataOffset(bytes) ?: 44
        val pcmLen = (bytes.size - dataOffset).coerceAtLeast(0)
        if (pcmLen < 400) {
            throw IllegalStateException("မြန်မာအသံ WAV ဒေတာ တိုလွန်းပါသည်။")
        }
        val bb = ByteBuffer.wrap(bytes, dataOffset, pcmLen - (pcmLen % 2)).order(ByteOrder.LITTLE_ENDIAN)
        var peak = 0
        while (bb.hasRemaining()) {
            val s = abs(bb.short.toInt())
            if (s > peak) peak = s
        }
        if (peak < 50) {
            throw IllegalStateException("အသံမပါသော Silence Output ထွက်လာပါသည်။")
        }
    }

    private fun findWavDataOffset(bytes: ByteArray): Int? {
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (id == "data") {
                return pos + 8
            }
            if (chunkSize < 0) break
            pos += 8 + chunkSize + (chunkSize and 1)
        }
        return null
    }

    private fun extractErrorMsg(raw: String, vararg keysToMask: String): String {
        val extracted = try {
            val json = JSONObject(raw)
            json.optJSONObject("error")?.optString("message")
                ?: json.optString("detail").takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(180)
        } catch (_: Exception) {
            raw.take(180)
        }
        return redactSecrets(extracted, *keysToMask)
    }

    data class GeneratedImagePayload(
        val bytes: ByteArray,
        val mimeType: String,
        val providerLabel: String = "Gemini Image"
    )

    // -------------------------------------------------------------------------
    // 5. AI Image Generation (Gemini Primary -> Free FLUX.1-schnell -> Pollinations)
    // -------------------------------------------------------------------------
    suspend fun generateImageWithFallback(
        prompt: String,
        aspectRatio: String,
        geminiApiKey: String,
        groqApiKey: String = "",
        huggingFaceToken: String = ""
    ): GeneratedImagePayload = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            throw IllegalArgumentException("ပုံထုတ်လုပ်ရန် စာသား (Prompt) ရေးပေးပါ။")
        }

        val errors = mutableListOf<String>()

        // Tier 1: Gemini Image (if user has a paid Tier-1 Gemini key with image quota)
        val gKey = geminiApiKey.trim()
        if (gKey.isNotEmpty()) {
            val geminiAttempt = runCatching {
                generateImageWithGemini(
                    prompt = cleanPrompt,
                    aspectRatio = aspectRatio,
                    apiKey = gKey
                )
            }
            if (geminiAttempt.isSuccess) {
                return@withContext geminiAttempt.getOrThrow()
            } else {
                val msg = redactSecrets(geminiAttempt.exceptionOrNull()?.message, gKey)
                if (msg.isNotBlank()) errors.add(msg)
            }
        }

        // Translate Burmese prompt to English via FREE text model for much sharper FLUX results
        val englishPrompt = if (containsMyanmarScript(cleanPrompt)) {
            translatePromptToEnglishBestEffort(
                prompt = cleanPrompt,
                geminiApiKey = gKey,
                groqApiKey = groqApiKey.trim()
            )
        } else {
            cleanPrompt
        }

        val (width, height) = resolveImageDimensions(aspectRatio)

        // Tier 2: Free Hugging Face black-forest-labs/FLUX.1-schnell Gradio SSE Space
        val fluxAttempt = runCatching {
            generateImageWithFluxSpace(
                prompt = englishPrompt,
                width = width,
                height = height,
                huggingFaceToken = huggingFaceToken.trim()
            )
        }
        if (fluxAttempt.isSuccess) {
            return@withContext fluxAttempt.getOrThrow()
        } else {
            val msg = redactSecrets(fluxAttempt.exceptionOrNull()?.message, huggingFaceToken)
            if (msg.isNotBlank()) errors.add("FLUX: $msg")
        }

        // Tier 3: Free Pollinations FLUX endpoint
        val pollAttempt = runCatching {
            generateImageWithPollinations(
                prompt = englishPrompt,
                width = width,
                height = height
            )
        }
        if (pollAttempt.isSuccess) {
            return@withContext pollAttempt.getOrThrow()
        } else {
            val msg = pollAttempt.exceptionOrNull()?.message.orEmpty()
            if (msg.isNotBlank()) errors.add("Backup: $msg")
        }

        throw IllegalStateException("AI ပုံထုတ်လုပ်၍ မရသေးပါ။ ခဏအကြာ ထပ်မံကြိုးစားပေးပါ။")
    }

    private fun resolveImageDimensions(aspectRatio: String): Pair<Int, Int> = when (aspectRatio.trim()) {
        "9:16" -> 576 to 1024
        "16:9" -> 1024 to 576
        "3:4" -> 768 to 1024
        "4:3" -> 1024 to 768
        else -> 1024 to 1024
    }

    internal suspend fun translatePromptToEnglishBestEffort(
        prompt: String,
        geminiApiKey: String,
        groqApiKey: String
    ): String {
        val sys = "Translate the user's Burmese image description into one vivid, concise English image-generation prompt. Output ONLY the English prompt with no quotes or explanation."
        if (geminiApiKey.isNotBlank()) {
            val res = runCatching {
                executeGeminiWithModelFallback(
                    apiKey = geminiApiKey,
                    systemPrompt = sys,
                    userPrompt = prompt
                ).trim().trim('"')
            }.getOrNull()
            if (!res.isNullOrBlank()) return res
        }
        if (groqApiKey.isNotBlank()) {
            val res = runCatching {
                executeGroqWithModelFallback(
                    apiKey = groqApiKey,
                    systemPrompt = sys,
                    userPrompt = prompt,
                    useJsonMode = false
                ).trim().trim('"')
            }.getOrNull()
            if (!res.isNullOrBlank()) return res
        }
        return prompt
    }

    /**
     * Analyzes a story summary or recap transcript and returns a structured 3–4 character
     * movie poster concept: catchy Burmese title, dramatic caption/hook, short badge,
     * vivid English character descriptions, and clean scene background prompt.
     */
    suspend fun generatePosterConcept(
        storyText: String,
        characterCount: Int,
        geminiApiKey: String,
        groqApiKey: String
    ): PosterConcept = withContext(Dispatchers.IO) {
        val cleanStory = storyText.trim().take(3500)
        if (cleanStory.isEmpty()) {
            throw IllegalArgumentException("ဇာတ်လမ်း အကျဉ်း သို့မဟုတ် Prompt အရင်ထည့်ပေးပါ။")
        }
        val count = characterCount.coerceIn(3, 4)
        val systemPrompt = """
            You are a creative movie-poster director for Burmese movie recap channels on TikTok and YouTube.
            Given a story summary or transcript, design a dramatic ensemble movie poster featuring EXACTLY $count main characters from the story.
            Return ONLY valid JSON with these exact keys:
            {
              "title": "Short dramatic Burmese poster title (2 to 5 words, natural Unicode, punchy and theatrical)",
              "caption": "Catchy Burmese tagline/hook below the title (5 to 11 words, natural Unicode, creates curiosity)",
              "badge": "Short top badge label (1 to 2 words, e.g. 'ဇာတ်လမ်းအကျဉ်း', 'PART 1', 'PLOT TWIST', 'MUST WATCH')",
              "characters": "One vivid English sentence describing exactly $count distinct characters from the story (gender, rough age, clothing, facial expression, dramatic pose) with NO names or text",
              "scenePrompt": "One vivid English description of the movie poster background setting, atmosphere, and props matching the story with NO text or letters"
            }
        """.trimIndent()

        val gKey = geminiApiKey.trim()
        val grKey = groqApiKey.trim()
        var lastError: Exception? = null

        val rawJson: String = run {
            if (gKey.isNotEmpty()) {
                val res = runCatching {
                    executeGeminiWithModelFallback(
                        apiKey = gKey,
                        systemPrompt = systemPrompt,
                        userPrompt = cleanStory
                    )
                }
                if (res.isSuccess) return@run res.getOrThrow()
                lastError = res.exceptionOrNull() as? Exception
            }
            if (grKey.isNotEmpty()) {
                val res = runCatching {
                    executeGroqWithModelFallback(
                        apiKey = grKey,
                        systemPrompt = systemPrompt,
                        userPrompt = cleanStory,
                        useJsonMode = true
                    )
                }
                if (res.isSuccess) return@run res.getOrThrow()
                lastError = res.exceptionOrNull() as? Exception
            }
            throw IllegalStateException(
                redactSecrets(lastError?.message, gKey, grKey)
                    .ifBlank { "ဇာတ်လမ်းမှ Poster အကြံပြုချက် ထုတ်ယူရန် API Key လိုအပ်ပါသည်။" },
                lastError
            )
        }

        val jsonText = rawJson
            .substringAfter("```json", rawJson)
            .substringAfter("```", rawJson)
            .substringBeforeLast("```", rawJson)
            .trim()
        val startIdx = jsonText.indexOf('{')
        val endIdx = jsonText.lastIndexOf('}')
        val obj = if (startIdx >= 0 && endIdx > startIdx) {
            JSONObject(jsonText.substring(startIdx, endIdx + 1))
        } else {
            JSONObject(jsonText)
        }

        PosterConcept(
            title = obj.optString("title", "").trim().take(48),
            caption = obj.optString("caption", "").trim().take(90),
            badge = obj.optString("badge", "ဇာတ်လမ်းအကျဉ်း").trim().take(24),
            characters = obj.optString("characters", "").trim(),
            scenePrompt = obj.optString("scenePrompt", "").trim()
        )
    }

    private fun generateImageWithFluxSpace(
        prompt: String,
        width: Int,
        height: Int,
        huggingFaceToken: String
    ): GeneratedImagePayload {
        val imageClient = client.newBuilder()
            .readTimeout(90, TimeUnit.SECONDS)
            .callTimeout(110, TimeUnit.SECONDS)
            .build()

        val spaces = listOf(
            "https://black-forest-labs-flux-1-schnell.hf.space"
        )
        var lastError: Exception? = null
        for (baseUrl in spaces) {
            val attempt = runCatching {
                val dataArray = JSONArray().apply {
                    put(prompt)
                    put(0)       // seed
                    put(true)    // randomize_seed
                    put(width)   // width
                    put(height)  // height
                    put(4)       // num_inference_steps (schnell optimal)
                }
                val payload = JSONObject().put("data", dataArray)
                val postReqBuilder = Request.Builder()
                    .url(validateHttpsUrl("$baseUrl/gradio_api/call/infer"))
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                if (huggingFaceToken.isNotBlank()) {
                    postReqBuilder.header("Authorization", "Bearer $huggingFaceToken")
                }

                val eventId = imageClient.newCall(postReqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}: ${extractErrorMsg(raw, huggingFaceToken)}")
                    }
                    JSONObject(raw).optString("event_id", "").ifBlank {
                        throw IllegalStateException("FLUX server မှ event_id မရရှိပါ။")
                    }
                }

                val sseReqBuilder = Request.Builder()
                    .url(validateHttpsUrl("$baseUrl/gradio_api/call/infer/$eventId"))
                    .get()
                if (huggingFaceToken.isNotBlank()) {
                    sseReqBuilder.header("Authorization", "Bearer $huggingFaceToken")
                }

                val sseBody = imageClient.newCall(sseReqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Stream HTTP ${resp.code}: ${extractErrorMsg(raw, huggingFaceToken)}")
                    }
                    raw
                }

                val imageUrl = validateHttpsUrl(parseGradioSseImageUrl(sseBody, baseUrl))
                val dlReqBuilder = Request.Builder().url(imageUrl).get()
                if (huggingFaceToken.isNotBlank()) {
                    dlReqBuilder.header("Authorization", "Bearer $huggingFaceToken")
                }
                imageClient.newCall(dlReqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("Download HTTP ${resp.code}")
                    }
                    val bytes = resp.body?.bytes()
                        ?: throw IllegalStateException("ပုံဖိုင် ဗလာဖြစ်နေပါသည်။")
                    val mime = detectImageMimeType(bytes, resp.header("Content-Type"))
                        ?: throw IllegalStateException("ပုံဖိုင်ပုံစံ မမှန်ကန်ပါ။")
                    GeneratedImagePayload(
                        bytes = bytes,
                        mimeType = mime,
                        providerLabel = "FLUX.1 Free"
                    )
                }
            }
            if (attempt.isSuccess) return attempt.getOrThrow()
            lastError = attempt.exceptionOrNull() as? Exception
        }
        throw lastError ?: IllegalStateException("FLUX.1 Space မအောင်မြင်ပါ။")
    }

    private fun parseGradioSseImageUrl(sseBody: String, baseUrl: String): String {
        var currentEvent = ""
        var completeDataJson: String? = null
        var errorData: String? = null

        for (line in sseBody.lineSequence()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("event:") -> currentEvent = trimmed.removePrefix("event:").trim()
                trimmed.startsWith("data:") -> {
                    val dataVal = trimmed.removePrefix("data:").trim()
                    if (currentEvent == "complete") {
                        completeDataJson = dataVal
                    } else if (currentEvent == "error") {
                        errorData = dataVal
                    }
                }
            }
        }
        if (errorData != null) {
            throw IllegalStateException(redactSecrets(errorData).take(140))
        }
        val jsonText = completeDataJson
            ?: throw IllegalStateException("အပြီးသတ် ပုံရလဒ် မရရှိပါ။")
        val arr = JSONArray(jsonText)
        val firstObj = arr.optJSONObject(0)
            ?: throw IllegalStateException("ပုံဒေတာ မမှန်ကန်ပါ။")
        val directUrl = firstObj.optString("url", "").trim()
        if (directUrl.isNotBlank()) return directUrl
        val path = firstObj.optString("path", "").trim()
        if (path.isNotBlank()) return "${baseUrl.trimEnd('/')}/gradio_api/file=$path"
        throw IllegalStateException("ပုံဖိုင်လင့်ခ် မတွေ့ရှိပါ။")
    }

    private fun generateImageWithPollinations(
        prompt: String,
        width: Int,
        height: Int
    ): GeneratedImagePayload {
        val imageClient = client.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .build()
        val encoded = java.net.URLEncoder.encode(prompt.take(450), Charsets.UTF_8.name())
            .replace("+", "%20")
        val seed = (System.currentTimeMillis() and 0x7FFFFFFF).toInt()
        val url = validateHttpsUrl(
            "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&nologo=true&seed=$seed&model=flux"
        )
        val req = Request.Builder()
            .url(url)
            .header("Accept", "image/*")
            .get()
            .build()
        imageClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes()
                ?: throw IllegalStateException("ပုံဖိုင် ဗလာဖြစ်နေပါသည်။")
            val mime = detectImageMimeType(bytes, resp.header("Content-Type"))
                ?: throw IllegalStateException("Image server မှ ပုံမဟုတ်သော response ပြန်လာပါသည်။")
            return GeneratedImagePayload(
                bytes = bytes,
                mimeType = mime,
                providerLabel = "AI Image Free"
            )
        }
    }

    private fun detectImageMimeType(bytes: ByteArray, contentTypeHeader: String?): String? {
        if (bytes.size < 1024) return null
        // PNG magic: 89 50 4E 47
        if (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) {
            return "image/png"
        }
        // JPEG magic: FF D8 FF
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }
        // WebP magic: RIFF....WEBP
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) {
            return "image/webp"
        }
        val header = contentTypeHeader?.lowercase(Locale.US).orEmpty()
        return if (header.startsWith("image/jpeg")) "image/jpeg"
        else if (header.startsWith("image/webp")) "image/webp"
        else if (header.startsWith("image/png")) "image/png"
        else null
    }

    suspend fun generateImageWithGemini(
        prompt: String,
        aspectRatio: String,
        apiKey: String
    ): GeneratedImagePayload = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            throw IllegalStateException("Gemini API Key မထည့်ရသေးပါ။")
        }
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            throw IllegalArgumentException("ပုံထုတ်လုပ်ရန် စာသား (Prompt) ရေးပေးပါ။")
        }

        val imageClient = client.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(75, TimeUnit.SECONDS)
            .build()

        val imageModels = listOf(
            "gemini-2.5-flash-image",
            "gemini-3.1-flash-image-preview"
        )

        var lastError: Exception? = null
        for (modelId in imageModels) {
            val attempts = listOf(true, false) // try with imageConfig.aspectRatio, then fallback without
            for (includeImageConfig in attempts) {
                val generationConfig = JSONObject().apply {
                    put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                    if (includeImageConfig && aspectRatio.isNotBlank()) {
                        put("imageConfig", JSONObject().put("aspectRatio", aspectRatio))
                    }
                }
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", cleanPrompt)))
                    }))
                    put("generationConfig", generationConfig)
                }

                val req = Request.Builder()
                    .url(resolveApiUrl("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"))
                    .header("x-goog-api-key", key)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                val callResult = runCatching {
                    imageClient.newCall(req).execute().use { resp ->
                        val raw = resp.body?.string().orEmpty()
                        if (!resp.isSuccessful) {
                            val detail = extractErrorMsg(raw, key)
                            throw ImageGenHttpException(
                                code = resp.code,
                                message = when (resp.code) {
                                    401, 403 -> "Gemini Key ခွင့်ပြုချက် မရှိပါ ($modelId)။"
                                    429 -> "Gemini Free Tier တွင် Image Quota မပါဝင်ပါ (429)။"
                                    404 -> "Model $modelId မရနိုင်ပါ။"
                                    else -> "Gemini Image ($modelId • ${resp.code}): $detail"
                                }
                            )
                        }
                        val root = JSONObject(raw)
                        val candidates = root.optJSONArray("candidates")
                        if (candidates == null || candidates.length() == 0) {
                            val blockReason = root.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
                            if (blockReason.isNotBlank()) {
                                throw IllegalStateException("Prompt ကို Safety Policy ကြောင့် ပယ်ချခံရပါသည် ($blockReason)။")
                            }
                            throw IllegalStateException("Gemini မှ ပုံဒေတာ ပြန်မလာပါ။")
                        }
                        val parts = candidates.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts")
                        var foundBytes: ByteArray? = null
                        var foundMime = "image/png"
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val part = parts.optJSONObject(i) ?: continue
                                val inlineData = part.optJSONObject("inlineData")
                                    ?: part.optJSONObject("inline_data")
                                    ?: continue
                                val b64 = inlineData.optString("data", "").trim()
                                if (b64.isNotEmpty()) {
                                    foundMime = inlineData.optString("mimeType", inlineData.optString("mime_type", "image/png"))
                                        .ifBlank { "image/png" }
                                    foundBytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
                                    break
                                }
                            }
                        }
                        val bytes = foundBytes
                            ?: throw IllegalStateException("ပုံဒေတာ မပါဝင်ပါ။")
                        if (bytes.size < 256) {
                            throw IllegalStateException("ထွက်လာသော ပုံဖိုင် မပြည့်စုံပါ။")
                        }
                        GeneratedImagePayload(
                            bytes = bytes,
                            mimeType = foundMime,
                            providerLabel = "Gemini Image"
                        )
                    }
                }

                if (callResult.isSuccess) {
                    return@withContext callResult.getOrThrow()
                }
                val err = callResult.exceptionOrNull() as? Exception
                lastError = err
                if (err is ImageGenHttpException) {
                    // Fast-fail on invalid key or quota=0 so free FLUX fallback starts immediately
                    if (err.code == 401 || err.code == 403 || err.code == 429) {
                        throw IllegalStateException(redactSecrets(err.message, key), err)
                    }
                    if (err.code == 400 && includeImageConfig) {
                        continue
                    }
                    if (err.code == 404) {
                        break
                    }
                } else {
                    break
                }
            }
        }
        val safeMsg = redactSecrets(lastError?.message, key).ifBlank { "Gemini Image မအောင်မြင်ပါ။" }
        throw IllegalStateException(safeMsg, lastError)
    }

    private class ImageGenHttpException(val code: Int, message: String) : IllegalStateException(message)
}
