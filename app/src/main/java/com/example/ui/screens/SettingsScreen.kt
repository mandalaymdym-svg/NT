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
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApiSettings
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.EnglishAccent
import com.example.model.LlmEngine
import com.example.model.ProviderDiagnosticState
import com.example.model.SttEngine
import com.example.model.TtsProviderMode
import com.example.model.VoiceEngine
import com.example.model.VoiceGender
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralAccent
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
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

    fun updateGenderAndSyncVoices(newGender: VoiceGender) {
        val defaultEng = EdgeVoiceCatalog.defaultEnglishVoice(draft.englishAccent, newGender)
        val defaultMm = EdgeVoiceCatalog.defaultMyanmarVoice(newGender)
        draft = draft.copy(
            voiceGender = newGender,
            selectedEnglishVoiceId = defaultEng.id,
            selectedMyanmarVoiceId = defaultMm.id
        )
    }

    fun updateAccentAndSyncVoice(newAccent: EnglishAccent) {
        val defaultEng = EdgeVoiceCatalog.defaultEnglishVoice(newAccent, draft.voiceGender)
        draft = draft.copy(
            englishAccent = newAccent,
            selectedEnglishVoiceId = defaultEng.id
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "API & Voice Settings",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Free Plan Routing • $0 Operating Cost Target",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                tonalElevation = 8.dp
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
                        .height(54.dp)
                        .testTag("save_and_change_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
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
            // 1. Voiceover Engine, Routing, Accent, Voices, Speed & Preview
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, CoralAccent.copy(alpha = 0.45f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = CoralAccent
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Voiceover Engine & Settings",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "ElevenLabs Free priority with automatic Edge TTS fallback",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // TTS Provider Mode: Auto / ElevenLabs / Edge TTS
                    Text(
                        text = "TTS Provider",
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
                                    val legacyEngine = if (mode == TtsProviderMode.EDGE_TTS_ONLY) {
                                        VoiceEngine.EDGE_TTS_UNIVERSAL
                                    } else {
                                        VoiceEngine.ELEVENLABS
                                    }
                                    draft = draft.copy(
                                        ttsProviderMode = mode,
                                        voiceEngine = legacyEngine,
                                        edgeTtsUniversalEnabled = if (mode == TtsProviderMode.EDGE_TTS_ONLY) true else draft.edgeTtsUniversalEnabled
                                    )
                                },
                                label = { Text(mode.shortLabel) },
                                modifier = Modifier.testTag("tts_mode_${mode.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }

                    Text(
                        text = when (draft.ttsProviderMode) {
                            TtsProviderMode.AUTO -> "Auto mode tries ElevenLabs Free first and falls back automatically to Edge TTS Free on quota exhaustion or outage."
                            TtsProviderMode.ELEVENLABS_ONLY -> "Manual ElevenLabs mode uses Free Plan quota only and reports quota exhaustion without switching."
                            TtsProviderMode.EDGE_TTS_ONLY -> "Edge TTS Free mode uses Microsoft Neural voices directly with zero API key needed."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSecondary
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    // Voice Gender: Male / Female
                    Text(
                        text = "Voice Gender",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        VoiceGender.entries.forEach { gender ->
                            FilterChip(
                                selected = draft.voiceGender == gender,
                                onClick = { updateGenderAndSyncVoices(gender) },
                                label = { Text(gender.label) },
                                modifier = Modifier.testTag("voice_gender_${gender.name}")
                            )
                        }
                    }

                    // English Accent: American / British
                    Text(
                        text = "English Accent (Default: American en-US)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EnglishAccent.entries.forEach { accent ->
                            FilterChip(
                                selected = draft.englishAccent == accent,
                                onClick = { updateAccentAndSyncVoice(accent) },
                                label = { Text("${accent.label} (${accent.localeCode})") },
                                modifier = Modifier.testTag("english_accent_${accent.name}")
                            )
                        }
                    }

                    // English Voice Selection (all 5 Edge Neural voices)
                    Text(
                        text = "English Voice Selection (Movie Recap Narrators)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EdgeVoiceCatalog.englishVoices.forEach { voice ->
                            FilterChip(
                                selected = draft.selectedEnglishVoiceId == voice.id,
                                onClick = {
                                    val accent = if (voice.locale == "en-GB") EnglishAccent.BRITISH else EnglishAccent.AMERICAN
                                    draft = draft.copy(
                                        selectedEnglishVoiceId = voice.id,
                                        voiceGender = voice.gender,
                                        englishAccent = accent
                                    )
                                },
                                label = { Text("${voice.displayName} • ${voice.gender.label}") },
                                modifier = Modifier.testTag("voice_option_${voice.id}")
                            )
                        }
                    }

                    // Myanmar Voice Selection
                    Text(
                        text = "Myanmar Voice Selection (Edge TTS Free / ElevenLabs Su)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EdgeVoiceCatalog.myanmarVoices.forEach { voice ->
                            FilterChip(
                                selected = draft.selectedMyanmarVoiceId == voice.id,
                                onClick = {
                                    draft = draft.copy(selectedMyanmarVoiceId = voice.id)
                                },
                                label = { Text("${voice.displayName} • ${voice.gender.label}") },
                                modifier = Modifier.testTag("voice_option_${voice.id}")
                            )
                        }
                    }

                    // Speaking Speed
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Speaking Speed",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "%.2fx", draft.speakingSpeed),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = CoralAccent
                            )
                        }
                        Slider(
                            value = draft.speakingSpeed.coerceIn(0.75f, 1.35f),
                            onValueChange = { spd -> draft = draft.copy(speakingSpeed = spd) },
                            valueRange = 0.75f..1.35f,
                            steps = 11,
                            modifier = Modifier.testTag("speaking_speed_slider"),
                            colors = SliderDefaults.colors(
                                thumbColor = CoralAccent,
                                activeTrackColor = CoralAccent
                            )
                        )
                    }

                    // Voice Preview
                    Text(
                        text = "Voice Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val previewLang = if (draft.englishAccent == EnglishAccent.BRITISH) {
                            DetectedLanguage.BRITISH_ENGLISH
                        } else {
                            DetectedLanguage.AMERICAN_ENGLISH
                        }
                        OutlinedButton(
                            onClick = {
                                if (diagnosticState.isPreviewing) {
                                    onStopPreview()
                                } else {
                                    onPreviewVoice(draft, previewLang)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preview_english_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (diagnosticState.isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = "Preview English voice"
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (diagnosticState.isPreviewing) "Stop" else "Preview EN")
                        }

                        OutlinedButton(
                            onClick = {
                                if (diagnosticState.isPreviewing) {
                                    onStopPreview()
                                } else {
                                    onPreviewVoice(draft, DetectedLanguage.MYANMAR)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("preview_myanmar_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = if (diagnosticState.isPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = "Preview Myanmar voice"
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (diagnosticState.isPreviewing) "Stop" else "Preview MM")
                        }
                    }

                    if (!diagnosticState.lastPreviewMessage.isNullOrBlank()) {
                        Text(
                            text = diagnosticState.lastPreviewMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanSecondary,
                            modifier = Modifier.testTag("preview_status_text")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

                    // Edge TTS Free Fallback toggle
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
                            Icon(
                                Icons.Rounded.Mic,
                                contentDescription = null,
                                tint = CyanSecondary
                            )
                            Column {
                                Text(
                                    text = "Edge TTS Universal (Free Fallback)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Auto fallback for English & Myanmar at $0 cost",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = draft.edgeTtsUniversalEnabled,
                            onCheckedChange = { draft = draft.copy(edgeTtsUniversalEnabled = it) },
                            modifier = Modifier.testTag("edge_tts_switch")
                        )
                    }
                }
            }

            // 2. Provider Status, ElevenLabs Free Usage Status & API Connection Test
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f))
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
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = EmeraldSuccess)
                            Text("Provider & Quota Status", style = MaterialTheme.typography.titleMedium)
                        }
                        IconButton(
                            onClick = { onRefreshUsage(draft.activeElevenLabsKey()) },
                            modifier = Modifier.testTag("refresh_usage_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh ElevenLabs Usage")
                        }
                    }

                    // ElevenLabs Usage Status
                    val usage = diagnosticState.usageInfo
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "ElevenLabs Usage Status",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = usage?.tier?.uppercase(Locale.US) ?: "FREE PLAN",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (usage?.isExhausted == true) ErrorCrimson else AmberGold
                                )
                            }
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
                                    text = "${usage.characterCount} / ${usage.characterLimit} chars used • ${usage.remainingCharacters} remaining",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (usage.isExhausted) ErrorCrimson else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("elevenlabs_usage_text")
                                )
                            } else {
                                Text(
                                    text = diagnosticState.elevenLabsStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("elevenlabs_usage_text")
                                )
                            }
                        }
                    }

                    // Provider Status indicators
                    ProviderStatusRow(
                        name = "ElevenLabs Free",
                        status = diagnosticState.elevenLabsStatus,
                        connected = diagnosticState.elevenLabsConnected,
                        tag = "elevenlabs_provider_status"
                    )
                    ProviderStatusRow(
                        name = "Edge TTS Free",
                        status = diagnosticState.edgeTtsStatus,
                        connected = diagnosticState.edgeTtsConnected,
                        tag = "edgetts_provider_status"
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = EmeraldSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Zero-Cost Guard: Free Plan quota only — no paid upgrades, top-ups, or billing.",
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
                        colors = ButtonDefaults.buttonColors(containerColor = CyanSecondary)
                    ) {
                        if (diagnosticState.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Testing Connections...")
                        } else {
                            Icon(Icons.Rounded.NetworkCheck, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("API Connection Test", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 3. ElevenLabs API Keys (2 slots — Free Plan Only)
            ApiProviderCard(
                title = "ElevenLabs Keys (Free Plan Only)",
                subtitle = "Native EN (US/UK) + Burmese 'Su' (eleven_v3)",
                icon = Icons.Rounded.RecordVoiceOver,
                isConfigured = draft.elevenLabsKey1.isNotBlank() || draft.elevenLabsKey2.isNotBlank(),
                getKeyUrl = "https://elevenlabs.io/app/settings/api-keys",
                onGetKey = { openExternalUrl("https://elevenlabs.io/app/settings/api-keys") }
            ) {
                ApiKeyTextField(
                    label = "ElevenLabs Key #1",
                    value = draft.elevenLabsKey1,
                    onValueChange = { draft = draft.copy(elevenLabsKey1 = it) },
                    tag = "elevenlabs_key_1_input"
                )
                Spacer(Modifier.height(10.dp))
                ApiKeyTextField(
                    label = "ElevenLabs Key #2 (Backup Free Key)",
                    value = draft.elevenLabsKey2,
                    onValueChange = { draft = draft.copy(elevenLabsKey2 = it) },
                    tag = "elevenlabs_key_2_input"
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Active:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = draft.activeElevenLabsIndex == 1,
                        onClick = { draft = draft.copy(activeElevenLabsIndex = 1) },
                        label = { Text("Key #1") }
                    )
                    FilterChip(
                        selected = draft.activeElevenLabsIndex == 2,
                        onClick = { draft = draft.copy(activeElevenLabsIndex = 2) },
                        label = { Text("Key #2") }
                    )
                }
            }

            // 4. Groq API Keys (2 slots)
            ApiProviderCard(
                title = "Groq API Keys (2 Keys)",
                subtitle = "Whisper STT & Llama 3.3 Dialogue Translation",
                icon = Icons.Rounded.Key,
                isConfigured = draft.groqKey1.isNotBlank() || draft.groqKey2.isNotBlank(),
                getKeyUrl = "https://console.groq.com/keys",
                onGetKey = { openExternalUrl("https://console.groq.com/keys") }
            ) {
                ApiKeyTextField(
                    label = "Groq API Key #1",
                    value = draft.groqKey1,
                    onValueChange = { draft = draft.copy(groqKey1 = it) },
                    tag = "groq_key_1_input"
                )
                Spacer(Modifier.height(10.dp))
                ApiKeyTextField(
                    label = "Groq API Key #2 (Backup)",
                    value = draft.groqKey2,
                    onValueChange = { draft = draft.copy(groqKey2 = it) },
                    tag = "groq_key_2_input"
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Active:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilterChip(
                        selected = draft.activeGroqIndex == 1,
                        onClick = { draft = draft.copy(activeGroqIndex = 1) },
                        label = { Text("Groq #1") }
                    )
                    FilterChip(
                        selected = draft.activeGroqIndex == 2,
                        onClick = { draft = draft.copy(activeGroqIndex = 2) },
                        label = { Text("Groq #2") }
                    )
                }
            }

            // 5. AssemblyAI API Key (1 slot)
            ApiProviderCard(
                title = "AssemblyAI Key (1 Key)",
                subtitle = "High-accuracy Speech-to-Text with sentence timestamps",
                icon = Icons.Rounded.GraphicEq,
                isConfigured = draft.assemblyKey.isNotBlank(),
                getKeyUrl = "https://www.assemblyai.com/app/api-keys",
                onGetKey = { openExternalUrl("https://www.assemblyai.com/app/api-keys") }
            ) {
                ApiKeyTextField(
                    label = "AssemblyAI API Key",
                    value = draft.assemblyKey,
                    onValueChange = { draft = draft.copy(assemblyKey = it) },
                    tag = "assembly_key_input"
                )
            }

            // 6. Gemini Free Plan API Key
            ApiProviderCard(
                title = "Gemini API Key (Free Plan)",
                subtitle = "Optional Gemini 2.0 Flash Free Plan for translation & hashtags",
                icon = Icons.Rounded.Translate,
                isConfigured = draft.geminiApiKey.isNotBlank(),
                getKeyUrl = "https://aistudio.google.com/apikey",
                onGetKey = { openExternalUrl("https://aistudio.google.com/apikey") }
            ) {
                ApiKeyTextField(
                    label = "Gemini API Key (Free Plan)",
                    value = draft.geminiApiKey,
                    onValueChange = { draft = draft.copy(geminiApiKey = it) },
                    tag = "gemini_key_input"
                )
            }

            // 7. STT & LLM Engines
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Transcription Engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SttEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = draft.sttEngine == engine,
                                onClick = { draft = draft.copy(sttEngine = engine) },
                                label = { Text(engine.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                )
                            )
                        }
                    }

                    Text(
                        text = "Translation & Hashtag Engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LlmEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = draft.llmEngine == engine,
                                onClick = { draft = draft.copy(llmEngine = engine) },
                                label = { Text(engine.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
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
    getKeyUrl: String,
    onGetKey: () -> Unit,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isConfigured) EmeraldSuccess.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        )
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
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(title, style = MaterialTheme.typography.titleMedium)
                            if (isConfigured) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = "Configured",
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onGetKey,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.7f)),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text(
                        text = "Get Key",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberGold
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open $getKeyUrl",
                        tint = AmberGold,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            content()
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
