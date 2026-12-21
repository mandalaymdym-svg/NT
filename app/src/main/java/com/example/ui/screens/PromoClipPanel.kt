package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.rounded.VideoLibrary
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
import coil.compose.AsyncImage
import com.example.media.PromoClipRenderer
import com.example.model.ClipTransitionEffect
import com.example.model.NaraVoicePreset
import com.example.model.PromoClipState
import com.example.model.PromoSourceMode
import com.example.model.RecordingSyncMode
import com.example.model.VideoAspectRatioOption
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.formatMs
import java.io.File

@Composable
fun PromoClipPanel(
    state: PromoClipState,
    activeVoicePreset: NaraVoicePreset,
    onScriptChange: (String) -> Unit,
    onFillFreeScript: () -> Unit,
    onGenerateVoice: () -> Unit,
    onSaveVoiceWav: () -> Unit,
    onSelectSourceMode: (PromoSourceMode) -> Unit,
    onRecordingPicked: (Uri) -> Unit,
    onClearRecording: () -> Unit,
    onSelectSyncMode: (RecordingSyncMode) -> Unit,
    onScreenshotsPicked: (List<Uri>) -> Unit,
    onRemoveScreenshot: (Int) -> Unit,
    onMoveScreenshot: (Int, Int) -> Unit,
    onSelectTransition: (ClipTransitionEffect) -> Unit,
    onSelectAspectRatio: (VideoAspectRatioOption) -> Unit,
    onToggleCaptions: (Boolean) -> Unit,
    onRenderClipVideo: () -> Unit,
    onSaveClipToGallery: () -> Unit,
    onTopicChange: (String) -> Unit = {},
    onGenerateScript: () -> Unit = {},
    onSelectThumbnailCandidate: (String) -> Unit = {},
    onThumbnailCaptionChange: (String) -> Unit = {},
    onHashtagsChange: (String) -> Unit = {},
    onRegenerateThumbnail: () -> Unit = {},
    onSaveThumbnail: () -> Unit = {}
) {
    // Zero-permission Android Photo Pickers
    val recordingPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onRecordingPicked(uri)
    }
    val screenshotPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) onScreenshotsPicked(uris)
    }

    var isPlayingVoice by remember { mutableStateOf(false) }
    var activePlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        runCatching {
            activePlayer?.stop()
            activePlayer?.release()
        }
        activePlayer = null
        isPlayingVoice = false
    }

    DisposableEffect(Unit) {
        onDispose { stopPreview() }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // --- Section 1: Script -> Burmese Voiceover (Nara Mini v1) ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "1. Script → မြန်မာအသံ (${activeVoicePreset.displayName})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = onFillFreeScript,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("promo_fill_script_btn")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Sample Script", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
            }
        }

        // AI Viral TikTok Script Generator (Topic -> Script + Caption + Hashtags)
        OutlinedTextField(
            value = state.topicPrompt,
            onValueChange = onTopicChange,
            placeholder = {
                Text(
                    "ဘာအကြောင်း ကြော်ညာချင်လဲ? (ဥပမာ- Free သုံးနိုင်တဲ့ Recap App)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedBlueText
                )
            },
            label = {
                Text("AI Topic / အကြောင်းအရာ", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
            },
            minLines = 2,
            maxLines = 3,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = OutlineCyanGlow,
                focusedContainerColor = DarkBlueCard,
                unfocusedContainerColor = DarkBlueCard
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("promo_topic_input")
        )

        Button(
            onClick = {
                stopPreview()
                onGenerateScript()
            },
            enabled = !state.isGeneratingScript && state.topicPrompt.isNotBlank(),
            colors = ButtonDefaults.buttonColors(containerColor = NeonCyanContainer, contentColor = NeonCyan),
            border = BorderStroke(1.dp, NeonCyan),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("promo_generate_script_btn")
        ) {
            if (state.isGeneratingScript) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NeonCyan, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("AI Script ရေးနေသည်...", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("AI Script ရေးမည်", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }

        if (state.scriptStatusText.isNotBlank()) {
            Text(
                text = state.scriptStatusText,
                style = MaterialTheme.typography.labelSmall,
                color = if (state.scriptStatusText.contains("ပြီး") || state.scriptStatusText.contains("အောင်မြင်")) EmeraldSuccess else SoftBlueText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        OutlinedTextField(
            value = state.scriptText,
            onValueChange = onScriptChange,
            placeholder = {
                Text(
                    "TikTok ကြော်ညာ Script သို့မဟုတ် မြန်မာစာသား ရိုက်ထည့်ပါ...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MutedBlueText
                )
            },
            minLines = 3,
            maxLines = 5,
            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = OutlineCyanGlow,
                focusedContainerColor = DarkBlueCard,
                unfocusedContainerColor = DarkBlueCard
            ),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("promo_script_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    stopPreview()
                    onGenerateVoice()
                },
                enabled = !state.isGeneratingVoice && state.scriptText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("promo_generate_voice_btn")
            ) {
                if (state.isGeneratingVoice) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("အသံထုတ်နေ...", style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("အသံထုတ်မည် (.wav)", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }

            if (!state.voiceWavPath.isNullOrBlank() && File(state.voiceWavPath).exists()) {
                IconButton(
                    onClick = {
                        if (isPlayingVoice) {
                            stopPreview()
                        } else {
                            runCatching {
                                val mp = MediaPlayer().apply {
                                    setDataSource(state.voiceWavPath)
                                    prepare()
                                    setOnCompletionListener {
                                        stopPreview()
                                    }
                                    start()
                                }
                                activePlayer = mp
                                isPlayingVoice = true
                            }.onFailure { stopPreview() }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NeonCyanContainer)
                        .testTag("promo_play_voice_btn")
                ) {
                    Icon(
                        imageVector = if (isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlayingVoice) "Stop Voice Preview" else "Play Voice Preview",
                        tint = NeonCyan
                    )
                }

                IconButton(
                    onClick = onSaveVoiceWav,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElectricBlueContainer)
                        .testTag("promo_save_wav_btn")
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = "Save Voice WAV", tint = ElectricBlue)
                }
            }
        }

        if (state.voiceStatusText.isNotBlank()) {
            Text(
                text = buildString {
                    append(state.voiceStatusText)
                    if (state.voiceDurationMs > 0L) append(" • ${formatMs(state.voiceDurationMs)}")
                    if (!state.savedWavPathLabel.isNullOrBlank()) append(" • Saved")
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (!state.voiceWavPath.isNullOrBlank()) EmeraldSuccess else SoftBlueText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        HorizontalDivider(color = OutlineCyanSubtle)

        // --- Section 2: Source Mode (Recording Video Sync OR Screenshot Clip) ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
            Text(
                text = "2. Source",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = TextWhite
            )
            Spacer(Modifier.weight(1f))
            PromoSourceMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.sourceMode == mode,
                    onClick = { onSelectSourceMode(mode) },
                    label = {
                        Text(
                            text = if (mode == PromoSourceMode.RECORDING_VIDEO) "Recording" else "Photos (${state.screenshotPaths.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricBlueContainer,
                        selectedLabelColor = NeonCyan
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("promo_mode_${mode.name.lowercase()}")
                )
            }
        }

        if (state.sourceMode == PromoSourceMode.RECORDING_VIDEO) {
            val recMeta = state.recordingVideoMeta
            if (recMeta == null) {
                OutlinedButton(
                    onClick = {
                        recordingPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    border = BorderStroke(1.dp, NeonCyan),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("promo_pick_recording_btn")
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Screen Recording Video Upload", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                }
            } else {
                Surface(
                    color = DarkBlueCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlineCyanGlow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(20.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recMeta.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${formatMs(recMeta.durationMs)} • ${recMeta.effectiveWidth}×${recMeta.effectiveHeight} • မူရင်းအသံ 0%",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = SoftBlueText
                            )
                        }
                        IconButton(
                            onClick = {
                                recordingPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = "Change Video", tint = NeonCyan, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = onClearRecording,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove Video", tint = SoftBlueText, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // Sync mode chips (Auto-Sync Cut/Pace vs Trim End 1.0x)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RecordingSyncMode.entries.forEach { sync ->
                    FilterChip(
                        selected = state.recordingSyncMode == sync,
                        onClick = { onSelectSyncMode(sync) },
                        label = {
                            Text(
                                text = sync.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyanContainer,
                            selectedLabelColor = NeonCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("promo_sync_${sync.name.lowercase()}")
                    )
                }
            }

            // Live timing sync preview note
            if (recMeta != null && state.voiceDurationMs > 300L) {
                val previewPlan = remember(recMeta.durationMs, state.voiceDurationMs, state.scriptText, state.recordingSyncMode) {
                    val chunks = PromoClipRenderer.splitScriptForTts(state.scriptText, 72)
                    PromoClipRenderer.buildRecordingSyncPlan(
                        videoDurationMs = recMeta.durationMs,
                        voiceDurationMs = state.voiceDurationMs,
                        scriptChunks = chunks,
                        syncMode = state.recordingSyncMode
                    )
                }
                Text(
                    text = "အချိန်ကိုက် အစီအစဉ်: ${PromoClipRenderer.describeRecordingSyncPlan(previewPlan, recMeta.durationMs)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = NeonCyan
                )
            }
        } else {
            OutlinedButton(
                onClick = {
                    screenshotPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                border = BorderStroke(1.dp, NeonCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("promo_pick_screenshots_btn")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Screenshot ပုံများ ရွေးမည် (${state.screenshotPaths.size})", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            }

            if (state.screenshotPaths.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.screenshotPaths.forEachIndexed { idx, path ->
                        Surface(
                            color = DarkBlueCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(4.dp)
                            ) {
                                Box(modifier = Modifier.size(width = 72.dp, height = 96.dp)) {
                                    AsyncImage(
                                        model = File(path),
                                        contentDescription = "Screenshot ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 72.dp, height = 96.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Surface(
                                        color = Color(0xAA0F172A),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(3.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.TopEnd,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(48.dp)
                                            .clickable { onRemoveScreenshot(idx) }
                                            .testTag("promo_remove_shot_$idx")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .padding(3.dp)
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xCCDC2626))
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove Screenshot", tint = Color.White, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(
                                        onClick = { onMoveScreenshot(idx, idx - 1) },
                                        enabled = idx > 0,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Move Left", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { onMoveScreenshot(idx, idx + 1) },
                                        enabled = idx < state.screenshotPaths.lastIndex,
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Move Right", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Transition Effect selector chips (4 effects)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ClipTransitionEffect.entries.forEach { effect ->
                    FilterChip(
                        selected = state.transitionEffect == effect,
                        onClick = { onSelectTransition(effect) },
                        label = {
                            Text(
                                text = effect.shortLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricBlueContainer,
                            selectedLabelColor = NeonCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("promo_effect_${effect.name.lowercase()}")
                    )
                }
            }
        }

        // Ratio & Captions row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(VideoAspectRatioOption.RATIO_9_16 to "9:16", VideoAspectRatioOption.RATIO_16_9 to "16:9").forEach { (opt, lbl) ->
                FilterChip(
                    selected = state.aspectRatioOption == opt,
                    onClick = { onSelectAspectRatio(opt) },
                    label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = NeonCyanContainer,
                        selectedLabelColor = NeonCyan
                    ),
                    modifier = Modifier.height(48.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text("Caption", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
            Switch(
                checked = state.burnScriptCaptions,
                onCheckedChange = onToggleCaptions,
                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = ElectricBlue),
                modifier = Modifier.testTag("promo_captions_switch")
            )
        }

        // Create MP4 button + progress
        val canRender = if (state.sourceMode == PromoSourceMode.RECORDING_VIDEO) {
            state.recordingVideoMeta != null
        } else {
            state.screenshotPaths.isNotEmpty()
        }
        Button(
            onClick = onRenderClipVideo,
            enabled = !state.isRenderingClip && canRender,
            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = Color.White),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("promo_render_clip_btn")
        ) {
            if (state.isRenderingClip) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("${(state.clipRenderProgress * 100).toInt()}% • MP4 ထုတ်နေသည်...", style = MaterialTheme.typography.labelMedium)
            } else {
                Icon(Icons.Rounded.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.sourceMode == PromoSourceMode.RECORDING_VIDEO) {
                        "အချိန်ကိုက် Video ထုတ်မည် (MP4)"
                    } else {
                        "Clip Video ထုတ်မည် (MP4)"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        if (state.isRenderingClip) {
            LinearProgressIndicator(
                progress = { state.clipRenderProgress.coerceIn(0f, 1f) },
                color = ElectricBlue,
                trackColor = ElectricBlueContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }

        if (state.clipRenderStatus.isNotBlank()) {
            Text(
                text = state.clipRenderStatus,
                style = MaterialTheme.typography.labelSmall,
                color = if (!state.outputClipMp4Path.isNullOrBlank()) EmeraldSuccess else SoftBlueText
            )
        }

        if (!state.outputClipMp4Path.isNullOrBlank() && File(state.outputClipMp4Path).exists()) {
            Button(
                onClick = onSaveClipToGallery,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("promo_save_mp4_btn")
            ) {
                Icon(
                    imageVector = if (state.savedClipGalleryUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (state.savedClipGalleryUri != null) "Gallery ထဲ သိမ်းပြီးပါပြီ (${formatMs(state.outputClipDurationMs)})" else "Gallery ထဲ သိမ်းမည် (MP4)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        // --- Section 3: Auto-generated TikTok Thumbnail (9:16) & Hashtags ---
        val showPromoAssets = !state.outputClipMp4Path.isNullOrBlank() ||
            state.thumbnailCandidatePaths.isNotEmpty() ||
            state.isGeneratingThumbnail
        if (showPromoAssets) {
            val clipboardManager = LocalClipboardManager.current
            var copiedHashtags by remember { mutableStateOf(false) }

            LaunchedEffect(copiedHashtags) {
                if (copiedHashtags) {
                    kotlinx.coroutines.delay(1800L)
                    copiedHashtags = false
                }
            }

            HorizontalDivider(color = OutlineCyanSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "3. TikTok Thumbnail & Hashtags",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = TextWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onRegenerateThumbnail,
                    enabled = !state.isGeneratingThumbnail && !state.outputClipMp4Path.isNullOrBlank(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, OutlineCyanGlow),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("promo_regen_thumb_btn")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("ပြန်ထုတ်", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                }
            }

            if (state.isGeneratingThumbnail) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = NeonCyan, strokeWidth = 2.dp)
                    Text(
                        text = "9:16 Thumbnail နှင့် Hashtags ပြင်ဆင်နေသည်...",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                }
            }

            // Selectable 9:16 frame candidates extracted from the rendered MP4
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

            // Live 9:16 Thumbnail Preview with Top-Center Editable Caption Overlay
            if (state.thumbnailRawFramePath.isNotBlank() && File(state.thumbnailRawFramePath).exists()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 180.dp)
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
                    Text("Thumbnail ခေါင်းစဉ် (Top-Center)", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                },
                placeholder = {
                    Text("ပုံပေါ်မှာ ပြမယ့် မြန်မာခေါင်းစဉ် ရေးပါ...", style = MaterialTheme.typography.bodySmall, color = MutedBlueText)
                },
                minLines = 1,
                maxLines = 2,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = TextWhite),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedContainerColor = DarkBlueCard,
                    unfocusedContainerColor = DarkBlueCard
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("promo_thumb_caption_input")
            )

            Button(
                onClick = onSaveThumbnail,
                enabled = !state.isSavingThumbnail && state.thumbnailRawFramePath.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("promo_download_thumb_btn")
            ) {
                if (state.isSavingThumbnail) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Thumbnail သိမ်းနေ...", style = MaterialTheme.typography.labelMedium)
                } else {
                    Icon(
                        imageVector = if (state.savedThumbnailUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (state.savedThumbnailUri != null) "Thumbnail သိမ်းပြီးပါပြီ (9:16)" else "Download Thumbnail (9:16)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            OutlinedTextField(
                value = state.hashtagsText,
                onValueChange = onHashtagsChange,
                label = {
                    Text("TikTok Hashtags", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                },
                placeholder = {
                    Text("#Foryou #fyp #MyanmarTikTok ...", style = MaterialTheme.typography.bodySmall, color = MutedBlueText)
                },
                minLines = 2,
                maxLines = 4,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = NeonCyan),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedContainerColor = DarkBlueCard,
                    unfocusedContainerColor = DarkBlueCard
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("promo_hashtags_input")
            )

            OutlinedButton(
                onClick = {
                    if (state.hashtagsText.isNotBlank()) {
                        clipboardManager.setText(AnnotatedString(state.hashtagsText.trim()))
                        copiedHashtags = true
                    }
                },
                enabled = state.hashtagsText.isNotBlank(),
                border = BorderStroke(1.dp, if (copiedHashtags) EmeraldSuccess else NeonCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("promo_copy_hashtags_btn")
            ) {
                Icon(
                    imageVector = if (copiedHashtags) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = if (copiedHashtags) EmeraldSuccess else NeonCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (copiedHashtags) "Hashtags Copy ကူးပြီးပါပြီ!" else "Copy All Hashtags",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (copiedHashtags) EmeraldSuccess else NeonCyan
                )
            }
        }
    }
}
