package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepUi
import com.example.model.ThumbnailOverlayConfig
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MyanmarFont
import com.example.ui.theme.OutlineSkySoft
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyPrimaryContainer
import com.example.ui.theme.SkyPrimaryDeep
import com.example.ui.theme.StudioIceCanvas
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProcessExportScreen(
    uiState: StudioUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadThumbnail: () -> Unit,
    onCustomizeThumbnail: (Int, ThumbnailOverlayConfig) -> Unit,
    onUpdateTikTokMeta: (String, String) -> Unit,
    onCopyNotice: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    BackHandler {
        if (uiState.isProcessing) onCancel()
        onBack()
    }

    Scaffold(
        containerColor = StudioIceCanvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Recap Export Pipeline",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = uiState.statusHeadline,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.pipelineError != null) ErrorCrimson else SkyPrimaryDeep
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (uiState.isProcessing) onCancel()
                            onBack()
                        },
                        modifier = Modifier.testTag("process_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (uiState.isProcessing) {
                        IconButton(onClick = onCancel, modifier = Modifier.testTag("cancel_pipeline_button")) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel processing")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Real-Time Percentage Progress Bar Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineSkySoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (uiState.exportResult != null) "Verified 1080×1920 Export" else "Processing...",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${(uiState.overallProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (uiState.exportResult != null) EmeraldSuccess else SkyPrimaryDeep,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { uiState.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        color = if (uiState.exportResult != null) EmeraldSuccess else SkyPrimary,
                        trackColor = SkyPrimaryContainer
                    )
                    Text(
                        text = uiState.statusHeadline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Step-by-Step 7-Stage Pipeline Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.pipelineSteps.forEach { step ->
                    PipelineStepCard(step)
                }
            }

            // Error Recovery Banner (Stage-Safe Retry)
            if (uiState.pipelineError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.08f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCrimson)
                            Text(
                                text = uiState.pipelineError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("retry_pipeline_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Retry From Failed Stage", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Verified Rendered Video + Download + AI Thumbnail Studio + Editable TikTok Tools
            val result = uiState.exportResult
            if (result != null) {
                val fileSizeMb = if (result.fileSizeBytes > 0L) {
                    String.format(Locale.US, "%.2f MB", result.fileSizeBytes / (1024f * 1024f))
                } else "Verified"

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, EmeraldSuccess.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Final 9:16 Recap Video", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${result.videoWidth}×${result.videoHeight} • ${formatMs(result.durationMs)} • $fileSizeMb • ${result.codecSummary}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldSuccess
                                )
                                Text(
                                    text = "Voiceover Provider: ${result.voiceoverProviderSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SkyPrimaryDeep,
                                    modifier = Modifier.testTag("export_provider_badge")
                                )
                            }
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Verified MP4 ready", tint = EmeraldSuccess)
                        }

                        ExportedVideoPreviewPlayer(
                            videoPath = result.outputVideoPath,
                            durationMs = result.durationMs
                        )

                        Button(
                            onClick = onDownloadVideo,
                            enabled = !uiState.isSavingVideo,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("download_video_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary)
                        ) {
                            if (uiState.isSavingVideo) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (result.savedVideoUri != null) {
                                        "Saved ${result.videoWidth}×${result.videoHeight} MP4 to Gallery"
                                    } else {
                                        "Export MP4 to Gallery (${formatMs(result.durationMs)})"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 4. AI Best-Frame 9:16 Thumbnail Generator + Manual Override & Title Styling
                var selectedFrameIdx by remember(result.jobId, result.selectedFrameIndex) {
                    mutableIntStateOf(result.selectedFrameIndex)
                }
                var editableHeadline by remember(result.jobId, result.thumbnailConfig.headlineText) {
                    mutableStateOf(result.thumbnailConfig.headlineText)
                }
                var titleVerticalPos by remember(result.jobId, result.thumbnailConfig.verticalPosition) {
                    mutableFloatStateOf(result.thumbnailConfig.verticalPosition)
                }
                var titleFontSize by remember(result.jobId, result.thumbnailConfig.fontSizeSp) {
                    mutableFloatStateOf(result.thumbnailConfig.fontSizeSp)
                }
                var titleColorArgb by remember(result.jobId, result.thumbnailConfig.textColorArgb) {
                    mutableIntStateOf(result.thumbnailConfig.textColorArgb)
                }

                val thumbColors = listOf(
                    0xFFFFE066.toInt(),
                    0xFFFFFFFF.toInt(),
                    0xFF38BDF8.toInt(),
                    0xFFFB7185.toInt(),
                    0xFF4ADE80.toInt()
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, OutlineSkySoft)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = SkyPrimaryDeep)
                            Column {
                                Text("AI 9:16 Movie Thumbnail Studio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Groq Vision picked Frame #${result.selectedFrameIndex + 1} • Tap any frame to override",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AsyncImage(
                            model = File(result.thumbnailPath),
                            contentDescription = "Generated 9:16 Thumbnail",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, OutlineSkySoft, RoundedCornerShape(16.dp))
                        )

                        if (result.candidateFrames.isNotEmpty()) {
                            Text(
                                text = "Extracted Movie Frames (Manual Override)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                result.candidateFrames.forEachIndexed { idx, candidate ->
                                    val isSelected = idx == selectedFrameIdx
                                    Box(
                                        modifier = Modifier
                                            .size(width = 58.dp, height = 84.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                width = if (isSelected) 2.5.dp else 1.dp,
                                                color = if (isSelected) SkyPrimary else OutlineSkySoft,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                selectedFrameIdx = idx
                                                onCustomizeThumbnail(
                                                    idx,
                                                    ThumbnailOverlayConfig(
                                                        headlineText = editableHeadline,
                                                        verticalPosition = titleVerticalPos,
                                                        fontSizeSp = titleFontSize,
                                                        textColorArgb = titleColorArgb
                                                    )
                                                )
                                            }
                                            .testTag("thumb_frame_$idx")
                                    ) {
                                        AsyncImage(
                                            model = File(candidate.frameImagePath),
                                            contentDescription = "Frame ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = if (isSelected) SkyPrimary else Color.Black.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(bottomEnd = 6.dp),
                                            modifier = Modifier.align(Alignment.TopStart)
                                        ) {
                                            Text(
                                                text = formatMs(candidate.timestampMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = editableHeadline,
                            onValueChange = { editableHeadline = it },
                            label = { Text("Burmese Thumbnail Title (ထိပ်အလယ် ခေါင်းစဉ်)") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("thumbnail_headline_input"),
                            shape = RoundedCornerShape(12.dp),
                            maxLines = 2
                        )

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Title Vertical Position: ${(titleVerticalPos * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = titleVerticalPos,
                                onValueChange = { titleVerticalPos = it },
                                valueRange = 0.06f..0.82f,
                                colors = SliderDefaults.colors(thumbColor = SkyPrimary, activeTrackColor = SkyPrimary)
                            )
                        }

                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Title Font Size: ${titleFontSize.toInt()} sp",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = titleFontSize,
                                onValueChange = { titleFontSize = it },
                                valueRange = 18f..42f,
                                colors = SliderDefaults.colors(thumbColor = SkyPrimary, activeTrackColor = SkyPrimary)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                thumbColors.forEach { argb ->
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (titleColorArgb == argb) 2.5.dp else 1.dp,
                                                color = if (titleColorArgb == argb) SkyPrimaryDeep else OutlineSkySoft,
                                                shape = CircleShape
                                            )
                                            .clickable { titleColorArgb = argb }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    onCustomizeThumbnail(
                                        selectedFrameIdx,
                                        ThumbnailOverlayConfig(
                                            headlineText = editableHeadline,
                                            verticalPosition = titleVerticalPos,
                                            fontSizeSp = titleFontSize,
                                            textColorArgb = titleColorArgb
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OutlineSkySoft),
                                modifier = Modifier
                                    .height(44.dp)
                                    .testTag("apply_thumbnail_button")
                            ) {
                                Text("Update Thumbnail", color = SkyPrimaryDeep, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Button(
                            onClick = onDownloadThumbnail,
                            enabled = !uiState.isSavingThumbnail,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("download_thumbnail_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SkyPrimaryDeep)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (result.savedThumbnailUri != null) {
                                    "9:16 Thumbnail Saved to Gallery"
                                } else {
                                    "Download 9:16 PNG Thumbnail"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 5. Editable TikTok Caption & Story Hashtags + Copy All
                var editableCaption by remember(result.jobId, result.tiktokCaption) {
                    mutableStateOf(result.tiktokCaption)
                }
                var editableHashtagsText by remember(result.jobId, result.hashtags) {
                    mutableStateOf(result.hashtags.joinToString(" "))
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, OutlineSkySoft)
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Tag, contentDescription = null, tint = SkyPrimaryDeep)
                                Column {
                                    Text("TikTok Caption & Hashtags", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Editable Burmese story caption & tags",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = SkyPrimary)
                        }

                        OutlinedTextField(
                            value = editableCaption,
                            onValueChange = {
                                editableCaption = it
                                onUpdateTikTokMeta(it, editableHashtagsText)
                            },
                            label = { Text("Burmese TikTok Caption") },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = MyanmarFont),
                            minLines = 2,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tiktok_caption_input")
                        )

                        OutlinedTextField(
                            value = editableHashtagsText,
                            onValueChange = {
                                editableHashtagsText = it
                                onUpdateTikTokMeta(editableCaption, it)
                            },
                            label = { Text("Hashtags (space separated)") },
                            minLines = 1,
                            maxLines = 3,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tiktok_hashtags_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            result.hashtags.forEach { tag ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(tag, color = SkyPrimaryDeep) },
                                    colors = AssistChipDefaults.assistChipColors(containerColor = SkyPrimaryContainer),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val combined = buildString {
                                    if (editableHeadline.isNotBlank()) {
                                        appendLine(editableHeadline)
                                        appendLine()
                                    }
                                    appendLine(editableCaption)
                                    appendLine()
                                    append(editableHashtagsText.trim())
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("NauntToe TikTok Caption", combined))
                                onCopyNotice("Copied Caption & All Hashtags")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("copy_all_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Copy All",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PipelineStepCard(step: PipelineStepUi) {
    val borderColor = when (step.status) {
        PipelineStepStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.55f)
        PipelineStepStatus.IN_PROGRESS -> SkyPrimary
        PipelineStepStatus.FAILED -> ErrorCrimson
        PipelineStepStatus.PENDING -> OutlineSkySoft
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (step.status) {
                PipelineStepStatus.COMPLETED -> {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Completed",
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(24.dp)
                    )
                }
                PipelineStepStatus.IN_PROGRESS -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = SkyPrimary,
                        strokeWidth = 2.5.dp
                    )
                }
                PipelineStepStatus.FAILED -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "Failed",
                        tint = ErrorCrimson,
                        modifier = Modifier.size(24.dp)
                    )
                }
                PipelineStepStatus.PENDING -> {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, OutlineSkySoft, CircleShape)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.type.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.status == PipelineStepStatus.PENDING) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (step.status == PipelineStepStatus.FAILED) ErrorCrimson else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ExportedVideoPreviewPlayer(
    videoPath: String,
    durationMs: Long
) {
    var isPlaying by remember(videoPath) { mutableStateOf(true) }
    var isMuted by remember(videoPath) { mutableStateOf(false) }
    var isPrepared by remember(videoPath) { mutableStateOf(false) }
    var firstFrameRendered by remember(videoPath) { mutableStateOf(false) }
    var playbackError by remember(videoPath) { mutableStateOf<String?>(null) }
    var currentPosMs by remember(videoPath) { mutableLongStateOf(0L) }
    var totalDurationMs by remember(videoPath, durationMs) { mutableLongStateOf(durationMs.coerceAtLeast(1000L)) }

    val playerRef = remember(videoPath) { mutableStateOf<MediaPlayer?>(null) }
    val surfaceRef = remember(videoPath) { mutableStateOf<Surface?>(null) }

    val posterBitmap = remember(videoPath) {
        runCatching {
            val retriever = android.media.MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoPath)
                retriever.getFrameAtTime(500_000L, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L)
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()
    }

    LaunchedEffect(isPlaying, isPrepared, videoPath) {
        while (isPlaying && isPrepared) {
            val mp = playerRef.value
            if (mp != null) {
                runCatching {
                    if (mp.isPlaying) {
                        currentPosMs = mp.currentPosition.toLong()
                    }
                }
            }
            delay(180L)
        }
    }

    LaunchedEffect(isMuted, isPrepared) {
        val vol = if (isMuted) 0f else 1f
        runCatching { playerRef.value?.setVolume(vol, vol) }
    }

    DisposableEffect(videoPath) {
        onDispose {
            runCatching {
                playerRef.value?.stop()
                playerRef.value?.release()
            }
            playerRef.value = null
            runCatching { surfaceRef.value?.release() }
            surfaceRef.value = null
            posterBitmap?.recycle()
        }
    }

    LaunchedEffect(isPlaying, isPrepared) {
        val mp = playerRef.value ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        runCatching {
            if (isPlaying) mp.start() else mp.pause()
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.58f)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0F172A))
                .border(1.5.dp, OutlineSkySoft, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                            override fun onSurfaceTextureAvailable(
                                surfaceTex: SurfaceTexture,
                                width: Int,
                                height: Int
                            ) {
                                runCatching {
                                    playerRef.value?.release()
                                    surfaceRef.value?.release()
                                    val surface = Surface(surfaceTex)
                                    surfaceRef.value = surface
                                    val mp = MediaPlayer().apply {
                                        setAudioAttributes(
                                            AudioAttributes.Builder()
                                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                                .build()
                                        )
                                        setDataSource(videoPath)
                                        setSurface(surface)
                                        isLooping = true
                                        setOnInfoListener { _, what, _ ->
                                            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                                                firstFrameRendered = true
                                            }
                                            false
                                        }
                                        setOnErrorListener { _, what, extra ->
                                            playbackError = "Playback error ($what/$extra)"
                                            true
                                        }
                                        setOnPreparedListener { prepared ->
                                            isPrepared = true
                                            playbackError = null
                                            if (prepared.duration > 0) {
                                                totalDurationMs = prepared.duration.toLong()
                                            }
                                            val vol = if (isMuted) 0f else 1f
                                            prepared.setVolume(vol, vol)
                                            if (isPlaying) {
                                                prepared.start()
                                            } else {
                                                runCatching { prepared.seekTo(1) }
                                            }
                                        }
                                        prepareAsync()
                                    }
                                    playerRef.value = mp
                                }.onFailure { err ->
                                    playbackError = err.message ?: "Unable to preview rendered video"
                                }
                            }

                            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
                            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
                                isPrepared = false
                                firstFrameRendered = false
                                runCatching {
                                    playerRef.value?.stop()
                                    playerRef.value?.release()
                                }
                                playerRef.value = null
                                runCatching { surfaceRef.value?.release() }
                                surfaceRef.value = null
                                return true
                            }

                            override fun onSurfaceTextureUpdated(s: SurfaceTexture) {
                                if (!firstFrameRendered) {
                                    firstFrameRendered = true
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!firstFrameRendered && posterBitmap != null) {
                AsyncImage(
                    model = posterBitmap,
                    contentDescription = "Exported video preview frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (playbackError != null) {
                Surface(
                    color = Color.White.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.padding(12.dp)
                ) {
                    Text(
                        text = playbackError!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = ErrorCrimson,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Surface(
                onClick = { isPlaying = !isPlaying },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.50f),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("export_preview_play_pause")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, OutlineSkySoft),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { isPlaying = !isPlaying },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = SkyPrimaryDeep,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "${formatMs(currentPosMs)} / ${formatMs(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = SkyPrimaryDeep,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Slider(
                    value = if (totalDurationMs > 0L) {
                        (currentPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                    } else 0f,
                    onValueChange = { frac ->
                        val target = (frac * totalDurationMs).toInt()
                        currentPosMs = target.toLong()
                        runCatching { playerRef.value?.seekTo(target) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = SkyPrimary,
                        activeTrackColor = SkyPrimary
                    )
                )
            }
        }
    }
}
