package com.example.audio

import com.example.model.BgmMood
import com.example.model.PronunciationRule
import com.example.model.SfxCueType
import com.example.model.SubtitleCue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Replaces tricky names, abbreviations, and loanwords with Burmese phonetic spellings
 * before TTS synthesis, leaving displayed subtitle text untouched.
 */
object PronunciationDictionaryEngine {

    fun starterRules(): List<PronunciationRule> = listOf(
        PronunciationRule(id = "p_ironman", match = "Iron Man", replacement = "အိုင်ယွန်မန်း"),
        PronunciationRule(id = "p_spiderman", match = "Spider-Man", replacement = "စပိုက်ဒါမန်း"),
        PronunciationRule(id = "p_batman", match = "Batman", replacement = "ဘတ်မန်း"),
        PronunciationRule(id = "p_tiktok", match = "TikTok", replacement = "တစ်တော့"),
        PronunciationRule(id = "p_ceo", match = "CEO", replacement = "စီအီးအို"),
        PronunciationRule(id = "p_boss", match = "Boss", replacement = "ဘော့စ်")
    )

    fun applyRules(
        text: String,
        rules: List<PronunciationRule>,
        enabled: Boolean = true
    ): String {
        if (!enabled || text.isBlank() || rules.isEmpty()) return text
        val activeRules = rules
            .filter { it.enabled && it.match.isNotBlank() && it.replacement.isNotBlank() }
            .sortedByDescending { it.match.trim().length }
        if (activeRules.isEmpty()) return text

        var output = text
        for (rule in activeRules) {
            val needle = rule.match.trim()
            val isAsciiWord = needle.all { it.code < 128 && (it.isLetterOrDigit() || it == '_' || it == '-' || it == ' ') }
            val pattern = if (isAsciiWord) {
                Regex("(?<![A-Za-z0-9])${Regex.escape(needle)}(?![A-Za-z0-9])", RegexOption.IGNORE_CASE)
            } else {
                Regex(Regex.escape(needle), RegexOption.IGNORE_CASE)
            }
            output = pattern.replace(output, rule.replacement.trim())
        }
        return output
    }
}

/**
 * Generates clean, royalty-free, seamlessly loopable ambient background music beds
 * directly on-device so creators always have copyright-safe mood music offline.
 */
object ProceduralBgmGenerator {

    private const val LOOP_SECONDS = 8

