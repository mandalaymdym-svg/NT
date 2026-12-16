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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.BrandingWatermark
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VolumeDown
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.LogoConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.MyanmarFont
import com.example.ui.theme.OutlineSkySoft
import com.example.ui.theme.OutlineSkySubtle
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyPrimaryContainer
import com.example.ui.theme.SkyPrimaryDeep
import com.example.ui.theme.SkySecondary
import com.example.ui.theme.StudioIceCanvas
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs

@Composable
fun StudioHomeScreen(
    uiState: StudioUiState,
    apiSettings: ApiSettings,
    onVideoPicked: (Uri) -> Unit,
    onLogoPicked: (Uri) -> Unit,
    onSelectTab: (StudioToolTab) -> Unit,
    onUpdateSubtitle: ((SubtitleConfig) -> SubtitleConfig) -> Unit,
    onUpdateBlur: ((BlurOverlayConfig) -> BlurOverlayConfig) -> Unit,
    onUpdateLogo: ((LogoConfig) -> LogoConfig) -> Unit,
    onUpdateWatermark: ((WatermarkConfig) -> WatermarkConfig) -> Unit,
    onUpdateOriginalAudioMix: (Float) -> Unit,
    onOpenSettings: () -> Unit,
    onResumeActiveJob: () -> Unit,
    onStartPipeline: () -> Unit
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

    Scaffold(
        containerColor = StudioIceCanvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(listOf(SkyPrimary, SkyPrimaryDeep))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "NauntToe AI Movie Recap Studio",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "AssemblyAI • Groq • ${apiSettings.effectiveTtsMode().shortLabel} (Female)",
                                style = MaterialTheme.typography.labelSmall,
                                color = SkyPrimaryDeep,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(12.dp),
                        color = SkyPrimaryContainer,
                        border = BorderStroke(1.dp, OutlineSkySoft),
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Open API & Voice Settings",
                                tint = SkyPrimaryDeep,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "API Keys",
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyPrimaryDeep,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (uiState.hasRecoverableJob) {
                        OutlinedButton(
                            onClick = onResumeActiveJob,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OutlineSkySoft),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(38.dp)
                                .testTag("resume_job_button")
                        ) {
                            Icon(Icons.Rounded.History, contentDescription = null, tint = SkyPrimaryDeep, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (uiState.isProcessing) "View Active Processing Job" else "Open Last Recap Export",
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyPrimaryDeep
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SkyPrimary,
                            disabledContainerColor = SkyPrimaryContainer
                        )
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.videoMeta == null) {
                                "Select a Video to Start Processing"
                            } else {
                                "Start Processing (${formatMs(uiState.videoMeta.durationMs)} • 1080p MP4)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // PINNED STICKY LIVE PREVIEW AT TOP — Never scrolls away or gets covered!
            LivePreviewStage(
                videoMeta = uiState.videoMeta,
                isUploadingVideo = uiState.isUploadingVideo,
                uploadProgress = uiState.uploadProgress,
                activeToolTab = uiState.activeToolTab,
                subtitleConfig = uiState.overlayConfig.subtitleConfig,
                blurConfig = uiState.overlayConfig.blurConfig,
                logoConfig = uiState.overlayConfig.logoConfig,
                watermarkConfig = uiState.overlayConfig.watermarkConfig,
                sampleSubtitleText = "ဒီဇာတ်လမ်းလေးရဲ့ အလှည့်အပြောင်းက တကယ်ကို စိတ်ဝင်စားစရာပါ...",
                onUploadClick = launchVideoPick,
                onBlurDragged = { cx, cy -> onUpdateBlur { it.copy(centerX = cx, centerY = cy) } },
                onBlurResized = { w, h -> onUpdateBlur { it.copy(widthFraction = w, heightFraction = h) } },
                onLogoDragged = { x, y -> onUpdateLogo { it.copy(xFraction = x, yFraction = y) } },
                onWatermarkDragged = { x, y -> onUpdateWatermark { it.copy(xFraction = x, yFraction = y) } }
            )

            HorizontalDivider(color = OutlineSkySoft)

            // INDEPENDENTLY SCROLLABLE DECK BELOW STICKY PREVIEW
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // EXACTLY FOUR CUSTOMIZATION CARDS (2x2 Grid)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioToolCard(
                            title = StudioToolTab.SUBTITLE.title,
                            subtitle = StudioToolTab.SUBTITLE.subtitle,
                            icon = Icons.Rounded.Subtitles,
                            selected = uiState.activeToolTab == StudioToolTab.SUBTITLE,
                            onClick = { onSelectTab(StudioToolTab.SUBTITLE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_subtitles")
                        )
                        StudioToolCard(
                            title = StudioToolTab.BLUR.title,
                            subtitle = StudioToolTab.BLUR.subtitle,
                            icon = Icons.Rounded.BlurOn,
                            selected = uiState.activeToolTab == StudioToolTab.BLUR,
                            onClick = { onSelectTab(StudioToolTab.BLUR) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_blur")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioToolCard(
                            title = StudioToolTab.LOGO.title,
                            subtitle = StudioToolTab.LOGO.subtitle,
                            icon = Icons.Rounded.Image,
                            selected = uiState.activeToolTab == StudioToolTab.LOGO,
                            onClick = { onSelectTab(StudioToolTab.LOGO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_logo")
                        )
                        StudioToolCard(
                            title = StudioToolTab.WATERMARK.title,
                            subtitle = StudioToolTab.WATERMARK.subtitle,
                            icon = Icons.Rounded.BrandingWatermark,
                            selected = uiState.activeToolTab == StudioToolTab.WATERMARK,
                            onClick = { onSelectTab(StudioToolTab.WATERMARK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tile_watermark")
                        )
                    }
                }

                // Active Customization Panel (Live Synchronization without Save button)
                AnimatedVisibility(visible = uiState.activeToolTab != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, OutlineSkySoft),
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
                            StudioToolTab.LOGO -> LogoControlsPanel(
                                config = uiState.overlayConfig.logoConfig,
                                onPickLogo = {
                                    logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onUpdate = onUpdateLogo
                            )
                            StudioToolTab.WATERMARK -> WatermarkControlsPanel(
                                config = uiState.overlayConfig.watermarkConfig,
                                onUpdate = onUpdateWatermark
                            )
                            null -> Unit
                        }
                    }
                }

                // Original Audio Mix Level Card (BGM & Source Audio Balance)
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OutlineSkySubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.VolumeDown, contentDescription = null, tint = SkyPrimaryDeep, modifier = Modifier.size(18.dp))
                                Text("Original Movie Audio / BGM Level", style = MaterialTheme.typography.labelLarge)
                            }
                            Text(
                                text = "${(uiState.overlayConfig.originalAudioMixLevel * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyPrimaryDeep,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = uiState.overlayConfig.originalAudioMixLevel,
                            onValueChange = onUpdateOriginalAudioMix,
                            valueRange = 0f..0.5f,
                            modifier = Modifier
                                .height(28.dp)
                                .testTag("original_audio_mix_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = SkyPrimary,
                                activeTrackColor = SkyPrimary
                            )
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun StudioToolCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(62.dp),
        shape = RoundedCornerShape(15.dp),
        shadowElevation = if (selected) 3.dp else 1.dp,
        color = if (selected) SkyPrimaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) SkyPrimary else OutlineSkySoft
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) SkyPrimary else SkyPrimaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) Color.White else SkyPrimaryDeep,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) SkyPrimaryDeep else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
        0xFF38BDF8.toInt(),
        0xFFFB7185.toInt(),
        0xFF4ADE80.toInt(),
        0xFF0F172A.toInt()
    )
    val outlineColors = listOf(
        0xFF000000.toInt(),
        0xFF0C4A6E.toInt(),
        0xFF881337.toInt(),
        0xFFFFFFFF.toInt(),
        0x00000000
    )

    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Card 1 — Subtitle Style (Myanmar Unicode)", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryDeep)

        Text("Text Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            textColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.textColorArgb == argb,
                    onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                )
            }
        }

        Text("Outline / Stroke Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            outlineColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.outlineColorArgb == argb,
                    onClick = { onUpdate { it.copy(outlineColorArgb = argb) } }
                )
            }
        }

        Text("Font Family (Unicode)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SubtitleFontFamily.entries.forEach { ff ->
                FilterChip(
                    selected = config.fontFamily == ff,
                    onClick = { onUpdate { it.copy(fontFamily = ff) } },
                    label = { Text(ff.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SkyPrimaryContainer)
                )
            }
        }

        Text("Text Alignment", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubtitleTextAlign.entries.forEach { align ->
                FilterChip(
                    selected = config.textAlignment == align,
                    onClick = { onUpdate { it.copy(textAlignment = align) } },
                    label = { Text(align.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SkyPrimaryContainer)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Bold Text", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.isBold,
                onCheckedChange = { bold -> onUpdate { it.copy(isBold = bold) } }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Drop Shadow", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.shadowEnabled,
                onCheckedChange = { sh -> onUpdate { it.copy(shadowEnabled = sh) } }
            )
        }

        LabeledSlider(
            label = "Vertical Position: ${(config.verticalPosition * 100).toInt()}%",
            value = config.verticalPosition,
            range = 0.08f..0.92f,
            onValueChange = { pos -> onUpdate { it.copy(verticalPosition = pos) } },
            tag = "subtitle_vertical_slider"
        )

        LabeledSlider(
            label = "Horizontal Position: ${(config.horizontalPosition * 100).toInt()}%",
            value = config.horizontalPosition,
            range = 0.20f..0.80f,
            onValueChange = { pos -> onUpdate { it.copy(horizontalPosition = pos) } }
        )

        LabeledSlider(
            label = "Font Size: ${config.fontSizeSp.toInt()} sp",
            value = config.fontSizeSp,
            range = 14f..36f,
            onValueChange = { sz -> onUpdate { it.copy(fontSizeSp = sz) } },
            tag = "subtitle_size_slider"
        )

        LabeledSlider(
            label = "Outline Thickness: ${config.outlineThickness.toInt()} px",
            value = config.outlineThickness,
            range = 1f..12f,
            onValueChange = { th -> onUpdate { it.copy(outlineThickness = th) } }
        )

        LabeledSlider(
            label = "Background Opacity: ${(config.backgroundOpacity * 100).toInt()}%",
            value = config.backgroundOpacity,
            range = 0f..0.85f,
            onValueChange = { op -> onUpdate { it.copy(backgroundOpacity = op) } }
        )

        LabeledSlider(
            label = "Line Spacing: ${String.format(java.util.Locale.US, "%.2fx", config.lineSpacingMultiplier)}",
            value = config.lineSpacingMultiplier,
            range = 1.0f..1.6f,
            onValueChange = { ls -> onUpdate { it.copy(lineSpacingMultiplier = ls) } }
        )

        LabeledSlider(
            label = "Maximum Line Width: ${(config.maxWidthFraction * 100).toInt()}%",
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
    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Card 2 — Original Subtitle Blur", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryDeep)
                Text(
                    "Drag or resize handles on preview • Soft translucent blur",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } }
            )
        }

        LabeledSlider(
            label = "Vertical Position: ${(config.centerY * 100).toInt()}%",
            value = config.centerY,
            range = 0.08f..0.94f,
            onValueChange = { y ->
                val halfH = config.heightFraction / 2f
                onUpdate { it.copy(centerY = y.coerceIn(halfH, 1f - halfH)) }
            },
            tag = "blur_vertical_slider"
        )

        LabeledSlider(
            label = "Horizontal Position: ${(config.centerX * 100).toInt()}%",
            value = config.centerX,
            range = 0.12f..0.88f,
            onValueChange = { x ->
                val halfW = config.widthFraction / 2f
                onUpdate { it.copy(centerX = x.coerceIn(halfW, 1f - halfW)) }
            }
        )

        LabeledSlider(
            label = "Region Width: ${(config.widthFraction * 100).toInt()}%",
            value = config.widthFraction,
            range = 0.20f..1.0f,
            onValueChange = { w ->
                val halfW = w / 2f
                onUpdate { it.copy(widthFraction = w, centerX = it.centerX.coerceIn(halfW, 1f - halfW)) }
            },
            tag = "blur_width_slider"
        )

        LabeledSlider(
            label = "Region Height: ${(config.heightFraction * 100).toInt()}%",
            value = config.heightFraction,
            range = 0.04f..0.38f,
            onValueChange = { h ->
                val halfH = h / 2f
                onUpdate { it.copy(heightFraction = h, centerY = it.centerY.coerceIn(halfH, 1f - halfH)) }
            },
            tag = "blur_height_slider"
        )

        LabeledSlider(
            label = "Blur Opacity: ${(config.opacity * 100).toInt()}%",
            value = config.opacity,
            range = 0.10f..0.95f,
            onValueChange = { op -> onUpdate { it.copy(opacity = op) } },
            tag = "blur_opacity_slider"
        )

        LabeledSlider(
            label = "Blur Intensity: ${(config.frostIntensity * 100).toInt()}%",
            value = config.frostIntensity,
            range = 0.20f..1.0f,
            onValueChange = { f -> onUpdate { it.copy(frostIntensity = f) } }
        )

        LabeledSlider(
            label = "Rounded Edge & Feathering: ${(config.cornerRadiusFraction * 100).toInt()}%",
            value = config.cornerRadiusFraction,
            range = 0f..0.50f,
            onValueChange = { r -> onUpdate { it.copy(cornerRadiusFraction = r) } }
        )
    }
}

