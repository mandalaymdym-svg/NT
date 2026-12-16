package com.example.network

import android.util.Base64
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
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

    // -------------------------------------------------------------------------
    // 1. Provider Connection Tests (No Gemini, Free Plan Verification Only)
    // -------------------------------------------------------------------------
    suspend fun testGroqConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("Key is empty")
        val req = Request.Builder()
            .url("https://api.groq.com/openai/v1/models")
            .header("Authorization", "Bearer $key")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Groq (${resp.code}): ${extractErrorMsg(raw)}")
            }
            val count = JSONObject(raw).optJSONArray("data")?.length() ?: 0
            "Connected ($count models available)"
        }
    }

    suspend fun testAssemblyAiConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("Key is empty")
        val req = Request.Builder()
            .url("https://api.assemblyai.com/v2/transcript?limit=1")
            .header("Authorization", key)
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AssemblyAI (${resp.code}): ${extractErrorMsg(raw)}")
            }
            "Connected (Free tier ready)"
        }
    }

    // -------------------------------------------------------------------------
    // 2. Speech-to-Text: AssemblyAI (Speaker Detection + Utterance & Word Timestamps)
    // -------------------------------------------------------------------------
    suspend fun transcribeWithAssemblyAi(
        audioFile: File,
        apiKey: String,
        onStatus: (String) -> Unit = {}
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalStateException("AssemblyAI API Key is missing.")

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

        onStatus("Starting AssemblyAI transcription with speaker & utterance timestamps...")
        val createPayload = JSONObject().apply {
            put("audio_url", uploadUrl)
            put("speaker_labels", true)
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

        var completedJson: JSONObject? = null
        for (attempt in 0 until 120) {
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
                    completedJson = statusObj
                    break
                }
                "error" -> {
                    throw IllegalStateException("AssemblyAI transcription error: ${statusObj.optString("error")}")
                }
            }
        }
        val completed = completedJson ?: throw IllegalStateException("AssemblyAI transcription timed out")

        val segments = mutableListOf<TranscriptSegment>()

        // Prefer utterance-level timestamps with internal speaker IDs
        val utterances = completed.optJSONArray("utterances")
        if (utterances != null && utterances.length() > 0) {
            for (i in 0 until utterances.length()) {
                val u = utterances.getJSONObject(i)
                val text = u.optString("text", "").trim()
                if (text.isEmpty()) continue
                val startMs = u.optLong("start", 0L).coerceAtLeast(0L)
                val endMs = u.optLong("end", startMs + 1500L)
                val speaker = u.optString("speaker", "").takeIf { it.isNotBlank() }

                // Split overly long utterances (>6s) using word-level timestamps so subtitles & VO stay crisp
                val words = u.optJSONArray("words")
                if (endMs - startMs > 6500L && words != null && words.length() > 4) {
                    splitWordsIntoTimedSegments(words, speaker, segments)
                } else {
                    segments.add(
                        TranscriptSegment(
                            index = segments.size,
                            startMs = startMs,
                            endMs = maxOf(endMs, startMs + 600L),
                            originalText = text,
                            speakerLabel = speaker
                        )
                    )
                }
            }
        }

        // Fallback to /sentences if utterances were unavailable
        if (segments.isEmpty()) {
            onStatus("Fetching sentence timestamps from AssemblyAI...")
            val sentencesReq = Request.Builder()
                .url("https://api.assemblyai.com/v2/transcript/$transcriptId/sentences")
                .header("Authorization", key)
                .get()
                .build()
            client.newCall(sentencesReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("sentences") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val s = arr.getJSONObject(i)
                        val text = s.optString("text", "").trim()
                        if (text.isNotEmpty()) {
                            val start = s.optLong("start", 0L).coerceAtLeast(0L)
                            val end = s.optLong("end", start + 1500L)
                            segments.add(
                                TranscriptSegment(
                                    index = segments.size,
                                    startMs = start,
                                    endMs = maxOf(end, start + 600L),
                                    originalText = text,
                                    speakerLabel = s.optString("speaker", "").takeIf { it.isNotBlank() }
                                )
                            )
                        }
                    }
                }
            }
        }

        // Final fallback to top-level words
        if (segments.isEmpty()) {
            val words = completed.optJSONArray("words")
            if (words != null && words.length() > 0) {
                splitWordsIntoTimedSegments(words, null, segments)
            } else {
                val text = completed.optString("text", "").trim()
                if (text.isNotEmpty()) {
                    segments.add(TranscriptSegment(0, 0L, 4000L, text))
                }
            }
        }
        segments
    }

    private fun splitWordsIntoTimedSegments(
        words: JSONArray,
        speaker: String?,
        outSegments: MutableList<TranscriptSegment>
    ) {
        if (words.length() == 0) return
        var chunkStart = words.getJSONObject(0).optLong("start", 0L).coerceAtLeast(0L)
        var chunkEnd = chunkStart
        val sb = StringBuilder()
        for (i in 0 until words.length()) {
            val w = words.getJSONObject(i)
            val wText = w.optString("text", "").trim()
            if (wText.isEmpty()) continue
            val wStart = w.optLong("start", chunkEnd).coerceAtLeast(0L)
            val wEnd = w.optLong("end", wStart + 300L)
            val shouldFlush = sb.isNotEmpty() && (
                (wEnd - chunkStart > 4500L) ||
                    (sb.length > 65) ||
                    (wStart - chunkEnd > 900L)
                )
            if (shouldFlush) {
                outSegments.add(
                    TranscriptSegment(
                        index = outSegments.size,
                        startMs = chunkStart,
                        endMs = maxOf(chunkEnd, chunkStart + 600L),
                        originalText = sb.toString().trim(),
                        speakerLabel = speaker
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
            outSegments.add(
                TranscriptSegment(
                    index = outSegments.size,
                    startMs = chunkStart,
                    endMs = maxOf(chunkEnd, chunkStart + 600L),
                    originalText = sb.toString().trim(),
                    speakerLabel = speaker
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 3. Natural Everyday Spoken Burmese Localization + TikTok Metadata (Groq)
    // -------------------------------------------------------------------------
    suspend fun translateAndGenerateMetadataWithGroq(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): TranslationBundle = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val prompt = buildTranslationPrompt(segments, durationMs)
        val rawContent = executeGroqWithModelFallback(
            apiKey = key,
            systemPrompt = "You are a native Burmese movie recap scriptwriter. Localize movie dialogue into natural, everyday spoken Myanmar Unicode. Never include speaker labels. Always output valid JSON only.",
            userPrompt = prompt,
            useJsonMode = true
        )
        parseTranslationBundle(rawContent, segments)
    }

    /**
     * Intelligent concise localization when a Burmese segment's measured TTS duration exceeds its
     * original dialogue window beyond natural speed bounds.
     */
    suspend fun condenseBurmeseSegmentForWindow(
        segment: TranscriptSegment,
        maxWindowSec: Double,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Original line: "${segment.originalText}"
            Current Burmese translation: "${segment.burmeseText}"
            Available time window: ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.

            Rewrite the Burmese line so it keeps the exact same meaning and emotion, sounds like natural everyday spoken Myanmar Unicode, has NO speaker labels, and is short enough to be spoken comfortably in ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.
            Return strictly JSON: { "burmese": "..." }
        """.trimIndent()

        val raw = executeGroqWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = "You condense Burmese movie dialogue concisely while preserving natural everyday spoken meaning. Return valid JSON only.",
            userPrompt = prompt,
            useJsonMode = true
        )
        val json = JSONObject(extractJsonObjectText(raw))
        json.optString("burmese", segment.burmeseText).trim().ifEmpty { segment.burmeseText }
    }

    /**
     * Uses Groq Vision to evaluate extracted movie frames alongside story context and pick the most
     * visually compelling representative frame for the 9:16 thumbnail.
     */
    suspend fun selectBestThumbnailFrameWithGroqVision(
        frameFiles: List<File>,
        storyContext: String,
        apiKey: String
    ): Int = withContext(Dispatchers.IO) {
        if (frameFiles.isEmpty()) return@withContext 0
        val key = apiKey.trim()
        if (key.isEmpty()) return@withContext 0

        val contentParts = JSONArray().apply {
            put(JSONObject().apply {
                put("type", "text")
                put(
                    "text",
                    """
                    Story recap context: ${storyContext.take(600)}
                    Below are ${frameFiles.size} frames indexed 0 to ${frameFiles.lastIndex} extracted from this movie.
                    Select the single most dramatic, clear, expressive, and non-blurry frame to use as the 9:16 TikTok movie recap thumbnail background.
                    Return strictly valid JSON: { "best_index": 0, "reason": "..." }
                    """.trimIndent()
                )
            })
            frameFiles.forEachIndexed { idx, file ->
                val bytes = file.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                put(JSONObject().apply {
                    put("type", "text")
                    put("text", "Frame index $idx:")
                })
                put(JSONObject().apply {
                    put("type", "image_url")
                    put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$b64"))
                })
            }
        }

        val visionModels = listOf(
            "meta-llama/llama-4-scout-17b-16e-instruct",
            "meta-llama/llama-4-maverick-17b-128e-instruct"
        )
        for (model in visionModels) {
            val payload = JSONObject().apply {
                put("model", model)
                put("temperature", 0.2)
                put("response_format", JSONObject().put("type", "json_object"))
                put("messages", JSONArray().apply {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("content", contentParts)
                    })
                })
            }
            val req = Request.Builder()
                .url("https://api.groq.com/openai/v1/chat/completions")
                .header("Authorization", "Bearer $key")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()
            val res = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val raw = resp.body?.string().orEmpty()
                        throw IllegalStateException("Groq Vision (${resp.code}): ${extractErrorMsg(raw)}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    val text = JSONObject(raw)
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                    val idx = JSONObject(extractJsonObjectText(text)).optInt("best_index", -1)
                    if (idx in frameFiles.indices) idx else -1
                }
            }
            val picked = res.getOrNull()
            if (picked != null && picked in frameFiles.indices) {
                return@withContext picked
            }
        }
        0
    }

    private fun executeGroqWithModelFallback(
        apiKey: String,
        systemPrompt: String,
        userPrompt: String,
        useJsonMode: Boolean
    ): String {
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

            val result = tryGroqChatCompletion(apiKey, modelId, systemPrompt, userPrompt, useJsonMode)
            if (result.isSuccess) return result.getOrThrow()

            val err = result.exceptionOrNull()!!
            lastError = err as? Exception ?: IllegalStateException(err.message)
            val msg = err.message.orEmpty()

            if (msg.contains("(400)") && useJsonMode && !msg.contains("model", ignoreCase = true)) {
                val retryNoJson = tryGroqChatCompletion(apiKey, modelId, systemPrompt, userPrompt, false)
                if (retryNoJson.isSuccess) return retryNoJson.getOrThrow()
            }

            if (msg.contains("(401)") || msg.contains("(403)") || msg.contains("(429)")) {
                throw lastError
            }

            if (!discoveredAccountModels && (msg.contains("(404)") || msg.contains("does not exist", ignoreCase = true))) {
                discoveredAccountModels = true
                fetchAvailableGroqChatModels(apiKey).forEach { avail ->
                    if (!triedModels.contains(avail)) queue.addLast(avail)
                }
            }
        }
        throw lastError ?: IllegalStateException("Groq LLM request failed")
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
            put("temperature", 0.42)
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
                }.sortedByDescending { m ->
                    val l = m.lowercase(Locale.US)
                    when {
                        l.contains("70b") || l.contains("120b") -> 5
                        l.contains("maverick") || l.contains("32b") -> 4
                        l.contains("llama-4") || l.contains("qwen") -> 3
                        else -> 1
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun buildTranslationPrompt(
        segments: List<TranscriptSegment>,
        durationMs: Long
    ): String {
        val segArray = JSONArray()
        segments.forEach { seg ->
            segArray.put(JSONObject().apply {
                put("index", seg.index)
                put("speaker_context", seg.speakerLabel ?: "narrator")
                put("start_sec", String.format(Locale.US, "%.2f", seg.startMs / 1000.0))
                put("end_sec", String.format(Locale.US, "%.2f", seg.endMs / 1000.0))
                put("duration_sec", String.format(Locale.US, "%.2f", (seg.endMs - seg.startMs) / 1000.0))
                put("text", seg.originalText)
            })
        }
        return """
            Video total duration: ${String.format(Locale.US, "%.1f", durationMs / 1000.0)} seconds.

            Localize each dialogue segment into natural, everyday spoken Burmese (နေ့စဉ်သုံး မြန်မာစကား):
            - Preserve exact meaning, character relationships (using speaker_context internally), dialogue chronology, and emotion.
            - NEVER translate word-by-word, NEVER sound bookish or robotic, and NEVER invent events or dialogue.
            - NEVER output "Speaker A", "Speaker B", "Speaker 1", headings, or brackets like [Music].
            - Use pure Myanmar Unicode script (never Zawgyi).
            - Keep each Burmese line concise so it fits naturally within its duration_sec window.
            - Also create:
              1. "thumbnail_headline": Engaging Burmese story title (5-9 words) based strictly on this movie story.
              2. "tiktok_caption": Natural Burmese 2-3 line engaging TikTok recap caption based strictly on this movie.
              3. "hashtags": 8-10 story-relevant hashtags (no unrelated generic spam tags).

            Input segments JSON:
            $segArray

            Return strictly valid JSON:
            {
              "segments": [{ "index": 0, "burmese": "..." }],
              "thumbnail_headline": "...",
              "tiktok_caption": "...",
              "hashtags": ["#tag1", "#tag2"]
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
            val mm = item.optString("burmese", "")
                .replace(Regex("^(Speaker\\s*[A-Z0-9]+\\s*:?\\s*)", RegexOption.IGNORE_CASE), "")
                .trim()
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
            tags.addAll(listOf("#myanmarrecap", "#movierecapmm", "#burmeserecap", "#storyrecap"))
        }

        return TranslationBundle(
            segments = merged,
            thumbnailHeadline = headline,
            tiktokCaption = caption,
            hashtags = tags
        )
    }

    // -------------------------------------------------------------------------
    // 4. ElevenLabs Free Plan Quota & Consistent Female Voice Synthesis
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
                throw ElevenLabsQuotaExhaustedException("ElevenLabs free quota/rate limit reached (429).")
            }
            throw ProviderTemporarilyUnavailableException("ElevenLabs check failed (${resp.code}): ${extractErrorMsg(raw)}")
        }
    }

    override suspend fun synthesizeWithElevenLabsFree(
        text: String,
        language: DetectedLanguage,
        gender: VoiceGender,
        preferredVoiceId: String,
        speakingSpeed: Float,
        apiKey: String,
        outputMp3File: File
    ): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val cleanText = text.trim()
        if (cleanText.isEmpty()) throw InvalidVoiceInputException("Voiceover segment text cannot be empty.")
        if (key.isEmpty()) throw ElevenLabsQuotaExhaustedException("ElevenLabs API key is empty.")

        // Always use the consistent selected adult female voice ID across all segments
        val voiceId = preferredVoiceId.ifBlank { "EXAVITQu4vr4xnSDxMaL" }
        val modelId = "eleven_multilingual_v2"
        val clampedSpeed = speakingSpeed.coerceIn(0.80f, 1.20f)
        val isNormalSpeed = kotlin.math.abs(clampedSpeed - 1.0f) < 0.03f

        val payloadTemplates = buildList {
            if (!isNormalSpeed) {
                add(JSONObject().apply {
                    put("text", cleanText)
                    put("model_id", modelId)
                    put("voice_settings", JSONObject().apply {
                        put("stability", 0.52)
                        put("similarity_boost", 0.80)
                        put("speed", clampedSpeed.toDouble())
                    })
                })
            }
            add(JSONObject().apply {
                put("text", cleanText)
                put("model_id", modelId)
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.52)
                    put("similarity_boost", 0.80)
                })
            })
        }

        var lastError: Exception? = null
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
                            (lowerErr.contains("invalid_parameters") && lowerErr.contains("text")) -> {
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
        throw lastError ?: ProviderTemporarilyUnavailableException("ElevenLabs Free TTS failed")
    }

    // -------------------------------------------------------------------------
    // 5. Voiceover Synthesis: Edge TTS Universal Free (my-MM-NilarNeural)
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
        throw lastError ?: ProviderTemporarilyUnavailableException("Edge TTS Universal connection failed")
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
                        Log.e("EdgeTTS", "WebSocket error (${response?.code}): ${t.message}")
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
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(strToHash.toByteArray(Charsets.US_ASCII))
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
