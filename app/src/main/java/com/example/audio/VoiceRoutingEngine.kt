package com.example.audio

import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.EdgeVoiceOption
import com.example.model.ElevenLabsUsageInfo
import com.example.model.EnglishAccent
import com.example.model.TranscriptSegment
import com.example.model.TtsProviderMode
import com.example.model.VoiceGender
import java.io.File

class InvalidVoiceInputException(message: String) : IllegalArgumentException(message)

class ElevenLabsQuotaExhaustedException(
    message: String,
    val usageInfo: ElevenLabsUsageInfo? = null
) : IllegalStateException(message)

class ProviderTemporarilyUnavailableException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

data class SynthesizedSegmentOutcome(
    val providerUsed: String,
    val voiceIdUsed: String,
    val detectedLanguage: DetectedLanguage,
    val fallbackTriggered: Boolean
)

interface VoiceSynthesizerGateway {
    suspend fun fetchElevenLabsUsage(apiKey: String): ElevenLabsUsageInfo

    suspend fun synthesizeWithElevenLabsFree(
        text: String,
        language: DetectedLanguage,
        gender: VoiceGender,
        preferredVoiceId: String,
        speakingSpeed: Float,
        apiKey: String,
        outputMp3File: File
    ): String // returns voiceId used

    suspend fun synthesizeWithEdgeTtsFree(
        text: String,
        voice: EdgeVoiceOption,
        speakingSpeed: Float,
        outputMp3File: File
    ): String // returns voiceId used
}

object LanguageAndVoiceRouter {

