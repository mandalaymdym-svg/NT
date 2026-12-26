package com.example

import com.example.media.VideoProcessor
import com.example.model.ContentTone
import com.example.model.TranscriptSegment
import com.example.network.RecapApiClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BurmeseTranslationAndSyncTest {

    private val client = RecapApiClient()

    @Test
    fun `sanitizeBurmeseOutput normalizes informal pi and duplicate particles while keeping intense dialogue`() {
        assertEquals("သေတော့မယ်!", client.sanitizeBurmeseOutput("သေတော့မယ်!"))
        assertEquals("ငါတို့အကုန် သေတော့မှာပဲ!", client.sanitizeBurmeseOutput("ငါတို့အကုန် သေတော့မှာပဲ!"))
        assertEquals("သေချင်နေပြီလား", client.sanitizeBurmeseOutput("သေချင်နေပီလားလား"))
        assertEquals("သေချင်နေပြီလား။", client.sanitizeBurmeseOutput("သေချင်နေပီလားလား။"))
        assertEquals("အိမ်ကို သွားပြီနော်", client.sanitizeBurmeseOutput("အိမ်ကို သွားပီနော်"))
        assertEquals("ပြီးပြီပဲ", client.sanitizeBurmeseOutput("ပြီးပီပဲ"))
        assertEquals("ဒါပေမဲ့ မရဘူး။", client.sanitizeBurmeseOutput("ဒါပေမယ့် မရဘူးဘူး။။"))
        assertEquals("ဟုတ်တယ်!", client.sanitizeBurmeseOutput("ဟုတ်တယ်တယ်!!"))
        assertEquals("ဘာဖြစ်တာလဲ?", client.sanitizeBurmeseOutput("ဘာဖြစ်တာလဲလဲ??"))
    }

    @Test
    fun `sanitizeBurmeseOutput preserves valid Burmese reduplications and non-particle pi words`() {
        assertEquals("ဟားဟား ရယ်ရတယ်", client.sanitizeBurmeseOutput("ဟားဟား ရယ်ရတယ်"))
        assertEquals("သူမက လှလှလေး", client.sanitizeBurmeseOutput("သူမက လှလှလေး"))
        assertEquals("ကြာလေလေ ပိုကောင်းလေလေ", client.sanitizeBurmeseOutput("ကြာလေလေ ပိုကောင်းလေလေ"))
        assertEquals("ပေါ့ပေါ့ပါးပါး နေပါ", client.sanitizeBurmeseOutput("ပေါ့ပေါ့ပါးပါး နေပါ"))
        assertEquals("မယ်မယ် နေကောင်းလား?", client.sanitizeBurmeseOutput("မယ်မယ် နေကောင်းလား?"))
        assertEquals("ပီတိ ဖြစ်မိတယ်", client.sanitizeBurmeseOutput("ပီတိ ဖြစ်မိတယ်"))
        assertEquals("ကော်ပီ တစ်ခွက် ပေးပါ", client.sanitizeBurmeseOutput("ကော်ပီ တစ်ခွက် ပေးပါ"))
    }

    @Test
    fun `translation prompt includes everyday fidelity rules and read-only preceding context`() {
        val ctx = listOf(
            TranscriptSegment(0, startMs = 0L, endMs = 1500L, originalText = "Get out of my way!", speakerLabel = "A")
        )
        val chunk = listOf(
            TranscriptSegment(1, startMs = 1600L, endMs = 3100L, originalText = "Do you want to die?", speakerLabel = "A")
        )
        val prompt = client.buildTranslationPrompt(chunk, durationMs = 10_000L, tone = ContentTone.THRILLER, precedingContext = ctx)

        assertTrue(prompt.contains("preceding_context"))
        assertTrue(prompt.contains("Get out of my way!"))
        assertTrue(prompt.contains("သေတော့မယ်"))
        assertTrue(prompt.contains("သေချင်နေပြီလား"))
        assertTrue(prompt.contains("Do you want to die?"))
        assertTrue(prompt.contains("လားလား"))
    }

    @Test
    fun `gemini payload disables safety over-blocking for fictional movie dialogue`() {
        val payload = client.buildGeminiGeneratePayload(
            systemPrompt = "system",
            userPrompt = "user",
            useJsonMime = true,
            disableThinking = true,
            includeSafetySettings = true
        )
        val safety = payload.getJSONArray("safetySettings")
        assertEquals(4, safety.length())
        for (i in 0 until safety.length()) {
            assertEquals("BLOCK_NONE", safety.getJSONObject(i).getString("threshold"))
        }
        assertEquals(0.15, payload.getJSONObject("generationConfig").getDouble("temperature"), 0.001)
    }

    @Test
    fun `timeline assembler trims dead leading silence so voiceover enters tightly on cue`() {
        val sampleRate = 44100
        val leadSilence = (sampleRate * 0.35).toInt()
        val speechSamples = (sampleRate * 0.90).toInt()
        val tailSilence = (sampleRate * 0.25).toInt()
        val clip = ShortArray(leadSilence + speechSamples + tailSilence) { i ->
            if (i in leadSilence until (leadSilence + speechSamples)) {
                (15000.0 * sin(2.0 * Math.PI * 360.0 * i / sampleRate)).roundToInt().toShort()
            } else 0
        }
        val seg = TranscriptSegment(0, startMs = 1000L, endMs = 2000L, originalText = "I'm gonna die!", burmeseText = "သေတော့မယ်!")
        val result = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 3000L,
            clips = listOf(seg to clip),
            sampleRate = sampleRate,
            voiceVolumeLevel = 1.0f
        )

        val placed = result.syncedSegments.single()
        assertEquals(1000L, placed.finalStartMs)
        // Trimmed speech (~0.95s with small lead/tail margins) fits cleanly without the 0.6s dead air
        val placedDur = placed.finalEndMs - placed.finalStartMs
        assertTrue("Expected trimmed duration <= 1050ms, got ${placedDur}ms", placedDur <= 1050L)
        assertFalse("Expected no timing conflict after silence trim", placed.hasTimingConflict)
    }

    @Test
    fun `timeline assembler gently WSOLA fits moderate overflow to stop cascading character drift`() {
        val sampleRate = 44100
        // Clip is 1.40s speech inside a 1.20s slot (next speaker starts at 1.24s) -> ~1.16x natural speedup
        val clip1 = ShortArray((sampleRate * 1.40).toInt()) { i ->
            (16000.0 * sin(2.0 * Math.PI * 320.0 * i / sampleRate)).roundToInt().toShort()
        }
        val clip2 = ShortArray((sampleRate * 0.90).toInt()) { i ->
            (16000.0 * sin(2.0 * Math.PI * 440.0 * i / sampleRate)).roundToInt().toShort()
        }
        val seg1 = TranscriptSegment(0, startMs = 0L, endMs = 1200L, originalText = "Stop right there!", burmeseText = "အဲဒီမှာ ရပ်လိုက်!")
        val seg2 = TranscriptSegment(1, startMs = 1240L, endMs = 2400L, originalText = "Who are you?", burmeseText = "မင်း ဘယ်သူလဲ?")

        val result = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 3000L,
            clips = listOf(seg1 to clip1, seg2 to clip2),
            sampleRate = sampleRate,
            voiceVolumeLevel = 1.0f
        )

        val s1 = result.syncedSegments[0]
        val s2 = result.syncedSegments[1]
        // seg1 finishes cleanly inside slot and seg2 enters tightly on cue (~1240ms) with minimal drift
        assertTrue("Expected s1 end <= 1230ms, got ${s1.finalEndMs}ms", s1.finalEndMs <= 1230L)
        assertTrue(
            "Expected s2 start close to 1240ms, got ${s2.finalStartMs}ms",
            abs(s2.finalStartMs - 1240L) <= 30L
        )
        assertFalse("Expected s1 conflict cleared after gentle WSOLA fit", s1.hasTimingConflict)
    }
}
