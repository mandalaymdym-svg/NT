package com.example.audio

import com.example.media.VideoProcessor
import com.example.model.NaraVoicePreset
import com.example.model.TranscriptSegment
import com.example.model.VoiceGender
import java.io.File
import kotlin.math.sqrt

data class SpeakerVoiceAssignmentResult(
    val segments: List<TranscriptSegment>,
    val speakerVoiceMap: Map<String, NaraVoicePreset>,
    val detectedMaleCount: Int,
    val detectedFemaleCount: Int
)

/**
 * Estimates speaker gender (Male vs Female) from real original dialogue audio using
 * normalized autocorrelation pitch (F0) analysis on voiced speech frames, combined
 * with optional speaker-diarization labels and audio-model gender hints.
 *
 * Maps distinct characters onto real Nara Mini v1 presets:
 * - Female characters: Shoon, Thazin
 * - Male characters: Ko Banyar, Htet Myat
 */
object SpeakerGenderDetector {

    private const val ANALYSIS_SAMPLE_RATE = 16_000
    private const val MIN_F0_HZ = 75f
    private const val MAX_F0_HZ = 310f
    private const val FRAME_MS = 32
    private const val HOP_MS = 16
    private const val MIN_FRAME_RMS = 320.0
    private const val MIN_CORRELATION = 0.42

    // Typical adult fundamental frequency bands (Hz) with a neutral dead-zone to avoid flips.
    const val MALE_MAX_HZ = 158f
    const val FEMALE_MIN_HZ = 172f

    fun classifyGenderFromPitchHz(medianF0Hz: Float?): VoiceGender? {
        if (medianF0Hz == null || medianF0Hz <= 0f) return null
        return when {
            medianF0Hz <= MALE_MAX_HZ -> VoiceGender.MALE
            medianF0Hz >= FEMALE_MIN_HZ -> VoiceGender.FEMALE
            else -> null
        }
    }

    /**
     * Returns all reliable voiced-frame F0 estimates (Hz) inside [startSample, endSample).
     */
    fun extractVoicedPitchSamplesHz(
        pcm: ShortArray,
        startSample: Int,
        endSample: Int,
        sampleRate: Int = ANALYSIS_SAMPLE_RATE
    ): List<Float> {
        val frameSize = (sampleRate * FRAME_MS) / 1000
        val hopSize = (sampleRate * HOP_MS) / 1000
        val minLag = (sampleRate / MAX_F0_HZ).toInt().coerceAtLeast(1)
        val maxLag = (sampleRate / MIN_F0_HZ).toInt().coerceAtMost(frameSize - 2)
        if (frameSize <= maxLag || pcm.isEmpty()) return emptyList()

        val safeStart = startSample.coerceIn(0, pcm.size)
        val safeEnd = endSample.coerceIn(safeStart, pcm.size)
        if (safeEnd - safeStart < frameSize) return emptyList()

        val pitches = mutableListOf<Float>()
        var offset = safeStart
        while (offset + frameSize <= safeEnd) {
            var energySum = 0.0
            for (i in 0 until frameSize) {
                val s = pcm[offset + i].toDouble()
                energySum += s * s
            }
            val rms = sqrt(energySum / frameSize)
            if (rms >= MIN_FRAME_RMS) {
                // Zero-mean autocorrelation across human vocal lag range [minLag..maxLag].
                var mean = 0.0
                for (i in 0 until frameSize) mean += pcm[offset + i]
                mean /= frameSize

                val lagCount = maxLag - minLag + 1
                val corrs = DoubleArray(lagCount)
                var globalBest = 0.0
                for (idx in 0 until lagCount) {
                    val lag = minLag + idx
                    var num = 0.0
                    var denA = 0.0
                    var denB = 0.0
                    val count = frameSize - lag
                    var i = 0
                    while (i < count) {
                        val a = pcm[offset + i] - mean
                        val b = pcm[offset + i + lag] - mean
                        num += a * b
                        denA += a * a
                        denB += b * b
                        i += 2 // 2x stride keeps accuracy high while halving CPU cost
                    }
                    val denom = sqrt(denA * denB)
                    if (denom > 1e-6) {
                        val corr = num / denom
                        corrs[idx] = corr
                        if (corr > globalBest) {
                            globalBest = corr
                        }
                    }
                }
                if (globalBest >= MIN_CORRELATION) {
                    // Pick the FIRST strong local peak to prevent subharmonic octave-halving
                    // (e.g., 220 Hz female speech matching 2*period at 110 Hz).
                    val threshold = maxOf(MIN_CORRELATION, globalBest * 0.90)
                    var bestLag = -1
                    for (idx in 1 until lagCount - 1) {
                        val c = corrs[idx]
                        if (c >= threshold && c >= corrs[idx - 1] && c >= corrs[idx + 1]) {
                            bestLag = minLag + idx
                            break
                        }
                    }
                    if (bestLag < 0) {
                        var maxIdx = 0
                        for (idx in 1 until lagCount) {
                            if (corrs[idx] > corrs[maxIdx]) maxIdx = idx
                        }
                        bestLag = minLag + maxIdx
                    }
                    val f0 = sampleRate.toFloat() / bestLag.toFloat()
                    if (f0 in MIN_F0_HZ..MAX_F0_HZ) {
                        pitches.add(f0)
                    }
                }
            }
            offset += hopSize
        }
        return pitches
    }

