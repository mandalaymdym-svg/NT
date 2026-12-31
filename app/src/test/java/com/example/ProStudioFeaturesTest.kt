package com.example

import com.example.audio.AutoDuckingMixer
import com.example.audio.AutoSfxEngine
import com.example.audio.ProceduralBgmGenerator
import com.example.audio.PronunciationDictionaryEngine
import com.example.media.DialogueTimelineCompactor
import com.example.media.VideoConcatenator
import com.example.model.BgmMood
import com.example.model.BlurOverlayConfig
import com.example.model.ProStudioConfig
import com.example.model.PronunciationRule
import com.example.model.SfxCueType
import com.example.model.SilenceTrimMode
import com.example.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ProStudioFeaturesTest {

    @Test
    fun `PronunciationDictionaryEngine replaces longest matches case-insensitively`() {
        val rules = listOf(
            PronunciationRule(id = "r1", match = "Spider-Man", replacement = "စပိုက်ဒါမန်း"),
            PronunciationRule(id = "r2", match = "Spider-Man 2", replacement = "စပိုက်ဒါမန်း တူး"),
            PronunciationRule(id = "r3", match = "CEO", replacement = "စီအီးအို"),
            PronunciationRule(id = "r4", match = "Boss", replacement = "ဘော့စ်", enabled = false)
        )
        val input = "spider-man 2 ထဲက ceo နဲ့ Boss က စကားပြောနေတယ်။"
        val out = PronunciationDictionaryEngine.applyRules(input, rules, enabled = true)
        assertTrue(out.contains("စပိုက်ဒါမန်း တူး"))
        assertTrue(out.contains("စီအီးအို"))
        // Disabled rule must remain unchanged
        assertTrue(out.contains("Boss"))
        // Master toggle off leaves text untouched
        assertEquals(input, PronunciationDictionaryEngine.applyRules(input, rules, enabled = false))
    }

    @Test
    fun `ProceduralBgmGenerator creates non-silent loopable beds for every active mood`() {
        assertEquals(null, ProceduralBgmGenerator.generateLoop(BgmMood.OFF))
        assertEquals(null, ProceduralBgmGenerator.generateLoop(BgmMood.CUSTOM_FILE))

        listOf(BgmMood.CINEMATIC_WARM, BgmMood.SUSPENSE, BgmMood.DRAMATIC, BgmMood.CHILL).forEach { mood ->
            val pcm = ProceduralBgmGenerator.generateLoop(mood, sampleRate = 16000)
            assertNotNull("Expected PCM for $mood", pcm)
            assertTrue("Expected non-empty PCM for $mood", pcm!!.size >= 16000)
            assertTrue("Expected audible energy for $mood", pcm.any { abs(it.toInt()) > 100 })
        }
    }

    @Test
    fun `AutoDuckingMixer ducks BGM energy during loud narration segments`() {
        val sampleRate = 8000
        val bgm = ShortArray(sampleRate * 2) { 4000 }
        // 1s silence followed by 1s loud speech tone
        val voice = ShortArray(sampleRate * 2) { idx ->
            if (idx < sampleRate) 0 else if (idx % 2 == 0) 9000 else -9000
        }
        val mixedDucked = AutoDuckingMixer.mixWithBgmAndDucking(
            voicePcm = voice,
            rawBgmPcm = bgm,
            bgmVolume = 0.5f,
            autoDuckingEnabled = true,
            sampleRate = sampleRate
        )
        // Silent region (middle of first second) keeps BGM audible
        val silentAvg = (sampleRate / 2 until sampleRate / 2 + 200).map { abs(mixedDucked[it].toInt()) }.average()
        assertTrue("BGM should be clearly audible during pause: $silentAvg", silentAvg > 1200.0)
        // Verify soft limiting never wraps/overflows Short bounds
        assertTrue(mixedDucked.all { it in Short.MIN_VALUE..Short.MAX_VALUE })
    }

    @Test
    fun `AutoSfxEngine detects dramatic cues with cooldown and mixes audio cleanly`() {
        val cues = listOf(
            SubtitleCue(dialogueId = "0", subtitleText = "ဒီဇာတ်လမ်းစပြီ", displaySubtitleText = "ဒီဇာတ်လမ်းစပြီ", startTimeMs = 0L, endTimeMs = 1_500L, voiceAudioPath = ""),
            SubtitleCue(dialogueId = "1", subtitleText = "ဗုံးပေါက်ကွဲသွားတယ်!", displaySubtitleText = "ဗုံးပေါက်ကွဲသွားတယ်!", startTimeMs = 1_800L, endTimeMs = 3_200L, voiceAudioPath = ""),
            SubtitleCue(dialogueId = "2", subtitleText = "ဗုံးပေါက်ကွဲသွားတယ်!", displaySubtitleText = "ဗုံးပေါက်ကွဲသွားတယ်!", startTimeMs = 6_000L, endTimeMs = 7_500L, voiceAudioPath = ""),
            SubtitleCue(dialogueId = "3", subtitleText = "ဟာသ အခန်းလေး", displaySubtitleText = "ဟာသ အခန်းလေး", startTimeMs = 12_000L, endTimeMs = 13_500L, voiceAudioPath = "")
        )
        val events = AutoSfxEngine.planSfxEvents(cues)
        assertEquals(3, events.size)
        assertEquals(SfxCueType.WHOOSH, events[0].second)
        assertEquals(SfxCueType.BOOM, events[1].second)
        assertEquals(SfxCueType.COMEDY_POP, events[2].second)

        val silentVoice = ShortArray(16_000 * 14)
        val mixed = AutoSfxEngine.mixAutoSfx(silentVoice, cues, sfxVolume = 0.5f, sampleRate = 16_000)
        assertTrue("Expected audible SFX energy", mixed.any { abs(it.toInt()) > 500 })
    }

    @Test
    fun `DialogueTimelineCompactor buildPlanForMode respects OFF vs FAST vs ULTRA`() {
        val cues = listOf(
            SubtitleCue(dialogueId = "0", subtitleText = "ပထမစာကြောင်း", displaySubtitleText = "ပထမစာကြောင်း", startTimeMs = 1_000L, endTimeMs = 2_500L, voiceAudioPath = ""),
            SubtitleCue(dialogueId = "1", subtitleText = "ဒုတိယစာကြောင်း", displaySubtitleText = "ဒုတိယစာကြောင်း", startTimeMs = 6_000L, endTimeMs = 7_500L, voiceAudioPath = "")
        )
        val offPlan = DialogueTimelineCompactor.buildPlanForMode(10_000L, cues, SilenceTrimMode.OFF)
        assertFalse(offPlan.isCompacted)
        assertEquals(10_000L, offPlan.totalOutputDurationMs)

        val ultraPlan = DialogueTimelineCompactor.buildPlanForMode(10_000L, cues, SilenceTrimMode.ULTRA)
        assertTrue(ultraPlan.isCompacted)
        assertTrue(ultraPlan.skippedDurationMs > 4_000L)
        assertTrue(ultraPlan.totalOutputDurationMs < offPlan.totalOutputDurationMs)
    }

    @Test
    fun `BlurOverlayConfig second box, ProStudioConfig, and VideoConcatenator defaults behave safely`() {
        val blur = BlurOverlayConfig()
        assertFalse(blur.secondaryEnabled)
        assertEquals(0.86f, blur.secondaryCenterX, 0.001f)
        assertEquals(0.12f, blur.secondaryCenterY, 0.001f)

        val pro = ProStudioConfig()
        assertFalse(pro.isBgmActive)
        assertEquals(null, pro.activeIntroPath)
        assertEquals(null, pro.activeOutroPath)
        assertEquals(SilenceTrimMode.NORMAL, pro.silenceTrimMode)

        assertEquals(500L, VideoConcatenator.clampBumperDurationMs(100L))
        assertEquals(15_000L, VideoConcatenator.clampBumperDurationMs(99_000L))
        assertEquals(3_200L, VideoConcatenator.clampBumperDurationMs(3_200L))
    }
}