    fun generateLoop(mood: BgmMood, sampleRate: Int = 44100): ShortArray? {
        if (mood == BgmMood.OFF || mood == BgmMood.CUSTOM_FILE) return null
        val totalSamples = sampleRate * LOOP_SECONDS
        val out = ShortArray(totalSamples)

        val chords: List<DoubleArray> = when (mood) {
            BgmMood.CINEMATIC_WARM -> listOf(
                doubleArrayOf(130.81, 196.00, 246.94, 329.63), // Cmaj7
                doubleArrayOf(110.00, 164.81, 220.00, 261.63), // Am
                doubleArrayOf(146.83, 220.00, 261.63, 329.63), // Dm7
                doubleArrayOf(98.00, 146.83, 196.00, 246.94)   // G
            )
            BgmMood.SUSPENSE -> listOf(
                doubleArrayOf(110.00, 130.81, 164.81, 233.08), // Am(b9) tension
                doubleArrayOf(103.83, 130.81, 155.56, 207.65), // G#dim/Ab
                doubleArrayOf(110.00, 130.81, 164.81, 220.00), // Am
                doubleArrayOf(82.41, 123.47, 155.56, 196.00)   // E7 suspense
            )
            BgmMood.DRAMATIC -> listOf(
                doubleArrayOf(146.83, 220.00, 261.63, 349.23), // Dm7
                doubleArrayOf(116.54, 174.61, 233.08, 293.66), // Bb
                doubleArrayOf(130.81, 196.00, 261.63, 329.63), // C
                doubleArrayOf(110.00, 164.81, 207.65, 261.63)  // A7/Am dramatic
            )
            BgmMood.CHILL -> listOf(
                doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
                doubleArrayOf(164.81, 196.00, 246.94, 293.66), // Em7
                doubleArrayOf(146.83, 174.61, 220.00, 261.63), // Dm7
                doubleArrayOf(130.81, 196.00, 246.94, 329.63)  // Cmaj7
            )
            else -> return null
        }

        val samplesPerChord = totalSamples / chords.size
        val twoPi = 2.0 * PI
        val pulseHz = when (mood) {
            BgmMood.SUSPENSE -> 2.0
            BgmMood.DRAMATIC -> 1.5
            BgmMood.CHILL -> 0.5
            else -> 0.75
        }
        val baseGain = when (mood) {
            BgmMood.SUSPENSE -> 0.16
            BgmMood.DRAMATIC -> 0.18
            else -> 0.14
        }

        var prevLp = 0.0
        val lpAlpha = when (mood) {
            BgmMood.SUSPENSE -> 0.12
            BgmMood.DRAMATIC -> 0.16
            else -> 0.10
        }

        for (i in 0 until totalSamples) {
            val chordIdx = (i / samplesPerChord).coerceIn(0, chords.lastIndex)
            val localPos = i % samplesPerChord
            val chordT = localPos.toDouble() / samplesPerChord.toDouble()

            // Smooth crossfade envelope across chord boundaries for seamless playback
            val env = when {
                chordT < 0.10 -> chordT / 0.10
                chordT > 0.90 -> (1.0 - chordT) / 0.10
                else -> 1.0
            }
            val tSec = i.toDouble() / sampleRate.toDouble()
            val freqs = chords[chordIdx]

            var pad = 0.0
            for (k in freqs.indices) {
                val f = freqs[k]
                val detune = 1.0 + (k - 1.5) * 0.0018
                val w = 1.0 / (k + 1.15)
                pad += w * (0.72 * sin(twoPi * f * tSec) + 0.28 * sin(twoPi * f * detune * tSec))
            }

            // Subtle heartbeat/pulse for suspense & drama
            val lfo = 0.78 + 0.22 * sin(twoPi * pulseHz * tSec)
            val subPulse = if (mood == BgmMood.SUSPENSE || mood == BgmMood.DRAMATIC) {
                val beatT = (tSec * pulseHz) % 1.0
                0.28 * exp(-beatT * 6.5) * sin(twoPi * (freqs[0] * 0.5) * tSec)
            } else {
                0.0
            }

            val raw = (pad * 0.52 + subPulse) * (0.55 + 0.45 * env) * lfo * baseGain
            prevLp += lpAlpha * (raw - prevLp)

            // Crossfade loop ends smoothly
            val loopFade = when {
                i < sampleRate / 8 -> i.toDouble() / (sampleRate / 8.0)
                i > totalSamples - sampleRate / 8 -> (totalSamples - i).toDouble() / (sampleRate / 8.0)
                else -> 1.0
            }.coerceIn(0.0, 1.0)

            val sample = (prevLp * (0.3 + 0.7 * loopFade) * Short.MAX_VALUE)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            out[i] = sample.toShort()
        }
        return out
    }
}

/**
 * Envelope-following BGM mixer with real auto-ducking whenever Burmese narration plays.
 */
object AutoDuckingMixer {

