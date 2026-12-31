package com.example.media

import com.example.model.SubtitleCue
import kotlin.math.max
import kotlin.math.min

/**
 * Contiguous slice of the source video that contains spoken character dialogue.
 * Silent / non-dialogue scenes between slices are skipped completely during MP4 rendering.
 */
data class KeepTimeRange(
    val sourceStartMs: Long,
    val sourceEndMs: Long,
    val outputStartMs: Long
) {
    val durationMs: Long get() = max(0L, sourceEndMs - sourceStartMs)
    val outputEndMs: Long get() = outputStartMs + durationMs
}

data class CompactedTimelinePlan(
    val ranges: List<KeepTimeRange>,
    val remappedCues: List<SubtitleCue>,
    val totalOutputDurationMs: Long,
    val skippedDurationMs: Long,
    val isCompacted: Boolean,
    val playbackSpeedFactor: Float = 1.0f
) {
    private val preScaleOutputDurationMs: Long
        get() = ranges.sumOf { it.durationMs }.coerceAtLeast(
            if (playbackSpeedFactor > 1.01f) {
                (totalOutputDurationMs * playbackSpeedFactor).toLong()
            } else totalOutputDurationMs
        )

    fun mapOutputMsToSourceMs(outputMs: Long): Long {
        if (ranges.isEmpty()) return (outputMs.coerceAtLeast(0L) * playbackSpeedFactor).toLong()
        val unscaledMs = (outputMs.coerceIn(0L, totalOutputDurationMs.coerceAtLeast(0L)) * playbackSpeedFactor).toLong()
        val clampedOut = unscaledMs.coerceIn(0L, preScaleOutputDurationMs.coerceAtLeast(0L))
        for (range in ranges) {
            if (clampedOut <= range.outputEndMs) {
                val offset = (clampedOut - range.outputStartMs).coerceIn(0L, range.durationMs)
                return range.sourceStartMs + offset
            }
        }
        return ranges.last().sourceEndMs
    }

    fun mapSourceMsToOutputMs(sourceMs: Long): Long {
        if (ranges.isEmpty()) return (sourceMs.coerceAtLeast(0L) / playbackSpeedFactor.coerceAtLeast(0.5f)).toLong()
        val unscaledOut = run {
            var res = preScaleOutputDurationMs
            for (range in ranges) {
                if (sourceMs <= range.sourceStartMs) {
                    res = range.outputStartMs
                    break
                }
                if (sourceMs <= range.sourceEndMs) {
                    res = range.outputStartMs + (sourceMs - range.sourceStartMs)
                    break
                }
            }
            res
        }
        return (unscaledOut / playbackSpeedFactor.coerceAtLeast(0.5f)).toLong()
    }
}

object DialogueTimelineCompactor {

    const val DEFAULT_PRE_PAD_MS = 150L
    const val DEFAULT_POST_PAD_MS = 200L
    const val DEFAULT_MERGE_GAP_MS = 450L
    const val SNAPPY_PRE_PAD_MS = 60L
    const val SNAPPY_POST_PAD_MS = 90L
    const val SNAPPY_MERGE_GAP_MS = 220L
    private const val MIN_SKIP_THRESHOLD_MS = 300L
    private const val SNAPPY_MIN_SKIP_MS = 180L

    /**
     * Builds a brisk, recap-paced plan that keeps 100% of spoken dialogues intact,
     * tightly trims dead air between lines, and applies a subtle adaptive playback tempo
     * (1.0x..1.25x) based on each video's own duration & dialogue density.
     * Example: an 80s video with ~68s of speech smoothly paces down near ~60s.
     */
    fun buildSnappyPlan(
        videoDurationMs: Long,
        cues: List<SubtitleCue>
    ): CompactedTimelinePlan = buildPlan(
        videoDurationMs = videoDurationMs,
        cues = cues,
        prePadMs = SNAPPY_PRE_PAD_MS,
        postPadMs = SNAPPY_POST_PAD_MS,
        mergeGapMs = SNAPPY_MERGE_GAP_MS,
        minSkipThresholdMs = SNAPPY_MIN_SKIP_MS,
        enableSmartTempo = true
    )

