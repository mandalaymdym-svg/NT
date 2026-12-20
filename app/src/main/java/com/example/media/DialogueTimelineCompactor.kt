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
        val totalSamples = ((unscaledDurationMs * sampleRate.toLong()) / 1000L)
            .toInt()
            .coerceAtLeast(sampleRate / 2)
        val concatenated = ShortArray(totalSamples)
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

            System.arraycopy(fullPcm, srcStart, concatenated, writeCursor, sliceLen)

            val rampLen = min(fadeSamples, sliceLen / 4)
            if (rampLen > 0) {
                for (i in 0 until rampLen) {
                    val gain = i.toFloat() / rampLen.toFloat()
                    concatenated[writeCursor + i] = (concatenated[writeCursor + i] * gain).toInt().toShort()
                    val tailIdx = writeCursor + sliceLen - 1 - i
                    concatenated[tailIdx] = (concatenated[tailIdx] * gain).toInt().toShort()
                }
            }
            writeCursor += sliceLen
        }

        return if (plan.playbackSpeedFactor > 1.01f) {
            timeScalePcm(concatenated, sampleRate, plan.playbackSpeedFactor)
        } else {
            concatenated
        }
    }

    /**
     * Pure-Kotlin pitch-preserving Hann-windowed overlap-add (OLA) time scaling.
     * Speeds up voiceover smoothly in 1.01x..1.35x without raising vocal pitch.
     */
    fun timeScalePcm(input: ShortArray, sampleRate: Int, speedFactor: Float): ShortArray {
        val factor = speedFactor.coerceIn(0.75f, 1.50f)
        if (input.isEmpty() || sampleRate <= 0 || kotlin.math.abs(factor - 1.0f) <= 0.01f) {
            return input
        }
        val windowSize = ((sampleRate * 0.028).toInt()).coerceIn(64, 2048) and 0xFFFFFFFE.toInt()
        val synHop = (windowSize / 2).coerceAtLeast(32)
        val anaHop = (synHop * factor).toInt().coerceAtLeast(1)
        if (input.size < windowSize * 2) {
            val outLen = (input.size / factor).toInt().coerceAtLeast(1)
            return ShortArray(outLen) { i ->
                val src = (i * factor).toInt().coerceIn(0, input.lastIndex)
                input[src]
            }
        }

        val outLen = (input.size / factor).toInt().coerceAtLeast(windowSize)
        val accum = FloatArray(outLen + windowSize)
        val weight = FloatArray(outLen + windowSize)
        val window = FloatArray(windowSize) { i ->
            (0.5 * (1.0 - kotlin.math.cos(2.0 * Math.PI * i / windowSize))).toFloat()
        }

        var inPos = 0
        var outPos = 0
        while (inPos + windowSize <= input.size && outPos < outLen) {
            for (i in 0 until windowSize) {
                val w = window[i]
                accum[outPos + i] += input[inPos + i] * w
                weight[outPos + i] += w
            }
            inPos += anaHop
            outPos += synHop
        }

        return ShortArray(outLen) { i ->
            val w = weight[i]
            val sample = if (w > 0.0001f) accum[i] / w else 0f
            sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }
}
