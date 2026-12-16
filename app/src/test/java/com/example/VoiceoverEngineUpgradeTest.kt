package com.example

import com.example.audio.ElevenLabsQuotaExhaustedException
import com.example.audio.InvalidVoiceInputException
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.ProviderTemporarilyUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.media.VideoProcessor
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.EdgeVoiceOption
import com.example.model.ElevenLabsUsageInfo
import com.example.model.EnglishAccent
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
import okhttp3.WebSocketListener
import okio.Buffer
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // -------------------------------------------------------------------------
    // 1. Test ElevenLabs API Connection & Free Plan Usage Tracking
    // -------------------------------------------------------------------------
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

    // -------------------------------------------------------------------------
    // 2. Generate English & Myanmar Voices using ElevenLabs Free
    // -------------------------------------------------------------------------
    @Test
    fun `elevenlabs generates native english and burmese Su voice without invalid language_code`() = runTest {
        val ttsRequests = mutableListOf<Pair<String, String>>()
        val fakeAudioBytes = "ID3-MOCK-MP3-PAYLOAD".toByteArray()

        val client = OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    url.contains("/v1/voices") -> {
                        val voicesJson = """
                            {
                              "voices": [
                                {"voice_id": "EXAVITQu4vr4xnSDxMaL", "name": "Sarah", "labels": {"language": "en", "gender": "female"}},
                                {"voice_id": "su_voice_id_123", "name": "Su", "labels": {"language": "my", "gender": "female"}}
                              ]
                            }
                        """.trimIndent()
                        Response.Builder()
                            .request(req)
                            .protocol(Protocol.HTTP_1_1)
                            .code(200)
                            .message("OK")
                            .body(voicesJson.toResponseBody("application/json".toMediaType()))
                            .build()
                    }
                    url.contains("/v1/text-to-speech/") -> {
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
                    }
                    else -> error("Unexpected URL: $url")
                }
            })
            .build()

        val apiClient = RecapApiClient(client = client)
        val engOut = tempFolder.newFile("el_english.mp3")
        val engVoiceUsed = apiClient.synthesizeWithElevenLabsFree(
            text = "One single choice changed his life forever.",
            language = DetectedLanguage.AMERICAN_ENGLISH,
            gender = VoiceGender.FEMALE,
            speakingSpeed = 1.0f,
            apiKey = "el-free-key",
            outputMp3File = engOut
        )

        assertEquals("EXAVITQu4vr4xnSDxMaL", engVoiceUsed)
        assertTrue(engOut.length() > 0L)
        assertTrue(ttsRequests[0].second.contains("eleven_flash_v2_5"))

        val mmOut = tempFolder.newFile("el_myanmar.mp3")
        val mmVoiceUsed = apiClient.synthesizeWithElevenLabsFree(
            text = "အဲ့ဒီညက သူဘာမှမပြောဘဲ ထွက်သွားခဲ့တယ်။",
            language = DetectedLanguage.MYANMAR,
            gender = VoiceGender.FEMALE,
            speakingSpeed = 1.0f,
            apiKey = "el-free-key",
            outputMp3File = mmOut
        )

        assertEquals("su_voice_id_123", mmVoiceUsed)
        assertTrue(mmOut.length() > 0L)
        assertTrue(ttsRequests[1].second.contains("eleven_v3"))
        assertFalse(ttsRequests[1].second.contains("language_code"))
    }

    // -------------------------------------------------------------------------
    // 3 & 4. Test Edge TTS Free English (5 voices) & Myanmar (2 voices)
    // -------------------------------------------------------------------------
    @Test
    fun `edge tts generates all required english and myanmar voices with canonical ssml`() = runTest {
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

        val requiredVoices = EdgeVoiceCatalog.englishVoices + EdgeVoiceCatalog.myanmarVoices
        assertEquals(7, requiredVoices.size)

        requiredVoices.forEachIndexed { idx, voice ->
            val outFile = tempFolder.newFile("edge_$idx.mp3")
            val text = if (voice.language == DetectedLanguage.MYANMAR) {
                "သူတို့နှစ်ယောက် မြို့ထဲကို ပြန်ရောက်လာကြတယ်။"
            } else {
                "Meanwhile in the city, nobody expected what happened next."
            }
            val voiceId = apiClient.synthesizeWithEdgeTtsFree(
                text = text,
                voice = voice,
                speakingSpeed = 1.05f,
                outputMp3File = outFile
            )
            assertEquals(voice.id, voiceId)
            assertTrue(outFile.readBytes().contentEquals(fakeAudioPayload))
            assertTrue(capturedHeaders[idx].contains("muid="))
            val shortName = voice.id.removePrefix("${voice.locale}-")
            assertTrue(
                capturedSsml[idx].contains(
                    "Microsoft Server Speech Text to Speech Voice (${voice.locale}, $shortName)"
                )
            )
            assertTrue(capturedSsml[idx].contains("rate='+5%'"))
        }
    }

    // -------------------------------------------------------------------------
    // 5 & 6. Simulated ElevenLabs Quota Exhaustion, Auto Fallback & Strict Modes
    // -------------------------------------------------------------------------
    @Test
    fun `auto mode falls back once to edge tts when quota exhausted without retrying endlessly`() = runTest {
        var elSynthCalls = 0
        var edgeSynthCalls = 0

        val fakeGateway = object : VoiceSynthesizerGateway {
            override suspend fun fetchElevenLabsUsage(apiKey: String) = ElevenLabsUsageInfo(
                tier = "free",
                characterCount = 9995,
                characterLimit = 10000,
                isExhausted = false
            )

            override suspend fun synthesizeWithElevenLabsFree(
                text: String,
                language: DetectedLanguage,
                gender: VoiceGender,
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String {
                elSynthCalls++
                throw ElevenLabsQuotaExhaustedException("quota_exceeded")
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
            ttsProviderMode = TtsProviderMode.AUTO,
            edgeTtsUniversalEnabled = true
        )

        // Segment 1: pre-check passes (5 chars left vs >5 chars needed -> precheck catches immediately!)
        val f1 = tempFolder.newFile("seg1.mp3")
        val f2 = tempFolder.newFile("seg2.mp3")
        val o1 = router.synthesizeSegment("This sentence exceeds 5 remaining chars.", settings, f1)
        val o2 = router.synthesizeSegment("Second sentence should skip exhausted key.", settings, f2)

        assertTrue(o1.fallbackTriggered)
        assertTrue(o2.fallbackTriggered)
        assertEquals("Edge TTS (Free Fallback)", o1.providerUsed)
        assertEquals("en-US-AriaNeural", o1.voiceIdUsed)
        // Because remainingCharacters (5) < length, 0 paid/overage requests sent to ElevenLabs!
        assertEquals(0, elSynthCalls)
        assertEquals(2, edgeSynthCalls)
    }

    @Test
    fun `auto mode triggers edge tts fallback on 429 exhaustion once and manual elevenlabs never switches`() = runTest {
        var elCalls = 0
        var edgeCalls = 0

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
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String {
                elCalls++
                throw ElevenLabsQuotaExhaustedException("HTTP 429 quota_exceeded")
            }

            override suspend fun synthesizeWithEdgeTtsFree(
                text: String,
                voice: EdgeVoiceOption,
                speakingSpeed: Float,
                outputMp3File: File
            ): String {
                edgeCalls++
                outputMp3File.writeBytes(byteArrayOf(7, 8, 9))
                return voice.id
            }
        }

        val router = VoiceoverRouter(fakeGateway)
        val autoSettings = ApiSettings(
            elevenLabsKey1 = "k1",
            ttsProviderMode = TtsProviderMode.AUTO,
            voiceGender = VoiceGender.MALE,
            englishAccent = EnglishAccent.BRITISH,
            selectedEnglishVoiceId = "en-GB-RyanNeural"
        )

        val out1 = router.synthesizeSegment("Wait until tomorrow.", autoSettings, tempFolder.newFile("s1.mp3"))
        val out2 = router.synthesizeSegment("He walked away quietly.", autoSettings, tempFolder.newFile("s2.mp3"))

        assertEquals(1, elCalls) // Tried once, marked exhausted, never retried endlessly!
        assertEquals(2, edgeCalls)
        assertEquals("en-GB-RyanNeural", out1.voiceIdUsed)
        assertEquals("Edge TTS (Free Fallback)", out2.providerUsed)

        // Manual ElevenLabs mode MUST throw quota exhaustion without silently switching
        router.resetSessionState()
        val manualSettings = autoSettings.copy(ttsProviderMode = TtsProviderMode.ELEVENLABS_ONLY)
        var manualThrewQuota = false
        try {
            router.synthesizeSegment("Manual test", manualSettings, tempFolder.newFile("s3.mp3"))
        } catch (_: ElevenLabsQuotaExhaustedException) {
            manualThrewQuota = true
        }
        assertTrue(manualThrewQuota)
        assertEquals(2, edgeCalls) // Still 2 — NO silent fallback!
    }

    @Test
    fun `invalid input never switches provider and all-provider outage stops with zero-cost error`() = runTest {
        var edgeCalls = 0
        val fakeGateway = object : VoiceSynthesizerGateway {
            override suspend fun fetchElevenLabsUsage(apiKey: String) = ElevenLabsUsageInfo(
                tier = "free",
                characterCount = 0,
                characterLimit = 10000
            )

            override suspend fun synthesizeWithElevenLabsFree(
                text: String,
                language: DetectedLanguage,
                gender: VoiceGender,
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String {
                throw InvalidVoiceInputException("Unsupported text or language")
            }

            override suspend fun synthesizeWithEdgeTtsFree(
                text: String,
                voice: EdgeVoiceOption,
                speakingSpeed: Float,
                outputMp3File: File
            ): String {
                edgeCalls++
                return voice.id
            }
        }

        val router = VoiceoverRouter(fakeGateway)
        val settings = ApiSettings(elevenLabsKey1 = "k1", ttsProviderMode = TtsProviderMode.AUTO)

        var invalidCaught = false
        try {
            router.synthesizeSegment("Valid text that API flagged invalid", settings, tempFolder.newFile("inv.mp3"))
        } catch (_: InvalidVoiceInputException) {
            invalidCaught = true
        }
        assertTrue(invalidCaught)
        assertEquals(0, edgeCalls)

        // Now test both providers unavailable -> stops cleanly with clear error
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
                speakingSpeed: Float,
                apiKey: String,
                outputMp3File: File
            ): String = throw ElevenLabsQuotaExhaustedException("Exhausted")

            override suspend fun synthesizeWithEdgeTtsFree(
                text: String,
                voice: EdgeVoiceOption,
                speakingSpeed: Float,
                outputMp3File: File
            ): String = throw ProviderTemporarilyUnavailableException("Network down")
        }

        val outageRouter = VoiceoverRouter(outageGateway)
        var outageMessage = ""
        try {
            outageRouter.synthesizeSegment("Hello", settings, tempFolder.newFile("outage.mp3"))
        } catch (e: Exception) {
            outageMessage = e.message.orEmpty()
        }
        assertTrue(outageMessage.contains("All free voice providers failed"))
    }

    // -------------------------------------------------------------------------
    // 7. Mixed-Language Detection, Chronological Splitting & Zero Duplicate Segments
    // -------------------------------------------------------------------------
    @Test
    fun `language detection and mixed-language splitter route segments chronologically without duplicates`() = runTest {
        assertEquals(
            DetectedLanguage.MYANMAR,
            LanguageAndVoiceRouter.detectLanguage("ဒီဇာတ်လမ်းက အရမ်းကောင်းတယ်။")
        )
        assertEquals(
            DetectedLanguage.AMERICAN_ENGLISH,
            LanguageAndVoiceRouter.detectLanguage("My favorite color in the theater.", EnglishAccent.BRITISH)
        )
        assertEquals(
            DetectedLanguage.BRITISH_ENGLISH,
            LanguageAndVoiceRouter.detectLanguage("My favourite colour in the theatre.", EnglishAccent.AMERICAN)
        )

        val input = listOf(
            TranscriptSegment(
                index = 0,
                startMs = 0L,
                endMs = 4000L,
                originalText = "Watch closely. မထင်မှတ်ထားတဲ့ အမှန်တရားပါ။",
                burmeseText = "Watch closely! မထင်မှတ်ထားတဲ့ အမှန်တရားပါ။"
            )
        )
        val split = LanguageAndVoiceRouter.normalizeAndSplitMixedSegments(input, EnglishAccent.AMERICAN)
        assertEquals(2, split.size)
        assertEquals("Watch closely!", split[0].burmeseText)
        assertEquals(DetectedLanguage.AMERICAN_ENGLISH, split[0].detectedLanguage)
        assertEquals("မထင်မှတ်ထားတဲ့ အမှန်တရားပါ။", split[1].burmeseText)
        assertEquals(DetectedLanguage.MYANMAR, split[1].detectedLanguage)
        assertTrue(split[0].endMs <= split[1].startMs)

        // Verify zero duplicate synthesis calls across router for mixed segments
        val synthesizedTexts = mutableListOf<String>()
        val gateway = object : VoiceSynthesizerGateway {
            override suspend fun fetchElevenLabsUsage(apiKey: String) = ElevenLabsUsageInfo(
                tier = "free", characterCount = 0, characterLimit = 10000
            )
            override suspend fun synthesizeWithElevenLabsFree(
                text: String, language: DetectedLanguage, gender: VoiceGender,
                speakingSpeed: Float, apiKey: String, outputMp3File: File
            ): String {
                synthesizedTexts.add("${language.localeTag}:$text")
                outputMp3File.writeBytes(byteArrayOf(1, 2))
                return "el_voice"
            }
            override suspend fun synthesizeWithEdgeTtsFree(
                text: String, voice: EdgeVoiceOption, speakingSpeed: Float, outputMp3File: File
            ): String {
                synthesizedTexts.add("${voice.id}:$text")
                outputMp3File.writeBytes(byteArrayOf(1, 2))
                return voice.id
            }
        }
        val router = VoiceoverRouter(gateway)
        val cfg = ApiSettings(elevenLabsKey1 = "k1", ttsProviderMode = TtsProviderMode.AUTO)
        split.forEachIndexed { idx, seg ->
            router.synthesizeSegment(
                text = seg.burmeseText,
                settings = cfg,
                outputMp3File = tempFolder.newFile("mix_$idx.mp3"),
                explicitLanguage = seg.detectedLanguage
            )
        }
        assertEquals(2, synthesizedTexts.size)
        assertEquals(synthesizedTexts.distinct().size, synthesizedTexts.size)
    }

    // -------------------------------------------------------------------------
    // 8. Audio Quality, Consistent Volume & Subtitle Synchronization Verification
    // -------------------------------------------------------------------------
    @Test
    fun `timeline assembly prevents overlapping audio, normalizes loudness, and syncs subtitle timestamps`() {
        val sampleRate = 44100
        // Clip 1: 1.5s loud sine tone starting at 0ms
        val clip1 = ShortArray((sampleRate * 1.5).toInt()) { i ->
            (18000.0 * sin(2.0 * Math.PI * 440.0 * i / sampleRate)).roundToInt().toShort()
        }
        // Clip 2: 1.2s quiet sine tone originally scheduled at 1000ms (which would overlap clip 1!)
        val clip2 = ShortArray((sampleRate * 1.2).toInt()) { i ->
            (1800.0 * sin(2.0 * Math.PI * 520.0 * i / sampleRate)).roundToInt().toShort()
        }

        val seg1 = TranscriptSegment(0, startMs = 0L, endMs = 1500L, originalText = "Line 1", burmeseText = "Line 1")
        val seg2 = TranscriptSegment(1, startMs = 1000L, endMs = 2200L, originalText = "Line 2", burmeseText = "Line 2")

        val result = VideoProcessor.assembleTimelineFromDecodedClips(
            durationMs = 5000L,
            clips = listOf(seg1 to clip1, seg2 to clip2),
            sampleRate = sampleRate
        )

        assertEquals(2, result.syncedSegments.size)
        val s1 = result.syncedSegments[0]
        val s2 = result.syncedSegments[1]

        // Overlap prevented: clip 2 pushed cleanly after clip 1 + 80ms pause
        assertTrue("Expected s2.startMs (${s2.startMs}) > s1.endMs (${s1.endMs})", s2.startMs > s1.endMs)
        assertTrue(s2.startMs >= 1575L)
        assertTrue("Natural duration preserved without squashing clip 2", (s2.endMs - s2.startMs) >= 1150L)

        // Check loudness consistency between normalized loud clip 1 and quiet clip 2
        val norm1 = VideoProcessor.normalizeLoudness(clip1)
        val norm2 = VideoProcessor.normalizeLoudness(clip2)
        val rms1 = kotlin.math.sqrt(norm1.map { it.toDouble() * it }.average())
        val rms2 = kotlin.math.sqrt(norm2.map { it.toDouble() * it }.average())
        assertTrue("Loudness difference should be tight (<15%), was rms1=$rms1 rms2=$rms2", abs(rms1 - rms2) / rms1 < 0.15)
    }
}
