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
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import com.example.model.EdgeVoiceCatalog
import com.example.model.EnglishAccent
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.StudioToolTab
import com.example.model.TtsProviderMode
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.MyanmarFont
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs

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
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(listOf(CoralAccent, CyanSecondary))
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "NT Recap Studio",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${apiSettings.effectiveTtsMode().shortLabel} • ${apiSettings.englishAccent.localeCode} & my-MM • ${apiSettings.voiceGender.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("open_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Open API Settings",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Button(
                    onClick = onStartPipeline,
                    enabled = uiState.videoMeta != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .height(46.dp)
                        .testTag("start_recap_button"),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (uiState.videoMeta == null) {
                            "Upload a Video to Start"
                        } else {
                            "Start (${formatMs(uiState.videoMeta.durationMs)} Full Export)"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // PINNED / STICKY 9:16 Video Preview at Top — never scrolls off screen!
            LivePreviewStage(
                videoMeta = uiState.videoMeta,
                subtitleConfig = uiState.subtitleConfig,
                blurConfig = uiState.blurConfig,
                logoConfig = uiState.logoConfig,
                watermarkConfig = uiState.watermarkConfig,
                sampleSubtitleText = "ဒီဇာတ်လမ်းလေးရဲ့ အဖြစ်အပျက်က တကယ်ကို စိတ်ဝင်စားစရာပါ...",
                onUploadClick = launchVideoPick,
                onLogoDragged = { x, y -> onUpdateLogo { it.copy(xFraction = x, yFraction = y) } },
                onWatermarkDragged = { x, y -> onUpdateWatermark { it.copy(xFraction = x, yFraction = y) } }
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            // SCROLLABLE Tools & Controls Deck below the Sticky Preview
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 4 Compact Interactive Tool Tiles (2x2 Grid)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StudioToolTile(
                            title = StudioToolTab.KEY_SWITCH.titleMm,
                            subtitle = "${apiSettings.sttEngine.label} • ${apiSettings.effectiveTtsMode().shortLabel}",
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

                // Expanded Live Customization Panel
                AnimatedVisibility(visible = uiState.activeToolTab != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp),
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

                Spacer(Modifier.height(4.dp))
            }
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
        modifier = modifier.height(58.dp),
        shape = RoundedCornerShape(13.dp),
        color = if (selected) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outline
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
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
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
        0xFFFFFFFF.toInt(),
        0xFFFFE066.toInt(),
        0xFF00E5FF.toInt(),
        0xFFFF4D6D.toInt(),
        0xFF4ADE80.toInt(),
        0xFFF472B6.toInt()
    )
    val outlineColors = listOf(
        0xFF000000.toInt(),
        0xFF0F172A.toInt(),
        0xFF991B1B.toInt(),
        0xFF4C1D95.toInt(),
        0xFFFFFFFF.toInt(),
        0x00000000
    )

    Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("စာတန်းထိုးအရောင် & စတိုင် (Live)", style = MaterialTheme.typography.titleSmall)

        Text("Text Color (စာသားအရောင်)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            textColors.forEach { argb ->
                ColorSwatchCircle(
                    colorArgb = argb,
                    selected = config.textColorArgb == argb,
                    onClick = { onUpdate { it.copy(textColorArgb = argb) } }
                )
            }
        }

        Text("Outline Color (အနားကွပ်အရောင်)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("မူရင်းစာတန်းဝါး (Frosted Blur)", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Translucent frosted glass blur — not solid black",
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
            label = "Height (အသေး/အကျယ်): ${(config.heightFraction * 100).toInt()}%",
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
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Quick Key & Engine Switch", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(9.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Edit Keys", style = MaterialTheme.typography.labelSmall)
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = CoralAccent, modifier = Modifier.size(15.dp))
                Text(
                    text = "Voice Routing: ${apiSettings.effectiveTtsMode().label} • ${apiSettings.voiceGender.label} • ${apiSettings.englishAccent.localeCode} & my-MM",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Text("TTS Provider Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TtsProviderMode.entries.forEach { mode ->
                FilterChip(
                    selected = apiSettings.ttsProviderMode == mode,
                    onClick = {
                        onQuickSwitch {
                            it.copy(
                                ttsProviderMode = mode,
                                voiceEngine = if (mode == TtsProviderMode.EDGE_TTS_ONLY) VoiceEngine.EDGE_TTS_UNIVERSAL else VoiceEngine.ELEVENLABS,
                                edgeTtsUniversalEnabled = if (mode == TtsProviderMode.EDGE_TTS_ONLY) true else it.edgeTtsUniversalEnabled
                            )
                        }
                    },
                    label = { Text(mode.shortLabel, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Text("Voice Gender & Accent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            VoiceGender.entries.forEach { g ->
                FilterChip(
                    selected = apiSettings.voiceGender == g,
                    onClick = {
                        onQuickSwitch {
                            it.copy(
                                voiceGender = g,
                                selectedEnglishVoiceId = EdgeVoiceCatalog.defaultEnglishVoice(it.englishAccent, g).id,
                                selectedMyanmarVoiceId = EdgeVoiceCatalog.defaultMyanmarVoice(g).id
                            )
                        }
                    },
                    label = { Text(g.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
            EnglishAccent.entries.forEach { acc ->
                FilterChip(
                    selected = apiSettings.englishAccent == acc,
                    onClick = {
                        onQuickSwitch {
                            it.copy(
                                englishAccent = acc,
                                selectedEnglishVoiceId = EdgeVoiceCatalog.defaultEnglishVoice(acc, it.voiceGender).id
                            )
                        }
                    },
                    label = { Text(acc.localeCode, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Text("Groq Active Key (2 Keys)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = apiSettings.activeGroqIndex == 1,
                onClick = { onQuickSwitch { it.copy(activeGroqIndex = 1) } },
                label = { Text(if (apiSettings.groqKey1.isNotBlank()) "Groq #1 (Ready)" else "Groq #1 (Empty)", style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = apiSettings.activeGroqIndex == 2,
                onClick = { onQuickSwitch { it.copy(activeGroqIndex = 2) } },
                label = { Text(if (apiSettings.groqKey2.isNotBlank()) "Groq #2 (Ready)" else "Groq #2 (Empty)", style = MaterialTheme.typography.labelSmall) }
            )
        }

        Text("Speech-to-Text", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SttEngine.entries.forEach { engine ->
                FilterChip(
                    selected = apiSettings.sttEngine == engine,
                    onClick = { onQuickSwitch { it.copy(sttEngine = engine) } },
                    label = { Text(engine.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Text("Translation & Hashtags AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LlmEngine.entries.forEach { engine ->
                FilterChip(
                    selected = apiSettings.llmEngine == engine,
                    onClick = { onQuickSwitch { it.copy(llmEngine = engine) } },
                    label = { Text(engine.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Text("ElevenLabs Active Key", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = apiSettings.activeElevenLabsIndex == 1,
                onClick = { onQuickSwitch { it.copy(activeElevenLabsIndex = 1) } },
                label = { Text(if (apiSettings.elevenLabsKey1.isNotBlank()) "11Labs #1 (Ready)" else "11Labs #1 (Empty)", style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = apiSettings.activeElevenLabsIndex == 2,
                onClick = { onQuickSwitch { it.copy(activeElevenLabsIndex = 2) } },
                label = { Text(if (apiSettings.elevenLabsKey2.isNotBlank()) "11Labs #2 (Ready)" else "11Labs #2 (Empty)", style = MaterialTheme.typography.labelSmall) }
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
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Circular Logo & Watermark", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Drag logo & watermark directly on top preview",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )
            }
            IconButton(
                onClick = {
                    onUpdateLogo { it.copy(xFraction = 0.14f, yFraction = 0.10f) }
                    onUpdateWatermark { it.copy(xFraction = 0.78f, yFraction = 0.10f) }
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset positions", modifier = Modifier.size(18.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onPickLogo,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    if (logoConfig.imageUri == null) "Pick Circular Logo" else "Change Logo",
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (logoConfig.imageUri != null) {
                OutlinedButton(
                    onClick = { onUpdateLogo { it.copy(imageUri = null) } },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("Clear", style = MaterialTheme.typography.labelMedium)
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
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("watermark_name_input")
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            .size(30.dp)
            .clip(CircleShape)
            .background(if (isTransparent) MaterialTheme.colorScheme.surfaceContainerHighest else Color(colorArgb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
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
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(28.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
