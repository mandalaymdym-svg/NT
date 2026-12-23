package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PipelineStepStatus
import com.example.model.PromoClipState
import com.example.model.ScriptPipelineStepUi
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.CinemaIconButton
import com.example.ui.components.CinemaPrimaryButton
import com.example.ui.components.CinemaSecondaryButton
import com.example.ui.components.CinemaSectionCard
import com.example.ui.components.CinemaStatusBadge
import com.example.ui.components.CinemaSuccessButton
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
import com.example.ui.theme.ElectricBlue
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
    val accent = when {
        hasError -> ErrorCrimson
        allCompleted -> EmeraldSuccess
        else -> NeonCyan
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
                        .padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CinemaIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "နောက်သို့",
                        onClick = onBack,
                        testTag = "script_processing_back_btn"
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Clip Video လုပ်ဆောင်မှု",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextWhite,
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
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.14f),
                        border = BorderStroke(0.9.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "$percent%",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = accent,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                .testTag("script_processing_percent")
                        )
                    }
                }
                CinemaGlowDivider()
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(DeepNavy, DarkBlueSurface.copy(alpha = 0.45f), DeepNavy)))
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
                CinemaSectionCard(
                    borderColor = if (hasError) ErrorCrimson.copy(alpha = 0.7f) else if (allCompleted) EmeraldSuccess.copy(alpha = 0.65f) else OutlineCyanGlow,
                    containerColor = DarkBlueSurface,
                    contentPadding = PaddingValues(16.dp),
                    verticalSpacing = 10.dp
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
                        CinemaStatusBadge(
                            text = "$completedCount/$totalCount Steps • $percent%",
                            color = accent
                        )
                    }
                    LinearProgressIndicator(
                        progress = { state.clipRenderProgress.coerceIn(0f, 1f) },
                        color = if (hasError) ErrorCrimson else if (allCompleted) EmeraldSuccess else NeonCyan,
                        trackColor = DarkBlueHighest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(9.dp)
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

                // Individual Process Step Cards (5 real steps)
                state.scriptPipelineSteps.forEachIndexed { idx, step ->
                    ScriptStepCard(
                        stepNumber = idx + 1,
                        step = step
                    )
                }

                if (hasError) {
                    CinemaSectionCard(
                        borderColor = ErrorCrimson.copy(alpha = 0.75f),
                        containerColor = ErrorCrimson.copy(alpha = 0.11f),
                        contentPadding = PaddingValues(14.dp),
                        verticalSpacing = 12.dp,
                        modifier = Modifier.testTag("script_processing_error_card")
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
                            CinemaSecondaryButton(
                                text = "ပြန်ပြင်မည်",
                                onClick = onBack,
                                modifier = Modifier.weight(1f)
                            )
                            CinemaPrimaryButton(
                                text = "ပြန်စမ်းမည်",
                                icon = Icons.Rounded.Refresh,
                                onClick = onRetry,
                                height = 48.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "script_processing_retry_btn"
                            )
                        }
                    }
                } else if (allCompleted && !state.outputClipMp4Path.isNullOrBlank()) {
                    CinemaSuccessButton(
                        text = "ရလဒ် စာမျက်နှာ ကြည့်ရန်",
                        icon = Icons.Rounded.CheckCircle,
                        onClick = onOpenResult,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "script_open_result_btn"
                    )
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
        PipelineStepStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.7f)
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

    Surface(
        color = cardColor,
        shape = RoundedCornerShape(16.dp),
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
                modifier = Modifier.size(34.dp)
            ) {
                when (step.status) {
                    PipelineStepStatus.COMPLETED -> Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldSuccess.copy(alpha = 0.16f),
                        border = BorderStroke(0.85.dp, EmeraldSuccess.copy(alpha = 0.48f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "ပြီးစီးပါပြီ",
                                tint = EmeraldSuccess,
                                modifier = Modifier
                                    .size(20.dp)
                                    .testTag("script_step_check_${step.type.name.lowercase()}")
                            )
                        }
                    }
                    PipelineStepStatus.IN_PROGRESS -> Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricBlue.copy(alpha = 0.22f),
                        border = BorderStroke(0.85.dp, NeonCyan.copy(alpha = 0.55f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                color = NeonCyan,
                                strokeWidth = 2.4.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    PipelineStepStatus.FAILED -> Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ErrorCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(0.85.dp, ErrorCrimson.copy(alpha = 0.55f)),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "မအောင်မြင်ပါ",
                                tint = ErrorCrimson,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    PipelineStepStatus.PENDING -> Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = DarkBlueHighest,
                        border = BorderStroke(0.85.dp, OutlineCyanGlow),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$stepNumber",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MutedBlueText
                            )
                        }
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
