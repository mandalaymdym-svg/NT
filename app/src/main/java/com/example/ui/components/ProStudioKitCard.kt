package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BgmMood
import com.example.model.ProStudioConfig
import com.example.model.SilenceTrimMode
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProStudioKitCard(
    config: ProStudioConfig,
    onUpdateConfig: ((ProStudioConfig) -> ProStudioConfig) -> Unit,
    onPickBgmAudio: () -> Unit,
    onClearBgmAudio: () -> Unit,
    onAddPronunciationRule: (String, String) -> Unit,
    onTogglePronunciationRule: (String) -> Unit,
    onRemovePronunciationRule: (String) -> Unit,
    onLoadStarterRules: () -> Unit,
    onPickIntroClip: () -> Unit,
    onClearIntroClip: () -> Unit,
    onPickOutroClip: () -> Unit,
    onClearOutroClip: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var newMatch by remember { mutableStateOf("") }
    var newReplacement by remember { mutableStateOf("") }

    val activeCount = remember(config) {
        listOf(
            config.isBgmActive,
            config.autoSfxEnabled,
            config.silenceTrimMode != SilenceTrimMode.NORMAL,
            config.pronunciationEnabled && config.pronunciationRules.isNotEmpty(),
            config.activeIntroPath != null || config.activeOutroPath != null
        ).count { it }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = DarkBlueSurface,
        border = BorderStroke(1.dp, if (activeCount > 0) NeonCyan.copy(alpha = 0.7f) else OutlineCyanSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("pro_studio_kit_card")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clickable { expanded = !expanded }
                    .testTag("pro_studio_kit_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Pro Studio Tools",
                        tint = NeonCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (activeCount > 0) "Pro Studio Tools • $activeCount ခုဖွင့်ထား" else "Pro Studio Tools",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "BGM • Auto-SFX • အသံထွက် • Silence Trim • Intro/Outro",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = SoftBlueText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "ပိတ်မည်" else "ဖွင့်မည်",
                    tint = NeonCyan
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    HorizontalDivider(color = OutlineCyanSubtle)

                    // 1. BGM & Auto-Ducking
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "နောက်ခံတေးဂီတ (BGM) & Auto-Ducking",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            BgmMood.entries.forEach { mood ->
                                CinemaChip(
                                    label = mood.label,
                                    selected = config.bgmMood == mood,
                                    onClick = {
                                        if (mood == BgmMood.CUSTOM_FILE && config.bgmCustomPath.isBlank()) {
                                            onPickBgmAudio()
                                        } else {
                                            onUpdateConfig { it.copy(bgmMood = mood) }
                                        }
                                    },
                                    testTag = "bgm_mood_${mood.name.lowercase()}"
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPickBgmAudio,
                                border = BorderStroke(1.dp, OutlineCyanGlow),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = TextWhite),
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("pick_bgm_audio_button")
                            ) {
                                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonCyan)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = config.bgmCustomName.ifBlank { "MP3 ရွေးမည်" },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (config.bgmCustomPath.isNotBlank()) {
                                IconButton(
                                    onClick = onClearBgmAudio,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "BGM ဖယ်မည်", tint = SoftBlueText)
                                }
                            }
                        }
                        if (config.bgmMood != BgmMood.OFF) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "BGM အသံအတိုးအကျယ် • ${(config.clampedBgmVolume() * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextWhite
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Auto-Duck",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SoftBlueText
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Switch(
                                            checked = config.bgmAutoDucking,
                                            onCheckedChange = { on -> onUpdateConfig { it.copy(bgmAutoDucking = on) } },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = Color.White,
                                                checkedTrackColor = ElectricBlue,
                                                uncheckedTrackColor = DarkBlueHighest
                                            ),
                                            modifier = Modifier.testTag("bgm_autoduck_switch")
                                        )
                                    }
                                }
                                Slider(
                                    value = config.clampedBgmVolume(),
                                    onValueChange = { v -> onUpdateConfig { it.copy(bgmVolume = v.coerceIn(0f, 1f)) } },
                                    valueRange = 0.05f..0.75f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = NeonCyan,
                                        activeTrackColor = ElectricBlue,
                                        inactiveTrackColor = DarkBlueHighest
                                    ),
                                    modifier = Modifier.fillMaxWidth().testTag("bgm_volume_slider")
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = OutlineCyanSubtle)

                    // 4. Auto Jump-Cut / Silence Trim
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Auto Jump-Cut / Silence Trim",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = config.silenceTrimMode.description,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SilenceTrimMode.entries.forEach { mode ->
                                CinemaChip(
                                    label = mode.label,
                                    selected = config.silenceTrimMode == mode,
                                    onClick = { onUpdateConfig { it.copy(silenceTrimMode = mode) } },
                                    testTag = "silence_trim_${mode.name.lowercase()}"
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = OutlineCyanSubtle)

                    // 7. Auto SFX
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "Auto Sound Effects (SFX)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = NeonCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Whoosh • Boom • Dramatic Hit • Comedy Pop",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = SoftBlueText
                                    )
                                }
                            }
                            Switch(
                                checked = config.autoSfxEnabled,
                                onCheckedChange = { on -> onUpdateConfig { it.copy(autoSfxEnabled = on) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = ElectricBlue,
                                    uncheckedTrackColor = DarkBlueHighest
                                ),
                                modifier = Modifier.testTag("auto_sfx_switch")
                            )
                        }
                        if (config.autoSfxEnabled) {
                            Text(
                                text = "SFX အသံပြင်းအား • ${(config.clampedSfxVolume() * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextWhite
                            )
                            Slider(
                                value = config.clampedSfxVolume(),
                                onValueChange = { v -> onUpdateConfig { it.copy(sfxVolume = v.coerceIn(0.10f, 0.85f)) } },
                                valueRange = 0.10f..0.85f,
                                colors = SliderDefaults.colors(
                                    thumbColor = NeonCyan,
                                    activeTrackColor = ElectricBlue,
                                    inactiveTrackColor = DarkBlueHighest
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("auto_sfx_slider")
                            )
                        }
                    }

                    HorizontalDivider(color = OutlineCyanSubtle)

                    // 3. Smart Pronunciation Dictionary
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "အသံထွက် ပြင်ဆင်စာရင်း",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NeonCyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Switch(
                                checked = config.pronunciationEnabled,
                                onCheckedChange = { on -> onUpdateConfig { it.copy(pronunciationEnabled = on) } },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = ElectricBlue,
                                    uncheckedTrackColor = DarkBlueHighest
                                ),
                                modifier = Modifier.testTag("pronunciation_switch")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newMatch,
                                onValueChange = { newMatch = it },
                                label = { Text("မူရင်းစာ", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                colors = cinemaTextFieldColors(),
                                modifier = Modifier.weight(1f).testTag("pron_match_input")
                            )
                            OutlinedTextField(
                                value = newReplacement,
                                onValueChange = { newReplacement = it },
                                label = { Text("ဖတ်ရမည့်အသံ", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                colors = cinemaTextFieldColors(),
                                modifier = Modifier.weight(1f).testTag("pron_replace_input")
                            )
                            IconButton(
                                onClick = {
                                    if (newMatch.isNotBlank() && newReplacement.isNotBlank()) {
                                        onAddPronunciationRule(newMatch, newReplacement)
                                        newMatch = ""
                                        newReplacement = ""
                                    }
                                },
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pron_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "ထည့်မည်", tint = NeonCyan)
                            }
                        }
                        if (config.pronunciationRules.isEmpty()) {
                            OutlinedButton(
                                onClick = onLoadStarterRules,
                                border = BorderStroke(1.dp, OutlineCyanGlow),
                                modifier = Modifier.minimumInteractiveComponentSize().testTag("pron_starter_button")
                            ) {
                                Text("အသုံးများသော စာလုံး ၆ ခု ထည့်မည် (Iron Man, CEO...)", style = MaterialTheme.typography.labelSmall, color = TextWhite)
                            }
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                config.pronunciationRules.forEach { rule ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (rule.enabled) DarkBlueCard else DarkBlueHighest.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (rule.enabled) NeonCyan.copy(alpha = 0.6f) else OutlineCyanSubtle)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable { onTogglePronunciationRule(rule.id) }
                                                .padding(start = 8.dp)
                                        ) {
                                            Text(
                                                text = "${rule.match} → ${rule.replacement}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (rule.enabled) TextWhite else SoftBlueText,
                                                maxLines = 1
                                            )
                                            IconButton(
                                                onClick = { onRemovePronunciationRule(rule.id) },
                                                modifier = Modifier.minimumInteractiveComponentSize()
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "ဖျက်မည်", tint = SoftBlueText, modifier = Modifier.size(14.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = OutlineCyanSubtle)

                    // 6. Channel Intro / Outro Clips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Movie, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Channel Intro / Outro Clip",
                                style = MaterialTheme.typography.labelLarge,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPickIntroClip,
                                border = BorderStroke(1.dp, if (config.activeIntroPath != null) NeonCyan else OutlineCyanGlow),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_intro_clip_button")
                            ) {
                                Text(
                                    text = if (config.introClipName.isNotBlank()) "Intro: ${config.introClipName}" else "+ Intro Clip",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextWhite
                                )
                            }
                            if (config.introClipPath.isNotBlank()) {
                                IconButton(onClick = onClearIntroClip, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Intro ဖယ်မည်", tint = SoftBlueText)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onPickOutroClip,
                                border = BorderStroke(1.dp, if (config.activeOutroPath != null) NeonCyan else OutlineCyanGlow),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_outro_clip_button")
                            ) {
                                Text(
                                    text = if (config.outroClipName.isNotBlank()) "Outro: ${config.outroClipName}" else "+ Outro Clip",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextWhite
                                )
                            }
                            if (config.outroClipPath.isNotBlank()) {
                                IconButton(onClick = onClearOutroClip, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Outro ဖယ်မည်", tint = SoftBlueText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
