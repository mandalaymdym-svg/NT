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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.APP_BRAND_NAME
import com.example.model.APP_VERSION_LABEL
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.LlmEngine
import com.example.model.NaraVoicePreset
import com.example.model.ProviderDiagnosticState
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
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
                        .padding(start = if (onBack != null) 4.dp else 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (onBack != null) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "နောက်သို့",
                                    tint = NeonCyan
                                )
                            }
                        }
                        Text(
                            text = strings.settingsTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextWhite,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Surface(
                        color = ElectricBlueContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = APP_VERSION_LABEL,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = NeonCyan,
                            modifier = Modifier
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                .testTag("settings_version_badge")
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = OutlineCyanSubtle)
            }
        },
        bottomBar = {
            if (selectedTab == SettingsTab.API_KEY) {
                Column(modifier = Modifier.background(DeepNavyElevated)) {
                    HorizontalDivider(thickness = 0.75.dp, color = OutlineCyanSubtle)
                    Button(
                        onClick = { onSaveSettings(draft) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .height(50.dp)
                            .testTag("save_settings_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = strings.saveSettings,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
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
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkBlueCard),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, OutlineCyanGlow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_account_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(ElectricBlue.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AccountCircle,
                                        contentDescription = "Google Account",
                                        tint = NeonCyan,
                                        modifier = Modifier.size(40.dp)
                                    )
                                }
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

                        HorizontalDivider(color = OutlineCyanSubtle)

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
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(userId))
                                        copiedUserId = true
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, OutlineCyanGlow),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("copy_user_id_button")
                                ) {
                                    Icon(
                                        imageVector = if (copiedUserId) Icons.Rounded.CheckCircle else Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy User ID",
                                        tint = if (copiedUserId) EmeraldSuccess else NeonCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (copiedUserId) {
                                            if (strings.isEnglish) "Copied" else "ကူးပြီး"
                                        } else {
                                            if (strings.isEnglish) "Copy" else "ကူးယူ"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (copiedUserId) EmeraldSuccess else NeonCyan
                                    )
                                }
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
                }

                // Edit Profile Card
                if (onSaveProfileName != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, OutlineCyanGlow),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_name_input"),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NeonCyan,
                                    unfocusedBorderColor = OutlineCyanGlow,
                                    focusedTextColor = TextWhite,
                                    unfocusedTextColor = TextWhite,
                                    focusedLabelColor = NeonCyan,
                                    unfocusedLabelColor = SoftBlueText
                                )
                            )

                            if (!profileStatusMessage.isNullOrBlank()) {
                                Text(
                                    text = profileStatusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess
                                )
                            }

                            Button(
                                onClick = { onSaveProfileName(nameDraft) },
                                enabled = !isSavingProfile && nameDraft.trim().isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("save_profile_name_button")
                            ) {
                                if (isSavingProfile) {
                                    CircularProgressIndicator(
                                        color = TextWhite,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                Text(
                                    text = if (strings.isEnglish) "Save Profile" else "Profile သိမ်းမည်",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Language quick toggle inside User tab
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, OutlineCyanGlow)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                FilterChip(
                                    selected = currentSettings.appLanguage == lang,
                                    onClick = {
                                        draft = draft.copy(appLanguage = lang)
                                        onLanguageChange(lang)
                                    },
                                    label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("user_app_language_${lang.name}"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ElectricBlueContainer,
                                        selectedLabelColor = NeonCyan
                                    )
                                )
                            }
                        }
                    }
                }

                // Brand Identity Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, OutlineCyanGlow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ErrorCrimson.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign Out",
                            tint = ErrorCrimson,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (strings.isEnglish) "Sign Out" else "အကောင့်မှ ထွက်မည် (Sign Out)",
                            style = MaterialTheme.typography.titleSmall,
                            color = ErrorCrimson,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {

            // 0. App Language Selector (Myanmar / English)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            FilterChip(
                                selected = currentSettings.appLanguage == lang,
                                onClick = {
                                    draft = draft.copy(appLanguage = lang)
                                    onLanguageChange(lang)
                                },
                                label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("app_language_${lang.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }
                }
            }

            // 1. Nara Mini v1 Real Voices (No Male/Female picker)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                            FilterChip(
                                selected = draft.naraVoicePreset == preset,
                                onClick = {
                                    draft = draft.copy(
                                        naraVoicePreset = preset,
                                        voiceGender = preset.gender
                                    )
                                },
                                label = { Text(preset.displayName, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("nara_voice_${preset.voiceId}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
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
                                colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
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
                                colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                            )
                        }
                    }
                }
            }

            // 2. Compact Subtitle Defaults
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                            modifier = Modifier.testTag("subtitle_enabled_switch")
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        SubtitleFontFamily.entries.forEach { fontFamily ->
                            FilterChip(
                                selected = draft.subtitleFont == fontFamily,
                                onClick = { draft = draft.copy(subtitleFont = fontFamily) },
                                label = { Text(fontFamily.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("subtitle_font_${fontFamily.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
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
                                colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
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
                                colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = ElectricBlue)
                            )
                        }
                    }
                }
            }

            // 3. Compact Video Output Defaults
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Video Output ပုံသေ",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoAspectRatioOption.entries.forEach { ratio ->
                            FilterChip(
                                selected = draft.videoAspectRatio == ratio,
                                onClick = { draft = draft.copy(videoAspectRatio = ratio) },
                                label = { Text(ratio.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("aspect_ratio_${ratio.name}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricBlueContainer,
                                    selectedLabelColor = NeonCyan
                                )
                            )
                        }
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoQualityOption.entries.forEach { q ->
                            FilterChip(
                                selected = draft.videoQuality == q,
                                onClick = { draft = draft.copy(videoQuality = q) },
                                label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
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

            // 4. Simplified API Key Vault (Compact Inline Rows)
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                            Icon(Icons.Rounded.Lock, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                            Text(
                                text = strings.apiVaultTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = TextWhite,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { onTestConnections(draft) },
                            enabled = !diagnosticState.isTesting,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("test_connections_button")
                        ) {
                            if (diagnosticState.isTesting) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), color = NeonCyan, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Rounded.NetworkCheck, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(strings.testConnections, style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                            }
                        }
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
                    }

                    HorizontalDivider(color = OutlineCyanSubtle)

                    OutlinedButton(
                        onClick = { showVaultInputs = !showVaultInputs },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OutlineCyanGlow),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("toggle_secure_vault_button")
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (showVaultInputs) strings.apiVaultClose else strings.apiVaultOpen,
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    AnimatedVisibility(visible = showVaultInputs) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                LlmEngine.entries.forEach { engine ->
                                    FilterChip(
                                        selected = draft.llmEngine == engine,
                                        onClick = { draft = draft.copy(llmEngine = engine) },
                                        label = { Text(engine.label, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("llm_engine_${engine.name}"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricBlueContainer,
                                            selectedLabelColor = NeonCyan
                                        )
                                    )
                                }
                            }

                            CompactApiKeyRow(
                                title = "Gemini (Primary)",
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
                                title = "AssemblyAI (STT)",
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
                                title = "Groq (Backup)",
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
                                title = "Groq #2 (Optional)",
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
                                title = "HF Token (Optional)",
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
            }

            // 5. Compact Transparency Note
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OutlineCyanSubtle),
                modifier = Modifier.testTag("api_usage_transparency_card")
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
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
        color = if (selected) ElectricBlueContainer else DarkBlueSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) NeonCyan else OutlineCyanGlow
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
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) ElectricBlue.copy(alpha = 0.25f) else DarkBlueCard),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) NeonCyan else SoftBlueText,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (selected) NeonCyan else TextWhite,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftBlueText,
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
                    IconButton(
                        onClick = { keyVisible = !keyVisible },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag(visibilityTag)
                    ) {
                        Icon(
                            imageVector = if (keyVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (keyVisible) "ဖုံးကွယ်ရန်" else "ကြည့်ရန်",
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = NeonCyan,
                    unfocusedBorderColor = OutlineCyanGlow,
                    focusedTextColor = TextWhite,
                    unfocusedTextColor = TextWhite
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(inputTag)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onSave,
                    enabled = value.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(saveTag)
                ) {
                    Text(
                        text = if (isSaved) "Update" else "Save",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onTest,
                    enabled = allowTestWhenEmpty || value.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .weight(0.8f)
                        .height(48.dp)
                        .testTag(testTagName)
                ) {
                    Text("Test", style = MaterialTheme.typography.labelSmall, color = NeonCyan)
                }

                IconButton(
                    onClick = onDelete,
                    enabled = isSaved || value.isNotBlank(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag(deleteTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "ဖျက်မည်",
                        tint = if (isSaved || value.isNotBlank()) ErrorCrimson else SoftBlueText.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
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
