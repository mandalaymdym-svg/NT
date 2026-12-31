package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.APP_BRAND_NAME
import com.example.model.BlurOverlayConfig
import com.example.model.CopyrightSafeConfig
import com.example.model.OverlayGridPosition
import com.example.model.StudioToolTab
import com.example.model.SubtitleAnimationStyle
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.subtitle.MyanmarSubtitleConverter
import com.example.subtitle.SubtitleAnimationHelper
import com.example.subtitle.SubtitleCueGenerator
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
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
    onBlur2Dragged: (Float, Float) -> Unit = { _, _ -> },
    @Suppress("UNUSED_PARAMETER") onWatermarkDragged: (Float, Float) -> Unit = { _, _ -> },
    copyrightSafeConfig: CopyrightSafeConfig = CopyrightSafeConfig(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uriKey = videoMeta?.uri?.toString().orEmpty()

    // Always paused on upload: extract a crisp representative frame off the main thread (never auto-plays).
    var pausedFrame by remember(uriKey) { mutableStateOf<Bitmap?>(null) }
    var isLoadingFrame by remember(uriKey) { mutableStateOf(false) }

    LaunchedEffect(uriKey) {
        if (videoMeta == null || uriKey.isBlank()) {
            pausedFrame = null
            isLoadingFrame = false
            return@LaunchedEffect
        }
        isLoadingFrame = true
        pausedFrame = withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, videoMeta.uri)
                    val targetUs = minOf(1_000_000L, (videoMeta.durationMs * 250L).coerceAtLeast(0L))
                    val raw = retriever.getFrameAtTime(targetUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?: retriever.getFrameAtTime(0L)
                    raw?.let { downscalePreviewBitmap(it, maxSidePx = 1080) }
                } finally {
                    runCatching { retriever.release() }
                }
            }.getOrNull()
        }
        isLoadingFrame = false
    }

    val previewAspectRatio = remember(videoMeta, aspectRatioOption) {
        val raw = when (aspectRatioOption) {
            VideoAspectRatioOption.ORIGINAL -> videoMeta?.aspectRatioFloat ?: (16f / 9f)
            VideoAspectRatioOption.RATIO_9_16 -> 9f / 16f
            VideoAspectRatioOption.RATIO_16_9 -> 16f / 9f
        }
        raw.coerceIn(0.42f, 2.2f)
    }

    // Grow preview generously when no tool panel is open, keep it big & crisp when editing overlays.
    val targetMaxHeight = when {
        videoMeta == null -> 200.dp
        activeToolTab == null -> 368.dp
        else -> 276.dp
    }
    val maxPreviewHeight by animateDpAsState(
        targetValue = targetMaxHeight,
        animationSpec = spring(),
        label = "preview_height"
    )

    Surface(
        color = DarkBlueSurface,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("sticky_live_preview")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Main Preview Video Area — takes all remaining width so the video is as big & clear as possible.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 160.dp, max = maxPreviewHeight),
                    contentAlignment = Alignment.Center
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .aspectRatio(
                                previewAspectRatio,
                                matchHeightConstraintsFirst = previewAspectRatio < 1f
                            )
                            .clip(RoundedCornerShape(18.dp))
                            .background(VideoViewportBg)
                            .border(
                                width = 1.4.dp,
                                brush = Brush.linearGradient(
                                    listOf(NeonCyan.copy(alpha = 0.72f), ElectricBlue.copy(alpha = 0.55f))
                                ),
                                shape = RoundedCornerShape(18.dp)
                            )
                            .testTag("preview_video_viewport")
                    ) {
                        val stageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                        val stageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                        if (videoMeta == null) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(listOf(DarkBlueCard, DeepNavy))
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
                                    CinemaIconWell(
                                        icon = Icons.Rounded.VideoLibrary,
                                        tint = NeonCyan,
                                        size = 48.dp,
                                        iconSize = 24.dp,
                                        circular = true
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        text = "ဗီဒီယို Preview",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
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
                                val frameBitmap = pausedFrame
                                if (frameBitmap != null) {
                                    val csColorFilter = remember(copyrightSafeConfig.activeColorShift) {
                                        if (copyrightSafeConfig.activeColorShift) {
                                            val cm = ColorMatrix(
                                                floatArrayOf(
                                                    1.09f, 0f, 0f, 0f, -10f,
                                                    0f, 1.06f, 0f, 0f, -7f,
                                                    0f, 0f, 1.02f, 0f, -9f,
                                                    0f, 0f, 0f, 1f, 0f
                                                )
                                            )
                                            ColorFilter.colorMatrix(cm)
                                        } else null
                                    }
                                    val zoom = copyrightSafeConfig.activeZoomFactor
                                    val flip = if (copyrightSafeConfig.activeMirrorFlip) -1f else 1f
                                    Image(
                                        bitmap = frameBitmap.asImageBitmap(),
                                        contentDescription = "ဗီဒီယို Preview (Paused)",
                                        contentScale = ContentScale.Fit,
                                        colorFilter = csColorFilter,
                                        modifier = Modifier
                                            .aspectRatio(videoAspect)
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = flip * zoom
                                                scaleY = zoom
                                            }
                                            .testTag("preview_paused_frame")
                                    )
                                } else if (isLoadingFrame) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        color = NeonCyan,
                                        strokeWidth = 2.5.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.VideoLibrary,
                                        contentDescription = "ဗီဒီယို Preview",
                                        tint = SoftBlueText.copy(alpha = 0.6f),
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            // Soft Blur Overlay
                            if (blurConfig.enabled) {
                                val isEditingBlur = activeToolTab == StudioToolTab.BLUR
                                val boxW = maxWidth * blurConfig.widthFraction
                                val boxH = maxHeight * blurConfig.heightFraction
                                val offsetX = ((maxWidth * blurConfig.centerX) - (boxW / 2f))
                                    .coerceIn(0.dp, (maxWidth - boxW).coerceAtLeast(0.dp))
                                val offsetY = ((maxHeight * blurConfig.centerY) - (boxH / 2f))
                                    .coerceIn(0.dp, (maxHeight - boxH).coerceAtLeast(0.dp))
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

                            // Secondary independent corner/logo blur box
                            if (blurConfig.secondaryEnabled) {
                                val isEditingBlur2 = activeToolTab == StudioToolTab.BLUR
                                val box2W = maxWidth * blurConfig.secondaryWidthFraction
                                val box2H = maxHeight * blurConfig.secondaryHeightFraction
                                val offset2X = ((maxWidth * blurConfig.secondaryCenterX) - (box2W / 2f))
                                    .coerceIn(0.dp, (maxWidth - box2W).coerceAtLeast(0.dp))
                                val offset2Y = ((maxHeight * blurConfig.secondaryCenterY) - (box2H / 2f))
                                    .coerceIn(0.dp, (maxHeight - box2H).coerceAtLeast(0.dp))
                                val latestBlur2X by rememberUpdatedState(blurConfig.secondaryCenterX)
                                val latestBlur2Y by rememberUpdatedState(blurConfig.secondaryCenterY)
                                val latestBlur2W by rememberUpdatedState(blurConfig.secondaryWidthFraction)
                                val latestBlur2H by rememberUpdatedState(blurConfig.secondaryHeightFraction)
                                val corner2Dp = (minOf(box2W.value, box2H.value) * 0.5f * blurConfig.cornerRadiusFraction).dp

                                Box(
                                    modifier = Modifier
                                        .offset(x = offset2X, y = offset2Y)
                                        .width(box2W)
                                        .height(box2H)
                                        .clip(RoundedCornerShape(corner2Dp))
                                        .testTag("preview_blur_box_2")
                                        .pointerInput(stageW, stageH, isEditingBlur2) {
                                            detectDragGestures { change, dragAmount ->
                                                change.consume()
                                                val halfW = latestBlur2W / 2f
                                                val halfH = latestBlur2H / 2f
                                                val nextX = (latestBlur2X + dragAmount.x / stageW).coerceIn(halfW, 1f - halfW)
                                                val nextY = (latestBlur2Y + dragAmount.y / stageH).coerceIn(halfH, 1f - halfH)
                                                onBlur2Dragged(nextX, nextY)
                                            }
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    Modifier.blur((8f + blurConfig.frostIntensity * 14f).dp)
                                                } else Modifier
                                            )
                                            .background(
                                                Brush.radialGradient(
                                                    colors = listOf(
                                                        DarkBlueSurface.copy(alpha = (0.40f + blurConfig.opacity * 0.52f).coerceIn(0.28f, 0.92f)),
                                                        DeepNavy.copy(alpha = (0.30f + blurConfig.opacity * 0.45f).coerceIn(0.20f, 0.86f))
                                                    )
                                                )
                                            )
                                            .border(
                                                width = if (isEditingBlur2) 1.5.dp else 0.7.dp,
                                                color = if (isEditingBlur2) NeonCyan else SoftBlueText.copy(alpha = 0.35f),
                                                shape = RoundedCornerShape(corner2Dp)
                                            )
                                    )
                                }
                            }

                            // Top & Bottom edge cover masks for hiding third-party channel logos & watermarks
                            val isEditingEdgeMask = activeToolTab == StudioToolTab.BLUR
                            if (blurConfig.topMaskEnabled) {
                                val topBarH = maxHeight * blurConfig.clampedTopMaskHeight()
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .fillMaxWidth()
                                        .height(topBarH)
                                        .testTag("preview_top_edge_mask")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (!blurConfig.edgeMaskSolidBlack && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    Modifier.blur((8f + blurConfig.frostIntensity * 14f).dp)
                                                } else Modifier
                                            )
                                            .background(
                                                if (blurConfig.edgeMaskSolidBlack) {
                                                    Brush.verticalGradient(
                                                        colors = listOf(Color.Black, Color.Black)
                                                    )
                                                } else {
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color(0xFF050A17).copy(alpha = (0.72f + blurConfig.opacity * 0.24f).coerceIn(0.65f, 0.96f)),
                                                            Color(0xFF050A17).copy(alpha = (0.62f + blurConfig.opacity * 0.26f).coerceIn(0.55f, 0.92f))
                                                        )
                                                    )
                                                }
                                            )
                                    )
                                    if (isEditingEdgeMask) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .height(1.5.dp)
                                                .background(NeonCyan.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                            }

                            if (blurConfig.bottomMaskEnabled) {
                                val botBarH = maxHeight * blurConfig.clampedBottomMaskHeight()
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(botBarH)
                                        .testTag("preview_bottom_edge_mask")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .then(
                                                if (!blurConfig.edgeMaskSolidBlack && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                                    Modifier.blur((8f + blurConfig.frostIntensity * 14f).dp)
                                                } else Modifier
                                            )
                                            .background(
                                                if (blurConfig.edgeMaskSolidBlack) {
                                                    Brush.verticalGradient(
                                                        colors = listOf(Color.Black, Color.Black)
                                                    )
                                                } else {
                                                    Brush.verticalGradient(
                                                        colors = listOf(
                                                            Color(0xFF050A17).copy(alpha = (0.62f + blurConfig.opacity * 0.26f).coerceIn(0.55f, 0.92f)),
                                                            Color(0xFF050A17).copy(alpha = (0.72f + blurConfig.opacity * 0.24f).coerceIn(0.65f, 0.96f))
                                                        )
                                                    )
                                                }
                                            )
                                    )
                                    if (isEditingEdgeMask) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopCenter)
                                                .fillMaxWidth()
                                                .height(1.5.dp)
                                                .background(NeonCyan.copy(alpha = 0.85f))
                                        )
                                    }
                                }
                            }

                            // Helper mapping 9-grid enum to Compose Alignment inside the active video ratio container
                            fun toBoxAlignment(pos: OverlayGridPosition): Alignment = when (pos) {
                                OverlayGridPosition.TOP_LEFT -> Alignment.TopStart
                                OverlayGridPosition.TOP_CENTER -> Alignment.TopCenter
                                OverlayGridPosition.TOP_RIGHT -> Alignment.TopEnd
                                OverlayGridPosition.MIDDLE_LEFT -> Alignment.CenterStart
                                OverlayGridPosition.CENTER -> Alignment.Center
                                OverlayGridPosition.MIDDLE_RIGHT -> Alignment.CenterEnd
                                OverlayGridPosition.BOTTOM_LEFT -> Alignment.BottomStart
                                OverlayGridPosition.BOTTOM_CENTER -> Alignment.BottomCenter
                                OverlayGridPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                            }

                            val stageShortSideDp = minOf(maxWidth, maxHeight)

                            // Circular Logo Watermark Preview (strictly fitted inside active Video Ratio)
                            if (watermarkConfig.logoEnabled && watermarkConfig.logoImagePath.isNotBlank()) {
                                val logoFile = remember(watermarkConfig.logoImagePath) { File(watermarkConfig.logoImagePath) }
                                val logoDp = (stageShortSideDp * watermarkConfig.logoSizeFraction.coerceIn(0.06f, 0.24f)).coerceIn(20.dp, 68.dp)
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
                                        AsyncImage(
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
                            val wmFontSp = (watermarkConfig.fontSizeSp * 0.56f).sp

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

                            // Live Myanmar Subtitle Preview
                            if (subtitleConfig.enabled) {
                                val wrapChars = when (aspectRatioOption) {
                                    VideoAspectRatioOption.RATIO_9_16 -> 26
                                    VideoAspectRatioOption.RATIO_16_9 -> 44
                                    VideoAspectRatioOption.ORIGINAL -> 36
                                }
                                val displayPreviewSub = remember(sampleSubtitleText, subtitleConfig.fontFamily, aspectRatioOption) {
                                    val wrapped = SubtitleCueGenerator.wrapBurmeseLines(
                                        sampleSubtitleText,
                                        wrapChars
                                    )
                                    MyanmarSubtitleConverter.toDisplayText(
                                        wrapped,
                                        subtitleConfig.fontFamily
                                    )
                                }
                                val stageShortDp = minOf(maxWidth.value, maxHeight.value).coerceAtLeast(90f)
                                val normalizedSize = ((subtitleConfig.fontSizeSp - 14f) / 22f).coerceIn(0f, 1f)
                                val minPreviewSp = (stageShortDp * 0.055f).coerceIn(7f, 11f)
                                val maxPreviewSp = (stageShortDp * 0.145f).coerceIn(16f, 26f)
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
                                val density = LocalDensity.current
                                var measuredSubHeightPx by remember { mutableIntStateOf(0) }
                                val subBoxW = maxWidth * adaptiveWidthFrac
                                val subOffsetX = ((maxWidth * subtitleConfig.horizontalPosition) - (subBoxW / 2f))
                                    .coerceIn(4.dp, (maxWidth - subBoxW - 4.dp).coerceAtLeast(4.dp))
                                // Align dead-center on maxHeight * verticalPosition so Subtitle % matches Blur % identically!
                                val subHalfHDp = if (measuredSubHeightPx > 0) {
                                    with(density) { (measuredSubHeightPx / 2f).toDp() }
                                } else {
                                    (subFontSize.value * 0.9f).dp
                                }
                                val subOffsetY = ((maxHeight * subtitleConfig.verticalPosition) - subHalfHDp)
                                    .coerceIn(0.dp, (maxHeight - subHalfHDp * 2f).coerceAtLeast(0.dp))
                                val outlineStrokePx = with(density) {
                                    (subtitleConfig.outlineThickness * 0.55f).dp.toPx()
                                }.coerceIn(0f, 36f)

                                val subAnimStyle = subtitleConfig.animationStyle
                                var previewElapsedMs by remember(subAnimStyle) { androidx.compose.runtime.mutableLongStateOf(0L) }
                                LaunchedEffect(subAnimStyle) {
                                    if (subAnimStyle == SubtitleAnimationStyle.STATIC) {
                                        previewElapsedMs = 0L
                                        return@LaunchedEffect
                                    }
                                    val cycleMs = 2400L
                                    var t = 0L
                                    while (true) {
                                        previewElapsedMs = t
                                        kotlinx.coroutines.delay(70L)
                                        t = (t + 70L) % cycleMs
                                    }
                                }
                                val previewProgress = (previewElapsedMs.toFloat() / 2200f).coerceIn(0f, 1f)
                                val animPopScale = if (subAnimStyle == SubtitleAnimationStyle.POP_IN) {
                                    SubtitleAnimationHelper.computePopInScale(previewElapsedMs)
                                } else 1f
                                val animFadeAlpha = if (subAnimStyle == SubtitleAnimationStyle.FADE_IN) {
                                    SubtitleAnimationHelper.computeFadeInAlpha(previewElapsedMs)
                                } else 1f
                                val karaokeAnnotated = remember(displayPreviewSub, subAnimStyle, previewProgress, subtitleConfig.highlightColorArgb, subtitleConfig.textColorArgb) {
                                    if (subAnimStyle == SubtitleAnimationStyle.KARAOKE_HIGHLIGHT) {
                                        val endIdx = SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(displayPreviewSub, previewProgress)
                                        buildAnnotatedString {
                                            append(displayPreviewSub)
                                            if (endIdx > 0) {
                                                addStyle(
                                                    SpanStyle(color = Color(subtitleConfig.highlightColorArgb)),
                                                    start = 0,
                                                    end = endIdx.coerceAtMost(displayPreviewSub.length)
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .offset(x = subOffsetX, y = subOffsetY)
                                        .width(subBoxW)
                                        .onSizeChanged { measuredSubHeightPx = it.height }
                                        .graphicsLayer {
                                            scaleX = animPopScale
                                            scaleY = animPopScale
                                            alpha = animFadeAlpha
                                        }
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
                                    if (subOutlineColor.alpha > 0f && outlineStrokePx > 0.25f) {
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
                                                    width = outlineStrokePx,
                                                    join = StrokeJoin.Round,
                                                    cap = StrokeCap.Round
                                                )
                                            )
                                        )
                                    }
                                    if (karaokeAnnotated != null) {
                                        Text(
                                            text = karaokeAnnotated,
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
                                    } else {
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
                    }
                }

                // Ultra-Compact Side Strip (compact fixed width so Preview Video stays huge while buttons fit crisply)
                Column(
                    modifier = Modifier.width(if (videoMeta != null) 88.dp else 108.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = videoMeta?.displayName ?: "မရွေးရသေး",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = TextWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("preview_video_filename")
                    )

                    if (videoMeta != null) {
                        Surface(
                            color = DeepNavy,
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${videoMeta.aspectRatioLabel}\n${formatMs(videoMeta.durationMs)}\n${formatFileSize(videoMeta.fileSizeBytes)}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp
                                ),
                                color = NeonCyan,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                modifier = Modifier
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("preview_video_metadata")
                            )
                        }

                        // Subtle Paused status badge (never covers the video)
                        Surface(
                            color = DarkBlueCard,
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(0.5.dp, OutlineCyanGlow.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Paused",
                                    tint = SoftBlueText,
                                    modifier = Modifier.size(10.dp)
                                )
                                Text(
                                    text = "Paused",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                    color = SoftBlueText,
                                    maxLines = 1
                                )
                            }
                        }

                        if (copyrightSafeConfig.enabled) {
                            Surface(
                                color = ElectricBlue.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.8.dp, ElectricBlue.copy(alpha = 0.45f)),
                                modifier = Modifier.testTag("preview_copyright_safe_badge")
                            ) {
                                Text(
                                    text = "Safe Edit",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 8.5.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ElectricBlue,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        CinemaSecondaryButton(
                            text = "ပြောင်း",
                            onClick = onUploadClick,
                            height = 48.dp,
                            horizontalPadding = 6.dp,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "change_video_button"
                        )
                    } else {
                        Text(
                            text = "MP4/MOV\nMKV",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp
                            ),
                            color = SoftBlueText,
                            textAlign = TextAlign.Center
                        )
                        CinemaPrimaryButton(
                            text = if (isUploadingVideo) "ဖတ်နေ" else "ရွေးရန်",
                            onClick = onUploadClick,
                            enabled = !isUploadingVideo,
                            icon = Icons.Rounded.UploadFile,
                            height = 48.dp,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "upload_video_button"
                        )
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

private fun downscalePreviewBitmap(source: Bitmap, maxSidePx: Int): Bitmap {
    val longest = max(source.width, source.height)
    if (longest <= maxSidePx || source.width <= 0 || source.height <= 0) return source
    val scale = maxSidePx.toFloat() / longest.toFloat()
    val targetW = (source.width * scale).roundToInt().coerceAtLeast(1)
    val targetH = (source.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, targetW, targetH, true).also { scaled ->
        if (scaled !== source) {
            source.recycle()
        }
    }
}
