package com.example.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight on-device speech cleanup for synthesized Burmese TTS clips (Nara Mini v1).
 *
 * Eliminates faint background buzz/hum/fizz ("ဂျီဂျီ"):
 * 1. DC offset removal so subsonic bias never clicks or raises the noise floor.
 * 2. 4th-order Butterworth high-pass @ 90 Hz to remove low-end hum and rumble
 *    while preserving warm male & female vocal fundamentals.
 * 3. 2nd-order Butterworth low-pass @ 10.5 kHz to tame neural vocoder fizz/sizzle
 *    and upsampling imaging without dulling Burmese consonants.
 * 4. Adaptive noise-floor estimator + smooth downward expander (fast attack,
 *    slow release) that quietly attenuates inter-word buzz and hiss down to silence
 *    while leaving active speech 100% untouched.
 */
object VoiceAudioCleaner {

    private class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        companion object {
            private const val BUTTERWORTH_Q = 0.7071067811865476

            fun highPass(cutoffHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): Biquad {
                val sr = sampleRate.coerceAtLeast(8000).toDouble()
                val omega = 2.0 * PI * cutoffHz.coerceIn(20.0, sr * 0.42) / sr
                val sinW = sin(omega)
                val cosW = cos(omega)
                val alpha = sinW / (2.0 * q)
                val a0 = 1.0 + alpha
                val b1 = -(1.0 + cosW) / a0
                return Biquad(
                    b0 = ((1.0 + cosW) * 0.5) / a0,
                    b1 = b1,
                    b2 = ((1.0 + cosW) * 0.5) / a0,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }

            fun lowPass(cutoffHz: Double, sampleRate: Int, q: Double = BUTTERWORTH_Q): Biquad {
                val sr = sampleRate.coerceAtLeast(8000).toDouble()
                val omega = 2.0 * PI * cutoffHz.coerceIn(200.0, sr * 0.44) / sr
                val sinW = sin(omega)
                val cosW = cos(omega)
                val alpha = sinW / (2.0 * q)
                val a0 = 1.0 + alpha
                val b1 = (1.0 - cosW) / a0
                return Biquad(
                    b0 = b1 * 0.5,
                    b1 = b1,
                    b2 = b1 * 0.5,
                    a1 = (-2.0 * cosW) / a0,
                    a2 = (1.0 - alpha) / a0
                )
            }
        }
    }

