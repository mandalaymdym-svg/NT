package com.example.network

import android.util.Log
import com.example.audio.ElevenLabsQuotaExhaustedException
import com.example.audio.InvalidVoiceInputException
import com.example.audio.ProviderTemporarilyUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceOption
import com.example.model.ElevenLabsUsageInfo
import com.example.model.TranscriptSegment
import com.example.model.VoiceGender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

data class TranslationBundle(
    val segments: List<TranscriptSegment>,
    val thumbnailHeadline: String,
    val tiktokCaption: String,
    val hashtags: List<String>
)

class RecapApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build(),
    private val wsClient: WebSocket.Factory = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .build()
) : VoiceSynthesizerGateway {

    @Volatile
    private var edgeClockSkewSec: Long = 0L

    private val cachedVoiceIdByKey = ConcurrentHashMap<String, String>()
    private val cachedAccountVoiceIdsByKey = ConcurrentHashMap<String, Set<String>>()

    // -------------------------------------------------------------------------
    // 1. Speech-to-Text: Groq Whisper
    // -------------------------------------------------------------------------
    suspend fun transcribeWithGroqWhisper(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        onStatus("Uploading audio (${audioFile.length() / 1024} KB) to Groq Whisper...")
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                audioFile.name,
                audioFile.asRequestBody("audio/wav".toMediaType())
            )
            .addFormDataPart("model", "whisper-large-v3-turbo")
            .addFormDataPart("response_format", "verbose_json")
            .addFormDataPart("timestamp_granularities[]", "segment")
            .build()

        val request = Request.Builder()
            .url("https://api.groq.com/openai/v1/audio/transcriptions")
            .header("Authorization", "Bearer ${apiKey.trim()}")
            .post(body)
            .build()

        client.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Groq Whisper error (${resp.code}): ${extractErrorMsg(raw)}")
            }
            val json = JSONObject(raw)
            val segmentsJson = json.optJSONArray("segments") ?: JSONArray()
            val list = mutableListOf<TranscriptSegment>()
            for (i in 0 until segmentsJson.length()) {
                val obj = segmentsJson.getJSONObject(i)
                val startMs = (obj.optDouble("start", 0.0) * 1000.0).toLong().coerceAtLeast(0L)
                val endMs = (obj.optDouble("end", (startMs + 2000) / 1000.0) * 1000.0).toLong()
                val text = obj.optString("text", "").trim()
                if (text.isNotEmpty()) {
                    list.add(
                        TranscriptSegment(
                            index = list.size,
                            startMs = startMs,
                            endMs = maxOf(endMs, startMs + 600L),
                            originalText = text
                        )
                    )
                }
            }
            if (list.isEmpty()) {
                val fullText = json.optString("text", "").trim()
                if (fullText.isNotEmpty()) {
                    list.add(TranscriptSegment(0, 0L, 4000L, fullText))
                }
            }
            list
        }
    }

    // -------------------------------------------------------------------------
    // 2. Speech-to-Text: AssemblyAI
    // -------------------------------------------------------------------------
    suspend fun transcribeWithAssemblyAi(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()

        // Step A: Upload binary audio
        onStatus("Uploading audio (${audioFile.length() / 1024} KB) to AssemblyAI...")
        val uploadReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/upload")
            .header("Authorization", key)
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val uploadUrl = client.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AssemblyAI upload failed (${resp.code}): ${extractErrorMsg(raw)}")
            }
            JSONObject(raw).getString("upload_url")
        }

        // Step B: Create transcript job
        onStatus("Starting AssemblyAI transcription job...")
        val createPayload = JSONObject().apply {
            put("audio_url", uploadUrl)
            put("language_detection", true)
        }
        val createReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/transcript")
            .header("Authorization", key)
            .post(createPayload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val transcriptId = client.newCall(createReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AssemblyAI transcript failed (${resp.code}): ${extractErrorMsg(raw)}")
            }
            JSONObject(raw).getString("id")
        }

        // Step C: Poll until completed (using standard for-loop + break, NOT return@repeat!)
        var transcriptJson: JSONObject? = null
        for (attempt in 0 until 90) {
            delay(if (attempt < 5) 1200L else 2000L)
            val pollReq = Request.Builder()
                .url("https://api.assemblyai.com/v2/transcript/$transcriptId")
                .header("Authorization", key)
                .get()
                .build()
            val statusObj = client.newCall(pollReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("AssemblyAI poll error (${resp.code}): ${extractErrorMsg(raw)}")
                }
                JSONObject(raw)
            }
            val status = statusObj.optString("status")
            onStatus("AssemblyAI status: $status (${attempt + 1})...")
            when (status) {
                "completed" -> {
                    transcriptJson = statusObj
                    break
                }
                "error" -> {
                    throw IllegalStateException("AssemblyAI transcription error: ${statusObj.optString("error")}")
                }
            }
        }
        val completed = transcriptJson
            ?: throw IllegalStateException("AssemblyAI transcription timed out")

        // Step D: Fetch sentences for clean timed segments
        onStatus("Fetching timed sentences from AssemblyAI...")
        val sentencesReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/transcript/$transcriptId/sentences")
            .header("Authorization", key)
            .get()
            .build()

        val segments = mutableListOf<TranscriptSegment>()
        client.newCall(sentencesReq).execute().use { resp ->
            if (resp.isSuccessful) {
                val raw = resp.body?.string().orEmpty()
                val arr = JSONObject(raw).optJSONArray("sentences") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val text = s.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        val start = s.optLong("start", 0L)
                        val end = s.optLong("end", start + 1500L)
                        segments.add(
                            TranscriptSegment(
                                index = segments.size,
                                startMs = start,
                                endMs = maxOf(end, start + 600L),
                                originalText = text
                            )
                        )
                    }
                }
            }
        }

        if (segments.isEmpty()) {
            val words = completed.optJSONArray("words")
            if (words != null && words.length() > 0) {
                var chunkStart = words.getJSONObject(0).optLong("start", 0L)
                var chunkEnd = chunkStart
                val sb = StringBuilder()
                for (i in 0 until words.length()) {
                    val w = words.getJSONObject(i)
                    val wText = w.optString("text", "")
                    val wStart = w.optLong("start", chunkEnd)
                    val wEnd = w.optLong("end", wStart + 300L)
                    if (sb.isNotEmpty() && (wEnd - chunkStart > 4500L || sb.length > 70)) {
                        segments.add(
                            TranscriptSegment(
                                index = segments.size,
                                startMs = chunkStart,
                                endMs = maxOf(chunkEnd, chunkStart + 600L),
                                originalText = sb.toString().trim()
                            )
                        )
                        sb.clear()
                        chunkStart = wStart
                    }
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(wText)
                    chunkEnd = wEnd
                }
                if (sb.isNotEmpty()) {
                    segments.add(
                        TranscriptSegment(
                            index = segments.size,
                            startMs = chunkStart,
                            endMs = maxOf(chunkEnd, chunkStart + 600L),
                            originalText = sb.toString().trim()
                        )
                    )
                }
            } else {
                val text = completed.optString("text", "").trim()
                if (text.isNotEmpty()) {
                    segments.add(TranscriptSegment(0, 0L, 4000L, text))
                }
            }
        }
        segments
    }

    // -------------------------------------------------------------------------
    // 3. Translation + Thumbnail Headline + TikTok Caption & Hashtags
    // -------------------------------------------------------------------------
    suspend fun translateAndGenerateMetadataWithGroq(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): TranslationBundle = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val prompt = buildTranslationPrompt(segments, durationMs)
        val candidateModels = linkedSetOf(
            "llama-3.3-70b-versatile",
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "meta-llama/llama-4-maverick-17b-128e-instruct",
            "qwen/qwen3-32b",
            "llama-3.1-8b-instant"
        )

        var lastError: Exception? = null
        var discoveredAccountModels = false

        val triedModels = mutableSetOf<String>()
        val queue = ArrayDeque(candidateModels)

        while (queue.isNotEmpty()) {
            val modelId = queue.removeFirst()
            if (!triedModels.add(modelId)) continue

            val result = tryGroqChatCompletion(key, modelId, prompt, useJsonMode = true)
            if (result.isSuccess) {
                return@withContext parseTranslationBundle(result.getOrThrow(), segments)
            }

            val err = result.exceptionOrNull()!!
            lastError = err as? Exception ?: IllegalStateException(err.message)
            val msg = err.message.orEmpty()

            // If JSON mode caused 400 on this model, retry same model without response_format
            if (msg.contains("(400)") && !msg.contains("model", ignoreCase = true)) {
                val noJsonRes = tryGroqChatCompletion(key, modelId, prompt, useJsonMode = false)
                if (noJsonRes.isSuccess) {
                    return@withContext parseTranslationBundle(noJsonRes.getOrThrow(), segments)
                }
            }

            // On 404 / model access error, query account's actual enabled models once
            if (!discoveredAccountModels && (msg.contains("(404)") || msg.contains("does not exist", ignoreCase = true) || msg.contains("access", ignoreCase = true))) {
                discoveredAccountModels = true
                fetchAvailableGroqChatModels(key).forEach { available ->
                    if (!triedModels.contains(available)) {
                        queue.addLast(available)
                    }
                }
            } else if (msg.contains("(401)") || msg.contains("(403)")) {
                throw lastError!!
            }
        }

        throw lastError ?: IllegalStateException("Groq LLM translation failed")
    }

    private fun tryGroqChatCompletion(
        apiKey: String,
        modelId: String,
        prompt: String,
        useJsonMode: Boolean
    ): Result<String> {
        val payload = JSONObject().apply {
            put("model", modelId)
            put("temperature", 0.45)
            if (useJsonMode) {
                put("response_format", JSONObject().put("type", "json_object"))
            }
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put(
                        "content",
                        "You are an expert Burmese TikTok movie & story recap writer. Always output valid JSON only."
                    )
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                })
            })
        }

        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Groq LLM error (${resp.code}): ${extractErrorMsg(raw)}")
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
                .url("https://api.groq.com/openai/v1/models")
                .header("Authorization", "Bearer $apiKey")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val raw = resp.body?.string().orEmpty()
                val data = JSONObject(raw).optJSONArray("data") ?: return emptyList()
                val models = mutableListOf<String>()
                for (i in 0 until data.length()) {
                    val obj = data.getJSONObject(i)
                    val id = obj.optString("id", "")
                    val active = obj.optBoolean("active", true)
                    val lower = id.lowercase(Locale.US)
                    val isNonChat = lower.contains("whisper") ||
                        lower.contains("tts") ||
                        lower.contains("guard") ||
                        lower.contains("orpheus") ||
                        lower.contains("safeguard") ||
                        lower.contains("tool-use")
                    if (active && id.isNotBlank() && !isNonChat) {
                        models.add(id)
                    }
                }
                // Prefer larger/stronger chat models first
                models.sortedByDescending { m ->
                    val l = m.lowercase(Locale.US)
                    when {
                        l.contains("70b") || l.contains("120b") -> 5
                        l.contains("maverick") || l.contains("32b") -> 4
                        l.contains("llama-4") || l.contains("qwen") -> 3
                        l.contains("llama") -> 2
                        else -> 1
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun transcribeWithGemini(
        audioFile: File,
        apiKey: String
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val audioBytes = audioFile.readBytes()
        val base64Audio = android.util.Base64.encodeToString(audioBytes, android.util.Base64.NO_WRAP)
        val prompt = """
            Listen to the spoken audio and transcribe it into timed segments.
            Return strictly valid JSON in this schema:
            {
              "segments": [
                { "start_sec": 0.0, "end_sec": 3.5, "text": "..." }
              ]
            }
        """.trimIndent()

        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", prompt))
                        put(JSONObject().apply {
                            put("inline_data", JSONObject().apply {
                                put("mime_type", "audio/wav")
                                put("data", base64Audio)
                            })
                        })
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }

        val rawText = callGeminiWithModelFallback(apiKey, payload)
        val cleaned = extractJsonObjectText(rawText)
        val json = JSONObject(cleaned)
        val arr = json.optJSONArray("segments") ?: JSONArray()
        val list = mutableListOf<TranscriptSegment>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val startMs = (obj.optDouble("start_sec", 0.0) * 1000.0).toLong().coerceAtLeast(0L)
            val endMs = (obj.optDouble("end_sec", (startMs + 2000) / 1000.0) * 1000.0).toLong()
            val text = obj.optString("text", "").trim()
            if (text.isNotEmpty()) {
                list.add(
                    TranscriptSegment(
                        index = list.size,
                        startMs = startMs,
                        endMs = maxOf(endMs, startMs + 600L),
                        originalText = text
                    )
                )
            }
        }
        list
    }

    suspend fun translateAndGenerateMetadataWithGemini(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): TranslationBundle = withContext(Dispatchers.IO) {
        val prompt = buildTranslationPrompt(segments, durationMs)
        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", prompt))
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.45)
                put("responseMimeType", "application/json")
            })
        }

        val content = callGeminiWithModelFallback(apiKey, payload)
        parseTranslationBundle(content, segments)
    }

    private fun callGeminiWithModelFallback(apiKey: String, payload: JSONObject): String {
        val models = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-2.5-flash-lite")
        var lastError: Exception? = null
        val payloadStr = payload.toString()
        for (model in models) {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${apiKey.trim()}")
                .post(payloadStr.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    return JSONObject(raw)
                        .getJSONArray("candidates")
                        .getJSONObject(0)
                        .getJSONObject("content")
                        .getJSONArray("parts")
                        .getJSONObject(0)
                        .getString("text")
                }
                val errMsg = "Gemini API error (${resp.code}): ${extractErrorMsg(raw)}"
                lastError = IllegalStateException(errMsg)
                if (resp.code != 404 && resp.code != 400) {
                    throw lastError!!
                }
            }
        }
        throw lastError ?: IllegalStateException("Gemini API request failed")
    }

    private fun buildTranslationPrompt(
        segments: List<TranscriptSegment>,
        durationMs: Long
    ): String {
        val segArray = JSONArray()
        segments.forEach { seg ->
            segArray.put(JSONObject().apply {
                put("index", seg.index)
                put("start_sec", String.format(Locale.US, "%.2f", seg.startMs / 1000.0))
                put("end_sec", String.format(Locale.US, "%.2f", seg.endMs / 1000.0))
                put("duration_sec", String.format(Locale.US, "%.2f", (seg.endMs - seg.startMs) / 1000.0))
                put("text", seg.originalText)
            })
        }
        return """
            Video total duration: ${String.format(Locale.US, "%.1f", durationMs / 1000.0)} seconds.

            Task:
            1. Translate ONLY the characters' actual spoken dialogue in each segment into natural, everyday spoken Burmese (နေ့စဉ်သုံး မြန်မာစကား). Use pure Myanmar Unicode script (write numbers or foreign words phonetically in Burmese where natural, with NO brackets like [Music] or sound tags). If a segment has no character spoken dialogue, set "burmese" to "".
            2. Keep each Burmese dialogue line concise enough for the segment's duration_sec so a young Burmese female voiceover speaker can deliver it naturally without rushing.
            3. Write a curiosity-inducing, viral Burmese thumbnail_headline (5 to 9 Burmese words) summarizing the dramatic core event of the story for the top-center of a 9:16 TikTok cover.
            4. Write an engaging Burmese tiktok_caption (2-3 catchy lines) that boosts watch time and comments.
            5. Provide 10 relevant TikTok hashtags (mix of story-specific and Burmese/recap TikTok view-boosting tags, each starting with #).

            Input segments JSON:
            $segArray

            Return strictly valid JSON in this exact schema:
            {
              "segments": [
                { "index": 0, "burmese": "..." }
              ],
              "thumbnail_headline": "...",
              "tiktok_caption": "...",
              "hashtags": ["#tag1", "#tag2"]
            }
        """.trimIndent()
    }

    private fun extractJsonObjectText(rawText: String): String {
        val stripped = rawText
            .trim()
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

    private fun parseTranslationBundle(
        rawJson: String,
        originalSegments: List<TranscriptSegment>
    ): TranslationBundle {
        val cleaned = extractJsonObjectText(rawJson)
        val json = JSONObject(cleaned)

        val translatedMap = mutableMapOf<Int, String>()
        val segArr = json.optJSONArray("segments") ?: JSONArray()
        for (i in 0 until segArr.length()) {
            val item = segArr.getJSONObject(i)
            val idx = item.optInt("index", i)
            val mm = item.optString("burmese", "").trim()
            translatedMap[idx] = mm
        }

        val merged = originalSegments.mapNotNull { seg ->
            val translated = if (translatedMap.containsKey(seg.index)) {
                translatedMap[seg.index].orEmpty()
            } else {
                seg.originalText
            }
            if (translated.isBlank()) null else seg.copy(burmeseText = translated)
        }

        val headline = json.optString("thumbnail_headline", "")
            .trim()
            .ifEmpty { "မထင်မှတ်ထားတဲ့ ဇာတ်လမ်းအလှည့်အပြောင်း" }

        val caption = json.optString("tiktok_caption", "")
            .trim()
            .ifEmpty { "အဆုံးထိကြည့်မှ နားလည်မယ့် စိတ်ဝင်စားစရာ ဇာတ်လမ်းလေးပါ" }

        val tagsArr = json.optJSONArray("hashtags") ?: JSONArray()
        val tags = mutableListOf<String>()
        for (i in 0 until tagsArr.length()) {
            val tag = tagsArr.optString(i, "").trim()
            if (tag.isNotEmpty()) {
                tags.add(if (tag.startsWith("#")) tag else "#$tag")
            }
        }
        if (tags.isEmpty()) {
            tags.addAll(
                listOf(
                    "#myanmarrecap",
                    "#movierecapmm",
                    "#storyrecap",
                    "#tiktokmyanmar",
                    "#fyp",
                    "#viralmyanmar"
                )
            )
        }

        return TranslationBundle(
            segments = merged,
            thumbnailHeadline = headline,
            tiktokCaption = caption,
            hashtags = tags
        )
    }

    // -------------------------------------------------------------------------
    // 4. ElevenLabs Free Plan Usage Check & Voiceover Synthesis (Zero Billing)
    // -------------------------------------------------------------------------
    override suspend fun fetchElevenLabsUsage(apiKey: String): ElevenLabsUsageInfo = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            throw ElevenLabsQuotaExhaustedException("ElevenLabs API Key is empty.")
        }

        val subReq = Request.Builder()
            .url("https://api.elevenlabs.io/v1/user/subscription")
            .header("xi-api-key", key)
            .get()
            .build()

        client.newCall(subReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (resp.code == 401 || resp.code == 403) {
                throw ElevenLabsQuotaExhaustedException("ElevenLabs authentication failed (${resp.code}): ${extractErrorMsg(raw)}")
            }
            if (resp.isSuccessful) {
                val json = JSONObject(raw)
                val tier = json.optString("tier", "free").ifBlank { "free" }
                val count = json.optInt("character_count", 0)
                val limit = json.optInt("character_limit", 10_000)
                val status = json.optString("status", "active")
                val remaining = (limit - count).coerceAtLeast(0)
                val exhausted = limit <= 0 || remaining <= 0 || status.equals("disabled", ignoreCase = true)
                return@withContext ElevenLabsUsageInfo(
                    tier = tier,
                    characterCount = count,
                    characterLimit = limit,
                    statusLabel = if (exhausted) "Quota Exhausted ($count/$limit)" else "$remaining / $limit chars left ($tier)",
                    isExhausted = exhausted,
                    isPaidPlan = !tier.equals("free", ignoreCase = true),
                    checkedAtMs = System.currentTimeMillis()
                )
            }
            if (resp.code == 429) {
                throw ElevenLabsQuotaExhaustedException("ElevenLabs rate/quota limit reached (429).")
            }
            throw ProviderTemporarilyUnavailableException("ElevenLabs usage check failed (${resp.code}): ${extractErrorMsg(raw)}")
        }
    }

    override suspend fun synthesizeWithElevenLabsFree(
        text: String,
        language: DetectedLanguage,
        gender: VoiceGender,
        speakingSpeed: Float,
        apiKey: String,
        outputMp3File: File
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Voiceover segment text cannot be empty.")
        }
        if (key.isEmpty()) {
            throw ElevenLabsQuotaExhaustedException("ElevenLabs API key is empty.")
        }

        val voiceCandidates = resolveElevenLabsVoicesFor(key, language, gender)
        val modelId = when (language) {
            DetectedLanguage.MYANMAR -> "eleven_v3"
            DetectedLanguage.AMERICAN_ENGLISH,
            DetectedLanguage.BRITISH_ENGLISH -> "eleven_flash_v2_5"
        }
        val clampedSpeed = speakingSpeed.coerceIn(0.75f, 1.20f)
        val isNormalSpeed = kotlin.math.abs(clampedSpeed - 1.0f) < 0.03f

        val payloadTemplates = buildList {
            if (!isNormalSpeed && language != DetectedLanguage.MYANMAR) {
                add(
                    JSONObject().apply {
                        put("text", cleanText)
                        put("model_id", modelId)
                        put("voice_settings", JSONObject().apply {
                            put("stability", 0.5)
                            put("similarity_boost", 0.78)
                            put("speed", clampedSpeed.toDouble())
                        })
                    }
                )
            }
            add(
                JSONObject().apply {
                    put("text", cleanText)
                    put("model_id", modelId)
                    put("voice_settings", JSONObject().apply {
                        put("stability", 0.5)
                        put("similarity_boost", 0.78)
                    })
                }
            )
            add(
                JSONObject().apply {
                    put("text", cleanText)
                    put("model_id", modelId)
                }
            )
            if (language != DetectedLanguage.MYANMAR) {
                // Fallback to eleven_multilingual_v2 for Free Plan accounts that prefer classic English model
                add(
                    JSONObject().apply {
                        put("text", cleanText)
                        put("model_id", "eleven_multilingual_v2")
                    }
                )
            }
        }

        var lastError: Exception? = null
        for (voiceId in voiceCandidates) {
            for (payload in payloadTemplates) {
                val req = Request.Builder()
                    .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId")
                    .header("xi-api-key", key)
                    .header("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                try {
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val bytes = resp.body?.bytes()
                                ?: throw ProviderTemporarilyUnavailableException("ElevenLabs returned empty audio")
                            if (bytes.isEmpty()) {
                                throw ProviderTemporarilyUnavailableException("ElevenLabs returned 0 bytes")
                            }
                            FileOutputStream(outputMp3File).use { it.write(bytes) }
                            return@withContext voiceId
                        }

                        val errBody = resp.body?.string().orEmpty()
                        val errMsg = extractErrorMsg(errBody)
                        val lowerErr = (errBody + " " + errMsg).lowercase(Locale.US)

                        when {
                            resp.code == 401 || resp.code == 402 || resp.code == 429 ||
                                lowerErr.contains("quota_exceeded") ||
                                lowerErr.contains("character_limit") ||
                                lowerErr.contains("insufficient_quota") ||
                                lowerErr.contains("credit") ||
                                lowerErr.contains("exceeds your quota") -> {
                                throw ElevenLabsQuotaExhaustedException("ElevenLabs Free quota/auth limit (${resp.code}): $errMsg")
                            }
                            lowerErr.contains("unsupported_language") ||
                                lowerErr.contains("invalid_parameters") && lowerErr.contains("text") -> {
                                throw InvalidVoiceInputException("ElevenLabs invalid input (${resp.code}): $errMsg")
                            }
                            resp.code in 500..599 -> {
                                lastError = ProviderTemporarilyUnavailableException("ElevenLabs server error (${resp.code}): $errMsg")
                            }
                            else -> {
                                lastError = IllegalStateException("ElevenLabs TTS error (${resp.code}): $errMsg")
                            }
                        }
                    }
                } catch (e: ElevenLabsQuotaExhaustedException) {
                    throw e
                } catch (e: InvalidVoiceInputException) {
                    throw e
                } catch (io: IOException) {
                    lastError = ProviderTemporarilyUnavailableException("ElevenLabs network unavailable: ${io.message}", io)
                }
            }
        }
        throw lastError ?: ProviderTemporarilyUnavailableException("ElevenLabs Free TTS failed")
    }

    suspend fun synthesizeElevenLabsVoiceover(
        text: String,
        apiKey: String,
        outputMp3File: File
    ) {
        synthesizeWithElevenLabsFree(
            text = text,
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.FEMALE,
            speakingSpeed = 1.0f,
            apiKey = apiKey,
            outputMp3File = outputMp3File
        )
    }

    private fun resolveElevenLabsVoicesFor(
        apiKey: String,
        language: DetectedLanguage,
        gender: VoiceGender
    ): List<String> {
        val cacheKey = "$apiKey|${language.name}|${gender.name}"
        cachedVoiceIdByKey[cacheKey]?.let { cached ->
            return listOf(cached, defaultElevenLabsFallbackVoice(language, gender)).distinct()
        }

        if (language == DetectedLanguage.MYANMAR) {
            val myanmarId = resolveElevenLabsMyanmarVoiceId(apiKey, gender)
            cachedVoiceIdByKey[cacheKey] = myanmarId
            return listOf(myanmarId, "EXAVITQu4vr4xnSDxMaL").distinct()
        }

        // Native English pre-made voices available on ElevenLabs Free Plan:
        // US Female: Sarah (EXAVITQu4vr4xnSDxMaL), Rachel (21m00Tcm4TlvDq8ikWAM)
        // US Male: Brian (nPczCjzI2devNBz1zQrb), Adam (pNInz6obpgDQGcFmaJgB)
        // UK Female: Alice (Xb7hH8MSUJpSbSDYk0k2), Dorothy (ThT5KcBeYPX3keUQqHPh)
        // UK Male: George (JBFqnCBsd6RMkjVDRZtx), Daniel (onwK4e9ZLuTAKqWW03F9)
        val preferredIds = when (language) {
            DetectedLanguage.AMERICAN_ENGLISH -> when (gender) {
                VoiceGender.FEMALE -> listOf("EXAVITQu4vr4xnSDxMaL", "21m00Tcm4TlvDq8ikWAM")
                VoiceGender.MALE -> listOf("nPczCjzI2devNBz1zQrb", "pNInz6obpgDQGcFmaJgB")
            }
            DetectedLanguage.BRITISH_ENGLISH -> when (gender) {
                VoiceGender.FEMALE -> listOf("Xb7hH8MSUJpSbSDYk0k2", "ThT5KcBeYPX3keUQqHPh")
                VoiceGender.MALE -> listOf("JBFqnCBsd6RMkjVDRZtx", "onwK4e9ZLuTAKqWW03F9")
            }
            DetectedLanguage.MYANMAR -> listOf("EXAVITQu4vr4xnSDxMaL")
        }

        // Check user's available account voices so we only pick voices actually accessible on Free Plan
        val accountIds = cachedAccountVoiceIdsByKey[apiKey] ?: runCatching {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices")
                .header("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) emptySet()
                else {
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("voices") ?: JSONArray()
                    buildSet {
                        for (i in 0 until arr.length()) {
                            arr.optJSONObject(i)?.optString("voice_id")?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                }
            }
        }.getOrDefault(emptySet()).also {
            if (it.isNotEmpty()) cachedAccountVoiceIdsByKey[apiKey] = it
        }

        val matching = preferredIds.filter { accountIds.isEmpty() || accountIds.contains(it) }
        val resolved = (matching + preferredIds + accountIds.take(2)).distinct()
        resolved.firstOrNull()?.let { cachedVoiceIdByKey[cacheKey] = it }
        return resolved
    }

    private fun defaultElevenLabsFallbackVoice(language: DetectedLanguage, gender: VoiceGender): String {
        return when (language) {
            DetectedLanguage.AMERICAN_ENGLISH -> if (gender == VoiceGender.MALE) "nPczCjzI2devNBz1zQrb" else "EXAVITQu4vr4xnSDxMaL"
            DetectedLanguage.BRITISH_ENGLISH -> if (gender == VoiceGender.MALE) "JBFqnCBsd6RMkjVDRZtx" else "Xb7hH8MSUJpSbSDYk0k2"
            DetectedLanguage.MYANMAR -> "EXAVITQu4vr4xnSDxMaL"
        }
    }

    private fun resolveElevenLabsMyanmarVoiceId(apiKey: String, gender: VoiceGender): String {
        val searchName = if (gender == VoiceGender.FEMALE) "Su" else ""
        // 1. Check user's own ElevenLabs Voices for "Su" (female) or Burmese voice matching gender
        runCatching {
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices")
                .header("xi-api-key", apiKey)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val raw = resp.body?.string().orEmpty()
                    val arr = JSONObject(raw).optJSONArray("voices") ?: JSONArray()
                    val best = pickBestBurmeseVoice(arr, gender)
                    if (best != null) {
                        return best.first
                    }
                }
            }
        }

        // 2. Search ElevenLabs Shared Voice Library (Free library lookup; never triggers paid billing)
        val searchUrls = buildList {
            if (searchName.isNotEmpty()) {
                add("https://api.elevenlabs.io/v1/shared-voices?search=${URLEncoder.encode(searchName, "UTF-8")}&language=my&page_size=25")
            }
            add("https://api.elevenlabs.io/v1/shared-voices?language=my&page_size=30")
            if (searchName.isNotEmpty()) {
                add("https://api.elevenlabs.io/v1/shared-voices?search=${URLEncoder.encode(searchName, "UTF-8")}&page_size=25")
            }
        }
        for (url in searchUrls) {
            runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("xi-api-key", apiKey)
                    .get()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val raw = resp.body?.string().orEmpty()
                        val arr = JSONObject(raw).optJSONArray("voices") ?: JSONArray()
                        val best = pickBestBurmeseVoice(arr, gender)
                        if (best != null) {
                            val (voiceId, publicOwnerId) = best
                            if (!publicOwnerId.isNullOrBlank()) {
                                addSharedVoiceToAccount(apiKey, publicOwnerId, voiceId, if (gender == VoiceGender.FEMALE) "Su" else "Myanmar Voice")
                            }
                            return voiceId
                        }
                    }
                }
            }
        }

        return "EXAVITQu4vr4xnSDxMaL"
    }

    private fun pickBestBurmeseVoice(arr: JSONArray, desiredGender: VoiceGender): Pair<String, String?>? {
        var bestScore = -1
        var bestVoiceId: String? = null
        var bestOwnerId: String? = null

        for (i in 0 until arr.length()) {
            val v = arr.optJSONObject(i) ?: continue
            val vid = v.optString("voice_id", "").trim()
            if (vid.isEmpty()) continue
            val name = v.optString("name", "").trim()
            val lowerName = name.lowercase(Locale.US)
            val labels = v.optJSONObject("labels")
            val lang = (v.optString("language", "") + " " + (labels?.optString("language", "") ?: "")).lowercase(Locale.US)
            val genderStr = (v.optString("gender", "") + " " + (labels?.optString("gender", "") ?: "")).lowercase(Locale.US)
            val desc = v.optString("description", "").lowercase(Locale.US)

            val isBurmese = lang.contains("my") || lang.contains("burm") || lang.contains("myanmar") ||
                desc.contains("burmese") || desc.contains("myanmar") || lowerName.contains("burmese")
            val isSuExact = lowerName == "su" || lowerName.startsWith("su ") || lowerName.startsWith("su-") || lowerName.startsWith("su_")
            val matchesGender = when (desiredGender) {
                VoiceGender.FEMALE -> genderStr.contains("female") || isSuExact
                VoiceGender.MALE -> genderStr.contains("male") && !genderStr.contains("female")
            }

            var score = 0
            if (desiredGender == VoiceGender.FEMALE && isSuExact && isBurmese) score += 120
            else if (desiredGender == VoiceGender.FEMALE && isSuExact) score += 70
            else if (isBurmese && matchesGender) score += 60
            else if (isBurmese) score += 20

            if (score > bestScore && score >= 20) {
                bestScore = score
                bestVoiceId = vid
                bestOwnerId = v.optString("public_owner_id", "").takeIf { it.isNotBlank() }
            }
        }
        return bestVoiceId?.let { it to bestOwnerId }
    }

    private fun addSharedVoiceToAccount(
        apiKey: String,
        publicOwnerId: String,
        voiceId: String,
        newName: String
    ) {
        runCatching {
            val payload = JSONObject().put("new_name", newName).toString()
            val req = Request.Builder()
                .url("https://api.elevenlabs.io/v1/voices/add/$publicOwnerId/$voiceId")
                .header("xi-api-key", apiKey)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(req).execute().close()
        }
    }

    // -------------------------------------------------------------------------
    // 5. Voiceover Synthesis: Microsoft Edge TTS Free (English US/UK & Myanmar)
    // -------------------------------------------------------------------------
    override suspend fun synthesizeWithEdgeTtsFree(
        text: String,
        voice: EdgeVoiceOption,
        speakingSpeed: Float,
        outputMp3File: File
    ): String = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Empty subtitle segment for Edge TTS")
        }

        val edgeVersions = listOf(
            "143" to "143.0.3650.75",
            "140" to "140.0.3485.54",
            "134" to "134.0.3124.66"
        )

        val shortVoiceName = voice.id.removePrefix("${voice.locale}-")
        val canonicalVoiceName = "Microsoft Server Speech Text to Speech Voice (${voice.locale}, $shortVoiceName)"
        val ratePercent = ((speakingSpeed.coerceIn(0.75f, 1.35f) - 1.0f) * 100f).roundToInt()
        val rateStr = if (ratePercent >= 0) "+$ratePercent%" else "$ratePercent%"

        var lastError: Exception? = null
        for ((major, fullVersion) in edgeVersions) {
            for (attempt in 0 until 2) {
                try {
                    val bytes = synthesizeEdgeTtsSingleAttempt(
                        text = cleanText,
                        locale = voice.locale,
                        canonicalVoiceName = canonicalVoiceName,
                        rateStr = rateStr,
                        edgeMajorVersion = major,
                        chromiumFullVersion = fullVersion
                    )
                    FileOutputStream(outputMp3File).use { it.write(bytes) }
                    return@withContext voice.id
                } catch (err: EdgeTtsClockSkewException) {
                    lastError = err
                    continue
                } catch (err: Exception) {
                    lastError = err
                    break
                }
            }
        }
        throw lastError ?: ProviderTemporarilyUnavailableException("Edge TTS Free connection failed")
    }

    suspend fun synthesizeEdgeTtsUniversal(
        text: String,
        outputMp3File: File
    ) {
        synthesizeWithEdgeTtsFree(
            text = text,
            voice = com.example.model.EdgeVoiceCatalog.myanmarVoices[0],
            speakingSpeed = 1.0f,
            outputMp3File = outputMp3File
        )
    }

    private class EdgeTtsClockSkewException(message: String) : IllegalStateException(message)

    private suspend fun synthesizeEdgeTtsSingleAttempt(
        text: String,
        locale: String,
        canonicalVoiceName: String,
        rateStr: String,
        edgeMajorVersion: String,
        chromiumFullVersion: String
    ): ByteArray {
        val trustedToken = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val muid = UUID.randomUUID().toString().replace("-", "").uppercase(Locale.US)
        val secMsGec = generateEdgeSecMsGec(trustedToken, edgeClockSkewSec)
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$trustedToken" +
            "&Sec-MS-GEC=$secMsGec" +
            "&Sec-MS-GEC-Version=1-$chromiumFullVersion" +
            "&ConnectionId=$connectionId"

        val audioBuffer = ByteArrayOutputStream()
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val timestamp = edgeIsoTimestamp(edgeClockSkewSec)
        val escapedText = escapeXml(text)

        val configMsg = "X-Timestamp:$timestamp\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            """{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"audio-24khz-48kbitrate-mono-mp3"}}}}"""

        val ssmlMsg = "X-RequestId:$requestId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:$timestamp\r\n" +
            "Path:ssml\r\n\r\n" +
            "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$locale'>" +
            "<voice name='$canonicalVoiceName'>" +
            "<prosody pitch='+0Hz' rate='$rateStr' volume='+0%'>$escapedText</prosody>" +
            "</voice></speak>"

        withTimeout(30_000L) {
            suspendCancellableCoroutine<Unit> { cont ->
                val req = Request.Builder()
                    .url(url)
                    .header("Pragma", "no-cache")
                    .header("Cache-Control", "no-cache")
                    .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .header("Cookie", "muid=$muid;")
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$edgeMajorVersion.0.0.0 Safari/537.36 Edg/$edgeMajorVersion.0.0.0"
                    )
                    .build()

                val ws = wsClient.newWebSocket(req, object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        webSocket.send(configMsg)
                        webSocket.send(ssmlMsg)
                    }

                    override fun onMessage(webSocket: WebSocket, textMsg: String) {
                        if (textMsg.contains("Path:turn.end")) {
                            webSocket.close(1000, "Done")
                            if (cont.isActive) cont.resume(Unit)
                        }
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        val data = bytes.toByteArray()
                        if (data.size < 2) return
                        val headerLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                        val audioStart = 2 + headerLen
                        if (audioStart < data.size) {
                            val headerText = String(data, 2, headerLen, Charsets.UTF_8)
                            if (headerText.contains("Path:audio")) {
                                synchronized(audioBuffer) {
                                    audioBuffer.write(data, audioStart, data.size - audioStart)
                                }
                            }
                        }
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(code, reason)
                        val hasAudio = synchronized(audioBuffer) { audioBuffer.size() > 0 }
                        if (cont.isActive) {
                            if (hasAudio) cont.resume(Unit)
                            else cont.resumeWithException(ProviderTemporarilyUnavailableException("Edge TTS closed ($code): $reason"))
                        }
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        val hasAudio = synchronized(audioBuffer) { audioBuffer.size() > 0 }
                        if (cont.isActive) {
                            if (hasAudio) cont.resume(Unit)
                            else cont.resumeWithException(ProviderTemporarilyUnavailableException("Edge TTS closed ($code): $reason"))
                        }
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        Log.e("EdgeTTS", "WebSocket error (${response?.code}): ${t.message}", t)
                        if (cont.isActive) {
                            if (response?.code == 403) {
                                val dateHeader = response.header("Date")
                                val parsedSkew = parseServerClockSkewSec(dateHeader)
                                if (parsedSkew != null && kotlin.math.abs(parsedSkew - edgeClockSkewSec) > 5L) {
                                    edgeClockSkewSec = parsedSkew
                                    cont.resumeWithException(
                                        EdgeTtsClockSkewException("Edge TTS clock synced (${parsedSkew}s), retrying...")
                                    )
                                    return
                                }
                            }
                            cont.resumeWithException(
                                ProviderTemporarilyUnavailableException("Edge TTS connection failed: ${t.message}", t)
                            )
                        }
                    }
                })

                cont.invokeOnCancellation {
                    ws.cancel()
                }
            }
        }

        val outBytes = synchronized(audioBuffer) { audioBuffer.toByteArray() }
        if (outBytes.isEmpty()) {
            throw ProviderTemporarilyUnavailableException("Edge TTS Free returned empty audio")
        }
        return outBytes
    }

    private fun parseServerClockSkewSec(httpDateHeader: String?): Long? {
        if (httpDateHeader.isNullOrBlank()) return null
        return runCatching {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
            val serverMs = fmt.parse(httpDateHeader)?.time ?: return@runCatching null
            (serverMs - System.currentTimeMillis()) / 1000L
        }.getOrNull()
    }

    private fun generateEdgeSecMsGec(trustedToken: String, skewSec: Long): String {
        val unixSec = (System.currentTimeMillis() / 1000L) + skewSec
        var ticks = unixSec + 11644473600L
        ticks -= (ticks % 300L)
        ticks *= 10_000_000L
        val strToHash = "${ticks}$trustedToken"
        val digest = MessageDigest.getInstance("SHA-256").digest(strToHash.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun edgeIsoTimestamp(skewSec: Long): String {
        val sdf = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(System.currentTimeMillis() + skewSec * 1000L))
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun extractErrorMsg(raw: String): String {
        return try {
            val json = JSONObject(raw)
            json.optJSONObject("error")?.optString("message")
                ?: json.optString("detail").takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(180)
        } catch (_: Exception) {
            raw.take(180)
        }
    }
}
