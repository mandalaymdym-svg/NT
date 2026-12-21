package com.example.ui.screens

import android.media.MediaPlayer
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.ClipTransitionEffect
import com.example.model.NaraVoicePreset
import com.example.model.PromoClipState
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
    onScreenshotsPicked: (List<Uri>) -> Unit,
    onRemoveScreenshot: (Int) -> Unit,
    onMoveScreenshot: (Int, Int) -> Unit,
    onSelectTransition: (ClipTransitionEffect) -> Unit,
    onSelectAspectRatio: (VideoAspectRatioOption) -> Unit,
    onToggleCaptions: (Boolean) -> Unit,
    onRenderClipVideo: () -> Unit,
    onSaveClipToGallery: () -> Unit
) {
    // Zero-permission Android Photo Picker for multiple screenshots (up to 12 clips)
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

        // --- Section 2: Screenshots -> Clip Video with Transitions ---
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
                Icon(Icons.Rounded.MovieCreation, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "2. Screenshot Clip (${state.screenshotPaths.size})",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(
                onClick = {
                    screenshotPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                border = BorderStroke(1.dp, NeonCyan),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("promo_pick_screenshots_btn")
            ) {
                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("ပုံရွေး", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
            }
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
        } else {
            Text(
                text = "App Screenshot ပုံတွေ ရွေးပြီး Effect နဲ့ မြန်မာအသံပါတဲ့ TikTok Video ထုတ်နိုင်ပါတယ်",
                style = MaterialTheme.typography.labelSmall,
                color = MutedBlueText
            )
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
        Button(
            onClick = onRenderClipVideo,
            enabled = !state.isRenderingClip && state.screenshotPaths.isNotEmpty(),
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
                Text("Clip Video ထုတ်မည် (MP4)", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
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
    }
}
