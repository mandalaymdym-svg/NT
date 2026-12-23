package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.AppStrings
import com.example.model.ClipTransitionEffect
import com.example.model.ContentTone
import com.example.model.PromoClipState
import com.example.model.PromoSourceMode
import com.example.model.RecordingSyncMode
import com.example.model.VideoAspectRatioOption
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite

@Composable
fun ScriptScreen(
    state: PromoClipState,
    apiSettings: ApiSettings,
    onOpenSettings: () -> Unit,
    onScriptChange: (String) -> Unit,
    onFillFreeScript: () -> Unit,
    onGenerateVoice: () -> Unit,
    onSaveVoiceWav: () -> Unit,
    onSelectSourceMode: (PromoSourceMode) -> Unit,
    onRecordingPicked: (Uri) -> Unit,
    onClearRecording: () -> Unit,
    onSelectSyncMode: (RecordingSyncMode) -> Unit,
    onScreenshotsPicked: (List<Uri>) -> Unit,
    onRemoveScreenshot: (Int) -> Unit,
    onMoveScreenshot: (Int, Int) -> Unit,
    onSelectTransition: (ClipTransitionEffect) -> Unit,
    onSelectAspectRatio: (VideoAspectRatioOption) -> Unit,
    onToggleCaptions: (Boolean) -> Unit,
    onRenderClipVideo: () -> Unit,
    onSaveClipToGallery: () -> Unit,
    onTopicChange: (String) -> Unit,
    onGenerateScript: () -> Unit,
    onSelectThumbnailCandidate: (String) -> Unit,
    onThumbnailCaptionChange: (String) -> Unit,
    onHashtagsChange: (String) -> Unit,
    onRegenerateThumbnail: () -> Unit,
    onSaveThumbnail: () -> Unit,
    onViewLastResult: () -> Unit = {},
    onSelectTone: (ContentTone) -> Unit = {},
    onCustomBgmPicked: (Uri) -> Unit = {},
    onClearCustomBgm: () -> Unit = {},
    onCustomBgmVolumeChange: (Float) -> Unit = {},
    onHookEnabledChange: (Boolean) -> Unit = {},
    onHookTextChange: (String) -> Unit = {},
    onOutroEnabledChange: (Boolean) -> Unit = {},
    onOutroTextChange: (String) -> Unit = {}
) {
    val strings = AppStrings.of(apiSettings.appLanguage)

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(DeepNavyElevated)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black,
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.nt_recap_brand_logo),
                            contentDescription = APP_BRAND_NAME,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.navScript,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextWhite,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("script_screen_title")
                        )
                        Text(
                            text = strings.scriptSubtitle,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = SoftBlueText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    CinemaIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings ဖွင့်ရန်",
                        onClick = onOpenSettings,
                        testTag = "script_open_settings_button"
                    )
                }
                CinemaGlowDivider()
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface.copy(alpha = 0.45f), DeepNavy)))
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(4.dp),
                    verticalSpacing = 0.dp
                ) {
                    PromoClipPanel(
                        state = state,
                        activeVoicePreset = apiSettings.naraVoicePreset,
                        onScriptChange = onScriptChange,
                        onFillFreeScript = onFillFreeScript,
                        onGenerateVoice = onGenerateVoice,
                        onSaveVoiceWav = onSaveVoiceWav,
                        onSelectSourceMode = onSelectSourceMode,
                        onRecordingPicked = onRecordingPicked,
                        onClearRecording = onClearRecording,
                        onSelectSyncMode = onSelectSyncMode,
                        onScreenshotsPicked = onScreenshotsPicked,
                        onRemoveScreenshot = onRemoveScreenshot,
                        onMoveScreenshot = onMoveScreenshot,
                        onSelectTransition = onSelectTransition,
                        onSelectAspectRatio = onSelectAspectRatio,
                        onToggleCaptions = onToggleCaptions,
                        onRenderClipVideo = onRenderClipVideo,
                        onSaveClipToGallery = onSaveClipToGallery,
                        onTopicChange = onTopicChange,
                        onGenerateScript = onGenerateScript,
                        onSelectThumbnailCandidate = onSelectThumbnailCandidate,
                        onThumbnailCaptionChange = onThumbnailCaptionChange,
                        onHashtagsChange = onHashtagsChange,
                        onRegenerateThumbnail = onRegenerateThumbnail,
                        onSaveThumbnail = onSaveThumbnail,
                        onViewLastResult = onViewLastResult,
                        onSelectTone = onSelectTone,
                        onCustomBgmPicked = onCustomBgmPicked,
                        onClearCustomBgm = onClearCustomBgm,
                        onCustomBgmVolumeChange = onCustomBgmVolumeChange,
                        onHookEnabledChange = onHookEnabledChange,
                        onHookTextChange = onHookTextChange,
                        onOutroEnabledChange = onOutroEnabledChange,
                        onOutroTextChange = onOutroTextChange
                    )
                }
            }
        }
    }
}
