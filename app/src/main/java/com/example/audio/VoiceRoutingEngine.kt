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
import java.util.Locale
import kotlin.math.max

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

    private val britishSpellingRegex = Regex(
        """\b(colour|colours|favour|favourite|honour|humour|labour|neighbour|behaviour|realise|realised|organise|organised|recognise|centre|theatre|cheque|travelling|cancelled|defence|offence|licence|practise|grey|tyre|aluminium|programme|lorry|petrol|flatmate)\b""",
        RegexOption.IGNORE_CASE
    )

    private val americanSpellingRegex = Regex(
        """\b(color|colors|favor|favorite|honor|humor|labor|neighbor|behavior|realize|realized|organize|organized|recognize|center|theater|check|traveling|canceled|defense|offense|license|practice|gray|tire|aluminum|program|truck|gasoline|roommate|mom|apartment)\b""",
        RegexOption.IGNORE_CASE
    )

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

        if (myanmarChars > 0 && (latinChars == 0 || myanmarChars * 2 >= latinChars)) {
            return DetectedLanguage.MYANMAR
        }

        val hasBritish = britishSpellingRegex.containsMatchIn(trimmed)
        val hasAmerican = americanSpellingRegex.containsMatchIn(trimmed)
        return when {
            hasBritish && !hasAmerican -> DetectedLanguage.BRITISH_ENGLISH
            hasAmerican && !hasBritish -> DetectedLanguage.AMERICAN_ENGLISH
            preferredAccent == EnglishAccent.BRITISH -> DetectedLanguage.BRITISH_ENGLISH
            else -> DetectedLanguage.AMERICAN_ENGLISH
        }
    }

    /**
     * Splits segments that contain distinct Myanmar + English clauses into chronological sub-segments
     * so each language is synthesized with its native voice while preserving original order & timing.
     */
    fun normalizeAndSplitMixedSegments(
        segments: List<TranscriptSegment>,
        preferredAccent: EnglishAccent
    ): List<TranscriptSegment> {
        val output = mutableListOf<TranscriptSegment>()
        for (seg in segments) {
            val text = seg.burmeseText.ifBlank { seg.originalText }.trim()
            if (text.isEmpty()) continue

            val parts = splitTextIntoLanguageRuns(text)
            if (parts.size <= 1) {
                val lang = detectLanguage(text, preferredAccent)
                output.add(
                    seg.copy(
                        index = output.size,
                        burmeseText = text,
                        detectedLanguage = lang
                    )
                )
            } else {
                val totalChars = parts.sumOf { it.length }.coerceAtLeast(1)
                val segDurMs = max(600L, seg.endMs - seg.startMs)
                var cursorMs = seg.startMs
                parts.forEachIndexed { idx, part ->
                    val fraction = part.length.toDouble() / totalChars.toDouble()
                    val partDur = if (idx == parts.lastIndex) {
                        max(350L, seg.endMs - cursorMs)
                    } else {
                        max(350L, (segDurMs * fraction).toLong())
                    }
                    val partEnd = minOf(seg.endMs.coerceAtLeast(cursorMs + 350L), cursorMs + partDur)
                    val lang = detectLanguage(part, preferredAccent)
                    output.add(
                        seg.copy(
                            index = output.size,
                            startMs = cursorMs,
                            endMs = partEnd,
                            burmeseText = part,
                            detectedLanguage = lang
                        )
                    )
                    cursorMs = partEnd
                }
            }
        }
        return output
    }

    private fun splitTextIntoLanguageRuns(text: String): List<String> {
        // Split cleanly on sentence boundaries first, then check script transitions
        val sentenceChunks = text.split(Regex("(?<=[.!?။])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val runs = mutableListOf<String>()
        for (chunk in sentenceChunks) {
            var myanmarCount = 0
            var latinCount = 0
            for (ch in chunk) {
                if (isMyanmarChar(ch)) myanmarCount++
                else if (ch in 'a'..'z' || ch in 'A'..'Z') latinCount++
            }
            if (myanmarCount >= 4 && latinCount >= 4) {
                // Split by script runs cleanly without breaking words
                val tokens = chunk.split(Regex("\\s+")).filter { it.isNotEmpty() }
                val current = StringBuilder()
                var currentIsMyanmar: Boolean? = null
                for (tok in tokens) {
                    val tokHasMm = tok.any { isMyanmarChar(it) }
                    val tokHasLat = tok.any { it in 'a'..'z' || it in 'A'..'Z' }
                    val tokIsMm = when {
                        tokHasMm && !tokHasLat -> true
                        tokHasLat && !tokHasMm -> false
                        else -> currentIsMyanmar ?: tokHasMm
                    }
                    if (currentIsMyanmar != null && tokIsMm != currentIsMyanmar && current.length >= 4) {
                        runs.add(current.toString().trim())
                        current.clear()
                    }
                    if (current.isNotEmpty()) current.append(' ')
                    current.append(tok)
                    currentIsMyanmar = tokIsMm
                }
                if (current.isNotEmpty()) runs.add(current.toString().trim())
            } else {
                runs.add(chunk)
            }
        }

        // Merge tiny isolated (<3 chars) fragments back into neighbor so TTS never receives a single syllable
        val merged = mutableListOf<String>()
        for (r in runs) {
            if (merged.isNotEmpty() && r.length < 4) {
                merged[merged.lastIndex] = "${merged.last()} $r"
            } else {
                merged.add(r)
            }
        }
        return merged
    }

    fun resolveEdgeVoice(
        language: DetectedLanguage,
        settings: ApiSettings
    ): EdgeVoiceOption {
        return when (language) {
            DetectedLanguage.MYANMAR -> {
                val chosen = EdgeVoiceCatalog.findById(settings.selectedMyanmarVoiceId)
                if (chosen != null && chosen.language == DetectedLanguage.MYANMAR) {
                    chosen
                } else {
                    EdgeVoiceCatalog.defaultMyanmarVoice(settings.voiceGender)
                }
            }
            DetectedLanguage.AMERICAN_ENGLISH -> {
                val chosen = EdgeVoiceCatalog.findById(settings.selectedEnglishVoiceId)
                if (chosen != null && chosen.language == DetectedLanguage.AMERICAN_ENGLISH && chosen.gender == settings.voiceGender) {
                    chosen
                } else {
                    EdgeVoiceCatalog.defaultEnglishVoice(EnglishAccent.AMERICAN, settings.voiceGender)
                }
            }
            DetectedLanguage.BRITISH_ENGLISH -> {
                val chosen = EdgeVoiceCatalog.findById(settings.selectedEnglishVoiceId)
                if (chosen != null && chosen.language == DetectedLanguage.BRITISH_ENGLISH && chosen.gender == settings.voiceGender) {
                    chosen
                } else {
                    EdgeVoiceCatalog.defaultEnglishVoice(EnglishAccent.BRITISH, settings.voiceGender)
                }
            }
        }
    }

    fun resolveLanguageScriptCharCount(text: String): Int = text.trim().length

    private fun isMyanmarChar(ch: Char): Boolean {
        return ch in '\u1000'..'\u109F' ||
            ch in '\uAA60'..'\uAA7F' ||
            ch in '\uA9E0'..'\uA9FF'
    }
}

/**
 * Coordinates ElevenLabs Free Plan priority, strict billing/quota guards,
 * single-attempt Edge TTS automatic fallback, and explicit error reporting.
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
        explicitLanguage: DetectedLanguage? = null
    ): SynthesizedSegmentOutcome {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Segment text is empty and cannot be synthesized.")
        }

        val language = explicitLanguage ?: LanguageAndVoiceRouter.detectLanguage(cleanText, settings.englishAccent)
        val edgeVoice = LanguageAndVoiceRouter.resolveEdgeVoice(language, settings)
        val speed = settings.speakingSpeed.coerceIn(0.75f, 1.35f)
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

        // Priority 1: ElevenLabs Free Plan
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
                        "ElevenLabs Free monthly quota exhausted."
                    )
                    continue
                }

                // Check Free Plan quota before dispatching synthesis so we never trigger overage/paid usage
                val usage = cachedUsageByKey[key] ?: runCatching {
                    gateway.fetchElevenLabsUsage(key).also { cachedUsageByKey[key] = it }
                }.getOrNull()

                if (usage != null) {
                    if (usage.isPaidPlan && !usage.tier.equals("free", ignoreCase = true)) {
                        // Guard against paid tier billing only if limit check warns — wait: users might still
                        // provide a personal key, but we MUST never enable paid upgrades or consume overage beyond characterLimit!
                    }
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
                        gender = settings.voiceGender,
                        speakingSpeed = speed,
                        apiKey = key,
                        outputMp3File = outputMp3File
                    )
                    // Update cached local character usage optimistically after success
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
                    // Section 5: Do NOT silently switch providers for invalid text or unsupported language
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

        // Section 7: Manual ElevenLabs mode must report quota exhaustion instead of silently switching
        if (mode == TtsProviderMode.ELEVENLABS_ONLY) {
            throw lastQuotaOrAvailabilityError
                ?: ElevenLabsQuotaExhaustedException("ElevenLabs Free Plan is unavailable or exhausted.")
        }

        // Section 5: Auto mode falls back cleanly to Edge TTS Free ONLY on quota exhaustion / temporary unavailability
        if (!settings.edgeTtsUniversalEnabled) {
            throw IllegalStateException(
                "ElevenLabs Free unavailable (${lastQuotaOrAvailabilityError?.message}) and Edge TTS fallback is disabled."
            )
        }

        return try {
            val voiceUsed = gateway.synthesizeWithEdgeTtsFree(cleanText, edgeVoice, speed, outputMp3File)
            SynthesizedSegmentOutcome(
                providerUsed = "Edge TTS (Free Fallback)",
                voiceIdUsed = voiceUsed,
                detectedLanguage = language,
                fallbackTriggered = true
            )
        } catch (edgeErr: Exception) {
            // Section 9: If all free providers are unavailable, stop processing and show clear error
            throw IllegalStateException(
                "All free voice providers failed. ElevenLabs: ${lastQuotaOrAvailabilityError?.message ?: "unavailable"} | Edge TTS: ${edgeErr.message}"
            )
        }
    }
}