@Composable
private fun LogoControlsPanel(
    config: LogoConfig,
    onPickLogo: () -> Unit,
    onUpdate: ((LogoConfig) -> LogoConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Card 3 — Circular Logo Image", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryDeep)
                Text(
                    "Supports transparent PNG • Drag directly on preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { onUpdate { it.copy(xFraction = 0.14f, yFraction = 0.10f) } },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset logo position", tint = SkyPrimaryDeep)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickLogo,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary),
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .testTag("pick_logo_button")
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (config.imageUri == null) "Upload Logo Image" else "Change Logo")
            }
            if (config.imageUri != null) {
                OutlinedButton(
                    onClick = { onUpdate { it.copy(imageUri = null) } },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlineSkySoft),
                    modifier = Modifier.height(42.dp)
                ) {
                    Text("Remove", color = SkyPrimaryDeep)
                }
            }
        }

        LabeledSlider(
            label = "Logo Size: ${(config.sizeFraction * 100).toInt()}%",
            value = config.sizeFraction,
            range = 0.07f..0.30f,
            onValueChange = { sz -> onUpdate { it.copy(sizeFraction = sz) } },
            tag = "logo_size_slider"
        )

        LabeledSlider(
            label = "Logo Opacity: ${(config.opacity * 100).toInt()}%",
            value = config.opacity,
            range = 0.15f..1.0f,
            onValueChange = { op -> onUpdate { it.copy(opacity = op) } },
            tag = "logo_opacity_slider"
        )

        LabeledSlider(
            label = "Horizontal Position: ${(config.xFraction * 100).toInt()}%",
            value = config.xFraction,
            range = 0.08f..0.92f,
            onValueChange = { x -> onUpdate { it.copy(xFraction = x) } }
        )

        LabeledSlider(
            label = "Vertical Position: ${(config.yFraction * 100).toInt()}%",
            value = config.yFraction,
            range = 0.06f..0.94f,
            onValueChange = { y -> onUpdate { it.copy(yFraction = y) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatermarkControlsPanel(
    config: WatermarkConfig,
    onUpdate: ((WatermarkConfig) -> WatermarkConfig) -> Unit
) {
    val wmColors = listOf(
        0xFFFFFFFF.toInt(),
        0xFFFFE066.toInt(),
        0xFF38BDF8.toInt(),
        0xFFFB7185.toInt(),
        0xFF0F172A.toInt()
    )

    Column(
        modifier = Modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Card 4 — Watermark", style = MaterialTheme.typography.titleSmall, color = SkyPrimaryDeep)
                Text(
                    "Drag directly on preview or use position sliders",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { onUpdate { it.copy(xFraction = 0.76f, yFraction = 0.10f) } },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset watermark position", tint = SkyPrimaryDeep)
            }
        }

        OutlinedTextField(
            value = config.text,
            onValueChange = { txt -> onUpdate { it.copy(text = txt) } },
            label = { Text("Watermark Name / Text") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("watermark_name_input")
        )

        Text("Text Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            wmColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.textColorArgb == argb,
                    onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                )
            }
        }

        Text("Font Weight", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WatermarkFontWeight.entries.forEach { w ->
                FilterChip(
                    selected = config.fontWeight == w,
                    onClick = { onUpdate { it.copy(fontWeight = w) } },
                    label = { Text(w.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SkyPrimaryContainer)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Outline", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.outlineEnabled,
                onCheckedChange = { on -> onUpdate { it.copy(outlineEnabled = on) } }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Shadow", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.shadowEnabled,
                onCheckedChange = { on -> onUpdate { it.copy(shadowEnabled = on) } }
            )
        }

        LabeledSlider(
            label = "Font Size: ${config.fontSizeSp.toInt()} sp",
            value = config.fontSizeSp,
            range = 10f..28f,
            onValueChange = { sz -> onUpdate { it.copy(fontSizeSp = sz) } }
        )

        LabeledSlider(
            label = "Opacity: ${(config.opacity * 100).toInt()}%",
            value = config.opacity,
            range = 0.20f..1.0f,
            onValueChange = { op -> onUpdate { it.copy(opacity = op) } }
        )

        LabeledSlider(
            label = "Horizontal Position: ${(config.xFraction * 100).toInt()}%",
            value = config.xFraction,
            range = 0.08f..0.92f,
            onValueChange = { x -> onUpdate { it.copy(xFraction = x) } }
        )

        LabeledSlider(
            label = "Vertical Position: ${(config.yFraction * 100).toInt()}%",
            value = config.yFraction,
            range = 0.05f..0.95f,
            onValueChange = { y -> onUpdate { it.copy(yFraction = y) } }
        )
    }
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
            .size(32.dp)
            .clip(CircleShape)
            .background(if (isTransparent) MaterialTheme.colorScheme.surfaceContainerHighest else Color(colorArgb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) SkyPrimaryDeep else OutlineSkySoft,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isTransparent) {
            Text("Ø", style = MaterialTheme.typography.labelSmall, color = SkyPrimaryDeep)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    tag: String? = null
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .height(28.dp)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier),
            colors = SliderDefaults.colors(
                thumbColor = SkyPrimary,
                activeTrackColor = SkyPrimary
            )
        )
    }
}
