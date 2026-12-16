package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.ProviderDiagnosticState
import com.example.model.TtsProviderMode
import com.example.model.VoiceEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.OutlineSkySoft
import com.example.ui.theme.SkyPrimary
import com.example.ui.theme.SkyPrimaryContainer
import com.example.ui.theme.SkyPrimaryDeep
import com.example.ui.theme.StudioIceCanvas
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentSettings: ApiSettings,
    diagnosticState: ProviderDiagnosticState = ProviderDiagnosticState(),
    onSaveAndChange: (ApiSettings) -> Unit,
    onTestConnections: (ApiSettings) -> Unit = {},
    onRefreshUsage: (String) -> Unit = {},
    onPreviewVoice: (ApiSettings, DetectedLanguage) -> Unit = { _, _ -> },
    onStopPreview: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }

    LaunchedEffect(currentSettings) {
        draft = currentSettings
    }

    DisposableEffect(Unit) {
        onDispose { onStopPreview() }
    }

    fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Scaffold(
        containerColor = StudioIceCanvas,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "API Keys & Female Voice",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Encrypted Keystore Storage • Free Plans Only",
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyPrimaryDeep
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            onStopPreview()
                            onBack()
                        },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 6.dp
            ) {
                Button(
                    onClick = {
                        onStopPreview()
                        onSaveAndChange(draft)
                        onBack()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .height(52.dp)
                        .testTag("save_and_change_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SkyPrimary)
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Save and Change",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Consistent Adult Female Narration Voice & Fallback Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineSkySoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = SkyPrimaryDeep)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Adult Female Storytelling Voice",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "One consistent warm female voice across the entire movie recap",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = "TTS Routing Mode",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TtsProviderMode.entries.forEach { mode ->
                            FilterChip(
                                selected = draft.ttsProviderMode == mode,
                                onClick = {
                                    draft = draft.copy(
                                        ttsProviderMode = mode,
                                        voiceEngine = if (mode == TtsProviderMode.EDGE_TTS_ONLY) {
                                            VoiceEngine.EDGE_TTS_UNIVERSAL
                                        } else {
                                            VoiceEngine.ELEVENLABS
                                        },
                                        edgeTtsUniversalEnabled = if (mode == TtsProviderMode.EDGE_TTS_ONLY) true else draft.edgeTtsUniversalEnabled
                                    )
                                },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("tts_mode_${mode.name}"),
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SkyPrimaryContainer)
                            )
                        }
                    }

                    Text(
                        text = when (draft.ttsProviderMode) {
                            TtsProviderMode.AUTO -> "Primary: ElevenLabs Free Key 1 → Key 2 → Automatic Edge TTS Burmese Female (Nilar)."
                            TtsProviderMode.ELEVENLABS_ONLY -> "Uses ElevenLabs Free Key 1 → Key 2 only; stops with clear quota notice if exhausted."
                            TtsProviderMode.EDGE_TTS_ONLY -> "Uses Edge TTS Universal (my-MM-NilarNeural) directly with zero API key."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SkyPrimaryDeep
                    )

                    HorizontalDivider(color = OutlineSkySoft.copy(alpha = 0.7f))

                    Text(
                        text = "Consistent ElevenLabs Female Voice",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EdgeVoiceCatalog.elevenLabsFemalePresets.forEach { preset ->
                            FilterChip(
                                selected = draft.selectedElevenLabsVoiceId == preset.voiceId,
                                onClick = { draft = draft.copy(selectedElevenLabsVoiceId = preset.voiceId) },
                                label = { Text(preset.displayName) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SkyPrimaryContainer)
                            )
                        }
                    }

                    Text(
                        text = "Edge TTS Universal Burmese Female Fallback",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = SkyPrimaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Mic, contentDescription = null, tint = SkyPrimaryDeep, modifier = Modifier.size(18.dp))
                            Text(
                                text = "my-MM-NilarNeural • Natural Myanmar Adult Female (No API Key)",
                                style = MaterialTheme.typography.labelMedium,
                                color = SkyPrimaryDeep
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Narration Speed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = String.format(Locale.US, "%.2fx", draft.speakingSpeed),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = SkyPrimaryDeep
                            )
                        }
                        Slider(
                            value = draft.speakingSpeed.coerceIn(0.80f, 1.25f),
                            onValueChange = { spd -> draft = draft.copy(speakingSpeed = spd) },
                            valueRange = 0.80f..1.25f,
                            steps = 8,
                            modifier = Modifier.testTag("speaking_speed_slider"),
                            colors = SliderDefaults.colors(thumbColor = SkyPrimary, activeTrackColor = SkyPrimary)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (diagnosticState.isPreviewing) onStopPreview()
                            else onPreviewVoice(draft, DetectedLanguage.MYANMAR)
                        },
                        border = BorderStroke(1.dp, OutlineSkySoft),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("preview_myanmar_button")
                    ) {
                        Icon(
                            imageVector = if (diagnosticState.isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                            contentDescription = "Preview Burmese female voice",
                            tint = SkyPrimaryDeep
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (diagnosticState.isPreviewing) "Stop Voice Preview" else "Preview Female Burmese Voice",
                            color = SkyPrimaryDeep,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (!diagnosticState.lastPreviewMessage.isNullOrBlank()) {
                        Text(
                            text = diagnosticState.lastPreviewMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = SkyPrimaryDeep,
                            modifier = Modifier.testTag("preview_status_text")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Edge TTS Universal Fallback", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draft.edgeTtsUniversalEnabled,
                            onCheckedChange = { draft = draft.copy(edgeTtsUniversalEnabled = it) },
                            modifier = Modifier.testTag("edge_tts_switch")
                        )
                    }
                }
            }

            // 2. Live Connection Test & Free-Plan Quota Guard
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineSkySoft)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = SkyPrimaryDeep)
                            Text("Provider Connection & Quota", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = { onRefreshUsage(draft.activeElevenLabsKey()) },
                            modifier = Modifier.testTag("refresh_usage_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh quota", tint = SkyPrimaryDeep)
                        }
                    }

                    ProviderStatusRow("Groq Key #1", diagnosticState.groq1Status, diagnosticState.groq1Connected, "groq_1_status")
                    ProviderStatusRow("Groq Key #2", diagnosticState.groq2Status, diagnosticState.groq2Connected, "groq_2_status")
                    ProviderStatusRow("AssemblyAI", diagnosticState.assemblyStatus, diagnosticState.assemblyConnected, "assembly_status")
                    ProviderStatusRow("ElevenLabs #1", diagnosticState.elevenLabs1Status, diagnosticState.elevenLabs1Connected, "elevenlabs_1_status")
                    ProviderStatusRow("ElevenLabs #2", diagnosticState.elevenLabs2Status, diagnosticState.elevenLabs2Connected, "elevenlabs_2_status")
                    ProviderStatusRow("Edge TTS Universal", diagnosticState.edgeTtsStatus, diagnosticState.edgeTtsConnected, "edgetts_provider_status")

                    val usage = diagnosticState.usageInfo
                    if (usage != null && usage.characterLimit > 0) {
                        val frac = (usage.characterCount.toFloat() / usage.characterLimit.toFloat()).coerceIn(0f, 1f)
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            color = if (usage.isExhausted) ErrorCrimson else EmeraldSuccess
                        )
                        Text(
                            text = "Active ElevenLabs Free Quota: ${usage.characterCount} / ${usage.characterLimit} chars (${usage.remainingCharacters} left)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (usage.isExhausted) ErrorCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("elevenlabs_usage_text")
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Free-Plan Only Guard: Never upgrades or purchases credits automatically.",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldSuccess
                        )
                    }

                    Button(
                        onClick = { onTestConnections(draft) },
                        enabled = !diagnosticState.isTesting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_connections_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SkyPrimaryDeep)
                    ) {
                        if (diagnosticState.isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Testing All Providers...")
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Test All Connections", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. Groq API Keys (2 slots)
            ApiProviderCard(
                title = "Groq API Keys (2 Slots)",
                subtitle = "Burmese localization, vision frame selection & TikTok tags",
                icon = Icons.Rounded.Key,
                isConfigured = draft.groqKey1.isNotBlank() || draft.groqKey2.isNotBlank(),
                statusText = if (draft.groqKey1.isNotBlank()) "Key #1 Primary Ready" else "Missing Primary Key",
                onTestClick = { onTestConnections(draft) },
                onGetKey = { openExternalUrl("https://console.groq.com/keys") }
            ) {
                ApiKeyTextField(
                    label = "Groq API Key #1 (Primary)",
                    value = draft.groqKey1,
                    onValueChange = { draft = draft.copy(groqKey1 = it) },
                    tag = "groq_key_1_input"
                )
                Spacer(Modifier.height(10.dp))
                ApiKeyTextField(
                    label = "Groq API Key #2 (Quota Rotation Backup)",
                    value = draft.groqKey2,
                    onValueChange = { draft = draft.copy(groqKey2 = it) },
                    tag = "groq_key_2_input"
                )
            }

            // 4. AssemblyAI API Key (1 slot)
            ApiProviderCard(
                title = "AssemblyAI Key (1 Slot)",
                subtitle = "Speaker detection, utterance & word timestamps",
                icon = Icons.Rounded.GraphicEq,
                isConfigured = draft.assemblyKey.isNotBlank(),
                statusText = if (draft.assemblyKey.isNotBlank()) "Configured" else "Key Required",
                onTestClick = { onTestConnections(draft) },
                onGetKey = { openExternalUrl("https://www.assemblyai.com/dashboard/signup") }
            ) {
                ApiKeyTextField(
                    label = "AssemblyAI API Key",
                    value = draft.assemblyKey,
                    onValueChange = { draft = draft.copy(assemblyKey = it) },
                    tag = "assembly_key_input"
                )
            }

            // 5. ElevenLabs API Keys (2 slots)
            ApiProviderCard(
                title = "ElevenLabs Keys (2 Free Slots)",
                subtitle = "Primary female voiceover; auto-rotates #1 → #2 → Edge TTS",
                icon = Icons.Rounded.RecordVoiceOver,
                isConfigured = draft.elevenLabsKey1.isNotBlank() || draft.elevenLabsKey2.isNotBlank(),
                statusText = when {
                    draft.elevenLabsKey1.isNotBlank() && draft.elevenLabsKey2.isNotBlank() -> "Key #1 + Backup #2 Ready"
                    draft.elevenLabsKey1.isNotBlank() -> "Key #1 Ready"
                    draft.elevenLabsKey2.isNotBlank() -> "Key #2 Ready"
                    else -> "Optional (Edge TTS Free Ready)"
                },
                onTestClick = { onTestConnections(draft) },
                onGetKey = { openExternalUrl("https://elevenlabs.io/app/settings/api-keys") }
            ) {
                ApiKeyTextField(
                    label = "ElevenLabs Key #1 (Primary Free)",
                    value = draft.elevenLabsKey1,
                    onValueChange = { draft = draft.copy(elevenLabsKey1 = it) },
                    tag = "elevenlabs_key_1_input"
                )
                Spacer(Modifier.height(10.dp))
                ApiKeyTextField(
                    label = "ElevenLabs Key #2 (Backup Free)",
                    value = draft.elevenLabsKey2,
                    onValueChange = { draft = draft.copy(elevenLabsKey2 = it) },
                    tag = "elevenlabs_key_2_input"
                )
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
        null -> AmberGold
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
            Text(name, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = iconColor
        )
    }
}

@Composable
private fun ApiProviderCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isConfigured: Boolean,
    statusText: String,
    onTestClick: () -> Unit,
    onGetKey: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isConfigured) SkyPrimary.copy(alpha = 0.5f) else OutlineSkySoft)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(icon, contentDescription = null, tint = SkyPrimaryDeep)
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isConfigured) EmeraldSuccess else AmberGold
                        )
                    }
                }
                OutlinedButton(
                    onClick = onGetKey,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, OutlineSkySoft),
                    modifier = Modifier.height(38.dp)
                ) {
                    Text("Get Key", style = MaterialTheme.typography.labelMedium, color = SkyPrimaryDeep)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Get API Key", tint = SkyPrimaryDeep, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onTestClick,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlineSkySoft),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = SkyPrimaryDeep, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(6.dp))
                Text("Connection Test", style = MaterialTheme.typography.labelMedium, color = SkyPrimaryDeep)
            }
        }
    }
}

@Composable
private fun ApiKeyTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    tag: String
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key"
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag),
        shape = RoundedCornerShape(12.dp)
    )
}
