package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ApiSettings
import com.example.model.EdgeVoicePreset
import com.example.model.NaraVoicePreset
import com.example.model.VoiceEngine
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.VoiceTestState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceEngineTestCard(
    apiSettings: ApiSettings,
    voiceTestState: VoiceTestState,
    onSelectVoiceEngine: (VoiceEngine) -> Unit,
    onSelectNaraPreset: (NaraVoicePreset) -> Unit,
    onSelectEdgePreset: (EdgeVoicePreset) -> Unit,
    onToggleMultiSpeaker: (Boolean) -> Unit = {},
    onTestVoice: () -> Unit,
    onRetryAlternateEngine: () -> Unit = onTestVoice,
    onStopVoiceTest: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedEngine = apiSettings.voiceEngine

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkBlueSurface,
        border = BorderStroke(1.dp, OutlineCyanSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_engine_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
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
                    CinemaIconWell(
                        icon = Icons.Rounded.RecordVoiceOver,
                        tint = NeonCyan,
                        size = 30.dp,
                        iconSize = 16.dp
                    )
                    Column {
                        Text(
                            text = "အသံ Engine (TTS)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${selectedEngine.label} • မရမှ Retry ဖြင့် ပြောင်းမည်",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    color = ElectricBlueContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.6.dp, NeonCyan.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "API Key မလို",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = NeonCyan,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // TTS Engine Selector (Strictly runs selected engine)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                VoiceEngine.entries.forEach { engine ->
                    CinemaChip(
                        label = engine.label,
                        selected = selectedEngine == engine,
                        onClick = { onSelectVoiceEngine(engine) },
                        testTag = "primary_tts_${engine.name.lowercase()}"
                    )
                }
            }

            // Voice Preset Selector (Nara / Edge)
            AnimatedVisibility(visible = selectedEngine == VoiceEngine.NARA_MINI_V1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Nara အသံရွေးချယ်ရန်:",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = SoftBlueText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        NaraVoicePreset.entries.forEach { preset ->
                            CinemaChip(
                                label = preset.displayName,
                                selected = apiSettings.naraVoicePreset == preset,
                                onClick = { onSelectNaraPreset(preset) },
                                testTag = "recap_nara_voice_${preset.voiceId}"
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = selectedEngine == VoiceEngine.EDGE_TTS) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Edge အသံရွေးချယ်ရန်:",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = SoftBlueText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        EdgeVoicePreset.entries.forEach { preset ->
                            val roleLabel = if (preset == EdgeVoicePreset.NILAR) "Nilar (မိန်းကလေး)" else "Thiha (ယောက်ျားလေး)"
                            CinemaChip(
                                label = roleLabel,
                                selected = apiSettings.edgeVoicePreset == preset,
                                onClick = { onSelectEdgePreset(preset) },
                                testTag = "recap_edge_voice_${preset.name.lowercase()}"
                            )
                        }
                    }
                }
            }

            // Multi-Speaker Voice Mapping Toggle (Speaker 1 vs Speaker 2)
            val secondaryVoiceLabel = when (selectedEngine) {
                VoiceEngine.EDGE_TTS -> EdgeVoicePreset.fromVoiceId(apiSettings.resolvedSecondaryVoiceId()).displayName
                VoiceEngine.NARA_MINI_V1 -> NaraVoicePreset.fromVoiceId(apiSettings.resolvedSecondaryVoiceId()).displayName
            }
            val primaryVoiceLabel = when (selectedEngine) {
                VoiceEngine.EDGE_TTS -> apiSettings.edgeVoicePreset.displayName
                VoiceEngine.NARA_MINI_V1 -> apiSettings.naraVoicePreset.displayName
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElectricBlueContainer.copy(alpha = if (apiSettings.multiSpeakerVoiceEnabled) 0.45f else 0.18f),
                border = BorderStroke(
                    0.8.dp,
                    if (apiSettings.multiSpeakerVoiceEnabled) NeonCyan.copy(alpha = 0.65f) else OutlineCyanSubtle
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ဇာတ်ကောင်အလိုက် အသံခွဲထုတ်မည်",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (apiSettings.multiSpeakerVoiceEnabled) {
                                "Speaker 1: $primaryVoiceLabel • Speaker 2: $secondaryVoiceLabel"
                            } else {
                                "စကားပြောသူတိုင်းကို အသံတစ်မျိုးတည်း သုံးမည်"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (apiSettings.multiSpeakerVoiceEnabled) NeonCyan else SoftBlueText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = apiSettings.multiSpeakerVoiceEnabled,
                        onCheckedChange = onToggleMultiSpeaker,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = DeepNavy,
                            checkedTrackColor = NeonCyan
                        ),
                        modifier = Modifier.testTag("multi_speaker_toggle")
                    )
                }
            }

            // Quick Preview / Test / Manual Retry Switch Button
            val retryTarget = voiceTestState.retryEngine
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (voiceTestState.isPlaying) {
                    CinemaDangerButton(
                        text = "အသံ ရပ်မည်",
                        icon = Icons.Rounded.Stop,
                        onClick = onStopVoiceTest,
                        height = 48.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "stop_voice_test_button"
                    )
                } else if (retryTarget != null && voiceTestState.isError && !voiceTestState.isTesting) {
                    CinemaPrimaryButton(
                        text = "${retryTarget.shortLabel} ဖြင့် Retry လုပ်မည်",
                        icon = Icons.Rounded.Refresh,
                        onClick = onRetryAlternateEngine,
                        height = 48.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "retry_alternate_voice_button"
                    )
                } else {
                    CinemaSecondaryButton(
                        text = if (voiceTestState.isTesting) "စမ်းသပ်နေသည်..." else "အသံ စမ်းသပ်နားထောင်ရန်",
                        icon = Icons.Rounded.PlayArrow,
                        onClick = onTestVoice,
                        loading = voiceTestState.isTesting,
                        enabled = !voiceTestState.isTesting,
                        accentColor = ElectricBlue,
                        modifier = Modifier.weight(1f),
                        testTag = "test_voice_engine_button"
                    )
                }
            }

            if (voiceTestState.statusText.isNotBlank()) {
                Text(
                    text = voiceTestState.statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (voiceTestState.isError) ErrorCrimson else EmeraldSuccess,
                    modifier = Modifier.testTag("voice_test_status_text")
                )
            }
        }
    }
}
