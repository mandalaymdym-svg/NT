package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * On-device Dialogue Suppressor & BGM/SFX Preserver.
 *
 * Removes centered character dialogue speech while keeping background music (BGM),
 * bass impacts, ambience, and sound effects (SFX) cleanly intact:
 * - True stereo audio: combines Mid/Side vocal cancellation (removes center L==R voice)
 *   with frequency-band preservation (<155 Hz bass & >6.2 kHz SFX air) guided by the
 *   known STT dialogue timestamps and smooth 80 ms envelope transitions.
 * - Mono or dual-mono ("fake stereo" L==R) audio: automatically switches to a
 *   timestamp-guided spectral band-split suppressor that deeply attenuates the
 *   170 Hz–4.8 kHz human vocal range during speech while keeping bass & SFX air.
 *
 * Designed to run purely in-memory on primitive arrays with zero extra API keys
 * or external downloads.
 */
object DialogueRemover {

    const val DEFAULT_BGM_MIX_LEVEL = 0.35f

    data class DecodedAudioBuffer(
        val left: ShortArray,
        val right: ShortArray?,
        val sampleRate: Int
    ) {
        val isStereo: Boolean get() = right != null && right.size == left.size
        val frameCount: Int get() = left.size

        fun toMono(): ShortArray {
            val r = right ?: return left
            if (r.size != left.size) return left
            return ShortArray(left.size) { i ->
                ((left[i].toInt() + r[i].toInt()) / 2).toShort()
            }
        }
    }

