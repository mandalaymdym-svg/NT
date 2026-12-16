package com.example.network

import android.util.Base64
import com.example.audio.InvalidVoiceInputException
import com.example.audio.VoiceProviderUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.model.TranscriptSegment
import com.example.model.VoiceGender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
import java.util.concurrent.TimeUnit

class RecapApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .callTimeout(90, TimeUnit.SECONDS)
        .build()
) : VoiceSynthesizerGateway {

    // -------------------------------------------------------------------------
    // 1. Provider Connection Checks (Groq + AssemblyAI)
    // -------------------------------------------------------------------------
    suspend fun testGroqConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("Groq API Key ထည့်သွင်းထားခြင်း မရှိပါ။")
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
            "ချိတ်ဆက်ပြီး ($count models)"
        }
    }

    suspend fun testAssemblyAiConnection(apiKey: String): String = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isEmpty()) throw IllegalArgumentException("AssemblyAI API Key ထည့်သွင်းထားခြင်း မရှိပါ။")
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
            "ချိတ်ဆက်ပြီး (အသင့်ဖြစ်သည်)"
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
        if (key.isEmpty()) {
            throw IllegalStateException("AssemblyAI API Key မရှိသေးပါ။ Backend .env သို့မဟုတ် Secure Vault တွင် ထည့်သွင်းပါ။")
        }

        onStatus("AssemblyAI သို့ အသံဖိုင် (${audioFile.length() / 1024} KB) ပေးပို့နေသည်...")
        val uploadReq = Request.Builder()
            .url("https://api.assemblyai.com/v2/upload")
            .header("Authorization", key)
            .post(audioFile.asRequestBody("application/octet-stream".toMediaType()))
            .build()

        val uploadUrl = client.newCall(uploadReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("AssemblyAI Upload မအောင်မြင်ပါ (${resp.code}): ${extractErrorMsg(raw)}")
            }
            JSONObject(raw).getString("upload_url")
        }

        onStatus("စကားပြောချိန်နှင့် Dialogue များ စတင်ဖတ်ရှုနေသည်...")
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
                throw IllegalStateException("AssemblyAI Transcript မအောင်မြင်ပါ (${resp.code}): ${extractErrorMsg(raw)}")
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
                    throw IllegalStateException("AssemblyAI Poll အမှား (${resp.code}): ${extractErrorMsg(raw)}")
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

        val segments = mutableListOf<TranscriptSegment>()
        val utterances = completed.optJSONArray("utterances")
        if (utterances != null && utterances.length() > 0) {
            for (i in 0 until utterances.length()) {
                val u = utterances.getJSONObject(i)
                val text = u.optString("text", "").trim()
                if (text.isEmpty()) continue
                val startMs = u.optLong("start", 0L).coerceAtLeast(0L)
                val endMs = u.optLong("end", startMs + 1500L)
                val speaker = u.optString("speaker", "").takeIf { it.isNotBlank() }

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

        if (segments.isEmpty()) {
            onStatus("စာကြောင်းအချိန်မှတ်တမ်းများ ရယူနေသည်...")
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
    // 3. Natural Everyday Spoken Myanmar Unicode Localization (Groq ONLY)
    // -------------------------------------------------------------------------
    suspend fun translateDialogueWithGroq(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        apiKey: String
    ): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        val prompt = buildTranslationPrompt(segments, durationMs)
        val rawContent = executeGroqWithModelFallback(
            apiKey = key,
            systemPrompt = "You are a native Burmese movie dialogue translator. Translate dialogue into natural, everyday spoken Myanmar Unicode. Never output speaker labels. Output valid JSON only.",
            userPrompt = prompt,
            useJsonMode = true
        )
        parseTranslatedSegments(rawContent, segments)
    }

    suspend fun condenseBurmeseSegmentForWindow(
        segment: TranscriptSegment,
        maxWindowSec: Double,
        apiKey: String
    ): String = withContext(Dispatchers.IO) {
        val prompt = """
            Original line: "${segment.originalText}"
            Current Burmese translation: "${segment.burmeseText}"
            Available time window: ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.

            Rewrite the Burmese line so it keeps the exact meaning and emotion, sounds like natural everyday spoken Myanmar Unicode, has NO speaker labels, and fits cleanly within ${String.format(Locale.US, "%.2f", maxWindowSec)} seconds.
            Return strictly JSON: { "burmese": "..." }
        """.trimIndent()

        val raw = executeGroqWithModelFallback(
            apiKey = apiKey.trim(),
            systemPrompt = "You condense Burmese movie dialogue concisely in natural everyday spoken Myanmar Unicode. Return valid JSON only.",
            userPrompt = prompt,
            useJsonMode = true
        )
        val json = JSONObject(extractJsonObjectText(raw))
        json.optString("burmese", segment.burmeseText).trim().ifEmpty { segment.burmeseText }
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
        throw lastError ?: IllegalStateException("Groq ဘာသာပြန်ဆိုမှု မအောင်မြင်ပါ။")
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
            put("temperature", 0.40)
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
                    throw IllegalStateException("Groq LLM (${resp.code}): ${extractErrorMsg(raw)}")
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
            Video duration: ${String.format(Locale.US, "%.1f", durationMs / 1000.0)} seconds.

            Translate each movie dialogue segment into natural, everyday spoken Myanmar Unicode:
            - Preserve exact meaning, emotion, and dialogue order.
            - NEVER include speaker labels like Speaker A or brackets like [Music].
            - Output pure Myanmar Unicode script ONLY (never Zawgyi).
            - Keep each line concise so it fits cleanly within its duration_sec window.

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

    private fun parseTranslatedSegments(
        rawJson: String,
        originalSegments: List<TranscriptSegment>
    ): List<TranscriptSegment> {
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

        return originalSegments.mapNotNull { seg ->
            val translated = if (translatedMap.containsKey(seg.index)) {
                translatedMap[seg.index].orEmpty()
            } else {
                seg.originalText
            }
            if (translated.isBlank()) null else seg.copy(burmeseText = translated)
        }
    }

    // -------------------------------------------------------------------------
    // 4. Designated Voiceover Provider: Gemini TTS (Part 2 Voice Synthesis Gateway)
    //    Strictly reserved for TTS speech synthesis; never used for LLM text/translation.
    // -------------------------------------------------------------------------
    override suspend fun synthesizeWithGeminiTts(
        text: String,
        gender: VoiceGender,
        speakingSpeed: Float,
        apiKey: String,
        outputAudioFile: File
    ): String = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Voiceover စာသား ဗလာဖြစ်နေပါသည်။")
        }
        val key = apiKey.trim()
        if (key.isEmpty()) {
            throw VoiceProviderUnavailableException(
                "Gemini TTS API Key မရှိသေးပါ။ Gemini TTS Voiceover ကို Backend Secrets / .env တွင် ချိတ်ဆက်ပြီး ထပ်မံစမ်းသပ်ပါ။"
            )
        }

        val voiceName = when (gender) {
            VoiceGender.FEMALE -> "Kore"
            VoiceGender.MALE -> "Puck"
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().apply {
                put(JSONObject().apply {
                    put("parts", JSONArray().apply {
                        put(JSONObject().put("text", cleanText))
                    })
                })
            })
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceName)
                        })
                    })
                })
            })
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash-preview-tts:generateContent?key=$key"
        val req = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw VoiceProviderUnavailableException("Gemini TTS (${resp.code}): ${extractErrorMsg(raw)}")
            }
            val root = JSONObject(raw)
            val part = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
            val inlineData = part?.optJSONObject("inlineData")
                ?: throw VoiceProviderUnavailableException("Gemini TTS မှ အသံဒေတာ ပြန်မရရှိပါ။")
            val b64 = inlineData.optString("data", "")
            if (b64.isBlank()) {
                throw VoiceProviderUnavailableException("Gemini TTS မှ ဗလာအသံဒေတာ ပြန်လာပါသည်။")
            }
            val decoded = Base64.decode(b64, Base64.DEFAULT)
            val mimeType = inlineData.optString("mimeType", "audio/L16")
            if (mimeType.contains("L16", ignoreCase = true) || mimeType.contains("pcm", ignoreCase = true)) {
                writePcmBytesAsWav(outputAudioFile, decoded, sampleRate = 24000)
            } else {
                FileOutputStream(outputAudioFile).use { it.write(decoded) }
            }
            voiceName
        }
    }

    private fun writePcmBytesAsWav(file: File, pcmLittleEndian: ByteArray, sampleRate: Int) {
        val dataSize = pcmLittleEndian.size
        val byteRate = sampleRate * 2
        FileOutputStream(file).use { fos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2)
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }
            fos.write(header.array())
            fos.write(pcmLittleEndian)
        }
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
