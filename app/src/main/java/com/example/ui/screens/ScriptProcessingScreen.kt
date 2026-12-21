package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PipelineStepStatus
import com.example.model.PromoClipState
import com.example.model.ScriptPipelineStepUi
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.MutedBlueText
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite

@Composable
fun ScriptProcessingScreen(
    state: PromoClipState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenResult: () -> Unit
) {
    val completedCount = state.scriptPipelineSteps.count { it.status == PipelineStepStatus.COMPLETED }
    val totalCount = state.scriptPipelineSteps.size.coerceAtLeast(1)
    val percent = (state.clipRenderProgress.coerceIn(0f, 1f) * 100f).toInt()
    val hasError = !state.scriptPipelineError.isNullOrBlank()
    val allCompleted = completedCount == totalCount && !state.isRenderingClip && !hasError

    Scaffold(
        containerColor = DeepNavy,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = DarkBlueSurface,
                shadowElevation = 2.dp,
                border = BorderStroke(0.5.dp, OutlineCyanSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("script_processing_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "နောက်သို့",
                            tint = NeonCyan
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clip Video လုပ်ဆောင်မှု",
                            style = MaterialTheme.typography.titleMedium,
                            color = NeonCyan,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("script_processing_title")
                        )
                        Text(
                            text = "အဆင့် $completedCount / $totalCount ပြီးစီးပါပြီ",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = SoftBlueText
                        )
                    }
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (hasError) ErrorCrimson else if (allCompleted) EmeraldSuccess else NeonCyan,
                        modifier = Modifier.testTag("script_processing_percent")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Overall Progress Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = DarkBlueSurface),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (hasError) ErrorCrimson else OutlineCyanGlow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "စုစုပေါင်း တိုးတက်မှု",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = TextWhite
                            )
                            Text(
                                text = "$completedCount/$totalCount Steps • $percent%",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (hasError) ErrorCrimson else if (allCompleted) EmeraldSuccess else NeonCyan
                            )
                        }
                        LinearProgressIndicator(
                            progress = { state.clipRenderProgress.coerceIn(0f, 1f) },
                            color = if (hasError) ErrorCrimson else if (allCompleted) EmeraldSuccess else ElectricBlue,
                            trackColor = ElectricBlueContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                        if (state.clipRenderStatus.isNotBlank()) {
                            Text(
                                text = state.clipRenderStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasError) ErrorCrimson else SoftBlueText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Individual Process Step Cards (5 real steps)
                state.scriptPipelineSteps.forEachIndexed { idx, step ->
                    ScriptStepCard(
                        stepNumber = idx + 1,
                        step = step
                    )
                }

                if (hasError) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.12f)),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ErrorCrimson),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("script_processing_error_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = ErrorCrimson
                                )
                                Text(
                                    text = state.scriptPipelineError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextWhite,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onBack,
                                    border = BorderStroke(1.dp, OutlineCyanGlow),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("ပြန်ပြင်မည်", color = TextWhite, style = MaterialTheme.typography.labelMedium)
                                }
                                Button(
                                    onClick = onRetry,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = Color.White),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("script_processing_retry_btn")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("ပြန်စမ်းမည်", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                        }
                    }
                } else if (allCompleted && !state.outputClipMp4Path.isNullOrBlank()) {
                    Button(
                        onClick = onOpenResult,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("script_open_result_btn")
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ရလဒ် စာမျက်နှာ ကြည့်ရန်", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
private fun ScriptStepCard(
    stepNumber: Int,
    step: ScriptPipelineStepUi
) {
    val borderColor = when (step.status) {
        PipelineStepStatus.COMPLETED -> EmeraldSuccess
        PipelineStepStatus.IN_PROGRESS -> NeonCyan
        PipelineStepStatus.FAILED -> ErrorCrimson
        PipelineStepStatus.PENDING -> OutlineCyanSubtle
    }
    val cardColor = when (step.status) {
        PipelineStepStatus.IN_PROGRESS -> DarkBlueCard
        PipelineStepStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.08f)
        PipelineStepStatus.FAILED -> ErrorCrimson.copy(alpha = 0.10f)
        PipelineStepStatus.PENDING -> DarkBlueSurface
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = cardColor),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = if (step.status == PipelineStepStatus.IN_PROGRESS || step.status == PipelineStepStatus.COMPLETED) 1.3.dp else 1.dp,
            color = borderColor
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("script_step_${step.type.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(30.dp)
            ) {
                when (step.status) {
                    PipelineStepStatus.COMPLETED -> Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "ပြီးစီးပါပြီ",
                        tint = EmeraldSuccess,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("script_step_check_${step.type.name.lowercase()}")
                    )
                    PipelineStepStatus.IN_PROGRESS -> CircularProgressIndicator(
                        color = NeonCyan,
                        strokeWidth = 2.6.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    PipelineStepStatus.FAILED -> Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = "မအောင်မြင်ပါ",
                        tint = ErrorCrimson,
                        modifier = Modifier.size(26.dp)
                    )
                    PipelineStepStatus.PENDING -> Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(ElectricBlueContainer)
                    ) {
                        Text(
                            text = "$stepNumber",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MutedBlueText
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = step.type.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = when (step.status) {
                        PipelineStepStatus.COMPLETED -> TextWhite
                        PipelineStepStatus.IN_PROGRESS -> NeonCyan
                        PipelineStepStatus.FAILED -> ErrorCrimson
                        PipelineStepStatus.PENDING -> SoftBlueText
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = step.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = when (step.status) {
                        PipelineStepStatus.COMPLETED -> EmeraldSuccess
                        PipelineStepStatus.FAILED -> ErrorCrimson
                        else -> SoftBlueText
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