    /**
     * Cleans a mono 16-bit PCM voiceover clip in place-free fashion and returns the cleaned array.
     */
    fun cleanSpeech(input: ShortArray, sampleRate: Int): ShortArray {
        val n = input.size
        if (n < 16 || sampleRate <= 0) return input

        // 1. Compute mean DC offset and remove it.
        var sum = 0.0
        for (i in 0 until n) sum += input[i].toDouble()
        val dcOffset = sum / n

        // 2. Band-limit cleanly: 4th-order HPF @ 90 Hz (two cascaded 2nd-order) + 2nd-order LPF @ 10.5 kHz.
        val hpf1 = Biquad.highPass(90.0, sampleRate)
        val hpf2 = Biquad.highPass(90.0, sampleRate)
        val lpfCutoff = min(10_500.0, sampleRate * 0.43)
        val lpf = Biquad.lowPass(lpfCutoff, sampleRate)

        val filtered = DoubleArray(n)
        for (i in 0 until n) {
            val x = (input[i].toDouble() - dcOffset) / 32767.0
            val hp = hpf2.process(hpf1.process(x))
            filtered[i] = lpf.process(hp)
        }

        // 3. Estimate adaptive noise floor from 10 ms frames.
        val frameSize = max(64, sampleRate / 100)
        val frameCount = n / frameSize
        val estimatedNoiseFloor = if (frameCount >= 4) {
            val frameRms = DoubleArray(frameCount)
            for (f in 0 until frameCount) {
                val base = f * frameSize
                var acc = 0.0
                for (k in 0 until frameSize) {
                    val v = filtered[base + k]
                    acc += v * v
                }
                frameRms[f] = sqrt(acc / frameSize)
            }
            frameRms.sort()
            val idx15 = (frameCount * 0.15).toInt().coerceIn(0, frameCount - 1)
            // Guard against treating quiet speech clips as pure noise
            val medianRms = frameRms[frameCount / 2]
            val candidate = frameRms[idx15]
            min(candidate, medianRms * 0.25).coerceIn(0.0005, 0.015)
        } else {
            0.002
        }

        // Open fully above openThreshold; smoothly expand below closeThreshold.
        val closeThreshold = max(estimatedNoiseFloor * 2.1, 0.0045)
        val openThreshold = closeThreshold * 1.9
        val silenceFloorThreshold = max(estimatedNoiseFloor * 1.15, 0.0018)

        val sr = sampleRate.toDouble()
        val envAttack = exp(-1.0 / (0.003 * sr))   // 3 ms RMS detector attack
        val envRelease = exp(-1.0 / (0.045 * sr))  // 45 ms RMS detector release
        val gainAttack = exp(-1.0 / (0.004 * sr))  // 4 ms gate open
        val gainRelease = exp(-1.0 / (0.095 * sr)) // 95 ms smooth gate close
        val holdSamples = max(1, (sampleRate * 0.045).roundToInt()) // 45 ms hold for word tails

        var env = 0.0
        var gain = 0.0
        var holdRemaining = 0
        val out = ShortArray(n)

        for (i in 0 until n) {
            val s = filtered[i]
            val a = abs(s)
            env = if (a > env) {
                envAttack * env + (1.0 - envAttack) * a
            } else {
                envRelease * env + (1.0 - envRelease) * a
            }

            val targetGain = when {
                env >= openThreshold -> {
                    holdRemaining = holdSamples
                    1.0
                }
                holdRemaining > 0 -> {
                    holdRemaining--
                    1.0
                }
                env <= silenceFloorThreshold -> 0.0
                env <= closeThreshold -> {
                    val ratio = ((env - silenceFloorThreshold) / (closeThreshold - silenceFloorThreshold))
                        .coerceIn(0.0, 1.0)
                    // Smooth cubic curve down to true zero in pauses
                    ratio * ratio * 0.35
                }
                else -> {
                    val ratio = ((env - closeThreshold) / (openThreshold - closeThreshold))
                        .coerceIn(0.0, 1.0)
                    0.35 + ratio * 0.65
                }
            }

            gain = if (targetGain > gain) {
                gainAttack * gain + (1.0 - gainAttack) * targetGain
            } else {
                gainRelease * gain + (1.0 - gainRelease) * targetGain
            }

            val cleaned = s * gain
            out[i] = (cleaned * 32767.0)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        // 4. Gentle raised-cosine 8 ms fade at start/end so chunk edges never pop.
        val edgeFade = min(n / 8, max(1, (sampleRate * 0.008).roundToInt()))
        for (k in 0 until edgeFade) {
            val w = (0.5 - 0.5 * cos(PI * (k + 1) / (edgeFade + 1)))
            out[k] = (out[k] * w).roundToInt().toShort()
            val tailIdx = n - 1 - k
            out[tailIdx] = (out[tailIdx] * w).roundToInt().toShort()
        }

        return out
    }

    /**
     * Applies a smooth raised-cosine fade-in/out ramp to prevent edge clicks/buzz.
     */
    fun applyRaisedCosineFades(samples: ShortArray, sampleRate: Int, fadeMs: Int = 10) {
        val n = samples.size
        if (n < 8 || sampleRate <= 0) return
        val fadeLen = min(n / 6, max(1, (sampleRate * fadeMs) / 1000))
        for (k in 0 until fadeLen) {
            val w = (0.5 - 0.5 * cos(PI * (k + 1) / (fadeLen + 1)))
            samples[k] = (samples[k] * w).roundToInt().toShort()
            val tailIdx = n - 1 - k
            samples[tailIdx] = (samples[tailIdx] * w).roundToInt().toShort()
        }
    }
}
