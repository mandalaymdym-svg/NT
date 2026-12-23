package com.example

import com.example.audio.VoiceClarityProcessor
import com.example.media.HookTeaserPlanner
import com.example.model.BrandedOutroConfig
import com.example.model.HookTeaserConfig
import com.example.model.SubtitleCue
import com.example.model.VoiceEqPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class HookOutroVoiceTest {

    private fun cue(id: String, text: String, startMs: Long, endMs: Long) = SubtitleCue(
        dialogueId = id,
        subtitleText = text,
        displaySubtitleText = text,
        startTimeMs = startMs,
        endTimeMs = endMs,
        voiceAudioPath = ""
    )

    @Test
    fun hookTeaser_skipsShortVideosUnderSixSeconds() {
        val cues = listOf(cue("1", "မထင်ထားတဲ့ အမှန်တရား!", 1000L, 2500L))
        assertNull(HookTeaserPlanner.selectBestTeaser(4500L, cues, 3000L))
    }

    @Test
    fun hookTeaser_prefersDramaticClimaxCueOverFlatIntro() {
        val cues = listOf(
            cue("1", "သူတို့ အိမ်ကထွက်လာကြတယ်", 500L, 2500L),
            cue("2", "ဒါပေမဲ့ မထင်ထားတဲ့ လျှို့ဝှက်ချက်ကို သိလိုက်ရတယ်!", 14_000L, 17_000L),
            cue("3", "အဲဒီနောက် ဆက်သွားကြတယ်", 26_000L, 28_000L)
        )
        val plan = HookTeaserPlanner.selectBestTeaser(30_000L, cues, 3000L)
        assertNotNull(plan)
        assertEquals(14_000L, plan!!.teaserStartMs)
        assertEquals(3000L, plan.teaserDurationMs)
    }

    @Test
    fun hookTeaser_prependPcmHasExpectedLengthAndSmoothEdges() {
        val sr = 16_000
        val main = ShortArray(sr * 10) { i -> (sin(2.0 * PI * 440.0 * i / sr) * 12_000.0).toInt().toShort() }
        val result = HookTeaserPlanner.prependTeaserPcm(
            mainPcm = main,
            sampleRate = sr,
            teaserStartMs = 4_000L,
            teaserDurationMs = 2_000L
        )
        assertEquals(sr * 12, result.size)
        // Fade-in starts cleanly near zero so there's no click/pop
        assertEquals(0, abs(result[0].toInt()))
        // Main track also starts smoothly after teaser cut
        assertEquals(0, abs(result[sr * 2].toInt()))
    }

    @Test
    fun hookTeaser_shiftCuesMovesOriginalCuesAndPrependsHookCue() {
        val cues = listOf(
            cue("1", "ပထမစာတန်း", 0L, 2000L),
            cue("2", "အံ့သြစရာ အဆုံးသတ်!", 8000L, 10_000L)
        )
        val plan = HookTeaserPlanner.TeaserPlan(8000L, 3000L, "အံ့သြစရာ အဆုံးသတ်!")
        val shifted = HookTeaserPlanner.shiftCuesForTeaser(cues, plan)
        assertEquals(3, shifted.size)
        assertEquals("hook_teaser", shifted[0].dialogueId)
        assertEquals(3000L, shifted[1].startTimeMs)
        assertEquals(5000L, shifted[1].endTimeMs)
        assertEquals(11_000L, shifted[2].startTimeMs)
    }

    @Test
    fun voiceClarity_naturalWithoutNoiseReduceReturnsInputUnchanged() {
        val input = ShortArray(1000) { (it % 2000 - 1000).toShort() }
        val output = VoiceClarityProcessor.processPcm(input, 44_100, VoiceEqPreset.NATURAL, noiseReduce = false)
        assertSame(input, output)
    }

    @Test
    fun voiceClarity_crispTiktokBoostsSpeechPresenceWithoutClipping() {
        val sr = 44_100
        val speech = ShortArray(sr) { i ->
            (sin(2.0 * PI * 3200.0 * i / sr) * 18_000.0).toInt().toShort()
        }
        val processed = VoiceClarityProcessor.processPcm(speech, sr, VoiceEqPreset.CRISP_TIKTOK, noiseReduce = false)
        assertEquals(speech.size, processed.size)
        val inRms = rms(speech)
        val outRms = rms(processed)
        assertTrue("Expected CRISP_TIKTOK to boost 3.2kHz presence RMS (in=$inRms, out=$outRms)", outRms > inRms * 1.1)
        assertTrue(processed.all { it in Short.MIN_VALUE..Short.MAX_VALUE })
    }

    @Test
    fun voiceClarity_noiseReduceAttenuatesQuietFloor() {
        val sr = 44_100
        val quietHiss = ShortArray(sr / 2) { i ->
            (sin(2.0 * PI * 1200.0 * i / sr) * 120.0).toInt().toShort()
        }
        val cleaned = VoiceClarityProcessor.processPcm(quietHiss, sr, VoiceEqPreset.NATURAL, noiseReduce = true)
        // Measure tail after gate settles
        val tailIn = rms(quietHiss, start = sr / 4)
        val tailOut = rms(cleaned, start = sr / 4)
        assertTrue("Expected noise gate to attenuate quiet floor (in=$tailIn, out=$tailOut)", tailOut < tailIn * 0.45)
    }

    @Test
    fun configs_clampDurationAndParsePresetSafely() {
        assertEquals(2000L, HookTeaserConfig(enabled = true, durationSec = 0).effectiveDurationMs)
        assertEquals(5000L, HookTeaserConfig(enabled = true, durationSec = 9).effectiveDurationMs)
        assertEquals(0L, HookTeaserConfig(enabled = false, durationSec = 4).effectiveDurationMs)
        assertEquals(2000L, BrandedOutroConfig(enabled = true, durationSec = -2).effectiveDurationMs)
        assertEquals(5000L, BrandedOutroConfig(enabled = true, durationSec = 10).effectiveDurationMs)
        assertEquals(0L, BrandedOutroConfig(enabled = false, durationSec = 3).effectiveDurationMs)
        assertEquals(VoiceEqPreset.CRISP_TIKTOK, VoiceEqPreset.fromName("crisp_tiktok"))
        assertEquals(VoiceEqPreset.NATURAL, VoiceEqPreset.fromName("UNKNOWN"))
    }

    private fun rms(samples: ShortArray, start: Int = 0): Double {
        var sum = 0.0
        val count = (samples.size - start).coerceAtLeast(1)
        for (i in start until samples.size) {
            val v = samples[i].toDouble()
            sum += v * v
        }
        return sqrt(sum / count)
    }
}