    fun buildPlanForMode(
        videoDurationMs: Long,
        cues: List<SubtitleCue>,
        mode: com.example.model.SilenceTrimMode
    ): CompactedTimelinePlan {
        if (mode == com.example.model.SilenceTrimMode.OFF) {
            val maxCueEnd = cues.maxOfOrNull { it.endTimeMs } ?: 0L
            val safeDuration = max(videoDurationMs.coerceAtLeast(0L), maxCueEnd)
            val ranges = if (safeDuration > 0L) listOf(KeepTimeRange(0L, safeDuration, 0L)) else emptyList()
            return CompactedTimelinePlan(
                ranges = ranges,
                remappedCues = cues,
                totalOutputDurationMs = safeDuration,
                skippedDurationMs = 0L,
                isCompacted = false,
                playbackSpeedFactor = 1.0f
            )
        }
        return buildPlan(
            videoDurationMs = videoDurationMs,
            cues = cues,
            prePadMs = mode.prePadMs,
            postPadMs = mode.postPadMs,
            mergeGapMs = mode.mergeGapMs,
            minSkipThresholdMs = mode.minSkipThresholdMs,
            enableSmartTempo = mode.enableSmartTempo
        )
    }

    fun computeSmartTempoFactor(sourceDurationMs: Long, dialogueDurationMs: Long): Float {
        if (sourceDurationMs <= 12_000L || dialogueDurationMs <= 4_000L) return 1.0f
        val density = dialogueDurationMs.toFloat() / sourceDurationMs.toFloat()
        return when {
            // Long dense dialogue (e.g. 1:20 video with 68s speech): target ~0.75× original duration (e.g. ~1:00)
            density >= 0.72f -> (dialogueDurationMs.toFloat() / (sourceDurationMs * 0.75f)).coerceIn(1.12f, 1.25f)
            // Moderate dialogue density: gentle snappy pacing for engaging recap flow
            density >= 0.50f -> 1.10f
            // Heavily trimmed already (lots of silence removed): keep natural speed
            else -> 1.0f
        }
    }

