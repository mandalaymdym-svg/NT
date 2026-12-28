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
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 1500L,
                originalText = "Get out of my way!",
                burmeseText = "ခင်ဗျားတို့ ကျုပ်ရှေ့က ဖယ်ကြ!",
                speakerLabel = "A"
            )
        )
        val upcoming = listOf(
            TranscriptSegment(2, startMs = 3200L, endMs = 4500L, originalText = "No, I just want to talk.", speakerLabel = "B")
        )
        val chunk = listOf(
            TranscriptSegment(1, startMs = 1600L, endMs = 3100L, originalText = "Do you want to die?", speakerLabel = "A")
        )
        val prompt = client.buildTranslationPrompt(
            segments = chunk,
            durationMs = 10_000L,
            tone = ContentTone.THRILLER,
            precedingContext = ctx,
            upcomingContext = upcoming
        )

        assertTrue(prompt.contains("preceding_context"))
        assertTrue(prompt.contains("previous_burmese"))
        assertTrue(prompt.contains("established_pronouns"))
        assertTrue(prompt.contains("ကျုပ်/ခင်ဗျား"))
        assertTrue(prompt.contains("upcoming_context"))
        assertTrue(prompt.contains("No, I just want to talk."))
        assertTrue(prompt.contains("Get out of my way!"))
        assertTrue(prompt.contains("သစ်သားအိမ်တစ်လုံး"))
        assertTrue(prompt.contains("ခင်ဗျားတို့ ကျုပ်ကို ဘာတွေလုပ်လိုက်တာလဲ!"))
        assertTrue(prompt.contains("သေတော့မယ်"))
        assertTrue(prompt.contains("သေချင်နေပြီလား"))
        assertTrue(prompt.contains("Do you want to die?"))
        assertTrue(prompt.contains("လားလား"))
    }

    @Test
    fun `sanitizeBurmeseOutput fixes classifier slips and interactive pronoun spelling while keeping valid people counts`() {
        assertEquals(
            "ဂုဏ်ယူပါတယ်၊ မင်း တောထဲမှာ သစ်သားအိမ်တစ်လုံး ဆောက်နိုင်သွားပြီ!",
            client.sanitizeBurmeseOutput("ဂုဏ်ယူပါတယ်၊ မင်း တောထဲမှာ သစ်သားအိမ်တယောက် ဆောက်လုပ်နိုင်သွားပီ!")
        )
        assertEquals(
            "ခင်ဗျားတို့ ကျုပ်ကို ဘာတွေလုပ်လိုက်တာလဲ!",
            client.sanitizeBurmeseOutput("ခင်များတို့ ကျုပ်ကို ဘာတွေလုပ်လိုက်တာလဲ!")
        )
        assertEquals("ကားတစ်စီး ဝယ်လိုက်ပြီ", client.sanitizeBurmeseOutput("ကားတယောက် ဝယ်လိုက်ပီ"))
        assertEquals("သေနတ်တစ်လက် ရှိတယ်", client.sanitizeBurmeseOutput("သေနတ်တစ်ယောက် ရှိတယ်"))
        assertEquals("အိမ်ထဲမှာ လူတစ်ယောက် ရှိတယ်", client.sanitizeBurmeseOutput("အိမ်ထဲမှာ လူတစ်ယောက် ရှိတယ်"))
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

    @Test
    fun `computeAutoSyncSpeed handles soft mouth-close trim and hard collision slot cleanly`() {
        // Already fits inside original window -> no stretching
        assertEquals(1.0f, VideoProcessor.computeAutoSyncSpeed(980L, 1000L, 2000L), 0.001f)
        // Bleeds moderately past original mouth-close window into trailing silence -> gentle natural trim capped at 1.16x
        val softSpeed = VideoProcessor.computeAutoSyncSpeed(1900L, 1500L, 4000L)
        assertEquals(1.16f, softSpeed, 0.001f)
        // Collides with next speaker at 1.38x -> pulls back smoothly with cap at 1.28x instead of cascading drift
        val hardSpeed = VideoProcessor.computeAutoSyncSpeed(1380L, 1000L, 1000L)
        assertEquals(1.28f, hardSpeed, 0.001f)
        // Extreme outlier (>1.45x) without trailing window overflow handled separately -> falls back safely to soft trim max
        val extremeHardOnly = VideoProcessor.computeAutoSyncSpeed(1600L, 2000L, 1000L)
        assertEquals(1.0f, extremeHardOnly, 0.001f)
    }

    @Test
    fun `compactPcm anchors every slice to outputStartMs with zero cumulative rounding drift`() {
        val sampleRate = 44100
        val fullPcm = ShortArray(sampleRate * 5) { 0 }
        // Place distinct marker impulses at 100ms, 1100ms, and 2500ms
        fullPcm[(sampleRate * 0.100).roundToInt()] = 20000
        fullPcm[(sampleRate * 1.100).roundToInt()] = 22000
        fullPcm[(sampleRate * 2.500).roundToInt()] = 24000

        val ranges = listOf(
            com.example.media.KeepTimeRange(sourceStartMs = 100L, sourceEndMs = 433L, outputStartMs = 0L),
            com.example.media.KeepTimeRange(sourceStartMs = 1100L, sourceEndMs = 1433L, outputStartMs = 333L),
            com.example.media.KeepTimeRange(sourceStartMs = 2500L, sourceEndMs = 2900L, outputStartMs = 666L)
        )
        val plan = com.example.media.CompactedTimelinePlan(
            ranges = ranges,
            remappedCues = emptyList(),
            totalOutputDurationMs = 1066L,
            skippedDurationMs = 1834L,
            isCompacted = true,
            playbackSpeedFactor = 1.0f
        )

        val compacted = com.example.media.DialogueTimelineCompactor.compactPcm(fullPcm, sampleRate, plan)
        // Each range starts with an 8ms fade ramp (sample 0 is attenuated), so verify exact marker at +10ms inside range 3
        val marker3Src = (sampleRate * 2.510).roundToInt()
        fullPcm[marker3Src] = 25000
        val compactedWithMarker = com.example.media.DialogueTimelineCompactor.compactPcm(fullPcm, sampleRate, plan)
        val expectedDst = ((676L * sampleRate.toLong() + 500L) / 1000L).toInt()
        assertEquals(25000.toShort(), compactedWithMarker[expectedDst])
        assertTrue(compacted.size >= expectedDst)
    }

    @Test
    fun `normalizeAndClampPtsUs zero-aligns AAC priming offset and enforces strict monotonicity`() {
        val firstRawPts = 23_219L
        val p0 = com.example.media.GlVideoRenderer.normalizeAndClampPtsUs(firstRawPts, firstRawPts, -1L)
        val p1 = com.example.media.GlVideoRenderer.normalizeAndClampPtsUs(46_439L, firstRawPts, p0)
        val pDup = com.example.media.GlVideoRenderer.normalizeAndClampPtsUs(46_000L, firstRawPts, p1)
        assertEquals(0L, p0)
        assertEquals(23_220L, p1)
        assertEquals(p1 + 1L, pDup)
    }
}
