package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.audio.EdgeTtsClient
import com.example.audio.VoiceProviderUnavailableException
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.data.SettingsRepository
import com.example.model.ApiSettings
import com.example.model.EDGE_TTS_MODEL_ID
import com.example.model.EdgeVoicePreset
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EdgeTtsAndRoutingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `voice engine enum only exposes Nara Mini and Edge TTS with alternateEngine helper`() {
        assertEquals(
            listOf(VoiceEngine.NARA_MINI_V1, VoiceEngine.EDGE_TTS),
            VoiceEngine.entries
        )
        assertEquals(VoiceEngine.EDGE_TTS, VoiceEngine.NARA_MINI_V1.alternateEngine())
        assertEquals(VoiceEngine.NARA_MINI_V1, VoiceEngine.EDGE_TTS.alternateEngine())
        // Legacy saved value falls back cleanly to Nara Mini v1
        assertEquals(VoiceEngine.NARA_MINI_V1, VoiceEngine.fromName("F5_VOICE_CLONE"))
    }

    @Test
    fun `edge generateSecMsGec v2 matches official golden vectors and 300s bucket`() {
        val g1 = EdgeTtsClient.generateSecMsGec(1_700_000_000L)
        val g2 = EdgeTtsClient.generateSecMsGec(1_700_000_050L)
        val g3 = EdgeTtsClient.generateSecMsGec(1_700_000_150L)
        val g4 = EdgeTtsClient.generateSecMsGec(1_766_756_000L)

        assertEquals(
            "2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2",
            g1
        )
        assertEquals(
            "180242276FA39F8E-4D96D69AB8AF1B0B3DC341087B74324DD5E4BEB0F001539E91F9319BD298EBB6",
            g4
        )
        assertEquals("2-143.0.3650.75", EdgeTtsClient.SEC_MS_GEC_VERSION)
        assertTrue(g1.matches(Regex("^[0-9A-F]{16}-[0-9A-F]{64}$")))
        assertEquals(g1, g2)
        assertNotEquals(g1, g3)
    }

    @Test
    fun `edge buildSsml escapes xml entities and maps speaking speed`() {
        assertEquals("+15%", EdgeTtsClient.speedToProsodyRate(1.15f))
        assertEquals("-10%", EdgeTtsClient.speedToProsodyRate(0.90f))
        assertEquals("+0%", EdgeTtsClient.speedToProsodyRate(1.00f))

        val ssml = EdgeTtsClient.buildSsml(
            text = "မင်္ဂလာပါ <Test> & \"Quote\" 'Hi'",
            voiceId = EdgeVoicePreset.THIHA.voiceId,
            speakingSpeed = 1.20f
        )
        assertTrue(ssml.contains("xml:lang='my-MM'"))
        assertTrue(ssml.contains("name='my-MM-ThihaNeural'"))
        assertTrue(ssml.contains("rate='+20%'"))
        assertTrue(ssml.contains("&lt;Test&gt; &amp; &quot;Quote&quot; &apos;Hi&apos;"))
    }

    @Test
    fun `edge extractAudioPayloadFromBinaryFrame reads header length and checks Path audio`() {
        val audioHeader = "X-RequestId:abc\r\nContent-Type:audio/mpeg\r\nPath:audio\r\n\r\n".toByteArray(Charsets.UTF_8)
        val payload = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x01, 0x02, 0x03)
        val frame = ByteArray(2 + audioHeader.size + payload.size)
        frame[0] = ((audioHeader.size ushr 8) and 0xFF).toByte()
        frame[1] = (audioHeader.size and 0xFF).toByte()
        System.arraycopy(audioHeader, 0, frame, 2, audioHeader.size)
        System.arraycopy(payload, 0, frame, 2 + audioHeader.size, payload.size)

        val extracted = EdgeTtsClient.extractAudioPayloadFromBinaryFrame(frame)
        assertNotNull(extracted)
        assertArrayEquals(payload, extracted)

        val nonAudioHeader = "Path:audio.metadata\r\n\r\n".toByteArray(Charsets.UTF_8)
        val metaFrame = ByteArray(2 + nonAudioHeader.size + 4)
        metaFrame[0] = ((nonAudioHeader.size ushr 8) and 0xFF).toByte()
        metaFrame[1] = (nonAudioHeader.size and 0xFF).toByte()
        System.arraycopy(nonAudioHeader, 0, metaFrame, 2, nonAudioHeader.size)
        assertNull(EdgeTtsClient.extractAudioPayloadFromBinaryFrame(metaFrame))
    }

    @Test
    fun `router strictly runs selected engine without silent auto failover`() = runBlocking {
        val calls = mutableListOf<String>()
        val outFile = tempFolder.newFile("out.wav")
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
                calls.add("nara")
                return voiceIdOverride
            }

            override suspend fun synthesizeWithEdgeTts(
                text: String,
                preset: EdgeVoicePreset,
                speakingSpeed: Float,
                outputAudioFile: File
            ): String {
                calls.add("edge")
                throw VoiceProviderUnavailableException("Edge unavailable")
            }
        }

        val edgeSelected = ApiSettings(
            voiceEngine = VoiceEngine.EDGE_TTS,
            edgeVoicePreset = EdgeVoicePreset.THIHA
        )
        try {
            VoiceoverRouter(gateway).synthesizeSegment(
                text = "မင်္ဂလာပါ",
                settings = edgeSelected,
                outputAudioFile = outFile
            )
            fail("Expected selected Edge TTS failure without silent failover to Nara")
        } catch (e: VoiceProviderUnavailableException) {
            assertEquals("Edge unavailable", e.message)
        }
        assertEquals(listOf("edge"), calls)

        // Switching engine manually (simulating Retry) now runs Nara Mini v1 cleanly.
        val naraRetry = edgeSelected.copy(voiceEngine = edgeSelected.voiceEngine.alternateEngine())
        val okOutcome = VoiceoverRouter(gateway).synthesizeSegment(
            text = "မင်္ဂလာပါ",
            settings = naraRetry,
            outputAudioFile = outFile
        )
        assertEquals(listOf("edge", "nara"), calls)
        assertEquals("Nara Mini v1 ($NARA_MINI_MODEL_ID)", okOutcome.providerUsed)

        // Edge success reports Microsoft Edge TTS cleanly.
        val edgeOkGateway = object : VoiceSynthesizerGateway {
            override suspend fun synthesizeWithNaraMiniV1(
                text: String,
                gender: VoiceGender,
                speakingSpeed: Float,
                huggingFaceToken: String,
                baseUrlOverride: String,
                outputAudioFile: File,
                voiceIdOverride: String
            ): String = error("Should not call Nara")

            override suspend fun synthesizeWithEdgeTts(
                text: String,
                preset: EdgeVoicePreset,
                speakingSpeed: Float,
                outputAudioFile: File
            ): String = preset.voiceId
        }
        val edgeOutcome = VoiceoverRouter(edgeOkGateway).synthesizeSegment(
            text = "မင်္ဂလာပါ",
            settings = edgeSelected,
            outputAudioFile = outFile
        )
        assertEquals("Microsoft Edge TTS ($EDGE_TTS_MODEL_ID)", edgeOutcome.providerUsed)
        assertEquals(EdgeVoicePreset.THIHA.voiceId, edgeOutcome.voiceIdUsed)
    }

    @Test
    fun `settings repository persists selected engine and edge preset cleanly`() = runBlocking {
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = SettingsRepository(context, userId = "test_tts_${System.nanoTime()}")
        repo.saveVoiceEngine(VoiceEngine.EDGE_TTS)
        repo.saveEdgeVoicePreset(EdgeVoicePreset.THIHA)

        val loaded = repo.apiSettingsFlow.first()
        assertEquals(VoiceEngine.EDGE_TTS, loaded.voiceEngine)
        assertEquals(EdgeVoicePreset.THIHA, loaded.edgeVoicePreset)

        repo.saveVoiceEngine(VoiceEngine.NARA_MINI_V1)
        assertEquals(VoiceEngine.NARA_MINI_V1, repo.apiSettingsFlow.first().voiceEngine)
    }
}