    /** Standard 2nd-order Direct Form II Transposed biquad filter. */
    internal class BiquadFilter(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(input: Double): Double {
            val out = b0 * input + z1
            z1 = b1 * input - a1 * out + z2
            z2 = b2 * input - a2 * out
            return out
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        companion object {
            private const val BUTTERWORTH_Q = 0.7071067811865476

            fun lowPass(cutoffHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): BiquadFilter {
                val safeRate = sampleRate.coerceAtLeast(8000).toDouble()
                val omega = 2.0 * PI * cutoffHz.coerceIn(20.0, safeRate * 0.45) / safeRate
                val sinW = sin(omega)
                val cosW = cos(omega)
                val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
                val a0 = 1.0 + alpha
                val b1 = (1.0 - cosW) / a0
                return BiquadFilter(
                    b0 = b1 * 0.5,
                    b1 = b1,
                    b2 = b1 * 0.5,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun highPass(cutoffHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): BiquadFilter {
                val safeRate = sampleRate.coerceAtLeast(8000).toDouble()
                val omega = 2.0 * PI * cutoffHz.coerceIn(20.0, safeRate * 0.45) / safeRate
                val sinW = sin(omega)
                val cosW = cos(omega)
                val alpha = sinW / (2.0 * q.coerceAtLeast(0.1))
                val a0 = 1.0 + alpha
                val b1 = -(1.0 + cosW) / a0
                return BiquadFilter(
                    b0 = ((1.0 + cosW) * 0.5) / a0,
                    b1 = b1,
                    b2 = ((1.0 + cosW) * 0.5) / a0,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }
        }
    }

    /**
     * Checks whether a stereo buffer contains genuine stereo separation (not dual-mono L==R).
     */
    internal fun hasTrueStereoSeparation(audio: DecodedAudioBuffer): Boolean {
        val right = audio.right ?: return false
        val count = min(audio.left.size, right.size)
        if (count < 256) return false
        val stride = max(1, count / 16_000)
        var midSq = 0.0
        var sideSq = 0.0
        var i = 0
        while (i < count) {
            val l = audio.left[i].toDouble()
            val r = right[i].toDouble()
            val m = (l + r) * 0.5
            val s = (l - r) * 0.5
            midSq += m * m
            sideSq += s * s
            i += stride
        }
        if (midSq < 1.0) return false
        val ratio = sqrt(sideSq / midSq)
        // Above ~3.5% side-to-mid RMS ratio indicates real stereo BGM/SFX content.
        return ratio >= 0.035
    }

    /**
     * Merges nearby dialogue intervals and pads edges so vocal onsets/tails are fully covered.
     */
    internal fun mergeDialogueIntervals(
        intervalsMs: List<Pair<Long, Long>>,
        prePadMs: Long = 110L,
        postPadMs: Long = 130L,
        mergeGapMs: Long = 140L
    ): List<Pair<Long, Long>> {
        val cleaned = intervalsMs
            .filter { it.second > it.first }
            .map { (start, end) -> (start - prePadMs).coerceAtLeast(0L) to (end + postPadMs) }
            .sortedWith(compareBy<Pair<Long, Long>> { it.first }.thenBy { it.second })
        if (cleaned.isEmpty()) return emptyList()

        val merged = ArrayList<Pair<Long, Long>>(cleaned.size)
        var curStart = cleaned.first().first
        var curEnd = cleaned.first().second
        for (idx in 1 until cleaned.size) {
            val (nextStart, nextEnd) = cleaned[idx]
            if (nextStart <= curEnd + mergeGapMs) {
                curEnd = max(curEnd, nextEnd)
            } else {
                merged.add(curStart to curEnd)
                curStart = nextStart
                curEnd = nextEnd
            }
        }
        merged.add(curStart to curEnd)
        return merged
    }

    /**
     * Builds a smooth per-sample dialogue suppression envelope in [0f, 1f]:
     * 0f = non-dialogue scene (keep original BGM & SFX untouched),
     * 1f = character speaking (engage deep dialogue suppression).
     */
    internal fun buildDialogueEnvelope(
        totalSamples: Int,
        sampleRate: Int,
        dialogueIntervalsMs: List<Pair<Long, Long>>,
        rampMs: Int = 80
    ): FloatArray {
        val env = FloatArray(totalSamples)
        if (totalSamples == 0 || dialogueIntervalsMs.isEmpty()) return env

        val merged = mergeDialogueIntervals(dialogueIntervalsMs)
        val rampSamples = max(1, (sampleRate * rampMs) / 1000)

        for ((startMs, endMs) in merged) {
            val startIdx = ((startMs * sampleRate) / 1000L).toInt().coerceIn(0, totalSamples)
            val endIdx = ((endMs * sampleRate) / 1000L).toInt().coerceIn(startIdx, totalSamples)
            if (endIdx <= startIdx) continue

            for (i in startIdx until endIdx) {
                env[i] = 1f
            }

            // Smooth cosine fade-in before dialogue starts
            val fadeInStart = (startIdx - rampSamples).coerceAtLeast(0)
            val fadeInLen = startIdx - fadeInStart
            for (k in 0 until fadeInLen) {
                val t = (k + 1).toDouble() / (fadeInLen + 1).toDouble()
                val w = (0.5 - 0.5 * cos(PI * t)).toFloat()
                val idx = fadeInStart + k
                if (w > env[idx]) env[idx] = w
            }

            // Smooth cosine fade-out after dialogue ends
            val fadeOutEnd = (endIdx + rampSamples).coerceAtMost(totalSamples)
            val fadeOutLen = fadeOutEnd - endIdx
            for (k in 0 until fadeOutLen) {
                val t = (k + 1).toDouble() / (fadeOutLen + 1).toDouble()
                val w = (0.5 + 0.5 * cos(PI * t)).toFloat()
                val idx = endIdx + k
                if (w > env[idx]) env[idx] = w
            }
        }
        return env
    }

    /**
     * Extracts a clean mono BGM + SFX bed from original video audio with character dialogue
     * removed. Uses true stereo Mid/Side vocal cancellation when stereo separation is present,
     * and falls back automatically to spectral band-split suppression for mono / dual-mono tracks.
     */
    fun extractBackgroundBed(
        audio: DecodedAudioBuffer,
        dialogueIntervalsMs: List<Pair<Long, Long>>,
        targetRmsRatio: Double = 0.14
    ): ShortArray {
        val total = audio.frameCount
        if (total == 0) return ShortArray(0)
        val sr = audio.sampleRate.coerceAtLeast(8000)

        val useTrueStereo = hasTrueStereoSeparation(audio)
        val envelope = buildDialogueEnvelope(total, sr, dialogueIntervalsMs)
        val rawFloat = FloatArray(total)

        if (useTrueStereo) {
            val left = audio.left
            val right = audio.right!!

            // 4th-order cascaded Butterworth splits for cleaner vocal-band isolation
            val bassLp1 = BiquadFilter.lowPass(155.0, sr)
            val bassLp2 = BiquadFilter.lowPass(155.0, sr)
            val airHp1 = BiquadFilter.highPass(6200.0, sr)
            val airHp2 = BiquadFilter.highPass(6200.0, sr)
            // High-pass the side channel gently at 110 Hz to avoid sub-bass phase rumble
            val sideHp = BiquadFilter.highPass(110.0, sr)

            for (i in 0 until total) {
                val l = left[i] / 32767.0
                val r = right[i] / 32767.0
                val mid = (l + r) * 0.5
                val side = sideHp.process((l - r) * 0.5)

                val bass = bassLp2.process(bassLp1.process(mid))
                val air = airHp2.process(airHp1.process(mid))
                val vocalCenter = mid - bass - air

                // Non-dialogue scenes: preserve rich natural music + SFX mix
                val cleanSceneSample = mid * 0.90 + side * 0.30
                // Active dialogue scenes: cancel center vocal band (~-28 dB) while
                // preserving stereo BGM/SFX (L-R), warm bass (<155 Hz), and high air SFX (>6.2 kHz).
                val vocalRemovedSample =
                    side * 1.18 + bass * 0.85 + air * 0.62 + vocalCenter * 0.04

                val e = envelope[i].toDouble()
                val blended = cleanSceneSample * (1.0 - e) + vocalRemovedSample * e
                rawFloat[i] = blended.toFloat()
            }
        } else {
            val mono = audio.toMono()
            val bassLp1 = BiquadFilter.lowPass(170.0, sr)
            val bassLp2 = BiquadFilter.lowPass(170.0, sr)
            val airHp1 = BiquadFilter.highPass(4800.0, sr)
            val airHp2 = BiquadFilter.highPass(4800.0, sr)

            for (i in 0 until total) {
                val x = mono[i] / 32767.0
                val bass = bassLp2.process(bassLp1.process(x))
                val air = airHp2.process(airHp1.process(x))
                val vocalBand = x - bass - air

                val cleanSceneSample = x * 0.92
                // Mono dialogue suppression: heavily notch 170 Hz–4.8 kHz speech band,
                // keep punchy bass/explosions and upper SFX shimmer/rain/cymbals.
                val vocalRemovedSample = bass * 0.88 + air * 0.70 + vocalBand * 0.07

                val e = envelope[i].toDouble()
                val blended = cleanSceneSample * (1.0 - e) + vocalRemovedSample * e
                rawFloat[i] = blended.toFloat()
            }
        }

        return normalizeBed(rawFloat, targetRmsRatio = targetRmsRatio)
    }

    /**
     * Mixes the Burmese AI voiceover timeline with the dialogue-removed BGM/SFX bed.
     * Applies smooth sidechain ducking whenever the narrator is actively speaking so
     * Burmese narration stays crystal-clear while music & SFX swell back in pauses.
     */
    fun mixWithVoiceover(
        voiceTimeline: IntArray,
        bgBed: ShortArray,
        bgMixLevel: Float,
        sampleRate: Int
    ): ShortArray {
        val total = voiceTimeline.size
        val out = ShortArray(total)
        val baseBgGain = bgMixLevel.coerceIn(0f, 1.0f).toDouble()
        val hasBg = bgBed.isNotEmpty() && baseBgGain > 0.005

        // Smooth sidechain envelope coefficients (~18 ms attack, ~240 ms release)
        val sr = sampleRate.coerceAtLeast(8000).toDouble()
        val attackCoeff = kotlin.math.exp(-1.0 / (0.018 * sr))
        val releaseCoeff = kotlin.math.exp(-1.0 / (0.240 * sr))
        var voiceEnv = 0.0

        for (i in 0 until total) {
            val v = voiceTimeline[i] / 32767.0
            val mixed = if (hasBg && i < bgBed.size) {
                val absV = abs(v)
                voiceEnv = if (absV > voiceEnv) {
                    attackCoeff * voiceEnv + (1.0 - attackCoeff) * absV
                } else {
                    releaseCoeff * voiceEnv + (1.0 - releaseCoeff) * absV
                }
                // Duck BGM smoothly by up to ~35% while narrator speaks loudly
                val activity = (voiceEnv / 0.14).coerceIn(0.0, 1.0)
                val duckFactor = 1.0 - 0.35 * activity
                val bgSample = (bgBed[i] / 32767.0) * baseBgGain * duckFactor
                v + bgSample
            } else {
                v
            }
            val limited = softLimit(mixed)
            out[i] = (limited * 32767.0)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun normalizeBed(samples: FloatArray, targetRmsRatio: Double): ShortArray {
        if (samples.isEmpty()) return ShortArray(0)
        var sumSq = 0.0
        var active = 0
        var peak = 0.0
        for (s in samples) {
            val a = abs(s.toDouble())
            if (a > peak) peak = a
            if (a > 0.0025) {
                sumSq += a * a
                active++
            }
        }
        val gain = if (active > 0 && peak > 1e-4) {
            val rms = sqrt(sumSq / active)
            val desired = (targetRmsRatio / rms.coerceAtLeast(1e-4)).coerceIn(0.25, 4.5)
            // Keep peak safely under ceiling so explosions don't squash narration
            min(desired, 0.85 / peak)
        } else {
            1.0
        }

        return ShortArray(samples.size) { i ->
            val scaled = samples[i].toDouble() * gain
            (softLimit(scaled) * 32767.0)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun softLimit(x: Double): Double {
        val threshold = 0.78
        val absX = abs(x)
        if (absX <= threshold) return x
        val sign = if (x >= 0.0) 1.0 else -1.0
        val excess = (absX - threshold) / (1.0 - threshold)
        val compressed = threshold + (0.985 - threshold) * tanh(excess * 1.15)
        return sign * compressed
    }
}
