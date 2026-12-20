package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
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
    onOpenProject: (RecapJobEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy))
            )
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Text-Only Brand Header (Strictly ZERO Logo Images)
        Surface(
            color = DarkBlueCard,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.2.dp, NeonCyan.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = APP_BRAND_NAME,
                        style = MaterialTheme.typography.headlineMedium,
                        color = NeonCyan,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.testTag("brand_text_header")
                    )
                    Surface(
                        color = ElectricBlue.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = APP_VERSION_LABEL,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlueText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "AI ရုပ်ရှင်စကားပြော ဘာသာပြန်နှင့် မြန်မာ Voiceover Studio",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ဗီဒီယိုတစ်ခုကို ရွေးချယ်ပြီး AssemblyAI • Groq • Nara Mini v1 တို့ဖြင့် သဘာဝကျသော မြန်မာစာတန်းနှင့် Voiceover ဖန်တီးနိုင်ပါသည်။",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftBlueText
                )

                Spacer(Modifier.height(4.dp))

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
                        text = "အစီအစဉ်အသစ် ဖန်တီးမည်",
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
                Text("Projects (${recentProjects.size})", color = TextWhite)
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
                Text("Settings", color = TextWhite)
            }
        }

        // System & Backend Status Summary
        Card(
            colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OutlineCyanGlow),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "စနစ်ချိတ်ဆက်မှု အခြေအနေ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
                StatusLine(
                    label = "AssemblyAI (Speech-to-Text)",
                    ready = apiSettings.assemblyKey.isNotBlank(),
                    readyText = "ကိုယ်ပိုင် Key အသင့်ဖြစ်သည်",
                    missingText = "Settings တွင် ကိုယ်ပိုင် Key ထည့်ရန်"
                )
                StatusLine(
                    label = "Groq (မြန်မာ Unicode ဘာသာပြန်)",
                    ready = apiSettings.activeGroqKey().isNotBlank(),
                    readyText = "ကိုယ်ပိုင် Key အသင့်ဖြစ်သည်",
                    missingText = "Settings တွင် ကိုယ်ပိုင် Key ထည့်ရန်"
                )
                StatusLine(
                    label = "Nara Mini v1 (မြန်မာ Voiceover)",
                    ready = true,
                    readyText = "Key မလိုပါ • YeeNyunn/nara-mini-v1",
                    missingText = ""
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
                        text = "မကြာသေးမီ Projects များ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    TextButton(onClick = onOpenProjectsClick) {
                        Text("အားလုံးကြည့်ရန်", color = NeonCyan)
                    }
                }

                if (recentProjects.isEmpty()) {
                    Text(
                        text = "ဖန်တီးထားသော Project မရှိသေးပါ။ Studio မှ ဗီဒီယိုတစ်ခု ရွေးချယ်ပြီး စတင်လိုက်ပါ။",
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
private fun StatusLine(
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
            Text(label, style = MaterialTheme.typography.labelMedium, color = TextWhite)
        }
        Text(
            text = if (ready) readyText else missingText,
            style = MaterialTheme.typography.labelSmall,
            color = if (ready) EmeraldSuccess else AmberWarning
        )
    }
}
