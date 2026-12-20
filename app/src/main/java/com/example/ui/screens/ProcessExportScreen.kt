package com.example.ui.screens

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepUi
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
import com.example.viewmodel.formatFileSize
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay

@Composable
fun ProcessExportScreen(
    uiState: StudioUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onRenderFinalVideo: () -> Unit,
    onDownloadVideo: () -> Unit,
    onGoToStudio: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "လုပ်ဆောင်မှု အခြေအနေ",
                    style = MaterialTheme.typography.headlineMedium,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = uiState.statusHeadline,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (uiState.pipelineError != null) ErrorCrimson else SoftBlueText
                )
            }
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
                    Text("ရပ်တန့်မည်", color = ErrorCrimson)
                }
            }
        }

        if (uiState.videoMeta == null && uiState.exportResult == null && !uiState.hasRecoverableJob) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.VideoFile, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(36.dp))
                    Text(
                        text = "လက်ရှိ လုပ်ဆောင်နေသော ဗီဒီယို မရှိသေးပါ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Studio မှ ဗီဒီယိုဖိုင်တစ်ခု ရွေးချယ်ပြီး လုပ်ငန်းစဉ် စတင်နိုင်ပါသည်။",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftBlueText,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = onGoToStudio,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Studio သို့ သွားမည်", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Overall Progress Card
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow)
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
                        text = if (uiState.exportResult != null) "MP4 ဖိုင် ထုတ်လုပ်ပြီးပါပြီ" else "စုစုပေါင်း တိုးတက်မှု",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${(uiState.overallProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (uiState.exportResult != null) EmeraldSuccess else NeonCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                LinearProgressIndicator(
                    progress = { uiState.overallProgress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    color = if (uiState.exportResult != null) EmeraldSuccess else NeonCyan,
                    trackColor = DeepNavy
                )
            }
        }

        // Pipeline Stages (Steps 1..7)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            uiState.pipelineSteps.forEach { step ->
                PipelineStepCard(step)
            }
        }

        // Section 7: Single Render Video Button placed directly BELOW Step 7 (never above steps, no duplicate)
        Button(
            onClick = onRenderFinalVideo,
            enabled = uiState.canRenderFinalMp4 && !uiState.isProcessing && !uiState.isRenderingVideo,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("render_video_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = ElectricBlue,
                contentColor = Color.White,
                disabledContainerColor = DarkBlueCard,
                disabledContentColor = SoftBlueText.copy(alpha = 0.55f)
            )
        ) {
            if (uiState.isRenderingVideo) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = NeonCyan,
                    strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${uiState.renderStage.label} (${(uiState.renderProgress * 100).toInt()}%)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "ဗီဒီယို ထုတ်လုပ်မည်",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Real Render Progress Card (Section 8)
        if (uiState.isRenderingVideo) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(16.dp),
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
                        Text(
                            text = uiState.renderStage.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = NeonCyan,
                            fontWeight = FontWeight.Bold
                        )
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftBlueText
                    )
                }
            }
        }

        // Render Error Banner
        if (uiState.renderError != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ErrorCrimson),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("render_error_banner")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCrimson)
                    Text(
                        text = uiState.renderError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextWhite
                    )
                }
            }
        }

        // Error Banner + Retry (Steps 1..7)
        if (uiState.pipelineError != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, ErrorCrimson)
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
                            color = TextWhite
                        )
                    }
                    Button(
                        onClick = onRetry,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("retry_pipeline_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("ရပ်သွားသည့်အဆင့်မှ ပြန်စမည်", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Prepared Voiceover / Validated Final MP4 Preview & Download (No Burmese Dialogue Segment UI)
        val result = uiState.exportResult
        if (result != null) {
            val isFinalMp4Ready = result.outputVideoPath.isNotBlank() && result.isValidated
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, EmeraldSuccess.copy(alpha = 0.65f))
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
                            Text(
                                text = if (isFinalMp4Ready) {
                                    "ထုတ်လုပ်ပြီး MP4 ဗီဒီယို (Preview & Download)"
                                } else {
                                    "AI Voiceover Audio Pipeline အသင့်ဖြစ်ပါပြီ"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${result.videoWidth}×${result.videoHeight} • ${formatMs(result.durationMs)} • ${formatFileSize(result.fileSizeBytes)} • ${result.codecSummary}",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldSuccess
                            )
                            Text(
                                text = "Voice Engine: ${result.voiceoverProviderSummary} • Subtitle: ${result.subtitleFontUsed}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier.testTag("export_provider_badge")
                            )
                            if (isFinalMp4Ready && result.validationSummary.isNotBlank()) {
                                Text(
                                    text = result.validationSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess,
                                    modifier = Modifier.testTag("mp4_validation_badge")
                                )
                            }
                            if (result.timingConflictCount > 0) {
                                Text(
                                    text = "Timing Conflict: ${result.timingConflictCount} ခု (မူရင်းအချိန်ထက် ပိုရှည်နေသည်)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ErrorCrimson,
                                    modifier = Modifier.testTag("timing_conflict_badge")
                                )
                            }
                        }
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "အသင့်ဖြစ်သည်", tint = EmeraldSuccess)
                    }

                    if (isFinalMp4Ready) {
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
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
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
                                        "Gallery ထဲသို့ သိမ်းပြီးပါပြီ (${result.videoWidth}×${result.videoHeight})"
                                    } else {
                                        "MP4 သိမ်းမည် (${formatMs(result.durationMs)})"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    } else if (result.preparedAudioPath.isNotBlank()) {
                        PreparedVoiceoverAudioPlayer(
                            audioPath = result.preparedAudioPath,
                            durationMs = result.durationMs
                        )
                        Surface(
                            color = DeepNavy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("part3_ready_badge")
                        ) {
                            Text(
                                text = "မူရင်းအသံ 0% ဖယ်ရှားပြီး AI Voiceover WAV နှင့် ${result.subtitleFontUsed} Subtitle (${result.subtitleCues.size} ခု) အသင့်ဖြစ်ပါပြီ။ အထက်ပါ “ဗီဒီယို ထုတ်လုပ်မည်” ကို နှိပ်ပါ။",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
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
                        contentDescription = "ပြီးစီးပြီး",
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(22.dp)
                    )
                }
                PipelineStepStatus.IN_PROGRESS -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = NeonCyan,
                        strokeWidth = 2.5.dp
                    )
                }
                PipelineStepStatus.FAILED -> {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "မအောင်မြင်ပါ",
                        tint = ErrorCrimson,
                        modifier = Modifier.size(22.dp)
                    )
                }
                PipelineStepStatus.PENDING -> {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, OutlineCyanGlow, CircleShape)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.type.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (step.status == PipelineStepStatus.PENDING) SoftBlueText else TextWhite
                )
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (step.status == PipelineStepStatus.FAILED) ErrorCrimson else SoftBlueText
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

