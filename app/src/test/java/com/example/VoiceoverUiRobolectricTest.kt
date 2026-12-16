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
import com.example.model.EnglishAccent
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.TtsProviderMode
import com.example.model.VoiceGender
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.SettingsScreen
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
    fun `settings screen renders voice settings diagnostics usage and dispatches actions`() {
        var savedSettings: ApiSettings? = null
        var connectionTested = false
        var previewedLang: DetectedLanguage? = null

        val diagnostics = ProviderDiagnosticState(
            elevenLabsStatus = "7500 / 10000 chars left (free)",
            edgeTtsStatus = "Connected (en-US-AriaNeural)",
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

        // Verify TTS Provider chips
        composeTestRule.onNodeWithTag("tts_mode_AUTO").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tts_mode_ELEVENLABS_ONLY").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tts_mode_EDGE_TTS_ONLY").assertIsDisplayed()

        // Select Male + British accent
        composeTestRule.onNodeWithTag("voice_gender_MALE").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("english_accent_BRITISH").performScrollTo().performClick()

        // Verify all 5 English + 2 Myanmar voices exist and can be clicked
        composeTestRule.onNodeWithTag("voice_option_en-US-GuyNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_en-US-JennyNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_en-US-AriaNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_en-GB-SoniaNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_en-GB-RyanNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_my-MM-NilarNeural").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_my-MM-ThihaNeural").performScrollTo().performClick()

        // Preview English voice
        composeTestRule.onNodeWithTag("preview_english_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(DetectedLanguage.BRITISH_ENGLISH, previewedLang)

        // Usage status & Connection test
        composeTestRule.onNodeWithTag("elevenlabs_usage_text").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_connections_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(connectionTested)

        // Save changes
        composeTestRule.onNodeWithTag("save_and_change_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(VoiceGender.MALE, savedSettings?.voiceGender)
        assertEquals(EnglishAccent.BRITISH, savedSettings?.englishAccent)
        assertEquals("my-MM-ThihaNeural", savedSettings?.selectedMyanmarVoiceId)
    }

    @Test
    fun `export screen displays final voiceover provider badge alongside existing export actions`() {
        val state = StudioUiState(
            overallProgress = 1.0f,
            statusHeadline = "Complete • ElevenLabs Free → Edge TTS (Auto Fallback)",
            exportResult = RecapExportResult(
                outputVideoPath = "/tmp/nonexistent_preview.mp4",
                durationMs = 15_000L,
                thumbnailPath = "/tmp/nonexistent_thumb.png",
                thumbnailHeadline = "မထင်မှတ်ထားတဲ့ ဇာတ်သိမ်း",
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
                    onRegenerateHeadline = {},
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
        composeTestRule.onNodeWithTag("copy_all_button").performScrollTo().assertIsDisplayed()
    }
}
