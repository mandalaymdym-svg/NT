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
    val isCompacted: Boolean
) {
    fun mapOutputMsToSourceMs(outputMs: Long): Long {
        if (ranges.isEmpty()) return outputMs.coerceAtLeast(0L)
        val clampedOut = outputMs.coerceIn(0L, totalOutputDurationMs.coerceAtLeast(0L))
        for (range in ranges) {
            if (clampedOut <= range.outputEndMs) {
                val offset = (clampedOut - range.outputStartMs).coerceIn(0L, range.durationMs)
                return range.sourceStartMs + offset
            }
        }
        return ranges.last().sourceEndMs
    }

    fun mapSourceMsToOutputMs(sourceMs: Long): Long {
        if (ranges.isEmpty()) return sourceMs.coerceAtLeast(0L)
        for (range in ranges) {
            if (sourceMs <= range.sourceStartMs) {
                return range.outputStartMs
            }
            if (sourceMs <= range.sourceEndMs) {
                return range.outputStartMs + (sourceMs - range.sourceStartMs)
            }
        }
        return totalOutputDurationMs
    }
}

object DialogueTimelineCompactor {

    const val DEFAULT_PRE_PAD_MS = 150L
    const val DEFAULT_POST_PAD_MS = 200L
    const val DEFAULT_MERGE_GAP_MS = 450L
    private const val MIN_SKIP_THRESHOLD_MS = 300L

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
        mergeGapMs: Long = DEFAULT_MERGE_GAP_MS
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
                isCompacted = false
            )
        }

        val rawIntervals = cues
            .filter { it.endTimeMs > it.startTimeMs }
            .map { cue ->
                val start = (cue.startTimeMs - prePadMs).coerceAtLeast(0L)
                val end = min(safeVideoDuration, (cue.endTimeMs + postPadMs).coerceAtLeast(start + 200L))
                start to end
            }
            .sortedWith(compareBy<Pair<Long, Long>> { it.first }.thenBy { it.second })

        if (rawIntervals.isEmpty()) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideoDuration, 0L)),
                remappedCues = cues,
                totalOutputDurationMs = safeVideoDuration,
                skippedDurationMs = 0L,
                isCompacted = false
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

        val totalOut = outCursor.coerceAtLeast(500L)
        val skipped = max(0L, safeVideoDuration - outCursor)
        val shouldCompact = skipped > MIN_SKIP_THRESHOLD_MS

        if (!shouldCompact) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideoDuration, 0L)),
                remappedCues = cues,
                totalOutputDurationMs = safeVideoDuration,
                skippedDurationMs = 0L,
                isCompacted = false
            )
        }

        val draftPlan = CompactedTimelinePlan(
            ranges = keepRanges,
            remappedCues = emptyList(),
            totalOutputDurationMs = totalOut,
            skippedDurationMs = skipped,
            isCompacted = true
        )

        val remappedCues = cues.map { cue ->
            val newStart = draftPlan.mapSourceMsToOutputMs(cue.startTimeMs)
            val newEnd = max(newStart + 180L, draftPlan.mapSourceMsToOutputMs(cue.endTimeMs))
            cue.copy(
                startTimeMs = newStart.coerceAtMost(totalOut),
                endTimeMs = newEnd.coerceAtMost(totalOut)
            )
        }

        return draftPlan.copy(remappedCues = remappedCues)
    }

    /**
     * Compacts a full-length mono PCM track by concatenating only the [KeepTimeRange] slices
     * in [plan], applying an 8ms fade ramp at cut boundaries to prevent clicks or pops.
     */
    fun compactPcm(
        fullPcm: ShortArray,
        sampleRate: Int,
        plan: CompactedTimelinePlan
    ): ShortArray {
        if (!plan.isCompacted || plan.ranges.isEmpty() || sampleRate <= 0) return fullPcm

        val totalSamples = ((plan.totalOutputDurationMs * sampleRate.toLong()) / 1000L)
            .toInt()
            .coerceAtLeast(sampleRate / 2)
        val output = ShortArray(totalSamples)
        val fadeSamples = min(sampleRate / 125, 352) // ~8ms at 44.1kHz

        var writeCursor = 0
        for (range in plan.ranges) {
            val srcStart = ((range.sourceStartMs * sampleRate.toLong()) / 1000L)
                .toInt()
                .coerceIn(0, fullPcm.size)
            val srcEnd = ((range.sourceEndMs * sampleRate.toLong()) / 1000L)
                .toInt()
                .coerceIn(srcStart, fullPcm.size)
            val sliceLen = min(srcEnd - srcStart, totalSamples - writeCursor)
            if (sliceLen <= 0) continue

            System.arraycopy(fullPcm, srcStart, output, writeCursor, sliceLen)

            val rampLen = min(fadeSamples, sliceLen / 4)
            if (rampLen > 0) {
                for (i in 0 until rampLen) {
                    val gain = i.toFloat() / rampLen.toFloat()
                    output[writeCursor + i] = (output[writeCursor + i] * gain).toInt().toShort()
                    val tailIdx = writeCursor + sliceLen - 1 - i
                    output[tailIdx] = (output[tailIdx] * gain).toInt().toShort()
                }
            }
            writeCursor += sliceLen
        }
        return output
    }
}