    fun mixWithBgmAndDucking(
        voicePcm: ShortArray,
        rawBgmPcm: ShortArray?,
        bgmVolume: Float,
        autoDuckingEnabled: Boolean,
        sampleRate: Int = 44100
    ): ShortArray {
        val len = voicePcm.size
        if (len == 0 || rawBgmPcm == null || rawBgmPcm.isEmpty() || bgmVolume <= 0.005f) {
            return voicePcm
        }

        val targetGain = bgmVolume.coerceIn(0f, 1f).toDouble()
        val duckFloorFactor = if (autoDuckingEnabled) 0.24 else 1.0
        val speechRmsThreshold = 520.0
        val attackCoeff = exp(-1.0 / (sampleRate * 0.035))  // Fast 35ms duck down
        val releaseCoeff = exp(-1.0 / (sampleRate * 0.340)) // Smooth 340ms rise back up

        val out = ShortArray(len)
        val windowSize = (sampleRate / 20).coerceAtLeast(1) // 50ms RMS detection window
        var currentDuck = 1.0
        var windowEnd = 0
        var voiceActive = false

        val bgmLen = rawBgmPcm.size
        val fadeInSamples = min(len / 4, sampleRate / 2)
        val fadeOutSamples = min(len / 4, (sampleRate * 1.2).toInt())

        for (i in 0 until len) {
            if (i >= windowEnd) {
                val end = min(len, i + windowSize)
                var sqSum = 0.0
                for (j in i until end) {
                    val v = voicePcm[j].toDouble()
                    sqSum += v * v
                }
                val rms = sqrt(sqSum / max(1, end - i))
                voiceActive = rms > speechRmsThreshold
                windowEnd = end
            }

            val desiredDuck = if (autoDuckingEnabled && voiceActive) duckFloorFactor else 1.0
            val coeff = if (desiredDuck < currentDuck) attackCoeff else releaseCoeff
            currentDuck = coeff * currentDuck + (1.0 - coeff) * desiredDuck

            val edgeFade = when {
                fadeInSamples > 0 && i < fadeInSamples -> i.toDouble() / fadeInSamples
                fadeOutSamples > 0 && i > len - fadeOutSamples -> (len - i).toDouble() / fadeOutSamples
                else -> 1.0
            }.coerceIn(0.0, 1.0)

            val bgmSample = rawBgmPcm[i % bgmLen].toDouble() * targetGain * currentDuck * edgeFade
            val mixed = voicePcm[i].toDouble() + bgmSample
            out[i] = softLimit(mixed)
        }
        return out
    }

    internal fun softLimit(sample: Double): Short {
        val maxVal = Short.MAX_VALUE.toDouble()
        val limited = if (abs(sample) <= maxVal * 0.92) {
            sample
        } else {
            val sign = if (sample >= 0) 1.0 else -1.0
            val excess = (abs(sample) - maxVal * 0.92) / (maxVal * 0.35)
            sign * (maxVal * 0.92 + maxVal * 0.08 * (1.0 - exp(-excess)))
        }
        return limited.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
}

/**
 * Automatically detects dramatic/twist/action/comedy moments from recap dialogue lines
 * and mixes crisp, synthesized sound-effect cues right onto the audio timeline.
 */
object AutoSfxEngine {

    private const val MIN_CUE_GAP_MS = 4_500L

    private val boomKeywords = listOf(
        "ပေါက်ကွဲ", "ဗုံး", "သေ", "သတ်", "တိုက်", "လဲကျ", "ရိုက်", "ခေါက်",
        "boom", "explod", "kill", "crash", "attack", "shot", "fire"
    )
    private val dramaticKeywords = listOf(
        "ရုတ်တရက်", "မယုံနိုင်", "အမှန်တော့", "ဒါပေမယ့်", "အဆုံးမှာ", "လျှို့ဝှက်", "သတိ",
        "sudden", "shock", "secret", "truth", "never", "finally", "reveal", "twist", "!"
    )
    private val comedyKeywords = listOf(
        "ဟာသ", "ရယ်", "ပျော်", "ပြောင်", "ချော်လဲ", "လွဲ", "haha", "funny", "laugh", "oops", "joke"
    )
    private val whooshKeywords = listOf(
        "နောက်နေ့", "နောက်တစ်နေ့", "အချိန်ကြာ", "ပြန်ရောက်", "ထွက်သွား", "ပြေး", "next day", "later", "meanwhile"
    )

    fun detectCueType(text: String, isFirstSegment: Boolean = false): SfxCueType? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        if (isFirstSegment) return SfxCueType.WHOOSH
        val lower = clean.lowercase()
        return when {
            boomKeywords.any { lower.contains(it) } -> SfxCueType.BOOM
            comedyKeywords.any { lower.contains(it) } -> SfxCueType.COMEDY_POP
            dramaticKeywords.any { lower.contains(it) } -> SfxCueType.DRAMATIC_HIT
            whooshKeywords.any { lower.contains(it) } -> SfxCueType.WHOOSH
            else -> null
        }
    }

