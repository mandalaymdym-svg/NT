package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.media.VideoProcessor
import com.example.model.BlurOverlayConfig
import com.example.model.LogoConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.MyanmarFont
import com.example.viewmodel.formatMs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun LivePreviewStage(
    videoMeta: VideoMeta?,
    activeToolTab: StudioToolTab?,
    subtitleConfig: SubtitleConfig,
    blurConfig: BlurOverlayConfig,
    logoConfig: LogoConfig,
    watermarkConfig: WatermarkConfig,
    sampleSubtitleText: String,
    onUploadClick: () -> Unit,
    onBlurDragged: (Float) -> Unit,
    onLogoDragged: (Float, Float) -> Unit,
    onWatermarkDragged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(videoMeta?.uri) { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var currentPosMs by remember(videoMeta?.uri) { mutableLongStateOf(0L) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }
    val textureViewRef = remember { mutableStateOf<TextureView?>(null) }
    var blurredBackdrop by remember(videoMeta?.uri) { mutableStateOf<Bitmap?>(null) }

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

    // Periodically sample a tiny frame from TextureView to render genuine frosted backdrop blur
    LaunchedEffect(
        videoMeta?.uri,
        isPlaying,
        blurConfig.enabled,
        blurConfig.frostIntensity,
        currentPosMs / 250L
    ) {
        if (videoMeta != null && blurConfig.enabled) {
            val tv = textureViewRef.value
            if (tv != null && tv.isAvailable) {
                val raw = runCatching { tv.getBitmap(90, 160) }.getOrNull()
                if (raw != null) {
                    val radius = (2 + (blurConfig.frostIntensity * 7f).roundToInt()).coerceIn(2, 9)
                    val blurred = withContext(Dispatchers.Default) {
                        VideoProcessor.fastStackBlur(raw, radius)
                    }
                    raw.recycle()
                    blurredBackdrop = blurred
                }
            }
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
            blurredBackdrop = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 9:16 Studio Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth(0.72f)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF0A0C12))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
        ) {
            val stageW = constraints.maxWidth.toFloat()
            val stageH = constraints.maxHeight.toFloat()
            val density = LocalDensity.current

            if (videoMeta == null) {
                // Empty State Upload Prompt
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = onUploadClick)
                        .padding(20.dp)
                        .testTag("empty_upload_box"),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(68.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = "Upload video",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "9:16 Recap Canvas",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Upload any video to preview live Burmese subtitles, frosted blur, logo & watermark",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onUploadClick,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("upload_video_button")
                    ) {
                        Text("Upload Video")
                    }
                }
            } else {
                // Real Video Playback via TextureView (composites cleanly beneath Compose overlays!)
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
                                textureViewRef.value = this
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
                        update = { tv -> textureViewRef.value = tv },
                        modifier = if (videoAspect > 0.65f) {
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(videoAspect)
                        } else {
                            Modifier.fillMaxSize()
                        }
                    )
                }

                // 1. LIVE Translucent Frosted Blur Box (NEVER solid black — real blurred video + frosted tint)
                if (blurConfig.enabled) {
                    val boxW = maxWidth * blurConfig.widthFraction
                    val boxH = maxHeight * blurConfig.heightFraction
                    val offsetX = ((maxWidth * blurConfig.centerX) - (boxW / 2f)).coerceIn(0.dp, maxWidth - boxW)
                    val offsetY = ((maxHeight * blurConfig.centerY) - (boxH / 2f)).coerceIn(0.dp, maxHeight - boxH)
                    val latestBlurY by rememberUpdatedState(blurConfig.centerY)
                    val blurFocused = activeToolTab == StudioToolTab.BLUR

                    Box(
                        modifier = Modifier
                            .offset(x = offsetX, y = offsetY)
                            .width(boxW)
                            .height(boxH)
                            .clip(RoundedCornerShape(10.dp))
                            .pointerInput(stageH, blurFocused) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nextY = (latestBlurY + dragAmount.y / stageH).coerceIn(0.10f, 0.94f)
                                    onBlurDragged(nextY)
                                }
                            }
                    ) {
                        val backdrop = blurredBackdrop
                        if (backdrop != null && !backdrop.isRecycled) {
                            // Crop the exact portion behind the blur box from the blurred video frame
                            val cropX = ((blurConfig.centerX - blurConfig.widthFraction / 2f).coerceIn(0f, 0.95f) * backdrop.width).roundToInt()
                            val cropY = ((blurConfig.centerY - blurConfig.heightFraction / 2f).coerceIn(0f, 0.95f) * backdrop.height).roundToInt()
                            val cropW = (blurConfig.widthFraction * backdrop.width).roundToInt().coerceIn(2, backdrop.width - cropX)
                            val cropH = (blurConfig.heightFraction * backdrop.height).roundToInt().coerceIn(2, backdrop.height - cropY)
                            val cropped = remember(backdrop, cropX, cropY, cropW, cropH) {
                                runCatching { Bitmap.createBitmap(backdrop, cropX, cropY, cropW, cropH) }.getOrNull()
                            }
                            if (cropped != null) {
                                Image(
                                    bitmap = cropped.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.10f + 0.10f * blurConfig.frostIntensity),
                                            Color(0xFFDCE8F8).copy(alpha = 0.14f + 0.14f * blurConfig.frostIntensity),
                                            Color.White.copy(alpha = 0.08f + 0.08f * blurConfig.frostIntensity)
                                        )
                                    )
                                )
                                .border(
                                    width = if (blurFocused) 1.5.dp else 1.dp,
                                    color = if (blurFocused) CyanSecondary else Color.White.copy(alpha = 0.34f),
                                    shape = RoundedCornerShape(10.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (blurFocused) {
                                Icon(
                                    imageVector = Icons.Rounded.DragIndicator,
                                    contentDescription = "Drag blur up or down",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 2. LIVE Draggable Circular Logo
                val latestLogoX by rememberUpdatedState(logoConfig.xFraction)
                val latestLogoY by rememberUpdatedState(logoConfig.yFraction)
                val logoFocused = activeToolTab == StudioToolTab.LOGO_WATERMARK
                val logoDiameterPx = (stageW * logoConfig.sizeFraction).coerceIn(36f, stageW * 0.35f)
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
                        .background(Color.White.copy(alpha = 0.15f))
                        .border(
                            width = if (logoFocused) 2.dp else 1.5.dp,
                            color = if (logoFocused) CoralAccent else Color.White.copy(alpha = 0.85f),
                            shape = CircleShape
                        )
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
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 3. LIVE Draggable Watermark Name (exact measured center matching GlVideoRenderer)
                val latestWmX by rememberUpdatedState(watermarkConfig.xFraction)
                val latestWmY by rememberUpdatedState(watermarkConfig.yFraction)
                var wmSize by remember { mutableStateOf(IntSize(100, 32)) }
                Box(
                    modifier = Modifier
                        .onSizeChanged { wmSize = it }
                        .offset {
                            val halfW = wmSize.width / 2f
                            val halfH = wmSize.height / 2f
                            IntOffset(
                                ((stageW * watermarkConfig.xFraction) - halfW).roundToInt()
                                    .coerceIn(6, (stageW - wmSize.width - 6).roundToInt().coerceAtLeast(8)),
                                ((stageH * watermarkConfig.yFraction) - halfH).roundToInt()
                                    .coerceIn(6, (stageH - wmSize.height - 6).roundToInt().coerceAtLeast(8))
                            )
                        }
                        .then(
                            if (logoFocused) {
                                Modifier.border(
                                    1.dp,
                                    CyanSecondary.copy(alpha = 0.65f),
                                    RoundedCornerShape(6.dp)
                                )
                            } else Modifier
                        )
                        .pointerInput(stageW, stageH) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val nextX = (latestWmX + dragAmount.x / stageW).coerceIn(0.10f, 0.90f)
                                val nextY = (latestWmY + dragAmount.y / stageH).coerceIn(0.05f, 0.95f)
                                onWatermarkDragged(nextX, nextY)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = watermarkConfig.text.ifBlank { "NT Recap" },
                        color = Color(watermarkConfig.textColorArgb).copy(alpha = watermarkConfig.opacity),
                        fontSize = (watermarkConfig.fontSizeSp * 0.72f).sp,
                        fontWeight = FontWeight.Bold,
                        style = TextStyle(fontFamily = MyanmarFont)
                    )
                }

                // 4. LIVE Burmese Subtitle Preview (exact measured vertical center matching GlVideoRenderer)
                val subFontSize = (subtitleConfig.fontSizeSp * 0.72f).sp
                val subWeight = if (subtitleConfig.isBold) FontWeight.Bold else FontWeight.Normal
                val subOutlineColor = Color(subtitleConfig.outlineColorArgb)
                val subTextColor = Color(subtitleConfig.textColorArgb)
                var subSize by remember { mutableStateOf(IntSize(200, 48)) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { subSize = it }
                        .offset {
                            val centerY = (stageH * subtitleConfig.verticalPosition) - (subSize.height / 2f)
                            IntOffset(
                                0,
                                centerY.roundToInt().coerceIn(
                                    12,
                                    (stageH - subSize.height - 12).roundToInt().coerceAtLeast(16)
                                )
                            )
                        }
                        .padding(horizontal = 14.dp),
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
                                    width = subtitleConfig.outlineThickness * 1.8f,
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

        // Playback Controls Bar (when video is uploaded)
        if (videoMeta != null) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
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
                        modifier = Modifier.testTag("preview_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text(
                        text = formatMs(currentPosMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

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
                            .weight(1f)
                            .padding(horizontal = 6.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        )
                    )

                    Text(
                        text = formatMs(videoMeta.durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSecondary
                    )

                    IconButton(
                        onClick = { isMuted = !isMuted },
                        modifier = Modifier.testTag("preview_mute_toggle")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
