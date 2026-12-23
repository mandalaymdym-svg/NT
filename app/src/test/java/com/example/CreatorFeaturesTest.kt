package com.example

import com.example.media.GlVideoRenderer
import com.example.model.CopyrightSafeConfig
import com.example.model.StudioOverlayConfig
import com.example.model.StylePreset
import com.example.model.SubtitleAnimationStyle
import com.example.model.SubtitleConfig
import com.example.subtitle.SubtitleAnimationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CreatorFeaturesTest {

    @Test
    fun copyrightSafeConfig_inactiveWhenDisabled_clampsWhenEnabled() {
        val disabled = CopyrightSafeConfig(
            enabled = false,
            mirrorFlip = true,
            zoomFactor = 1.09f,
            colorShift = true,
            speedFactor = 1.06f
        )
        assertFalse(disabled.activeMirrorFlip)
        assertFalse(disabled.activeColorShift)
        assertEquals(1.0f, disabled.activeZoomFactor, 0.0001f)
        assertEquals(1.0f, disabled.activeSpeedFactor, 0.0001f)

        val enabled = CopyrightSafeConfig(
            enabled = true,
            mirrorFlip = true,
            zoomFactor = 1.50f,
            colorShift = true,
            speedFactor = 1.40f
        )
        assertTrue(enabled.activeMirrorFlip)
        assertTrue(enabled.activeColorShift)
        assertEquals(1.12f, enabled.activeZoomFactor, 0.0001f)
        assertEquals(1.08f, enabled.activeSpeedFactor, 0.0001f)
    }

    @Test
    fun computeAdjustedDurationMs_respectsSpeedShift() {
        val baseMs = 10_300L
        assertEquals(baseMs, GlVideoRenderer.computeAdjustedDurationMs(baseMs, CopyrightSafeConfig(enabled = false, speedFactor = 1.03f)))
        assertEquals(10_000L, GlVideoRenderer.computeAdjustedDurationMs(baseMs, CopyrightSafeConfig(enabled = true, speedFactor = 1.03f)))
    }

    @Test
    fun karaokeHighlight_handlesPhrasesAndBurmeseMarks() {
        val phrase = "ဒီဇာတ်လမ်းလေး အရမ်း ကောင်းတယ် နော်"
        assertEquals(0, SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(phrase, 0f))
        assertEquals(phrase.length, SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(phrase, 1f))
        val mid = SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(phrase, 0.5f)
        assertTrue("Mid index should be inside phrase: $mid", mid in 1 until phrase.length)

        val compactMyanmar = "မြန်မာစာတန်း"
        val end1 = SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(compactMyanmar, 0.3f)
        assertTrue(end1 in 1..compactMyanmar.length)
        // Ensure we didn't split directly before a Myanmar combining vowel/medial sign
        if (end1 < compactMyanmar.length) {
            val nextCode = compactMyanmar[end1].code
            assertFalse("Split inside combining mark at $end1", nextCode in 0x102B..0x103E)
        }
    }

    @Test
    fun popInAndFadeIn_followExpectedCurves() {
        val startScale = SubtitleAnimationHelper.computePopInScale(0L)
        val overshootScale = SubtitleAnimationHelper.computePopInScale(140L)
        val settledScale = SubtitleAnimationHelper.computePopInScale(300L)
        assertTrue(startScale < 0.90f)
        assertTrue(overshootScale > 1.00f)
        assertEquals(1.0f, settledScale, 0.0001f)

        val startAlpha = SubtitleAnimationHelper.computeFadeInAlpha(0L)
        val midAlpha = SubtitleAnimationHelper.computeFadeInAlpha(130L)
        val settledAlpha = SubtitleAnimationHelper.computeFadeInAlpha(400L)
        assertTrue(startAlpha < midAlpha)
        assertEquals(1.0f, settledAlpha, 0.0001f)
    }

    @Test
    fun renderCacheBucket_stabilizesAfterEntrance() {
        assertEquals(
            SubtitleAnimationHelper.computeRenderCacheBucket(SubtitleAnimationStyle.POP_IN, "hello", 100L, 1000L, 400L),
            SubtitleAnimationHelper.computeRenderCacheBucket(SubtitleAnimationStyle.POP_IN, "hello", 100L, 1000L, 900L)
        )
        assertEquals(
            SubtitleAnimationHelper.computeRenderCacheBucket(SubtitleAnimationStyle.FADE_IN, "hello", 100L, 1000L, 500L),
            SubtitleAnimationHelper.computeRenderCacheBucket(SubtitleAnimationStyle.FADE_IN, "hello", 100L, 1000L, 950L)
        )
    }

    @Test
    fun stylePreset_roundTripsAnimationAndCopyrightSafeConfig() {
        val preset = StylePreset(
            id = "p1",
            name = "Karaoke Safe",
            overlayConfig = StudioOverlayConfig(
                subtitleConfig = SubtitleConfig(
                    animationStyle = SubtitleAnimationStyle.KARAOKE_HIGHLIGHT,
                    highlightColorArgb = 0xFF38BDF8.toInt()
                ),
                copyrightSafeConfig = CopyrightSafeConfig(
                    enabled = true,
                    mirrorFlip = false,
                    zoomFactor = 1.07f,
                    colorShift = true,
                    speedFactor = 1.04f
                )
            )
        )
        val decoded = StylePreset.decodeList(StylePreset.encodeList(listOf(preset)))
        assertEquals(1, decoded.size)
        val sub = decoded[0].overlayConfig.subtitleConfig
        val cs = decoded[0].overlayConfig.copyrightSafeConfig
        assertEquals(SubtitleAnimationStyle.KARAOKE_HIGHLIGHT, sub.animationStyle)
        assertEquals(0xFF38BDF8.toInt(), sub.highlightColorArgb)
        assertTrue(cs.enabled)
        assertFalse(cs.mirrorFlip)
        assertEquals(1.07f, cs.zoomFactor, 0.001f)
        assertTrue(cs.colorShift)
        assertEquals(1.04f, cs.speedFactor, 0.001f)
    }
}
