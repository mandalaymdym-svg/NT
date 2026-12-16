package com.example.subtitle

import com.example.model.SubtitleConfig
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontFamily
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

data class ResponsiveSubtitleMetrics(
    val fontSizePx: Float,
    val strokeWidthPx: Float,
    val boxWidthPx: Int,
    val safeMarginXPx: Float,
    val safeMarginYPx: Float,
    val normalizedVerticalPos: Float,
    val normalizedHorizontalPos: Float
)

object SubtitleCueGenerator {

    /**
     * Generates SubtitleCues strictly from Part 2's voiced Dialogue Timeline
     * (finalStartMs / finalEndMs measured from Nara Mini v1 audio, never character-count guesses).
     */
    fun generateCues(
        segments: List<TranscriptSegment>,
        fontFamily: SubtitleFontFamily,
        aspectRatioOption: VideoAspectRatioOption,
        requireVoiceAudio: Boolean = false
    ): List<SubtitleCue> {
        if (segments.isEmpty()) return emptyList()

        val sorted = segments.sortedWith(
            compareBy<TranscriptSegment> {
                if (it.finalEndMs > it.finalStartMs) it.finalStartMs else it.startMs
            }.thenBy { it.index }
        )

        val maxCharsPerLine = when (aspectRatioOption) {
            VideoAspectRatioOption.RATIO_9_16 -> 26
            VideoAspectRatioOption.RATIO_16_9 -> 44
            VideoAspectRatioOption.ORIGINAL -> 36
        }

        val rawCues = mutableListOf<SubtitleCue>()
        for (seg in sorted) {
            val unicodeText = seg.burmeseText.trim()
            if (unicodeText.isEmpty()) continue

            val audioPath = seg.voiceAudioPath.orEmpty().trim()
            if (requireVoiceAudio && audioPath.isEmpty()) {
                throw IllegalStateException("Dialogue #${seg.index + 1} အတွက် Nara Mini v1 အသံဖိုင် မတွေ့ရှိပါ။")
            }

            val rawStart = if (seg.finalEndMs > seg.finalStartMs) seg.finalStartMs else seg.startMs
            val rawEnd = if (seg.finalEndMs > seg.finalStartMs) seg.finalEndMs else seg.endMs
            val safeStart = rawStart.coerceAtLeast(0L)
            val safeEnd = max(rawEnd, safeStart + 250L)

            val wrappedUnicode = wrapBurmeseLines(unicodeText, maxCharsPerLine)
            val convertedDisplay = MyanmarSubtitleConverter.toDisplayText(wrappedUnicode, fontFamily)
            MyanmarSubtitleConverter.validateConversion(wrappedUnicode, convertedDisplay, fontFamily)

            rawCues.add(
                SubtitleCue(
                    dialogueId = "dlg_${seg.index}_${seg.speakerLabel ?: "SPK"}",
                    subtitleText = unicodeText,
                    displaySubtitleText = convertedDisplay,
                    startTimeMs = safeStart,
                    endTimeMs = safeEnd,
                    voiceAudioPath = audioPath,
                    speakerLabel = seg.speakerLabel
                )
            )
        }

        // Prevent adjacent cues from overlapping visually on screen
        val nonOverlapping = mutableListOf<SubtitleCue>()
        for (i in rawCues.indices) {
            val current = rawCues[i]
            val nextStart = rawCues.getOrNull(i + 1)?.startTimeMs
            val clampedEnd = if (nextStart != null && current.endTimeMs > nextStart) {
                max(current.startTimeMs + 200L, nextStart - 20L)
            } else {
                current.endTimeMs
            }
            val prevEnd = nonOverlapping.lastOrNull()?.endTimeMs
            val clampedStart = if (prevEnd != null && current.startTimeMs < prevEnd) {
                prevEnd + 10L
            } else {
                current.startTimeMs
            }
            nonOverlapping.add(
                current.copy(
                    startTimeMs = clampedStart,
                    endTimeMs = max(clampedStart + 180L, clampedEnd)
                )
            )
        }
        return nonOverlapping
    }

