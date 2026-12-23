package com.example.media

import com.example.model.SubtitleCue
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Selects the most engaging 2-5s dramatic clip from a movie recap to prepend as an
 * AI Hook / Teaser opening, and keeps audio + subtitle cue timelines locked in sync.
 */
object HookTeaserPlanner {

    private val DRAMA_KEYWORDS = listOf(
        "မထင်", "ကြောက်", "သတ်", "ချစ်", "အမှန်", "လျှို့ဝှက်",
        "အံ့သြ", "ပြေး", "ဒေါသ", "အသက်", "ရုတ်တရက်", "ထွက်ပြေး",
        "ပျောက်", "သေ", "ဖမ်း", "လက်စားချေ", "ကယ်", "သစ္စာ",
        "secret", "shock", "kill", "run", "never", "truth", "danger", "love"
    )

    data class TeaserPlan(
        val teaserStartMs: Long,
        val teaserDurationMs: Long,
        val sourceCueText: String
    )

    fun selectBestTeaser(
        contentDurationMs: Long,
        cues: List<SubtitleCue>,
        requestedDurationMs: Long
    ): TeaserPlan? {
        if (requestedDurationMs <= 0L || contentDurationMs < 6_000L) return null
        val safeTeaserMs = min(requestedDurationMs, contentDurationMs / 3L).coerceAtLeast(1_500L)
        val maxStartMs = (contentDurationMs - safeTeaserMs).coerceAtLeast(0L)
        if (maxStartMs <= 1_000L) return null

        val minPreferredStart = (contentDurationMs * 0.18f).toLong().coerceAtMost(maxStartMs)
        val maxPreferredStart = (contentDurationMs * 0.85f).toLong().coerceIn(minPreferredStart, maxStartMs)

        val candidates = cues.filter { it.startTimeMs in minPreferredStart..maxPreferredStart && it.subtitleText.isNotBlank() }
            .ifEmpty { cues.filter { it.startTimeMs <= maxStartMs && it.subtitleText.isNotBlank() } }

        val bestCue = candidates.maxByOrNull { cue ->
            scoreCueDrama(cue, contentDurationMs)
        }

        val startMs = (bestCue?.startTimeMs ?: (contentDurationMs * 0.45f).toLong())
            .coerceIn(0L, maxStartMs)
        return TeaserPlan(
            teaserStartMs = startMs,
            teaserDurationMs = safeTeaserMs,
            sourceCueText = bestCue?.displaySubtitleText.orEmpty()
        )
    }

    fun scoreCueDrama(cue: SubtitleCue, contentDurationMs: Long): Int {
        val text = cue.subtitleText
        var score = 0
        if (text.contains('!') || text.contains('！')) score += 18
        if (text.contains('?') || text.contains('？')) score += 14
        if (text.contains("...")) score += 8
        for (kw in DRAMA_KEYWORDS) {
            if (text.contains(kw, ignoreCase = true)) score += 10
        }
        // Prefer crisp punchy lines (12..65 chars)
        val len = text.trim().length
        if (len in 12..65) score += 8 else if (len > 90) score -= 4

        // Favor climax window (35%..78%) over opening intro
        if (contentDurationMs > 0L) {
            val pos = cue.startTimeMs.toFloat() / contentDurationMs.toFloat()
            if (pos in 0.35f..0.78f) score += 12
        }
        return score
    }

    /**
     * Prepends the sliced teaser audio with smooth fade-in/out so there are zero clicks or pops.
     */
    fun prependTeaserPcm(
        mainPcm: ShortArray,
        sampleRate: Int,
        teaserStartMs: Long,
        teaserDurationMs: Long
    ): ShortArray {
        if (mainPcm.isEmpty() || teaserDurationMs <= 0L) return mainPcm
        val teaserSamples = ((teaserDurationMs * sampleRate.toLong()) / 1000L).toInt().coerceAtLeast(1)
        val startIdx = ((teaserStartMs * sampleRate.toLong()) / 1000L).toInt()
            .coerceIn(0, (mainPcm.size - 1).coerceAtLeast(0))

        val out = ShortArray(teaserSamples + mainPcm.size)
        val copyLen = min(teaserSamples, (mainPcm.size - startIdx).coerceAtLeast(0))
        val fadeSamples = min(copyLen / 8, (sampleRate * 0.06f).roundToInt()).coerceAtLeast(1)

        for (i in 0 until copyLen) {
            var gain = 1.0f
            if (i < fadeSamples) {
                gain = i.toFloat() / fadeSamples.toFloat()
            } else if (i >= copyLen - fadeSamples) {
                gain = (copyLen - 1 - i).toFloat() / fadeSamples.toFloat()
            }
            out[i] = (mainPcm[startIdx + i] * gain).roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        // Smooth short fade-in on the start of the main recap after the teaser cut
        val mainFade = min(mainPcm.size, (sampleRate * 0.04f).roundToInt()).coerceAtLeast(1)
        for (i in mainPcm.indices) {
            val s = mainPcm[i]
            out[teaserSamples + i] = if (i < mainFade) {
                (s * (i.toFloat() / mainFade.toFloat())).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            } else {
                s
            }
        }
        return out
    }

    /**
     * Shifts all main subtitle cues after the teaser duration, and optionally shows the
     * selected teaser cue cleanly across the opening hook clip.
     */
    fun shiftCuesForTeaser(
        cues: List<SubtitleCue>,
        teaserPlan: TeaserPlan
    ): List<SubtitleCue> {
        val shift = teaserPlan.teaserDurationMs
        val shifted = cues.map { cue ->
            cue.copy(
                startTimeMs = cue.startTimeMs + shift,
                endTimeMs = cue.endTimeMs + shift
            )
        }
        if (teaserPlan.sourceCueText.isBlank()) return shifted
        val teaserCue = SubtitleCue(
            dialogueId = "hook_teaser",
            subtitleText = teaserPlan.sourceCueText,
            displaySubtitleText = teaserPlan.sourceCueText,
            startTimeMs = 150L,
            endTimeMs = (shift - 120L).coerceAtLeast(600L),
            voiceAudioPath = ""
        )
        return listOf(teaserCue) + shifted
    }
}
