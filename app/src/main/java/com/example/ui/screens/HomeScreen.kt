package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.PlayLesson
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.RecapJobEntity
import com.example.model.APP_BRAND_NAME
import com.example.model.APP_VERSION_LABEL
import com.example.model.ApiSettings
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonCyanContainer
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.formatMs

@Composable
fun HomeScreen(
    apiSettings: ApiSettings,
    recentProjects: List<RecapJobEntity>,
    onCreateRecapClick: () -> Unit,
    onOpenProjectsClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onOpenProject: (RecapJobEntity) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit = {}
) {
    val strings = AppStrings.of(apiSettings.appLanguage)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface.copy(alpha = 0.6f), DeepNavy))
            )
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Midnight Cinema Hero Banner Card
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1797962497623),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(0.55f)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.0f to DeepNavy.copy(alpha = 0.94f),
                                    0.58f to DarkBlueSurface.copy(alpha = 0.80f),
                                    1.0f to DeepNavy.copy(alpha = 0.48f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.Transparent,
                                    0.65f to DeepNavy.copy(alpha = 0.35f),
                                    1.0f to DeepNavy.copy(alpha = 0.88f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black,
                                border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.65f)),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.nt_recap_brand_logo),
                                    contentDescription = APP_BRAND_NAME,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                        .testTag("home_brand_logo")
                                )
                            }
                            Text(
                                text = APP_BRAND_NAME,
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextWhite,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("brand_text_header")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Compact Language Switcher Pill
                            Surface(
                                color = DeepNavy.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, OutlineCyanGlow)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LangChip(
                                        label = "မြန်မာ",
                                        selected = apiSettings.appLanguage == AppLanguage.MYANMAR,
                                        tag = "home_lang_my",
                                        onClick = { onLanguageChange(AppLanguage.MYANMAR) }
                                    )
                                    LangChip(
                                        label = "EN",
                                        selected = apiSettings.appLanguage == AppLanguage.ENGLISH,
                                        tag = "home_lang_en",
                                        onClick = { onLanguageChange(AppLanguage.ENGLISH) }
                                    )
                                }
                            }

                            Surface(
                                color = NeonCyanContainer.copy(alpha = 0.85f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = APP_VERSION_LABEL,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NeonCyan,
                                    modifier = Modifier
                                        .padding(horizontal = 7.dp, vertical = 4.dp)
                                        .testTag("home_version_badge")
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    Text(
                        text = strings.welcomeTitle,
                        style = MaterialTheme.typography.titleLarge,
                        color = NeonCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.welcomeSubtitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = TextWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = strings.introBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = SoftBlueText
                    )

                    Spacer(Modifier.height(4.dp))

                    Button(
                        onClick = onCreateRecapClick,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("home_create_recap_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.createNewRecap,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Quick Navigation Tiles (Projects & Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HomeShortcutTile(
                icon = Icons.Rounded.FolderOpen,
                title = strings.navProjects,
                subtitle = if (strings.isEnglish) {
                    "${recentProjects.size} saved"
                } else {
                    "စုစုပေါင်း ${recentProjects.size} ခု"
                },
                accentColor = NeonCyan,
                testTag = "home_shortcut_projects",
                onClick = onOpenProjectsClick,
                modifier = Modifier.weight(1f)
            )
            HomeShortcutTile(
                icon = Icons.Rounded.Settings,
                title = strings.navSettings,
                subtitle = if (strings.isEnglish) "User & API Keys" else "User / API Key",
                accentColor = ElectricBlue,
                testTag = "home_shortcut_settings",
                onClick = onOpenSettingsClick,
                modifier = Modifier.weight(1f)
            )
        }

        // Compact API Key Readiness Card (Gemini / Groq / AssemblyAI only — no TTS Engine)
        val keysReady = apiSettings.missingRequiredProviders().isEmpty()
        val hasBackupStt = apiSettings.activeGroqKey().isNotBlank() || apiSettings.geminiKey.isNotBlank()
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueCard),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                1.dp,
                if (keysReady) EmeraldSuccess.copy(alpha = 0.5f) else AmberWarning.copy(alpha = 0.58f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_api_key_status_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = (if (keysReady) EmeraldSuccess else AmberWarning).copy(alpha = 0.16f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (keysReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = if (keysReady) EmeraldSuccess else AmberWarning,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Text(
                            text = if (keysReady) {
                                if (strings.isEnglish) "API Keys are ready" else "API Key များ အဆင်သင့်ဖြစ်နေပါပြီ"
                            } else {
                                if (strings.isEnglish) "API Key setup required" else "API Key ထည့်ဖို့ လိုအပ်နေပါသည်"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (keysReady) EmeraldSuccess else AmberWarning,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (!keysReady) {
                        OutlinedButton(
                            onClick = onOpenSettingsClick,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_open_api_settings_button")
                        ) {
                            Text(
                                text = if (strings.isEnglish) "Add Key" else "Key ထည့်မည်",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(DarkBlueSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HomeKeyStatusRow(
                        label = "Gemini",
                        ready = apiSettings.geminiKey.isNotBlank(),
                        readyText = strings.keyReady,
                        missingText = strings.keyMissing
                    )
                    HomeKeyStatusRow(
                        label = "Groq",
                        ready = apiSettings.activeGroqKey().isNotBlank(),
                        readyText = strings.keyReady,
                        missingText = if (apiSettings.geminiKey.isNotBlank()) strings.keyOptionalBackup else strings.keyMissing
                    )
                    HomeKeyStatusRow(
                        label = "AssemblyAI",
                        ready = apiSettings.assemblyKey.isNotBlank(),
                        readyText = strings.keyReady,
                        missingText = if (hasBackupStt) strings.keyOptionalBackup else strings.keyMissing
                    )
                }
            }
        }

        // 3-Step How-to-Use Guide Card
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_howto_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = ElectricBlueContainer,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PlayLesson,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                    Text(
                        text = strings.howToTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                HowToStepRow("1", strings.howToStep1Title, strings.howToStep1Body)
                HowToStepRow("2", strings.howToStep2Title, strings.howToStep2Body)
                HowToStepRow("3", strings.howToStep3Title, strings.howToStep3Body)

                Surface(
                    color = DarkBlueCard,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.8.dp, OutlineCyanSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(15.dp)
                        )
                        Text(
                            text = strings.byokNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText
                        )
                    }
                }
            }
        }

        // Recent Projects Section
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier.fillMaxWidth()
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
                    Text(
                        text = strings.recentProjectsTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(
                        onClick = onOpenProjectsClick,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(strings.viewAll, color = NeonCyan, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (recentProjects.isEmpty()) {
                    Text(
                        text = strings.noProjectsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftBlueText,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                } else {
                    recentProjects.take(3).forEach { job ->
                        val isScript = job.jobId.startsWith("script_")
                        Surface(
                            onClick = { onOpenProject(job) },
                            color = DarkBlueCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(0.9.dp, OutlineCyanSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (isScript) NeonCyanContainer else ElectricBlueContainer,
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isScript) Icons.Rounded.Description else Icons.Rounded.MovieCreation,
                                            contentDescription = null,
                                            tint = if (isScript) NeonCyan else SoftBlueText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = job.projectTitle.removePrefix("[Script] ").ifBlank { job.videoDisplayName },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatMs(job.videoDurationMs)} • ${job.statusHeadline}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SoftBlueText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = SoftBlueText.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun HomeShortcutTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        color = DarkBlueCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow),
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.16f),
                border = BorderStroke(0.8.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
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
private fun LangChip(
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) ElectricBlue else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 5.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else SoftBlueText
        )
    }
}

@Composable
private fun HowToStepRow(
    number: String,
    title: String,
    body: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(DarkBlueCard.copy(alpha = 0.72f))
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = ElectricBlueContainer,
            shape = RoundedCornerShape(9.dp),
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
            modifier = Modifier.size(26.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = NeonCyan
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = TextWhite,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = body,
                style = MaterialTheme.typography.labelSmall,
                color = SoftBlueText
            )
        }
    }
}

@Composable
private fun HomeKeyStatusRow(
    label: String,
    ready: Boolean,
    readyText: String,
    missingText: String
) {
    val statusColor = if (ready) EmeraldSuccess else AmberWarning
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = statusColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = statusColor.copy(alpha = 0.14f),
            border = BorderStroke(0.7.dp, statusColor.copy(alpha = 0.45f))
        ) {
            Text(
                text = if (ready) readyText else missingText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}
