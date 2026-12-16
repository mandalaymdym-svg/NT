package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.AuthenticatedUserUi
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
    currentUser: AuthenticatedUserUi? = null,
    diagnosticState: ProviderDiagnosticState = ProviderDiagnosticState(),
    onSaveSettings: (ApiSettings) -> Unit,
    onTestConnections: (ApiSettings) -> Unit = {},
    onSaveSingleKey: (ApiKeyField, String) -> Unit = { _, _ -> },
    onDeleteApiKey: (ApiKeyField) -> Unit = {},
    onTestSingleProvider: (ApiKeyField, String) -> Unit = { _, _ -> },
    onSignOutClick: () -> Unit = {}
) {
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }
    var showVaultInputs by remember { mutableStateOf(false) }

    LaunchedEffect(currentSettings) {
        draft = currentSettings
    }

    val missingProviders = remember(draft.assemblyKey, draft.groqKey1, draft.groqKey2) {
        draft.missingRequiredProviders()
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
                        text = "မြန်မာ Voiceover, Subtitle, Video Output နှင့် ကိုယ်ပိုင် API Key ပြင်ဆင်ချက်များ",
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
            if (currentUser != null) {
                UserAccountProfileCard(
                    user = currentUser,
                    onSignOutClick = onSignOutClick
                )
            }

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

            // 4. Personal API Key Management & Per-Device Encrypted Vault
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
                                text = "ကိုယ်ပိုင် API Key များနှင့် Secure Vault",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "အသုံးပြုသူတစ်ဦးချင်းစီ၏ Key များကို မိမိဖုန်း AndroidKeyStore (AES-256-GCM) ဖြင့်သာ သီးသန့်သိမ်းဆည်းပါသည်",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText
                            )
                        }
                    }

                    // Missing Provider Indicator vs Ready Banner
                    if (missingProviders.isNotEmpty()) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("missing_providers_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = AmberWarning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "လိုအပ်နေသော Provider များ: ${missingProviders.joinToString(", ")} • အောက်ပါ Secure Vault တွင် မိမိ၏ ကိုယ်ပိုင် API Key ထည့်သွင်းပြီးမှ စတင်နိုင်ပါမည်။",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("providers_ready_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = EmeraldSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "လိုအပ်သော Provider များ (AssemblyAI နှင့် Groq) ကိုယ်ပိုင် Key ထည့်သွင်းပြီးပါပြီ။",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    }

                    ProviderStatusRow(
                        name = "AssemblyAI (STT)",
                        status = when {
                            diagnosticState.assemblyConnected != null -> diagnosticState.assemblyStatus
                            draft.assemblyKey.isNotBlank() -> "Configured (သိမ်းဆည်းပြီး)"
                            else -> "Not Configured (Key မထည့်ရသေးပါ)"
                        },
                        connected = diagnosticState.assemblyConnected ?: draft.assemblyKey.isNotBlank(),
                        tag = "assembly_status"
                    )
                    ProviderStatusRow(
                        name = "Groq (မြန်မာ ဘာသာပြန်)",
                        status = when {
                            diagnosticState.groqConnected != null -> diagnosticState.groqStatus
                            draft.activeGroqKey().isNotBlank() -> "Configured (သိမ်းဆည်းပြီး)"
                            else -> "Not Configured (Key မထည့်ရသေးပါ)"
                        },
                        connected = diagnosticState.groqConnected ?: draft.activeGroqKey().isNotBlank(),
                        tag = "groq_status"
                    )
                    ProviderStatusRow(
                        name = "Nara Mini v1 (မြန်မာ TTS)",
                        status = if (draft.huggingFaceToken.isNotBlank()) {
                            "Key မလိုပါ (HF Token ထည့်ထားသည်) • ${diagnosticState.naraStatus}"
                        } else {
                            diagnosticState.naraStatus
                        },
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
                            Text("ချိတ်ဆက်မှု အားလုံး စစ်ဆေးမည်", color = NeonCyan, fontWeight = FontWeight.Bold)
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
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (showVaultInputs) "API Key စီမံခန့်ခွဲမှု ပိတ်မည်" else "ကိုယ်ပိုင် API Key များ ထည့်သွင်း / ပြင်ဆင်မည်",
                            color = SoftBlueText,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    AnimatedVisibility(visible = showVaultInputs) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PersonalApiKeyManagerCard(
                                title = "AssemblyAI API Key (Required)",
                                helperNote = "အသံမှ စကားပြော စာသားနှင့် Speaker ခွဲခြားရန် လိုအပ်ပါသည်",
                                label = "AssemblyAI Personal Key",
                                value = draft.assemblyKey,
                                isSavedOnDevice = currentSettings.assemblyKey.isNotBlank(),
                                diagnosticConnected = diagnosticState.assemblyConnected,
                                diagnosticMessage = diagnosticState.assemblyStatus,
                                onValueChange = { draft = draft.copy(assemblyKey = it) },
                                onSaveOrUpdate = { onSaveSingleKey(ApiKeyField.ASSEMBLY_AI, draft.assemblyKey) },
                                onDelete = {
                                    draft = draft.copy(assemblyKey = "")
                                    onDeleteApiKey(ApiKeyField.ASSEMBLY_AI)
                                },
                                onTest = { onTestSingleProvider(ApiKeyField.ASSEMBLY_AI, draft.assemblyKey) },
                                inputTag = "assembly_key_input",
                                visibilityTag = "toggle_visibility_assembly_key",
                                saveTag = "save_assembly_key_button",
                                deleteTag = "delete_assembly_key_button",
                                testTagName = "test_assembly_key_button"
                            )

                            PersonalApiKeyManagerCard(
                                title = "Groq Primary API Key (Required)",
                                helperNote = "သဘာဝကျသော မြန်မာ Unicode ဘာသာပြန်ရန် လိုအပ်ပါသည်",
                                label = "Groq Primary Key",
                                value = draft.groqKey1,
                                isSavedOnDevice = currentSettings.groqKey1.isNotBlank(),
                                diagnosticConnected = diagnosticState.groqConnected,
                                diagnosticMessage = diagnosticState.groqStatus,
                                onValueChange = { draft = draft.copy(groqKey1 = it) },
                                onSaveOrUpdate = { onSaveSingleKey(ApiKeyField.GROQ_PRIMARY, draft.groqKey1) },
                                onDelete = {
                                    draft = draft.copy(groqKey1 = "")
                                    onDeleteApiKey(ApiKeyField.GROQ_PRIMARY)
                                },
                                onTest = { onTestSingleProvider(ApiKeyField.GROQ_PRIMARY, draft.groqKey1) },
                                inputTag = "groq_key_1_input",
                                visibilityTag = "toggle_visibility_groq_key_1",
                                saveTag = "save_groq_key_1_button",
                                deleteTag = "delete_groq_key_1_button",
                                testTagName = "test_groq_key_1_button"
                            )

                            PersonalApiKeyManagerCard(
                                title = "Groq Backup API Key (Optional)",
                                helperNote = "Primary Key Rate Limit ပြည့်ပါက အလိုအလျောက် ပြောင်းသုံးနိုင်ရန်",
                                label = "Groq Backup Key (Optional)",
                                value = draft.groqKey2,
                                isSavedOnDevice = currentSettings.groqKey2.isNotBlank(),
                                diagnosticConnected = null,
                                diagnosticMessage = if (currentSettings.groqKey2.isNotBlank()) "Backup Key သိမ်းဆည်းပြီး" else "Optional",
                                onValueChange = { draft = draft.copy(groqKey2 = it) },
                                onSaveOrUpdate = { onSaveSingleKey(ApiKeyField.GROQ_BACKUP, draft.groqKey2) },
                                onDelete = {
                                    draft = draft.copy(groqKey2 = "")
                                    onDeleteApiKey(ApiKeyField.GROQ_BACKUP)
                                },
                                onTest = { onTestSingleProvider(ApiKeyField.GROQ_BACKUP, draft.groqKey2) },
                                inputTag = "groq_key_2_input",
                                visibilityTag = "toggle_visibility_groq_key_2",
                                saveTag = "save_groq_key_2_button",
                                deleteTag = "delete_groq_key_2_button",
                                testTagName = "test_groq_key_2_button"
                            )

                            PersonalApiKeyManagerCard(
                                title = "Hugging Face Token (Optional — Nara Mini v1)",
                                helperNote = "Nara Mini v1 (YeeNyunn/nara-mini-v1) သည် Public Space ဖြင့် API Key မလိုဘဲ အလုပ်လုပ်ပါသည်။ Private/Rate-limit ရှောင်လိုမှသာ Optional အနေဖြင့် ထည့်ပါ။",
                                label = "Hugging Face Token (Optional)",
                                value = draft.huggingFaceToken,
                                isSavedOnDevice = currentSettings.huggingFaceToken.isNotBlank(),
                                diagnosticConnected = diagnosticState.naraConnected,
                                diagnosticMessage = diagnosticState.naraStatus,
                                onValueChange = { draft = draft.copy(huggingFaceToken = it) },
                                onSaveOrUpdate = { onSaveSingleKey(ApiKeyField.HUGGING_FACE, draft.huggingFaceToken) },
                                onDelete = {
                                    draft = draft.copy(huggingFaceToken = "")
                                    onDeleteApiKey(ApiKeyField.HUGGING_FACE)
                                },
                                onTest = { onTestSingleProvider(ApiKeyField.HUGGING_FACE, draft.huggingFaceToken) },
                                inputTag = "hf_token_input",
                                visibilityTag = "toggle_visibility_hf_token",
                                saveTag = "save_hf_token_button",
                                deleteTag = "delete_hf_token_button",
                                testTagName = "test_hf_token_button",
                                allowTestWhenEmpty = true
                            )
                        }
                    }
                }
            }

            // 5. API Usage & Billing Transparency Card
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier.testTag("api_usage_transparency_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = "API အသုံးပြုမှုနှင့် ကုန်ကျစရိတ် ပွင့်လင်းမြင်သာမှု",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "• အသုံးပြုသူတစ်ဦးချင်းစီ၏ API Key များကို မိမိဖုန်းထဲတွင်သာ AndroidKeyStore AES-256-GCM ဖြင့် သိမ်းဆည်းပြီး AI Request တစ်ခုချင်းစီအတွက်သာ တိုက်ရိုက်ပေးပို့ပါသည်။ (Developer Key သို့မဟုတ် Shared Key လုံးဝမပါဝင်ပါ)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftBlueText
                    )
                    Text(
                        text = "• AssemblyAI နှင့် Groq ၏ API Quota နှင့် Billing / ကုန်ကျစရိတ်အားလုံးသည် သက်ဆိုင်ရာ User ၏ ကိုယ်ပိုင် Provider Account နှင့်သာ သက်ဆိုင်ပါသည်။",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftBlueText
                    )
                    Text(
                        text = "• Free Tier ရရှိမှုသည် Provider တစ်ခုချင်းစီ၏ မူဝါဒအပေါ် မူတည်၍ အမြဲတမ်း အခမဲ့ဖြစ်မည်ဟု အာမမခံပါ — Quota ပြည့်ပါက Paid Upgrade သို့ အလိုအလျောက် ပြောင်းလဲခြင်း လုံးဝမရှိဘဲ လုပ်ငန်းစဉ်ကို ရပ်တန့်ဖော်ပြပေးပါမည်။",
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftBlueText
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun PersonalApiKeyManagerCard(
    title: String,
    helperNote: String,
    label: String,
    value: String,
    isSavedOnDevice: Boolean,
    diagnosticConnected: Boolean?,
    diagnosticMessage: String,
    onValueChange: (String) -> Unit,
    onSaveOrUpdate: () -> Unit,
    onDelete: () -> Unit,
    onTest: () -> Unit,
    inputTag: String,
    visibilityTag: String,
    saveTag: String,
    deleteTag: String,
    testTagName: String,
    allowTestWhenEmpty: Boolean = false
) {
    var keyVisible by remember { mutableStateOf(false) }

    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                val badgeColor = when {
                    diagnosticConnected == false -> ErrorCrimson
                    isSavedOnDevice -> EmeraldSuccess
                    else -> AmberWarning
                }
                Text(
                    text = when {
                        diagnosticConnected == true -> "Valid"
                        diagnosticConnected == false -> "Invalid"
                        isSavedOnDevice -> "Configured"
                        else -> "Not Configured"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = badgeColor
                )
            }

            Text(
                text = helperNote,
                style = MaterialTheme.typography.labelSmall,
                color = SoftBlueText
            )

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { keyVisible = !keyVisible },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(visibilityTag)
                    ) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (keyVisible) "API Key ဖုံးကွယ်ရန်" else "API Key ကြည့်ရန်",
                            tint = NeonCyan
                        )
                    }
                },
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
                    .testTag(inputTag),
                shape = RoundedCornerShape(12.dp)
            )

            if (diagnosticMessage.isNotBlank()) {
                Text(
                    text = diagnosticMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = when (diagnosticConnected) {
                        true -> EmeraldSuccess
                        false -> ErrorCrimson
                        null -> SoftBlueText
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSaveOrUpdate,
                    enabled = value.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag(saveTag)
                ) {
                    Text(
                        text = if (isSavedOnDevice) "Update Key" else "Save Key",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onTest,
                    enabled = allowTestWhenEmpty || value.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag(testTagName)
                ) {
                    Text(
                        text = "Test",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                }

                OutlinedButton(
                    onClick = onDelete,
                    enabled = isSavedOnDevice || value.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag(deleteTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "API Key ဖျက်ရန်",
                        tint = ErrorCrimson,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "ဖျက်မည်",
                        style = MaterialTheme.typography.labelMedium,
                        color = ErrorCrimson
                    )
                }
            }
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
private fun UserAccountProfileCard(
    user: AuthenticatedUserUi,
    onSignOutClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("user_profile_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!user.photoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = user.photoUrl,
                        contentDescription = "User Profile Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Surface(
                        color = ElectricBlueContainer,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = "User Profile Avatar",
                            tint = NeonCyan,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = user.email.ifBlank { "Google Account" },
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftBlueText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    color = if (user.emailVerified) EmeraldSuccess.copy(alpha = 0.16f) else AmberWarning.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (user.emailVerified) EmeraldSuccess.copy(alpha = 0.6f) else AmberWarning.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier.testTag("email_verified_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = if (user.emailVerified) EmeraldSuccess else AmberWarning,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (user.emailVerified) "Verified" else "Unverified",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (user.emailVerified) EmeraldSuccess else AmberWarning,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Surface(
                color = DarkBlueCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Firebase UID: ${user.uid}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("profile_uid_text")
                    )
                    Text(
                        text = "Sign-in Method: Google Account (${user.providerId}) • သီးသန့် Data Isolation ဖွင့်ထားသည်",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
            }

            OutlinedButton(
                onClick = onSignOutClick,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.75f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("logout_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Logout,
                    contentDescription = "အကောင့်မှ ထွက်မည်",
                    tint = ErrorCrimson,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "အကောင့်မှ ထွက်မည် (Logout)",
                    style = MaterialTheme.typography.labelLarge,
                    color = ErrorCrimson,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

