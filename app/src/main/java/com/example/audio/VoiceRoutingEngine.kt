package com.example.audio

import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EDGE_TTS_MODEL_ID
import com.example.model.EdgeVoicePreset
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.NaraVoicePreset
import com.example.model.TranscriptSegment
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import java.io.File

class InvalidVoiceInputException(message: String) : IllegalArgumentException(message)

class VoiceProviderUnavailableException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

data class SynthesizedSegmentOutcome(
    val providerUsed: String,
    val voiceIdUsed: String,
    val detectedLanguage: DetectedLanguage
)

interface VoiceSynthesizerGateway {
    suspend fun synthesizeWithNaraMiniV1(
        text: String,
        gender: VoiceGender,
        speakingSpeed: Float,
        huggingFaceToken: String,
        baseUrlOverride: String,
        outputAudioFile: File,
        voiceIdOverride: String = ""
    ): String

    suspend fun synthesizeWithEdgeTts(
        text: String,
        preset: EdgeVoicePreset,
        speakingSpeed: Float,
        outputAudioFile: File
    ): String {
        throw VoiceProviderUnavailableException("Edge Neural TTS ကို ဤ Gateway တွင် မပံ့ပိုးပါ။")
    }
}

/**
 * Selects real character spoken dialogue from raw STT segments while excluding
 * background music, ambient noise tags, silent intervals, and non-lexical artifacts.
 * Preserves speaker attribution, timestamps, and chronological order strictly.
 */
object DialogueSelector {

    private val bracketNoiseRegex = Regex("""(\[[^\]]*\]|\([^)]*\)|♪[^♪]*♪|\*[^*]*\*)""")
    private val pureFillerWords = setOf(
        "uh", "um", "hmm", "hm", "ah", "oh", "eh", "er", "mhm",
        "music", "applause", "laughter", "noise", "silence", "inaudible", "unintelligible",
        "sigh", "cough", "breathing", "groan", "panting", "screaming", "cheering"
    )

    fun selectSpokenDialogue(rawSegments: List<TranscriptSegment>): List<TranscriptSegment> {
        val sorted = rawSegments.sortedBy { it.startMs }
        val selected = mutableListOf<TranscriptSegment>()

        for (seg in sorted) {
            val cleanedText = stripNonSpeechMarkers(seg.originalText)
            if (cleanedText.isBlank()) continue
            if (isNonDialogueCue(cleanedText)) continue

            val validDuration = (seg.endMs - seg.startMs).coerceAtLeast(0L)
            if (validDuration < 180L && cleanedText.split(Regex("\\s+")).size <= 1) continue

            val prev = selected.lastOrNull()
            if (prev != null &&
                prev.originalText.equals(cleanedText, ignoreCase = true) &&
                seg.startMs - prev.endMs < 350L
            ) {
                continue
            }

            selected.add(
                seg.copy(
                    index = selected.size,
                    originalText = cleanedText,
                    endMs = maxOf(seg.endMs, seg.startMs + 400L)
                )
            )
        }
        return selected
    }

