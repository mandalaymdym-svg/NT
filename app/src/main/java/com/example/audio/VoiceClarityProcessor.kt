package com.example.audio

import com.example.model.VoiceEqPreset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight, zero-dependency voice clarity & EQ DSP processor tailored for Burmese narration.
 * Supports high-pass rumble removal, soft noise-floor gating, 2-band biquad EQ (warmth + presence),
 * and gentle peak/RMS normalization so exported narration sounds crisp on phone speakers.
 */
object VoiceClarityProcessor {

    fun processPcm(
        input: ShortArray,
        sampleRate: Int,
        preset: VoiceEqPreset,
        noiseReduce: Boolean
    ): ShortArray {
        if (input.isEmpty()) return input
        if (preset == VoiceEqPreset.NATURAL && !noiseReduce) return input

        val sr = sampleRate.coerceAtLeast(8_000).toDouble()
        val buf = FloatArray(input.size) { input[it] / 32768f }

        // 1. Optional gentle high-pass rumble filter (~95 Hz) + soft noise gate expander
        if (noiseReduce || preset == VoiceEqPreset.STUDIO_CLEAR || preset == VoiceEqPreset.CRISP_TIKTOK) {
            applyBiquadInPlace(buf, designHighPass(sr, freqHz = 95.0, q = 0.707))
        }
        if (noiseReduce) {
            applySoftNoiseGate(buf, sampleRate = sampleRate, threshold = 0.011f, attenuation = 0.22f)
        }

        // 2. Preset tonal shaping (warmth low-shelf + vocal presence peaking EQ + makeup gain)
        val makeupGain = when (preset) {
            VoiceEqPreset.NATURAL -> 1.0f
            VoiceEqPreset.STUDIO_CLEAR -> {
                applyBiquadInPlace(buf, designPeakingEq(sr, freqHz = 280.0, q = 1.0, gainDb = -1.5))
                applyBiquadInPlace(buf, designPeakingEq(sr, freqHz = 3200.0, q = 1.1, gainDb = 3.6))
                1.14f
            }
            VoiceEqPreset.WARM_STORY -> {
                applyBiquadInPlace(buf, designLowShelf(sr, freqHz = 190.0, gainDb = 3.2))
                applyBiquadInPlace(buf, designPeakingEq(sr, freqHz = 2600.0, q = 1.2, gainDb = 1.8))
                applyBiquadInPlace(buf, designHighShelf(sr, freqHz = 7500.0, gainDb = -1.5))
                1.08f
            }
            VoiceEqPreset.CRISP_TIKTOK -> {
                applyBiquadInPlace(buf, designPeakingEq(sr, freqHz = 320.0, q = 1.0, gainDb = -2.2))
                applyBiquadInPlace(buf, designPeakingEq(sr, freqHz = 3600.0, q = 1.0, gainDb = 4.6))
                applyBiquadInPlace(buf, designHighShelf(sr, freqHz = 6800.0, gainDb = 2.0))
                1.24f
            }
        }

        // 3. Soft-knee limiter / makeup gain to avoid harsh digital clipping
        val out = ShortArray(buf.size)
        for (i in buf.indices) {
            val v = buf[i] * makeupGain
            val limited = softClip(v)
            out[i] = (limited * 32767f).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
        return out
    }

    private fun softClip(x: Float): Float {
        val threshold = 0.88f
        val ax = abs(x)
        if (ax <= threshold) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = ax - threshold
        val compressed = threshold + (1f - threshold) * (excess / (excess + 0.35f))
        return sign * compressed.coerceAtMost(0.995f)
    }

    private fun applySoftNoiseGate(
        buf: FloatArray,
        sampleRate: Int,
        threshold: Float,
        attenuation: Float
    ) {
        val attackCoeff = kotlin.math.exp(-1.0 / (sampleRate * 0.008)).toFloat()
        val releaseCoeff = kotlin.math.exp(-1.0 / (sampleRate * 0.085)).toFloat()
        var env = 0f
        var gain = 1f
        for (i in buf.indices) {
            val sampleAbs = abs(buf[i])
            env = if (sampleAbs > env) {
                attackCoeff * env + (1f - attackCoeff) * sampleAbs
            } else {
                releaseCoeff * env + (1f - releaseCoeff) * sampleAbs
            }
            val targetGain = if (env >= threshold) {
                1.0f
            } else {
                val ratio = (env / threshold).coerceIn(0f, 1f)
                attenuation + (1f - attenuation) * (ratio * ratio)
            }
            gain = 0.92f * gain + 0.08f * targetGain
            buf[i] *= gain
        }
    }

    private data class BiquadCoeffs(
        val b0: Double,
        val b1: Double,
        val b2: Double,
        val a1: Double,
        val a2: Double
    )

    private fun applyBiquadInPlace(buf: FloatArray, c: BiquadCoeffs) {
        var x1 = 0.0; var x2 = 0.0
        var y1 = 0.0; var y2 = 0.0
        for (i in buf.indices) {
            val x0 = buf[i].toDouble()
            val y0 = c.b0 * x0 + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2
            x2 = x1; x1 = x0
            y2 = y1; y1 = y0
            buf[i] = y0.toFloat()
        }
    }

    private fun designHighPass(sampleRate: Double, freqHz: Double, q: Double): BiquadCoeffs {
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha
        return BiquadCoeffs(
            b0 = ((1.0 + cosW0) / 2.0) / a0,
            b1 = (-(1.0 + cosW0)) / a0,
            b2 = ((1.0 + cosW0) / 2.0) / a0,
            a1 = (-2.0 * cosW0) / a0,
            a2 = (1.0 - alpha) / a0
        )
    }

    private fun designPeakingEq(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double): BiquadCoeffs {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val a0 = 1.0 + alpha / a
        return BiquadCoeffs(
            b0 = (1.0 + alpha * a) / a0,
            b1 = (-2.0 * cosW0) / a0,
            b2 = (1.0 - alpha * a) / a0,
            a1 = (-2.0 * cosW0) / a0,
            a2 = (1.0 - alpha / a) / a0
        )
    }

    private fun designLowShelf(sampleRate: Double, freqHz: Double, gainDb: Double): BiquadCoeffs {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        return BiquadCoeffs(
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0,
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0,
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0,
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0,
            a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        )
    }

    private fun designHighShelf(sampleRate: Double, freqHz: Double, gainDb: Double): BiquadCoeffs {
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freqHz / sampleRate
        val cosW0 = cos(w0)
        val alpha = sin(w0) / 2.0 * sqrt(2.0)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
        val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        return BiquadCoeffs(
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0,
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0,
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0,
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0,
            a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        )
    }
}
