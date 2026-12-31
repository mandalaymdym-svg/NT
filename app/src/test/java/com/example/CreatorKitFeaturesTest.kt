package com.example

import com.example.audio.SpeakerVoiceMapper
import com.example.audio.VoiceSynthesizerGateway
import com.example.audio.VoiceoverRouter
import com.example.media.EpisodeSplitter
import com.example.model.ApiSettings
import com.example.model.BatchItemStatus
import com.example.model.BatchQueueItem
import com.example.model.EdgeVoicePreset
import com.example.model.EpisodePartResult
import com.example.model.EpisodeSplitMode
import com.example.model.NaraVoicePreset
import com.example.model.TranscriptSegment
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.util.ShareHelper
import com.example.viewmodel.synthesizeSegmentsConcurrently
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

class CreatorKitFeaturesTest {

    @Test
    fun `SpeakerVoiceMapper pairs distinct voices per speaker on both Edge TTS and Nara Mini`() {
        val segments = listOf(
            TranscriptSegment(index = 0, startMs = 0L, endMs = 1_000L, originalText = "hi", speakerLabel = "Speaker A", burmeseText = "ဟယ်လို"),
            TranscriptSegment(index = 1, startMs = 1_200L, endMs = 2_200L, originalText = "hello", speakerLabel = "Speaker B", burmeseText = "မင်္ဂလာပါ"),
            TranscriptSegment(index = 2, startMs = 2_500L, endMs = 3_500L, originalText = "ok", speakerLabel = "speaker a", burmeseText = "ဟုတ်ကဲ့")
        )

        val edgeSettings = ApiSettings(
            voiceEngine = VoiceEngine.EDGE_TTS,
            edgeVoicePreset = EdgeVoicePreset.NILAR,
            multiSpeakerVoiceEnabled = true
        )
        val edgeMap = SpeakerVoiceMapper.buildSpeakerVoiceMap(segments, edgeSettings)
        assertEquals(EdgeVoicePreset.NILAR.voiceId, SpeakerVoiceMapper.voiceIdForSegment(segments[0], edgeMap, edgeSettings))
        assertEquals(EdgeVoicePreset.THIHA.voiceId, SpeakerVoiceMapper.voiceIdForSegment(segments[1], edgeMap, edgeSettings))
        // Case-insensitive match keeps Speaker A consistent
        assertEquals(EdgeVoicePreset.NILAR.voiceId, SpeakerVoiceMapper.voiceIdForSegment(segments[2], edgeMap, edgeSettings))

        val naraSettings = ApiSettings(
            voiceEngine = VoiceEngine.NARA_MINI_V1,
            naraVoicePreset = NaraVoicePreset.SHOON,
            multiSpeakerVoiceEnabled = true
        )
        val naraMap = SpeakerVoiceMapper.buildSpeakerVoiceMap(segments, naraSettings)
        assertEquals(NaraVoicePreset.SHOON.voiceId, SpeakerVoiceMapper.voiceIdForSegment(segments[0], naraMap, naraSettings))
        assertEquals(NaraVoicePreset.KO_BANYAR.voiceId, SpeakerVoiceMapper.voiceIdForSegment(segments[1], naraMap, naraSettings))
    }