    private fun stripNonSpeechMarkers(raw: String): String {
        return raw
            .replace(bracketNoiseRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun isNonDialogueCue(cleaned: String): Boolean {
        val lower = cleaned.lowercase().trim().trim('.', ',', '!', '?', '-', '—', '"', '\'')
        if (lower.isEmpty()) return true
        val words = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        if (words.all { it in pureFillerWords }) return true
        val hasLetterOrMyanmar = cleaned.any { it.isLetterOrDigit() || isMyanmarChar(it) }
        return !hasLetterOrMyanmar
    }

    private fun isMyanmarChar(ch: Char): Boolean {
        return ch in '\u1000'..'\u109F' ||
            ch in '\uAA60'..'\uAA7F' ||
            ch in '\uA9E0'..'\uA9FF'
    }
}

object LanguageAndVoiceRouter {

    fun detectLanguage(text: String): DetectedLanguage {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return DetectedLanguage.MYANMAR

        var myanmarChars = 0
        var latinChars = 0
        for (ch in trimmed) {
            when {
                isMyanmarChar(ch) -> myanmarChars++
                ch in 'a'..'z' || ch in 'A'..'Z' -> latinChars++
            }
        }

        return if (myanmarChars > 0 || latinChars == 0) {
            DetectedLanguage.MYANMAR
        } else {
            DetectedLanguage.AMERICAN_ENGLISH
        }
    }

    fun normalizeSegments(segments: List<TranscriptSegment>): List<TranscriptSegment> {
        val output = mutableListOf<TranscriptSegment>()
        for (seg in segments) {
            val text = seg.burmeseText.ifBlank { seg.originalText }.trim()
            if (text.isEmpty()) continue
            val lang = detectLanguage(text)
            output.add(
                seg.copy(
                    index = output.size,
                    burmeseText = text,
                    detectedLanguage = lang
                )
            )
        }
        return output
    }

    private fun isMyanmarChar(ch: Char): Boolean {
        return ch in '\u1000'..'\u109F' ||
            ch in '\uAA60'..'\uAA7F' ||
            ch in '\uA9E0'..'\uA9FF'
    }
}

/**
 * Maps diarized speaker labels (e.g., "Speaker A", "Speaker B", "SPEAKER_01")
 * consistently to distinct character voices on the active TTS engine.
 */
object SpeakerVoiceMapper {

    fun normalizeSpeakerKey(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase()?.replace(Regex("""\s+"""), "_").orEmpty()
        return cleaned.ifBlank { "DEFAULT" }
    }

    fun buildSpeakerVoiceMap(
        segments: List<TranscriptSegment>,
        settings: ApiSettings
    ): Map<String, String> {
        if (!settings.multiSpeakerVoiceEnabled) return emptyMap()
        val palette = when (settings.voiceEngine) {
            VoiceEngine.EDGE_TTS -> {
                val first = settings.edgeVoicePreset.voiceId
                val second = settings.resolvedSecondaryVoiceId()
                listOf(first, second).distinct()
            }
            VoiceEngine.NARA_MINI_V1 -> {
                val first = settings.naraVoicePreset.voiceId
                val second = settings.resolvedSecondaryVoiceId()
                val rest = NaraVoicePreset.entries.map { it.voiceId }.filter { it != first && it != second }
                (listOf(first, second) + rest).distinct()
            }
        }
        val assigned = LinkedHashMap<String, String>()
        for (seg in segments) {
            val rawLabel = seg.speakerLabel?.trim().orEmpty()
            if (rawLabel.isEmpty()) continue
            val key = normalizeSpeakerKey(rawLabel)
            if (key !in assigned) {
                assigned[key] = palette[assigned.size % palette.size]
            }
        }
        return assigned
    }

    fun voiceIdForSegment(
        seg: TranscriptSegment,
        speakerVoiceMap: Map<String, String>,
        settings: ApiSettings
    ): String {
        if (!settings.multiSpeakerVoiceEnabled) return settings.activeVoiceId()
        val key = normalizeSpeakerKey(seg.speakerLabel)
        return speakerVoiceMap[key] ?: settings.activeVoiceId()
    }
}

/**
 * Dispatches Burmese/English TTS strictly using the user's selected engine.
 * Never silently switches engines on failure — surfaces the failure reason so
 * the user can inspect it and tap Retry to switch to the alternate engine.
 */
class VoiceoverRouter(
    private val gateway: VoiceSynthesizerGateway
) {
    suspend fun synthesizeSegment(
        text: String,
        settings: ApiSettings,
        huggingFaceToken: String = settings.huggingFaceToken,
        baseUrlOverride: String = "",
        outputAudioFile: File,
        speakerVoiceIdOverride: String? = null
    ): SynthesizedSegmentOutcome {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("စာတန်းစာသား ဗလာဖြစ်နေသောကြောင့် အသံဖန်တီး၍မရပါ။")
        }

        val speed = settings.speakingSpeed.coerceIn(0.80f, 1.25f)
        val lang = LanguageAndVoiceRouter.detectLanguage(cleanText)
        val engine = settings.voiceEngine

        return when (engine) {
            VoiceEngine.NARA_MINI_V1 -> {
                val preset = if (!speakerVoiceIdOverride.isNullOrBlank()) {
                    NaraVoicePreset.fromVoiceId(speakerVoiceIdOverride)
                } else {
                    settings.naraVoicePreset
                }
                val voiceId = gateway.synthesizeWithNaraMiniV1(
                    text = text.trim(),
                    gender = preset.gender,
                    speakingSpeed = speed,
                    huggingFaceToken = huggingFaceToken,
                    baseUrlOverride = baseUrlOverride,
                    outputAudioFile = outputAudioFile,
                    voiceIdOverride = preset.voiceId
                )
                SynthesizedSegmentOutcome(
                    providerUsed = "Nara Mini v1 ($NARA_MINI_MODEL_ID)",
                    voiceIdUsed = voiceId.ifBlank { preset.voiceId },
                    detectedLanguage = lang
                )
            }
            VoiceEngine.EDGE_TTS -> {
                val preset = if (!speakerVoiceIdOverride.isNullOrBlank()) {
                    EdgeVoicePreset.fromVoiceId(speakerVoiceIdOverride)
                } else {
                    settings.edgeVoicePreset
                }
                val voiceId = gateway.synthesizeWithEdgeTts(
                    text = text.trim(),
                    preset = preset,
                    speakingSpeed = speed,
                    outputAudioFile = outputAudioFile
                )
                SynthesizedSegmentOutcome(
                    providerUsed = "Microsoft Edge TTS ($EDGE_TTS_MODEL_ID)",
                    voiceIdUsed = voiceId.ifBlank { preset.voiceId },
                    detectedLanguage = lang
                )
            }
        }
    }
}
