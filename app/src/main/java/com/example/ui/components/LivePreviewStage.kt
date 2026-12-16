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
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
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
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.theme.MyanmarFont
import com.example.ui.theme.NotoSerifMyanmarFont
import com.example.ui.theme.OutlineSkySoft
import com.example.ui.theme.PadaukFont
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyPrimaryDeep
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun resolveComposeSubtitleFont(family: SubtitleFontFamily): FontFamily = when (family) {
    SubtitleFontFamily.NOTO_SANS_MYANMAR -> MyanmarFont
    SubtitleFontFamily.PADAUK -> PadaukFont
    SubtitleFontFamily.NOTO_SERIF_MYANMAR -> NotoSerifMyanmarFont
}

@Composable
fun LivePreviewStage(
    videoMeta: VideoMeta?,
    isUploadingVideo: Boolean,
    uploadProgress: Float,
    activeToolTab: StudioToolTab?,
    subtitleConfig: SubtitleConfig,
    blurConfig: BlurOverlayConfig,
    logoConfig: LogoConfig,
    watermarkConfig: WatermarkConfig,
    sampleSubtitleText: String,
    onUploadClick: () -> Unit,
    onBlurDragged: (Float, Float) -> Unit,
    onBlurResized: (Float, Float) -> Unit,
    onLogoDragged: (Float, Float) -> Unit,
    onWatermarkDragged: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember(videoMeta?.uri) { mutableStateOf(true) }
    var volumeLevel by remember { mutableFloatStateOf(1f) }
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

    LaunchedEffect(volumeLevel) {
        runCatching { mediaPlayerRef.value?.setVolume(volumeLevel, volumeLevel) }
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

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticky_live_preview")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Sticky 9:16 Live Preview Frame with Real-Time Overlays
            BoxWithConstraints(
                modifier = Modifier
                    .height(248.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF0F172A))
                    .border(1.5.dp, OutlineSkySoft, RoundedCornerShape(14.dp))
            ) {
                val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val density = LocalDensity.current

                if (videoMeta == null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFFE0F2FE), Color(0xFFF8FBFF))
                                )
                            )
                            .clickable(enabled = !isUploadingVideo, onClick = onUploadClick)
                            .padding(10.dp)
                            .testTag("empty_upload_box"),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (isUploadingVideo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(32.dp),
                                color = SkyPrimary,
                                strokeWidth = 3.dp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Loading video...",
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyPrimaryDeep,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { uploadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth(0.8f)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = SkyPrimary
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(SkyPrimary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VideoLibrary,
                                    contentDescription = "Select video from storage",
                                    tint = SkyPrimaryDeep,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "9:16 Live Preview",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Tap to pick movie",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF475569),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else {
                    val videoAspect = videoMeta.effectiveWidth.toFloat() / videoMeta.effectiveHeight.coerceAtLeast(1).toFloat()

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF1E293B))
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
                                                        mp.setVolume(volumeLevel, volumeLevel)
                                                        if (currentPosMs > 0L) {
                                                            runCatching { mp.seekTo(currentPosMs.toInt()) }
                                                        }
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

                    // 1. LIVE Soft Translucent Blur Overlay (Draggable + Resizable Handles when Editing!)
                    if (blurConfig.enabled) {
                        val isEditingBlur = activeToolTab == StudioToolTab.BLUR
                        val boxW = maxWidth * blurConfig.widthFraction
                        val boxH = maxHeight * blurConfig.heightFraction
                        val offsetX = ((maxWidth * blurConfig.centerX) - (boxW / 2f)).coerceIn(0.dp, (maxWidth - boxW).coerceAtLeast(0.dp))
                        val offsetY = ((maxHeight * blurConfig.centerY) - (boxH / 2f)).coerceIn(0.dp, (maxHeight - boxH).coerceAtLeast(0.dp))
                        val latestBlurX by rememberUpdatedState(blurConfig.centerX)
                        val latestBlurY by rememberUpdatedState(blurConfig.centerY)
                        val latestBlurW by rememberUpdatedState(blurConfig.widthFraction)
                        val latestBlurH by rememberUpdatedState(blurConfig.heightFraction)
                        val cornerDp = (minOf(boxW.value, boxH.value) * 0.5f * blurConfig.cornerRadiusFraction).dp

                        Box(
                            modifier = Modifier
                                .offset(x = offsetX, y = offsetY)
                                .width(boxW)
                                .height(boxH)
                                .clip(RoundedCornerShape(cornerDp))
                                .pointerInput(stageW, stageH, isEditingBlur) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val halfW = latestBlurW / 2f
                                        val halfH = latestBlurH / 2f
                                        val nextX = (latestBlurX + dragAmount.x / stageW).coerceIn(halfW, 1f - halfW)
                                        val nextY = (latestBlurY + dragAmount.y / stageH).coerceIn(halfH, 1f - halfH)
                                        onBlurDragged(nextX, nextY)
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Modifier.blur((6f + blurConfig.frostIntensity * 14f).dp)
                                        } else Modifier
                                    )
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color(0xFFE6F4FF).copy(alpha = (0.14f + blurConfig.opacity * 0.44f).coerceIn(0.10f, 0.72f)),
                                                Color(0xFFCCE7FB).copy(alpha = (0.08f + blurConfig.opacity * 0.28f).coerceIn(0.05f, 0.55f))
                                            )
                                        )
                                    )
                                    .border(
                                        width = if (isEditingBlur) 1.5.dp else 0.7.dp,
                                        color = if (isEditingBlur) SkyPrimary else Color.White.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(cornerDp)
                                    )
                            )

                            if (isEditingBlur) {
                                // Bottom-right resize handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(SkyPrimary)
                                        .border(1.dp, Color.White, CircleShape)
                                        .pointerInput(stageW, stageH) {
                                            detectDragGestures { change, dragAmount ->
                                                change.consume()
                                                val nextW = (latestBlurW + dragAmount.x / stageW).coerceIn(0.20f, 1.0f)
                                                val nextH = (latestBlurH + dragAmount.y / stageH).coerceIn(0.04f, 0.40f)
                                                onBlurResized(nextW, nextH)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OpenWith,
                                        contentDescription = "Resize blur region",
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 2. LIVE Draggable Circular Logo with Opacity
                    val latestLogoX by rememberUpdatedState(logoConfig.xFraction)
                    val latestLogoY by rememberUpdatedState(logoConfig.yFraction)
                    val logoDiameterPx = (stageW * logoConfig.sizeFraction).coerceIn(22f, stageW * 0.36f)
                    val logoDiameterDp = with(density) { logoDiameterPx.toDp() }
                    val logoMinX = logoDiameterPx / (2f * stageW)
                    val logoMinY = logoDiameterPx / (2f * stageH)
                    val logoCenterPxX = (stageW * logoConfig.xFraction).coerceIn(logoDiameterPx / 2f, stageW - logoDiameterPx / 2f)
                    val logoCenterPxY = (stageH * logoConfig.yFraction).coerceIn(logoDiameterPx / 2f, stageH - logoDiameterPx / 2f)

                    if (logoConfig.imageUri != null || activeToolTab == StudioToolTab.LOGO) {
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (logoCenterPxX - logoDiameterPx / 2f).roundToInt(),
                                        (logoCenterPxY - logoDiameterPx / 2f).roundToInt()
                                    )
                                }
                                .size(logoDiameterDp)
                                .alpha(logoConfig.opacity.coerceIn(0.1f, 1f))
                                .clip(CircleShape)
                                .background(if (logoConfig.imageUri == null) Color.White.copy(alpha = 0.20f) else Color.Transparent)
                                .border(
                                    width = if (activeToolTab == StudioToolTab.LOGO) 1.5.dp else 1.dp,
                                    color = if (activeToolTab == StudioToolTab.LOGO) SkyPrimary else Color.White.copy(alpha = 0.85f),
                                    shape = CircleShape
                                )
                                .pointerInput(stageW, stageH, logoDiameterPx) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val nextX = (latestLogoX + dragAmount.x / stageW).coerceIn(logoMinX, 1f - logoMinX)
                                        val nextY = (latestLogoY + dragAmount.y / stageH).coerceIn(logoMinY, 1f - logoMinY)
                                        onLogoDragged(nextX, nextY)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (logoConfig.imageUri != null) {
                                AsyncImage(
                                    model = logoConfig.imageUri,
                                    contentDescription = "Circular brand logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = "LOGO",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // 3. LIVE Draggable Watermark
                    val latestWmX by rememberUpdatedState(watermarkConfig.xFraction)
                    val latestWmY by rememberUpdatedState(watermarkConfig.yFraction)
                    val wmWeight = when (watermarkConfig.fontWeight) {
                        WatermarkFontWeight.NORMAL -> FontWeight.Normal
                        WatermarkFontWeight.MEDIUM -> FontWeight.Medium
                        WatermarkFontWeight.BOLD -> FontWeight.Bold
                    }
                    val wmDisplayText = watermarkConfig.text.ifBlank { "NauntToe Recap" }
                    val wmFontSp = (watermarkConfig.fontSizeSp * 0.56f).sp

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    ((stageW * watermarkConfig.xFraction) - 42f).roundToInt()
                                        .coerceIn(4, (stageW - 84f).roundToInt().coerceAtLeast(6)),
                                    ((stageH * watermarkConfig.yFraction) - 12f).roundToInt()
                                        .coerceIn(4, (stageH - 24f).roundToInt().coerceAtLeast(6))
                                )
                            }
                            .then(
                                if (activeToolTab == StudioToolTab.WATERMARK) {
                                    Modifier
                                        .border(1.dp, SkyPrimary, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 3.dp, vertical = 1.dp)
                                } else Modifier
                            )
                            .pointerInput(stageW, stageH) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val nextX = (latestWmX + dragAmount.x / stageW).coerceIn(0.08f, 0.92f)
                                    val nextY = (latestWmY + dragAmount.y / stageH).coerceIn(0.05f, 0.95f)
                                    onWatermarkDragged(nextX, nextY)
                                }
                            }
                    ) {
                        if (watermarkConfig.outlineEnabled) {
                            Text(
                                text = wmDisplayText,
                                fontSize = wmFontSp,
                                fontWeight = wmWeight,
                                style = TextStyle(
                                    fontFamily = MyanmarFont,
                                    color = Color.Black.copy(alpha = watermarkConfig.opacity * 0.8f),
                                    drawStyle = Stroke(width = 2.4f, join = StrokeJoin.Round)
                                )
                            )
                        }
                        Text(
                            text = wmDisplayText,
                            fontSize = wmFontSp,
                            fontWeight = wmWeight,
                            style = TextStyle(
                                fontFamily = MyanmarFont,
                                color = Color(watermarkConfig.textColorArgb).copy(alpha = watermarkConfig.opacity),
                                shadow = if (watermarkConfig.shadowEnabled) {
                                    Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1.5f), 3f)
                                } else null
                            )
                        )
                    }

                    // 4. LIVE Myanmar Unicode Subtitle Preview (All Card 1 Properties)
                    val subFontSize = (subtitleConfig.fontSizeSp * 0.44f).sp
                    val subFontFamily = resolveComposeSubtitleFont(subtitleConfig.fontFamily)
                    val subWeight = if (subtitleConfig.isBold) FontWeight.Bold else FontWeight.Normal
                    val subOutlineColor = Color(subtitleConfig.outlineColorArgb)
                    val subTextColor = Color(subtitleConfig.textColorArgb)
                    val subAlign = when (subtitleConfig.textAlignment) {
                        SubtitleTextAlign.LEFT -> TextAlign.Start
                        SubtitleTextAlign.CENTER -> TextAlign.Center
                        SubtitleTextAlign.RIGHT -> TextAlign.End
                    }
                    val subBoxAlignment = when (subtitleConfig.textAlignment) {
                        SubtitleTextAlign.LEFT -> Alignment.CenterStart
                        SubtitleTextAlign.CENTER -> Alignment.Center
                        SubtitleTextAlign.RIGHT -> Alignment.CenterEnd
                    }
                    val subBoxW = maxWidth * subtitleConfig.maxWidthFraction
                    val subOffsetX = ((maxWidth * subtitleConfig.horizontalPosition) - (subBoxW / 2f))
                        .coerceIn(4.dp, (maxWidth - subBoxW - 4.dp).coerceAtLeast(4.dp))
                    val subOffsetY = ((maxHeight * subtitleConfig.verticalPosition) - 18.dp)
                        .coerceIn(8.dp, (maxHeight - 44.dp).coerceAtLeast(8.dp))

                    Box(
                        modifier = Modifier
                            .offset(x = subOffsetX, y = subOffsetY)
                            .width(subBoxW)
                            .then(
                                if (subtitleConfig.backgroundOpacity > 0.01f) {
                                    Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = subtitleConfig.backgroundOpacity.coerceIn(0f, 0.85f)))
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                } else Modifier.padding(horizontal = 2.dp)
                            ),
                        contentAlignment = subBoxAlignment
                    ) {
                        if (subOutlineColor.alpha > 0f) {
                            Text(
                                text = sampleSubtitleText,
                                textAlign = subAlign,
                                style = TextStyle(
                                    fontFamily = subFontFamily,
                                    fontWeight = subWeight,
                                    fontSize = subFontSize,
                                    lineHeight = (subFontSize.value * subtitleConfig.lineSpacingMultiplier).sp,
                                    color = subOutlineColor,
                                    drawStyle = Stroke(
                                        width = subtitleConfig.outlineThickness * 1.05f,
                                        join = StrokeJoin.Round
                                    )
                                )
                            )
                        }
                        Text(
                            text = sampleSubtitleText,
                            textAlign = subAlign,
                            style = TextStyle(
                                fontFamily = subFontFamily,
                                fontWeight = subWeight,
                                fontSize = subFontSize,
                                lineHeight = (subFontSize.value * subtitleConfig.lineSpacingMultiplier).sp,
                                color = subTextColor,
                                shadow = if (subtitleConfig.shadowEnabled) {
                                    Shadow(
                                        color = Color.Black.copy(alpha = 0.85f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 4f
                                    )
                                } else null
                            )
                        )
                    }
                }
            }

            // Right: Video Info, Duration, Aspect Ratio, Play/Pause, Seek, Volume Controls
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = videoMeta?.displayName ?: "No movie selected",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (videoMeta != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${videoMeta.aspectRatioLabel} • ${videoMeta.effectiveWidth}×${videoMeta.effectiveHeight} • ${formatMs(videoMeta.durationMs)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("preview_video_metadata")
                        )
                    }
                } else {
                    Text(
                        text = "Select a video from Android storage to preview overlays live",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (videoMeta == null) {
                    Button(
                        onClick = onUploadClick,
                        enabled = !isUploadingVideo,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("upload_video_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (isUploadingVideo) "Loading..." else "Upload Video",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onUploadClick,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OutlineSkySoft),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(36.dp)
                            .testTag("change_video_button")
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = SkyPrimaryDeep, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Change Video", style = MaterialTheme.typography.labelMedium, color = SkyPrimaryDeep)
                    }

                    // Playback controls: Play/Pause, Time, Mute/Volume & Seek bar
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OutlineSkySoft)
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
                                        tint = SkyPrimaryDeep,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Text(
                                    text = "${formatMs(currentPosMs)} / ${formatMs(videoMeta.durationMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )

                                IconButton(
                                    onClick = { volumeLevel = if (volumeLevel > 0f) 0f else 1f },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("preview_mute_toggle")
                                ) {
                                    Icon(
                                        imageVector = if (volumeLevel == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                        contentDescription = if (volumeLevel == 0f) "Unmute" else "Mute",
                                        tint = SkyPrimaryDeep,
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
                                    .height(24.dp)
                                    .testTag("preview_seek_slider"),
                                colors = SliderDefaults.colors(
                                    thumbColor = SkyPrimary,
                                    activeTrackColor = SkyPrimary
                                )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Vol",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = volumeLevel,
                                    onValueChange = { volumeLevel = it },
                                    valueRange = 0f..1f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(22.dp)
                                        .testTag("preview_volume_slider"),
                                    colors = SliderDefaults.colors(
                                        thumbColor = SkyPrimaryDeep,
                                        activeTrackColor = SkyPrimaryDeep
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
