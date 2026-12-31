package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.model.EpisodePartResult
import com.example.model.EpisodeSplitMode
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.formatMs
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EpisodeSplitterCard(
    videoDurationMs: Long,
    selectedMode: EpisodeSplitMode,
    isSplitting: Boolean,
    parts: List<EpisodePartResult>,
    onSelectMode: (EpisodeSplitMode) -> Unit,
    onSplitNow: () -> Unit,
    onSavePart: (EpisodePartResult) -> Unit,
    onSharePart: (EpisodePartResult, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    CinemaSectionCard(
        borderColor = OutlineCyanGlow,
        containerColor = DarkBlueSurface,
        contentPadding = PaddingValues(14.dp),
        verticalSpacing = 10.dp,
        modifier = modifier.testTag("episode_splitter_card")
    ) {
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
                CinemaIconWell(
                    icon = Icons.Rounded.ContentCut,
                    tint = NeonCyan,
                    size = 32.dp,
                    iconSize = 18.dp
                )
                Column {
                    Text(
                        text = "အပိုင်းခွဲထုတ်ခြင်း (Part 1, 2, 3)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "TikTok အတွက် 60s/90s အပိုင်းခွဲ + Cover Badge တပ်မည်",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = SoftBlueText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (parts.isNotEmpty()) {
                CinemaStatusBadge(
                    text = "${parts.size} ပိုင်း",
                    color = EmeraldSuccess
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EpisodeSplitMode.entries.forEach { mode ->
                CinemaChip(
                    label = mode.label,
                    selected = selectedMode == mode,
                    onClick = { onSelectMode(mode) },
                    testTag = "episode_mode_${mode.name.lowercase()}"
                )
            }
        }

        if (selectedMode != EpisodeSplitMode.OFF) {
            val estParts = ((videoDurationMs + selectedMode.segmentDurationMs - 1) / selectedMode.segmentDurationMs)
                .toInt().coerceAtLeast(1)
            CinemaPrimaryButton(
                text = if (isSplitting) "အပိုင်းခွဲထုတ်နေသည်..." else "အပိုင်းခွဲထုတ်မည် (~$estParts ပိုင်း)",
                icon = Icons.Rounded.ContentCut,
                onClick = onSplitNow,
                enabled = !isSplitting && videoDurationMs > 0L,
                loading = isSplitting,
                height = 48.dp,
                modifier = Modifier.fillMaxWidth(),
                testTag = "split_episodes_button"
            )
        }

        if (parts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                parts.forEach { part ->
                    EpisodePartRow(
                        part = part,
                        onSave = { onSavePart(part) },
                        onShareTikTok = { onSharePart(part, true) },
                        onShareAny = { onSharePart(part, false) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EpisodePartRow(
    part: EpisodePartResult,
    onSave: () -> Unit,
    onShareTikTok: () -> Unit,
    onShareAny: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DarkBlueCard,
        border = BorderStroke(1.dp, OutlineCyanGlow.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("episode_part_row_${part.partNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val thumbFile = part.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 68.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DeepNavy),
                contentAlignment = Alignment.Center
            ) {
                if (thumbFile != null) {
                    AsyncImage(
                        model = thumbFile,
                        contentDescription = "Part ${part.partNumber} cover",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = 44.dp, height = 68.dp)
                    )
                } else {
                    Text(
                        text = "P${part.partNumber}",
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "PART ${part.partNumber}/${part.totalParts}",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${formatMs(part.startMs)} → ${formatMs(part.endMs)} (${formatMs(part.durationMs)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftBlueText
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CinemaSecondaryButton(
                        text = if (part.savedGalleryUri != null) "သိမ်းပြီး" else "Save",
                        icon = Icons.Rounded.Download,
                        accentColor = if (part.savedGalleryUri != null) EmeraldSuccess else NeonCyan,
                        horizontalPadding = 8.dp,
                        onClick = onSave,
                        modifier = Modifier.weight(1f),
                        testTag = "episode_save_${part.partNumber}"
                    )
                    CinemaSecondaryButton(
                        text = "TikTok",
                        accentColor = SoftBlueText,
                        horizontalPadding = 6.dp,
                        onClick = onShareTikTok,
                        modifier = Modifier.weight(0.95f),
                        testTag = "episode_tiktok_${part.partNumber}"
                    )
                    CinemaIconButton(
                        icon = Icons.Rounded.Share,
                        contentDescription = "Share Part ${part.partNumber}",
                        onClick = onShareAny,
                        testTag = "episode_share_${part.partNumber}"
                    )
                }
            }
        }
    }
}
