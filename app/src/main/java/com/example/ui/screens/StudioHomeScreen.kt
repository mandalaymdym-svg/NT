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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.StudioToolTab
import com.example.model.VoiceEngine
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.MyanmarFont
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioHomeScreen(
    uiState: StudioUiState,
    apiSettings: ApiSettings,
    onVideoPicked: (Uri) -> Unit,
    onLogoPicked: (Uri) -> Unit,
    onSelectTab: (StudioToolTab) -> Unit,
    onUpdateSubtitle: ((com.example.model.SubtitleConfig) -> com.example.model.SubtitleConfig) -> Unit,
    onUpdateBlur: ((com.example.model.BlurOverlayConfig) -> com.example.model.BlurOverlayConfig) -> Unit,
    onUpdateLogo: ((com.example.model.LogoConfig) -> com.example.model.LogoConfig) -> Unit,
    onUpdateWatermark: ((com.example.model.WatermarkConfig) -> com.example.model.WatermarkConfig) -> Unit,
    onQuickSwitchApi: ((ApiSettings) -> ApiSettings) -> Unit,
    onOpenSettings: () -> Unit,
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
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(listOf(CoralAccent, CyanSecondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "NT Recap Studio",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "9:16 Burmese Recap • 25yo Female Voiceover",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open API Settings"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Button(
                        onClick = onStartPipeline,
                        enabled = uiState.videoMeta != null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("start_recap_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (uiState.videoMeta == null) {
                                "Upload a Video to Start"
                            } else {
                                "Start (${formatMs(uiState.videoMeta.durationMs)} Full Export)"
                            },
                            style = MaterialTheme.typography.titleMedium,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Video Action Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.videoMeta?.displayName ?: "No video selected",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (uiState.videoMeta != null) {
                            "${uiState.videoMeta.width}x${uiState.videoMeta.height} • Full ${formatMs(uiState.videoMeta.durationMs)}"
                        } else {
                            "Select video for live 9:16 preview"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = launchVideoPick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("change_video_button")
                ) {
                    Icon(
                        Icons.Rounded.UploadFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.videoMeta == null) "Upload Video" else "Change Video")
                }
            }

            // 9:16 Live Preview Stage
            LivePreviewStage(
                videoMeta = uiState.videoMeta,
                activeToolTab = uiState.activeToolTab,
                subtitleConfig = uiState.subtitleConfig,
                blurConfig = uiState.blurConfig,
                logoConfig = uiState.logoConfig,
                watermarkConfig = uiState.watermarkConfig,
                sampleSubtitleText = "ဒီဇာတ်လမ်းလေးရဲ့ အဖြစ်အပျက်က တကယ်ကို စိတ်ဝင်စားစရာပါ...",
                onUploadClick = launchVideoPick,
                onBlurDragged = { y -> onUpdateBlur { it.copy(centerY = y) } },
                onLogoDragged = { x, y -> onUpdateLogo { it.copy(xFraction = x, yFraction = y) } },
                onWatermarkDragged = { x, y -> onUpdateWatermark { it.copy(xFraction = x, yFraction = y) } }
            )

            // 4 Interactive Tool Tiles below Preview (2x2 Deck)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioToolTile(
                        title = StudioToolTab.SUBTITLE.titleMm,
                        subtitle = "Color, Outline & Pos",
                        icon = Icons.Rounded.Subtitles,
                        selected = uiState.activeToolTab == StudioToolTab.SUBTITLE,
                        accentColor = CoralAccent,
                        onClick = { onSelectTab(StudioToolTab.SUBTITLE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_subtitles")
                    )
                    StudioToolTile(
                        title = StudioToolTab.BLUR.titleMm,
                        subtitle = "Frosted Translucent",
                        icon = Icons.Rounded.BlurOn,
                        selected = uiState.activeToolTab == StudioToolTab.BLUR,
                        accentColor = CyanSecondary,
                        onClick = { onSelectTab(StudioToolTab.BLUR) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_blur")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StudioToolTile(
                        title = StudioToolTab.KEY_SWITCH.titleMm,
                        subtitle = "${apiSettings.sttEngine.label} • ${if (apiSettings.voiceEngine == VoiceEngine.ELEVENLABS) "11Labs #${apiSettings.activeElevenLabsIndex}" else "EdgeTTS"}",
                        icon = Icons.Rounded.Key,
                        selected = uiState.activeToolTab == StudioToolTab.KEY_SWITCH,
                        accentColor = AmberGold,
                        onClick = { onSelectTab(StudioToolTab.KEY_SWITCH) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_key_switch")
                    )
                    StudioToolTile(
                        title = StudioToolTab.LOGO_WATERMARK.titleMm,
                        subtitle = "Drag on 9:16 Preview",
                        icon = Icons.Rounded.Image,
                        selected = uiState.activeToolTab == StudioToolTab.LOGO_WATERMARK,
                        accentColor = Color(0xFFA78BFA),
                        onClick = { onSelectTab(StudioToolTab.LOGO_WATERMARK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tile_logo_watermark")
                    )
                }
            }

            // Expanded Live Customization Panel for the Selected Tile
            AnimatedVisibility(visible = uiState.activeToolTab != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    when (uiState.activeToolTab) {
                        StudioToolTab.SUBTITLE -> SubtitleControlsPanel(
                            config = uiState.subtitleConfig,
                            onUpdate = onUpdateSubtitle
                        )
                        StudioToolTab.BLUR -> BlurControlsPanel(
                            config = uiState.blurConfig,
                            onUpdate = onUpdateBlur
                        )
                        StudioToolTab.KEY_SWITCH -> KeySwitchControlsPanel(
                            apiSettings = apiSettings,
                            onQuickSwitch = onQuickSwitchApi,
                            onOpenSettings = onOpenSettings
                        )
                        StudioToolTab.LOGO_WATERMARK -> LogoWatermarkControlsPanel(
                            logoConfig = uiState.logoConfig,
                            watermarkConfig = uiState.watermarkConfig,
                            onPickLogo = {
                                logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onUpdateLogo = onUpdateLogo,
                            onUpdateWatermark = onUpdateWatermark
                        )
                        null -> Unit
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StudioToolTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(74.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = MyanmarFont),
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
    config: com.example.model.SubtitleConfig,
    onUpdate: ((com.example.model.SubtitleConfig) -> com.example.model.SubtitleConfig) -> Unit
) {
    val textColors = listOf(
        0xFFFFFFFF.toInt(), // White
        0xFFFFE066.toInt(), // Gold Yellow
        0xFF00E5FF.toInt(), // Cyan
        0xFFFF4D6D.toInt(), // Coral
        0xFF4ADE80.toInt(), // Mint
        0xFFF472B6.toInt()  // Pink
    )
    val outlineColors = listOf(
        0xFF000000.toInt(), // Black
        0xFF0F172A.toInt(), // Deep Navy
        0xFF991B1B.toInt(), // Dark Crimson
        0xFF4C1D95.toInt(), // Royal Purple
        0xFFFFFFFF.toInt(), // White
        0x00000000          // None
    )

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("စာတန်းထိုးအရောင် & စတိုင် (Live Preview)", style = MaterialTheme.typography.titleSmall)

        Text("Text Color (စာသားအရောင်)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            textColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.textColorArgb == argb,
                    onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                )
            }
        }

        Text("Outline Color (အနားကွပ်အရောင်)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            outlineColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.outlineColorArgb == argb,
                    onClick = { onUpdate { it.copy(outlineColorArgb = argb) } }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Bold Font (စာလုံးအထူ)", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = config.isBold,
                onCheckedChange = { bold -> onUpdate { it.copy(isBold = bold) } }
            )
        }

        LabeledSlider(
            label = "Vertical Position (အပေါ် ↔ အောက်): ${(config.verticalPosition * 100).toInt()}%",
            value = config.verticalPosition,
            range = 0.10f..0.90f,
            onValueChange = { pos -> onUpdate { it.copy(verticalPosition = pos) } }
        )

        LabeledSlider(
            label = "Font Size: ${config.fontSizeSp.toInt()} sp",
            value = config.fontSizeSp,
            range = 14f..34f,
            onValueChange = { sz -> onUpdate { it.copy(fontSizeSp = sz) } }
        )

        LabeledSlider(
            label = "Outline Thickness: ${config.outlineThickness.toInt()} px",
            value = config.outlineThickness,
            range = 1f..12f,
            onValueChange = { th -> onUpdate { it.copy(outlineThickness = th) } }
        )
    }
}

@Composable
private fun BlurControlsPanel(
    config: com.example.model.BlurOverlayConfig,
    onUpdate: ((com.example.model.BlurOverlayConfig) -> com.example.model.BlurOverlayConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("မူရင်းစာတန်းဝါး (Frosted Blur)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Translucent frosted glass blur — never solid black",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } }
            )
        }

        LabeledSlider(
            label = "Up / Down Position (အပေါ် ↔ အောက်): ${(config.centerY * 100).toInt()}%",
            value = config.centerY,
            range = 0.10f..0.94f,
            onValueChange = { y -> onUpdate { it.copy(centerY = y) } }
        )

        LabeledSlider(
            label = "Width (အကျယ်): ${(config.widthFraction * 100).toInt()}%",
            value = config.widthFraction,
            range = 0.25f..1.0f,
            onValueChange = { w -> onUpdate { it.copy(widthFraction = w) } }
        )

        LabeledSlider(
            label = "Height (အထူ/အသေးအကျယ်): ${(config.heightFraction * 100).toInt()}%",
            value = config.heightFraction,
            range = 0.04f..0.35f,
            onValueChange = { h -> onUpdate { it.copy(heightFraction = h) } }
        )

        LabeledSlider(
            label = "Frosted Blur Intensity: ${(config.frostIntensity * 100).toInt()}%",
            value = config.frostIntensity,
            range = 0.20f..1.0f,
            onValueChange = { f -> onUpdate { it.copy(frostIntensity = f) } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeySwitchControlsPanel(
    apiSettings: ApiSettings,
    onQuickSwitch: ((ApiSettings) -> ApiSettings) -> Unit,
    onOpenSettings: () -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Quick Key & Engine Switch", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit Keys", style = MaterialTheme.typography.labelMedium)
            }
        }

        // Fixed 25yo Mature Female Voice Indicator
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(18.dp))
                Text(
                    text = "Voiceover Locked: Mature Female (Age 25)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Text("Groq Active Key (2 Keys)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = apiSettings.activeGroqIndex == 1,
                onClick = { onQuickSwitch { it.copy(activeGroqIndex = 1) } },
                label = { Text(if (apiSettings.groqKey1.isNotBlank()) "Groq #1 (Ready)" else "Groq #1 (Empty)") }
            )
            FilterChip(
                selected = apiSettings.activeGroqIndex == 2,
                onClick = { onQuickSwitch { it.copy(activeGroqIndex = 2) } },
                label = { Text(if (apiSettings.groqKey2.isNotBlank()) "Groq #2 (Ready)" else "Groq #2 (Empty)") }
            )
        }

        Text("Speech-to-Text", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SttEngine.entries.forEach { engine ->
                FilterChip(
                    selected = apiSettings.sttEngine == engine,
                    onClick = { onQuickSwitch { it.copy(sttEngine = engine) } },
                    label = { Text(engine.label) }
                )
            }
        }

        Text("Translation & Hashtags AI", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LlmEngine.entries.forEach { engine ->
                FilterChip(
                    selected = apiSettings.llmEngine == engine,
                    onClick = { onQuickSwitch { it.copy(llmEngine = engine) } },
                    label = { Text(engine.label) }
                )
            }
        }

        Text("Voiceover Key / Engine", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = apiSettings.voiceEngine == VoiceEngine.ELEVENLABS && apiSettings.activeElevenLabsIndex == 1,
                onClick = { onQuickSwitch { it.copy(voiceEngine = VoiceEngine.ELEVENLABS, activeElevenLabsIndex = 1) } },
                label = { Text("ElevenLabs #1") }
            )
            FilterChip(
                selected = apiSettings.voiceEngine == VoiceEngine.ELEVENLABS && apiSettings.activeElevenLabsIndex == 2,
                onClick = { onQuickSwitch { it.copy(voiceEngine = VoiceEngine.ELEVENLABS, activeElevenLabsIndex = 2) } },
                label = { Text("ElevenLabs #2") }
            )
            FilterChip(
                selected = apiSettings.voiceEngine == VoiceEngine.EDGE_TTS_UNIVERSAL,
                onClick = { onQuickSwitch { it.copy(voiceEngine = VoiceEngine.EDGE_TTS_UNIVERSAL, edgeTtsUniversalEnabled = true) } },
                label = { Text("Edge TTS Universal") }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogoWatermarkControlsPanel(
    logoConfig: com.example.model.LogoConfig,
    watermarkConfig: com.example.model.WatermarkConfig,
    onPickLogo: () -> Unit,
    onUpdateLogo: ((com.example.model.LogoConfig) -> com.example.model.LogoConfig) -> Unit,
    onUpdateWatermark: ((com.example.model.WatermarkConfig) -> com.example.model.WatermarkConfig) -> Unit
) {
    val wmColors = listOf(
        0xFFFFFFFF.toInt(),
        0xFFFFE066.toInt(),
        0xFF00E5FF.toInt(),
        0xFFFF4D6D.toInt()
    )

    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Circular Logo & Watermark", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Tip: Drag logo & watermark directly on 9:16 preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )
            }
            IconButton(
                onClick = {
                    onUpdateLogo { it.copy(xFraction = 0.14f, yFraction = 0.10f) }
                    onUpdateWatermark { it.copy(xFraction = 0.78f, yFraction = 0.10f) }
                }
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset positions")
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onPickLogo,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (logoConfig.imageUri == null) "Pick Circular Logo" else "Change Logo")
            }
            if (logoConfig.imageUri != null) {
                OutlinedButton(
                    onClick = { onUpdateLogo { it.copy(imageUri = null) } },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Clear")
                }
            }
        }

        LabeledSlider(
            label = "Logo Size: ${(logoConfig.sizeFraction * 100).toInt()}%",
            value = logoConfig.sizeFraction,
            range = 0.07f..0.28f,
            onValueChange = { sz -> onUpdateLogo { it.copy(sizeFraction = sz) } }
        )

        OutlinedTextField(
            value = watermarkConfig.text,
            onValueChange = { txt -> onUpdateWatermark { it.copy(text = txt) } },
            label = { Text("Watermark Name (နာမည်ပြင်ရန်)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("watermark_name_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            wmColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = watermarkConfig.textColorArgb == argb,
                    onClick = { onUpdateWatermark { it.copy(textColorArgb = argb) } }
                )
            }
        }

        LabeledSlider(
            label = "Watermark Size: ${watermarkConfig.fontSizeSp.toInt()} sp",
            value = watermarkConfig.fontSizeSp,
            range = 10f..26f,
            onValueChange = { sz -> onUpdateWatermark { it.copy(fontSizeSp = sz) } }
        )

        LabeledSlider(
            label = "Watermark Opacity: ${(watermarkConfig.opacity * 100).toInt()}%",
            value = watermarkConfig.opacity,
            range = 0.25f..1.0f,
            onValueChange = { op -> onUpdateWatermark { it.copy(opacity = op) } }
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
            .size(38.dp)
            .clip(CircleShape)
            .background(if (isTransparent) MaterialTheme.colorScheme.surfaceContainerHighest else Color(colorArgb))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) CoralAccent else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (isTransparent) {
            Text("Ø", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
