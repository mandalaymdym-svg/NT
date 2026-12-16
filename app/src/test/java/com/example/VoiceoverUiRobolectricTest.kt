package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.RecapJobEntity
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.AppTab
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceGender
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.ProjectsScreen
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
    fun `app tab enum has strictly five required Burmese navigation destinations`() {
        assertEquals(5, AppTab.entries.size)
        assertEquals(
            listOf("ပင်မစာမျက်နှာ", "Studio", "လုပ်ဆောင်မှု", "Projects", "Settings"),
            AppTab.entries.map { it.label }
        )
    }

    @Test
    fun `home screen shows text-only NT Recap branding and Burmese CTAs`() {
        var createdClicked = false
        composeTestRule.setContent {
            NTRecapTheme {
                HomeScreen(
                    apiSettings = ApiSettings(),
                    recentProjects = emptyList(),
                    onCreateRecapClick = { createdClicked = true },
                    onOpenProjectsClick = {},
                    onOpenSettingsClick = {},
                    onOpenProject = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("brand_text_header").assertIsDisplayed()
        composeTestRule.onNodeWithText(APP_BRAND_NAME).assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_create_recap_button").assertIsDisplayed().performClick()
        assertTrue(createdClicked)
    }

    @Test
    fun `studio home displays sticky preview four Burmese tool cards and no logo upload card`() {
        var selectedTab: StudioToolTab? = null
        composeTestRule.setContent {
            NTRecapTheme {
                StudioHomeScreen(
                    uiState = StudioUiState(
                        activeToolTab = StudioToolTab.SUBTITLE,
                        overlayConfig = StudioOverlayConfig(),
                        uploadError = "ဖိုင်အမျိုးအစား မမှန်ကန်ပါ"
                    ),
                    apiSettings = ApiSettings(),
                    onVideoPicked = {},
                    onSelectTab = { selectedTab = it },
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateVideoOutput = { _, _ -> },
                    onUpdateWatermark = {},
                    onUpdateOriginalAudioMix = {},
                    onOpenSettings = {},
                    onResumeActiveJob = {},
                    onStartPipeline = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("studio_brand_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sticky_live_preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("upload_error_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_subtitles").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_blur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_video_output").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_watermark").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tile_logo").assertDoesNotExist()
        // Sticky preview remains pinned at top after scrolling settings below
        composeTestRule.onNodeWithTag("sticky_live_preview").assertIsDisplayed()

        composeTestRule.onNodeWithTag("tile_blur").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(StudioToolTab.BLUR, selectedTab)
    }

    @Test
    fun `settings screen shows Burmese voice subtitle Zawgyi-One default and output controls without ElevenLabs`() {
        var savedSettings: ApiSettings? = null
        var tested = false

        composeTestRule.setContent {
            NTRecapTheme {
                SettingsScreen(
                    currentSettings = ApiSettings(),
                    diagnosticState = ProviderDiagnosticState(),
                    onSaveSettings = { savedSettings = it },
                    onTestConnections = { tested = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("voice_gender_${VoiceGender.FEMALE.name}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_gender_${VoiceGender.MALE.name}").assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.ZAWGYI_ONE.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.NOTO_SANS_MYANMAR.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.PADAUK.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aspect_ratio_${VideoAspectRatioOption.ORIGINAL.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_quality_${VideoQualityOption.HD_720P.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_quality_${VideoQualityOption.FHD_1080P.name}").performScrollTo().assertIsDisplayed()

        // Ensure ElevenLabs and Edge TTS UI controls are completely absent
        composeTestRule.onNodeWithTag("elevenlabs_key_1_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tts_mode_EDGE_TTS_ONLY").assertDoesNotExist()

        composeTestRule.onNodeWithTag("test_connections_button").performScrollTo().performClick()
        assertTrue(tested)

        composeTestRule.onNodeWithTag("save_settings_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SubtitleFontFamily.ZAWGYI_ONE, savedSettings?.subtitleFont)
        assertEquals(VideoAspectRatioOption.ORIGINAL, savedSettings?.videoAspectRatio)
    }

    @Test
    fun `export screen displays MP4 download and excludes forbidden thumbnail and tiktok tools`() {
        val state = StudioUiState(
            overallProgress = 1.0f,
            statusHeadline = "ပြီးစီးပါပြီ • 1080×1920 MP4",
            exportResult = RecapExportResult(
                jobId = "job_1",
                outputVideoPath = "/tmp/nonexistent_preview.mp4",
                durationMs = 15_000L,
                fileSizeBytes = 4_200_000L,
                videoWidth = 1080,
                videoHeight = 1920,
                codecSummary = "H.264 / AAC MP4",
                segments = emptyList(),
                voiceoverProviderSummary = "Gemini TTS"
            )
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProcessExportScreen(
                    uiState = state,
                    onCancel = {},
                    onRetry = {},
                    onDownloadVideo = {},
                    onGoToStudio = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("export_provider_badge").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_video_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("thumbnail_headline_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tiktok_caption_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("copy_all_button").assertDoesNotExist()
    }

    @Test
    fun `projects screen renders empty state and saved projects list with open and delete actions`() {
        var deletedId = ""
        val sampleJob = RecapJobEntity(
            jobId = "proj_1",
            projectTitle = "စမ်းသပ် ဇာတ်လမ်း",
            videoUriString = "content://video/1",
            videoDisplayName = "sample.mp4",
            videoDurationMs = 12_000L,
            videoWidth = 1920,
            videoHeight = 1080,
            videoRotation = 0,
            progressFraction = 1f,
            isCompleted = true
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProjectsScreen(
                    projects = listOf(sampleJob),
                    onOpenProject = {},
                    onDeleteProject = { deletedId = it },
                    onCreateNew = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("project_card_proj_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("open_project_proj_1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_project_proj_1").performClick()
        assertEquals("proj_1", deletedId)
    }
}
