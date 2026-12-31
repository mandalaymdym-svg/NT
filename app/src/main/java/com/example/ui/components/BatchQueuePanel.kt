package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BatchItemStatus
import com.example.model.BatchQueueItem
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueHighest
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.formatMs

@Composable
fun BatchQueuePanel(
    items: List<BatchQueueItem>,
    isRunning: Boolean,
    onAddVideosClick: () -> Unit,
    onStartBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearCompleted: () -> Unit,
    onOpenCompleted: (BatchQueueItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(items.isNotEmpty()) { mutableStateOf(items.isNotEmpty()) }
    val queuedCount = items.count { it.status == BatchItemStatus.QUEUED }
    val doneCount = items.count { it.status == BatchItemStatus.COMPLETED }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = DarkBlueSurface,
        border = BorderStroke(1.dp, if (isRunning) NeonCyan else OutlineCyanSubtle),
        modifier = modifier
            .fillMaxWidth()
            .testTag("batch_queue_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    CinemaIconWell(
                        icon = Icons.Rounded.QueuePlayNext,
                        tint = NeonCyan,
                        size = 30.dp,
                        iconSize = 16.dp
                    )
                    Column {
                        Text(
                            text = "Batch Queue (တန်းစီထုတ်လုပ်ခြင်း)",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (items.isEmpty()) {
                                "ဗီဒီယို အများကြီး တစ်ခါတည်း ထည့်ပြီး ဆက်တိုက်ထုတ်နိုင်ပါသည်"
                            } else {
                                "စုစုပေါင်း ${items.size} ခု • တန်းစီ $queuedCount • ပြီး $doneCount"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (isRunning) NeonCyan else SoftBlueText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "ပိတ်ရန်" else "ဖွင့်ရန်",
                    tint = SoftBlueText
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CinemaSecondaryButton(
                            text = "ဗီဒီယိုထည့်",
                            icon = Icons.Rounded.Add,
                            accentColor = NeonCyan,
                            horizontalPadding = 10.dp,
                            onClick = onAddVideosClick,
                            modifier = Modifier.weight(1f),
                            testTag = "batch_add_videos_button"
                        )
                        if (isRunning) {
                            CinemaDangerButton(
                                text = "ရပ်မည်",
                                icon = Icons.Rounded.Stop,
                                onClick = onCancelBatch,
                                testTag = "batch_cancel_button"
                            )
                        } else if (queuedCount > 0) {
                            CinemaPrimaryButton(
                                text = "စထုတ် ($queuedCount)",
                                icon = Icons.Rounded.PlayArrow,
                                onClick = onStartBatch,
                                height = 48.dp,
                                modifier = Modifier.weight(1f),
                                testTag = "batch_start_button"
                            )
                        }
                        if (items.any { it.status == BatchItemStatus.COMPLETED || it.status == BatchItemStatus.FAILED } && !isRunning) {
                            CinemaIconButton(
                                icon = Icons.Rounded.DeleteSweep,
                                contentDescription = "ပြီးသားများ ရှင်းမည်",
                                onClick = onClearCompleted,
                                testTag = "batch_clear_completed_button"
                            )
                        }
                    }

                    if (items.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items.forEach { item ->
                                BatchItemRow(
                                    item = item,
                                    onRemove = { onRemoveItem(item.id) },
                                    onOpen = { onOpenCompleted(item) },
                                    removable = !isRunning || item.status != BatchItemStatus.PROCESSING
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchItemRow(
    item: BatchQueueItem,
    removable: Boolean,
    onRemove: () -> Unit,
    onOpen: () -> Unit
) {
    val borderColor = when (item.status) {
        BatchItemStatus.PROCESSING -> NeonCyan
        BatchItemStatus.COMPLETED -> EmeraldSuccess.copy(alpha = 0.7f)
        BatchItemStatus.FAILED -> ErrorCrimson.copy(alpha = 0.7f)
        BatchItemStatus.QUEUED -> OutlineCyanGlow.copy(alpha = 0.45f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = DarkBlueCard,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (item.status == BatchItemStatus.COMPLETED) Modifier.clickable(onClick = onOpen) else Modifier)
            .testTag("batch_item_${item.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (item.status) {
                BatchItemStatus.PROCESSING -> CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = NeonCyan,
                    strokeWidth = 2.dp
                )
                BatchItemStatus.COMPLETED -> Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "ပြီးစီးပြီး",
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(18.dp)
                )
                BatchItemStatus.FAILED -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "မအောင်မြင်ပါ",
                    tint = ErrorCrimson,
                    modifier = Modifier.size(18.dp)
                )
                BatchItemStatus.QUEUED -> Icon(
                    imageVector = Icons.Rounded.QueuePlayNext,
                    contentDescription = "တန်းစီထား",
                    tint = SoftBlueText,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextWhite,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(item.status.label)
                        if (item.durationMs > 0L) append(" • ${formatMs(item.durationMs)}")
                        if (item.statusText.isNotBlank()) append(" • ${item.statusText}")
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = if (item.status == BatchItemStatus.FAILED) ErrorCrimson else SoftBlueText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.status == BatchItemStatus.PROCESSING) {
                    LinearProgressIndicator(
                        progress = { item.progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = NeonCyan,
                        trackColor = DarkBlueHighest
                    )
                }
            }

            if (removable) {
                CinemaIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "ဖယ်ရှားရန်",
                    onClick = onRemove,
                    testTag = "batch_remove_${item.id}"
                )
            }
        }
    }
}
