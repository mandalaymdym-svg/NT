package com.example

import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.model.ApiSettings
import com.example.model.TranscriptSegment
import com.example.model.VoiceGender
import com.example.viewmodel.shouldRetryCondensedSynthesis
import com.example.viewmodel.synthesizeSegmentsConcurrently
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class PipelineSpeedupTest {

    @Test
    fun `shouldRetryCondensedSynthesis skips short lines and auto-sync-fitting overflows`() {
        // Too short to condense regardless of overflow
        assertFalse(shouldRetryCondensedSynthesis(measuredMs = 3_000L, maxAllowedWindowMs = 1_000L, textLength = 8))

        // maxAllowedWindowMs = 1500ms -> 1.28x = 1920ms + 180ms = 2100ms cap
        assertFalse(shouldRetryCondensedSynthesis(measuredMs = 2_000L, maxAllowedWindowMs = 1_500L, textLength = 25))
        assertFalse(shouldRetryCondensedSynthesis(measuredMs = 2_100L, maxAllowedWindowMs = 1_500L, textLength = 25))

        // Severe overflow beyond 1.28x auto-sync + 180ms triggers Phase 2 condense
        assertTrue(shouldRetryCondensedSynthesis(measuredMs = 2_101L, maxAllowedWindowMs = 1_500L, textLength = 25))
        assertTrue(shouldRetryCondensedSynthesis(measuredMs = 2_800L, maxAllowedWindowMs = 1_500L, textLength = 25))

        // Respects minimum 450ms floor: 450 * 1.28 = 576 + 180 = 756ms
        assertFalse(shouldRetryCondensedSynthesis(measuredMs = 750L, maxAllowedWindowMs = 200L, textLength = 15))
        assertTrue(shouldRetryCondensedSynthesis(measuredMs = 900L, maxAllowedWindowMs = 200L, textLength = 15))
    }

    @Test
    fun `two-phase synthesis completes all phase 1 TTS calls before phase 2 condense runs`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pipeline_speedup_${System.nanoTime()}").apply { mkdirs() }
        try {
            val events = Collections.synchronizedList(mutableListOf<String>())
            val completedCounts = Collections.synchronizedList(mutableListOf<Int>())
            val synthCount = AtomicInteger(0)
            val condenseCount = AtomicInteger(0)

            val fakeGateway = object : VoiceSynthesizerGateway {
                override suspend fun synthesizeWithNaraMiniV1(
                    text: String,
                    gender: VoiceGender,
                    speakingSpeed: Float,
                    huggingFaceToken: String,
                    baseUrlOverride: String,
                    outputAudioFile: File,
                    voiceIdOverride: String
                ): String {
                    val callNum = synthCount.incrementAndGet()
                    val isRetry = text == "အတိုချုံး"
                    events.add(if (isRetry) "retry_synth:$callNum" else "phase1_synth:${outputAudioFile.name}")
                    delay(15L)
                    outputAudioFile.writeBytes(ByteArray(768) { if (isRetry) 2 else 1 })
                    return "shoon"
                }
            }

            val segments = listOf(
                TranscriptSegment(
                    index = 0,
                    startMs = 0L,
                    endMs = 1_500L,
                    originalText = "line 0 long",
                    burmeseText = "ဒီစာကြောင်းက အရမ်းရှည်လွန်းလို့ အတိုချုံးပြန်ထုတ်ရမယ်"
                ),
                TranscriptSegment(
                    index = 1,
                    startMs = 2_000L,
                    endMs = 3_500L,
                    originalText = "line 1 normal",
                    burmeseText = "ပုံမှန်စာကြောင်း တစ်ခုဖြစ်ပါတယ်"
                ),
                TranscriptSegment(
                    index = 2,
                    startMs = 4_000L,
                    endMs = 5_500L,
                    originalText = "line 2 moderate",
                    burmeseText = "နည်းနည်းပိုရှည်တဲ့ စာကြောင်းဖြစ်ပါတယ်"
                ),
                TranscriptSegment(
                    index = 3,
                    startMs = 6_000L,
                    endMs = 7_500L,
                    originalText = "line 3 normal",
                    burmeseText = "နောက်ဆုံးစာကြောင်း ဖြစ်ပါတယ်"
                )
            )

            val results = synthesizeSegmentsConcurrently(
                segments = segments,
                totalDurationMs = 9_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 4,
                measureDurationMs = { path ->
                    val file = File(path)
                    val isRetryBytes = file.readBytes().firstOrNull() == 2.toByte()
                    when (file.name) {
                        "nara_vo_0.wav" -> if (isRetryBytes) 1_400L else 3_200L // severe overflow -> retry improves
                        "nara_vo_2.wav" -> 1_950L // fits within 1.28x auto-sync + 180ms -> no retry
                        else -> 1_200L
                    }
                },
                condenseSegment = { seg, _ ->
                    condenseCount.incrementAndGet()
                    events.add("condense:${seg.index}")
                    "အတိုချုံး"
                },
                onSegmentDone = { completed, total, _ ->
                    assertEquals(4, total)
                    completedCounts.add(completed)
                }
            )

            assertEquals(listOf(0, 1, 2, 3), results.map { it.index })
            assertEquals(1, condenseCount.get())
            assertEquals(5, synthCount.get())
            assertEquals(listOf(1, 2, 3, 4), completedCounts.sorted())

            // Verify all 4 Phase 1 syntheses finished before condense started
            val firstCondenseIdx = events.indexOfFirst { it.startsWith("condense:") }
            val lastPhase1Idx = events.indexOfLast { it.startsWith("phase1_synth:") }
            assertTrue("Expected phase 1 to complete before condense. Events: $events", lastPhase1Idx < firstCondenseIdx)

            // Verify segment 0 adopted the shorter condensed take
            assertEquals("အတိုချုံး", results[0].burmeseText)
            assertEquals(1_400L, results[0].measuredAudioDurationMs)
            assertFalse(results[0].hasTimingConflict)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `phase 2 restores original audio when condensed retry is longer`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pipeline_restore_${System.nanoTime()}").apply { mkdirs() }
        try {
            val originalBytes = ByteArray(768) { 7 }
            val worseRetryBytes = ByteArray(768) { 9 }

            val fakeGateway = object : VoiceSynthesizerGateway {
                override suspend fun synthesizeWithNaraMiniV1(
                    text: String,
                    gender: VoiceGender,
                    speakingSpeed: Float,
                    huggingFaceToken: String,
                    baseUrlOverride: String,
                    outputAudioFile: File,
                    voiceIdOverride: String
                ): String {
                    outputAudioFile.writeBytes(if (text == "အတိုမကျ") worseRetryBytes else originalBytes)
                    return "shoon"
                }
            }

            val segments = listOf(
                TranscriptSegment(
                    index = 0,
                    startMs = 0L,
                    endMs = 1_500L,
                    originalText = "long line",
                    burmeseText = "အရမ်းရှည်လွန်းတဲ့ စာကြောင်းတစ်ကြောင်း ဖြစ်ပါတယ်"
                )
            )

            val results = synthesizeSegmentsConcurrently(
                segments = segments,
                totalDurationMs = 4_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 2,
                measureDurationMs = { path ->
                    val marker = File(path).readBytes().firstOrNull()
                    if (marker == 9.toByte()) 3_600L else 3_000L
                },
                condenseSegment = { _, _ -> "အတိုမကျ" }
            )

            assertEquals(1, results.size)
            assertEquals("အရမ်းရှည်လွန်းတဲ့ စာကြောင်းတစ်ကြောင်း ဖြစ်ပါတယ်", results[0].burmeseText)
            assertEquals(3_000L, results[0].measuredAudioDurationMs)
            assertTrue(results[0].hasTimingConflict)
            assertArrayEquals(originalBytes, File(results[0].voiceAudioPath!!).readBytes())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `single-flight deduplication synthesizes repeated lines only once with independent files`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pipeline_dedupe_${System.nanoTime()}").apply { mkdirs() }
        try {
            val synthCount = AtomicInteger(0)
            val fakeGateway = object : VoiceSynthesizerGateway {
                override suspend fun synthesizeWithNaraMiniV1(
                    text: String,
                    gender: VoiceGender,
                    speakingSpeed: Float,
                    huggingFaceToken: String,
                    baseUrlOverride: String,
                    outputAudioFile: File,
                    voiceIdOverride: String
                ): String {
                    synthCount.incrementAndGet()
                    delay(35L)
                    outputAudioFile.writeBytes(ByteArray(1024) { if (text.trim() == "ဟုတ်ကဲ့") 5 else 3 })
                    return "shoon"
                }
            }

            val segments = listOf(
                TranscriptSegment(index = 0, startMs = 0L, endMs = 1_000L, originalText = "yes", burmeseText = "ဟုတ်ကဲ့"),
                TranscriptSegment(index = 1, startMs = 1_200L, endMs = 2_200L, originalText = "yes", burmeseText = "  ဟုတ်ကဲ့  "),
                TranscriptSegment(index = 2, startMs = 2_400L, endMs = 3_400L, originalText = "go", burmeseText = "သွားကြမယ်"),
                TranscriptSegment(index = 3, startMs = 3_600L, endMs = 4_600L, originalText = "yes", burmeseText = "ဟုတ်ကဲ့")
            )

            val results = synthesizeSegmentsConcurrently(
                segments = segments,
                totalDurationMs = 6_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 4,
                measureDurationMs = { 900L },
                condenseSegment = { _, _ -> null }
            )

            assertEquals(2, synthCount.get())
            assertEquals(listOf(0, 1, 2, 3), results.map { it.index })
            val paths = results.mapNotNull { it.voiceAudioPath }.toSet()
            assertEquals(4, paths.size)
            results.forEach { seg ->
                val f = File(seg.voiceAudioPath!!)
                assertTrue(f.exists() && f.length() == 1024L)
            }
            assertEquals(5.toByte(), File(results[0].voiceAudioPath!!).readBytes().first())
            assertEquals(5.toByte(), File(results[1].voiceAudioPath!!).readBytes().first())
            assertEquals(3.toByte(), File(results[2].voiceAudioPath!!).readBytes().first())
            assertEquals(5.toByte(), File(results[3].voiceAudioPath!!).readBytes().first())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `LPT scheduling dispatches longest line first while preserving segment order`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "pipeline_lpt_${System.nanoTime()}").apply { mkdirs() }
        try {
            val launchOrder = Collections.synchronizedList(mutableListOf<Int>())
            val fakeGateway = object : VoiceSynthesizerGateway {
                override suspend fun synthesizeWithNaraMiniV1(
                    text: String,
                    gender: VoiceGender,
                    speakingSpeed: Float,
                    huggingFaceToken: String,
                    baseUrlOverride: String,
                    outputAudioFile: File,
                    voiceIdOverride: String
                ): String {
                    val idx = outputAudioFile.name.removePrefix("nara_vo_").removeSuffix(".wav").toInt()
                    launchOrder.add(idx)
                    delay(20L)
                    outputAudioFile.writeBytes(ByteArray(768) { 1 })
                    return "shoon"
                }
            }

            val segments = listOf(
                TranscriptSegment(index = 0, startMs = 0L, endMs = 1_500L, originalText = "s0", burmeseText = "တို"),
                TranscriptSegment(index = 1, startMs = 2_000L, endMs = 3_500L, originalText = "s1", burmeseText = "အလယ်အလတ် စာကြောင်းလေး"),
                TranscriptSegment(index = 2, startMs = 4_000L, endMs = 5_500L, originalText = "s2", burmeseText = "ဒီစာကြောင်းက အားလုံးထဲမှာ အရှည်ဆုံး စာကြောင်းဖြစ်ပါတယ် နားထောင်ကြည့်ပါ")
            )

            // maxConcurrency = 1 makes dispatch order deterministic
            val results = synthesizeSegmentsConcurrently(
                segments = segments,
                totalDurationMs = 7_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = ApiSettings(),
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 1,
                measureDurationMs = { 1_000L },
                condenseSegment = { _, _ -> null }
            )

            assertEquals(listOf(2, 1, 0), launchOrder)
            assertEquals(listOf(0, 1, 2), results.map { it.index })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `measureWavSpeechDurationMs accurately trims leading and trailing silence at native sample rate`() {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "wav_fast_dur_${System.nanoTime()}").apply { mkdirs() }
        try {
            val sr = 24_000
            val leadSilence = sr / 2          // 500ms
            val speech = sr                   // 1000ms
            val trailSilence = sr / 2         // 500ms
            val samples = ShortArray(leadSilence + speech + trailSilence)
            for (i in leadSilence until (leadSilence + speech)) {
                samples[i] = 10_000
            }
            val wavFile = File(tempDir, "sample_24k.wav")
            com.example.media.VideoProcessor.writeMonoPcmToWav(wavFile, samples, sampleRate = sr)

            val measuredMs = com.example.media.VideoProcessor.measureWavSpeechDurationMs(wavFile)
            // Expect ~1000ms + leading (1/45s ≈ 22ms) + trailing (1/30s ≈ 33ms) ≈ 1055ms
            assertTrue("Expected ~1055ms, got $measuredMs", measuredMs != null && measuredMs in 1_040L..1_070L)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `readGradioSseUntilTerminal stops immediately on complete event without consuming trailing lines`() {
        val ssePayload = """
            event: generating
            data: null

            event: complete
            data: [{"url":"https://ethanaung1-nara-tts.hf.space/gradio_api/file=out.wav"}]

            event: trailing_keepalive
            data: should_not_be_read
        """.trimIndent()

        val client = com.example.network.RecapApiClient()
        val result = client.readGradioSseUntilTerminal(ssePayload.reader().buffered())
        assertTrue(result.contains("event: complete"))
        assertTrue(result.contains("https://ethanaung1-nara-tts.hf.space/gradio_api/file=out.wav"))
        assertFalse("Should stop reading right after complete data line", result.contains("should_not_be_read"))
    }

    @Test
    fun `edge tts client reuses pooled keep-alive websocket across sequential turns`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "edge_pool_${System.nanoTime()}").apply { mkdirs() }
        try {
            val socketCreations = AtomicInteger(0)
            val sentFrames = Collections.synchronizedList(mutableListOf<String>())
            val fakeClient = okhttp3.OkHttpClient.Builder().build()

            val wsClient = object : okhttp3.WebSocket.Factory {
                override fun newWebSocket(
                    request: okhttp3.Request,
                    listener: okhttp3.WebSocketListener
                ): okhttp3.WebSocket {
                    socketCreations.incrementAndGet()
                    val ws = object : okhttp3.WebSocket {
                        override fun request(): okhttp3.Request = request
                        override fun queueSize(): Long = 0L
                        override fun send(text: String): Boolean {
                            sentFrames.add(text)
                            if (text.contains("Path:ssml")) {
                                val header = "X-RequestId:r\r\nContent-Type:audio/mpeg\r\nPath:audio\r\n\r\n".toByteArray(Charsets.UTF_8)
                                val audio = ByteArray(400) { 0x55 }
                                val frame = ByteArray(2 + header.size + audio.size)
                                frame[0] = ((header.size ushr 8) and 0xFF).toByte()
                                frame[1] = (header.size and 0xFF).toByte()
                                System.arraycopy(header, 0, frame, 2, header.size)
                                System.arraycopy(audio, 0, frame, 2 + header.size, audio.size)
                                listener.onMessage(this, okio.ByteString.of(*frame))
                                listener.onMessage(this, "Path:turn.end\r\n\r\n")
                            }
                            return true
                        }
                        override fun send(bytes: okio.ByteString): Boolean = true
                        override fun close(code: Int, reason: String?): Boolean = true
                        override fun cancel() {}
                    }
                    val response = okhttp3.Response.Builder()
                        .request(request)
                        .protocol(okhttp3.Protocol.HTTP_1_1)
                        .code(101)
                        .message("Switching Protocols")
                        .build()
                    listener.onOpen(ws, response)
                    return ws
                }
            }
            val edge = com.example.audio.EdgeTtsClient(fakeClient, wsFactory = wsClient)
            val out1 = File(tempDir, "e1.wav")
            val out2 = File(tempDir, "e2.wav")

            edge.synthesizeToWav("မင်္ဂလာပါ", com.example.model.EdgeVoicePreset.NILAR, 1.0f, out1)
            assertEquals(1, edge.idleSocketCount())
            edge.synthesizeToWav("နေကောင်းလား", com.example.model.EdgeVoicePreset.NILAR, 1.0f, out2)

            assertEquals(1, socketCreations.get())
            assertEquals(1, sentFrames.count { it.contains("Path:speech.config") })
            assertEquals(2, sentFrames.count { it.contains("Path:ssml") })
            assertTrue(out1.exists() && out1.length() >= 400L)
            assertTrue(out2.exists() && out2.length() >= 400L)
            edge.closeIdleConnections()
            assertEquals(0, edge.idleSocketCount())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
