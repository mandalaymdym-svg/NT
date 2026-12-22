package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.formatFileSize
import com.example.viewmodel.formatMs

@Composable
fun ProjectsScreen(
    projects: List<RecapJobEntity>,
    onOpenProject: (RecapJobEntity) -> Unit,
    onDeleteProject: (String) -> Unit,
    onCreateNew: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface, DeepNavy)))
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Projects",
                    style = MaterialTheme.typography.headlineMedium,
                    color = NeonCyan,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "ဖန်တီးထားသော ဗီဒီယို Recap မှတ်တမ်းများ",
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftBlueText
                )
            }
            Surface(
                color = DarkBlueCard,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Text(
                    text = "စုစုပေါင်း ${projects.size} ခု",
                    style = MaterialTheme.typography.labelMedium,
                    color = NeonCyan,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (projects.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, OutlineCyanGlow),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("projects_empty_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOff,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "သိမ်းဆည်းထားသော Project မရှိသေးပါ",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Studio မှ ဗီဒီယိုဖိုင်တစ်ခု ရွေးချယ်ပြီး Recap အသစ်တစ်ခု စတင်ဖန်တီးနိုင်ပါသည်။",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SoftBlueText
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onCreateNew,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("projects_empty_create_button")
                    ) {
                        Icon(Icons.Rounded.AddCircleOutline, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Studio သို့ သွားမည်", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(projects, key = { it.jobId }) { job ->
                    ProjectItemCard(
                        job = job,
                        onOpen = { onOpenProject(job) },
                        onDelete = { onDeleteProject(job.jobId) }
                    )
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun ProjectItemCard(
    job: RecapJobEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when {
        job.isCompleted -> EmeraldSuccess
        job.errorMessage != null -> ErrorCrimson
        else -> NeonCyan
    }
    val statusText = when {
        job.isCompleted -> "ပြီးစီးပြီး"
        job.errorMessage != null -> "အမှားဖြစ်ပွား"
        job.isRunning -> "လုပ်ဆောင်နေသည်"
        else -> "ဆက်လက်လုပ်ဆောင်ရန်"
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, OutlineCyanGlow),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${job.jobId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val isScriptProject = job.jobId.startsWith("script_")
                Icon(
                    imageVector = if (isScriptProject) Icons.Rounded.Description else Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isScriptProject) {
                            Surface(
                                color = NeonCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "Script",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = job.projectTitle.removePrefix("[Script] ").ifBlank { job.videoDisplayName },
                            style = MaterialTheme.typography.titleSmall,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val resText = if (job.outputWidth > 0 && job.outputHeight > 0) {
                        "${job.outputWidth}×${job.outputHeight} • ${formatFileSize(job.outputFileSizeBytes)}"
                    } else {
                        "${job.videoWidth}×${job.videoHeight}"
                    }
                    Text(
                        text = "${formatMs(job.videoDurationMs)} • $resText",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText
                    )
                }
                Surface(
                    color = badgeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (job.errorMessage != null) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(statusText, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                    }
                }
            }

            LinearProgressIndicator(
                progress = { job.progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = badgeColor,
                trackColor = DeepNavy
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onOpen,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_project_${job.jobId}")
                ) {
                    Icon(Icons.Rounded.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (job.isCompleted) "ပြန်ကြည့်မည်" else "ဆက်လုပ်မည်")
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("delete_project_${job.jobId}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Project ဖျက်ရန်",
                        tint = ErrorCrimson
                    )
                }
            }
        }
    }
}
