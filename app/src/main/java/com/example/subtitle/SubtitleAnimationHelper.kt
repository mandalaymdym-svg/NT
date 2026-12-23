package com.example.subtitle

import com.example.model.SubtitleAnimationStyle
import kotlin.math.ceil

/**
 * Shared animation timing math used by both LivePreviewStage and GlVideoRenderer
 * so live subtitle previews match rendered MP4 frames accurately.
 */
object SubtitleAnimationHelper {

    const val POP_IN_DURATION_MS = 220L
    const val FADE_IN_DURATION_MS = 260L

    /**
     * Returns the character end-index (exclusive) up to which karaoke highlight applies.
     * Splits by whitespace/punctuation when available; otherwise steps smoothly by
     * character chunks so Burmese lines without spaces still highlight word-by-word.
     */
    fun computeKaraokeHighlightEndIndex(text: String, progress: Float): Int {
        if (text.isEmpty()) return 0
        val p = progress.coerceIn(0f, 1f)
        if (p <= 0.001f) return 0
        if (p >= 0.999f) return text.length

        // Collect word boundaries (non-whitespace runs)
        val wordEnds = mutableListOf<Int>()
        var inWord = false
        for (i in text.indices) {
            val isBreak = text[i].isWhitespace() || text[i] == '\n'
            if (!isBreak) {
                inWord = true
            } else if (inWord) {
                wordEnds.add(i)
                inWord = false
            }
        }
        if (inWord) wordEnds.add(text.length)

        // When Burmese sentences contain enough space-separated phrases, snap cleanly per phrase
        if (wordEnds.size >= 3) {
            val idx = ((p * wordEnds.size).toInt()).coerceIn(0, wordEnds.size - 1)
            return wordEnds[idx]
        }

        // Otherwise group characters into gentle Myanmar-safe clusters (avoid slicing combining marks)
        val clusterEnds = mutableListOf<Int>()
        var i = 0
        while (i < text.length) {
            var next = (i + 1).coerceAtMost(text.length)
            while (next < text.length && isMyanmarCombiningMark(text[next])) {
                next++
            }
            clusterEnds.add(next)
            i = next
        }
        if (clusterEnds.isEmpty()) return text.length
        val targetCluster = ceil(p * clusterEnds.size).toInt().coerceIn(1, clusterEnds.size)
        return clusterEnds[targetCluster - 1]
    }

    /**
     * Returns scale factor for POP_IN entrance (0.84 -> 1.07 overshoot -> 1.00 settle).
     */
    fun computePopInScale(elapsedMs: Long): Float {
        if (elapsedMs >= POP_IN_DURATION_MS) return 1.0f
        val t = (elapsedMs.coerceAtLeast(0L).toFloat() / POP_IN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        return if (t < 0.65f) {
            val u = t / 0.65f
            val easeOut = 1f - (1f - u) * (1f - u)
            0.84f + (1.07f - 0.84f) * easeOut
        } else {
            val u = (t - 0.65f) / 0.35f
            1.07f + (1.00f - 1.07f) * u
        }
    }

    /**
     * Returns opacity (0..1) for FADE_IN entrance.
     */
    fun computeFadeInAlpha(elapsedMs: Long): Float {
        if (elapsedMs >= FADE_IN_DURATION_MS) return 1.0f
        val t = (elapsedMs.coerceAtLeast(0L).toFloat() / FADE_IN_DURATION_MS.toFloat()).coerceIn(0f, 1f)
        return (1f - (1f - t) * (1f - t)).coerceIn(0.08f, 1f)
    }

    /**
     * Discrete cache bucket used by GlVideoRenderer to skip redundant bitmap uploads
     * once an entrance finishes or while karaoke stays on the same word.
     */
    fun computeRenderCacheBucket(
        style: SubtitleAnimationStyle,
        text: String,
        cueStartMs: Long,
        cueEndMs: Long,
        currentMs: Long
    ): Int {
        if (text.isEmpty()) return 0
        val elapsed = (currentMs - cueStartMs).coerceAtLeast(0L)
        val duration = (cueEndMs - cueStartMs).coerceAtLeast(1L)
        val progress = (elapsed.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        return when (style) {
            SubtitleAnimationStyle.STATIC -> 0
            SubtitleAnimationStyle.KARAOKE_HIGHLIGHT -> computeKaraokeHighlightEndIndex(text, progress)
            SubtitleAnimationStyle.POP_IN -> if (elapsed >= POP_IN_DURATION_MS) 999 else (elapsed / 32L).toInt()
            SubtitleAnimationStyle.FADE_IN -> if (elapsed >= FADE_IN_DURATION_MS) 999 else (elapsed / 35L).toInt()
        }
    }

    private fun isMyanmarCombiningMark(ch: Char): Boolean {
        val code = ch.code
        return code in 0x102B..0x103E ||
            code in 0x1056..0x1059 ||
            code in 0x105E..0x1060 ||
            code in 0x1062..0x1064 ||
            code in 0x1067..0x106D ||
            code in 0x1071..0x1074 ||
            code in 0x1082..0x108D ||
            code == 0x108F ||
            code in 0x109A..0x109D
    }
}
