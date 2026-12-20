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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.OverlayGridPosition
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.ErrorCrimson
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
    onClearLogo: () -> Unit = {}
) {
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onVideoPicked) }
    )
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onLogoPicked) }
    )

    val launchVideoPick = {
        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
    val launchLogoPick = {
        logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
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
                        onClick = onStartPipeline,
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
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (uiState.videoMeta == null) {
                                "ဗီဒီယို ရွေးချယ်ပြီး စတင်ပါ"
                            } else {
                                "စတင်မည် (${formatMs(uiState.videoMeta.durationMs)} • ${uiState.overlayConfig.qualityOption.label})"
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
                // Ultra-compact 4-across single row (or 2x2 tight) tool selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StudioToolTabPill(
                        title = "စာတန်း",
                        icon = Icons.Rounded.Subtitles,
                        selected = uiState.activeToolTab == StudioToolTab.SUBTITLE,
                        onClick = { onSelectTab(StudioToolTab.SUBTITLE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_subtitles")
                    )
                    StudioToolTabPill(
                        title = "Blur",
                        icon = Icons.Rounded.BlurOn,
                        selected = uiState.activeToolTab == StudioToolTab.BLUR,
                        onClick = { onSelectTab(StudioToolTab.BLUR) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_blur")
                    )
                    StudioToolTabPill(
                        title = "Output",
                        icon = Icons.Rounded.AspectRatio,
                        selected = uiState.activeToolTab == StudioToolTab.VIDEO_OUTPUT,
                        onClick = { onSelectTab(StudioToolTab.VIDEO_OUTPUT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_video_output")
                    )
                    StudioToolTabPill(
                        title = "Mark",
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

                // Slim original audio indicator
                Surface(
                    color = DarkBlueSurface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlineCyanSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(15.dp))
                            Text(
                                text = "မူရင်းအသံ ဖယ်ရှား (0%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Slider(
                            value = 0f,
                            onValueChange = onUpdateOriginalAudioMix,
                            valueRange = 0f..0.5f,
                            enabled = false,
                            modifier = Modifier
                                .width(100.dp)
                                .height(20.dp)
                                .testTag("original_audio_mix_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = ElectricBlue
                            )
                        )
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
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) ElectricBlueContainer else DarkBlueCard,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) NeonCyan else OutlineCyanGlow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) NeonCyan else SoftBlueText,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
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

    // ALL Subtitle controls visible immediately — ZERO hidden/collapsible toggles
    Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Row 1: Title + Enable + Bold + Shadow pills all on one tight line
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "စာတန်း",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            MiniToggleChip("ဖွင့်", config.enabled) { on -> onUpdate { it.copy(enabled = on) } }
            MiniToggleChip("Bold", config.isBold) { b -> onUpdate { it.copy(isBold = b) } }
            MiniToggleChip("Shadow", config.shadowEnabled) { s -> onUpdate { it.copy(shadowEnabled = s) } }
        }

        // Row 2: All Fonts + Alignment chips packed tightly
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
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

        // Row 3: Text & Outline color swatches visible together
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text("စာ", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = SoftBlueText)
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
            Text("ဘောင်", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = SoftBlueText)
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

        // Row 4: 3-column compact sliders (Position Y, Size, Position X)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactSlider(
                label = "Y ${(config.verticalPosition * 100).toInt()}%",
                value = config.verticalPosition,
                range = 0.08f..0.92f,
                onValueChange = { pos -> onUpdate { it.copy(verticalPosition = pos) } },
                tag = "subtitle_vertical_slider",
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "အရွယ် ${config.fontSizeSp.toInt()}",
                value = config.fontSizeSp,
                range = 14f..36f,
                onValueChange = { sz -> onUpdate { it.copy(fontSizeSp = sz) } },
                tag = "subtitle_size_slider",
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "X ${(config.horizontalPosition * 100).toInt()}%",
                value = config.horizontalPosition,
                range = 0.20f..0.80f,
                onValueChange = { pos -> onUpdate { it.copy(horizontalPosition = pos) } },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 5: 3-column compact sliders (Outline, BG opacity, Line spacing)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactSlider(
                label = "ဘောင် ${config.outlineThickness.toInt()}px",
                value = config.outlineThickness,
                range = 1f..12f,
                onValueChange = { th -> onUpdate { it.copy(outlineThickness = th) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "နောက်ခံ ${(config.backgroundOpacity * 100).toInt()}%",
                value = config.backgroundOpacity,
                range = 0f..0.85f,
                onValueChange = { op -> onUpdate { it.copy(backgroundOpacity = op) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "ကြား ${String.format(Locale.US, "%.1fx", config.lineSpacingMultiplier)}",
                value = config.lineSpacingMultiplier,
                range = 1.0f..1.6f,
                onValueChange = { ls -> onUpdate { it.copy(lineSpacingMultiplier = ls) } },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 6: Max width inline
        CompactSlider(
            label = "စာကြောင်းအကျယ်ဆုံး ${(config.maxWidthFraction * 100).toInt()}%",
            value = config.maxWidthFraction,
            range = 0.50f..0.94f,
            onValueChange = { mw -> onUpdate { it.copy(maxWidthFraction = mw) } }
        )
    }
}

@Composable
private fun BlurControlsPanel(
    config: BlurOverlayConfig,
    onUpdate: ((BlurOverlayConfig) -> BlurOverlayConfig) -> Unit
) {
    // ALL Blur controls visible immediately — ZERO hidden/collapsible toggles
    Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "မူရင်းစာတန်း Blur (Preview ပေါ်ဆွဲရွှေ့နိုင်)",
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            MiniToggleChip(
                label = if (config.enabled) "ဖွင့်ထား" else "ပိတ်ထား",
                checked = config.enabled,
                onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } }
            )
        }

        // Row 1: 3 columns (Y, X, Opacity)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactSlider(
                label = "Y ${(config.centerY * 100).toInt()}%",
                value = config.centerY,
                range = 0.08f..0.94f,
                onValueChange = { y ->
                    val halfH = config.heightFraction / 2f
                    onUpdate { it.copy(centerY = y.coerceIn(halfH, 1f - halfH)) }
                },
                tag = "blur_vertical_slider",
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "X ${(config.centerX * 100).toInt()}%",
                value = config.centerX,
                range = 0.12f..0.88f,
                onValueChange = { x ->
                    val halfW = config.widthFraction / 2f
                    onUpdate { it.copy(centerX = x.coerceIn(halfW, 1f - halfW)) }
                },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "အမှောင် ${(config.opacity * 100).toInt()}%",
                value = config.opacity,
                range = 0.10f..0.95f,
                onValueChange = { op -> onUpdate { it.copy(opacity = op) } },
                tag = "blur_opacity_slider",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: 4 columns (Width, Height, Frost, Corner)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactSlider(
                label = "ကျယ် ${(config.widthFraction * 100).toInt()}%",
                value = config.widthFraction,
                range = 0.20f..1.0f,
                onValueChange = { w ->
                    val halfW = w / 2f
                    onUpdate { it.copy(widthFraction = w, centerX = it.centerX.coerceIn(halfW, 1f - halfW)) }
                },
                tag = "blur_width_slider",
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "မြင့် ${(config.heightFraction * 100).toInt()}%",
                value = config.heightFraction,
                range = 0.04f..0.38f,
                onValueChange = { h ->
                    val halfH = h / 2f
                    onUpdate { it.copy(heightFraction = h, centerY = it.centerY.coerceIn(halfH, 1f - halfH)) }
                },
                tag = "blur_height_slider",
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "Blur ${(config.frostIntensity * 100).toInt()}%",
                value = config.frostIntensity,
                range = 0.20f..1.0f,
                onValueChange = { f -> onUpdate { it.copy(frostIntensity = f) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "ကွေး ${(config.cornerRadiusFraction * 100).toInt()}%",
                value = config.cornerRadiusFraction,
                range = 0f..0.50f,
                onValueChange = { r -> onUpdate { it.copy(cornerRadiusFraction = r) } },
                modifier = Modifier.weight(1f)
            )
        }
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
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("Ratio & Quality", style = MaterialTheme.typography.labelMedium, color = NeonCyan, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            VideoAspectRatioOption.entries.forEach { option ->
                FilterChip(
                    selected = aspectRatioOption == option,
                    onClick = { onUpdate(option, qualityOption) },
                    label = { Text(option.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) },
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
                    label = { Text(q.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) },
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

    // ALL Watermark controls visible immediately — ZERO hidden/collapsible toggles
    Column(
        modifier = Modifier.padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Row 1: Compact Text Watermark input + Circular Logo picker side-by-side
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = config.text,
                onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
                label = { Text("Watermark စာ", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.labelMedium.copy(color = TextWhite),
                shape = RoundedCornerShape(8.dp),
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
                    .size(36.dp)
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
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Button(
                onClick = onPickLogo,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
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

        // Row 2: All Colors, Weights, Outline, Shadow & Logo On/Off visible together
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

        // Row 3: All Sliders compactly in one tight row (2 or 4 columns)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CompactSlider(
                label = "စာ ${config.fontSizeSp.toInt()}sp",
                value = config.fontSizeSp,
                range = 10f..28f,
                onValueChange = { sz -> onUpdate { it.copy(fontSizeSp = sz) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "အလင်း ${(config.opacity * 100).toInt()}%",
                value = config.opacity,
                range = 0.20f..1.0f,
                onValueChange = { op -> onUpdate { it.copy(opacity = op) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "Logo ${(config.logoSizeFraction * 100).toInt()}%",
                value = config.logoSizeFraction,
                range = 0.06f..0.24f,
                onValueChange = { sz -> onUpdate { it.copy(logoSizeFraction = sz) } },
                modifier = Modifier.weight(1f)
            )
            CompactSlider(
                label = "L.အလင်း ${(config.logoOpacity * 100).toInt()}%",
                value = config.logoOpacity,
                range = 0.20f..1.0f,
                onValueChange = { op -> onUpdate { it.copy(logoOpacity = op) } },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 4: Both 9-Position Grids side-by-side (inside active Video Ratio bounds)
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
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, OutlineCyanSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 3.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(0.dp)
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
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) ElectricBlue else DeepNavy)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 0.8.dp,
                                        color = if (isSelected) NeonCyan else OutlineCyanGlow.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(6.dp)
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
                .padding(horizontal = 7.dp, vertical = 3.dp),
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
                .size(22.dp)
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

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    tag: String? = null
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = SoftBlueText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .height(22.dp)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier),
            colors = SliderDefaults.colors(
                thumbColor = NeonCyan,
                activeTrackColor = ElectricBlue
            )
        )
    }
}
