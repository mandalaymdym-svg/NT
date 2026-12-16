package com.example

import android.net.Uri
import com.example.audio.InvalidVoiceInputException
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.SecureKeyCrypto
import com.example.media.GlVideoRenderer
import com.example.media.VideoProcessor
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.PipelineStepType
import com.example.model.SubtitleFontFamily
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.network.RecapApiClient
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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

        // Valid descriptor passes without throwing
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
    fun `voiceover router routes exclusively to Gemini TTS and validates empty input`() = runTest {
        var capturedGender: VoiceGender? = null
        var capturedSpeed = 0f

        val gateway = object : VoiceSynthesizerGateway {
            override suspend fun synthesizeWithGeminiTts(
                text: String,
                gender: VoiceGender,
                speakingSpeed: Float,
                apiKey: String,
                outputAudioFile: File
            ): String {
                capturedGender = gender
                capturedSpeed = speakingSpeed
                outputAudioFile.writeBytes(byteArrayOf(1, 2, 3, 4))
                return "gemini-tts-${gender.name.lowercase()}"
            }
        }

        val router = VoiceoverRouter(gateway)
        val settings = ApiSettings(
            geminiTtsKey = "gemini-tts-key",
            voiceEngine = VoiceEngine.GEMINI_TTS,
            voiceGender = VoiceGender.MALE,
            speakingSpeed = 1.15f,
            subtitleFont = SubtitleFontFamily.ZAWGYI_ONE
        )
        val outFile = tempFolder.newFile("vo_test.wav")
        val outcome = router.synthesizeSegment("ဒီဇာတ်ကွက်က အရမ်းစိတ်လှုပ်ရှားစရာပါ။", settings, outFile)

        assertEquals("Gemini TTS", outcome.providerUsed)
        assertEquals(VoiceGender.MALE, capturedGender)
        assertEquals(1.15f, capturedSpeed, 0.001f)
        assertEquals(DetectedLanguage.MYANMAR, outcome.detectedLanguage)
        assertEquals(SubtitleFontFamily.ZAWGYI_ONE, settings.subtitleFont)

        var threwEmpty = false
        try {
            router.synthesizeSegment("   ", settings, tempFolder.newFile("empty.wav"))
        } catch (_: InvalidVoiceInputException) {
            threwEmpty = true
        }
        assertTrue(threwEmpty)
    }

    @Test
    fun `timeline assembly respects voice volume prevents overlap and attenuates original bgm`() {
        val sampleRate = 44100
        val clip1 = ShortArray((sampleRate * 1.5).toInt()) { i ->
            (18000.0 * sin(2.0 * Math.PI * 440.0 * i / sampleRate)).roundToInt().toShort()
        }
        val clip2 = ShortArray((sampleRate * 1.2).toInt()) { i ->
            (1800.0 * sin(2.0 * Math.PI * 520.0 * i / sampleRate)).roundToInt().toShort()
        }
        val bgm = ShortArray(sampleRate * 5) { 4000 }

        val seg1 = TranscriptSegment(0, startMs = 0L, endMs = 1500L, originalText = "Line 1", burmeseText = "စာကြောင်း ၁")
        val seg2 = TranscriptSegment(1, startMs = 1000L, endMs = 2200L, originalText = "Line 2", burmeseText = "စာကြောင်း ၂")

        val result = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 5000L,
            clips = listOf(seg1 to clip1, seg2 to clip2),
            sampleRate = sampleRate,
            originalAudioPcm = bgm,
            originalAudioMixLevel = 0.15f,
            voiceVolumeLevel = 0.9f
        )

        assertEquals(2, result.syncedSegments.size)
        val s1 = result.syncedSegments[0]
        val s2 = result.syncedSegments[1]

        assertTrue("Expected s2.startMs (${s2.startMs}) > s1.endMs (${s1.endMs})", s2.startMs > s1.endMs)
        assertTrue((s2.endMs - s2.startMs) >= 1150L)

        val tailSample = result.pcm[(sampleRate * 4.5).toInt()]
        assertEquals(600, tailSample.toInt())

        val norm1 = VideoProcessor.normalizeLoudness(clip1)
        val norm2 = VideoProcessor.normalizeLoudness(clip2)
        val rms1 = kotlin.math.sqrt(norm1.map { it.toDouble() * it }.average())
        val rms2 = kotlin.math.sqrt(norm2.map { it.toDouble() * it }.average())
        assertTrue(abs(rms1 - rms2) / rms1 < 0.15)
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
    fun `recap job stage bitmask and json serialization preserve project state cleanly`() {
        var mask = 0
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.UPLOAD)
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.EXTRACT_AUDIO)
        mask = RecapJobRepository.markStageCompleted(mask, PipelineStepType.TRANSCRIBE)

        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.UPLOAD))
        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.EXTRACT_AUDIO))
        assertTrue(RecapJobRepository.isStageCompleted(mask, PipelineStepType.TRANSCRIBE))
        assertFalse(RecapJobRepository.isStageCompleted(mask, PipelineStepType.TRANSLATE))

        val segs = listOf(
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 2400L,
                originalText = "Watch closely",
                speakerLabel = "A",
                burmeseText = "သေချာကြည့်ထားနော်",
                measuredAudioDurationMs = 2100L,
                providerUsed = "Gemini TTS"
            )
        )
        val encoded = RecapJobRepository.encodeSegments(segs)
        val decoded = RecapJobRepository.decodeSegments(encoded)
        assertEquals(1, decoded.size)
        assertEquals("သေချာကြည့်ထားနော်", decoded[0].burmeseText)
        assertEquals(2100L, decoded[0].measuredAudioDurationMs)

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
    fun `groq and assemblyai connection checks return Burmese ready messages`() = runTest {
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val json = when {
                    url.contains("api.groq.com") -> """{"data":[{"id":"llama-3.3-70b-versatile"}]}"""
                    url.contains("api.assemblyai.com") -> """{"transcripts":[]}"""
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
        assertTrue(groqStatus.contains("ချိတ်ဆက်ပြီး"))
        assertTrue(asmStatus.contains("ချိတ်ဆက်ပြီး"))
        assertEquals(DetectedLanguage.MYANMAR, LanguageAndVoiceRouter.detectLanguage("သဘာဝကျသော မြန်မာစကား"))
    }
}