    @Test
    fun `multi-speaker synthesis keeps separate voices for identical text spoken by different characters`() = runBlocking {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "multi_speaker_${System.nanoTime()}").apply { mkdirs() }
        try {
            val synthCount = AtomicInteger(0)
            val usedVoices = Collections.synchronizedList(mutableListOf<String>())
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
                    usedVoices.add(voiceIdOverride)
                    outputAudioFile.writeBytes(ByteArray(1024) { if (voiceIdOverride == "shoon") 1 else 2 })
                    return voiceIdOverride
                }
            }

            val segments = listOf(
                TranscriptSegment(index = 0, startMs = 0L, endMs = 1_000L, originalText = "yes", speakerLabel = "Speaker 1", burmeseText = "ဟုတ်ကဲ့"),
                TranscriptSegment(index = 1, startMs = 1_200L, endMs = 2_200L, originalText = "yes", speakerLabel = "Speaker 2", burmeseText = "ဟုတ်ကဲ့"),
                TranscriptSegment(index = 2, startMs = 2_400L, endMs = 3_400L, originalText = "yes", speakerLabel = "Speaker 1", burmeseText = "ဟုတ်ကဲ့")
            )

            val settings = ApiSettings(
                voiceEngine = VoiceEngine.NARA_MINI_V1,
                naraVoicePreset = NaraVoicePreset.SHOON,
                multiSpeakerVoiceEnabled = true
            )

            val results = synthesizeSegmentsConcurrently(
                segments = segments,
                totalDurationMs = 5_000L,
                workDir = tempDir,
                voiceoverRouter = VoiceoverRouter(fakeGateway),
                settings = settings,
                huggingFaceToken = "",
                baseUrlOverride = "",
                maxConcurrency = 3,
                measureDurationMs = { 900L },
                condenseSegment = { _, _ -> null }
            )

            // Speaker 1 line 0 and line 2 share cache; Speaker 2 line 1 synthesizes separately with ko-banyar!
            assertEquals(2, synthCount.get())
            assertTrue(usedVoices.containsAll(listOf("shoon", "ko-banyar")))
            assertEquals("shoon", results[0].voiceIdUsed)
            assertEquals("ko-banyar", results[1].voiceIdUsed)
            assertEquals("shoon", results[2].voiceIdUsed)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `EpisodeSplitter plans clean 60s and 90s windows and merges tiny trailing tails`() {
        assertTrue(EpisodeSplitter.planEpisodeWindows(120_000L, EpisodeSplitMode.OFF).isEmpty())

        // 180s -> 3 exact 60s episodes
        val exact3 = EpisodeSplitter.planEpisodeWindows(180_000L, EpisodeSplitMode.SEC_60)
        assertEquals(3, exact3.size)
        assertEquals(listOf(1, 2, 3), exact3.map { it.partNumber })
        assertEquals(listOf(3, 3, 3), exact3.map { it.totalParts })
        assertEquals(0L, exact3[0].startMs)
        assertEquals(60_000L, exact3[0].endMs)
        assertEquals(180_000L, exact3[2].endMs)

        // 124s -> tiny 4s tail merges cleanly into Part 2 (2 parts total)
        val merged = EpisodeSplitter.planEpisodeWindows(124_000L, EpisodeSplitMode.SEC_60)
        assertEquals(2, merged.size)
        assertEquals(124_000L, merged[1].endMs)

        // 200s with 90s mode -> 3 parts (90s, 90s, 20s)
        val parts90 = EpisodeSplitter.planEpisodeWindows(200_000L, EpisodeSplitMode.SEC_90)
        assertEquals(3, parts90.size)

        // Series captions distinguish middle vs final part
        val cap1 = EpisodeSplitter.buildPartCaption("ဇာတ်လမ်းကောင်း", 1, 3)
        val cap3 = EpisodeSplitter.buildPartCaption("ဇာတ်လမ်းကောင်း", 3, 3)
        assertTrue(cap1.contains("Part 1/3") && cap1.contains("Follow"))
        assertTrue(cap3.contains("Part 3/3") && cap3.contains("နောက်ဆုံးပိုင်း"))
    }

    @Test
    fun `ShareHelper constants and CreatorKit models behave as expected`() {
        assertEquals("com.google.android.youtube", ShareHelper.PKG_YOUTUBE)
        assertEquals("com.instagram.android", ShareHelper.PKG_INSTAGRAM)
        assertEquals("com.zhiliaoapp.musically", ShareHelper.PKG_TIKTOK_GLOBAL)

        val part = EpisodePartResult(
            partNumber = 1,
            totalParts = 2,
            startMs = 0L,
            endMs = 60_000L,
            videoPath = "/tmp/p1.mp4"
        )
        assertEquals(60_000L, part.durationMs)

        val queued = BatchQueueItem(id = "q1", videoUri = "content://v/1", displayName = "clip.mp4")
        assertEquals(BatchItemStatus.QUEUED, queued.status)
    }
}
