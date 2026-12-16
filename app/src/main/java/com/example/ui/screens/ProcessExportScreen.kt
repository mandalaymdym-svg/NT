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
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MyanmarFont
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProcessExportScreen(
    uiState: StudioUiState,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDownloadVideo: () -> Unit,
    onDownloadThumbnail: () -> Unit,
    onRegenerateHeadline: (String) -> Unit,
    onCopyNotice: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current

    BackHandler {
        if (uiState.isProcessing) onCancel()
        onBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Recap Export Pipeline",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = uiState.statusHeadline,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.pipelineError != null) ErrorCrimson else CyanSecondary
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
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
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
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                            text = if (uiState.exportResult != null) "Completed" else "Processing...",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "${(uiState.overallProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (uiState.exportResult != null) EmeraldSuccess else CoralAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { uiState.overallProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        color = if (uiState.exportResult != null) EmeraldSuccess else CoralAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Text(
                        text = uiState.statusHeadline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Step-by-Step Pipeline Cards with Checkmarks
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.pipelineSteps.forEach { step ->
                    PipelineStepCard(step)
                }
            }

            // Error Recovery Banner
            if (uiState.pipelineError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.6f))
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
                            colors = ButtonDefaults.buttonColors(containerColor = CoralAccent),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Retry Pipeline")
                        }
                    }
                }
            }

            // 3. Rendered Full-Duration Video + Download + 9:16 Thumbnail + Hashtags & Caption
            val result = uiState.exportResult
            if (result != null) {
                // Full-Length Video Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f))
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
                                Text("Final 9:16 Recap Video", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Full Duration • ${formatMs(result.durationMs)} • H.264 + AAC",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = EmeraldSuccess
                                )
                                Text(
                                    text = "Voiceover Provider: ${result.voiceoverProviderSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanSecondary,
                                    modifier = Modifier.testTag("export_provider_badge")
                                )
                            }
                            Icon(Icons.Rounded.CheckCircle, contentDescription = "Ready", tint = EmeraldSuccess)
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
                                .height(52.dp)
                                .testTag("download_video_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess)
                        ) {
                            if (uiState.isSavingVideo) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.Black)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (result.savedVideoUri != null) {
                                        "Saved Full ${formatMs(result.durationMs)} Video to Gallery"
                                    } else {
                                        "Video Download (Full ${formatMs(result.durationMs)} Gallery)"
                                    },
                                    color = Color.Black,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 4. Best-Scene 9:16 Thumbnail Generator Card
                var editableHeadline by remember(result.thumbnailHeadline) {
                    mutableStateOf(result.thumbnailHeadline)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                            Icon(Icons.Rounded.Image, contentDescription = null, tint = AmberGold)
                            Column {
                                Text("9:16 Story Hook Thumbnail", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Best scene selected with top-center story headline",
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
                                .fillMaxWidth(0.65f)
                                .aspectRatio(9f / 16f)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = editableHeadline,
                                onValueChange = { editableHeadline = it },
                                label = { Text("Thumbnail Headline (ထိပ်အလယ် ခေါင်းစဉ်)") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                maxLines = 2
                            )
                            OutlinedButton(
                                onClick = { onRegenerateHeadline(editableHeadline) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(54.dp)
                            ) {
                                Text("Apply")
                            }
                        }

                        Button(
                            onClick = onDownloadThumbnail,
                            enabled = !uiState.isSavingThumbnail,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("download_thumbnail_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AmberGold)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = Color.Black)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (result.savedThumbnailUri != null) {
                                    "9:16 Thumbnail Saved to Gallery"
                                } else {
                                    "Download 9:16 Thumbnail"
                                },
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 5. Viral TikTok Hashtags & Caption + Copy All
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CyanSecondary.copy(alpha = 0.4f))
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
                                Icon(Icons.Rounded.Tag, contentDescription = null, tint = CyanSecondary)
                                Column {
                                    Text("TikTok Caption & Hashtags", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Story-matched tags to boost TikTok views",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = CyanSecondary)
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = result.tiktokCaption,
                                style = MaterialTheme.typography.bodyLarge.copy(fontFamily = MyanmarFont),
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            result.hashtags.forEach { tag ->
                                AssistChip(
                                    onClick = {},
                                    label = { Text(tag, color = CyanSecondary) },
                                    shape = RoundedCornerShape(10.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val combined = buildString {
                                    appendLine(result.thumbnailHeadline)
                                    appendLine()
                                    appendLine(result.tiktokCaption)
                                    appendLine()
                                    append(result.hashtags.joinToString(" "))
                                }
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("NT Recap TikTok Caption", combined))
                                onCopyNotice("Copied Caption & All Hashtags")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("copy_all_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = CyanSecondary)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.Black)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Copy All",
                                color = Color.Black,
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
        PipelineStepStatus.IN_PROGRESS -> CoralAccent
        PipelineStepStatus.FAILED -> ErrorCrimson
        PipelineStepStatus.PENDING -> MaterialTheme.colorScheme.outline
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
                        color = CoralAccent,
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
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = step.type.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (step.status == PipelineStepStatus.PENDING) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                .background(Color(0xFF0A0C12))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)),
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
                    color = Color.Black.copy(alpha = 0.72f),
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
                color = Color.Black.copy(alpha = 0.56f),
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

        // Compact playback scrubber & mute bar for exported video
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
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
                            tint = EmeraldSuccess,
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
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        thumbColor = EmeraldSuccess,
                        activeTrackColor = EmeraldSuccess
                    )
                )
            }
        }
    }
}