@Composable
private fun PreparedVoiceoverAudioPlayer(
    audioPath: String,
    durationMs: Long
) {
    var isPlaying by remember(audioPath) { mutableStateOf(false) }
    var isMuted by remember(audioPath) { mutableStateOf(false) }
    var isPrepared by remember(audioPath) { mutableStateOf(false) }
    var playbackError by remember(audioPath) { mutableStateOf<String?>(null) }
    var currentPosMs by remember(audioPath) { mutableLongStateOf(0L) }
    var totalDurationMs by remember(audioPath, durationMs) {
        mutableLongStateOf(durationMs.coerceAtLeast(1000L))
    }

    val playerRef = remember(audioPath) { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(audioPath) {
        runCatching {
            playerRef.value?.release()
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(audioPath)
                setOnPreparedListener { prepared ->
                    isPrepared = true
                    playbackError = null
                    if (prepared.duration > 0) {
                        totalDurationMs = prepared.duration.toLong()
                    }
                    val vol = if (isMuted) 0f else 1f
                    prepared.setVolume(vol, vol)
                }
                setOnCompletionListener {
                    isPlaying = false
                    currentPosMs = 0L
                }
                setOnErrorListener { _, what, extra ->
                    playbackError = "အသံဖိုင် ဖွင့်၍မရပါ ($what/$extra)"
                    isPlaying = false
                    true
                }
                prepareAsync()
            }
            playerRef.value = mp
        }.onFailure { err ->
            playbackError = err.message ?: "အသံဖိုင် ဖွင့်၍မရပါ"
        }
    }

    LaunchedEffect(isPlaying, isPrepared, audioPath) {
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

    LaunchedEffect(isPlaying, isPrepared) {
        val mp = playerRef.value ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        runCatching {
            if (isPlaying) mp.start() else if (mp.isPlaying) mp.pause()
        }
    }

    DisposableEffect(audioPath) {
        onDispose {
            runCatching {
                playerRef.value?.stop()
                playerRef.value?.release()
            }
            playerRef.value = null
        }
    }

    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("prepared_audio_player")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("prepared_audio_play_pause")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "အသံခေတ္တရပ်မည်" else "AI Voiceover နားထောင်မည်",
                        tint = NeonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "AI Voiceover WAV (မူရင်းအသံ 0%)",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${formatMs(currentPosMs)} / ${formatMs(totalDurationMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextWhite
                    )
                }

                IconButton(
                    onClick = { isMuted = !isMuted },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isMuted) "အသံဖွင့်မည်" else "အသံပိတ်မည်",
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (playbackError != null) {
                Text(
                    text = playbackError!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = ErrorCrimson,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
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

