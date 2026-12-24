package com.example

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.audio.DialogueSelector
import com.example.audio.InvalidVoiceInputException
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceProviderUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.SecureKeyCrypto
import com.example.data.SettingsRepository
import com.example.media.GlVideoRenderer
import com.example.media.VideoProcessor
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.NaraVoicePreset
import com.example.model.PipelineStepType
import com.example.model.SubtitleFontFamily
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.model.WordTimestamp
import com.example.network.RecapApiClient
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceoverEngineUpgradeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `video validation rejects invalid file extensions and zero byte files with Burmese messages`() {
        var extError = ""
        try {
            VideoProcessor.validateVideoDescriptor("notes.txt", 1024L, "text/plain")
        } catch (e: IllegalArgumentException) {
            extError = e.message.orEmpty()
        }
        assertTrue(extError.contains("MP4"))

        var sizeError = ""
        try {
            VideoProcessor.validateVideoDescriptor("clip.mp4", 0L, "video/mp4")
        } catch (e: IllegalArgumentException) {
            sizeError = e.message.orEmpty()
        }
        assertTrue(sizeError.contains("0 bytes"))

        VideoProcessor.validateVideoDescriptor("movie_scene.mkv", 2_500_000L, "video/x-matroska")
    }

    @Test
    fun `gl video renderer preserves original aspect ratio and supports 720p and 1080p`() {
        val landscapeMeta = VideoMeta(
            uri = Uri.parse("content://media/video/1"),
            displayName = "landscape.mp4",
            durationMs = 10_000L,
            width = 1920,
            height = 1080,
            rotation = 0
        )
        val portraitMeta = VideoMeta(
            uri = Uri.parse("content://media/video/2"),
            displayName = "portrait.mp4",
            durationMs = 10_000L,
            width = 1080,
            height = 1920,
            rotation = 0
        )

        assertEquals(1920 to 1080, GlVideoRenderer.resolveOutputDimensions(landscapeMeta, VideoAspectRatioOption.ORIGINAL, VideoQualityOption.FHD_1080P))
        assertEquals(1280 to 720, GlVideoRenderer.resolveOutputDimensions(landscapeMeta, VideoAspectRatioOption.ORIGINAL, VideoQualityOption.HD_720P))
        assertEquals(1080 to 1920, GlVideoRenderer.resolveOutputDimensions(portraitMeta, VideoAspectRatioOption.ORIGINAL, VideoQualityOption.FHD_1080P))
        assertEquals(720 to 1280, GlVideoRenderer.resolveOutputDimensions(landscapeMeta, VideoAspectRatioOption.RATIO_9_16, VideoQualityOption.HD_720P))
    }

    @Test
    fun `dialogue selector filters music noise fillers and preserves speaker chronological dialogue`() {
        val raw = listOf(
            TranscriptSegment(index = 0, startMs = 200L, endMs = 900L, originalText = "[Music] ♪ dramatic ♪", speakerLabel = "A"),
            TranscriptSegment(index = 1, startMs = 1000L, endMs = 2400L, originalText = "Wait! [sigh] Don't open that door yet.", speakerLabel = "A"),
            TranscriptSegment(index = 2, startMs = 2450L, endMs = 2600L, originalText = "hmm", speakerLabel = "B"),
            TranscriptSegment(index = 3, startMs = 2500L, endMs = 2700L, originalText = "Wait! Don't open that door yet.", speakerLabel = "A"),
            TranscriptSegment(index = 4, startMs = 3100L, endMs = 4500L, originalText = "We have no choice right now.", speakerLabel = "B")
        )
        val selected = DialogueSelector.selectSpokenDialogue(raw)
        assertEquals(2, selected.size)
        assertEquals("Wait! Don't open that door yet.", selected[0].originalText)
        assertEquals("A", selected[0].speakerLabel)
        assertEquals("We have no choice right now.", selected[1].originalText)
        assertEquals("B", selected[1].speakerLabel)
    }

    @Test
    fun `assemblyai parser extracts speaker labels utterance bounds and word timestamps`() {
        val json = JSONObject(
            """
            {
              "utterances": [
                {
                  "speaker": "A",
                  "start": 400,
                  "end": 1850,
                  "text": "Who is there?",
                  "words": [
                    {"text": "Who", "start": 400, "end": 700, "speaker": "A"},
                    {"text": "is", "start": 750, "end": 950, "speaker": "A"},
                    {"text": "there?", "start": 1000, "end": 1850, "speaker": "A"}
                  ]
                },
                {
                  "speaker": "B",
                  "start": 2100,
                  "end": 3500,
                  "text": "It is me.",
                  "words": [
                    {"text": "It", "start": 2100, "end": 2300, "speaker": "B"},
                    {"text": "is", "start": 2350, "end": 2600, "speaker": "B"},
                    {"text": "me.", "start": 2650, "end": 3500, "speaker": "B"}
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val client = RecapApiClient()
        val segments = client.parseAssemblyAiTranscript(json, transcriptId = "tx_1", apiKey = "")
        assertEquals(2, segments.size)
        assertEquals("A", segments[0].speakerLabel)
        assertEquals(400L, segments[0].startMs)
        assertEquals(1850L, segments[0].endMs)
        assertEquals(3, segments[0].words.size)
        assertEquals("there?", segments[0].words[2].text)
        assertEquals(1850L, segments[0].words[2].endMs)
        assertEquals("B", segments[1].speakerLabel)
    }

    @Test
    fun `voiceover router routes exclusively to Nara Mini v1 respects gender speed and fails without fallback`() = runTest {
        var capturedGender: VoiceGender? = null
        var capturedSpeed = 0f
        var capturedVoiceId = ""

        val gateway = object : VoiceSynthesizerGateway {
            override suspend fun synthesizeWithNaraMiniV1(
                text: String,
                gender: VoiceGender,
                speakingSpeed: Float,
                huggingFaceToken: String,
                baseUrlOverride: String,
                outputAudioFile: File,
                voiceIdOverride: String
            ): String {
                capturedGender = gender
                capturedSpeed = speakingSpeed
                capturedVoiceId = voiceIdOverride
                val samples = ShortArray(2400) { i -> (12000.0 * sin(2.0 * Math.PI * 300.0 * i / 24000)).roundToInt().toShort() }
                VideoProcessor.writeMonoPcmToWav(outputAudioFile, samples, sampleRate = 24000)
                return NaraVoicePreset.fromVoiceId(voiceIdOverride).voiceId
            }
        }

        val router = VoiceoverRouter(gateway)
        val settings = ApiSettings(
            voiceEngine = VoiceEngine.NARA_MINI_V1,
            naraVoicePreset = NaraVoicePreset.KO_BANYAR,
            voiceGender = VoiceGender.MALE,
            speakingSpeed = 1.20f,
            subtitleFont = SubtitleFontFamily.ZAWGYI_ONE
        )
        val outFile = tempFolder.newFile("vo_nara_test.wav")
        val outcome = router.synthesizeSegment(
            text = "ဒီဇာတ်ကွက်က အရမ်းစိတ်လှုပ်ရှားစရာပါ။",
            settings = settings,
            outputAudioFile = outFile
        )

        assertTrue(outcome.providerUsed.contains("Nara Mini v1"))
        assertTrue(outcome.providerUsed.contains(NARA_MINI_MODEL_ID))
        assertEquals("ko-banyar", outcome.voiceIdUsed)
        assertEquals("ko-banyar", capturedVoiceId)
        assertEquals(VoiceGender.MALE, capturedGender)
        assertEquals(1.20f, capturedSpeed, 0.001f)
        assertEquals(DetectedLanguage.MYANMAR, outcome.detectedLanguage)
        assertEquals(SubtitleFontFamily.ZAWGYI_ONE, settings.subtitleFont)

        var threwEmpty = false
        try {
            router.synthesizeSegment(
                text = "   ",
                settings = settings,
                outputAudioFile = tempFolder.newFile("empty.wav")
            )
        } catch (_: InvalidVoiceInputException) {
            threwEmpty = true
        }
        assertTrue(threwEmpty)

        // When Nara Mini v1 fails, router MUST stop cleanly without switching to another TTS
        val failingRouter = VoiceoverRouter(object : VoiceSynthesizerGateway {
            override suspend fun synthesizeWithNaraMiniV1(
                text: String,
                gender: VoiceGender,
                speakingSpeed: Float,
                huggingFaceToken: String,
                baseUrlOverride: String,
                outputAudioFile: File,
                voiceIdOverride: String
            ): String {
                throw VoiceProviderUnavailableException("Nara Mini v1 down")
            }
        })
        var threwUnavailable = false
        try {
            failingRouter.synthesizeSegment(
                text = "မင်္ဂလာပါ",
                settings = settings,
                outputAudioFile = tempFolder.newFile("fail.wav")
            )
        } catch (_: VoiceProviderUnavailableException) {
            threwUnavailable = true
        }
        assertTrue(threwUnavailable)
    }

    @Test
    fun `nara sse parser and audio validation reject silent or empty wav and measure actual wav duration`() = runTest {
        val client = RecapApiClient()
        val sse = """
            event: generating
            data: [null]

            event: complete
            data: [{"path": "/tmp/gradio/out.wav", "url": "https://ethanaung1-nara-tts.hf.space/gradio_api/file=/tmp/gradio/out.wav"}]
        """.trimIndent()
        val parsedUrl = client.parseGradioSseAudioUrl(sse, "https://ethanaung1-nara-tts.hf.space")
        assertTrue(parsedUrl.endsWith("/out.wav"))

        // Silent WAV must be rejected
        val silentFile = tempFolder.newFile("silent.wav")
        VideoProcessor.writeMonoPcmToWav(silentFile, ShortArray(24000) { 0 }, sampleRate = 24000)
        var silentRejected = false
        try {
            client.validateNonSilentAudioBytes(silentFile.readBytes())
        } catch (_: IllegalStateException) {
            silentRejected = true
        }
        assertTrue(silentRejected)

        // Valid 1.5s non-silent WAV must pass and measure exact 1500ms from RIFF header
        val validFile = tempFolder.newFile("valid_1500ms.wav")
        val validSamples = ShortArray(36000) { i ->
            (15000.0 * sin(2.0 * Math.PI * 440.0 * i / 24000)).roundToInt().toShort()
        }
        VideoProcessor.writeMonoPcmToWav(validFile, validSamples, sampleRate = 24000)
        client.validateNonSilentAudioBytes(validFile.readBytes())
        val measuredMs = VideoProcessor.measureAudioDurationMs(validFile.absolutePath)
        assertEquals(1500L, measuredMs)
    }

    @Test
    fun `timeline assembly removes 100pct original audio respects voice volume and flags timing conflicts without mid-word truncation`() {
        val sampleRate = 44100
        val clip1 = ShortArray((sampleRate * 1.8).toInt()) { i ->
            (18000.0 * sin(2.0 * Math.PI * 440.0 * i / sampleRate)).roundToInt().toShort()
        }
        val clip2 = ShortArray((sampleRate * 1.2).toInt()) { i ->
            (18000.0 * sin(2.0 * Math.PI * 520.0 * i / sampleRate)).roundToInt().toShort()
        }

        // seg1 original window is only 1100ms, while clip1 actual audio is 1800ms -> conflict flagged, never cut
        val seg1 = TranscriptSegment(0, startMs = 0L, endMs = 1100L, originalText = "Line 1", burmeseText = "စာကြောင်း ၁")
        val seg2 = TranscriptSegment(1, startMs = 1200L, endMs = 2600L, originalText = "Line 2", burmeseText = "စာကြောင်း ၂")

        val fullVol = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 5000L,
            clips = listOf(seg1 to clip1, seg2 to clip2),
            sampleRate = sampleRate,
            voiceVolumeLevel = 1.0f
        )
        val lowVol = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 5000L,
            clips = listOf(seg1 to clip1, seg2 to clip2),
            sampleRate = sampleRate,
            voiceVolumeLevel = 0.35f
        )

        assertEquals(2, fullVol.syncedSegments.size)
        val s1 = fullVol.syncedSegments[0]
        val s2 = fullVol.syncedSegments[1]

        // Segment 1 preserved full 1800ms without mid-word truncation and flagged timing conflict
        assertTrue(s1.hasTimingConflict)
        assertTrue((s1.finalEndMs - s1.finalStartMs) >= 1700L)
        assertTrue("Expected s2.finalStartMs (${s2.finalStartMs}) > s1.finalEndMs (${s1.finalEndMs})", s2.finalStartMs > s1.finalEndMs)

        // Tail region with no speech is pure 0 silence (100% original movie audio removed)
        val tailSample = fullVol.pcm[(sampleRate * 4.5).toInt()]
        assertEquals(0, tailSample.toInt())

        // Voice volume control measurably changes PCM amplitude
        val peakFull = fullVol.pcm.maxOf { abs(it.toInt()) }
        val peakLow = lowVol.pcm.maxOf { abs(it.toInt()) }
        assertTrue("Expected peakFull ($peakFull) > peakLow ($peakLow) * 2", peakFull > peakLow * 2)
    }

    @Test
    fun `secure key crypto encrypts and decrypts cleanly without storing plaintext`() {
        val secret = "gsk_test_free_api_key_98765"
        val enc = SecureKeyCrypto.encrypt(secret, "com.naunttoe.ntrecap")
        assertTrue(enc.startsWith("enc_v1:"))
        assertNotEquals(secret, enc)
        assertFalse(enc.contains(secret))

        val dec = SecureKeyCrypto.decrypt(enc, "com.naunttoe.ntrecap")
        assertEquals(secret, dec)
    }

    @Test
    fun `recap job stage bitmask and json serialization preserve word timestamps and timing conflict fields`() {
        var mask = 0
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.UPLOAD)
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.TRANSCRIBE)
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.SELECT_DIALOGUE)

        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.UPLOAD))
        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.TRANSCRIBE))
        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.SELECT_DIALOGUE))
        assertFalse(RecapJobRepository.isStageCompleted(mask, PipelineStepType.TRANSLATE))

        val segs = listOf(
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 2000L,
                originalText = "Watch closely",
                speakerLabel = "A",
                burmeseText = "သေချာကြည့်ထားနော်",
                measuredAudioDurationMs = 2300L,
                finalStartMs = 0L,
                finalEndMs = 2300L,
                hasTimingConflict = true,
                timingConflictReason = "မူရင်း Dialogue အချိန်ထက် ပိုရှည်နေသည်",
                words = listOf(
                    WordTimestamp("Watch", 0L, 900L, "A"),
                    WordTimestamp("closely", 950L, 2000L, "A")
                ),
                providerUsed = "Nara Mini v1 ($NARA_MINI_MODEL_ID)",
                voiceIdUsed = "shoon"
            )
        )
        val encoded = RecapJobRepository.encodeSegments(segs)
        val decoded = RecapJobRepository.decodeSegments(encoded)
        assertEquals(1, decoded.size)
        assertEquals("သေချာကြည့်ထားနော်", decoded[0].burmeseText)
        assertEquals(2300L, decoded[0].measuredAudioDurationMs)
        assertEquals(2300L, decoded[0].finalEndMs)
        assertTrue(decoded[0].hasTimingConflict)
        assertEquals(2, decoded[0].words.size)
        assertEquals("shoon", decoded[0].voiceIdUsed)

        val steps = RecapJobRepository.buildStepUiList(
            RecapJobEntity(
                jobId = "j1",
                projectTitle = "Test Movie",
                videoUriString = "content://video/1",
                videoDisplayName = "test.mp4",
                videoDurationMs = 5000L,
                videoWidth = 1920,
                videoHeight = 1080,
                videoRotation = 0,
                completedStagesMask = mask
            )
        )
        assertEquals(7, steps.size)
    }

    @Test
    fun `groq assemblyai and nara connection checks return Burmese ready messages`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val json = when {
                    url.startsWith("${com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL}/groq/") -> """{"data":[{"id":"llama-3.3-70b-versatile"}]}"""
                    url.startsWith("${com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL}/assemblyai/") -> """{"transcripts":[]}"""
                    url.contains("gradio_api/info") -> """{"named_endpoints":{"/generate_full":{}}}"""
                    else -> error("Unexpected URL: $url")
                }
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()

        val apiClient = RecapApiClient(client = client)
        val groqStatus = apiClient.testGroqConnection("gsk_test")
        val asmStatus = apiClient.testAssemblyAiConnection("asm_test")
        val naraStatus = apiClient.testNaraMiniConnection()
        assertTrue(groqStatus.contains("ချိတ်ဆက်ပြီး"))
        assertTrue(asmStatus.contains("ချိတ်ဆက်ပြီး"))
        assertTrue(naraStatus.contains("ချိတ်ဆက်ပြီး"))
        assertTrue(naraStatus.contains("အသင့်ဖြစ်ပါပြီ"))
        assertTrue(!naraStatus.contains(NARA_MINI_MODEL_ID))
        assertEquals(DetectedLanguage.MYANMAR, LanguageAndVoiceRouter.detectLanguage("သဘာဝကျသော မြန်မာစကား"))
    }

    @Test
    fun `myanmar subtitle converter converts unicode to zawgyi once prevents double conversion and validates encoding`() {
        val sample1 = "သေချာကြည့်ထားပါ။ အခုချိန်မှာ ဘာမှ မပြောပါနဲ့။"
        val sample2 = "ကျွန်တော်တို့ အတူတူ သွားကြမယ် ။"

        val zg1 = com.example.subtitle.MyanmarSubtitleConverter.uni2zg(sample1)
        val zg2 = com.example.subtitle.MyanmarSubtitleConverter.uni2zg(sample2)

        assertNotEquals(sample1, zg1)
        assertNotEquals(sample2, zg2)
        assertTrue(com.example.subtitle.MyanmarSubtitleConverter.isLikelyZawgyi(zg1))
        assertTrue(com.example.subtitle.MyanmarSubtitleConverter.isLikelyZawgyi(zg2))
        assertFalse(com.example.subtitle.MyanmarSubtitleConverter.isLikelyZawgyi(sample1))

        // Double conversion must NOT corrupt text
        assertEquals(zg1, com.example.subtitle.MyanmarSubtitleConverter.uni2zg(zg1))
        assertEquals(zg2, com.example.subtitle.MyanmarSubtitleConverter.uni2zg(zg2))

        // Stored Unicode remains Unicode when font is Noto Sans Myanmar, and normalizes Zawgyi back to Unicode
        assertEquals(sample1, com.example.subtitle.MyanmarSubtitleConverter.toDisplayText(sample1, SubtitleFontFamily.NOTO_SANS_MYANMAR))
        val backToUni = com.example.subtitle.MyanmarSubtitleConverter.zg2uni(zg1)
        assertFalse(com.example.subtitle.MyanmarSubtitleConverter.isLikelyZawgyi(backToUni))

        com.example.subtitle.MyanmarSubtitleConverter.validateConversion(sample1, zg1, SubtitleFontFamily.ZAWGYI_ONE)

        var badCharCaught = false
        try {
            com.example.subtitle.MyanmarSubtitleConverter.validateConversion(sample1, "corrupt\uFFFD", SubtitleFontFamily.ZAWGYI_ONE)
        } catch (_: IllegalStateException) {
            badCharCaught = true
        }
        assertTrue(badCharCaught)
    }

    @Test
    fun `subtitle cue generator uses Part 2 actual audio timeline avoids overlaps wraps naturally and computes responsive metrics`() {
        val segs = listOf(
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 1000L,
                originalText = "Watch out right now!",
                speakerLabel = "A",
                burmeseText = "သတိထားပါ။ အခုချက်ချင်း ဒီတံခါးနောက်ကနေ ထွက်သွားကြရအောင်။",
                voiceAudioPath = "/tmp/vo_0.wav",
                measuredAudioDurationMs = 2400L,
                finalStartMs = 0L,
                finalEndMs = 2400L
            ),
            TranscriptSegment(
                index = 1,
                startMs = 2200L,
                endMs = 3400L,
                originalText = "I am coming!",
                speakerLabel = "B",
                burmeseText = "ငါ အခုပဲ လိုက်လာနေပြီ။",
                voiceAudioPath = "/tmp/vo_1.wav",
                measuredAudioDurationMs = 1350L,
                finalStartMs = 2300L,
                finalEndMs = 3650L
            )
        )

        val cues = com.example.subtitle.SubtitleCueGenerator.generateCues(
            segments = segs,
            fontFamily = SubtitleFontFamily.ZAWGYI_ONE,
            aspectRatioOption = VideoAspectRatioOption.RATIO_9_16,
            requireVoiceAudio = true
        )
        assertEquals(2, cues.size)
        assertEquals("dlg_0_A", cues[0].dialogueId)
        assertEquals("/tmp/vo_0.wav", cues[0].voiceAudioPath)
        assertEquals(0L, cues[0].startTimeMs)
        // Adjacent overlap clamped cleanly before cue 1 starts
        assertTrue("Expected cue[0].endTimeMs (${cues[0].endTimeMs}) <= cue[1].startTimeMs (${cues[1].startTimeMs})", cues[0].endTimeMs <= cues[1].startTimeMs)
        assertTrue(cues[0].displaySubtitleText.contains("\n"))
        assertTrue(com.example.subtitle.MyanmarSubtitleConverter.isLikelyZawgyi(cues[0].displaySubtitleText))

        val srt = com.example.subtitle.SubtitleCueGenerator.toSrtContent(cues)
        assertTrue(srt.contains("-->"))
        assertTrue(srt.contains("ငါ အခုပဲ လိုက်လာနေပြီ။"))

        // Missing voiceAudioPath must fail when requireVoiceAudio = true
        var missingAudioCaught = false
        try {
            com.example.subtitle.SubtitleCueGenerator.generateCues(
                segments = listOf(segs[0].copy(voiceAudioPath = null)),
                fontFamily = SubtitleFontFamily.ZAWGYI_ONE,
                aspectRatioOption = VideoAspectRatioOption.ORIGINAL,
                requireVoiceAudio = true
            )
        } catch (_: IllegalStateException) {
            missingAudioCaught = true
        }
        assertTrue(missingAudioCaught)

        // Responsive metrics stay inside safe margins across 9:16, 16:9, Original
        val defaultCfg = com.example.model.SubtitleConfig()
        assertEquals(0.0f, defaultCfg.backgroundOpacity, 0.001f)
        val portraitMetrics = com.example.subtitle.SubtitleCueGenerator.computeResponsiveMetrics(1080, 1920, defaultCfg)
        val landscapeMetrics = com.example.subtitle.SubtitleCueGenerator.computeResponsiveMetrics(1920, 1080, defaultCfg)
        assertTrue(portraitMetrics.boxWidthPx in 500..1040)
        assertTrue(landscapeMetrics.boxWidthPx in 900..1800)
        assertTrue(portraitMetrics.fontSizePx >= 18f)
        assertTrue(landscapeMetrics.fontSizePx >= 18f)
    }

    @Test
    fun `zawgyi font file is bundled with valid sfnt header and audio energy detector distinguishes voice from silence`() {
        val candidatePaths = listOf(
            File("src/main/res/font/zawgyi_one.ttf"),
            File("app/src/main/res/font/zawgyi_one.ttf")
        )
        val fontFile = candidatePaths.firstOrNull { it.exists() }
        assertTrue("Expected bundled res/font/zawgyi_one.ttf", fontFile != null && fontFile.length() > 100_000L)
        val header = fontFile!!.inputStream().use { ins -> ByteArray(4).also { ins.read(it) } }
        assertEquals(0x00.toByte(), header[0])
        assertEquals(0x01.toByte(), header[1])
        assertEquals(0x00.toByte(), header[2])
        assertEquals(0x00.toByte(), header[3])

        val silent = ShortArray(1600) { 0 }
        val speech = ShortArray(1600) { i -> (8000.0 * sin(2.0 * Math.PI * 300.0 * i / 16000)).roundToInt().toShort() }
        assertFalse(VideoProcessor.hasVoiceoverEnergy(silent))
        assertTrue(VideoProcessor.hasVoiceoverEnergy(speech))
    }

    @Test
    fun `cumulative shifted voiceover clips expand timeline without truncating later speech`() {
        val sampleRate = 44100
        val clipLen = (sampleRate * 2.5).toInt()
        val makeClip = { freq: Double ->
            ShortArray(clipLen) { i -> (16000.0 * sin(2.0 * Math.PI * freq * i / sampleRate)).roundToInt().toShort() }
        }
        val seg1 = TranscriptSegment(0, startMs = 0L, endMs = 1000L, originalText = "1", burmeseText = "တစ်")
        val seg2 = TranscriptSegment(1, startMs = 1200L, endMs = 2200L, originalText = "2", burmeseText = "နှစ်")
        val seg3 = TranscriptSegment(2, startMs = 2400L, endMs = 3400L, originalText = "3", burmeseText = "သုံး")

        val result = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 4000L,
            clips = listOf(seg1 to makeClip(300.0), seg2 to makeClip(400.0), seg3 to makeClip(500.0)),
            sampleRate = sampleRate,
            voiceVolumeLevel = 1.0f
        )

        assertEquals(3, result.syncedSegments.size)
        val lastSeg = result.syncedSegments[2]
        // Each clip had ~2.5s of speech; final segment must preserve its full ~2.5s duration without truncation
        assertTrue("Expected seg3 duration >= 2350ms but got ${lastSeg.finalEndMs - lastSeg.finalStartMs}ms",
            (lastSeg.finalEndMs - lastSeg.finalStartMs) >= 2350L)
        assertTrue("Expected total PCM >= 7.5s, got ${(result.pcm.size * 1000L) / sampleRate}ms",
            (result.pcm.size * 1000L) / sampleRate >= 7400L)
    }

    @Test
    fun `groq sanitizer strips speaker labels and markdown artifacts cleanly`() {
        val client = RecapApiClient()
        assertEquals("မင်းဘယ်သွားမလို့လဲ။", client.sanitizeBurmeseOutput("Speaker A: မင်းဘယ်သွားမလို့လဲ။"))
        assertEquals("ငါအိမ်ပြန်တော့မယ်။", client.sanitizeBurmeseOutput("[Speaker B] ငါအိမ်ပြန်တော့မယ်။"))
        assertEquals("သတိထားပါ။", client.sanitizeBurmeseOutput("A: **သတိထားပါ။**"))
        assertEquals("အခုချက်ချင်းလာပါ။", client.sanitizeBurmeseOutput("ဇာတ်ကောင် B: အခုချက်ချင်းလာပါ။"))
    }

    @Test
    fun `personal api key lifecycle supports save update delete and blocks reuse after deletion`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.deleteAllApiKeys()

        val initial = repo.apiSettingsFlow.first()
        assertEquals(listOf("Gemini / Groq"), initial.missingRequiredProviders())
        assertEquals("", repo.resolveBackendCredentials(initial).assemblyAiKey)

        // Save User A personal keys
        repo.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_userA_first_secret")
        repo.saveSingleApiKey(ApiKeyField.GROQ_PRIMARY, "gsk_userA_first_secret")
        val afterSave = repo.apiSettingsFlow.first()
        assertTrue(afterSave.hasAllRequiredKeys())
        assertEquals("aai_userA_first_secret", repo.resolveBackendCredentials(afterSave).assemblyAiKey)
        assertEquals("gsk_userA_first_secret", repo.resolveBackendCredentials(afterSave).groqPrimaryKey)

        // Update AssemblyAI key
        repo.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_userA_updated_secret")
        val afterUpdate = repo.apiSettingsFlow.first()
        assertEquals("aai_userA_updated_secret", repo.resolveBackendCredentials(afterUpdate).assemblyAiKey)

        // Delete AssemblyAI key -> deleted key must NOT be reusable, while Groq backup still satisfies STT+LLM
        repo.deleteApiKey(ApiKeyField.ASSEMBLY_AI)
        val afterDelete = repo.apiSettingsFlow.first()
        assertEquals("", afterDelete.assemblyKey)
        assertEquals("", repo.resolveBackendCredentials(afterDelete).assemblyAiKey)
        assertTrue(afterDelete.hasSttKey())
        assertTrue(afterDelete.missingRequiredProviders().isEmpty())

        repo.deleteAllApiKeys()
        val afterClearAll = repo.apiSettingsFlow.first()
        assertFalse(afterClearAll.hasAllRequiredKeys())
        assertEquals(listOf("Gemini / Groq"), afterClearAll.missingRequiredProviders())
    }

    @Test
    fun `api key security rejects plaintext enforces https only and redacts secrets on 401 and 429`() = runTest {
        // Unencrypted plaintext must never be decrypted/reused
        assertEquals("", SecureKeyCrypto.decrypt("plain_api_key_without_encryption", "com.example"))

        // Reject http / localhost / 127.0.0.1 URLs
        for (badUrl in listOf("http://localhost:3000", "https://localhost:8443", "http://127.0.0.1:8080", "http://api.groq.com")) {
            var threw = false
            try {
                RecapApiClient.validateHttpsUrl(badUrl)
            } catch (_: IllegalArgumentException) {
                threw = true
            }
            assertTrue("Expected non-HTTPS or localhost URL to be rejected: $badUrl", threw)
        }
        assertEquals("https://api.groq.com", RecapApiClient.validateHttpsUrl("https://api.groq.com/"))

        // Error messages must redact user keys and Bearer tokens
        val secretGroq = "gsk_user_secret_alpha_999"
        val secretAsm = "aai_user_secret_beta_777"
        val redacted = RecapApiClient.redactSecrets(
            "Failed with Authorization Bearer $secretGroq and key=$secretAsm",
            secretGroq,
            secretAsm
        )
        assertFalse(redacted.contains(secretGroq))
        assertFalse(redacted.contains(secretAsm))
        assertTrue(redacted.contains("[REDACTED]"))

        // HTTP 401 & 429 must fail cleanly in Burmese without leaking keys
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val auth = req.header("Authorization").orEmpty()
                val code = if (auth.contains("quota")) 429 else 401
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("Error")
                    .body("""{"error":{"message":"Rejected token $secretGroq"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
            })
            .build()
        val api = RecapApiClient(client = client)

        var err401 = ""
        try {
            api.testGroqConnection(secretGroq)
        } catch (e: Exception) {
            err401 = e.message.orEmpty()
        }
        assertFalse(err401.contains(secretGroq))
        assertTrue(err401.contains("401"))

        var err429 = ""
        try {
            api.testGroqConnection("gsk_quota_exceeded_key")
        } catch (e: Exception) {
            err429 = e.message.orEmpty()
        }
        assertFalse(err429.contains("gsk_quota_exceeded_key"))
        assertTrue(err429.contains("429"))
    }

    @Test
    fun `apk embeds zero developer api keys and disables android allowBackup`() {
        val fieldNames = BuildConfig::class.java.fields.map { it.name }.toSet()
        assertFalse("Developer GROQ_API_KEY must not be embedded in BuildConfig", fieldNames.contains("GROQ_API_KEY"))
        assertFalse("Developer ASSEMBLYAI_API_KEY must not be embedded in BuildConfig", fieldNames.contains("ASSEMBLYAI_API_KEY"))
        assertFalse("Developer HUGGINGFACE_TOKEN must not be embedded in BuildConfig", fieldNames.contains("HUGGINGFACE_TOKEN"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val allowBackupEnabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP) != 0
        assertFalse("android:allowBackup must be false to isolate user keys per phone", allowBackupEnabled)
    }

    @Test
    fun `multi-user uid isolation keeps User A and User B api keys and Room projects strictly separated`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repoA = SettingsRepository(context, "uid_user_alice")
        val repoB = SettingsRepository(context, "uid_user_bob")

        repoA.deleteAllApiKeys()
        repoB.deleteAllApiKeys()

        repoA.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_alice_only_secret")
        repoA.saveSingleApiKey(ApiKeyField.GROQ_PRIMARY, "gsk_alice_only_secret")
        repoB.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_bob_only_secret")
        repoB.saveSingleApiKey(ApiKeyField.GROQ_PRIMARY, "gsk_bob_only_secret")

        val settingsA = repoA.apiSettingsFlow.first()
        val settingsB = repoB.apiSettingsFlow.first()
        assertEquals("aai_alice_only_secret", settingsA.assemblyKey)
        assertEquals("gsk_alice_only_secret", settingsA.groqKey1)
        assertEquals("aai_bob_only_secret", settingsB.assemblyKey)
        assertEquals("gsk_bob_only_secret", settingsB.groqKey1)

        // Deleting User A's keys must not affect User B's keys
        repoA.deleteAllApiKeys()
        val afterClearA = repoA.apiSettingsFlow.first()
        val afterClearB = repoB.apiSettingsFlow.first()
        assertEquals("", afterClearA.assemblyKey)
        assertEquals("", afterClearA.groqKey1)
        assertEquals("aai_bob_only_secret", afterClearB.assemblyKey)
        assertEquals("gsk_bob_only_secret", afterClearB.groqKey1)

        // Room projects are also strictly isolated by UID
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.StudioDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val jobRepoA = RecapJobRepository(db.recapJobDao(), "uid_user_alice")
            val jobRepoB = RecapJobRepository(db.recapJobDao(), "uid_user_bob")

            val jobA = RecapJobEntity(
                jobId = "job_alice_1",
                projectTitle = "Alice Private Movie",
                videoUriString = "content://video/alice",
                videoDisplayName = "alice.mp4",
                videoDurationMs = 10_000L,
                videoWidth = 1920,
                videoHeight = 1080,
                videoRotation = 0
            )
            val jobB = RecapJobEntity(
                jobId = "job_bob_1",
                projectTitle = "Bob Private Movie",
                videoUriString = "content://video/bob",
                videoDisplayName = "bob.mp4",
                videoDurationMs = 12_000L,
                videoWidth = 1080,
                videoHeight = 1920,
                videoRotation = 0
            )

            jobRepoA.saveJob(jobA)
            jobRepoB.saveJob(jobB)

            val listA = jobRepoA.allJobsFlow.first()
            val listB = jobRepoB.allJobsFlow.first()
            assertEquals(listOf("job_alice_1"), listA.map { it.jobId })
            assertEquals(listOf("job_bob_1"), listB.map { it.jobId })
            assertEquals(null, jobRepoB.getJobById("job_alice_1"))
            assertEquals(null, jobRepoA.getJobById("job_bob_1"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `local StudioViewModel loads encrypted personal api keys without login`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context, "default_local")
        repo.deleteAllApiKeys()
        repo.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_local_secret")
        repo.saveSingleApiKey(ApiKeyField.GROQ_PRIMARY, "gsk_local_secret")

        val vm = com.example.viewmodel.StudioViewModel(
            appContext = context,
            currentUserId = "default_local"
        )
        val deadline = System.currentTimeMillis() + 5000L
        while (vm.apiSettings.value.assemblyKey.isBlank() && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20L)
        }
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("aai_local_secret", vm.apiSettings.value.assemblyKey)
        assertEquals("gsk_local_secret", vm.apiSettings.value.groqKey1)

        repo.deleteAllApiKeys()
    }

    @Test
    fun `gemini free tier key saves encrypted enables translation without groq and redacts AIza secrets`() = kotlinx.coroutines.runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context, "gemini_test_user")
        repo.deleteAllApiKeys()

        val fakeGeminiKey = "AIzaSyFakeTestKey1234567890"
        repo.saveSingleApiKey(ApiKeyField.ASSEMBLY_AI, "aai_test_key")
        repo.saveSingleApiKey(ApiKeyField.GEMINI, fakeGeminiKey)

        val saved = repo.apiSettingsFlow.first()
        assertEquals(fakeGeminiKey, saved.geminiKey)
        assertTrue(saved.hasTranslationKey())
        assertTrue(saved.hasAllRequiredKeys())
        assertEquals(com.example.model.LlmEngine.GEMINI_FREE, saved.llmEngine)

        val redacted = RecapApiClient.redactSecrets("Error with key $fakeGeminiKey", fakeGeminiKey)
        assertFalse(redacted.contains(fakeGeminiKey))
        assertTrue(redacted.contains("[REDACTED]"))

        repo.deleteApiKey(ApiKeyField.GEMINI)
        val afterDelete = repo.apiSettingsFlow.first()
        assertEquals("", afterDelete.geminiKey)
        assertFalse(afterDelete.hasAllRequiredKeys())

        repo.deleteAllApiKeys()
    }

    @Test
    fun `DialogueTimelineCompactor skips non-dialogue silent gaps and keeps audio cues locked`() {
        val cues = listOf(
            com.example.model.SubtitleCue(
                dialogueId = "d1",
                subtitleText = "မင်္ဂလာပါ",
                displaySubtitleText = "မင်္ဂလာပါ",
                startTimeMs = 2_000L,
                endTimeMs = 4_000L,
                voiceAudioPath = "/tmp/a1.wav"
            ),
            com.example.model.SubtitleCue(
                dialogueId = "d2",
                subtitleText = "ဘာဖြစ်တာလဲ",
                displaySubtitleText = "ဘာဖြစ်တာလဲ",
                startTimeMs = 10_000L,
                endTimeMs = 12_000L,
                voiceAudioPath = "/tmp/a2.wav"
            )
        )

        val plan = com.example.media.DialogueTimelineCompactor.buildPlan(
            videoDurationMs = 15_000L,
            cues = cues
        )

        assertTrue(plan.isCompacted)
        assertEquals(2, plan.ranges.size)
        // [1850..4200] (2350ms) + [9850..12200] (2350ms) = 4700ms total; 10300ms skipped
        assertEquals(4_700L, plan.totalOutputDurationMs)
        assertEquals(10_300L, plan.skippedDurationMs)

        // First cue starts at 150ms (prePad) in compacted video; second starts right after first range + prePad
        assertEquals(150L, plan.remappedCues[0].startTimeMs)
        assertEquals(2_150L, plan.remappedCues[0].endTimeMs)
        assertEquals(2_500L, plan.remappedCues[1].startTimeMs)
        assertEquals(4_500L, plan.remappedCues[1].endTimeMs)

        // Source <-> output mapping agrees at dialogue start points
        assertEquals(2_000L, plan.mapOutputMsToSourceMs(plan.remappedCues[0].startTimeMs))
        assertEquals(10_000L, plan.mapOutputMsToSourceMs(plan.remappedCues[1].startTimeMs))

        // PCM compaction produces exact expected length and preserves audio energy in kept range
        val sampleRate = 1000
        val fullPcm = ShortArray(15_000)
        for (i in 2_000 until 4_000) fullPcm[i] = 10_000
        for (i in 10_000 until 12_000) fullPcm[i] = 12_000
        val compacted = com.example.media.DialogueTimelineCompactor.compactPcm(fullPcm, sampleRate, plan)
        assertEquals(4_700, compacted.size)
        assertEquals(10_000.toShort(), compacted[1_000])
        assertEquals(12_000.toShort(), compacted[3_500])
    }

    @Test
    fun `DialogueTimelineCompactor merges close dialogue gaps without unnecessary cuts`() {
        val cues = listOf(
            com.example.model.SubtitleCue("d1", "အေးပါ", "အေးပါ", 100L, 1_500L, "/tmp/a1.wav"),
            com.example.model.SubtitleCue("d2", "သွားမယ်", "သွားမယ်", 1_900L, 3_800L, "/tmp/a2.wav")
        )
        val plan = com.example.media.DialogueTimelineCompactor.buildPlan(
            videoDurationMs = 4_000L,
            cues = cues
        )
        assertFalse(plan.isCompacted)
        assertEquals(4_000L, plan.totalOutputDurationMs)
        assertEquals(0L, plan.skippedDurationMs)
    }

    @Test
    fun `gemini free tier is default primary llm engine and groq acts as backup when gemini is absent`() = kotlinx.coroutines.runBlocking {
        assertEquals(com.example.model.LlmEngine.GEMINI_FREE, ApiSettings().llmEngine)
        assertEquals(com.example.model.LlmEngine.GEMINI_FREE, com.example.model.LlmEngine.entries.first())

        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context, "gemini_primary_test_user")
        repo.deleteAllApiKeys()

        // When both Gemini and Groq keys are present with no saved engine override, Gemini is Primary
        repo.saveSingleApiKey(ApiKeyField.GEMINI, "AIzaSyPrimaryTestKey987654")
        repo.saveSingleApiKey(ApiKeyField.GROQ_PRIMARY, "gsk_backup_test_key_123456")
        assertEquals(com.example.model.LlmEngine.GEMINI_FREE, repo.apiSettingsFlow.first().llmEngine)

        // When only Groq is configured, gracefully default to Groq so Groq-only users keep working
        repo.deleteApiKey(ApiKeyField.GEMINI)
        assertEquals(com.example.model.LlmEngine.GROQ_LLAMA, repo.apiSettingsFlow.first().llmEngine)

        repo.deleteAllApiKeys()
    }

    @Test
    fun `nara endpoint ordering prefers healthy space and skips cooled down space`() {
        val client = RecapApiClient()
        val now = 100_000L

        val initial = client.orderNaraEndpoints(RecapApiClient.NARA_PRIMARY_SPACE_URL, now)
        assertEquals(RecapApiClient.NARA_PRIMARY_SPACE_URL, initial[0].first)
        assertEquals(RecapApiClient.NARA_MIRROR_SPACE_URL, initial[1].first)

        // Primary fails -> mirror is tried first during cooldown
        client.markNaraSpaceFailed(RecapApiClient.NARA_PRIMARY_SPACE_URL, now)
        client.markNaraSpaceHealthy(RecapApiClient.NARA_MIRROR_SPACE_URL)
        val afterPrimaryFail = client.orderNaraEndpoints(RecapApiClient.NARA_PRIMARY_SPACE_URL, now + 5_000L)
        assertEquals(RecapApiClient.NARA_MIRROR_SPACE_URL, afterPrimaryFail[0].first)
        assertEquals(RecapApiClient.NARA_PRIMARY_SPACE_URL, afterPrimaryFail[1].first)

        // After cooldown expires, last healthy Space still stays preferred until it fails
        val afterCooldown = client.orderNaraEndpoints(RecapApiClient.NARA_PRIMARY_SPACE_URL, now + 65_000L)
        assertEquals(RecapApiClient.NARA_MIRROR_SPACE_URL, afterCooldown[0].first)
    }

    @Test
    fun `parallel nara synthesis overlaps work preserves segment order and avoids minor overflow retries`() = kotlinx.coroutines.runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "nara_parallel_test_${System.nanoTime()}").apply { mkdirs() }
        try {
            val active = java.util.concurrent.atomic.AtomicInteger(0)
            val peakConcurrency = java.util.concurrent.atomic.AtomicInteger(0)
            val synthCalls = java.util.concurrent.atomic.AtomicInteger(0)
            val condenseCalls = java.util.concurrent.atomic.AtomicInteger(0)

            val fakeGateway = object : com.example.audio.VoiceSynthesizerGateway {
                override suspend fun synthesizeWithNaraMiniV1(
                    text: String,
                    gender: VoiceGender,
                    speakingSpeed: Float,
                    huggingFaceToken: String,
                    baseUrlOverride: String,
                    outputAudioFile: File,
                    voiceIdOverride: String
                ): String {
                    synthCalls.incrementAndGet()
                    val nowActive = active.incrementAndGet()
                    peakConcurrency.updateAndGet { prev -> maxOf(prev, nowActive) }
                    kotlinx.coroutines.delay(60L)
                    outputAudioFile.writeBytes(ByteArray(1024) { 1 })
                    active.decrementAndGet()
                    return "shoon"
                }
            }

            val segs = (0 until 6).map { i ->
                TranscriptSegment(
                    index = i,
                    startMs = i * 2000L,
                    endMs = i * 2000L + 1500L,
                    originalText = "line $i",
                    burmeseText = "စာကြောင်းနံပါတ် $i ဖြစ်ပါတယ်"
                )
            }

            val results = com.example.viewmodel.synthesizeSegmentsConcurrently(
                segments = segs,
                totalDurationMs = 15_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 3,
                // 1700ms vs 1500ms window = +200ms minor overflow -> should NOT trigger slow condense retry
                measureDurationMs = { 1700L },
                condenseSegment = { _, _ ->
                    condenseCalls.incrementAndGet()
                    "အတို"
                }
            )

            assertEquals(6, results.size)
            assertEquals(listOf(0, 1, 2, 3, 4, 5), results.map { it.index })
            assertTrue("Expected concurrent synthesis (peak >= 2), got ${peakConcurrency.get()}", peakConcurrency.get() >= 2)
            assertEquals(6, synthCalls.get())
            assertEquals(0, condenseCalls.get())
            assertTrue(results.all { it.voiceAudioPath != null && File(it.voiceAudioPath).exists() })

            // Re-running with already-valid WAV paths reuses them without redundant network calls
            val reused = com.example.viewmodel.synthesizeSegmentsConcurrently(
                segments = results,
                totalDurationMs = 15_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 3,
                measureDurationMs = { 1400L },
                condenseSegment = { _, _ -> null }
            )
            assertEquals(6, reused.size)
            assertEquals(6, synthCalls.get())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `snappy compaction and smart tempo shorten dense 80s video near 60s while keeping all dialogues`() {
        val cues = (0 until 10).map { i ->
            val start = 2_000L + i * 7_500L
            com.example.model.SubtitleCue(
                dialogueId = "d_$i",
                subtitleText = "စကား $i",
                displaySubtitleText = "စကား $i",
                startTimeMs = start,
                endTimeMs = start + 6_800L,
                voiceAudioPath = "/tmp/d_$i.wav"
            )
        }
        val sourceDurationMs = 80_000L
        val plan = com.example.media.DialogueTimelineCompactor.buildSnappyPlan(
            videoDurationMs = sourceDurationMs,
            cues = cues
        )

        assertTrue("Expected tempo speedup > 1.0, got ${plan.playbackSpeedFactor}", plan.playbackSpeedFactor > 1.0f)
        assertTrue("Expected output near 60s, got ${plan.totalOutputDurationMs}ms", plan.totalOutputDurationMs in 50_000L..66_000L)
        assertEquals(10, plan.remappedCues.size)
        assertTrue(plan.remappedCues.all { it.startTimeMs >= 0L && it.endTimeMs <= plan.totalOutputDurationMs + 50L })
    }

    @Test
    fun `timeScalePcm shortens sine wave audio cleanly while preserving signal energy`() {
        val sampleRate = 24000
        val count = sampleRate // 1 second
        val pcm = ShortArray(count) { i ->
            (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / sampleRate) * 12000.0).toInt().toShort()
        }
        val scaled = com.example.media.DialogueTimelineCompactor.timeScalePcm(
            input = pcm,
            sampleRate = sampleRate,
            speedFactor = 1.25f
        )
        val expectedLen = (count / 1.25f).toInt()
        assertTrue("Scaled length ${scaled.size} should be near $expectedLen", kotlin.math.abs(scaled.size - expectedLen) <= sampleRate / 50)
        val peak = scaled.maxOfOrNull { kotlin.math.abs(it.toInt()) } ?: 0
        assertTrue("Scaled PCM should preserve audible energy, peak=$peak", peak > 3000)
    }

    @Test
    fun `real Nara voice preset lookup and 9-grid position helpers match live spec`() {
        assertEquals(com.example.model.NaraVoicePreset.SHOON, com.example.model.NaraVoicePreset.fromVoiceId("shoon"))
        assertEquals(com.example.model.NaraVoicePreset.THAZIN, com.example.model.NaraVoicePreset.fromVoiceId("THAZIN"))
        assertEquals(com.example.model.NaraVoicePreset.KO_BANYAR, com.example.model.NaraVoicePreset.fromVoiceId("ko-banyar"))
        assertEquals(com.example.model.NaraVoicePreset.HTET_MYAT, com.example.model.NaraVoicePreset.fromVoiceId("htet-myat"))
        assertEquals(com.example.model.NaraVoicePreset.SHOON, com.example.model.NaraVoicePreset.fromVoiceId("unknown"))

        assertEquals(9, com.example.model.OverlayGridPosition.entries.size)
        assertEquals(com.example.model.OverlayGridPosition.TOP_LEFT, com.example.model.OverlayGridPosition.nearestTo(0.05f, 0.05f))
        assertEquals(com.example.model.OverlayGridPosition.CENTER, com.example.model.OverlayGridPosition.nearestTo(0.50f, 0.50f))
        assertEquals(com.example.model.OverlayGridPosition.BOTTOM_RIGHT, com.example.model.OverlayGridPosition.nearestTo(0.95f, 0.95f))
    }

    @Test
    fun `bilingual language persistence dynamic version label and 4 thumbnail candidates work`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.saveAppLanguage(com.example.model.AppLanguage.ENGLISH)
        assertEquals(com.example.model.AppLanguage.ENGLISH, repo.apiSettingsFlow.first().appLanguage)
        assertEquals("Home", com.example.model.AppStrings.of(com.example.model.AppLanguage.ENGLISH).navHome)
        repo.saveAppLanguage(com.example.model.AppLanguage.MYANMAR)
        assertEquals(com.example.model.AppLanguage.MYANMAR, repo.apiSettingsFlow.first().appLanguage)
        assertEquals("ပင်မစာမျက်နှာ", com.example.model.AppStrings.of(com.example.model.AppLanguage.MYANMAR).navHome)

        // Dynamic version label reads directly from BuildConfig and never displays Free Tier
        val expectedVer = "v${com.example.BuildConfig.VERSION_NAME} (#${com.example.BuildConfig.VERSION_CODE})"
        assertEquals(expectedVer, com.example.model.APP_VERSION_LABEL)
        assertFalse(com.example.model.LlmEngine.GEMINI_FREE.label.contains("Free", ignoreCase = true))

        // Fallback TikTok pack generates 4 well-spaced candidate frames and story hashtags including #Foryou
        val segs = listOf(
            TranscriptSegment(0, 2_000L, 6_000L, "I love you so much!", "ငါမင်းကို အရမ်းချစ်တယ်!"),
            TranscriptSegment(1, 14_000L, 19_000L, "This is a secret truth.", "ဒါက လျှို့ဝှက်အမှန်တရားပဲ။"),
            TranscriptSegment(2, 28_000L, 33_000L, "Wait, don't leave!", "နေပါဦး မသွားပါနဲ့!"),
            TranscriptSegment(3, 45_000L, 50_000L, "Why did you betray me?", "ဘာလို့ငါ့ကို သစ္စာဖောက်တာလဲ?")
        )
        val pack = com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(segs, 60_000L)
        assertEquals(4, pack.bestTimestampsMs.size)
        assertTrue(pack.hashtags.any { it.equals("#Foryou", ignoreCase = true) })
        assertTrue(pack.hashtags.any { it.contains("Love", ignoreCase = true) || it.contains("Romance", ignoreCase = true) || it.contains("Mystery", ignoreCase = true) })
    }

    @Test
    fun `gemini model ranking prioritizes 3_5 flash lite and translation detector catches untranslated lines`() {
        val ranked = RecapApiClient.rankGeminiModels(
            listOf(
                "models/text-embedding-004",
                "models/gemini-2.0-flash",
                "models/gemini-2.5-flash-lite",
                "models/gemini-2.5-flash-tts",
                "models/gemini-3.5-flash-lite",
                "models/gemini-3.5-flash",
                "models/gemini-2.5-pro",
                "models/imagen-3.0-generate-002"
            )
        )
        assertEquals("gemini-3.5-flash-lite", ranked.first())
        assertEquals("gemini-3.5-flash", ranked[1])
        assertFalse(ranked.any { it.contains("embedding") || it.contains("tts") || it.contains("imagen") })

        val originals = listOf(
            TranscriptSegment(0, 0L, 2_000L, "Where are you going?"),
            TranscriptSegment(1, 2_000L, 4_000L, "Don't leave me!"),
            TranscriptSegment(2, 4_000L, 6_000L, "123!")
        )
        val translated = listOf(
            originals[0].copy(burmeseText = "ဘယ်သွားမလို့လဲ?"),
            originals[1].copy(burmeseText = "Don't leave me!"),
            originals[2].copy(burmeseText = "123!")
        )
        val missed = RecapApiClient.findUntranslatedSegments(originals, translated)
        assertEquals(listOf(1), missed.map { it.index })
        assertTrue(RecapApiClient.containsMyanmarScript("ဘယ်သွားမလို့လဲ?"))
        assertFalse(RecapApiClient.containsMyanmarScript("Don't leave me!"))
    }

    @Test
    fun `dialogue remover suppresses centered stereo voice while preserving stereo music and bass`() {
        val sr = 44100
        val total = sr // 1 second
        val left = ShortArray(total)
        val right = ShortArray(total)
        // Centered 1000 Hz speech tone (identical L==R) + stereo-panned 300 Hz BGM (+L / -R)
        for (i in 0 until total) {
            val t = i.toDouble() / sr.toDouble()
            val centerVoice = 0.45 * kotlin.math.sin(2.0 * kotlin.math.PI * 1000.0 * t)
            val stereoBgm = 0.25 * kotlin.math.sin(2.0 * kotlin.math.PI * 300.0 * t)
            left[i] = ((centerVoice + stereoBgm) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
            right[i] = ((centerVoice - stereoBgm) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        val stereoBuf = com.example.audio.DialogueRemover.DecodedAudioBuffer(left, right, sr)
        assertTrue(com.example.audio.DialogueRemover.hasTrueStereoSeparation(stereoBuf))

        // Full 1-second active dialogue window
        val bgBed = com.example.audio.DialogueRemover.extractBackgroundBed(
            audio = stereoBuf,
            dialogueIntervalsMs = listOf(0L to 1000L)
        )
        assertEquals(total, bgBed.size)

        // Compare correlation energy of 300 Hz (BGM) vs 1000 Hz (center voice) inside steady region
        fun toneEnergy(samples: ShortArray, freqHz: Double): Double {
            var re = 0.0
            var im = 0.0
            val start = sr / 5
            val end = (sr * 4) / 5
            for (i in start until end) {
                val angle = 2.0 * kotlin.math.PI * freqHz * i / sr
                val s = samples[i] / 32767.0
                re += s * kotlin.math.cos(angle)
                im += s * kotlin.math.sin(angle)
            }
            return kotlin.math.sqrt(re * re + im * im)
        }
        val bgmEnergy = toneEnergy(bgBed, 300.0)
        val voiceEnergy = toneEnergy(bgBed, 1000.0)
        assertTrue("Expected stereo BGM ($bgmEnergy) to strongly dominate cancelled center voice ($voiceEnergy)", bgmEnergy > voiceEnergy * 8.0)

        // Also verify mono / dual-mono fallback suppresses vocal-band tone relative to bass
        val dualLeft = ShortArray(total) { i ->
            val t = i.toDouble() / sr.toDouble()
            val bass = 0.35 * kotlin.math.sin(2.0 * kotlin.math.PI * 80.0 * t)
            val voice = 0.35 * kotlin.math.sin(2.0 * kotlin.math.PI * 1200.0 * t)
            ((bass + voice) * 32767.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        val dualBuf = com.example.audio.DialogueRemover.DecodedAudioBuffer(dualLeft, dualLeft.copyOf(), sr)
        assertFalse(com.example.audio.DialogueRemover.hasTrueStereoSeparation(dualBuf))
        val monoBg = com.example.audio.DialogueRemover.extractBackgroundBed(
            audio = dualBuf,
            dialogueIntervalsMs = listOf(0L to 1000L)
        )
        assertTrue(toneEnergy(monoBg, 80.0) > toneEnergy(monoBg, 1200.0) * 5.0)
    }

    @Test
    fun `dialogue remover mixer respects zero mix level and ducks bgm under voiceover`() {
        val sr = 44100
        val total = sr / 2
        val voice = IntArray(total) { i ->
            if (i >= total / 2) (16000.0 * kotlin.math.sin(2.0 * kotlin.math.PI * 440.0 * i / sr)).toInt() else 0
        }
        val bg = ShortArray(total) { 10000 }

        val pureVoice = com.example.audio.DialogueRemover.mixWithVoiceover(voice, bg, bgMixLevel = 0.0f, sampleRate = sr)
        assertEquals(0, pureVoice[100].toInt())
        val activePeak = (total / 2 until total).maxOf { kotlin.math.abs(pureVoice[it].toInt()) }
        assertTrue("Expected audible voice peak ($activePeak)", activePeak > 10_000)

        val mixed = com.example.audio.DialogueRemover.mixWithVoiceover(voice, bg, bgMixLevel = 0.35f, sampleRate = sr)
        // First half has no voiceover, so audible BGM bed (~3500) should be present cleanly
        assertTrue("Expected BGM bed ~3500, got ${mixed[sr / 4]}", mixed[sr / 4] in 3000..4000)
        // Second half has active voiceover: when voice crosses zero after envelope settles, BGM is smoothly ducked below un-ducked level
        val duckedZeroSample = (total - 2000 until total).first { kotlin.math.abs(voice[it]) < 50 }
        assertTrue("Expected ducked BGM (${mixed[duckedZeroSample]}) < un-ducked BGM (${mixed[sr / 4]})", mixed[duckedZeroSample] < mixed[sr / 4] - 500)
    }

    @Test
    fun `promo clip renderer splits Burmese script, aligns slides, and computes proportional captions`() {
        val script = "Paid App တွေ မဝယ်နိုင်လို့ စိတ်ညစ်နေလား။ NT Recap ကို Free သုံးလို့ရပြီ!\nစမ်းသုံးကြည့်ပါ။"
        val chunks = com.example.media.PromoClipRenderer.splitScriptForTts(script, maxCharsPerChunk = 80)
        assertEquals(3, chunks.size)
        assertTrue(chunks[0].contains("Paid App"))
        assertTrue(chunks[2].contains("စမ်းသုံး"))

        val schedule = com.example.media.PromoClipRenderer.computeSlideSchedule(slideCount = 4, totalDurationMs = 12_000L)
        assertEquals(4, schedule.size)
        assertEquals(0L, schedule.first().startMs)
        assertEquals(12_000L, schedule.last().endMs)
        assertEquals(3_000L, schedule[0].durationMs)

        val captions = com.example.media.PromoClipRenderer.buildCaptionCues(chunks, totalDurationMs = 12_000L)
        assertEquals(3, captions.size)
        assertEquals(0L, captions.first().first.first)
        assertEquals(12_000L, captions.last().first.second)

        assertEquals(720 to 1280, com.example.media.PromoClipRenderer.resolveClipDimensions(VideoAspectRatioOption.RATIO_9_16))
        assertEquals(1280 to 720, com.example.media.PromoClipRenderer.resolveClipDimensions(VideoAspectRatioOption.RATIO_16_9))
    }

    @Test
    fun `recording sync plan aligns screen recording duration accurately to Burmese voiceover`() {
        val chunks = listOf("Line 1", "Line 2", "Line 3", "Line 4")

        // 1. Slightly longer (38s video vs 30s voiceover) -> smooth speed-fit without dropping footage
        val smoothPlan = com.example.media.PromoClipRenderer.buildRecordingSyncPlan(
            videoDurationMs = 38_000L,
            voiceDurationMs = 30_000L,
            scriptChunks = chunks,
            syncMode = com.example.model.RecordingSyncMode.AUTO_FIT
        )
        assertEquals(30_000L, smoothPlan.totalOutputDurationMs)
        assertEquals(1, smoothPlan.ranges.size)
        assertEquals(0L, smoothPlan.skippedDurationMs)
        assertTrue(smoothPlan.playbackSpeedFactor in 1.25f..1.28f)
        assertEquals(4, smoothPlan.remappedCues.size)

        // 2. Much longer (90s video vs 30s voiceover) -> evenly-spaced highlight cuts from start to end
        val cutPlan = com.example.media.PromoClipRenderer.buildRecordingSyncPlan(
            videoDurationMs = 90_000L,
            voiceDurationMs = 30_000L,
            scriptChunks = chunks,
            syncMode = com.example.model.RecordingSyncMode.AUTO_FIT
        )
        assertEquals(30_000L, cutPlan.totalOutputDurationMs)
        assertEquals(4, cutPlan.ranges.size)
        assertEquals(0L, cutPlan.ranges.first().sourceStartMs)
        assertEquals(90_000L, cutPlan.ranges.last().sourceEndMs)
        assertTrue(cutPlan.skippedDurationMs > 40_000L)

        // 3. TRIM_END mode -> natural 1.0x speed, cuts cleanly at 30s
        val trimPlan = com.example.media.PromoClipRenderer.buildRecordingSyncPlan(
            videoDurationMs = 60_000L,
            voiceDurationMs = 30_000L,
            scriptChunks = chunks,
            syncMode = com.example.model.RecordingSyncMode.TRIM_END
        )
        assertEquals(30_000L, trimPlan.totalOutputDurationMs)
        assertEquals(1.0f, trimPlan.playbackSpeedFactor, 0.01f)
        assertEquals(30_000L, trimPlan.skippedDurationMs)
        assertEquals(30_000L, trimPlan.ranges.first().sourceEndMs)

        // 4. Shorter video (20s video vs 30s voiceover) -> gentle slow-down bounded >= 0.85x
        val shortPlan = com.example.media.PromoClipRenderer.buildRecordingSyncPlan(
            videoDurationMs = 20_000L,
            voiceDurationMs = 30_000L,
            scriptChunks = chunks,
            syncMode = com.example.model.RecordingSyncMode.AUTO_FIT
        )
        assertEquals(30_000L, shortPlan.totalOutputDurationMs)
        assertTrue(shortPlan.playbackSpeedFactor in 0.84f..0.86f)
    }

    @Test
    fun `promo script pack parser handles json markdown fences plain fallback and normalizes hashtags`() {
        val apiClient = RecapApiClient()

        val validJson = """
            ```json
            {
              "script": "[hook] Paid App တွေ မဝယ်နိုင်လို့ စိတ်ညစ်နေလား။ ဒီနေ့တော့ အလကား သုံးလို့ရပြီ။",
              "caption": "Free သုံးနိုင်တဲ့ Recap App #test",
              "hashtags": ["MyanmarTikTok", "NTRecap", "AIApp"]
            }
            ```
        """.trimIndent()
        val parsed = apiClient.parsePromoScriptPackResponse(validJson, "Free Recap App")
        assertFalse(parsed.script.contains("[hook]"))
        assertTrue(parsed.script.contains("Paid App"))
        assertFalse(parsed.thumbnailCaption.contains("#test"))
        assertTrue(parsed.thumbnailCaption.contains("Free"))
        assertTrue(parsed.hashtags.any { it.equals("#Foryou", ignoreCase = true) })
        assertTrue(parsed.hashtags.any { it.equals("#fyp", ignoreCase = true) })
        assertTrue(parsed.hashtags.any { it.equals("#MyanmarTikTok", ignoreCase = true) })

        val plainFallback = apiClient.parsePromoScriptPackResponse(
            "```text\nTikTok မှာ View တက်ဖို့ အခုပဲ စမ်းသုံးကြည့်ပါ။\n```",
            "TikTok Growth Tips"
        )
        assertFalse(plainFallback.script.contains("```"))
        assertTrue(plainFallback.script.contains("TikTok"))
        assertEquals("TikTok Growth Tips", plainFallback.thumbnailCaption)
        assertTrue(plainFallback.hashtags.any { it.equals("#Foryou", ignoreCase = true) })
        assertTrue(plainFallback.hashtags.any { it.equals("#fyp", ignoreCase = true) })
    }

    @Test
    fun `script pipeline defines five ordered pending steps ending with thumbnail and hashtags`() {
        val steps = com.example.model.defaultScriptPipelineSteps()
        assertEquals(5, steps.size)
        assertEquals(
            listOf(
                com.example.model.ScriptPipelineStepType.PREPARE_SOURCE,
                com.example.model.ScriptPipelineStepType.VOICEOVER,
                com.example.model.ScriptPipelineStepType.TIMING_SYNC,
                com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                com.example.model.ScriptPipelineStepType.GENERATE_ASSETS
            ),
            steps.map { it.type }
        )
        assertTrue(steps.all { it.status == com.example.model.PipelineStepStatus.PENDING })
    }

    @Test
    fun `content tone directive is injected into promo script prompt`() {
        val apiClient = RecapApiClient()
        val thrillerPrompt = apiClient.buildPromoScriptPrompt("Mystery app review", com.example.model.ContentTone.THRILLER)
        assertTrue(thrillerPrompt.contains("THRILLER"))
        assertTrue(thrillerPrompt.contains("suspenseful", ignoreCase = true))

        val comedyPrompt = apiClient.buildPromoScriptPrompt("Funny recap", com.example.model.ContentTone.COMEDY)
        assertTrue(comedyPrompt.contains("COMEDY"))
        assertTrue(comedyPrompt.contains("humor", ignoreCase = true))
    }

    @Test
    fun `style preset list round trips cleanly through JSON`() {
        val presets = listOf(
            com.example.model.StylePreset(
                id = "p1",
                name = "TikTok Bold",
                overlayConfig = com.example.model.StudioOverlayConfig(
                    subtitleConfig = com.example.model.SubtitleConfig(
                        fontFamily = SubtitleFontFamily.NOTO_SANS_MYANMAR,
                        fontSizeSp = 28f,
                        verticalPosition = 0.72f
                    ),
                    blurConfig = com.example.model.BlurOverlayConfig(
                        enabled = true,
                        frostIntensity = 0.85f
                    ),
                    watermarkConfig = com.example.model.WatermarkConfig(
                        text = "MyChannel",
                        textGridPosition = com.example.model.OverlayGridPosition.BOTTOM_LEFT
                    ),
                    originalAudioMixLevel = 0.45f,
                    aspectRatioOption = VideoAspectRatioOption.RATIO_9_16,
                    qualityOption = VideoQualityOption.HD_720P
                )
            )
        )
        val encoded = com.example.model.StylePreset.encodeList(presets)
        val decoded = com.example.model.StylePreset.decodeList(encoded)
        assertEquals(1, decoded.size)
        assertEquals("p1", decoded[0].id)
        assertEquals("TikTok Bold", decoded[0].name)
        assertEquals(SubtitleFontFamily.NOTO_SANS_MYANMAR, decoded[0].overlayConfig.subtitleConfig.fontFamily)
        assertEquals(28f, decoded[0].overlayConfig.subtitleConfig.fontSizeSp, 0.01f)
        assertTrue(decoded[0].overlayConfig.blurConfig.enabled)
        assertEquals("MyChannel", decoded[0].overlayConfig.watermarkConfig.text)
        assertEquals(VideoAspectRatioOption.RATIO_9_16, decoded[0].overlayConfig.aspectRatioOption)
        assertEquals(VideoQualityOption.HD_720P, decoded[0].overlayConfig.qualityOption)
        assertEquals(0.45f, decoded[0].overlayConfig.originalAudioMixLevel, 0.01f)
    }

    @Test
    fun `script draft round trips cleanly through JSON`() {
        val draft = com.example.model.ScriptDraft(
            topicPrompt = "Free recap app",
            scriptText = "ဒီ app လေးက တကယ် အသုံးဝင်ပါတယ်။",
            thumbnailCaption = "အလကား သုံးလို့ရပြီ!",
            hashtagsText = "#Foryou #fyp #NTRecap",
            tone = com.example.model.ContentTone.EDUCATIONAL,
            hookTitleEnabled = true,
            hookTitleText = "မသိသေးရင် နောင်တရမယ်!",
            outroCtaEnabled = true,
            outroCtaText = "Follow လုပ်ခဲ့ပါ!",
            customBgmPath = "/tmp/bgm.mp3",
            customBgmName = "suspense.mp3",
            customBgmVolume = 0.30f,
            aspectRatioOption = VideoAspectRatioOption.RATIO_9_16,
            transitionEffect = com.example.model.ClipTransitionEffect.ZOOM_PULSE
        )
        val decoded = com.example.model.ScriptDraft.decode(draft.encode())
        assertEquals(draft, decoded)
    }

    @Test
    fun `hook and outro overlay timing windows stay accurate across video durations`() {
        val total = 10_000L
        assertTrue(com.example.media.PromoClipRenderer.shouldDrawHookOverlay(0L, total, "Hook!"))
        assertTrue(com.example.media.PromoClipRenderer.shouldDrawHookOverlay(2_000L, total, "Hook!"))
        assertFalse(com.example.media.PromoClipRenderer.shouldDrawHookOverlay(3_500L, total, "Hook!"))
        assertFalse(com.example.media.PromoClipRenderer.shouldDrawHookOverlay(0L, total, ""))

        assertFalse(com.example.media.PromoClipRenderer.shouldDrawOutroOverlay(5_000L, total, "Follow!"))
        assertTrue(com.example.media.PromoClipRenderer.shouldDrawOutroOverlay(8_500L, total, "Follow!"))
        assertTrue(com.example.media.PromoClipRenderer.shouldDrawOutroOverlay(10_000L, total, "Follow!"))
        assertFalse(com.example.media.PromoClipRenderer.shouldDrawOutroOverlay(9_000L, total, "  "))
    }

    @Test
    fun `custom bgm looping and ducking mix preserves voiceover and fills target length`() {
        val voice = ShortArray(400) { i -> (if (i < 200) 12_000 else 0).toShort() }
        val shortBgm = ShortArray(100) { 6_000.toShort() }
        val looped = com.example.media.PromoClipRenderer.loopPcmToLength(shortBgm, 400)
        assertEquals(400, looped.size)
        assertEquals(6_000.toShort(), looped[350])

        val mixed = com.example.media.PromoClipRenderer.mixVoiceWithCustomBgm(
            voicePcm = voice,
            rawBgmPcm = shortBgm,
            targetSamples = 400,
            bgmVolume = 0.25f,
            sampleRate = 44100
        )
        assertEquals(400, mixed.size)
        assertTrue(mixed[50] > mixed[350])
        assertTrue(mixed[350] > 0)
    }

    @Test
    fun `formatShortUserId returns deterministic 8-digit numeric id`() {
        val idA1 = com.example.auth.formatShortUserId("firebase_uid_alpha_12345")
        val idA2 = com.example.auth.formatShortUserId("firebase_uid_alpha_12345")
        val idB = com.example.auth.formatShortUserId("firebase_uid_beta_98765")
        assertEquals(8, idA1.length)
        assertTrue(idA1.all { it.isDigit() })
        assertEquals(idA1, idA2)
        assertTrue(idA1 != idB)
        assertEquals("-", com.example.auth.formatShortUserId("   "))
    }
}