    fun planSfxEvents(cues: List<SubtitleCue>): List<Pair<Long, SfxCueType>> {
        if (cues.isEmpty()) return emptyList()
        val events = mutableListOf<Pair<Long, SfxCueType>>()
        var lastEventMs = -MIN_CUE_GAP_MS
        for ((idx, cue) in cues.withIndex()) {
            val startMs = cue.startTimeMs.coerceAtLeast(0L)
            if (startMs - lastEventMs < MIN_CUE_GAP_MS) continue
            val detected = detectCueType(cue.subtitleText, isFirstSegment = idx == 0)
            if (detected != null) {
                events.add(startMs to detected)
                lastEventMs = startMs
            }
        }
        return events
    }

    fun synthesizeSfxPcm(type: SfxCueType, sampleRate: Int = 44100): ShortArray = when (type) {
        SfxCueType.WHOOSH -> {
            val len = (sampleRate * 0.42).toInt()
            val out = ShortArray(len)
            var seed = 0x5A3C9E17
            var lp = 0.0
            for (i in 0 until len) {
                seed = seed * 1664525 + 1013904223
                val noise = ((seed ushr 16) and 0x7FFF) / 16384.0 - 1.0
                val p = i.toDouble() / len.toDouble()
                val alpha = 0.04 + 0.32 * sin(PI * p)
                lp += alpha * (noise - lp)
                val env = sin(PI * p) * sin(PI * p)
                out[i] = (lp * env * 0.52 * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            out
        }
        SfxCueType.BOOM -> {
            val len = (sampleRate * 0.65).toInt()
            val out = ShortArray(len)
            var phase = 0.0
            for (i in 0 until len) {
                val p = i.toDouble() / len.toDouble()
                val freq = 135.0 * exp(-p * 3.8) + 34.0
                phase += (2.0 * PI * freq) / sampleRate
                val env = exp(-p * 4.5) * min(1.0, p * 40.0)
                val sig = sin(phase) + 0.25 * sin(phase * 2.0)
                out[i] = (sig * env * 0.72 * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            out
        }
        SfxCueType.DRAMATIC_HIT -> {
            val len = (sampleRate * 0.58).toInt()
            val out = ShortArray(len)
            val freqs = doubleArrayOf(110.0, 130.81, 164.81, 220.0)
            for (i in 0 until len) {
                val t = i.toDouble() / sampleRate
                val p = i.toDouble() / len.toDouble()
                val env = exp(-p * 5.2) * min(1.0, p * 65.0)
                var sig = 0.0
                for ((k, f) in freqs.withIndex()) {
                    sig += (1.0 / (k + 1.0)) * sin(2.0 * PI * f * t)
                }
                out[i] = (sig * 0.45 * env * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            out
        }
        SfxCueType.COMEDY_POP -> {
            val len = (sampleRate * 0.16).toInt()
            val out = ShortArray(len)
            var phase = 0.0
            for (i in 0 until len) {
                val p = i.toDouble() / len.toDouble()
                val freq = 260.0 + 480.0 * p
                phase += (2.0 * PI * freq) / sampleRate
                val env = sin(PI * p) * exp(-p * 2.2)
                out[i] = (sin(phase) * env * 0.60 * Short.MAX_VALUE).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            out
        }
    }

    fun mixAutoSfx(
        voicePcm: ShortArray,
        cues: List<SubtitleCue>,
        sfxVolume: Float,
        sampleRate: Int = 44100
    ): ShortArray {
        if (voicePcm.isEmpty() || cues.isEmpty() || sfxVolume <= 0.005f) return voicePcm
        val events = planSfxEvents(cues)
        if (events.isEmpty()) return voicePcm

        val out = voicePcm.copyOf()
        val cache = HashMap<SfxCueType, ShortArray>()
        val gain = sfxVolume.coerceIn(0f, 1f).toDouble()

        for ((startMs, type) in events) {
            val sfx = cache.getOrPut(type) { synthesizeSfxPcm(type, sampleRate) }
            val startIdx = ((startMs * sampleRate.toLong()) / 1000L).toInt().coerceAtLeast(0)
            if (startIdx >= out.size) continue
            val copyLen = min(sfx.size, out.size - startIdx)
            for (j in 0 until copyLen) {
                val mixed = out[startIdx + j].toDouble() + sfx[j].toDouble() * gain
                out[startIdx + j] = AutoDuckingMixer.softLimit(mixed)
            }
        }
        return out
    }
}