    fun medianHz(values: List<Float>): Float? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) * 0.5f
    }

    /**
     * Resolves distinct character male/female voices for each dialogue segment.
     * Falls back cleanly to [fallbackPreset] whenever a character's gender is uncertain.
     */
    fun assignCharacterVoices(
        segments: List<TranscriptSegment>,
        sourceWavFile: File?,
        fallbackPreset: NaraVoicePreset,
        enabled: Boolean = true
    ): SpeakerVoiceAssignmentResult {
        if (segments.isEmpty()) {
            return SpeakerVoiceAssignmentResult(emptyList(), emptyMap(), 0, 0)
        }
        if (!enabled) {
            val fixed = segments.map { it.copy(voiceIdUsed = fallbackPreset.voiceId) }
            return SpeakerVoiceAssignmentResult(
                segments = fixed,
                speakerVoiceMap = emptyMap(),
                detectedMaleCount = 0,
                detectedFemaleCount = 0
            )
        }

        val pcm: ShortArray? = sourceWavFile
            ?.takeIf { it.exists() && it.length() > 44L }
            ?.let { VideoProcessor.decodeWavFileToMonoPcm(it, targetSampleRate = ANALYSIS_SAMPLE_RATE) }

        // Build preferred voice rotation pools starting with the user's selected preset for its gender.
        val femalePool = buildList {
            if (fallbackPreset.gender == VoiceGender.FEMALE) add(fallbackPreset)
            NaraVoicePreset.entries.filter { it.gender == VoiceGender.FEMALE && it !in this }.forEach(::add)
        }
        val malePool = buildList {
            if (fallbackPreset.gender == VoiceGender.MALE) add(fallbackPreset)
            NaraVoicePreset.entries.filter { it.gender == VoiceGender.MALE && it !in this }.forEach(::add)
        }

        // Gather pitch samples per segment and group by diarized speaker label if available.
        val segPitches = segments.map { seg ->
            if (pcm == null || pcm.isEmpty()) {
                emptyList()
            } else {
                val startSample = ((seg.startMs * ANALYSIS_SAMPLE_RATE) / 1000L).toInt()
                val endSample = ((seg.endMs * ANALYSIS_SAMPLE_RATE) / 1000L).toInt()
                extractVoicedPitchSamplesHz(pcm, startSample, endSample, ANALYSIS_SAMPLE_RATE)
            }
        }

        // Step 1: Determine speaker-level gender when speaker diarization labels exist.
        val speakerOrder = segments.mapNotNull { it.speakerLabel?.trim()?.takeIf(String::isNotBlank) }.distinct()
        val speakerGenderMap = mutableMapOf<String, VoiceGender>()
        for (speaker in speakerOrder) {
            val indices = segments.indices.filter { segments[it].speakerLabel?.trim() == speaker }
            val pooledPitches = indices.flatMap { segPitches[it] }
            val pitchGender = if (pooledPitches.size >= 3) {
                classifyGenderFromPitchHz(medianHz(pooledPitches))
            } else {
                null
            }
            val hintGender = majorityGenderHint(indices.map { segments[it].speakerGender })
            val resolved = pitchGender ?: hintGender
            if (resolved != null) {
                speakerGenderMap[speaker] = resolved
            }
        }

        // Step 2: Assign distinct Nara Mini v1 presets per diarized speaker.
        val speakerVoiceMap = mutableMapOf<String, NaraVoicePreset>()
        var femaleIdx = 0
        var maleIdx = 0
        for (speaker in speakerOrder) {
            val gender = speakerGenderMap[speaker] ?: fallbackPreset.gender
            val assigned = when (gender) {
                VoiceGender.FEMALE -> femalePool[femaleIdx++ % femalePool.size]
                VoiceGender.MALE -> malePool[maleIdx++ % malePool.size]
            }
            speakerVoiceMap[speaker] = assigned
        }

        var maleSegCount = 0
        var femaleSegCount = 0
        val updatedSegments = segments.mapIndexed { i, seg ->
            val speaker = seg.speakerLabel?.trim()?.takeIf { it.isNotBlank() }
            val resolvedPreset: NaraVoicePreset
            val resolvedGender: VoiceGender
            if (speaker != null && speakerVoiceMap.containsKey(speaker)) {
                resolvedPreset = speakerVoiceMap.getValue(speaker)
                resolvedGender = resolvedPreset.gender
            } else {
                // No speaker label (e.g., Whisper backup): classify this individual line via pitch or hint.
                val linePitchGender = if (segPitches[i].size >= 2) {
                    classifyGenderFromPitchHz(medianHz(segPitches[i]))
                } else {
                    null
                }
                val gender = linePitchGender ?: seg.speakerGender ?: fallbackPreset.gender
                resolvedGender = gender
                resolvedPreset = when {
                    linePitchGender != null || seg.speakerGender != null -> {
                        if (gender == VoiceGender.FEMALE) femalePool.first() else malePool.first()
                    }
                    else -> fallbackPreset
                }
            }
            if (resolvedGender == VoiceGender.MALE) maleSegCount++ else femaleSegCount++
            seg.copy(
                speakerGender = resolvedGender,
                voiceIdUsed = resolvedPreset.voiceId
            )
        }

        return SpeakerVoiceAssignmentResult(
            segments = updatedSegments,
            speakerVoiceMap = speakerVoiceMap,
            detectedMaleCount = maleSegCount,
            detectedFemaleCount = femaleSegCount
        )
    }

    private fun majorityGenderHint(hints: List<VoiceGender?>): VoiceGender? {
        val males = hints.count { it == VoiceGender.MALE }
        val females = hints.count { it == VoiceGender.FEMALE }
        return when {
            males > females -> VoiceGender.MALE
            females > males -> VoiceGender.FEMALE
            else -> null
        }
    }
}