    /**
     * Builds a contiguous dialogue-only timeline plan from voiced subtitle cues.
     * Any scene without spoken dialogue longer than [mergeGapMs] + padding is removed so
     * video frames, AI voiceover audio, and subtitles stay frame-locked together.
     */
    fun buildPlan(
        videoDurationMs: Long,
        cues: List<SubtitleCue>,
        prePadMs: Long = DEFAULT_PRE_PAD_MS,
        postPadMs: Long = DEFAULT_POST_PAD_MS,
        mergeGapMs: Long = DEFAULT_MERGE_GAP_MS,
        minSkipThresholdMs: Long = MIN_SKIP_THRESHOLD_MS,
        enableSmartTempo: Boolean = false
    ): CompactedTimelinePlan {
        val maxDuration = cues.maxOfOrNull { it.endTimeMs } ?: 0L
        val safeVideoDuration = max(videoDurationMs.coerceAtLeast(0L), maxDuration)

        if (cues.isEmpty() || safeVideoDuration <= 0L) {
            val fullRange = if (safeVideoDuration > 0L) {
                listOf(KeepTimeRange(0L, safeVideoDuration, 0L))
            } else {
                emptyList()
            }
            return CompactedTimelinePlan(
                ranges = fullRange,
                remappedCues = cues,
                totalOutputDurationMs = safeVideoDuration,
                skippedDurationMs = 0L,
                isCompacted = false,
                playbackSpeedFactor = 1.0f
            )
        }

        val rawIntervals = cues
            .filter { it.endTimeMs > it.startTimeMs }
            .map { cue ->
                val start = (cue.startTimeMs - prePadMs).coerceAtLeast(0L)
                val end = min(safeVideoDuration, (cue.endTimeMs + postPadMs).coerceAtLeast(start + 180L))
                start to end
            }
            .sortedWith(compareBy<Pair<Long, Long>> { it.first }.thenBy { it.second })

        if (rawIntervals.isEmpty()) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideoDuration, 0L)),
                remappedCues = cues,
                totalOutputDurationMs = safeVideoDuration,
                skippedDurationMs = 0L,
                isCompacted = false,
                playbackSpeedFactor = 1.0f
            )
        }

        val merged = mutableListOf<Pair<Long, Long>>()
        var curStart = rawIntervals.first().first
        var curEnd = rawIntervals.first().second
        for (i in 1 until rawIntervals.size) {
            val (nextStart, nextEnd) = rawIntervals[i]
            if (nextStart <= curEnd + mergeGapMs) {
                curEnd = max(curEnd, nextEnd)
            } else {
                merged.add(curStart to curEnd)
                curStart = nextStart
                curEnd = nextEnd
            }
        }
        merged.add(curStart to curEnd)

        var outCursor = 0L
        val keepRanges = merged.map { (srcStart, srcEnd) ->
            val range = KeepTimeRange(
                sourceStartMs = srcStart,
                sourceEndMs = srcEnd,
                outputStartMs = outCursor
            )
            outCursor += range.durationMs
            range
        }

        val unscaledDuration = outCursor.coerceAtLeast(500L)
        val skipped = max(0L, safeVideoDuration - outCursor)
        val speedFactor = if (enableSmartTempo) {
            computeSmartTempoFactor(safeVideoDuration, unscaledDuration)
        } else 1.0f
        val shouldCompact = skipped > minSkipThresholdMs || speedFactor > 1.01f

        if (!shouldCompact) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideoDuration, 0L)),
                remappedCues = cues,
                totalOutputDurationMs = safeVideoDuration,
                skippedDurationMs = 0L,
                isCompacted = false,
                playbackSpeedFactor = 1.0f
            )
        }

        val finalRanges = if (skipped > minSkipThresholdMs) keepRanges else listOf(KeepTimeRange(0L, safeVideoDuration, 0L))
        val effectiveUnscaled = if (skipped > minSkipThresholdMs) unscaledDuration else safeVideoDuration
        val totalOut = (effectiveUnscaled / speedFactor.coerceAtLeast(0.5f)).toLong().coerceAtLeast(500L)

        val draftPlan = CompactedTimelinePlan(
            ranges = finalRanges,
            remappedCues = emptyList(),
            totalOutputDurationMs = totalOut,
            skippedDurationMs = if (skipped > minSkipThresholdMs) skipped else 0L,
            isCompacted = true,
            playbackSpeedFactor = speedFactor
        )

        val remappedCues = cues.map { cue ->
            val newStart = draftPlan.mapSourceMsToOutputMs(cue.startTimeMs)
            val newEnd = max(newStart + 160L, draftPlan.mapSourceMsToOutputMs(cue.endTimeMs))
            cue.copy(
                startTimeMs = newStart.coerceAtMost(totalOut),
                endTimeMs = newEnd.coerceAtMost(totalOut)
            )
        }

        return draftPlan.copy(remappedCues = remappedCues)
    }

    /**
     * Compacts a full-length mono PCM track by concatenating only the [KeepTimeRange] slices
     * in [plan] (with 8ms click-free fade ramps), then applying pitch-preserving Hann OLA
     * time-scaling if [CompactedTimelinePlan.playbackSpeedFactor] > 1.01x.
     */
    fun compactPcm(
        fullPcm: ShortArray,
        sampleRate: Int,
        plan: CompactedTimelinePlan
    ): ShortArray {
        if (!plan.isCompacted || plan.ranges.isEmpty() || sampleRate <= 0) return fullPcm

        val unscaledDurationMs = plan.ranges.sumOf { it.durationMs }.coerceAtLeast(500L)
        val totalSamples = ((unscaledDurationMs * sampleRate.toLong() + 500L) / 1000L)
            .toInt()
            .coerceAtLeast(sampleRate / 2)
        val concatenated = ShortArray(totalSamples)
        val fadeSamples = min(sampleRate / 125, 352) // ~8ms at 44.1kHz

        for (range in plan.ranges) {
            val srcStart = ((range.sourceStartMs * sampleRate.toLong() + 500L) / 1000L)
                .toInt()
                .coerceIn(0, fullPcm.size)
            val srcEnd = ((range.sourceEndMs * sampleRate.toLong() + 500L) / 1000L)
                .toInt()
                .coerceIn(srcStart, fullPcm.size)
            val dstStart = ((range.outputStartMs * sampleRate.toLong() + 500L) / 1000L)
                .toInt()
                .coerceIn(0, totalSamples)
            val sliceLen = min(srcEnd - srcStart, totalSamples - dstStart)
            if (sliceLen <= 0) continue

            System.arraycopy(fullPcm, srcStart, concatenated, dstStart, sliceLen)

            val rampLen = min(fadeSamples, sliceLen / 4)
            if (rampLen > 0) {
                for (i in 0 until rampLen) {
                    val gain = i.toFloat() / rampLen.toFloat()
                    concatenated[dstStart + i] = (concatenated[dstStart + i] * gain).toInt().toShort()
                    val tailIdx = dstStart + sliceLen - 1 - i
                    concatenated[tailIdx] = (concatenated[tailIdx] * gain).toInt().toShort()
                }
            }
        }

        return if (plan.playbackSpeedFactor > 1.01f) {
            timeScalePcm(concatenated, sampleRate, plan.playbackSpeedFactor)
        } else {
            concatenated
        }
    }

    /**
     * Clean pitch-preserving WSOLA (Waveform Similarity Overlap-Add) time scaling.
     * Aligns each grain by normalized cross-correlation against the tail of the output
     * before applying a smooth raised-cosine cross-fade, preventing robotic/buzzy artifacts
     * ("ဂျစ်ဂျစ်ဂျစ်") on tonal human speech such as Burmese.
     */
    fun timeScalePcm(input: ShortArray, sampleRate: Int, speedFactor: Float): ShortArray {
        val factor = speedFactor.coerceIn(0.75f, 1.50f)
        if (input.isEmpty() || sampleRate <= 0 || kotlin.math.abs(factor - 1.0f) <= 0.01f) {
            return input
        }
        val winSize = ((sampleRate * 0.040).toInt()).coerceIn(256, 2048) and 0xFFFFFFFE.toInt()
        val overlap = (winSize / 3).coerceAtLeast(64)
        val synHop = winSize - overlap
        val searchRadius = ((sampleRate * 0.012).toInt()).coerceIn(64, overlap)

        if (input.size < winSize * 2) {
            return input
        }

        val outLen = (input.size / factor).toInt().coerceAtLeast(winSize)
        val out = ShortArray(outLen)
        val firstCopy = min(winSize, min(input.size, outLen))
        System.arraycopy(input, 0, out, 0, firstCopy)

        var outPos = synHop
        var idealInPos = (synHop * factor).toInt()
        val fadeIn = FloatArray(overlap) { k ->
            (0.5 * (1.0 - kotlin.math.cos(Math.PI * k / overlap))).toFloat()
        }

        while (outPos + winSize <= outLen && idealInPos + overlap <= input.size) {
            val lo = max(0, idealInPos - searchRadius)
            val hi = min(input.size - winSize, idealInPos + searchRadius)
            var bestPos = idealInPos.coerceIn(0, max(0, input.size - winSize))
            if (hi > lo) {
                val step = if (sampleRate >= 32000) 2 else 1
                var refEnergy = 0.0
                var rk = 0
                while (rk < overlap) {
                    val a = out[outPos + rk].toDouble()
                    refEnergy += a * a
                    rk += step
                }
                val refSamples = (overlap / step).coerceAtLeast(1)
                val refRms = kotlin.math.sqrt(refEnergy / refSamples)
                if (refRms >= 48.0) {
                    var bestScore = Double.NEGATIVE_INFINITY
                    var cand = lo
                    while (cand <= hi) {
                        var dot = 0.0
                        var normB = 0.0
                        var k = 0
                        while (k < overlap) {
                            val a = out[outPos + k].toDouble()
                            val b = input[cand + k].toDouble()
                            dot += a * b
                            normB += b * b
                            k += step
                        }
                        val denom = kotlin.math.sqrt(refEnergy * normB) + 1e-6
                        val score = dot / denom
                        if (score > bestScore) {
                            bestScore = score
                            bestPos = cand
                        }
                        cand += step
                    }
                }
            }

            if (bestPos + winSize > input.size) break

            // Smooth raised-cosine cross-fade across overlap zone
            for (k in 0 until overlap) {
                val wIn = fadeIn[k]
                val blended = out[outPos + k] * (1f - wIn) + input[bestPos + k] * wIn
                out[outPos + k] = blended.toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            // Copy clean unblended grain body directly (zero comb-filtering)
            val bodyLen = winSize - overlap
            System.arraycopy(input, bestPos + overlap, out, outPos + overlap, bodyLen)

            outPos += synHop
            idealInPos = (outPos * factor).toInt()
        }

        // Fill any short remaining tail smoothly without clicks
        val writtenEnd = min(outPos + overlap, outLen)
        val tailStart = outPos.coerceAtMost(outLen)
        if (tailStart < outLen) {
            val remaining = outLen - tailStart
            val srcTail = (input.size - remaining).coerceAtLeast(0)
            val copyLen = min(remaining, input.size - srcTail)
            if (copyLen > 0) {
                val overlapEnd = (writtenEnd - tailStart).coerceIn(0, copyLen)
                for (k in 0 until copyLen) {
                    val dst = tailStart + k
                    val sample = if (k < overlapEnd && overlapEnd > 0) {
                        val g = (0.5 * (1.0 - kotlin.math.cos(Math.PI * (k + 1) / (overlapEnd + 1)))).toFloat()
                        out[dst] * (1f - g) + input[srcTail + k] * g
                    } else {
                        input[srcTail + k].toFloat()
                    }
                    out[dst] = sample.toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                }
            }
        }
        return out
    }
}
