package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.example.data.RecapJobEntity
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.AppTab
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.RenderStage
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.NaraVoicePreset
import com.example.model.VideoQualityOption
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
    fun `app tab enum has strictly four required Burmese navigation destinations`() {
        assertEquals(4, AppTab.entries.size)
        assertEquals(
            listOf("ပင်မစာမျက်နှာ", "Create Recap", "Create Script", "Projects"),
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
    fun `studio home displays sticky preview four Burmese tool cards and no Burmese Dialogue Segment UI`() {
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
        composeTestRule.onNodeWithTag("tile_promo_clip").assertDoesNotExist()
        composeTestRule.onNodeWithTag("bgm_sfx_toggle").assertDoesNotExist()
        composeTestRule.onNodeWithTag("studio_save_preset_btn").assertDoesNotExist()
        composeTestRule.onNodeWithText("Burmese Dialogue Segment").assertDoesNotExist()
        composeTestRule.onNodeWithTag("sticky_live_preview").assertIsDisplayed()

        composeTestRule.onNodeWithTag("tile_blur").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(StudioToolTab.BLUR, selectedTab)
    }

    @Test
    fun `studio watermark panel displays circular logo picker and 9-position grids without X Y sliders`() {
        var updatedWatermark: com.example.model.WatermarkConfig? = null
        composeTestRule.setContent {
            NTRecapTheme {
                StudioHomeScreen(
                    uiState = StudioUiState(
                        activeToolTab = StudioToolTab.WATERMARK,
                        overlayConfig = StudioOverlayConfig()
                    ),
                    apiSettings = ApiSettings(),
                    onVideoPicked = {},
                    onSelectTab = {},
                    onUpdateSubtitle = {},
                    onUpdateBlur = {},
                    onUpdateVideoOutput = { _, _ -> },
                    onUpdateWatermark = { transform -> updatedWatermark = transform(StudioOverlayConfig().watermarkConfig) },
                    onOpenSettings = {},
                    onResumeActiveJob = {},
                    onStartPipeline = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("watermark_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("pick_logo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("wm_text_grid_TOP_LEFT").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("wm_logo_grid_BOTTOM_RIGHT").performScrollTo().assertIsDisplayed()
        assertEquals(com.example.model.OverlayGridPosition.TOP_LEFT, updatedWatermark?.textGridPosition)
    }

    @Test
    fun `settings screen shows Nara Mini v1 voice subtitle Zawgyi-One default and excludes forbidden TTS controls`() {
        var savedSettings: ApiSettings? = null
        var tested = false

        composeTestRule.setContent {
            NTRecapTheme {
                SettingsScreen(
                    currentSettings = ApiSettings(),
                    diagnosticState = ProviderDiagnosticState(),
                    onSaveSettings = { savedSettings = it },
                    onTestConnections = { tested = true },
                    userId = "uid_test_123",
                    userDisplayName = "NT Creator",
                    userEmail = "creator@example.com",
                    onSaveProfileName = {},
                    onSignOut = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Default opens on User tab showing User ID & profile editor
        composeTestRule.onNodeWithTag("settings_tab_user").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tab_api_key").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_user_id_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("profile_name_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("sign_out_button").performScrollTo().assertIsDisplayed()

        // Switch to API Key tab for existing settings & API key vault
        composeTestRule.onNodeWithTag("settings_tab_api_key").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("nara_tts_status").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_tts_engine_nara_mini_v1").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_tts_engine_edge_tts").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("toggle_secure_vault_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("hf_token_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nara_voice_${NaraVoicePreset.SHOON.voiceId}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nara_voice_${NaraVoicePreset.THAZIN.voiceId}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nara_voice_${NaraVoicePreset.KO_BANYAR.voiceId}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("nara_voice_${NaraVoicePreset.HTET_MYAT.voiceId}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_gender_FEMALE").assertDoesNotExist()
        composeTestRule.onNodeWithTag("voice_gender_MALE").assertDoesNotExist()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.ZAWGYI_ONE.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.NOTO_SANS_MYANMAR.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("subtitle_font_${SubtitleFontFamily.PADAUK.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("aspect_ratio_${VideoAspectRatioOption.ORIGINAL.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_quality_${VideoQualityOption.HD_720P.name}").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("video_quality_${VideoQualityOption.FHD_1080P.name}").performScrollTo().assertIsDisplayed()

        // Forbidden TTS inputs & Burmese Dialogue Segment UI must not exist
        composeTestRule.onNodeWithTag("elevenlabs_key_1_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("gemini_tts_key_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tts_mode_EDGE_TTS_ONLY").assertDoesNotExist()
        composeTestRule.onNodeWithText("Burmese Dialogue Segment").assertDoesNotExist()

        composeTestRule.onNodeWithTag("test_connections_button").performScrollTo().performClick()
        assertTrue(tested)

        composeTestRule.onNodeWithTag("save_settings_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(SubtitleFontFamily.ZAWGYI_ONE, savedSettings?.subtitleFont)
        assertEquals(VideoAspectRatioOption.ORIGINAL, savedSettings?.videoAspectRatio)
        assertEquals(0.0f, SubtitleConfig().backgroundOpacity, 0.001f)
    }

    @Test
    fun `process screen enables single render button below step 7 when Part 2 ready and keeps download hidden until validated`() {
        var renderClicked = false
        val allCompletedSteps = PipelineStepType.entries.map {
            PipelineStepUi(type = it, status = PipelineStepStatus.COMPLETED)
        }
        val state = StudioUiState(
            overallProgress = 1.0f,
            statusHeadline = "AI Voiceover Audio Pipeline အသင့်ဖြစ်ပါပြီ (မူရင်းအသံ 0%)",
            pipelineSteps = allCompletedSteps,
            canRenderFinalMp4 = true,
            exportResult = RecapExportResult(
                jobId = "job_1",
                outputVideoPath = "",
                preparedAudioPath = "/tmp/nonexistent_voiceover_master.wav",
                durationMs = 15_000L,
                fileSizeBytes = 1_323_000L,
                videoWidth = 1080,
                videoHeight = 1920,
                codecSummary = "WAV Audio Only • Original Audio 0%",
                segments = emptyList(),
                timingConflictCount = 1,
                voiceoverProviderSummary = "Nara Mini v1 ($NARA_MINI_MODEL_ID)"
            )
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProcessExportScreen(
                    uiState = state,
                    onCancel = {},
                    onRetry = {},
                    onRenderFinalVideo = { renderClicked = true },
                    onDownloadVideo = {},
                    onGoToStudio = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("toggle_steps_overview_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_video_button").performScrollTo().assertIsDisplayed().assertIsEnabled()
        composeTestRule.onNodeWithText("ဗီဒီယို ထုတ်လုပ်မည်").assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_video_button").performClick()
        assertTrue(renderClicked)

        composeTestRule.onNodeWithTag("export_provider_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("timing_conflict_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prepared_audio_player").assertDoesNotExist()
        composeTestRule.onNodeWithTag("prepared_audio_play_pause").assertDoesNotExist()
        composeTestRule.onNodeWithTag("part3_ready_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("download_video_button").assertDoesNotExist()
        composeTestRule.onNodeWithText("Burmese Dialogue Segment").assertDoesNotExist()
        composeTestRule.onNodeWithTag("thumbnail_headline_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("tiktok_caption_input").assertDoesNotExist()
    }

    @Test
    fun `process screen disables render button before Part 2 finishes and shows progress or error states`() {
        val state = StudioUiState(
            isProcessing = false,
            canRenderFinalMp4 = false,
            isRenderingVideo = true,
            renderStage = RenderStage.BURNING_SUBTITLES,
            renderProgress = 0.65f,
            renderHeadline = "Zawgyi-One Subtitle ထည့်သွင်းနေသည်...",
            renderError = "သိုလှောင်မှု နေရာ မလုံလောက်ပါ"
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProcessExportScreen(
                    uiState = state,
                    onCancel = {},
                    onRetry = {},
                    onRenderFinalVideo = {},
                    onDownloadVideo = {},
                    onGoToStudio = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("render_video_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("render_progress_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("render_error_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `process screen shows clean video player TikTok thumbnail caption editor and hashtags copy all after validated render`() {
        var downloadClicked = false
        var captionEdited = ""
        val state = StudioUiState(
            overallProgress = 1.0f,
            canRenderFinalMp4 = true,
            renderStage = RenderStage.COMPLETED,
            renderProgress = 1.0f,
            thumbnailCaption = "ဒီအခန်းက အရမ်းမိုက်တယ်",
            thumbnailPostCaption = "မယုံနိုင်စရာ ဇာတ်လမ်းလှည့်ကွက်ကြီး!\nအဆုံးထိ ကြည့်ကြည့်ပါနော်",
            thumbnailHashtagsText = "#Foryou #fyp #MyanmarRecap #PlotTwist",
            exportResult = RecapExportResult(
                jobId = "job_final",
                outputVideoPath = "/tmp/final_recap_test.mp4",
                durationMs = 18_500L,
                fileSizeBytes = 4_200_000L,
                videoWidth = 1080,
                videoHeight = 1920,
                codecSummary = "H.264 / AAC MP4",
                subtitleFontUsed = SubtitleFontFamily.ZAWGYI_ONE.label,
                isValidated = true,
                validationSummary = "Video + AI Audio (မူရင်းအသံ 0%)",
                voiceoverProviderSummary = "Nara Mini v1 ($NARA_MINI_MODEL_ID)"
            )
        )

        composeTestRule.setContent {
            NTRecapTheme {
                ProcessExportScreen(
                    uiState = state,
                    onCancel = {},
                    onRetry = {},
                    onRenderFinalVideo = {},
                    onDownloadVideo = { downloadClicked = true },
                    onGoToStudio = {},
                    onThumbnailCaptionChange = { captionEdited = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        // Redundant render button & noisy diagnostic lines must NOT be shown
        composeTestRule.onNodeWithTag("render_video_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("export_provider_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("mp4_validation_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("timing_conflict_badge").assertDoesNotExist()
        composeTestRule.onNodeWithTag("part3_ready_badge").assertDoesNotExist()

        // Clean Video Player + Download MP4
        composeTestRule.onNodeWithTag("export_preview_play_pause").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("download_video_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(downloadClicked)

        // TikTok 9:16 Thumbnail + Editable Top-Center Caption + Download
        composeTestRule.onNodeWithTag("tiktok_thumbnail_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("thumbnail_caption_input").performScrollTo().assertIsDisplayed().performTextInput("!")
        assertTrue(captionEdited.contains("!"))
        composeTestRule.onNodeWithTag("download_thumbnail_button").performScrollTo().assertIsDisplayed()

        // Story-Aware TikTok Caption + Hashtags + Combined Copy All
        composeTestRule.onNodeWithTag("tiktok_hashtags_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tiktok_post_caption_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("tiktok_hashtags_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("copy_hashtags_button").performScrollTo().assertIsDisplayed().performClick()
        val clipboard = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
            .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("မယုံနိုင်စရာ"))
        assertTrue(copied.contains("#PlotTwist"))
    }

    @Test
    fun `thumbnail generator fallback picks dramatic segment and keeps Foryou hashtag`() {
        val segs = listOf(
            com.example.model.TranscriptSegment(0, 0L, 3000L, "Hello there.", burmeseText = "မင်္ဂလာပါ"),
            com.example.model.TranscriptSegment(1, 5000L, 9000L, "Wait, that was a secret betrayal!", burmeseText = "ခဏနေဦး! ဒါက လျှို့ဝှက်လိမ်လည်မှုကြီးပဲ!")
        )
        val pack = com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(segs, 15_000L)
        assertTrue(pack.bestTimestampMs in 5000L..9000L)
        assertTrue(pack.hashtags.any { it.equals("#Foryou", ignoreCase = true) })
        assertTrue(pack.hashtags.any { it.equals("#fyp", ignoreCase = true) })
        assertTrue(pack.hashtags.any { it.equals("#PlotTwist", ignoreCase = true) })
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

    @Test
    fun `settings personal key manager shows missing provider notice toggle save update delete and billing card`() {
        var savedField: ApiKeyField? = null
        var savedValue = ""
        var deletedField: ApiKeyField? = null

        composeTestRule.setContent {
            NTRecapTheme {
                SettingsScreen(
                    currentSettings = ApiSettings(),
                    diagnosticState = ProviderDiagnosticState(),
                    onSaveSettings = {},
                    onTestConnections = {},
                    onSaveSingleKey = { f, v ->
                        savedField = f
                        savedValue = v
                    },
                    onDeleteApiKey = { f -> deletedField = f }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_tab_api_key").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("missing_providers_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("api_usage_transparency_card").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("toggle_secure_vault_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("assembly_key_input").performScrollTo().performTextInput("aai_personal_12345")
        composeTestRule.onNodeWithTag("toggle_visibility_assembly_key").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("aai_personal_12345").assertIsDisplayed()

        composeTestRule.onNodeWithTag("save_assembly_key_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(ApiKeyField.ASSEMBLY_AI, savedField)
        assertEquals("aai_personal_12345", savedValue)

        // Delete button works and delegates cleanly
        composeTestRule.onNodeWithTag("delete_assembly_key_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(ApiKeyField.ASSEMBLY_AI, deletedField)
    }

    @Test
    fun `settings shows ready banner and Update Key label when user keys are configured`() {
        composeTestRule.setContent {
            NTRecapTheme {
                SettingsScreen(
                    currentSettings = ApiSettings(
                        assemblyKey = "aai_user_saved",
                        groqKey1 = "gsk_user_saved"
                    ),
                    diagnosticState = ProviderDiagnosticState(),
                    onSaveSettings = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_tab_api_key").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("providers_ready_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("missing_providers_banner").assertDoesNotExist()
        composeTestRule.onNodeWithTag("toggle_secure_vault_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("save_assembly_key_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_assembly_key_button").performScrollTo().assertIsEnabled()
    }
}
