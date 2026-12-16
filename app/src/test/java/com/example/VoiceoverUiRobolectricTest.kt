package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.ElevenLabsUsageInfo
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.ThumbnailFrameCandidate
import com.example.model.ThumbnailOverlayConfig
import com.example.model.TtsProviderMode
import com.example.model.VoiceGender
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.NTRecapTheme
import com.example.viewmodel.StudioUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceoverUiRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `studio home displays sticky preview and exact four customization cards`() {
        var selectedTab: StudioToolTab? = null
        composeTestRule.setContent {
            NTRecapTheme {
                StudioHomeScreen(
                    uiState = StudioUiState(
                        activeToolTab = StudioToolTab.SUBTITLE,
                        overlayConfig = StudioOverlayConfig()
                    ),
                    apiSettings = ApiSettings(),
                    onVideoPicked = {},
                    onLogoPicked = {},
                    onSelectTab = { selectedTab = it },
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateLogo = {},
                    onUpdateWatermark = {},
                    onUpdateOriginalAudioMix = {},
                    onOpenSettings = {},
                    onResumeActiveJob = {},
                    onStartPipeline = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sticky_live_preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_subtitles").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_blur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_logo").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_watermark").performScrollTo().assertIsDisplayed()
        // Sticky preview remains pinned at top even after scrolling the customization deck!
        composeTestRule.onNodeWithTag("sticky_live_preview").assertIsDisplayed()

        composeTestRule.onNodeWithTag("tile_blur").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(StudioToolTab.BLUR, selectedTab)
    }

    @Test
    fun `settings screen renders groq assemblyai elevenlabs edge tts and female voice controls`() {
        var savedSettings: ApiSettings? = null
        var connectionTested = false
        var previewedLang: DetectedLanguage? = null

        val diagnostics = ProviderDiagnosticState(
            groq1Status = "Connected",
            assemblyStatus = "Connected",
            elevenLabs1Status = "7500 / 10000 chars left (free)",
            elevenLabsStatus = "7500 / 10000 chars left (free)",
            edgeTtsStatus = "Connected (my-MM-NilarNeural)",
            elevenLabsConnected = true,
            edgeTtsConnected = true,
            usageInfo = ElevenLabsUsageInfo(
                tier = "free",
                characterCount = 2500,
                characterLimit = 10000,
                statusLabel = "7500 / 10000 chars left (free)"
            )
        )

        composeTestRule.setContent {
            NTRecapTheme {
                SettingsScreen(
                    currentSettings = ApiSettings(elevenLabsKey1 = "test-key"),
                    diagnosticState = diagnostics,
                    onSaveAndChange = { savedSettings = it },
                    onTestConnections = { connectionTested = true },
                    onPreviewVoice = { _, lang -> previewedLang = lang },
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("tts_mode_AUTO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tts_mode_ELEVENLABS_ONLY").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tts_mode_EDGE_TTS_ONLY").assertIsDisplayed()

        composeTestRule.onNodeWithTag("preview_myanmar_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(DetectedLanguage.MYANMAR, previewedLang)

        composeTestRule.onNodeWithTag("elevenlabs_usage_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_connections_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(connectionTested)

        composeTestRule.onNodeWithTag("groq_key_1_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("groq_key_2_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("assembly_key_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("elevenlabs_key_1_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("elevenlabs_key_2_input").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_and_change_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(VoiceGender.FEMALE, savedSettings?.voiceGender)
        assertEquals(TtsProviderMode.AUTO, savedSettings?.ttsProviderMode)
    }

    @Test
    fun `export screen displays verified 1080p stats thumbnail customization and editable tiktok tools`() {
        val state = StudioUiState(
            overallProgress = 1.0f,
            statusHeadline = "Complete • ElevenLabs Free → Edge TTS (Auto Fallback)",
            exportResult = RecapExportResult(
                jobId = "job_1",
                outputVideoPath = "/tmp/nonexistent_preview.mp4",
                durationMs = 15_000L,
                fileSizeBytes = 4_200_000L,
                videoWidth = 1080,
                videoHeight = 1920,
                codecSummary = "H.264 / AAC MP4",
                thumbnailPath = "/tmp/nonexistent_thumb.png",
                thumbnailHeadline = "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း",
                thumbnailConfig = ThumbnailOverlayConfig(headlineText = "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း"),
                candidateFrames = listOf(ThumbnailFrameCandidate(0, 2000L, "/tmp/f0.jpg")),
                selectedFrameIndex = 0,
                tiktokCaption = "ဇာတ်လမ်းအပြည့်အစုံ",
                hashtags = listOf("#recap", "#movie"),
                segments = emptyList(),
                voiceoverProviderSummary = "ElevenLabs Free → Edge TTS (Auto Fallback)"
            )
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProcessExportScreen(
                    uiState = state,
                    onCancel = {},
                    onRetry = {},
                    onDownloadVideo = {},
                    onDownloadThumbnail = {},
                    onCustomizeThumbnail = { _, _ -> },
                    onUpdateTikTokMeta = { _, _ -> },
                    onCopyNotice = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("export_provider_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Voiceover Provider: ElevenLabs Free → Edge TTS (Auto Fallback)")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_video_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("thumbnail_headline_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("thumb_frame_0").assertExists()
        composeTestRule.onNodeWithTag("tiktok_caption_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_all_button").performScrollTo().assertIsDisplayed()
    }
}
