package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BrandingWatermark
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.ContentTone
import com.example.model.OverlayGridPosition
import com.example.model.StudioToolTab
import com.example.model.StylePreset
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.BorderCyanHighlight
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StudioHomeScreen(
    uiState: StudioUiState,
    apiSettings: ApiSettings,
    onVideoPicked: (Uri) -> Unit,
    onSelectTab: (StudioToolTab) -> Unit,
    onUpdateSubtitle: ((SubtitleConfig) -> SubtitleConfig) -> Unit,
    onUpdateBlur: ((BlurOverlayConfig) -> BlurOverlayConfig) -> Unit,
    onUpdateVideoOutput: (VideoAspectRatioOption, VideoQualityOption) -> Unit,
    onUpdateWatermark: ((WatermarkConfig) -> WatermarkConfig) -> Unit,
    onUpdateOriginalAudioMix: (Float) -> Unit,
    onOpenSettings: () -> Unit,
    onResumeActiveJob: () -> Unit,
    onStartPipeline: () -> Unit,
    onLogoPicked: (Uri) -> Unit = {},
    onClearLogo: () -> Unit = {},
    onSelectTone: (ContentTone) -> Unit = {},
    onSaveStylePreset: (String) -> Unit = {},
    onApplyStylePreset: (StylePreset) -> Unit = {},
    onDeleteStylePreset: (String) -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onVideoPicked) }
    )
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onLogoPicked) }
    )
    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onStartPipeline()
    }

    val launchVideoPick = {
        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
    val launchLogoPick = {
        logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = DarkBlueSurface,
            title = { Text("Style Preset သိမ်းဆည်းမည်", color = NeonCyan, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { presetNameInput = it },
                    label = { Text("Preset နာမည် (ဥပမာ- TikTok Thriller)") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = OutlineCyanGlow,
                        focusedTextColor = TextWhite,
                        unfocusedTextColor = TextWhite
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (presetNameInput.isNotBlank()) {
                            onSaveStylePreset(presetNameInput.trim())
                            presetNameInput = ""
                            showSavePresetDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Text("သိမ်းမည်")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("မလုပ်တော့ပါ", color = SoftBlueText)
                }
            }
        )
    }

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = DarkBlueSurface,
                shadowElevation = 2.dp,
                border = BorderStroke(0.5.dp, OutlineCyanSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = APP_BRAND_NAME,
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("studio_brand_text")
                        )
                        Text(
                            text = "${apiSettings.sttEngine.label} • ${apiSettings.llmEngine.label} • ${apiSettings.naraVoicePreset.displayName}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = SoftBlueText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings ဖွင့်ရန်",
                            tint = NeonCyan
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = DarkBlueSurface,
                shadowElevation = 6.dp,
                border = BorderStroke(0.5.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (uiState.hasRecoverableJob) {
                        OutlinedButton(
                            onClick = onResumeActiveJob,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("resume_job_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isProcessing) "လက်ရှိလုပ်ဆောင်နေမှု ကြည့်ရန်" else "နောက်ဆုံး MP4 ရလဒ် ကြည့်ရန်",
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonCyan
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                                androidx.core.content.ContextCompat.checkSelfPermission(
                                    context,
                                    android.Manifest.permission.POST_NOTIFICATIONS
                                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
                            ) {
                                notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onStartPipeline()
                            }
                        },
                        enabled = uiState.videoMeta != null && !uiState.isUploadingVideo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("start_recap_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White,
                            disabledContainerColor = DarkBlueCard,
                            disabledContentColor = SoftBlueText.copy(alpha = 0.6f)
                        )
                    ) {
                        val s = com.example.model.AppStrings.of(apiSettings.appLanguage)
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.videoMeta == null) {
                                s.selectVideoFirst
                            } else {
                                "${s.startRecap} (${formatMs(uiState.videoMeta.durationMs)} • ${uiState.overlayConfig.qualityOption.label})"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
                .padding(innerPadding)
        ) {
            LivePreviewStage(
                videoMeta = uiState.videoMeta,
                isUploadingVideo = uiState.isUploadingVideo,
                uploadProgress = uiState.uploadProgress,
                uploadError = uiState.uploadError,
                activeToolTab = uiState.activeToolTab,
                subtitleConfig = uiState.overlayConfig.subtitleConfig,
                blurConfig = uiState.overlayConfig.blurConfig,
                watermarkConfig = uiState.overlayConfig.watermarkConfig,
                aspectRatioOption = uiState.overlayConfig.aspectRatioOption,
                sampleSubtitleText = "ဒီဇာတ်လမ်းလေးရဲ့ အလှည့်အပြောင်းက တကယ်စိတ်ဝင်စားစရာပါ...",
                onUploadClick = launchVideoPick,
                onBlurDragged = { cx, cy -> onUpdateBlur { it.copy(centerX = cx, centerY = cy) } },
                onBlurResized = { w, h -> onUpdateBlur { it.copy(widthFraction = w, heightFraction = h) } }
            )

            HorizontalDivider(color = OutlineCyanGlow)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val s = com.example.model.AppStrings.of(apiSettings.appLanguage)
                // Compact 4-across tool tabs (Subtitle, Blur, Output, Mark)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StudioToolTabPill(
                        title = s.tabSubtitle,
                        icon = Icons.Rounded.Subtitles,
                        selected = uiState.activeToolTab == StudioToolTab.SUBTITLE,
                        onClick = { onSelectTab(StudioToolTab.SUBTITLE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_subtitles")
                    )
                    StudioToolTabPill(
                        title = s.tabBlur,
                        icon = Icons.Rounded.BlurOn,
                        selected = uiState.activeToolTab == StudioToolTab.BLUR,
                        onClick = { onSelectTab(StudioToolTab.BLUR) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_blur")
                    )
                    StudioToolTabPill(
                        title = s.tabOutput,
                        icon = Icons.Rounded.AspectRatio,
                        selected = uiState.activeToolTab == StudioToolTab.VIDEO_OUTPUT,
                        onClick = { onSelectTab(StudioToolTab.VIDEO_OUTPUT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_video_output")
                    )
                    StudioToolTabPill(
                        title = s.tabWatermark,
                        icon = Icons.AutoMirrored.Rounded.BrandingWatermark,
                        selected = uiState.activeToolTab == StudioToolTab.WATERMARK,
                        onClick = { onSelectTab(StudioToolTab.WATERMARK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_watermark")
                    )
                }

                AnimatedVisibility(visible = uiState.activeToolTab != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OutlineCyanGlow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        when (uiState.activeToolTab) {
                            StudioToolTab.SUBTITLE -> SubtitleControlsPanel(
                                config = uiState.overlayConfig.subtitleConfig,
                                onUpdate = onUpdateSubtitle
                            )
                            StudioToolTab.BLUR -> BlurControlsPanel(
                                config = uiState.overlayConfig.blurConfig,
                                onUpdate = onUpdateBlur
                            )
                            StudioToolTab.VIDEO_OUTPUT -> VideoOutputControlsPanel(
                                aspectRatioOption = uiState.overlayConfig.aspectRatioOption,
                                qualityOption = uiState.overlayConfig.qualityOption,
                                onUpdate = onUpdateVideoOutput
                            )
                            StudioToolTab.WATERMARK -> WatermarkControlsPanel(
                                config = uiState.overlayConfig.watermarkConfig,
                                onUpdate = onUpdateWatermark,
                                onPickLogo = launchLogoPick,
                                onClearLogo = onClearLogo
                            )
                            null -> Unit
                        }
                    }
                }

                // Compact Dialogue-Removed BGM & SFX control row (always visible, 48dp accessible controls)
                val bgMix = uiState.overlayConfig.originalAudioMixLevel.coerceIn(0f, 1f)
                val bgEnabled = bgMix > 0.01f
                val bgPercent = (bgMix * 100f).toInt()
                Surface(
                    color = DarkBlueSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (bgEnabled) BorderCyanHighlight else OutlineCyanSubtle
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (bgEnabled) Icons.Rounded.MusicNote else Icons.AutoMirrored.Rounded.VolumeDown,
                            contentDescription = null,
                            tint = if (bgEnabled) NeonCyan else MutedBlueText,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = s.bgmSfxLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = if (bgEnabled) NeonCyanContainer else DarkBlueCard,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (bgEnabled) "$bgPercent%" else "Off",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (bgEnabled) NeonCyan else MutedBlueText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = if (bgEnabled) s.bgmSfxHintOn else s.bgmSfxHintOff,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SoftBlueText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (bgEnabled) {
                            IconButton(
                                onClick = {
                                    val next = (bgMix - 0.10f).coerceAtLeast(0f)
                                    onUpdateOriginalAudioMix(next)
                                },
                                modifier = Modifier.testTag("bgm_level_dec_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Remove,
                                    contentDescription = "BGM Volume Down",
                                    tint = TextWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val next = (bgMix + 0.10f).coerceAtMost(1.0f)
                                    onUpdateOriginalAudioMix(next)
                                },
                                modifier = Modifier.testTag("bgm_level_inc_btn")
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = "BGM Volume Up",
                                    tint = NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Switch(
                            checked = bgEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateOriginalAudioMix(
                                    if (enabled) com.example.audio.DialogueRemover.DEFAULT_BGM_MIX_LEVEL else 0f
                                )
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ElectricBlue
                            ),
                            modifier = Modifier.testTag("bgm_sfx_toggle")
                        )
                    }
                }

                // Translation Tone Selector (applies to AI Burmese movie dialogue translation)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ဘာသာပြန် လေသံ:",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = SoftBlueText
                    )
                    ContentTone.entries.forEach { tone ->
                        FilterChip(
                            selected = apiSettings.contentTone == tone,
                            onClick = { onSelectTone(tone) },
                            label = {
                                Text(
                                    text = tone.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NeonCyanContainer,
                                selectedLabelColor = NeonCyan
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("studio_tone_${tone.name.lowercase()}")
                        )
                    }
                }

                // Style Preset Templates bar (Save current style + one-tap apply + delete)
                Surface(
                    color = DarkBlueSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlineCyanSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showSavePresetDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, NeonCyan),
                            shape = RoundedCornerShape(9.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("studio_save_preset_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Preset သိမ်း", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                        }
                        if (uiState.stylePresets.isEmpty()) {
                            Text(
                                text = "Font / Blur / Mark / Ratio များကို Preset သိမ်းထားနိုင်ပါသည်",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MutedBlueText,
                                maxLines = 1
                            )
                        } else {
                            uiState.stylePresets.forEach { preset ->
                                Surface(
                                    color = DarkBlueCard,
                                    shape = RoundedCornerShape(9.dp),
                                    border = BorderStroke(1.dp, OutlineCyanGlow)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 10.dp)
                                    ) {
                                        Text(
                                            text = preset.name,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = TextWhite,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .clickable { onApplyStylePreset(preset) }
                                                .padding(vertical = 12.dp, horizontal = 4.dp)
                                                .testTag("studio_apply_preset_${preset.id}")
                                        )
                                        IconButton(
                                            onClick = { onDeleteStylePreset(preset.id) },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("studio_delete_preset_${preset.id}")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Preset ဖျက်ရန်", tint = SoftBlueText, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioToolTabPill(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(11.dp),
        color = if (selected) ElectricBlueContainer else DarkBlueCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) NeonCyan else OutlineCyanGlow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) NeonCyan else SoftBlueText,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) NeonCyan else TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SubtitleControlsPanel(
    config: SubtitleConfig,
    onUpdate: ((SubtitleConfig) -> SubtitleConfig) -> Unit
) {
    val textColors = listOf(
        0xFFFFFFFF.toInt(),
        0xFFFFE066.toInt(),
        0xFF00D9FF.toInt(),
        0xFFFB7185.toInt(),
        0xFF4ADE80.toInt(),
        0xFF0F172A.toInt()
    )
    val outlineColors = listOf(
        0xFF000000.toInt(),
        0xFF0A2450.toInt(),
        0xFF881337.toInt(),
        0xFFFFFFFF.toInt(),
        0x00000000
    )

    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: Title + Enable / Bold / Shadow pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "စာတန်းပုံစံ",
                style = MaterialTheme.typography.labelLarge,
                color = NeonCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            MiniToggleChip("ဖွင့်", config.enabled) { on -> onUpdate { it.copy(enabled = on) } }
            MiniToggleChip("Bold", config.isBold) { b -> onUpdate { it.copy(isBold = b) } }
            MiniToggleChip("Shadow", config.shadowEnabled) { s -> onUpdate { it.copy(shadowEnabled = s) } }
        }

        // Row 2: Fonts + Alignments
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SubtitleFontFamily.entries.forEach { ff ->
                val shortLabel = when (ff) {
                    SubtitleFontFamily.ZAWGYI_ONE -> "Zawgyi"
                    SubtitleFontFamily.NOTO_SANS_MYANMAR -> "Noto"
                    SubtitleFontFamily.PADAUK -> "Padauk"
                }
                MiniSelectChip(shortLabel, config.fontFamily == ff) {
                    onUpdate { it.copy(fontFamily = ff) }
                }
            }
            SubtitleTextAlign.entries.forEach { align ->
                MiniSelectChip(align.label, config.textAlignment == align) {
                    onUpdate { it.copy(textAlignment = align) }
                }
            }
        }

        // Row 3: Text & Outline colors
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("စာ", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
            FlowRow(modifier = Modifier.weight(1f)) {
                textColors.forEach { argb ->
                    ColorSwatchCircle(
                        colorArgb = argb,
                        selected = config.textColorArgb == argb,
                        onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("ဘောင်", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
            FlowRow(modifier = Modifier.weight(1f)) {
                outlineColors.forEach { argb ->
                    ColorSwatchCircle(
                        colorArgb = argb,
                        selected = config.outlineColorArgb == argb,
                        onClick = { onUpdate { it.copy(outlineColorArgb = argb) } }
                    )
                }
            }
        }

        // Rows 4-7: Clean Easy-Tap Steppers (Replacing tiny sliders!)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "အရွယ်",
                valueText = "${config.fontSizeSp.roundToInt()}sp",
                onMinus = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp - 2f).coerceIn(14f, 36f)) } },
                onPlus = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp + 2f).coerceIn(14f, 36f)) } },
                tag = "subtitle_size_slider",
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "အပေါ်/အောက်",
                valueText = "${(config.verticalPosition * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(verticalPosition = (it.verticalPosition - 0.02f).coerceIn(0.08f, 0.92f)) } },
                onPlus = { onUpdate { it.copy(verticalPosition = (it.verticalPosition + 0.02f).coerceIn(0.08f, 0.92f)) } },
                tag = "subtitle_vertical_slider",
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "ဘယ်/ညာ",
                valueText = "${(config.horizontalPosition * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(horizontalPosition = (it.horizontalPosition - 0.05f).coerceIn(0.20f, 0.80f)) } },
                onPlus = { onUpdate { it.copy(horizontalPosition = (it.horizontalPosition + 0.05f).coerceIn(0.20f, 0.80f)) } },
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "ဘောင်အထူ",
                valueText = "${config.outlineThickness.roundToInt()}px",
                onMinus = { onUpdate { it.copy(outlineThickness = (it.outlineThickness - 1f).coerceIn(0f, 16f)) } },
                onPlus = { onUpdate { it.copy(outlineThickness = (it.outlineThickness + 1f).coerceIn(0f, 16f)) } },
                tag = "subtitle_outline_thickness_stepper",
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "နောက်ခံ",
                valueText = "${(config.backgroundOpacity * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(backgroundOpacity = (it.backgroundOpacity - 0.10f).coerceIn(0f, 0.85f)) } },
                onPlus = { onUpdate { it.copy(backgroundOpacity = (it.backgroundOpacity + 0.10f).coerceIn(0f, 0.85f)) } },
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "အကွာအဝေး",
                valueText = String.format(Locale.US, "%.1fx", config.lineSpacingMultiplier),
                onMinus = { onUpdate { it.copy(lineSpacingMultiplier = (it.lineSpacingMultiplier - 0.1f).coerceIn(1.0f, 1.6f)) } },
                onPlus = { onUpdate { it.copy(lineSpacingMultiplier = (it.lineSpacingMultiplier + 0.1f).coerceIn(1.0f, 1.6f)) } },
                modifier = Modifier.weight(1f)
            )
        }
        CompactStepper(
            label = "စာကြောင်းအကျယ်ဆုံး",
            valueText = "${(config.maxWidthFraction * 100).roundToInt()}%",
            onMinus = { onUpdate { it.copy(maxWidthFraction = (it.maxWidthFraction - 0.05f).coerceIn(0.50f, 0.94f)) } },
            onPlus = { onUpdate { it.copy(maxWidthFraction = (it.maxWidthFraction + 0.05f).coerceIn(0.50f, 0.94f)) } }
        )
    }
}

@Composable
private fun BlurControlsPanel(
    config: BlurOverlayConfig,
    onUpdate: ((BlurOverlayConfig) -> BlurOverlayConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "မူရင်းစာတန်း Blur",
                style = MaterialTheme.typography.labelLarge,
                color = NeonCyan,
                fontWeight = FontWeight.Bold
            )
            MiniToggleChip(
                label = if (config.enabled) "ဖွင့်ထား" else "ပိတ်ထား",
                checked = config.enabled,
                onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } }
            )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "အပေါ်/အောက်",
                valueText = "${(config.centerY * 100).roundToInt()}%",
                onMinus = {
                    onUpdate { it.copy(centerY = (it.centerY - 0.02f).coerceIn(0.08f, 0.92f)) }
                },
                onPlus = {
                    onUpdate { it.copy(centerY = (it.centerY + 0.02f).coerceIn(0.08f, 0.92f)) }
                },
                tag = "blur_vertical_slider",
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "ဘယ်/ညာ",
                valueText = "${(config.centerX * 100).roundToInt()}%",
                onMinus = {
                    val halfW = config.widthFraction / 2f
                    onUpdate { it.copy(centerX = (it.centerX - 0.05f).coerceIn(halfW, 1f - halfW)) }
                },
                onPlus = {
                    val halfW = config.widthFraction / 2f
                    onUpdate { it.copy(centerX = (it.centerX + 0.05f).coerceIn(halfW, 1f - halfW)) }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "အကျယ်",
                valueText = "${(config.widthFraction * 100).roundToInt()}%",
                onMinus = {
                    onUpdate {
                        val w = (it.widthFraction - 0.05f).coerceIn(0.20f, 1.0f)
                        it.copy(widthFraction = w, centerX = it.centerX.coerceIn(w / 2f, 1f - w / 2f))
                    }
                },
                onPlus = {
                    onUpdate {
                        val w = (it.widthFraction + 0.05f).coerceIn(0.20f, 1.0f)
                        it.copy(widthFraction = w, centerX = it.centerX.coerceIn(w / 2f, 1f - w / 2f))
                    }
                },
                tag = "blur_width_slider",
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "အမြင့်",
                valueText = "${(config.heightFraction * 100).roundToInt()}%",
                onMinus = {
                    onUpdate {
                        val h = (it.heightFraction - 0.02f).coerceIn(0.04f, 0.38f)
                        it.copy(heightFraction = h, centerY = it.centerY.coerceIn(h / 2f, 1f - h / 2f))
                    }
                },
                onPlus = {
                    onUpdate {
                        val h = (it.heightFraction + 0.02f).coerceIn(0.04f, 0.38f)
                        it.copy(heightFraction = h, centerY = it.centerY.coerceIn(h / 2f, 1f - h / 2f))
                    }
                },
                tag = "blur_height_slider",
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "အမှောင်",
                valueText = "${(config.opacity * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(opacity = (it.opacity - 0.08f).coerceIn(0.10f, 0.95f)) } },
                onPlus = { onUpdate { it.copy(opacity = (it.opacity + 0.08f).coerceIn(0.10f, 0.95f)) } },
                tag = "blur_opacity_slider",
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "Blur ပြင်းအား",
                valueText = "${(config.frostIntensity * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(frostIntensity = (it.frostIntensity - 0.10f).coerceIn(0.20f, 1.0f)) } },
                onPlus = { onUpdate { it.copy(frostIntensity = (it.frostIntensity + 0.10f).coerceIn(0.20f, 1.0f)) } },
                modifier = Modifier.weight(1f)
            )
        }
        CompactStepper(
            label = "ထောင့်ကွေး",
            valueText = "${(config.cornerRadiusFraction * 100).roundToInt()}%",
            onMinus = { onUpdate { it.copy(cornerRadiusFraction = (it.cornerRadiusFraction - 0.05f).coerceIn(0f, 0.50f)) } },
            onPlus = { onUpdate { it.copy(cornerRadiusFraction = (it.cornerRadiusFraction + 0.05f).coerceIn(0f, 0.50f)) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoOutputControlsPanel(
    aspectRatioOption: VideoAspectRatioOption,
    qualityOption: VideoQualityOption,
    onUpdate: (VideoAspectRatioOption, VideoQualityOption) -> Unit
) {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Video Ratio & Quality", style = MaterialTheme.typography.labelLarge, color = NeonCyan, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VideoAspectRatioOption.entries.forEach { option ->
                FilterChip(
                    selected = aspectRatioOption == option,
                    onClick = { onUpdate(option, qualityOption) },
                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("studio_aspect_${option.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = NeonCyan
                    )
                )
            }
            VideoQualityOption.entries.forEach { q ->
                FilterChip(
                    selected = qualityOption == q,
                    onClick = { onUpdate(aspectRatioOption, q) },
                    label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("studio_quality_${q.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = NeonCyan
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatermarkControlsPanel(
    config: WatermarkConfig,
    onUpdate: ((WatermarkConfig) -> WatermarkConfig) -> Unit,
    onPickLogo: () -> Unit,
    onClearLogo: () -> Unit
) {
    val wmColors = listOf(
        0xFFFFFFFF.toInt(),
        0xFFFFE066.toInt(),
        0xFF00D9FF.toInt(),
        0xFFFB7185.toInt(),
        0xFF0F172A.toInt()
    )
    val logoFile = remember(config.logoImagePath) {
        if (config.logoImagePath.isNotBlank()) File(config.logoImagePath).takeIf { it.exists() } else null
    }

    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: Text Watermark input + Circular Logo picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = config.text,
                onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
                label = { Text("Watermark စာသား", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(color = TextWhite),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite,
                    focusedLabelColor = NeonCyan,
                    unfocusedLabelColor = SoftBlueText
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("watermark_name_input")
            )

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(DeepNavy)
                    .border(1.5.dp, if (logoFile != null) NeonCyan else OutlineCyanGlow, CircleShape)
                    .clickable(onClick = onPickLogo),
                contentAlignment = Alignment.Center
            ) {
                if (logoFile != null) {
                    AsyncImage(
                        model = logoFile,
                        contentDescription = "ရွေးထားသော Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = "Logo ရွေးရန်",
                        tint = NeonCyan,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Button(
                onClick = onPickLogo,
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("pick_logo_button")
            ) {
                Text(
                    text = if (logoFile == null) "Logo" else "ပြောင်း",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (logoFile != null) {
                IconButton(
                    onClick = onClearLogo,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_logo_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Logo ဖယ်ရှားရန်",
                        tint = ErrorCrimson,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Row 2: Colors, Weights, Outline, Shadow & Logo toggle
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            wmColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.textColorArgb == argb,
                    onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                )
            }
            WatermarkFontWeight.entries.forEach { w ->
                MiniSelectChip(w.label, config.fontWeight == w) {
                    onUpdate { it.copy(fontWeight = w) }
                }
            }
            MiniToggleChip("Outline", config.outlineEnabled) { on -> onUpdate { it.copy(outlineEnabled = on) } }
            MiniToggleChip("Shadow", config.shadowEnabled) { on -> onUpdate { it.copy(shadowEnabled = on) } }
            if (logoFile != null) {
                MiniToggleChip("Logo ပြ", config.logoEnabled) { on -> onUpdate { it.copy(logoEnabled = on) } }
            }
        }

        // Rows 3-4: Easy-tap Steppers (NO cramped sliders!)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "စာအရွယ်",
                valueText = "${config.fontSizeSp.roundToInt()}sp",
                onMinus = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp - 2f).coerceIn(10f, 28f)) } },
                onPlus = { onUpdate { it.copy(fontSizeSp = (it.fontSizeSp + 2f).coerceIn(10f, 28f)) } },
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "စာအလင်း",
                valueText = "${(config.opacity * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(opacity = (it.opacity - 0.10f).coerceIn(0.20f, 1.0f)) } },
                onPlus = { onUpdate { it.copy(opacity = (it.opacity + 0.10f).coerceIn(0.20f, 1.0f)) } },
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CompactStepper(
                label = "Logo အရွယ်",
                valueText = "${(config.logoSizeFraction * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(logoSizeFraction = (it.logoSizeFraction - 0.02f).coerceIn(0.06f, 0.24f)) } },
                onPlus = { onUpdate { it.copy(logoSizeFraction = (it.logoSizeFraction + 0.02f).coerceIn(0.06f, 0.24f)) } },
                modifier = Modifier.weight(1f)
            )
            CompactStepper(
                label = "Logo အလင်း",
                valueText = "${(config.logoOpacity * 100).roundToInt()}%",
                onMinus = { onUpdate { it.copy(logoOpacity = (it.logoOpacity - 0.10f).coerceIn(0.20f, 1.0f)) } },
                onPlus = { onUpdate { it.copy(logoOpacity = (it.logoOpacity + 0.10f).coerceIn(0.20f, 1.0f)) } },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 5: Both 9-Position Grids side-by-side
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val sideBySide = maxWidth >= 300.dp
            if (sideBySide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Grid9PositionPicker(
                        title = "စာသားနေရာ",
                        selected = config.textGridPosition,
                        tagPrefix = "wm_text_grid",
                        onSelect = { pos ->
                            onUpdate {
                                it.copy(
                                    textGridPosition = pos,
                                    xFraction = pos.xFraction,
                                    yFraction = pos.yFraction
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    Grid9PositionPicker(
                        title = "Logo နေရာ",
                        selected = config.logoGridPosition,
                        tagPrefix = "wm_logo_grid",
                        onSelect = { pos -> onUpdate { it.copy(logoGridPosition = pos) } },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Grid9PositionPicker(
                        title = "စာသားနေရာ",
                        selected = config.textGridPosition,
                        tagPrefix = "wm_text_grid",
                        onSelect = { pos ->
                            onUpdate {
                                it.copy(
                                    textGridPosition = pos,
                                    xFraction = pos.xFraction,
                                    yFraction = pos.yFraction
                                )
                            }
                        }
                    )
                    Grid9PositionPicker(
                        title = "Logo နေရာ",
                        selected = config.logoGridPosition,
                        tagPrefix = "wm_logo_grid",
                        onSelect = { pos -> onUpdate { it.copy(logoGridPosition = pos) } }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactStepper(
    label: String,
    valueText: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null
) {
    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OutlineCyanSubtle),
        modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = SoftBlueText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onMinus,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(DeepNavy)
                            .border(1.dp, OutlineCyanGlow, RoundedCornerShape(7.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "$label လျှော့မည်",
                            tint = NeonCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
                IconButton(
                    onClick = onPlus,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(ElectricBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "$label တိုးမည်",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Grid9PositionPicker(
    title: String,
    selected: OverlayGridPosition,
    tagPrefix: String,
    onSelect: (OverlayGridPosition) -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = remember {
        listOf(
            listOf(OverlayGridPosition.TOP_LEFT, OverlayGridPosition.TOP_CENTER, OverlayGridPosition.TOP_RIGHT),
            listOf(OverlayGridPosition.MIDDLE_LEFT, OverlayGridPosition.CENTER, OverlayGridPosition.MIDDLE_RIGHT),
            listOf(OverlayGridPosition.BOTTOM_LEFT, OverlayGridPosition.BOTTOM_CENTER, OverlayGridPosition.BOTTOM_RIGHT)
        )
    }

    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OutlineCyanSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$title • ${selected.label}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = SoftBlueText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            rows.forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.Center) {
                    rowItems.forEach { pos ->
                        val isSelected = selected == pos
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { onSelect(pos) }
                                .testTag("${tagPrefix}_${pos.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isSelected) ElectricBlue else DeepNavy)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.8.dp,
                                        color = if (isSelected) NeonCyan else OutlineCyanGlow.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(7.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = pos.arrowLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else NeonCyan
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniToggleChip(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .background(if (checked) ElectricBlueContainer else DeepNavy)
                .border(
                    width = if (checked) 1.2.dp else 0.8.dp,
                    color = if (checked) NeonCyan else OutlineCyanSubtle,
                    shape = RoundedCornerShape(7.dp)
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = if (checked) FontWeight.Bold else FontWeight.Normal,
                color = if (checked) NeonCyan else SoftBlueText,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniSelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    MiniToggleChip(label = label, checked = selected, onCheckedChange = { onClick() })
}

@Composable
private fun ColorSwatchCircle(
    colorArgb: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isTransparent = android.graphics.Color.alpha(colorArgb) == 0
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isTransparent) NeonCyanContainer else Color(colorArgb))
                .border(
                    width = if (selected) 2.2.dp else 1.dp,
                    color = if (selected) NeonCyan else OutlineCyanGlow,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isTransparent) {
                Text("Ø", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = NeonCyan)
            }
        }
    }
}
