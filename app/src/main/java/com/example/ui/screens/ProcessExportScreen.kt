package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepUi
import com.example.subtitle.MyanmarSubtitleConverter
import com.example.ui.components.resolveComposeSubtitleFont
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VideoViewportBg
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun ProcessExportScreen(
    uiState: StudioUiState,
    appLanguage: AppLanguage = AppLanguage.MYANMAR,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRenderFinalVideo: () -> Unit,
    onDownloadVideo: () -> Unit,
    onGoToStudio: () -> Unit,
    onThumbnailCaptionChange: (String) -> Unit = {},
    onHashtagsChange: (String) -> Unit = {},
    onSelectThumbnailCandidate: (String) -> Unit = {},
    onRegenerateThumbnail: () -> Unit = {},
    onDownloadThumbnail: () -> Unit = {},
    onPrepareThumbnailForShare: (String, String, (File?) -> Unit) -> Unit = { _, _, cb -> cb(null) }
) {
    val context = LocalContext.current
    val strings = AppStrings.of(appLanguage)
    val result = uiState.exportResult
    val isFinalMp4Ready = result != null && result.outputVideoPath.isNotBlank() && result.isValidated
    val allStepsDone = uiState.canRenderFinalMp4 || uiState.isRenderingVideo || isFinalMp4Ready
    var showStepsOverview by remember(allStepsDone) { mutableStateOf(false) }
    val showExportPage = allStepsDone && !showStepsOverview
    var copiedHashtags by remember(uiState.thumbnailHashtagsText) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Compact Top Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (showExportPage) strings.exportTitle else strings.statusScreenTitle,
                style = MaterialTheme.typography.titleLarge,
                color = NeonCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (uiState.isProcessing) {
                OutlinedButton(
                    onClick = onCancel,
                    border = BorderStroke(1.dp, ErrorCrimson),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_pipeline_button")
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.cancelLabel, style = MaterialTheme.typography.labelMedium, color = ErrorCrimson)
                }
            } else if (allStepsDone) {
                OutlinedButton(
                    onClick = { showStepsOverview = !showStepsOverview },
                    border = BorderStroke(1.dp, OutlineCyanGlow),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("toggle_steps_overview_button")
                ) {
                    Text(
                        text = if (showExportPage) strings.stepsToggle else strings.exportToggle,
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
            }
        }

        if (uiState.videoMeta == null && result == null && !uiState.hasRecoverableJob) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(32.dp))
                    Text(
                        text = strings.noActiveVideo,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = onGoToStudio,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.goToStudio, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (!showExportPage) {
            // Compact Overall Progress Bar
            Surface(
                color = DarkBlueSurface,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFinalMp4Ready) strings.mp4Ready else strings.overallProgress,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${(uiState.overallProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (isFinalMp4Ready) EmeraldSuccess else NeonCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { uiState.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = if (isFinalMp4Ready) EmeraldSuccess else NeonCyan,
                        trackColor = DeepNavy
                    )
                }
            }

            // Ultra-compact 7 Pipeline Stages
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                uiState.pipelineSteps.forEach { step ->
                    PipelineStepCard(step)
                }
            }

            // Error Banner + Retry (Steps 1..7)
            if (uiState.pipelineError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ErrorCrimson)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCrimson)
                            Text(
                                text = uiState.pipelineError,
                                style = MaterialTheme.typography.labelMedium,
                                color = TextWhite
                            )
                        }
                        Button(
                            onClick = onRetry,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("retry_pipeline_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(strings.retryFromFailed, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Auto-render Progress Card (appears immediately when Step 7 finishes — no tap needed!)
        if (uiState.isRenderingVideo) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("render_progress_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = NeonCyan,
                                strokeWidth = 2.5.dp
                            )
                            Text(
                                text = uiState.renderStage.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${(uiState.renderProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { uiState.renderProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        color = NeonCyan,
                        trackColor = DeepNavy
                    )
                    Text(
                        text = uiState.renderHeadline,
                        style = MaterialTheme.typography.labelMedium,
                        color = SoftBlueText
                    )
                }
            }
        }

        // Render Error Banner + Manual Retry button (ONLY when auto-render failed)
        if (uiState.renderError != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ErrorCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("render_error_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCrimson)
                        Text(
                            text = uiState.renderError,
                            style = MaterialTheme.typography.labelMedium,
                            color = TextWhite
                        )
                    }
                    if (!uiState.isRenderingVideo) {
                        Button(
                            onClick = onRenderFinalVideo,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("render_video_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.retryRender, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Show subtle manual trigger ONLY if legacy unrendered job is opened and not auto-running
        if (allStepsDone && !isFinalMp4Ready && !uiState.isRenderingVideo && uiState.renderError == null) {
            Button(
                onClick = onRenderFinalVideo,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("render_video_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.renderVideo, fontWeight = FontWeight.Bold)
            }
        }

        // 1. Clean Render Video Card (NO extra diagnostic/validation/timing text lines!)
        if (isFinalMp4Ready && result != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, EmeraldSuccess.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ExportedVideoPreviewPlayer(
                        videoPath = result.outputVideoPath,
                        durationMs = result.durationMs,
                        videoAspect = (result.videoWidth.toFloat() / result.videoHeight.coerceAtLeast(1).toFloat())
                            .coerceIn(0.45f, 2.0f)
                    )

                    Button(
                        onClick = onDownloadVideo,
                        enabled = !uiState.isSavingVideo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("download_video_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        if (uiState.isSavingVideo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (result.savedVideoUri != null) {
                                    strings.savedToGallery
                                } else {
                                    strings.downloadMp4
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    val mp4File = File(result.outputVideoPath)
                    val shareCaption = buildString {
                        if (uiState.thumbnailCaption.isNotBlank()) append(uiState.thumbnailCaption.trim())
                        if (uiState.thumbnailHashtagsText.isNotBlank()) {
                            if (isNotEmpty()) append("\n\n")
                            append(uiState.thumbnailHashtagsText.trim())
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                com.example.util.ShareHelper.shareMediaFile(
                                    context = context,
                                    file = mp4File,
                                    mimeType = "video/mp4",
                                    caption = shareCaption,
                                    chooserTitle = "MP4 Share လုပ်ရန်"
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, NeonCyan),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_share_mp4_btn")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share", style = MaterialTheme.typography.labelSmall, color = NeonCyan, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                com.example.util.ShareHelper.shareMediaFile(
                                    context = context,
                                    file = mp4File,
                                    mimeType = "video/mp4",
                                    caption = shareCaption,
                                    chooserTitle = "TikTok သို့ Share",
                                    preferredPackages = listOf(
                                        com.example.util.ShareHelper.PKG_TIKTOK_GLOBAL,
                                        com.example.util.ShareHelper.PKG_TIKTOK_ASIA
                                    )
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_share_tiktok_btn")
                        ) {
                            Text("TikTok", style = MaterialTheme.typography.labelSmall, color = TextWhite, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                com.example.util.ShareHelper.shareMediaFile(
                                    context = context,
                                    file = mp4File,
                                    mimeType = "video/mp4",
                                    caption = shareCaption,
                                    chooserTitle = "Facebook သို့ Share",
                                    preferredPackages = listOf(com.example.util.ShareHelper.PKG_FACEBOOK)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_share_facebook_btn")
                        ) {
                            Text("FB", style = MaterialTheme.typography.labelSmall, color = TextWhite, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                com.example.util.ShareHelper.shareMediaFile(
                                    context = context,
                                    file = mp4File,
                                    mimeType = "video/mp4",
                                    caption = shareCaption,
                                    chooserTitle = "Telegram သို့ Share",
                                    preferredPackages = listOf(com.example.util.ShareHelper.PKG_TELEGRAM)
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_share_telegram_btn")
                        ) {
                            Text("TG", style = MaterialTheme.typography.labelSmall, color = TextWhite, maxLines = 1)
                        }
                    }
                }
            }

            // 2. AI TikTok Thumbnail (9:16) with 3-4 Candidate Picker + Editable Top-Center Caption + Download
            TikTokThumbnailCard(
                strings = strings,
                rawBgPath = uiState.thumbnailRawFramePath,
                candidatePaths = uiState.thumbnailCandidatePaths,
                caption = uiState.thumbnailCaption,
                subtitleFontFamily = uiState.overlayConfig.subtitleConfig.fontFamily,
                isGenerating = uiState.isGeneratingThumbnail,
                isSaving = uiState.isSavingThumbnail,
                isSaved = uiState.savedThumbnailUri != null,
                onSelectCandidate = onSelectThumbnailCandidate,
                onCaptionChange = onThumbnailCaptionChange,
                onRegenerate = onRegenerateThumbnail,
                onDownload = onDownloadThumbnail,
                onShareThumbnail = {
                    onPrepareThumbnailForShare(uiState.thumbnailRawFramePath, uiState.thumbnailCaption) { outFile ->
                        val target = outFile ?: uiState.thumbnailRawFramePath.takeIf { it.isNotBlank() }?.let { File(it) }
                        if (target != null && target.exists()) {
                            com.example.util.ShareHelper.shareMediaFile(
                                context = context,
                                file = target,
                                mimeType = "image/jpeg",
                                caption = uiState.thumbnailCaption,
                                chooserTitle = "Thumbnail Share လုပ်ရန်"
                            )
                        }
                    }
                }
            )

            // 3. AI Story-Matched TikTok Hashtags + Copy All
            TikTokHashtagsCard(
                strings = strings,
                hashtagsText = uiState.thumbnailHashtagsText,
                isGenerating = uiState.isGeneratingThumbnail,
                copied = copiedHashtags,
                onHashtagsChange = {
                    copiedHashtags = false
                    onHashtagsChange(it)
                },
                onCopyAll = {
                    val toCopy = uiState.thumbnailHashtagsText.trim()
                    if (toCopy.isNotEmpty()) {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("TikTok Hashtags", toCopy))
                        copiedHashtags = true
                    }
                }
            )
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun TikTokThumbnailCard(
    strings: AppStrings,
    rawBgPath: String,
    candidatePaths: List<String>,
    caption: String,
    subtitleFontFamily: com.example.model.SubtitleFontFamily,
    isGenerating: Boolean,
    isSaving: Boolean,
    isSaved: Boolean,
    onSelectCandidate: (String) -> Unit,
    onCaptionChange: (String) -> Unit,
    onRegenerate: () -> Unit,
    onDownload: () -> Unit,
    onShareThumbnail: () -> Unit = {}
) {
    val bgFile = remember(rawBgPath) { rawBgPath.takeIf { it.isNotBlank() }?.let { File(it) } }
    val hasBg = bgFile != null && bgFile.exists()

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tiktok_thumbnail_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.thumbnailTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onRegenerate,
                    enabled = !isGenerating,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("regenerate_thumbnail_button")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = NeonCyan,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = strings.aiRegenerate,
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Live 9:16 TikTok Cover Preview with Top-Center Caption
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepNavy)
                    .border(1.5.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.TopCenter
            ) {
                if (hasBg) {
                    AsyncImage(
                        model = bgFile,
                        contentDescription = "AI TikTok Thumbnail",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (isGenerating) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(color = NeonCyan, modifier = Modifier.size(28.dp))
                            Text(
                                text = "AI အကောင်းဆုံးအခန်း ရွေးနေ...",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            )
                        }
                    }
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Thumbnail အသင့်မဖြစ်သေးပါ",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                    }
                }

                // Live Top-Center Caption Overlay (matches exact exported 1080x1920 JPEG!)
                if (caption.isNotBlank()) {
                    val fontFamily = resolveComposeSubtitleFont(subtitleFontFamily)
                    val displayText = remember(caption, subtitleFontFamily) {
                        MyanmarSubtitleConverter.toDisplayText(caption.trim(), subtitleFontFamily)
                    }
                    val fontSizeSp = when {
                        caption.length <= 18 -> 16.sp
                        caption.length <= 32 -> 14.sp
                        else -> 12.sp
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 20.dp, start = 12.dp, end = 12.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Text(
                            text = displayText,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = fontSizeSp,
                                lineHeight = (fontSizeSp.value * 1.28f).sp,
                                color = Color.Black,
                                drawStyle = Stroke(width = 5f, join = StrokeJoin.Round)
                            )
                        )
                        Text(
                            text = displayText,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = fontSizeSp,
                                lineHeight = (fontSizeSp.value * 1.28f).sp,
                                color = Color.White
                            )
                        )
                    }
                }
            }

            // 3–4 Candidate Thumbnail Picker Strip
            if (candidatePaths.size > 1) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.chooseThumbnailHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        candidatePaths.take(4).forEachIndexed { idx, path ->
                            val isSelected = path == rawBgPath
                            val candFile = remember(path) { File(path) }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(9f / 16f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) NeonCyan else OutlineCyanGlow.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { onSelectCandidate(path) }
                                    .testTag("thumbnail_candidate_$idx"),
                                contentAlignment = Alignment.BottomEnd
                            ) {
                                AsyncImage(
                                    model = candFile,
                                    contentDescription = "Thumbnail option ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .padding(3.dp)
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(NeonCyan),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = DeepNavy,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Editable Top-Center Caption Field
            OutlinedTextField(
                value = caption,
                onValueChange = onCaptionChange,
                label = { Text(strings.thumbnailCaptionLabel) },
                placeholder = { Text(strings.thumbnailCaptionHint) },
                maxLines = 3,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite,
                    focusedLabelColor = NeonCyan,
                    unfocusedLabelColor = SoftBlueText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("thumbnail_caption_input")
            )

            Button(
                onClick = onDownload,
                enabled = hasBg && !isSaving && !isGenerating,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("download_thumbnail_button")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isSaved) strings.thumbnailSaved else strings.downloadThumbnail,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedButton(
                onClick = onShareThumbnail,
                enabled = hasBg && !isGenerating,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NeonCyan),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("export_share_thumbnail_btn")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Thumbnail (9:16)", fontWeight = FontWeight.Bold, color = NeonCyan)
            }
        }
    }
}

@Composable
private fun TikTokHashtagsCard(
    strings: AppStrings,
    hashtagsText: String,
    isGenerating: Boolean,
    copied: Boolean,
    onHashtagsChange: (String) -> Unit,
    onCopyAll: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tiktok_hashtags_card")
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
                Text(
                    text = strings.hashtagsTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = onCopyAll,
                    enabled = hashtagsText.isNotBlank() && !isGenerating,
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (copied) EmeraldSuccess else ElectricBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("copy_hashtags_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (copied) strings.copied else strings.copyAll,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            OutlinedTextField(
                value = hashtagsText,
                onValueChange = onHashtagsChange,
                placeholder = {
                    Text(if (isGenerating) strings.hashtagsGenerating else "#Foryou #fyp #MyanmarRecap")
                },
                minLines = 2,
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tiktok_hashtags_input")
            )
        }
    }
}

@Composable
private fun PipelineStepCard(step: PipelineStepUi) {
    val borderColor = when (step.status) {
        PipelineStepStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.6f)
        PipelineStepStatus.IN_PROGRESS -> NeonCyan
        PipelineStepStatus.FAILED -> ErrorCrimson
        PipelineStepStatus.PENDING -> OutlineCyanGlow
    }

    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (step.status) {
                PipelineStepStatus.COMPLETED -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "ပြီးစီးပြီး",
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(17.dp)
                )
                PipelineStepStatus.IN_PROGRESS -> CircularProgressIndicator(
                    modifier = Modifier.size(17.dp),
                    color = NeonCyan,
                    strokeWidth = 2.dp
                )
                PipelineStepStatus.FAILED -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "မအောင်မြင်ပါ",
                    tint = ErrorCrimson,
                    modifier = Modifier.size(17.dp)
                )
                PipelineStepStatus.PENDING -> Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, OutlineCyanGlow, CircleShape)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.type.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.status == PipelineStepStatus.PENDING) SoftBlueText else TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (step.status == PipelineStepStatus.FAILED) ErrorCrimson else SoftBlueText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExportedVideoPreviewPlayer(
    videoPath: String,
    durationMs: Long,
    videoAspect: Float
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
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(videoPath)
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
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
                    if (mp.isPlaying) currentPosMs = mp.currentPosition.toLong()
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
                .fillMaxWidth(if (videoAspect >= 1f) 0.95f else 0.58f)
                .aspectRatio(videoAspect)
                .clip(RoundedCornerShape(14.dp))
                .background(VideoViewportBg)
                .border(1.5.dp, NeonCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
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
                                            playbackError = "ဖွင့်၍မရပါ ($what/$extra)"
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
                                            if (isPlaying) prepared.start()
                                        }
                                        prepareAsync()
                                    }
                                    playerRef.value = mp
                                }.onFailure { err ->
                                    playbackError = err.message ?: "ဗီဒီယို ဖွင့်၍မရပါ"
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
                                if (!firstFrameRendered) firstFrameRendered = true
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            if (!firstFrameRendered && posterBitmap != null) {
                AsyncImage(
                    model = posterBitmap,
                    contentDescription = "ထုတ်လုပ်ပြီး ဗီဒီယို Frame",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (playbackError != null) {
                Surface(
                    color = DeepNavy.copy(alpha = 0.88f),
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
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .size(48.dp)
                    .testTag("export_preview_play_pause")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "ခေတ္တရပ်မည်" else "ဖွင့်မည်",
                        tint = NeonCyan,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        Surface(
            color = DeepNavy,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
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
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "ခေတ္တရပ်မည်" else "ဖွင့်မည်",
                            tint = NeonCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "${formatMs(currentPosMs)} / ${formatMs(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextWhite
                    )
                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "အသံဖွင့်မည်" else "အသံပိတ်မည်",
                            tint = NeonCyan,
                            modifier = Modifier.size(19.dp)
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
                        thumbColor = NeonCyan,
                        activeTrackColor = ElectricBlue
                    )
                )
            }
        }
    }
}
