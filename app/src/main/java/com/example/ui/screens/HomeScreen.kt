package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.RecapJobEntity
import com.example.model.APP_BRAND_NAME
import com.example.model.APP_VERSION_LABEL
import com.example.model.ApiSettings
import com.example.model.AppLanguage
import com.example.model.AppStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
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
                Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy))
            )
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Brand Header + Welcome + Language Toggle + Dynamic Version Badge
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = APP_BRAND_NAME,
                        style = MaterialTheme.typography.headlineSmall,
                        color = NeonCyan,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("brand_text_header")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Compact Language Switcher Pill
                        Surface(
                            color = DarkBlueSurface,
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
                            color = ElectricBlue.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = APP_VERSION_LABEL,
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlueText,
                                modifier = Modifier
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("home_version_badge")
                            )
                        }
                    }
                }

                Text(
                    text = strings.welcomeTitle,
                    style = MaterialTheme.typography.titleMedium,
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

                Spacer(Modifier.height(2.dp))

                Button(
                    onClick = onCreateRecapClick,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("home_create_recap_button")
                ) {
                    Icon(Icons.Rounded.AddCircleOutline, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.createNewRecap,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Quick Navigation Shortcuts (Projects + Settings)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onOpenProjectsClick,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("home_shortcut_projects")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("${strings.navProjects} (${recentProjects.size})", color = TextWhite)
            }
            OutlinedButton(
                onClick = onOpenSettingsClick,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("home_shortcut_settings")
            ) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.navSettings, color = TextWhite)
            }
        }

        // 3-Step How-to-Use Guide Card
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_howto_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.PlayLesson, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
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
                    color = ElectricBlue.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.8.dp, OutlineCyanSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(15.dp))
                        Text(
                            text = strings.byokNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText
                        )
                    }
                }
            }
        }

        // Compact API Key Readiness Card (NO TTS engine shown here)
        val keysReady = apiSettings.missingRequiredProviders().isEmpty()
        val hasBackupStt = apiSettings.activeGroqKey().isNotBlank() || apiSettings.geminiKey.isNotBlank()
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(
                1.dp,
                if (keysReady) EmeraldSuccess.copy(alpha = 0.55f) else AmberWarning.copy(alpha = 0.65f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_api_key_status_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Icon(
                            imageVector = if (keysReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (keysReady) EmeraldSuccess else AmberWarning,
                            modifier = Modifier.size(20.dp)
                        )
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
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("home_open_api_settings_button")
                        ) {
                            Text(
                                text = if (strings.isEnglish) "Add Key" else "Key ထည့်မည်",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberWarning,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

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

        // Recent Projects Section
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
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
                    TextButton(onClick = onOpenProjectsClick) {
                        Text(strings.viewAll, color = NeonCyan)
                    }
                }

                if (recentProjects.isEmpty()) {
                    Text(
                        text = strings.noProjectsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftBlueText
                    )
                } else {
                    recentProjects.take(3).forEach { job ->
                        Surface(
                            onClick = { onOpenProject(job) },
                            color = DarkBlueCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MovieCreation,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = job.projectTitle.ifBlank { job.videoDisplayName },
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
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            color = ElectricBlue.copy(alpha = 0.25f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
            modifier = Modifier.size(24.dp)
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
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (ready) EmeraldSuccess else AmberWarning,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = if (ready) readyText else missingText,
            style = MaterialTheme.typography.labelSmall,
            color = if (ready) EmeraldSuccess else AmberWarning,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