    fun detectLanguage(
        text: String,
        preferredAccent: EnglishAccent = EnglishAccent.AMERICAN
    ): DetectedLanguage {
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
        } else if (preferredAccent == EnglishAccent.BRITISH) {
            DetectedLanguage.BRITISH_ENGLISH
        } else {
            DetectedLanguage.AMERICAN_ENGLISH
        }
    }

    /**
     * Preserves original AssemblyAI utterance chronology & boundaries without splitting into mixed voices,
     * keeping one consistent adult female storytelling voice across the whole recap.
     */
    fun normalizeAndSplitMixedSegments(
        segments: List<TranscriptSegment>,
        preferredAccent: EnglishAccent
    ): List<TranscriptSegment> {
        val output = mutableListOf<TranscriptSegment>()
        for (seg in segments) {
            val text = seg.burmeseText.ifBlank { seg.originalText }.trim()
            if (text.isEmpty()) continue
            val lang = detectLanguage(text, preferredAccent)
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

    fun resolveEdgeVoice(
        language: DetectedLanguage,
        settings: ApiSettings
    ): EdgeVoiceOption {
        return when (language) {
            DetectedLanguage.MYANMAR -> EdgeVoiceCatalog.defaultMyanmarVoice(VoiceGender.FEMALE)
            DetectedLanguage.AMERICAN_ENGLISH,
            DetectedLanguage.BRITISH_ENGLISH -> EdgeVoiceCatalog.defaultEnglishVoice(settings.englishAccent, VoiceGender.FEMALE)
        }
    }

    private fun isMyanmarChar(ch: Char): Boolean {
        return ch in '\u1000'..'\u109F' ||
            ch in '\uAA60'..'\uAA7F' ||
            ch in '\uA9E0'..'\uA9FF'
    }
}

/**
 * Coordinates ElevenLabs Free Plan Key 1 -> Key 2 rotation, strict free-tier guards,
 * automatic Edge TTS Universal Burmese Female (my-MM-NilarNeural) fallback,
 * and consistent female voice identity across all narration segments.
 */
class VoiceoverRouter(
    private val gateway: VoiceSynthesizerGateway
) {
    private val exhaustedElevenKeys = mutableSetOf<String>()
    private val cachedUsageByKey = mutableMapOf<String, ElevenLabsUsageInfo>()

    fun resetSessionState() {
        exhaustedElevenKeys.clear()
        cachedUsageByKey.clear()
    }

    suspend fun synthesizeSegment(
        text: String,
        settings: ApiSettings,
        outputMp3File: File,
        explicitLanguage: DetectedLanguage? = null,
        speedOverride: Float? = null
    ): SynthesizedSegmentOutcome {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Segment text is empty and cannot be synthesized.")
        }

        val language = explicitLanguage ?: LanguageAndVoiceRouter.detectLanguage(cleanText, settings.englishAccent)
        val edgeVoice = LanguageAndVoiceRouter.resolveEdgeVoice(language, settings)
        val speed = (speedOverride ?: settings.speakingSpeed).coerceIn(0.80f, 1.25f)
        val mode = settings.effectiveTtsMode()

        if (mode == TtsProviderMode.EDGE_TTS_ONLY) {
            if (!settings.edgeTtsUniversalEnabled) {
                throw IllegalStateException("Edge TTS Universal is disabled in Settings.")
            }
            val voiceUsed = gateway.synthesizeWithEdgeTtsFree(cleanText, edgeVoice, speed, outputMp3File)
            return SynthesizedSegmentOutcome(
                providerUsed = "Edge TTS (${edgeVoice.displayName})",
                voiceIdUsed = voiceUsed,
                detectedLanguage = language,
                fallbackTriggered = false
            )
        }

        val primaryKey = settings.activeElevenLabsKey()
        val backupKey = settings.backupElevenLabsKey()
        val keysToTry = listOfNotNull(
            primaryKey.takeIf { it.isNotBlank() },
            backupKey?.takeIf { it.isNotBlank() }
        ).distinct()

        var lastQuotaOrAvailabilityError: Exception? = null

        if (keysToTry.isEmpty()) {
            lastQuotaOrAvailabilityError = ElevenLabsQuotaExhaustedException("No ElevenLabs API Key configured.")
        } else {
            for (key in keysToTry) {
                if (exhaustedElevenKeys.contains(key)) {
                    lastQuotaOrAvailabilityError = ElevenLabsQuotaExhaustedException(
                        "ElevenLabs Free Plan monthly quota exhausted."
                    )
                    continue
                }

                val usage = cachedUsageByKey[key] ?: runCatching {
                    gateway.fetchElevenLabsUsage(key).also { cachedUsageByKey[key] = it }
                }.getOrNull()

                if (usage != null) {
                    if (usage.isExhausted || (usage.characterLimit > 0 && usage.remainingCharacters < cleanText.length)) {
                        exhaustedElevenKeys.add(key)
                        lastQuotaOrAvailabilityError = ElevenLabsQuotaExhaustedException(
                            "ElevenLabs Free Plan quota exhausted (${usage.characterCount}/${usage.characterLimit} chars used).",
                            usage
                        )
                        continue
                    }
                }

                try {
                    val voiceUsed = gateway.synthesizeWithElevenLabsFree(
                        text = cleanText,
                        language = language,
                        gender = VoiceGender.FEMALE,
                        preferredVoiceId = settings.selectedElevenLabsVoiceId,
                        speakingSpeed = speed,
                        apiKey = key,
                        outputMp3File = outputMp3File
                    )
                    usage?.let {
                        val updatedCount = it.characterCount + cleanText.length
                        cachedUsageByKey[key] = it.copy(
                            characterCount = updatedCount,
                            isExhausted = it.characterLimit in 1..updatedCount
                        )
                    }
                    return SynthesizedSegmentOutcome(
                        providerUsed = "ElevenLabs Free",
                        voiceIdUsed = voiceUsed,
                        detectedLanguage = language,
                        fallbackTriggered = false
                    )
                } catch (invalid: InvalidVoiceInputException) {
                    throw invalid
                } catch (quotaErr: ElevenLabsQuotaExhaustedException) {
                    exhaustedElevenKeys.add(key)
                    quotaErr.usageInfo?.let { cachedUsageByKey[key] = it }
                    lastQuotaOrAvailabilityError = quotaErr
                } catch (tempErr: ProviderTemporarilyUnavailableException) {
                    lastQuotaOrAvailabilityError = tempErr
                } catch (otherErr: Exception) {
                    lastQuotaOrAvailabilityError = otherErr
                }
            }
        }

        if (mode == TtsProviderMode.ELEVENLABS_ONLY) {
            throw lastQuotaOrAvailabilityError
                ?: ElevenLabsQuotaExhaustedException("ElevenLabs Free Plan quota reached or unavailable.")
        }

        if (!settings.edgeTtsUniversalEnabled) {
            throw IllegalStateException(
                "ElevenLabs Free unavailable (${lastQuotaOrAvailabilityError?.message}) and Edge TTS fallback is disabled."
            )
        }

        return try {
            val voiceUsed = gateway.synthesizeWithEdgeTtsFree(cleanText, edgeVoice, speed, outputMp3File)
            SynthesizedSegmentOutcome(
                providerUsed = "Edge TTS (Free Fallback • ${edgeVoice.displayName})",
                voiceIdUsed = voiceUsed,
                detectedLanguage = language,
                fallbackTriggered = true
            )
        } catch (edgeErr: Exception) {
            throw IllegalStateException(
                "All free voice providers failed. ElevenLabs: ${lastQuotaOrAvailabilityError?.message ?: "unavailable"} | Edge TTS: ${edgeErr.message}"
            )
        }
    }
}
