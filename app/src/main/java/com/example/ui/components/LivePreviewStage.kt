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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.model.APP_BRAND_NAME
import com.example.model.BlurOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MyanmarFont
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.PadaukFont
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VideoViewportBg
import com.example.ui.theme.ZawgyiOneStyleFont
import com.example.viewmodel.formatFileSize
import com.example.viewmodel.formatMs
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

fun resolveComposeSubtitleFont(family: SubtitleFontFamily): FontFamily = when (family) {
    SubtitleFontFamily.ZAWGYI_ONE -> ZawgyiOneStyleFont
    SubtitleFontFamily.NOTO_SANS_MYANMAR -> MyanmarFont
    SubtitleFontFamily.PADAUK -> PadaukFont
}

@Composable
fun LivePreviewStage(
    videoMeta: VideoMeta?,
    isUploadingVideo: Boolean,
    uploadProgress: Float,
    uploadError: String?,
    activeToolTab: StudioToolTab?,
    subtitleConfig: SubtitleConfig,
    blurConfig: BlurOverlayConfig,
    watermarkConfig: WatermarkConfig,
    aspectRatioOption: VideoAspectRatioOption,
    sampleSubtitleText: String,
    onUploadClick: () -> Unit,
    onBlurDragged: (Float, Float) -> Unit,
    onBlurResized: (Float, Float) -> Unit,
    @Suppress("UNUSED_PARAMETER") onWatermarkDragged: (Float, Float) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriKey = videoMeta?.uri?.toString().orEmpty()
    var isPlaying by rememberSaveable(uriKey) { mutableStateOf(true) }
    var volumeLevel by rememberSaveable { mutableFloatStateOf(1f) }
    var currentPosMs by rememberSaveable(uriKey) { mutableLongStateOf(0L) }
    val mediaPlayerRef = remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(isPlaying, uriKey) {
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

    DisposableEffect(uriKey) {
        onDispose {
            runCatching {
                mediaPlayerRef.value?.stop()
                mediaPlayerRef.value?.release()
            }
            mediaPlayerRef.value = null
        }
    }

    val previewAspectRatio = remember(videoMeta, aspectRatioOption) {
        val raw = when (aspectRatioOption) {
            VideoAspectRatioOption.ORIGINAL -> videoMeta?.aspectRatioFloat ?: (16f / 9f)
            VideoAspectRatioOption.RATIO_9_16 -> 9f / 16f
            VideoAspectRatioOption.RATIO_16_9 -> 16f / 9f
        }
        raw.coerceIn(0.42f, 2.2f)
    }

    Surface(
        color = DarkBlueSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticky_live_preview")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Sticky Video Viewport preserving Original Aspect Ratio (never stretched/cropped)
                BoxWithConstraints(
                    modifier = Modifier
                        .heightIn(min = 112.dp, max = 168.dp)
                        .widthIn(min = 96.dp, max = 176.dp)
                        .aspectRatio(previewAspectRatio, matchHeightConstraintsFirst = previewAspectRatio < 1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(DeepNavy)
                        .border(1.5.dp, NeonCyan.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                ) {
                    val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                    val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                    if (videoMeta == null) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(DarkBlueCard, DeepNavy)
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
                                    modifier = Modifier.size(30.dp),
                                    color = NeonCyan,
                                    strokeWidth = 3.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "ဗီဒီယို ဖတ်နေသည်...",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SoftBlueText,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { uploadProgress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth(0.82f)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = NeonCyan
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(ElectricBlue.copy(alpha = 0.25f))
                                        .border(1.dp, NeonCyan.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.VideoLibrary,
                                        contentDescription = "ဗီဒီယို ရွေးချယ်ရန်",
                                        tint = NeonCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "ဗီဒီယို Preview",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextWhite,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "နှိပ်၍ ဗီဒီယိုရွေးပါ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftBlueText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        val videoAspect = videoMeta.aspectRatioFloat.coerceIn(0.25f, 4f)

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(VideoViewportBg),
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

                                            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
                                            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean {
                                                runCatching {
                                                    mediaPlayerRef.value?.stop()
                                                    mediaPlayerRef.value?.release()
                                                }
                                                mediaPlayerRef.value = null
                                                return true
                                            }
                                            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .aspectRatio(videoAspect)
                                    .fillMaxSize()
                            )
                        }

                        // Soft Blur Overlay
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
                                                    DarkBlueSurface.copy(alpha = (0.35f + blurConfig.opacity * 0.55f).coerceIn(0.25f, 0.90f)),
                                                    DeepNavy.copy(alpha = (0.25f + blurConfig.opacity * 0.45f).coerceIn(0.18f, 0.85f))
                                                )
                                            )
                                        )
                                        .border(
                                            width = if (isEditingBlur) 1.5.dp else 0.7.dp,
                                            color = if (isEditingBlur) NeonCyan else SoftBlueText.copy(alpha = 0.35f),
                                            shape = RoundedCornerShape(cornerDp)
                                        )
                                )

                                if (isEditingBlur) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(ElectricBlue)
                                            .border(1.dp, NeonCyan, CircleShape)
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
                                            contentDescription = "Blur အရွယ်အစားပြင်ရန်",
                                            tint = Color.White,
                                            modifier = Modifier.size(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Helper mapping 9-grid enum to Compose Alignment inside the active video ratio container
                        fun toBoxAlignment(pos: com.example.model.OverlayGridPosition): Alignment = when (pos) {
                            com.example.model.OverlayGridPosition.TOP_LEFT -> Alignment.TopStart
                            com.example.model.OverlayGridPosition.TOP_CENTER -> Alignment.TopCenter
                            com.example.model.OverlayGridPosition.TOP_RIGHT -> Alignment.TopEnd
                            com.example.model.OverlayGridPosition.MIDDLE_LEFT -> Alignment.CenterStart
                            com.example.model.OverlayGridPosition.CENTER -> Alignment.Center
                            com.example.model.OverlayGridPosition.MIDDLE_RIGHT -> Alignment.CenterEnd
                            com.example.model.OverlayGridPosition.BOTTOM_LEFT -> Alignment.BottomStart
                            com.example.model.OverlayGridPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                            com.example.model.OverlayGridPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                        }

                        val stageShortSideDp = minOf(maxWidth, maxHeight)

                        // Circular Logo Watermark Preview (strictly fitted inside active Video Ratio)
                        if (watermarkConfig.logoEnabled && watermarkConfig.logoImagePath.isNotBlank()) {
                            val logoFile = remember(watermarkConfig.logoImagePath) { java.io.File(watermarkConfig.logoImagePath) }
                            val logoDp = (stageShortSideDp * watermarkConfig.logoSizeFraction.coerceIn(0.06f, 0.24f)).coerceIn(18.dp, 64.dp)
                            if (logoFile.exists()) {
                                Box(
                                    modifier = Modifier
                                        .align(toBoxAlignment(watermarkConfig.logoGridPosition))
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                        .size(logoDp)
                                        .clip(CircleShape)
                                        .border(
                                            width = if (activeToolTab == StudioToolTab.WATERMARK) 1.5.dp else 0.8.dp,
                                            color = if (activeToolTab == StudioToolTab.WATERMARK) NeonCyan else Color.White.copy(alpha = 0.72f),
                                            shape = CircleShape
                                        )
                                        .testTag("preview_watermark_logo")
                                ) {
                                    coil.compose.AsyncImage(
                                        model = logoFile,
                                        contentDescription = "Watermark Logo",
                                        contentScale = ContentScale.Crop,
                                        alpha = watermarkConfig.logoOpacity.coerceIn(0.20f, 1.0f),
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // Text Watermark Preview (9-grid positioned strictly inside active Video Ratio)
                        val wmWeight = when (watermarkConfig.fontWeight) {
                            WatermarkFontWeight.NORMAL -> FontWeight.Normal
                            WatermarkFontWeight.MEDIUM -> FontWeight.Medium
                            WatermarkFontWeight.BOLD -> FontWeight.Bold
                        }
                        val wmDisplayText = watermarkConfig.text.ifBlank { APP_BRAND_NAME }
                        val wmFontSp = (watermarkConfig.fontSizeSp * 0.52f).sp

                        Box(
                            modifier = Modifier
                                .align(toBoxAlignment(watermarkConfig.textGridPosition))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .then(
                                    if (activeToolTab == StudioToolTab.WATERMARK) {
                                        Modifier
                                            .border(1.dp, NeonCyan, RoundedCornerShape(4.dp))
                                            .padding(horizontal = 3.dp, vertical = 1.dp)
                                    } else Modifier
                                )
                                .testTag("preview_watermark_text")
                        ) {
                            if (watermarkConfig.outlineEnabled) {
                                Text(
                                    text = wmDisplayText,
                                    fontSize = wmFontSp,
                                    fontWeight = wmWeight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        fontFamily = MyanmarFont,
                                        color = Color.Black.copy(alpha = watermarkConfig.opacity * 0.8f),
                                        drawStyle = Stroke(width = 2.2f, join = StrokeJoin.Round)
                                    )
                                )
                            }
                            Text(
                                text = wmDisplayText,
                                fontSize = wmFontSp,
                                fontWeight = wmWeight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = TextStyle(
                                    fontFamily = MyanmarFont,
                                    color = Color(watermarkConfig.textColorArgb).copy(alpha = watermarkConfig.opacity),
                                    shadow = if (watermarkConfig.shadowEnabled) {
                                        Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1.5f), 3f)
                                    } else null
                                )
                            )
                        }

                        // Live Myanmar Subtitle Preview (Transparent background + Black Outline, Zawgyi-One encoded only for Zawgyi-One font)
                        if (subtitleConfig.enabled) {
                            val wrapChars = when (aspectRatioOption) {
                                VideoAspectRatioOption.RATIO_9_16 -> 26
                                VideoAspectRatioOption.RATIO_16_9 -> 44
                                VideoAspectRatioOption.ORIGINAL -> 36
                            }
                            val displayPreviewSub = remember(sampleSubtitleText, subtitleConfig.fontFamily, aspectRatioOption) {
                                val wrapped = com.example.subtitle.SubtitleCueGenerator.wrapBurmeseLines(
                                    sampleSubtitleText,
                                    wrapChars
                                )
                                com.example.subtitle.MyanmarSubtitleConverter.toDisplayText(
                                    wrapped,
                                    subtitleConfig.fontFamily
                                )
                            }
                            val stageShortDp = minOf(maxWidth.value, maxHeight.value).coerceAtLeast(90f)
                            val normalizedSize = ((subtitleConfig.fontSizeSp - 14f) / 22f).coerceIn(0f, 1f)
                            val minPreviewSp = (stageShortDp * 0.055f).coerceIn(6.5f, 10f)
                            val maxPreviewSp = (stageShortDp * 0.145f).coerceIn(15f, 24f)
                            val subFontSize = (minPreviewSp + normalizedSize * (maxPreviewSp - minPreviewSp)).sp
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
                            val adaptiveWidthFrac = if (previewAspectRatio < 0.8f) {
                                subtitleConfig.maxWidthFraction.coerceIn(0.60f, 0.92f)
                            } else {
                                subtitleConfig.maxWidthFraction.coerceIn(0.55f, 0.86f)
                            }
                            val subBoxW = maxWidth * adaptiveWidthFrac
                            val subOffsetX = ((maxWidth * subtitleConfig.horizontalPosition) - (subBoxW / 2f))
                                .coerceIn(4.dp, (maxWidth - subBoxW - 4.dp).coerceAtLeast(4.dp))
                            val subOffsetY = ((maxHeight * subtitleConfig.verticalPosition) - (subFontSize.value * 1.4f).dp)
                                .coerceIn(4.dp, (maxHeight - 24.dp).coerceAtLeast(4.dp))

                            Box(
                                modifier = Modifier
                                    .offset(x = subOffsetX, y = subOffsetY)
                                    .width(subBoxW)
                                    .then(
                                        if (subtitleConfig.backgroundOpacity > 0.02f) {
                                            Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = subtitleConfig.backgroundOpacity.coerceIn(0f, 0.85f)))
                                                .padding(horizontal = 6.dp, vertical = 3.dp)
                                        } else Modifier.padding(horizontal = 2.dp)
                                    )
                                    .testTag("preview_subtitle_text"),
                                contentAlignment = subBoxAlignment
                            ) {
                                if (subOutlineColor.alpha > 0f) {
                                    Text(
                                        text = displayPreviewSub,
                                        textAlign = subAlign,
                                        style = TextStyle(
                                            fontFamily = subFontFamily,
                                            fontWeight = subWeight,
                                            fontSize = subFontSize,
                                            lineHeight = (subFontSize.value * subtitleConfig.lineSpacingMultiplier).sp,
                                            color = subOutlineColor,
                                            drawStyle = Stroke(
                                                width = (subtitleConfig.outlineThickness * 0.45f).coerceIn(1.2f, 5.5f),
                                                join = StrokeJoin.Round
                                            )
                                        )
                                    )
                                }
                                Text(
                                    text = displayPreviewSub,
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
                }

                // Right Column: File Name, Size, Duration, Aspect Ratio, Playback Controls
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Text(
                        text = videoMeta?.displayName ?: "ဗီဒီယို မရွေးချယ်ရသေးပါ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("preview_video_filename")
                    )

                    if (videoMeta != null) {
                        Surface(
                            color = DeepNavy,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow)
                        ) {
                            Text(
                                text = "${videoMeta.aspectRatioLabel} • ${formatMs(videoMeta.durationMs)} • ${formatFileSize(videoMeta.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("preview_video_metadata")
                            )
                        }
                    } else {
                        Text(
                            text = "MP4, MOV, MKV ဗီဒီယိုဖိုင်ကို ရွေးချယ်ပြီး တိုက်ရိုက်ကြည့်ရှုပါ",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText
                        )
                    }

                    if (videoMeta == null) {
                        Button(
                            onClick = onUploadClick,
                            enabled = !isUploadingVideo,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("upload_video_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (isUploadingVideo) "ဖတ်နေသည်..." else "ဗီဒီယို ရွေးချယ်မည်",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = onUploadClick,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("change_video_button")
                        ) {
                            Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ဗီဒီယို ပြောင်းမည်", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                        }

                        Surface(
                            color = DeepNavy,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow)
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
                                            .minimumInteractiveComponentSize()
                                            .testTag("preview_play_pause")
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isPlaying) "ခေတ္တရပ်မည်" else "ဖွင့်မည်",
                                            tint = NeonCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    Text(
                                        text = "${formatMs(currentPosMs)} / ${formatMs(videoMeta.durationMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextWhite
                                    )

                                    IconButton(
                                        onClick = { volumeLevel = if (volumeLevel > 0f) 0f else 1f },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("preview_mute_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (volumeLevel == 0f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = if (volumeLevel == 0f) "အသံဖွင့်မည်" else "အသံပိတ်မည်",
                                            tint = NeonCyan,
                                            modifier = Modifier.size(19.dp)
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
                                        .height(26.dp)
                                        .testTag("preview_seek_slider"),
                                    colors = SliderDefaults.colors(
                                        thumbColor = NeonCyan,
                                        activeTrackColor = ElectricBlue
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (!uploadError.isNullOrBlank()) {
                Surface(
                    color = ErrorCrimson.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ErrorCrimson),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = ErrorCrimson, modifier = Modifier.size(18.dp))
                        Text(
                            text = uploadError,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextWhite
                        )
                    }
                }
            }
        }
    }
}