    /**
     * Wraps long Burmese dialogue into natural balanced lines without breaking combining marks
     * and keeping maximum 2-3 readable lines inside frame bounds.
     */
    fun wrapBurmeseLines(text: String, maxCharsPerLine: Int): String {
        val cleaned = text.replace(Regex("\\s+"), " ").trim()
        if (cleaned.length <= maxCharsPerLine) return cleaned

        val lines = mutableListOf<String>()
        var cursor = 0
        while (cursor < cleaned.length) {
            val remaining = cleaned.length - cursor
            if (remaining <= maxCharsPerLine) {
                lines.add(cleaned.substring(cursor).trim())
                break
            }

            val windowEnd = min(cleaned.length, cursor + maxCharsPerLine)
            var splitAt = -1
            for (i in windowEnd downTo (cursor + maxCharsPerLine / 2).coerceAtLeast(cursor + 1)) {
                val ch = cleaned[i - 1]
                if (ch == ' ' || ch == '။' || ch == '၊' || ch == ',' || ch == '.') {
                    splitAt = i
                    break
                }
            }
            if (splitAt == -1) {
                // Split at a valid Myanmar base consonant/syllable onset (never before combining marks)
                for (i in windowEnd downTo (cursor + maxCharsPerLine / 2).coerceAtLeast(cursor + 1)) {
                    val ch = if (i < cleaned.length) cleaned[i] else ' '
                    if (!isMyanmarCombiningMark(ch)) {
                        splitAt = i
                        break
                    }
                }
            }
            if (splitAt <= cursor) splitAt = windowEnd

            val segment = cleaned.substring(cursor, splitAt).trim()
            if (segment.isNotEmpty()) lines.add(segment)
            cursor = splitAt
            while (cursor < cleaned.length && cleaned[cursor] == ' ') cursor++
        }
        return lines.joinToString("\n")
    }

    private fun isMyanmarCombiningMark(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x102B..0x103E) ||
            (code in 0x1056..0x1059) ||
            (code in 0x105E..0x1060) ||
            (code in 0x1062..0x1064) ||
            (code in 0x1067..0x106D) ||
            (code in 0x1071..0x1074) ||
            (code in 0x1082..0x108D) ||
            code == 0x108F ||
            (code in 0x109A..0x109D)
    }

    /**
     * Computes resolution-adaptive normalized layout metrics shared across
     * Video Output Ratios (9:16, 16:9, Original) so subtitles stay visible, legible,
     * and never clip outside the video frame.
     */
    fun computeResponsiveMetrics(
        outWidth: Int,
        outHeight: Int,
        config: SubtitleConfig
    ): ResponsiveSubtitleMetrics {
        val w = outWidth.coerceAtLeast(16).toFloat()
        val h = outHeight.coerceAtLeast(16).toFloat()
        val shortSide = min(w, h)
        val aspect = w / h

        // Slightly narrower width fraction on widescreen 16:9 for natural cinematic line lengths,
        // wider safe fraction on 9:16 vertical so lines wrap cleanly without side clipping.
        val adaptiveWidthFrac = if (aspect < 0.8f) {
            config.maxWidthFraction.coerceIn(0.60f, 0.92f)
        } else {
            config.maxWidthFraction.coerceIn(0.55f, 0.86f)
        }
        val boxWidthPx = (w * adaptiveWidthFrac).toInt().coerceAtLeast(120)

        // Scale font smoothly relative to short edge, adjusted gently for 9:16 vs 16:9
        val scaleFactor = if (aspect < 0.8f) shortSide / 360f else shortSide / 340f
        val fontSizePx = (config.fontSizeSp.coerceIn(14f, 36f) * scaleFactor).coerceAtLeast(18f)
        val strokeWidthPx = (config.outlineThickness.coerceIn(2f, 12f) * (shortSide / 420f)).coerceAtLeast(3.5f)

        val safeMarginXPx = max(16f, w * 0.04f)
        val safeMarginYPx = max(24f, h * 0.045f)

        return ResponsiveSubtitleMetrics(
            fontSizePx = fontSizePx,
            strokeWidthPx = strokeWidthPx,
            boxWidthPx = boxWidthPx,
            safeMarginXPx = safeMarginXPx,
            safeMarginYPx = safeMarginYPx,
            normalizedVerticalPos = config.verticalPosition.coerceIn(0.08f, 0.92f),
            normalizedHorizontalPos = config.horizontalPosition.coerceIn(0.15f, 0.85f)
        )
    }

    fun toSrtContent(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSrtTime(cue.startTimeMs))
                .append(" --> ")
                .append(formatSrtTime(cue.endTimeMs))
                .append('\n')
            sb.append(cue.subtitleText).append("\n\n")
        }
        return sb.toString()
    }

    private fun formatSrtTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val hours = clamped / 3_600_000L
        val mins = (clamped % 3_600_000L) / 60_000L
        val secs = (clamped % 60_000L) / 1_000L
        val millis = clamped % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, millis)
    }
}
