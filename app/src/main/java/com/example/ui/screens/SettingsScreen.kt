package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.ApiSettings
import com.example.model.LlmEngine
import com.example.model.SttEngine
import com.example.model.VoiceEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyanSecondary
import com.example.ui.theme.EmeraldSuccess

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentSettings: ApiSettings,
    onSaveAndChange: (ApiSettings) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }

    LaunchedEffect(currentSettings) {
        draft = currentSettings
    }

    fun openExternalUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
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
                            text = "External Keys (2 / 1 / 2) • No Built-in AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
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
            // 1. Groq API Keys (2 slots)
            ApiProviderCard(
                title = "Groq API Keys (2 Keys)",
                subtitle = "Whisper STT & Llama 3.3 Burmese Translation",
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

            // 2. AssemblyAI API Key (1 slot)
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

            // 3. ElevenLabs API Keys (2 slots)
            ApiProviderCard(
                title = "ElevenLabs Keys (2 Keys)",
                subtitle = "Voiceover: Mature Female (Age 25) single voice profile",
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
                    label = "ElevenLabs Key #2 (Backup)",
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

            // 4. Gemini Free Plan API Key
            ApiProviderCard(
                title = "Gemini API Key (Free Plan)",
                subtitle = "Optional Gemini 2.0 Flash Free Plan for Burmese translation & hashtags",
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

            // 5. Edge TTS Universal & Default Engine Routing
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                                    text = "Edge TTS Universal (Myanmar)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "NilarNeural mature Burmese female voice",
                                    style = MaterialTheme.typography.bodyMedium,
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

                    Text(
                        text = "Voiceover Engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VoiceEngine.entries.forEach { engine ->
                            FilterChip(
                                selected = draft.voiceEngine == engine,
                                onClick = { draft = draft.copy(voiceEngine = engine) },
                                label = { Text(engine.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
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
