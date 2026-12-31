package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.ContentTone
import com.example.model.CopyrightSafeConfig
import com.example.model.EdgeVoicePreset
import com.example.model.NaraVoicePreset
import com.example.model.OverlayGridPosition
import com.example.model.StudioToolTab
import com.example.model.SubtitleAnimationStyle
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceEngine
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.components.CinemaChip
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.VoiceEngineTestCard
import com.example.ui.components.cinemaTextFieldColors
import com.example.ui.components.LivePreviewStage
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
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
    onOpenSettings: () -> Unit,
    onResumeActiveJob: () -> Unit,
    onStartPipeline: () -> Unit,
    onLogoPicked: (Uri) -> Unit = {},
    onClearLogo: () -> Unit = {},
    onSelectTone: (ContentTone) -> Unit = {},
    onUpdateCopyrightSafe: ((CopyrightSafeConfig) -> CopyrightSafeConfig) -> Unit = {},
    onSelectVoiceEngine: (VoiceEngine) -> Unit = {},
    onSelectNaraVoicePreset: (NaraVoicePreset) -> Unit = {},
    onSelectEdgeVoicePreset: (EdgeVoicePreset) -> Unit = {},
    onTestVoiceEngine: () -> Unit = {},
    onRetryAlternateVoiceEngine: () -> Unit = onTestVoiceEngine,
    onStopVoiceTest: () -> Unit = {},
    onToggleMultiSpeaker: (Boolean) -> Unit = {},
    onAddBatchVideos: (List<Uri>) -> Unit = {},
    onStartBatchQueue: () -> Unit = {},
    onCancelBatchQueue: () -> Unit = {},
    onRemoveBatchItem: (String) -> Unit = {},
    onClearCompletedBatch: () -> Unit = {},
    onOpenCompletedBatchItem: (com.example.model.BatchQueueItem) -> Unit = {},
    onUpdateProStudio: ((com.example.model.ProStudioConfig) -> com.example.model.ProStudioConfig) -> Unit = {},
    onProBgmPicked: (Uri) -> Unit = {},
    onClearProBgm: () -> Unit = {},
    onAddPronunciationRule: (String, String) -> Unit = { _, _ -> },
    onTogglePronunciationRule: (String) -> Unit = {},
    onRemovePronunciationRule: (String) -> Unit = {},
    onLoadStarterPronunciationRules: () -> Unit = {},
    onIntroClipPicked: (Uri) -> Unit = {},
    onClearIntroClip: () -> Unit = {},
    onOutroClipPicked: (Uri) -> Unit = {},
    onClearOutroClip: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onVideoPicked) }
    )
    val batchVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10),
        onResult = { uris -> if (uris.isNotEmpty()) onAddBatchVideos(uris) }
    )
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onLogoPicked) }
    )
    val bgmAudioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> uri?.let(onProBgmPicked) }
    )
    val introVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onIntroClipPicked) }
    )
    val outroVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let(onOutroClipPicked) }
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

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(DeepNavyElevated)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black,
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.nt_recap_brand_logo),
                                contentDescription = APP_BRAND_NAME,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .testTag("studio_brand_logo")
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = APP_BRAND_NAME,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextWhite,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("studio_brand_text")
                            )
                            Text(
                                text = "${apiSettings.sttEngine.label} • ${apiSettings.llmEngine.label} • ${apiSettings.activeVoiceLabel()}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SoftBlueText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    CinemaIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings ဖွင့်ရန်",
                        onClick = onOpenSettings,
                        testTag = "open_settings_button"
                    )
                }
                CinemaGlowDivider()
            }
        },
        bottomBar = {
            Column(modifier = Modifier.background(DeepNavyElevated)) {
                CinemaGlowDivider()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.hasRecoverableJob) {
                        CinemaSecondaryButton(
                            text = if (uiState.isProcessing) "လက်ရှိလုပ်ဆောင်နေမှု ကြည့်ရန်" else "နောက်ဆုံး MP4 ရလဒ် ကြည့်ရန်",
                            onClick = onResumeActiveJob,
                            icon = Icons.Rounded.History,
                            height = 48.dp,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "resume_job_button"
                        )
                    }

                    val s = com.example.model.AppStrings.of(apiSettings.appLanguage)
                    CinemaPrimaryButton(
                        text = if (uiState.videoMeta == null) {
                            s.selectVideoFirst
                        } else {
                            "${s.startRecap} (${formatMs(uiState.videoMeta.durationMs)} • ${uiState.overlayConfig.qualityOption.label})"
                        },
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
                        icon = Icons.Rounded.AutoAwesome,
                        height = 52.dp,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "start_recap_button"
                    )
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
                onBlurResized = { w, h -> onUpdateBlur { it.copy(widthFraction = w, heightFraction = h) } },
                onBlur2Dragged = { cx, cy -> onUpdateBlur { it.copy(secondaryCenterX = cx, secondaryCenterY = cy) } },
                copyrightSafeConfig = uiState.overlayConfig.copyrightSafeConfig
            )

            CinemaGlowDivider()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val s = com.example.model.AppStrings.of(apiSettings.appLanguage)
                // Compact 4-across tool tabs (Subtitle, Blur, Output, Mark)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        shape = RoundedCornerShape(18.dp),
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
                                copyrightSafeConfig = uiState.overlayConfig.copyrightSafeConfig,
                                onUpdate = onUpdateVideoOutput,
                                onUpdateCopyrightSafe = onUpdateCopyrightSafe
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

                // Translation Tone Selector (applies to AI Burmese movie dialogue translation)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = DarkBlueSurface,
                    border = BorderStroke(1.dp, OutlineCyanSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ဘာသာပြန် လေသံ:",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = SoftBlueText
                        )
                        ContentTone.entries.forEach { tone ->
                            CinemaChip(
                                label = tone.shortLabel,
                                selected = apiSettings.contentTone == tone,
                                onClick = { onSelectTone(tone) },
                                testTag = "studio_tone_${tone.name.lowercase()}"
                            )
                        }
                    }
                }

                // TTS Engine Selector (Nara Mini v1 & Microsoft Edge TTS — Retry switches on failure)
                VoiceEngineTestCard(
                    apiSettings = apiSettings,
                    voiceTestState = uiState.voiceTestState,
                    onSelectVoiceEngine = onSelectVoiceEngine,
                    onSelectNaraPreset = onSelectNaraVoicePreset,
                    onSelectEdgePreset = onSelectEdgeVoicePreset,
                    onToggleMultiSpeaker = onToggleMultiSpeaker,
                    onTestVoice = onTestVoiceEngine,
                    onRetryAlternateEngine = onRetryAlternateVoiceEngine,
                    onStopVoiceTest = onStopVoiceTest
                )

                // Pro Studio Tools (BGM & Auto-Ducking, Silence Trim, Auto-SFX, Pronunciation Dictionary, Intro/Outro)
                com.example.ui.components.ProStudioKitCard(
                    config = uiState.proStudioConfig,
                    onUpdateConfig = onUpdateProStudio,
                    onPickBgmAudio = { bgmAudioPicker.launch(arrayOf("audio/*")) },
                    onClearBgmAudio = onClearProBgm,
                    onAddPronunciationRule = onAddPronunciationRule,
                    onTogglePronunciationRule = onTogglePronunciationRule,
                    onRemovePronunciationRule = onRemovePronunciationRule,
                    onLoadStarterRules = onLoadStarterPronunciationRules,
                    onPickIntroClip = {
                        introVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    onClearIntroClip = onClearIntroClip,
                    onPickOutroClip = {
                        outroVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    onClearOutroClip = onClearOutroClip
                )

                // Batch Queue (Process multiple videos back-to-back)
                com.example.ui.components.BatchQueuePanel(
                    items = uiState.batchQueueItems,
                    isRunning = uiState.isBatchRunning,
                    onAddVideosClick = {
                        batchVideoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onStartBatch = onStartBatchQueue,
                    onCancelBatch = onCancelBatchQueue,
                    onRemoveItem = onRemoveBatchItem,
                    onClearCompleted = onClearCompletedBatch,
                    onOpenCompleted = onOpenCompletedBatchItem
                )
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
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(shape)
            .then(
                if (selected) {
                    Modifier.background(ElectricBlue)
                } else {
                    Modifier
                        .background(Color.White)
                        .border(1.dp, OutlineCyanGlow, shape)
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (selected) Color.White else SoftBlueText,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) Color.White else TextWhite,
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

        // Subtitle Animation Style (Static / Karaoke / Pop-up / Fade)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "အထူးပြုလုပ်ချက် (Animation)",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = SoftBlueText
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SubtitleAnimationStyle.entries.forEach { style ->
                    Box(modifier = Modifier.testTag("subtitle_anim_${style.name.lowercase()}")) {
                        MiniSelectChip(style.label, config.animationStyle == style) {
                            onUpdate { it.copy(animationStyle = style) }
                        }
                    }
                }
            }
            if (config.animationStyle == SubtitleAnimationStyle.KARAOKE_HIGHLIGHT) {
                val highlightColors = listOf(
                    0xFFFFD600.toInt(),
                    0xFF38BDF8.toInt(),
                    0xFF4ADE80.toInt(),
                    0xFFFB7185.toInt()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("Highlight", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                    FlowRow(modifier = Modifier.weight(1f)) {
                        highlightColors.forEach { argb ->
                            ColorSwatchCircle(
                                colorArgb = argb,
                                selected = config.highlightColorArgb == argb,
                                onClick = { onUpdate { it.copy(highlightColorArgb = argb) } }
                            )
                        }
                    }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlurControlsPanel(
    config: BlurOverlayConfig,
    onUpdate: ((BlurOverlayConfig) -> BlurOverlayConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Section 1: Top & Bottom Channel Logo / Watermark Cover
        Text(
            text = "အပေါ်/အောက် Logo & Watermark ဖုံးရန်",
            style = MaterialTheme.typography.labelLarge,
            color = NeonCyan,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "မူရင်း Video ရဲ့ အပေါ်ထိပ်နဲ့ အောက်ဆုံးက သူများ Logo/Watermark ကို လုံးဝဖုံးပေးပါမယ် (NT Recap စာတန်းနဲ့ Logo က အပေါ်ကနေ ဆက်ပေါ်နေပါမယ်)",
            style = MaterialTheme.typography.labelSmall,
            color = SoftBlueText
        )

        // Cover style + quick presets
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MiniToggleChip(
                label = "အမဲရောင်ပိတ်",
                checked = config.edgeMaskSolidBlack,
                onCheckedChange = { onUpdate { it.copy(edgeMaskSolidBlack = true) } },
                modifier = Modifier.testTag("edge_mask_style_solid")
            )
            MiniToggleChip(
                label = "Blur ဖြင့်ဖုံး",
                checked = !config.edgeMaskSolidBlack,
                onCheckedChange = { onUpdate { it.copy(edgeMaskSolidBlack = false) } },
                modifier = Modifier.testTag("edge_mask_style_blur")
            )
            MiniToggleChip(
                label = "နှစ်ဖက် 10%",
                checked = config.topMaskEnabled &&
                    config.bottomMaskEnabled &&
                    (config.clampedTopMaskHeight() * 100).roundToInt() == 10 &&
                    (config.clampedBottomMaskHeight() * 100).roundToInt() == 10,
                onCheckedChange = {
                    onUpdate {
                        it.copy(
                            topMaskEnabled = true,
                            topMaskHeightFraction = 0.10f,
                            bottomMaskEnabled = true,
                            bottomMaskHeightFraction = 0.10f
                        )
                    }
                },
                modifier = Modifier.testTag("edge_mask_preset_10")
            )
            MiniToggleChip(
                label = "နှစ်ဖက် 14%",
                checked = config.topMaskEnabled &&
                    config.bottomMaskEnabled &&
                    (config.clampedTopMaskHeight() * 100).roundToInt() == 14 &&
                    (config.clampedBottomMaskHeight() * 100).roundToInt() == 14,
                onCheckedChange = {
                    onUpdate {
                        it.copy(
                            topMaskEnabled = true,
                            topMaskHeightFraction = 0.14f,
                            bottomMaskEnabled = true,
                            bottomMaskHeightFraction = 0.14f
                        )
                    }
                },
                modifier = Modifier.testTag("edge_mask_preset_14")
            )
            MiniToggleChip(
                label = "အကုန်ပိတ်",
                checked = !config.hasAnyEdgeMask,
                onCheckedChange = {
                    onUpdate { it.copy(topMaskEnabled = false, bottomMaskEnabled = false) }
                },
                modifier = Modifier.testTag("edge_mask_preset_off")
            )
        }

        // Top Edge Cover Control
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (config.topMaskEnabled) NeonCyan.copy(alpha = 0.8f) else OutlineCyanGlow.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (config.topMaskEnabled) {
                            "အပေါ်ထိပ် ဖုံး • ${(config.clampedTopMaskHeight() * 100).roundToInt()}%"
                        } else {
                            "အပေါ်ထိပ် ဖုံး"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (config.topMaskEnabled) NeonCyan else TextWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = config.topMaskEnabled,
                        onCheckedChange = { on -> onUpdate { it.copy(topMaskEnabled = on) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ElectricBlue,
                            uncheckedTrackColor = DarkBlueHighest
                        ),
                        modifier = Modifier.testTag("top_edge_mask_switch")
                    )
                }
                if (config.topMaskEnabled) {
                    Slider(
                        value = config.clampedTopMaskHeight(),
                        onValueChange = { v ->
                            onUpdate { it.copy(topMaskHeightFraction = BlurOverlayConfig.clampEdgeMaskHeight(v)) }
                        },
                        valueRange = BlurOverlayConfig.EDGE_MASK_MIN_HEIGHT..BlurOverlayConfig.EDGE_MASK_MAX_HEIGHT,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = DarkBlueHighest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("top_edge_mask_slider")
                    )
                }
            }
        }

        // Bottom Edge Cover Control
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (config.bottomMaskEnabled) NeonCyan.copy(alpha = 0.8f) else OutlineCyanGlow.copy(alpha = 0.5f)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (config.bottomMaskEnabled) {
                            "အောက်ဆုံး ဖုံး • ${(config.clampedBottomMaskHeight() * 100).roundToInt()}%"
                        } else {
                            "အောက်ဆုံး ဖုံး"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (config.bottomMaskEnabled) NeonCyan else TextWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                    Switch(
                        checked = config.bottomMaskEnabled,
                        onCheckedChange = { on -> onUpdate { it.copy(bottomMaskEnabled = on) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = ElectricBlue,
                            uncheckedTrackColor = DarkBlueHighest
                        ),
                        modifier = Modifier.testTag("bottom_edge_mask_switch")
                    )
                }
                if (config.bottomMaskEnabled) {
                    Slider(
                        value = config.clampedBottomMaskHeight(),
                        onValueChange = { v ->
                            onUpdate { it.copy(bottomMaskHeightFraction = BlurOverlayConfig.clampEdgeMaskHeight(v)) }
                        },
                        valueRange = BlurOverlayConfig.EDGE_MASK_MIN_HEIGHT..BlurOverlayConfig.EDGE_MASK_MAX_HEIGHT,
                        colors = SliderDefaults.colors(
                            thumbColor = NeonCyan,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = DarkBlueHighest
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bottom_edge_mask_slider")
                    )
                }
            }
        }

        HorizontalDivider(
            color = OutlineCyanSubtle,
            modifier = Modifier.padding(vertical = 2.dp)
        )

        // Section 2: Existing free-form subtitle blur rectangle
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
                onCheckedChange = { on -> onUpdate { it.copy(enabled = on) } },
                modifier = Modifier.testTag("blur_box_toggle")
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

        HorizontalDivider(color = OutlineCyanSubtle, modifier = Modifier.padding(vertical = 2.dp))

        // Section 3: Secondary independent corner/logo blur box
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ထောင့်စွန်း Logo Blur (၂ ခုမြောက်)",
                style = MaterialTheme.typography.labelLarge,
                color = NeonCyan,
                fontWeight = FontWeight.Bold
            )
            MiniToggleChip(
                label = if (config.secondaryEnabled) "ဖွင့်ထား" else "ပိတ်ထား",
                checked = config.secondaryEnabled,
                modifier = Modifier.testTag("blur2_box_toggle"),
                onCheckedChange = { on -> onUpdate { it.copy(secondaryEnabled = on) } }
            )
        }
        if (config.secondaryEnabled) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    Triple("ဘယ်အပေါ်", 0.14f, 0.12f),
                    Triple("ညာအပေါ်", 0.86f, 0.12f),
                    Triple("ဘယ်အောက်", 0.14f, 0.88f),
                    Triple("ညာအောက်", 0.86f, 0.88f)
                ).forEach { (label, cx, cy) ->
                    MiniToggleChip(
                        label = label,
                        checked = kotlin.math.abs(config.secondaryCenterX - cx) < 0.08f &&
                            kotlin.math.abs(config.secondaryCenterY - cy) < 0.08f,
                        onCheckedChange = {
                            onUpdate { it.copy(secondaryCenterX = cx, secondaryCenterY = cy) }
                        }
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CompactStepper(
                    label = "Logo အကျယ်",
                    valueText = "${(config.secondaryWidthFraction * 100).roundToInt()}%",
                    onMinus = {
                        onUpdate {
                            val w = (it.secondaryWidthFraction - 0.04f).coerceIn(0.08f, 0.65f)
                            it.copy(secondaryWidthFraction = w, secondaryCenterX = it.secondaryCenterX.coerceIn(w / 2f, 1f - w / 2f))
                        }
                    },
                    onPlus = {
                        onUpdate {
                            val w = (it.secondaryWidthFraction + 0.04f).coerceIn(0.08f, 0.65f)
                            it.copy(secondaryWidthFraction = w, secondaryCenterX = it.secondaryCenterX.coerceIn(w / 2f, 1f - w / 2f))
                        }
                    },
                    tag = "blur2_width_stepper",
                    modifier = Modifier.weight(1f)
                )
                CompactStepper(
                    label = "Logo အမြင့်",
                    valueText = "${(config.secondaryHeightFraction * 100).roundToInt()}%",
                    onMinus = {
                        onUpdate {
                            val h = (it.secondaryHeightFraction - 0.02f).coerceIn(0.04f, 0.35f)
                            it.copy(secondaryHeightFraction = h, secondaryCenterY = it.secondaryCenterY.coerceIn(h / 2f, 1f - h / 2f))
                        }
                    },
                    onPlus = {
                        onUpdate {
                            val h = (it.secondaryHeightFraction + 0.02f).coerceIn(0.04f, 0.35f)
                            it.copy(secondaryHeightFraction = h, secondaryCenterY = it.secondaryCenterY.coerceIn(h / 2f, 1f - h / 2f))
                        }
                    },
                    tag = "blur2_height_stepper",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoOutputControlsPanel(
    aspectRatioOption: VideoAspectRatioOption,
    qualityOption: VideoQualityOption,
    copyrightSafeConfig: CopyrightSafeConfig,
    onUpdate: (VideoAspectRatioOption, VideoQualityOption) -> Unit,
    onUpdateCopyrightSafe: ((CopyrightSafeConfig) -> CopyrightSafeConfig) -> Unit
) {
    Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Video Ratio & Quality", style = MaterialTheme.typography.labelLarge, color = NeonCyan, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            VideoAspectRatioOption.entries.forEach { option ->
                CinemaChip(
                    label = option.label,
                    selected = aspectRatioOption == option,
                    onClick = { onUpdate(option, qualityOption) },
                    testTag = "studio_aspect_${option.name}"
                )
            }
            VideoQualityOption.entries.forEach { q ->
                CinemaChip(
                    label = q.label,
                    selected = qualityOption == q,
                    onClick = { onUpdate(aspectRatioOption, q) },
                    testTag = "studio_quality_${q.name}"
                )
            }
        }

        // Copyright-Safe Edit (One-Tap Filter)
        Surface(
            color = if (copyrightSafeConfig.enabled) ElectricBlueContainer.copy(alpha = 0.42f) else DarkBlueCard,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (copyrightSafeConfig.enabled) ElectricBlue.copy(alpha = 0.65f) else OutlineCyanGlow
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("copyright_safe_card")
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Copyright-Safe Edit",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (copyrightSafeConfig.enabled) ElectricBlue else TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mirror • Zoom • Color • Speed ကို တစ်ချက်တည်းဖြင့် ပြောင်းလဲပါ",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = SoftBlueText
                        )
                    }
                    Box(modifier = Modifier.testTag("copyright_safe_toggle")) {
                        MiniToggleChip(
                            label = if (copyrightSafeConfig.enabled) "ဖွင့်ထား" else "ပိတ်ထား",
                            checked = copyrightSafeConfig.enabled,
                            onCheckedChange = { on -> onUpdateCopyrightSafe { it.copy(enabled = on) } }
                        )
                    }
                }

                AnimatedVisibility(visible = copyrightSafeConfig.enabled) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.testTag("copyright_safe_mirror_toggle")) {
                                MiniToggleChip(
                                    label = "ဘယ်/ညာလှန် (Mirror)",
                                    checked = copyrightSafeConfig.mirrorFlip,
                                    onCheckedChange = { on -> onUpdateCopyrightSafe { it.copy(mirrorFlip = on) } }
                                )
                            }
                            Box(modifier = Modifier.testTag("copyright_safe_color_toggle")) {
                                MiniToggleChip(
                                    label = "အရောင်ပြောင်း (Color)",
                                    checked = copyrightSafeConfig.colorShift,
                                    onCheckedChange = { on -> onUpdateCopyrightSafe { it.copy(colorShift = on) } }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CompactStepper(
                                label = "Zoom",
                                valueText = String.format(Locale.US, "%.2fx", copyrightSafeConfig.zoomFactor),
                                onMinus = {
                                    onUpdateCopyrightSafe {
                                        it.copy(zoomFactor = (((it.zoomFactor - 0.01f) * 100f).roundToInt() / 100f).coerceIn(1.00f, 1.12f))
                                    }
                                },
                                onPlus = {
                                    onUpdateCopyrightSafe {
                                        it.copy(zoomFactor = (((it.zoomFactor + 0.01f) * 100f).roundToInt() / 100f).coerceIn(1.00f, 1.12f))
                                    }
                                },
                                tag = "copyright_safe_zoom_stepper",
                                modifier = Modifier.weight(1f)
                            )
                            CompactStepper(
                                label = "အမြန်နှုန်း",
                                valueText = String.format(Locale.US, "%.2fx", copyrightSafeConfig.speedFactor),
                                onMinus = {
                                    onUpdateCopyrightSafe {
                                        it.copy(speedFactor = (((it.speedFactor - 0.01f) * 100f).roundToInt() / 100f).coerceIn(1.00f, 1.08f))
                                    }
                                },
                                onPlus = {
                                    onUpdateCopyrightSafe {
                                        it.copy(speedFactor = (((it.speedFactor + 0.01f) * 100f).roundToInt() / 100f).coerceIn(1.00f, 1.08f))
                                    }
                                },
                                tag = "copyright_safe_speed_stepper",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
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
                shape = RoundedCornerShape(14.dp),
                colors = cinemaTextFieldColors(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("watermark_name_input")
            )

            Box(
                modifier = Modifier
                    .size(44.dp)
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
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            CinemaPrimaryButton(
                text = if (logoFile == null) "Logo" else "ပြောင်း",
                onClick = onPickLogo,
                height = 48.dp,
                shape = RoundedCornerShape(13.dp),
                testTag = "pick_logo_button"
            )

            if (logoFile != null) {
                CinemaIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Logo ဖယ်ရှားရန်",
                    onClick = onClearLogo,
                    tint = ErrorCrimson,
                    containerColor = ErrorCrimson.copy(alpha = 0.12f),
                    borderColor = ErrorCrimson.copy(alpha = 0.45f),
                    testTag = "clear_logo_button"
                )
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.7f)),
        modifier = modifier.then(if (tag != null) Modifier.testTag(tag) else Modifier)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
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
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(DarkBlueHighest)
                            .border(1.dp, OutlineCyanGlow, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "$label လျှော့မည်",
                            tint = NeonCyan,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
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
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(ElectricBlue),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "$label တိုးမည်",
                            tint = Color.White,
                            modifier = Modifier.size(17.dp)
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
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.7f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$title • ${selected.label}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                color = SoftBlueText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            rows.forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.Center) {
                    rowItems.forEach { pos ->
                        val isSelected = selected == pos
                        val cellShape = RoundedCornerShape(9.dp)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clickable { onSelect(pos) }
                                .testTag("${tagPrefix}_${pos.name}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(cellShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(ElectricBlue)
                                        } else {
                                            Modifier
                                                .background(DarkBlueSurface)
                                                .border(1.dp, OutlineCyanGlow, cellShape)
                                        }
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
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    val pillShape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(pillShape)
                .then(
                    if (checked) {
                        Modifier.background(ElectricBlue)
                    } else {
                        Modifier
                            .background(Color.White)
                            .border(1.dp, OutlineCyanGlow, pillShape)
                    }
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                fontWeight = if (checked) FontWeight.Bold else FontWeight.SemiBold,
                color = if (checked) Color.White else TextWhite,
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
                .size(if (selected) 30.dp else 26.dp)
                .clip(CircleShape)
                .border(
                    width = if (selected) 2.dp else 0.dp,
                    color = if (selected) NeonCyan else Color.Transparent,
                    shape = CircleShape
                )
                .padding(if (selected) 2.5.dp else 0.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(if (isTransparent) NeonCyanContainer else Color(colorArgb))
                    .border(
                        width = 1.dp,
                        color = if (isTransparent) NeonCyan.copy(alpha = 0.6f) else OutlineCyanGlow,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isTransparent) {
                    Text("Ø", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold), color = NeonCyan)
                }
            }
        }
    }
}
