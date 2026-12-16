package com.example.audio

import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.TranscriptSegment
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
    suspend fun synthesizeWithGeminiTts(
        text: String,
        gender: VoiceGender,
        speakingSpeed: Float,
        apiKey: String,
        outputAudioFile: File
    ): String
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
 * Coordinates Gemini TTS synthesis (designated TTS provider for Part 2).
 * Uses only Gemini TTS for voiceover; never calls Gemini for text translation or story analysis.
 */
class VoiceoverRouter(
    private val gateway: VoiceSynthesizerGateway
) {
    suspend fun synthesizeSegment(
        text: String,
        settings: ApiSettings,
        outputAudioFile: File
    ): SynthesizedSegmentOutcome {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("စာတန်းစာသား ဗလာဖြစ်နေသောကြောင့် အသံဖန်တီး၍မရပါ။")
        }

        val speed = settings.speakingSpeed.coerceIn(0.75f, 1.35f)
        val lang = LanguageAndVoiceRouter.detectLanguage(cleanText)
        val voiceId = gateway.synthesizeWithGeminiTts(
            text = cleanText,
            gender = settings.voiceGender,
            speakingSpeed = speed,
            apiKey = settings.geminiTtsKey,
            outputAudioFile = outputAudioFile
        )

        return SynthesizedSegmentOutcome(
            providerUsed = "Gemini TTS",
            voiceIdUsed = voiceId,
            detectedLanguage = lang
        )
    }
}
