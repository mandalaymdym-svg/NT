package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.model.PromoClipState
import com.example.model.VideoAspectRatioOption
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaIconWell
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.components.CinemaStatusBadge
import com.example.ui.components.CinemaSuccessButton
import com.example.ui.components.cinemaTextFieldColors
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VideoViewportBg
import com.example.viewmodel.formatMs
import java.io.File

@Composable
fun ScriptResultScreen(
    state: PromoClipState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onSaveClipToGallery: () -> Unit,
    onSelectThumbnailCandidate: (String) -> Unit,
    onThumbnailCaptionChange: (String) -> Unit,
    onPostCaptionChange: (String) -> Unit = {},
    onHashtagsChange: (String) -> Unit,
    onRegenerateThumbnail: () -> Unit,
    onGenerateAiPoster: () -> Unit = {},
    onSaveThumbnail: () -> Unit,
    onPrepareThumbnailForShare: (String, String, (File?) -> Unit) -> Unit = { _, _, cb -> cb(null) }
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var copiedHashtags by remember { mutableStateOf(false) }
    var isVideoPlaying by remember { mutableStateOf(false) }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    LaunchedEffect(copiedHashtags) {
        if (copiedHashtags) {
            kotlinx.coroutines.delay(1800L)
            copiedHashtags = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
            videoViewRef = null
        }
    }

    val mp4File = state.outputClipMp4Path?.let { File(it) }?.takeIf { it.exists() }
    val previewAspect = if (state.aspectRatioOption == VideoAspectRatioOption.RATIO_16_9) 16f / 9f else 9f / 16f

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(DeepNavyElevated)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CinemaIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "နောက်သို့",
                        onClick = onBack,
                        testTag = "script_result_back_btn"
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ရလဒ် • Clip Video",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextWhite,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("script_result_title")
                        )
                        Text(
                            text = "Video • Thumbnail • Caption • Hashtags",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = EmeraldSuccess,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    CinemaIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings ဖွင့်ရန်",
                        onClick = onOpenSettings,
                        testTag = "script_result_settings_btn"
                    )
                }
                CinemaGlowDivider()
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface.copy(alpha = 0.45f), DeepNavy)))
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // --- Card 1: Playable Clip Video MP4 + Save ---
                CinemaSectionCard(
                    borderColor = EmeraldSuccess.copy(alpha = 0.68f),
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 10.dp
                ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CinemaIconWell(icon = Icons.Rounded.MovieCreation, tint = EmeraldSuccess, size = 32.dp, iconSize = 17.dp)
                                Text(
                                    text = "1. Clip Video (MP4)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextWhite
                                )
                            }
                            if (state.outputClipDurationMs > 0L) {
                                CinemaStatusBadge(
                                    text = formatMs(state.outputClipDurationMs),
                                    color = EmeraldSuccess
                                )
                            }
                        }

                        if (mp4File != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = if (previewAspect < 1f) 220.dp else 460.dp)
                                        .fillMaxWidth()
                                        .aspectRatio(previewAspect)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(VideoViewportBg)
                                        .border(1.dp, OutlineCyanGlow, RoundedCornerShape(12.dp))
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            VideoView(ctx).apply {
                                                val controller = MediaController(ctx)
                                                controller.setAnchorView(this)
                                                setMediaController(controller)
                                                setVideoURI(Uri.fromFile(mp4File))
                                                setOnPreparedListener { mp ->
                                                    mp.isLooping = true
                                                    seekTo(1)
                                                }
                                                setOnCompletionListener { isVideoPlaying = false }
                                                videoViewRef = this
                                            }
                                        },
                                        update = { vv ->
                                            if (vv.tag != mp4File.absolutePath) {
                                                vv.tag = mp4File.absolutePath
                                                vv.setVideoURI(Uri.fromFile(mp4File))
                                            }
                                        },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (!isVideoPlaying) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(0x33000000))
                                                .clickable {
                                                    runCatching {
                                                        videoViewRef?.start()
                                                        isVideoPlaying = true
                                                    }
                                                }
                                        ) {
                                            Surface(
                                                color = Color(0xCC0F172A),
                                                shape = CircleShape,
                                                modifier = Modifier.size(52.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PlayArrow,
                                                        contentDescription = "ဗီဒီယို ဖွင့်ရန်",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            CinemaSuccessButton(
                                text = if (state.savedClipGalleryUri != null) {
                                    "Gallery ထဲ သိမ်းပြီးပါပြီ (${formatMs(state.outputClipDurationMs)})"
                                } else {
                                    "Gallery ထဲ သိမ်းမည် (MP4)"
                                },
                                icon = if (state.savedClipGalleryUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                                onClick = onSaveClipToGallery,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "promo_save_mp4_btn"
                            )

                            // Direct Share row (zero Gallery hunt: TikTok / Facebook / Telegram / More)
                            val shareCaption = buildString {
                                val mainCap = state.postCaption.ifBlank { state.thumbnailCaption }.trim()
                                if (mainCap.isNotBlank()) append(mainCap)
                                if (state.hashtagsText.isNotBlank()) {
                                    if (isNotEmpty()) append("\n\n")
                                    append(state.hashtagsText.trim())
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CinemaSecondaryButton(
                                    text = "Share",
                                    icon = Icons.Rounded.Share,
                                    accentColor = NeonCyan,
                                    horizontalPadding = 8.dp,
                                    onClick = {
                                        com.example.util.ShareHelper.shareMediaFile(
                                            context = context,
                                            file = mp4File,
                                            mimeType = "video/mp4",
                                            caption = shareCaption,
                                            chooserTitle = "MP4 Share လုပ်ရန်"
                                        )
                                    },
                                    modifier = Modifier.weight(1.15f),
                                    testTag = "promo_share_mp4_btn"
                                )
                                CinemaSecondaryButton(
                                    text = "TikTok",
                                    accentColor = SoftBlueText,
                                    horizontalPadding = 6.dp,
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
                                    modifier = Modifier.weight(1f),
                                    testTag = "promo_share_tiktok_btn"
                                )
                                CinemaSecondaryButton(
                                    text = "FB",
                                    accentColor = SoftBlueText,
                                    horizontalPadding = 6.dp,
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
                                    modifier = Modifier.weight(0.85f),
                                    testTag = "promo_share_facebook_btn"
                                )
                                CinemaSecondaryButton(
                                    text = "TG",
                                    accentColor = SoftBlueText,
                                    horizontalPadding = 6.dp,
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
                                    modifier = Modifier.weight(0.85f),
                                    testTag = "promo_share_telegram_btn"
                                )
                            }
                        } else {
                            Text(
                                text = "Clip Video ဖိုင် မတွေ့ပါသေးပါ။ Script စာမျက်နှာမှ ပြန်ထုတ်ပေးပါ။",
                                style = MaterialTheme.typography.bodySmall,
                                color = SoftBlueText
                            )
                        }
                }

                // --- Card 2: 9:16 TikTok Thumbnail & Editable Top-Center Caption ---
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 10.dp
                ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CinemaIconWell(icon = Icons.Rounded.AutoAwesome, tint = NeonCyan, size = 32.dp, iconSize = 17.dp)
                                Text(
                                    text = "2. TikTok Thumbnail (9:16) & Caption",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = TextWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CinemaSecondaryButton(
                                    text = "ပြန်ထုတ်",
                                    icon = Icons.Rounded.Refresh,
                                    onClick = onRegenerateThumbnail,
                                    enabled = !state.isGeneratingThumbnail && !state.isGeneratingAiPoster && mp4File != null,
                                    loading = state.isGeneratingThumbnail,
                                    accentColor = SoftBlueText,
                                    horizontalPadding = 8.dp,
                                    modifier = Modifier.weight(1f),
                                    testTag = "promo_regen_thumb_btn"
                                )
                                CinemaSecondaryButton(
                                    text = "AI Poster",
                                    icon = Icons.Rounded.AutoAwesome,
                                    onClick = onGenerateAiPoster,
                                    enabled = !state.isGeneratingThumbnail && !state.isGeneratingAiPoster,
                                    loading = state.isGeneratingAiPoster,
                                    accentColor = NeonCyan,
                                    horizontalPadding = 8.dp,
                                    modifier = Modifier.weight(1f),
                                    testTag = "promo_generate_ai_poster_button"
                                )
                            }
                        }

                        if (state.isGeneratingThumbnail) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NeonCyan, strokeWidth = 2.dp)
                                Text(
                                    text = "9:16 Thumbnail နှင့် Hashtags ပြင်ဆင်နေသည်...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftBlueText
                                )
                            }
                        }

                        val validCandidates = state.thumbnailCandidatePaths.filter { File(it).exists() }
                        if (validCandidates.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                validCandidates.forEachIndexed { idx, path ->
                                    val isSelected = path == state.thumbnailRawFramePath
                                    Box(
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 112.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) NeonCyan else OutlineCyanSubtle,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { onSelectThumbnailCandidate(path) }
                                            .testTag("promo_thumb_cand_$idx")
                                    ) {
                                        AsyncImage(
                                            model = File(path),
                                            contentDescription = "Cover Frame ${idx + 1}",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Surface(
                                            color = Color(0xAA0F172A),
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                color = if (isSelected) NeonCyan else Color.White,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (state.thumbnailRawFramePath.isNotBlank() && File(state.thumbnailRawFramePath).exists()) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .widthIn(max = 190.dp)
                                        .fillMaxWidth()
                                        .aspectRatio(9f / 16f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.5.dp, OutlineCyanGlow, RoundedCornerShape(12.dp))
                                        .background(DarkBlueCard)
                                ) {
                                    AsyncImage(
                                        model = File(state.thumbnailRawFramePath),
                                        contentDescription = "TikTok Cover Thumbnail Preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (state.thumbnailCaption.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .align(Alignment.TopCenter)
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = listOf(Color(0xAA000000), Color.Transparent)
                                                    )
                                                )
                                                .padding(horizontal = 10.dp, vertical = 14.dp),
                                            contentAlignment = Alignment.TopCenter
                                        ) {
                                            Text(
                                                text = state.thumbnailCaption,
                                                color = Color.White,
                                                textAlign = TextAlign.Center,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontSize = 13.sp,
                                                    lineHeight = 17.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    shadow = Shadow(
                                                        color = Color.Black,
                                                        offset = Offset(1f, 2f),
                                                        blurRadius = 6f
                                                    )
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = state.thumbnailCaption,
                            onValueChange = onThumbnailCaptionChange,
                            label = {
                                Text("Thumbnail Caption (Top-Center)", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            },
                            placeholder = {
                                Text("ပုံပေါ်မှာ ပြမယ့် မြန်မာခေါင်းစဉ် ရေးပါ...", style = MaterialTheme.typography.bodySmall, color = MutedBlueText)
                            },
                            minLines = 1,
                            maxLines = 2,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
                            colors = cinemaTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("promo_thumb_caption_input")
                        )

                        CinemaPrimaryButton(
                            text = when {
                                state.isSavingThumbnail -> "Thumbnail သိမ်းနေ..."
                                state.savedThumbnailUri != null -> "Thumbnail သိမ်းပြီးပါပြီ (9:16)"
                                else -> "Download Thumbnail (9:16)"
                            },
                            icon = if (state.savedThumbnailUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                            onClick = onSaveThumbnail,
                            enabled = state.thumbnailRawFramePath.isNotBlank(),
                            loading = state.isSavingThumbnail,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "promo_download_thumb_btn"
                        )

                        CinemaSecondaryButton(
                            text = "Share Thumbnail (9:16)",
                            icon = Icons.Rounded.Share,
                            onClick = {
                                onPrepareThumbnailForShare(state.thumbnailRawFramePath, state.thumbnailCaption) { outFile ->
                                    val target = outFile ?: state.thumbnailRawFramePath.takeIf { it.isNotBlank() }?.let { File(it) }
                                    if (target != null && target.exists()) {
                                        com.example.util.ShareHelper.shareMediaFile(
                                            context = context,
                                            file = target,
                                            mimeType = "image/jpeg",
                                            caption = state.thumbnailCaption,
                                            chooserTitle = "Thumbnail Share လုပ်ရန်"
                                        )
                                    }
                                }
                            },
                            enabled = state.thumbnailRawFramePath.isNotBlank(),
                            accentColor = NeonCyan,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "promo_share_thumb_btn"
                        )
                }

                // --- Card 3: TikTok Caption (above) + Hashtags (below) + Combined Copy All ---
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(14.dp),
                    verticalSpacing = 10.dp
                ) {
                        Text(
                            text = "3. TikTok Caption & Hashtags",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = TextWhite
                        )

                        OutlinedTextField(
                            value = state.postCaption,
                            onValueChange = {
                                copiedHashtags = false
                                onPostCaptionChange(it)
                            },
                            label = {
                                Text("TikTok Caption (AI ဇာတ်လမ်းသုံးသပ်)", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            },
                            placeholder = {
                                Text("AI ရေးပေးသော Caption ကို ပြင်ရေးနိုင်ပါသည်...", style = MaterialTheme.typography.bodySmall, color = MutedBlueText)
                            },
                            minLines = 3,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
                            colors = cinemaTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("promo_post_caption_input")
                        )

                        OutlinedTextField(
                            value = state.hashtagsText,
                            onValueChange = {
                                copiedHashtags = false
                                onHashtagsChange(it)
                            },
                            label = {
                                Text("TikTok Hashtags", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            },
                            placeholder = {
                                Text("#Foryou #fyp #MyanmarTikTok ...", style = MaterialTheme.typography.bodySmall, color = MutedBlueText)
                            },
                            minLines = 2,
                            maxLines = 4,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = NeonCyan),
                            colors = cinemaTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("promo_hashtags_input")
                        )

                        val combinedCopyText = buildString {
                            if (state.postCaption.isNotBlank()) append(state.postCaption.trim())
                            if (state.hashtagsText.isNotBlank()) {
                                if (isNotEmpty()) append("\n\n")
                                append(state.hashtagsText.trim())
                            }
                        }
                        CinemaPrimaryButton(
                            text = if (copiedHashtags) "Caption + Hashtags ကူးပြီးပါပြီ!" else "Copy All (Caption + Hashtags)",
                            icon = if (copiedHashtags) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                            onClick = {
                                if (combinedCopyText.isNotEmpty()) {
                                    clipboardManager.setText(AnnotatedString(combinedCopyText))
                                    copiedHashtags = true
                                }
                            },
                            enabled = combinedCopyText.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "promo_copy_hashtags_btn"
                        )
                }

                CinemaSecondaryButton(
                    text = "Script သို့ ပြန်သွားပြီး ပြင်မည်",
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    onClick = onBack,
                    accentColor = NeonCyan,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "script_result_edit_again_btn"
                )
            }
        }
    }
}
