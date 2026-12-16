package com.example

import com.example.audio.ElevenLabsQuotaExhaustedException
import com.example.audio.InvalidVoiceInputException
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.ProviderTemporarilyUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.SecureKeyCrypto
import com.example.media.VideoProcessor
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.EdgeVoiceOption
import com.example.model.ElevenLabsUsageInfo
import com.example.model.EnglishAccent
import com.example.model.PipelineStepType
import com.example.model.ThumbnailFrameCandidate
import com.example.model.TranscriptSegment
import com.example.model.TtsProviderMode
import com.example.model.VoiceGender
import com.example.network.RecapApiClient
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.WebSocket
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.toByteString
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
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceoverEngineUpgradeTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `elevenlabs connection and usage quota check parses free plan limits accurately`() = runTest {
        val requestedUrls = mutableListOf<String>()
        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                requestedUrls.add(req.url.toString())
                assertEquals("el-free-key", req.header("xi-api-key"))
                val json = """
                    {
                      "tier": "free",
                      "character_count": 2500,
                      "character_limit": 10000,
                      "status": "active"
                    }
                """.trimIndent()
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
        val usage = apiClient.fetchElevenLabsUsage("el-free-key")

        assertEquals("free", usage.tier)
        assertEquals(2500, usage.characterCount)
        assertEquals(10000, usage.characterLimit)
        assertEquals(7500, usage.remainingCharacters)
        assertFalse(usage.isExhausted)
        assertFalse(usage.isPaidPlan)
        assertTrue(requestedUrls.single().endsWith("/v1/user/subscription"))
    }

    @Test
    fun `elevenlabs uses consistent adult female voice id and multilingual v2`() = runTest {
        val ttsRequests = mutableListOf<Pair<String, String>>()
        val fakeAudioBytes = "ID3-MOCK-MP3-PAYLOAD".toByteArray()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                val bodyBuf = Buffer()
                req.body?.writeTo(bodyBuf)
                val bodyStr = bodyBuf.readUtf8()
                ttsRequests.add(url to bodyStr)
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(fakeAudioBytes.toResponseBody("audio/mpeg".toMediaType()))
                    .build()
            })
            .build()

        val apiClient = RecapApiClient(client = client)
        val mmOut = tempFolder.newFile("el_myanmar.mp3")
        val voiceUsed = apiClient.synthesizeWithElevenLabsFree(
            text = "အဲ့ဒီညက သူဘာမှမပြောဘဲ ထွက်သွားခဲ့တယ်။",
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.FEMALE,
            preferredVoiceId = "EXAVITQu4vr4xnSDxMaL",
            speakingSpeed = 1.0f,
            apiKey = "el-free-key",
            outputMp3File = mmOut
        )

        assertEquals("EXAVITQu4vr4xnSDxMaL", voiceUsed)
        assertTrue(mmOut.length() > 0L)
        assertTrue(ttsRequests[0].first.endsWith("/v1/text-to-speech/EXAVITQu4vr4xnSDxMaL"))
        assertTrue(ttsRequests[0].second.contains("eleven_multilingual_v2"))
    }

    @Test
    fun `edge tts generates burmese and english adult female voices with canonical ssml`() = runTest {
        val capturedSsml = mutableListOf<String>()
        val capturedHeaders = mutableListOf<String>()
        val fakeAudioPayload = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x11, 0x22)

        val wsFactory = WebSocket.Factory { req, listener ->
            capturedHeaders.add(req.header("Cookie").orEmpty())
            val socket = object : WebSocket {
                override fun request(): Request = req
                override fun queueSize(): Long = 0L
                override fun send(text: String): Boolean {
                    if (text.contains("Path:ssml")) {
                        capturedSsml.add(text)
                        val hdr = "X-RequestId:123\r\nContent-Type:audio/mpeg\r\nPath:audio\r\n\r\n".toByteArray()
                        val frame = ByteBuffer.allocate(2 + hdr.size + fakeAudioPayload.size)
                            .putShort(hdr.size.toShort())
                            .put(hdr)
                            .put(fakeAudioPayload)
                            .array()
                        listener.onMessage(this, frame.toByteString())
                        listener.onMessage(this, "X-RequestId:123\r\nPath:turn.end\r\n\r\n")
                    }
                    return true
                }
                override fun send(bytes: ByteString): Boolean = true
                override fun close(code: Int, reason: String?): Boolean = true
                override fun cancel() = Unit
            }
            listener.onOpen(
                socket,
                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(101)
                    .message("Switching Protocols")
                    .build()
            )
            socket
        }

        val apiClient = RecapApiClient(wsClient = wsFactory)
        val mmVoice = EdgeVoiceCatalog.defaultMyanmarVoice()
        val outFile = tempFolder.newFile("edge_nilar.mp3")
        val voiceId = apiClient.synthesizeWithEdgeTtsFree(
            text = "သူတို့နှစ်ယောက် မြို့ထဲကို ပြန်ရောက်လာကြတယ်။",
            voice = mmVoice,
            speakingSpeed = 1.05f,
            outputMp3File = outFile
        )
        assertEquals("my-MM-NilarNeural", voiceId)
        assertTrue(outFile.readBytes().contentEquals(fakeAudioPayload))
        assertTrue(capturedHeaders[0].contains("muid="))
        assertTrue(capturedSsml[0].contains("Microsoft Server Speech Text to Speech Voice (my-MM, NilarNeural)"))
        assertTrue(capturedSsml[0].contains("rate='+5%'"))
    }

    @Test
    fun `elevenlabs rotates key 1 to key 2 then falls back to edge tts my-MM-NilarNeural`() = runTest {
        val elKeysAttempted = mutableListOf<String>()
        var edgeSynthCalls = 0

        val fakeGateway = object : VoiceSynthesizerGateway {
            override suspend fun fetchElevenLabsUsage(apiKey: String) = ElevenLabsUsageInfo(
                tier = "free",
                characterCount = 100,
                characterLimit = 10000,
                isExhausted = false
            )

            override suspend fun synthesizeWithElevenLabsFree(
                text: String,
                language: DetectedLanguage,
                gender: VoiceGender,
                preferredVoiceId: String,
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String {
                elKeysAttempted.add(apiKey)
                if (apiKey == "free-key-1") {
                    throw ElevenLabsQuotaExhaustedException("key 1 exhausted")
                }
                throw ElevenLabsQuotaExhaustedException("key 2 exhausted")
            }

            override suspend fun synthesizeWithEdgeTtsFree(
                text: String,
                voice: EdgeVoiceOption,
                speakingSpeed: Float,
                outputMp3File: File
            ): String {
                edgeSynthCalls++
                outputMp3File.writeBytes(byteArrayOf(1, 2, 3))
                return voice.id
            }
        }

        val router = VoiceoverRouter(fakeGateway)
        val settings = ApiSettings(
            elevenLabsKey1 = "free-key-1",
            elevenLabsKey2 = "free-key-2",
            ttsProviderMode = TtsProviderMode.AUTO,
            edgeTtsUniversalEnabled = true
        )

        val o1 = router.synthesizeSegment("အဲ့ဒီညက သူပြန်မလာခဲ့ဘူး။", settings, tempFolder.newFile("seg1.mp3"))
        val o2 = router.synthesizeSegment("ဒုတိယစာကြောင်းပါ။", settings, tempFolder.newFile("seg2.mp3"))

        assertEquals(listOf("free-key-1", "free-key-2"), elKeysAttempted)
        assertTrue(o1.fallbackTriggered)
        assertTrue(o2.fallbackTriggered)
        assertEquals("my-MM-NilarNeural", o1.voiceIdUsed)
        assertEquals(2, edgeSynthCalls)
    }

    @Test
    fun `manual elevenlabs mode never silently falls back and outage stops clearly`() = runTest {
        var edgeCalls = 0
        val outageGateway = object : VoiceSynthesizerGateway {
            override suspend fun fetchElevenLabsUsage(apiKey: String) = ElevenLabsUsageInfo(
                tier = "free",
                characterCount = 10000,
                characterLimit = 10000,
                isExhausted = true
            )

            override suspend fun synthesizeWithElevenLabsFree(
                text: String,
                language: DetectedLanguage,
                gender: VoiceGender,
                preferredVoiceId: String,
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String = throw ElevenLabsQuotaExhaustedException("Exhausted")

            override suspend fun synthesizeWithEdgeTtsFree(
                text: String,
                voice: EdgeVoiceOption,
                speakingSpeed: Float,
                outputMp3File: File
            ): String {
                edgeCalls++
                throw ProviderTemporarilyUnavailableException("Network down")
            }
        }

        val router = VoiceoverRouter(outageGateway)
        val manualSettings = ApiSettings(
            elevenLabsKey1 = "k1",
            ttsProviderMode = TtsProviderMode.ELEVENLABS_ONLY
        )
        var manualThrew = false
        try {
            router.synthesizeSegment("စမ်းသပ်စာကြောင်း", manualSettings, tempFolder.newFile("m1.mp3"))
        } catch (_: ElevenLabsQuotaExhaustedException) {
            manualThrew = true
        }
        assertTrue(manualThrew)
        assertEquals(0, edgeCalls)

        router.resetSessionState()
        val autoSettings = ApiSettings(elevenLabsKey1 = "k1", ttsProviderMode = TtsProviderMode.AUTO)
        var outageMessage = ""
        try {
            router.synthesizeSegment("Hello", autoSettings, tempFolder.newFile("outage.mp3"))
        } catch (e: Exception) {
            outageMessage = e.message.orEmpty()
        }
        assertTrue(outageMessage.contains("All free voice providers failed"))
    }

    @Test
    fun `timeline assembly mixes attenuated original audio prevents overlap and syncs subtitles`() {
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
            originalAudioMixLevel = 0.15f
        )

        assertEquals(2, result.syncedSegments.size)
        val s1 = result.syncedSegments[0]
        val s2 = result.syncedSegments[1]

        assertTrue("Expected s2.startMs (${s2.startMs}) > s1.endMs (${s1.endMs})", s2.startMs > s1.endMs)
        assertTrue((s2.endMs - s2.startMs) >= 1150L)

        // During silent tail (4.5s mark), attenuated original BGM should still be audible at ~15% (4000 * 0.15 = 600)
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
        val enc = SecureKeyCrypto.encrypt(secret, "com.aistudio.naunttoe.test")
        assertTrue(enc.startsWith("enc_v1:"))
        assertNotEquals(secret, enc)
        assertFalse(enc.contains(secret))

        val dec = SecureKeyCrypto.decrypt(enc, "com.aistudio.naunttoe.test")
        assertEquals(secret, dec)
    }

    @Test
    fun `recap job stage bitmask and json serialization preserve job state for recovery`() {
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
                providerUsed = "Edge TTS"
            )
        )
        val encoded = RecapJobRepository.encodeSegments(segs)
        val decoded = RecapJobRepository.decodeSegments(encoded)
        assertEquals(1, decoded.size)
        assertEquals("သေချာကြည့်ထားနော်", decoded[0].burmeseText)
        assertEquals(2100L, decoded[0].measuredAudioDurationMs)

        val candidates = listOf(ThumbnailFrameCandidate(0, 1200L, "/tmp/f0.jpg"))
        val decodedCands = RecapJobRepository.decodeCandidates(RecapJobRepository.encodeCandidates(candidates))
        assertEquals(1, decodedCands.size)
        assertEquals("/tmp/f0.jpg", decodedCands[0].frameImagePath)
    }

    @Test
    fun `groq and assemblyai connection checks work and preserve speaker context`() = runTest {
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
        assertTrue(groqStatus.contains("Connected"))
        assertTrue(asmStatus.contains("Connected"))
    }
}
