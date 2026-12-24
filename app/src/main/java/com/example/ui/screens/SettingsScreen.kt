package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.APP_BRAND_NAME
import com.example.model.APP_VERSION_LABEL
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.model.LlmEngine
import com.example.model.NaraVoicePreset
import com.example.model.ProviderDiagnosticState
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.ui.components.CinemaChip
import com.example.ui.components.CinemaDangerButton
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaIconWell
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.components.cinemaSliderColors
import com.example.ui.components.cinemaSwitchColors
import com.example.ui.components.cinemaTextFieldColors
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import java.util.Locale

enum class SettingsTab(val tag: String) {
    USER("settings_tab_user"),
    API_KEY("settings_tab_api_key")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentSettings: ApiSettings,
    diagnosticState: ProviderDiagnosticState = ProviderDiagnosticState(),
    onSaveSettings: (ApiSettings) -> Unit,
    onTestConnections: (ApiSettings) -> Unit = {},
    onSaveSingleKey: (ApiKeyField, String) -> Unit = { _, _ -> },
    onDeleteApiKey: (ApiKeyField) -> Unit = {},
    onTestSingleProvider: (ApiKeyField, String) -> Unit = { _, _ -> },
    onSaveWorkerUrl: (String) -> Unit = {},
    onTestWorkerUrl: (String) -> Unit = {},
    onLanguageChange: (AppLanguage) -> Unit = {},
    onBack: (() -> Unit)? = null,
    userId: String? = null,
    userDisplayName: String? = null,
    userEmail: String? = null,
    userPhotoUrl: String? = null,
    isSavingProfile: Boolean = false,
    profileStatusMessage: String? = null,
    onSaveProfileName: ((String) -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    initialTab: SettingsTab = SettingsTab.USER
) {
    var draft by remember(currentSettings) { mutableStateOf(currentSettings) }
    var showVaultInputs by remember { mutableStateOf(false) }
    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var nameDraft by remember(userDisplayName) { mutableStateOf(userDisplayName.orEmpty()) }
    var copiedUserId by remember { mutableStateOf(false) }
    val strings = AppStrings.of(currentSettings.appLanguage)
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(currentSettings) {
        draft = currentSettings
    }

    LaunchedEffect(userDisplayName) {
        if (!userDisplayName.isNullOrBlank()) {
            nameDraft = userDisplayName
        }
    }

    val missingProviders = remember(draft.assemblyKey, draft.groqKey1, draft.groqKey2, draft.geminiKey) {
        draft.missingRequiredProviders()
    }

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(DeepNavyElevated)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = TextWhite,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                CinemaGlowDivider()
            }
        },
        bottomBar = {
            if (selectedTab == SettingsTab.API_KEY) {
                Column(modifier = Modifier.background(DeepNavyElevated)) {
                    CinemaGlowDivider()
                    CinemaPrimaryButton(
                        text = strings.saveSettings,
                        icon = Icons.Rounded.Save,
                        onClick = { onSaveSettings(draft) },
                        height = 52.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        testTag = "save_settings_button"
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface.copy(alpha = 0.55f), DeepNavy)))
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top 2-card switcher: User | API Key
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SettingsTabCard(
                    title = if (strings.isEnglish) "User" else "User အကောင့်",
                    subtitle = if (strings.isEnglish) "Profile & ID" else "Profile / ID",
                    icon = Icons.Rounded.Person,
                    selected = selectedTab == SettingsTab.USER,
                    tag = SettingsTab.USER.tag,
                    onClick = { selectedTab = SettingsTab.USER },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
                SettingsTabCard(
                    title = "API Key",
                    subtitle = if (strings.isEnglish) "Keys & Output" else "Key / Video",
                    icon = Icons.Rounded.Key,
                    selected = selectedTab == SettingsTab.API_KEY,
                    tag = SettingsTab.API_KEY.tag,
                    onClick = { selectedTab = SettingsTab.API_KEY },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }

            if (selectedTab == SettingsTab.USER) {
                // User Profile Hero Card
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueCard,
                    contentPadding = PaddingValues(16.dp),
                    verticalSpacing = 12.dp,
                    modifier = Modifier.testTag("settings_account_card")
                ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!userPhotoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = userPhotoUrl,
                                    contentDescription = "Google Account",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                CinemaIconWell(
                                    icon = Icons.Rounded.AccountCircle,
                                    tint = NeonCyan,
                                    size = 60.dp,
                                    iconSize = 38.dp,
                                    circular = true
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Google User",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextWhite,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = userEmail?.takeIf { it.isNotBlank() } ?: "-",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SoftBlueText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Surface(
                                    color = EmeraldSuccess.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(0.6.dp, EmeraldSuccess.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = if (strings.isEnglish) "Google Connected" else "Google အကောင့်ချိတ်ဆက်ပြီး",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldSuccess,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        CinemaGlowDivider()

                        // User ID row with Copy button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "User ID",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SoftBlueText
                                )
                                Text(
                                    text = userId?.takeIf { it.isNotBlank() } ?: "-",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TextWhite,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("settings_user_id_text")
                                )
                            }
                            if (!userId.isNullOrBlank()) {
                                CinemaSecondaryButton(
                                    text = if (copiedUserId) {
                                        if (strings.isEnglish) "Copied" else "ကူးပြီး"
                                    } else {
                                        if (strings.isEnglish) "Copy" else "ကူးယူ"
                                    },
                                    icon = if (copiedUserId) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                    accentColor = if (copiedUserId) EmeraldSuccess else NeonCyan,
                                    horizontalPadding = 12.dp,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(userId))
                                        copiedUserId = true
                                    },
                                    testTag = "copy_user_id_button"
                                )
                            }
                        }

                        // Gmail row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Email / Gmail",
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText
                            )
                            Text(
                                text = userEmail?.takeIf { it.isNotBlank() } ?: "-",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                }

                // Edit Profile Card
                if (onSaveProfileName != null) {
                    CinemaSectionCard(
                        borderColor = OutlineCyanGlow,
                        containerColor = DarkBlueSurface,
                        contentPadding = PaddingValues(14.dp),
                        verticalSpacing = 10.dp
                    ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CinemaIconWell(icon = Icons.Rounded.Edit, tint = NeonCyan, size = 32.dp, iconSize = 16.dp)
                                Text(
                                    text = if (strings.isEnglish) "Edit Profile" else "Profile ပြင်ဆင်ရန်",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextWhite,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedTextField(
                                value = nameDraft,
                                onValueChange = { if (it.length <= 100) nameDraft = it },
                                label = {
                                    Text(if (strings.isEnglish) "Display Name" else "အသုံးပြုသူ အမည်")
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input"),
                                colors = cinemaTextFieldColors()
                            )

                            if (!profileStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = profileStatusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess
                                )
                            }

                            CinemaPrimaryButton(
                                text = if (strings.isEnglish) "Save Profile" else "Profile သိမ်းမည်",
                                icon = Icons.Rounded.Save,
                                onClick = { onSaveProfileName(nameDraft) },
                                enabled = nameDraft.trim().isNotEmpty(),
                                loading = isSavingProfile,
                                height = 48.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "save_profile_name_button"
                            )
                    }
                }

                // Language quick toggle inside User tab
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalSpacing = 0.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.languageLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppLanguage.entries.forEach { lang ->
                                CinemaChip(
                                    label = lang.label,
                                    selected = currentSettings.appLanguage == lang,
                                    onClick = {
                                        draft = draft.copy(appLanguage = lang)
                                        onLanguageChange(lang)
                                    },
                                    testTag = "user_app_language_${lang.name}"
                                )
                            }
                        }
                    }
                }

                // Brand Identity Card
                CinemaSectionCard(
                    borderColor = OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalSpacing = 0.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black,
                            border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.65f)),
                            modifier = Modifier.size(54.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.nt_recap_brand_logo),
                                contentDescription = APP_BRAND_NAME,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .testTag("settings_brand_logo")
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "NauntToe AI Recap",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Recap • Create • Share",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                        Surface(
                            color = ElectricBlueContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(0.8.dp, NeonCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = APP_VERSION_LABEL,
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (onSignOut != null) {
                    CinemaDangerButton(
                        text = if (strings.isEnglish) "Sign Out" else "အကောင့်မှ ထွက်မည် (Sign Out)",
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        onClick = onSignOut,
                        height = 50.dp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "sign_out_button"
                    )
                }
            } else {

            // 0. App Language Selector (Myanmar / English)
            CinemaSectionCard(
                borderColor = OutlineCyanGlow,
                containerColor = DarkBlueSurface,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalSpacing = 0.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.languageLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            CinemaChip(
                                label = lang.label,
                                selected = currentSettings.appLanguage == lang,
                                onClick = {
                                    draft = draft.copy(appLanguage = lang)
                                    onLanguageChange(lang)
                                },
                                testTag = "app_language_${lang.name}"
                            )
                        }
                    }
                }
            }

            // 1. Real Voices (No Male/Female picker)
            CinemaSectionCard(
                borderColor = OutlineCyanGlow,
                containerColor = DarkBlueSurface,
                contentPadding = PaddingValues(14.dp),
                verticalSpacing = 10.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CinemaIconWell(icon = Icons.Rounded.RecordVoiceOver, tint = NeonCyan, size = 32.dp, iconSize = 16.dp)
                    Text(
                        text = "မြန်မာအသံ ရွေးချယ်ရန်",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    NaraVoicePreset.entries.forEach { preset ->
                        CinemaChip(
                            label = preset.displayName,
                            selected = draft.naraVoicePreset == preset,
                            onClick = {
                                draft = draft.copy(
                                    naraVoicePreset = preset,
                                    voiceGender = preset.gender
                                )
                            },
                            testTag = "nara_voice_${preset.voiceId}"
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("အမြန်နှုန်း", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            Text(
                                text = String.format(Locale.US, "%.2fx", draft.speakingSpeed.coerceIn(0.80f, 1.25f)),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.speakingSpeed.coerceIn(0.80f, 1.25f),
                            onValueChange = { spd -> draft = draft.copy(speakingSpeed = spd) },
                            valueRange = 0.80f..1.25f,
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("speaking_speed_slider"),
                            colors = cinemaSliderColors()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("အသံအကျယ်", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            Text(
                                text = "${(draft.voiceVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.voiceVolume.coerceIn(0f, 1f),
                            onValueChange = { vol -> draft = draft.copy(voiceVolume = vol) },
                            valueRange = 0f..1f,
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("voice_volume_slider"),
                            colors = cinemaSliderColors()
                        )
                    }
                }

            }

            // 2. Compact Subtitle Defaults
            CinemaSectionCard(
                borderColor = OutlineCyanGlow,
                containerColor = DarkBlueSurface,
                contentPadding = PaddingValues(14.dp),
                verticalSpacing = 10.dp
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
                        CinemaIconWell(icon = Icons.Rounded.Subtitles, tint = NeonCyan, size = 32.dp, iconSize = 16.dp)
                        Text(
                            text = "Subtitle ပုံသေ",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Switch(
                        checked = draft.subtitleEnabled,
                        onCheckedChange = { draft = draft.copy(subtitleEnabled = it) },
                        colors = cinemaSwitchColors(),
                        modifier = Modifier.testTag("subtitle_enabled_switch")
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    SubtitleFontFamily.entries.forEach { fontFamily ->
                        CinemaChip(
                            label = fontFamily.label,
                            selected = draft.subtitleFont == fontFamily,
                            onClick = { draft = draft.copy(subtitleFont = fontFamily) },
                            testTag = "subtitle_font_${fontFamily.name}"
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("အရွယ်", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            Text(
                                text = "${draft.subtitleSizeSp.toInt()}sp",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.subtitleSizeSp.coerceIn(14f, 36f),
                            onValueChange = { sz -> draft = draft.copy(subtitleSizeSp = sz) },
                            valueRange = 14f..36f,
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("settings_subtitle_size_slider"),
                            colors = cinemaSliderColors()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("အမြင့်နေရာ", style = MaterialTheme.typography.labelSmall, color = SoftBlueText)
                            Text(
                                text = "${(draft.subtitleVerticalPosition * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = draft.subtitleVerticalPosition.coerceIn(0.08f, 0.92f),
                            onValueChange = { pos -> draft = draft.copy(subtitleVerticalPosition = pos) },
                            valueRange = 0.08f..0.92f,
                            modifier = Modifier
                                .height(26.dp)
                                .testTag("settings_subtitle_vertical_slider"),
                            colors = cinemaSliderColors()
                        )
                    }
                }
            }

            // 3. Compact Video Output Defaults
            CinemaSectionCard(
                borderColor = OutlineCyanGlow,
                containerColor = DarkBlueSurface,
                contentPadding = PaddingValues(14.dp),
                verticalSpacing = 8.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CinemaIconWell(icon = Icons.Rounded.AspectRatio, tint = NeonCyan, size = 32.dp, iconSize = 16.dp)
                    Text(
                        text = "Video Output ပုံသေ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoAspectRatioOption.entries.forEach { ratio ->
                        CinemaChip(
                            label = ratio.label,
                            selected = draft.videoAspectRatio == ratio,
                            onClick = { draft = draft.copy(videoAspectRatio = ratio) },
                            testTag = "aspect_ratio_${ratio.name}"
                        )
                    }
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VideoQualityOption.entries.forEach { q ->
                        CinemaChip(
                            label = q.label,
                            selected = draft.videoQuality == q,
                            onClick = { draft = draft.copy(videoQuality = q) },
                            testTag = "video_quality_${q.name}"
                        )
                    }
                }
            }

            // 4. Simplified API Key Vault (Compact Inline Rows)
            CinemaSectionCard(
                borderColor = OutlineCyanGlow,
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        CinemaIconWell(icon = Icons.Rounded.Lock, tint = NeonCyan, size = 32.dp, iconSize = 16.dp)
                        Text(
                            text = strings.apiVaultTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    CinemaSecondaryButton(
                        text = strings.testConnections,
                        icon = Icons.Rounded.NetworkCheck,
                        onClick = { onTestConnections(draft) },
                        loading = diagnosticState.isTesting,
                        accentColor = NeonCyan,
                        horizontalPadding = 10.dp,
                        testTag = "test_connections_button"
                    )
                }

                    if (missingProviders.isNotEmpty()) {
                        Surface(
                            color = AmberWarning.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("missing_providers_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = AmberWarning, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "လိုအပ်နေသည်: ${missingProviders.joinToString(", ")}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextWhite
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = EmeraldSuccess.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("providers_ready_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldSuccess, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "လိုအပ်သော Key များ အသင့်ဖြစ်ပါပြီ",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    }

                    // Compact 4-line status summary
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ProviderStatusRow(
                            name = "AssemblyAI (STT Primary)",
                            status = diagnosticState.assemblyConnected?.let { diagnosticState.assemblyStatus }
                                ?: when {
                                    draft.assemblyKey.isNotBlank() -> "Ready"
                                    draft.activeGroqKey().isNotBlank() || draft.geminiKey.isNotBlank() -> "Optional Backup"
                                    else -> "Optional"
                                },
                            connected = diagnosticState.assemblyConnected ?: when {
                                draft.assemblyKey.isNotBlank() -> true
                                draft.activeGroqKey().isNotBlank() || draft.geminiKey.isNotBlank() -> null
                                else -> null
                            },
                            tag = "assembly_status"
                        )
                        ProviderStatusRow(
                            name = "Gemini (Primary)",
                            status = diagnosticState.geminiConnected?.let { diagnosticState.geminiStatus }
                                ?: if (draft.geminiKey.isNotBlank()) "Ready" else "Missing",
                            connected = diagnosticState.geminiConnected ?: draft.geminiKey.isNotBlank(),
                            tag = "gemini_status"
                        )
                        ProviderStatusRow(
                            name = "Groq (LLM & STT Backup)",
                            status = diagnosticState.groqConnected?.let { diagnosticState.groqStatus }
                                ?: if (draft.activeGroqKey().isNotBlank()) "Ready" else "Optional",
                            connected = diagnosticState.groqConnected ?: if (draft.activeGroqKey().isNotBlank()) true else null,
                            tag = "groq_status"
                        )
                        ProviderStatusRow(
                            name = "Cloudflare Relay",
                            status = when (diagnosticState.proxyConnected) {
                                true -> "Ready"
                                false -> diagnosticState.proxyStatus
                                null -> if (draft.cloudflareWorkerUrl.isNotBlank()) "Ready" else "Optional"
                            },
                            connected = diagnosticState.proxyConnected ?: if (draft.cloudflareWorkerUrl.isNotBlank()) true else null,
                            tag = "proxy_status"
                        )
                    }

                    CinemaGlowDivider()

                    CinemaSecondaryButton(
                        text = if (showVaultInputs) strings.apiVaultClose else strings.apiVaultOpen,
                        icon = Icons.Rounded.Key,
                        onClick = { showVaultInputs = !showVaultInputs },
                        accentColor = NeonCyan,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "toggle_secure_vault_button"
                    )

                    AnimatedVisibility(visible = showVaultInputs) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LlmEngine.entries.forEach { engine ->
                                    CinemaChip(
                                        label = engine.label,
                                        selected = draft.llmEngine == engine,
                                        onClick = { draft = draft.copy(llmEngine = engine) },
                                        testTag = "llm_engine_${engine.name}"
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = DarkBlueSurface,
                                border = BorderStroke(1.dp, OutlineCyanSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Cloudflare Worker URL",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextWhite,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "ချိတ်ဆက်မှု ပိုမိုတည်ငြိမ်စေရန် အသုံးပြုသည် (Optional)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftBlueText
                                    )
                                    OutlinedTextField(
                                        value = draft.cloudflareWorkerUrl,
                                        onValueChange = { draft = draft.copy(cloudflareWorkerUrl = it) },
                                        placeholder = { Text("https://your-worker.workers.dev") },
                                        singleLine = true,
                                        colors = cinemaTextFieldColors(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("cloudflare_worker_url_input")
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CinemaPrimaryButton(
                                            text = if (currentSettings.cloudflareWorkerUrl.isNotBlank()) "Update" else "Save",
                                            onClick = { onSaveWorkerUrl(draft.cloudflareWorkerUrl) },
                                            enabled = draft.cloudflareWorkerUrl.isNotBlank(),
                                            height = 48.dp,
                                            modifier = Modifier.weight(1f),
                                            testTag = "save_worker_url_button"
                                        )
                                        CinemaSecondaryButton(
                                            text = "Test",
                                            onClick = { onTestWorkerUrl(draft.cloudflareWorkerUrl) },
                                            enabled = draft.cloudflareWorkerUrl.isNotBlank(),
                                            accentColor = NeonCyan,
                                            horizontalPadding = 10.dp,
                                            modifier = Modifier.weight(0.8f),
                                            testTag = "test_worker_url_button"
                                        )
                                        CinemaIconButton(
                                            icon = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Worker URL ဖျက်မည်",
                                            onClick = {
                                                draft = draft.copy(cloudflareWorkerUrl = "")
                                                onSaveWorkerUrl("")
                                            },
                                            enabled = currentSettings.cloudflareWorkerUrl.isNotBlank() || draft.cloudflareWorkerUrl.isNotBlank(),
                                            tint = ErrorCrimson,
                                            containerColor = ErrorCrimson.copy(alpha = 0.12f),
                                            borderColor = ErrorCrimson.copy(alpha = 0.45f),
                                            size = 42.dp,
                                            testTag = "delete_worker_url_button"
                                        )
                                    }
                                }
                            }

                            CompactApiKeyRow(
                                title = "Gemini Key",
                                value = draft.geminiKey,
                                isSaved = currentSettings.geminiKey.isNotBlank(),
                                diagnosticConnected = diagnosticState.geminiConnected,
                                getKeyUrl = "https://aistudio.google.com/apikey",
                                getKeyTag = "get_gemini_key_link",
                                inputTag = "gemini_key_input",
                                visibilityTag = "toggle_visibility_gemini_key",
                                saveTag = "save_gemini_key_button",
                                testTagName = "test_gemini_key_button",
                                deleteTag = "delete_gemini_key_button",
                                onValueChange = { draft = draft.copy(geminiKey = it) },
                                onSave = { onSaveSingleKey(ApiKeyField.GEMINI, draft.geminiKey) },
                                onTest = { onTestSingleProvider(ApiKeyField.GEMINI, draft.geminiKey) },
                                onDelete = {
                                    draft = draft.copy(geminiKey = "")
                                    onDeleteApiKey(ApiKeyField.GEMINI)
                                }
                            )

                            CompactApiKeyRow(
                                title = "AssemblyAI Key",
                                value = draft.assemblyKey,
                                isSaved = currentSettings.assemblyKey.isNotBlank(),
                                diagnosticConnected = diagnosticState.assemblyConnected,
                                getKeyUrl = "https://www.assemblyai.com/app/account",
                                getKeyTag = "get_assembly_key_link",
                                inputTag = "assembly_key_input",
                                visibilityTag = "toggle_visibility_assembly_key",
                                saveTag = "save_assembly_key_button",
                                testTagName = "test_assembly_key_button",
                                deleteTag = "delete_assembly_key_button",
                                onValueChange = { draft = draft.copy(assemblyKey = it) },
                                onSave = { onSaveSingleKey(ApiKeyField.ASSEMBLY_AI, draft.assemblyKey) },
                                onTest = { onTestSingleProvider(ApiKeyField.ASSEMBLY_AI, draft.assemblyKey) },
                                onDelete = {
                                    draft = draft.copy(assemblyKey = "")
                                    onDeleteApiKey(ApiKeyField.ASSEMBLY_AI)
                                }
                            )

                            CompactApiKeyRow(
                                title = "Groq Key",
                                value = draft.groqKey1,
                                isSaved = currentSettings.groqKey1.isNotBlank(),
                                diagnosticConnected = diagnosticState.groqConnected,
                                getKeyUrl = "https://console.groq.com/keys",
                                getKeyTag = "get_groq_key_1_link",
                                inputTag = "groq_key_1_input",
                                visibilityTag = "toggle_visibility_groq_key_1",
                                saveTag = "save_groq_key_1_button",
                                testTagName = "test_groq_key_1_button",
                                deleteTag = "delete_groq_key_1_button",
                                onValueChange = { draft = draft.copy(groqKey1 = it) },
                                onSave = { onSaveSingleKey(ApiKeyField.GROQ_PRIMARY, draft.groqKey1) },
                                onTest = { onTestSingleProvider(ApiKeyField.GROQ_PRIMARY, draft.groqKey1) },
                                onDelete = {
                                    draft = draft.copy(groqKey1 = "")
                                    onDeleteApiKey(ApiKeyField.GROQ_PRIMARY)
                                }
                            )

                            CompactApiKeyRow(
                                title = "Groq Key #2 (Optional)",
                                value = draft.groqKey2,
                                isSaved = currentSettings.groqKey2.isNotBlank(),
                                diagnosticConnected = null,
                                getKeyUrl = "https://console.groq.com/keys",
                                getKeyTag = "get_groq_key_2_link",
                                inputTag = "groq_key_2_input",
                                visibilityTag = "toggle_visibility_groq_key_2",
                                saveTag = "save_groq_key_2_button",
                                testTagName = "test_groq_key_2_button",
                                deleteTag = "delete_groq_key_2_button",
                                onValueChange = { draft = draft.copy(groqKey2 = it) },
                                onSave = { onSaveSingleKey(ApiKeyField.GROQ_BACKUP, draft.groqKey2) },
                                onTest = { onTestSingleProvider(ApiKeyField.GROQ_BACKUP, draft.groqKey2) },
                                onDelete = {
                                    draft = draft.copy(groqKey2 = "")
                                    onDeleteApiKey(ApiKeyField.GROQ_BACKUP)
                                }
                            )

                            CompactApiKeyRow(
                                title = "Voice Token (Optional)",
                                value = draft.huggingFaceToken,
                                isSaved = currentSettings.huggingFaceToken.isNotBlank(),
                                diagnosticConnected = diagnosticState.naraConnected,
                                getKeyUrl = "https://huggingface.co/settings/tokens",
                                getKeyTag = "get_hf_token_link",
                                inputTag = "hf_token_input",
                                visibilityTag = "toggle_visibility_hf_token",
                                saveTag = "save_hf_token_button",
                                testTagName = "test_hf_token_button",
                                deleteTag = "delete_hf_token_button",
                                allowTestWhenEmpty = true,
                                onValueChange = { draft = draft.copy(huggingFaceToken = it) },
                                onSave = { onSaveSingleKey(ApiKeyField.HUGGING_FACE, draft.huggingFaceToken) },
                                onTest = { onTestSingleProvider(ApiKeyField.HUGGING_FACE, draft.huggingFaceToken) },
                                onDelete = {
                                    draft = draft.copy(huggingFaceToken = "")
                                    onDeleteApiKey(ApiKeyField.HUGGING_FACE)
                                }
                            )
                        }
                    }
            }

            // 5. Compact Transparency Note
            CinemaSectionCard(
                borderColor = OutlineCyanSubtle,
                containerColor = DarkBlueSurface,
                contentPadding = PaddingValues(12.dp),
                verticalSpacing = 0.dp,
                modifier = Modifier.testTag("api_usage_transparency_card")
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                    Text(
                        text = strings.keyPrivacyNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                }
            }

            }

            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun SettingsTabCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) ElectricBlue else Color.White,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) ElectricBlue else OutlineCyanGlow
        ),
        modifier = modifier
            .heightIn(min = 72.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CinemaIconWell(
                icon = icon,
                tint = if (selected) Color.White else SoftBlueText,
                size = 36.dp,
                iconSize = 19.dp
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) Color.White else TextWhite,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) Color.White.copy(alpha = 0.85f) else SoftBlueText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CompactApiKeyRow(
    title: String,
    value: String,
    isSaved: Boolean,
    diagnosticConnected: Boolean?,
    getKeyUrl: String,
    getKeyTag: String,
    inputTag: String,
    visibilityTag: String,
    saveTag: String,
    testTagName: String,
    deleteTag: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
    allowTestWhenEmpty: Boolean = false
) {
    var keyVisible by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current
    val statusColor = when {
        diagnosticConnected == false -> ErrorCrimson
        diagnosticConnected == true || isSaved -> EmeraldSuccess
        else -> AmberWarning
    }

    Surface(
        color = DarkBlueCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, OutlineCyanSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (getKeyUrl.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { runCatching { uriHandler.openUri(getKeyUrl) } }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag(getKeyTag),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Get Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text("API Key ထည့်ပါ", style = MaterialTheme.typography.labelSmall, color = SoftBlueText) },
                singleLine = true,
                visualTransformation = if (keyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    CinemaIconButton(
                        icon = if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (keyVisible) "ဖုံးကွယ်ရန်" else "ကြည့်ရန်",
                        onClick = { keyVisible = !keyVisible },
                        containerColor = DarkBlueHighest.copy(alpha = 0.55f),
                        borderColor = OutlineCyanSubtle,
                        size = 34.dp,
                        testTag = visibilityTag
                    )
                },
                colors = cinemaTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTag)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CinemaPrimaryButton(
                    text = if (isSaved) "Update" else "Save",
                    onClick = onSave,
                    enabled = value.isNotBlank(),
                    height = 48.dp,
                    modifier = Modifier.weight(1f),
                    testTag = saveTag
                )

                CinemaSecondaryButton(
                    text = "Test",
                    onClick = onTest,
                    enabled = allowTestWhenEmpty || value.isNotBlank(),
                    accentColor = NeonCyan,
                    horizontalPadding = 10.dp,
                    modifier = Modifier.weight(0.8f),
                    testTag = testTagName
                )

                CinemaIconButton(
                    icon = Icons.Rounded.DeleteOutline,
                    contentDescription = "ဖျက်မည်",
                    onClick = onDelete,
                    enabled = isSaved || value.isNotBlank(),
                    tint = ErrorCrimson,
                    containerColor = ErrorCrimson.copy(alpha = 0.12f),
                    borderColor = ErrorCrimson.copy(alpha = 0.45f),
                    size = 42.dp,
                    testTag = deleteTag
                )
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
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (connected == false) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.labelSmall,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            color = iconColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
