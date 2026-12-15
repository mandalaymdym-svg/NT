package com.example.ui.components

import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.Build
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.BlurOverlayConfig
import com.example.model.LogoConfig
import com.example.model.SubtitleConfig
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.MyanmarFont
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun LivePreviewStage(
    videoMeta: VideoMeta?,
    subtitleConfig: SubtitleConfig,
    blurConfig: BlurOverlayConfig,
    logoConfig: LogoConfig,
    watermarkConfig: WatermarkConfig,
    sampleSubtitleText: String,
    onUploadClick: () -> Unit,
    onLogoDragged: (Float, Float) -> Unit,
    onWatermarkDragged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(videoMeta?.uri) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var currentPosMs by remember(videoMeta?.uri) { mutableLongStateOf(0L) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(isPlaying, videoMeta?.uri) {
        while (isPlaying && videoMeta != null) {
            val mp = mediaPlayerRef.value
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

    LaunchedEffect(isMuted) {
        val vol = if (isMuted) 0f else 1f
        runCatching { mediaPlayerRef.value?.setVolume(vol, vol) }
    }

    DisposableEffect(videoMeta?.uri) {
        onDispose {
            runCatching {
                mediaPlayerRef.value?.stop()
                mediaPlayerRef.value?.release()
            }
            mediaPlayerRef.value = null
        }
    }

    // Pinned side-by-side 9:16 Studio Deck so preview stays stuck at top while editing tools below
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: 9:16 Live Preview Frame (always visible & interactive!)
            BoxWithConstraints(
                modifier = Modifier
                    .height(258.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0A0C12))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                val stageW = constraints.maxWidth.toFloat()
                val stageH = constraints.maxHeight.toFloat()
                val density = LocalDensity.current

                if (videoMeta == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(onClick = onUploadClick)
                            .padding(10.dp)
                            .testTag("empty_upload_box"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = "Upload video",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "9:16 Preview",
                            style = MaterialTheme.typography.titleSmall,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Tap to upload",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val effW = if (videoMeta.rotation == 90 || videoMeta.rotation == 270) videoMeta.height else videoMeta.width
                    val effH = if (videoMeta.rotation == 90 || videoMeta.rotation == 270) videoMeta.width else videoMeta.height
                    val videoAspect = effW.toFloat() / effH.coerceAtLeast(1).toFloat()

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF141824), Color(0xFF0A0C12), Color(0xFF141824))
                                )
                            ),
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
                                                mediaPlayerRef.value?.release()
                                                val player = MediaPlayer().apply {
                                                    setDataSource(context, videoMeta.uri)
                                                    setSurface(Surface(surfaceTex))
                                                    isLooping = true
                                                    setOnPreparedListener { mp ->
                                                        val vol = if (isMuted) 0f else 1f
                                                        mp.setVolume(vol, vol)
                                                        if (isPlaying) mp.start()
                                                    }
                                                    prepareAsync()
                                                }
                                                mediaPlayerRef.value = player
                                            }
                                        }

                                        override fun onSurfaceTextureSizeChanged(
                                            surface: SurfaceTexture,
                                            width: Int,
                                            height: Int
                                        ) = Unit

                                        override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                                            runCatching {
                                                mediaPlayerRef.value?.stop()
                                                mediaPlayerRef.value?.release()
                                            }
                                            mediaPlayerRef.value = null
                                            return true
                                        }

                                        override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                                    }
                                }
                            },
                            modifier = if (videoAspect > 0.65f) {
                                Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(videoAspect)
                            } else {
                                Modifier.fillMaxSize()
                            }
                        )
                    }

                    // 1. LIVE Translucent Frosted Blur Box
                    if (blurConfig.enabled) {
                        val boxW = maxWidth * blurConfig.widthFraction
                        val boxH = maxHeight * blurConfig.heightFraction
                        val offsetX = (maxWidth * blurConfig.centerX) - (boxW / 2f)
                        val offsetY = (maxHeight * blurConfig.centerY) - (boxH / 2f)

                        Box(
                            modifier = Modifier
                                .offset(
                                    x = offsetX.coerceIn(0.dp, maxWidth - boxW),
                                    y = offsetY.coerceIn(0.dp, maxHeight - boxH)
                                )
                                .width(boxW)
                                .height(boxH)
                                .clip(RoundedCornerShape(6.dp))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Modifier.blur((8f + blurConfig.frostIntensity * 12f).dp)
                                        } else Modifier
                                    )
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.16f + 0.14f * blurConfig.frostIntensity),
                                                Color(0xFFDDE7F5).copy(alpha = 0.22f + 0.16f * blurConfig.frostIntensity),
                                                Color.White.copy(alpha = 0.14f + 0.12f * blurConfig.frostIntensity)
                                            )
                                        )
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = Color.White.copy(alpha = 0.34f),
                                        shape = RoundedCornerShape(6.dp)
                                    )
                            )
                        }
                    }

                    // 2. LIVE Draggable Circular Logo
                    val latestLogoX by rememberUpdatedState(logoConfig.xFraction)
                    val latestLogoY by rememberUpdatedState(logoConfig.yFraction)
                    val logoDiameterPx = (stageW * logoConfig.sizeFraction).coerceIn(22f, stageW * 0.35f)
                    val logoDiameterDp = with(density) { logoDiameterPx.toDp() }
                    val logoCenterPxX = (stageW * logoConfig.xFraction).coerceIn(logoDiameterPx / 2f, stageW - logoDiameterPx / 2f)
                    val logoCenterPxY = (stageH * logoConfig.yFraction).coerceIn(logoDiameterPx / 2f, stageH - logoDiameterPx / 2f)

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (logoCenterPxX - logoDiameterPx / 2f).roundToInt(),
                                    (logoCenterPxY - logoDiameterPx / 2f).roundToInt()
                                )
                            }
                            .size(logoDiameterDp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            .pointerInput(stageW, stageH) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nextX = (latestLogoX + dragAmount.x / stageW).coerceIn(0.08f, 0.92f)
                                    val nextY = (latestLogoY + dragAmount.y / stageH).coerceIn(0.06f, 0.94f)
                                    onLogoDragged(nextX, nextY)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoConfig.imageUri != null) {
                            AsyncImage(
                                model = logoConfig.imageUri,
                                contentDescription = "Circular logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "NT",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // 3. LIVE Draggable Watermark
                    val latestWmX by rememberUpdatedState(watermarkConfig.xFraction)
                    val latestWmY by rememberUpdatedState(watermarkConfig.yFraction)
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    ((stageW * watermarkConfig.xFraction) - 38f).roundToInt()
                                        .coerceIn(4, (stageW - 76f).roundToInt().coerceAtLeast(6)),
                                    ((stageH * watermarkConfig.yFraction) - 12f).roundToInt()
                                        .coerceIn(4, (stageH - 24f).roundToInt().coerceAtLeast(6))
                                )
                            }
                            .pointerInput(stageW, stageH) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nextX = (latestWmX + dragAmount.x / stageW).coerceIn(0.10f, 0.90f)
                                    val nextY = (latestWmY + dragAmount.y / stageH).coerceIn(0.05f, 0.95f)
                                    onWatermarkDragged(nextX, nextY)
                                }
                            }
                    ) {
                        Text(
                            text = watermarkConfig.text.ifBlank { "NT Recap" },
                            color = Color(watermarkConfig.textColorArgb).copy(alpha = watermarkConfig.opacity),
                            fontSize = (watermarkConfig.fontSizeSp * 0.62f).sp,
                            fontWeight = FontWeight.Bold,
                            style = TextStyle(fontFamily = MyanmarFont)
                        )
                    }

                    // 4. LIVE Burmese Subtitle Preview
                    val subFontSize = (subtitleConfig.fontSizeSp * 0.46f).sp
                    val subWeight = if (subtitleConfig.isBold) FontWeight.Bold else FontWeight.Normal
                    val subOutlineColor = Color(subtitleConfig.outlineColorArgb)
                    val subTextColor = Color(subtitleConfig.textColorArgb)
                    val subYOffset = (maxHeight * subtitleConfig.verticalPosition) - 16.dp

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = subYOffset.coerceIn(10.dp, maxHeight - 40.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (subOutlineColor.alpha > 0f) {
                            Text(
                                text = sampleSubtitleText,
                                textAlign = TextAlign.Center,
                                style = TextStyle(
                                    fontFamily = MyanmarFont,
                                    fontWeight = subWeight,
                                    fontSize = subFontSize,
                                    lineHeight = (subFontSize.value * 1.32f).sp,
                                    color = subOutlineColor,
                                    drawStyle = Stroke(
                                        width = subtitleConfig.outlineThickness * 1.1f,
                                        join = StrokeJoin.Round
                                    )
                                )
                            )
                        }
                        Text(
                            text = sampleSubtitleText,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = MyanmarFont,
                                fontWeight = subWeight,
                                fontSize = subFontSize,
                                lineHeight = (subFontSize.value * 1.32f).sp,
                                color = subTextColor
                            )
                        )
                    }
                }
            }

            // Right: Compact Video Controls & Upload Info (keeps total pinned top height compact!)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = videoMeta?.displayName ?: "No video selected",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (videoMeta != null) {
                        "${videoMeta.width}×${videoMeta.height} • Full ${formatMs(videoMeta.durationMs)}"
                    } else {
                        "Pick a video to preview subtitles, frosted blur & logo live"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanSecondary
                )

                if (videoMeta == null) {
                    Button(
                        onClick = onUploadClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .testTag("upload_video_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Upload Video", style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    OutlinedButton(
                        onClick = onUploadClick,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .testTag("change_video_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Change Video", style = MaterialTheme.typography.labelMedium)
                    }

                    // Play / Pause + Time + Mute row
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = {
                                        val mp = mediaPlayerRef.value
                                        if (mp != null) {
                                            runCatching {
                                                if (isPlaying) mp.pause() else mp.start()
                                                isPlaying = !isPlaying
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("preview_play_pause")
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Text(
                                    text = "${formatMs(currentPosMs)} / ${formatMs(videoMeta.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                IconButton(
                                    onClick = { isMuted = !isMuted },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("preview_mute_toggle")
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
                                value = if (videoMeta.durationMs > 0L) {
                                    (currentPosMs.toFloat() / videoMeta.durationMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f,
                                onValueChange = { frac ->
                                    val target = (frac * videoMeta.durationMs).toInt()
                                    currentPosMs = target.toLong()
                                    runCatching { mediaPlayerRef.value?.seekTo(target) }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp),
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary
                                )
                            )
                        }
                    }

                    Text(
                        text = "Drag logo or watermark directly on preview",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
