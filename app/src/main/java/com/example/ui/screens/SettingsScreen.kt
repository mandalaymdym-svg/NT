package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApiSettings
import com.example.model.ProviderDiagnosticState
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceGender
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentSettings: ApiSettings,
    diagnosticState: ProviderDiagnosticState = ProviderDiagnosticState(),
    onSaveSettings: (ApiSettings) -> Unit,
    onTestConnections: (ApiSettings) -> Unit = {}
) {
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }
    var showVaultInputs by remember { mutableStateOf(false) }

    LaunchedEffect(currentSettings) {
        draft = currentSettings
    }

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = DarkBlueSurface,
                border = BorderStroke(0.5.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium,
                        color = NeonCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "မြန်မာ Voiceover, Subtitle နှင့် Video Output ပြင်ဆင်ချက်များ",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                }
            }
        },
        bottomBar = {
            Surface(
                color = DarkBlueSurface,
                shadowElevation = 6.dp,
                border = BorderStroke(0.5.dp, OutlineCyanGlow)
            ) {
                Button(
                    onClick = { onSaveSettings(draft) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .height(50.dp)
                        .testTag("save_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "ပြင်ဆင်ချက်များ သိမ်းမည်",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. မြန်မာ Voiceover Settings (Voice Gender, Voice Speed, Voice Volume)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = "မြန်မာ Voiceover Settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text("မြန်မာ Voice Gender", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VoiceGender.entries.forEach { gender ->
                            FilterChip(
                                selected = draft.voiceGender == gender,
                                onClick = { draft = draft.copy(voiceGender = gender) },
                                label = { Text(gender.label) },
                                modifier = Modifier.testTag("voice_gender_${gender.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Voice Speed (အသံမြန်နှုန်း)", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                            Text(
                                text = String.format(Locale.US, "%.2fx", draft.speakingSpeed),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.speakingSpeed.coerceIn(0.75f, 1.35f),
                            onValueChange = { spd -> draft = draft.copy(speakingSpeed = spd) },
                            valueRange = 0.75f..1.35f,
                            modifier = Modifier.testTag("speaking_speed_slider"),
                            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Voice Volume (အသံအတိုးအကျယ်)", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                            Text(
                                text = "${(draft.voiceVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.voiceVolume.coerceIn(0f, 1f),
                            onValueChange = { vol -> draft = draft.copy(voiceVolume = vol) },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("voice_volume_slider"),
                            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                        )
                    }
                }
            }

            // 2. Subtitle Settings (Enable/Disable, Font, Size, Vertical Position)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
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
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = NeonCyan)
                            Text(
                                text = "Subtitle Settings",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Switch(
                            checked = draft.subtitleEnabled,
                            onCheckedChange = { draft = draft.copy(subtitleEnabled = it) },
                            modifier = Modifier.testTag("subtitle_enabled_switch")
                        )
                    }

                    Text("Subtitle Font", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SubtitleFontFamily.entries.forEach { fontFamily ->
                            FilterChip(
                                selected = draft.subtitleFont == fontFamily,
                                onClick = { draft = draft.copy(subtitleFont = fontFamily) },
                                label = { Text(fontFamily.label) },
                                modifier = Modifier.testTag("subtitle_font_${fontFamily.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtitle Size", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                            Text(
                                text = "${draft.subtitleSizeSp.toInt()} sp",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.subtitleSizeSp.coerceIn(14f, 36f),
                            onValueChange = { sz -> draft = draft.copy(subtitleSizeSp = sz) },
                            valueRange = 14f..36f,
                            modifier = Modifier.testTag("settings_subtitle_size_slider"),
                            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                        )
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Subtitle Vertical Position", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                            Text(
                                text = "${(draft.subtitleVerticalPosition * 100).toInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.subtitleVerticalPosition.coerceIn(0.08f, 0.92f),
                            onValueChange = { pos -> draft = draft.copy(subtitleVerticalPosition = pos) },
                            valueRange = 0.08f..0.92f,
                            modifier = Modifier.testTag("settings_subtitle_vertical_slider"),
                            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                        )
                    }
                }
            }

            // 3. Video Output Settings (Video Aspect Ratio, Video Quality)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = "Video Output Settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Text("Video Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoAspectRatioOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = draft.videoAspectRatio == ratio,
                                onClick = { draft = draft.copy(videoAspectRatio = ratio) },
                                label = { Text(ratio.label) },
                                modifier = Modifier.testTag("aspect_ratio_${ratio.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    Text("Video Quality", style = MaterialTheme.typography.labelMedium, color = SoftBlueText)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        VideoQualityOption.entries.forEach { q ->
                            FilterChip(
                                selected = draft.videoQuality == q,
                                onClick = { draft = draft.copy(videoQuality = q) },
                                label = { Text(q.label) },
                                modifier = Modifier.testTag("video_quality_${q.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }
                }
            }

            // 4. Secure Backend Readiness & Masked Keystore Vault (Never reveals plaintext API keys)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = NeonCyan)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Backend ချိတ်ဆက်မှုနှင့် Secure Vault",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "API Key များကို AndroidKeyStore ဖြင့်သာ လုံခြုံစွာ သိမ်းဆည်းပါသည်",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText
                            )
                        }
                    }

                    ProviderStatusRow(
                        name = "AssemblyAI (STT)",
                        status = when {
                            diagnosticState.assemblyConnected != null -> diagnosticState.assemblyStatus
                            draft.hasEnvAssemblyKey -> "Environment Secrets (.env) ချိတ်ဆက်ပြီး"
                            draft.assemblyKey.isNotBlank() -> "Secure Vault ချိတ်ဆက်ပြီး"
                            else -> "Secrets မထည့်ရသေးပါ"
                        },
                        connected = diagnosticState.assemblyConnected ?: (draft.hasEnvAssemblyKey || draft.assemblyKey.isNotBlank()),
                        tag = "assembly_status"
                    )
                    ProviderStatusRow(
                        name = "Groq (မြန်မာ ဘာသာပြန်)",
                        status = when {
                            diagnosticState.groqConnected != null -> diagnosticState.groqStatus
                            draft.hasEnvGroqKey -> "Environment Secrets (.env) ချိတ်ဆက်ပြီး"
                            draft.activeGroqKey().isNotBlank() -> "Secure Vault ချိတ်ဆက်ပြီး"
                            else -> "Secrets မထည့်ရသေးပါ"
                        },
                        connected = diagnosticState.groqConnected ?: (draft.hasEnvGroqKey || draft.activeGroqKey().isNotBlank()),
                        tag = "groq_status"
                    )
                    ProviderStatusRow(
                        name = "Nara Mini v1 (မြန်မာ TTS)",
                        status = diagnosticState.naraStatus,
                        connected = diagnosticState.naraConnected ?: true,
                        tag = "nara_tts_status"
                    )

                    Button(
                        onClick = { onTestConnections(draft) },
                        enabled = !diagnosticState.isTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_connections_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DarkBlueCard)
                    ) {
                        if (diagnosticState.isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = NeonCyan, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("စစ်ဆေးနေသည်...", color = Color.White)
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = NeonCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("ချိတ်ဆက်မှု စစ်ဆေးမည်", color = NeonCyan, fontWeight = FontWeight.Bold)
                        }
                    }

                    HorizontalDivider(color = OutlineCyanGlow.copy(alpha = 0.6f))

                    OutlinedButton(
                        onClick = { showVaultInputs = !showVaultInputs },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OutlineCyanGlow),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_secure_vault_button")
                    ) {
                        Text(
                            text = if (showVaultInputs) "Secure Vault ပိတ်မည်" else "Secure Keystore Vault ပြင်ဆင်မည်",
                            color = SoftBlueText
                        )
                    }

                    AnimatedVisibility(visible = showVaultInputs) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            MaskedSecretField(
                                label = "AssemblyAI Secret (Masked)",
                                value = draft.assemblyKey,
                                onValueChange = { draft = draft.copy(assemblyKey = it) },
                                tag = "assembly_key_input"
                            )
                            MaskedSecretField(
                                label = "Groq Primary Secret (Masked)",
                                value = draft.groqKey1,
                                onValueChange = { draft = draft.copy(groqKey1 = it) },
                                tag = "groq_key_1_input"
                            )
                            MaskedSecretField(
                                label = "Groq Backup Secret (Masked)",
                                value = draft.groqKey2,
                                onValueChange = { draft = draft.copy(groqKey2 = it) },
                                tag = "groq_key_2_input"
                            )
                            MaskedSecretField(
                                label = "Hugging Face Token (Optional - Masked)",
                                value = draft.huggingFaceToken,
                                onValueChange = { draft = draft.copy(huggingFaceToken = it) },
                                tag = "hf_token_input"
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ProviderStatusRow(
    name: String,
    status: String,
    connected: Boolean?,
    tag: String
) {
    val iconColor = when (connected) {
        true -> EmeraldSuccess
        false -> ErrorCrimson
        null -> AmberWarning
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (connected == false) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(16.dp)
            )
            Text(name, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = iconColor
        )
    }
}

@Composable
private fun MaskedSecretField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = NeonCyan,
            unfocusedBorderColor = OutlineCyanGlow,
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = NeonCyan,
            unfocusedLabelColor = SoftBlueText
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(12.dp)
    )
}
