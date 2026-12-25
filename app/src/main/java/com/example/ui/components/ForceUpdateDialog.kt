package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.AppUpdateRequirement
import com.example.data.AppUpdateStatus
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite

@Composable
fun ForceUpdateDialog(
    status: AppUpdateStatus,
    isChecking: Boolean = false,
    onRecheck: () -> Unit = {},
    onDismissOptional: () -> Unit = {}
) {
    val context = LocalContext.current
    val isMandatory = status.requirement == AppUpdateRequirement.REQUIRED
    val hasValidUrl = status.downloadUrl.isNotBlank()

    Dialog(
        onDismissRequest = {
            if (!isMandatory) onDismissOptional()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .testTag("force_update_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = DarkBlueSurface,
            border = BorderStroke(1.2.dp, OutlineCyanGlow),
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(ElectricBlueContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = "Update icon",
                        tint = ElectricBlue,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Text(
                    text = if (isMandatory) "Update လုပ်ရန် လိုအပ်နေပါသည်" else "Version အသစ် ရရှိနိုင်ပါပြီ",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    textAlign = TextAlign.Center
                )

                // Current -> Latest Version Pill
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = DarkBlueCard,
                    border = BorderStroke(1.dp, OutlineCyanGlow)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "v${status.currentVersionName} (#${status.currentVersionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftBlueText
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "to",
                            tint = ElectricBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "v${status.latestVersionName} (#${status.latestVersionCode})",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = ElectricBlue
                        )
                    }
                }

                Text(
                    text = status.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SoftBlueText,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                if (hasValidUrl) {
                    CinemaPrimaryButton(
                        text = "ယခု Download & Update လုပ်မည်",
                        icon = Icons.Rounded.SystemUpdate,
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(status.downloadUrl))
                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "force_update_download_button"
                    )
                    Text(
                        text = "Download ပြီးပါက Notification ပေါ်ကနေ နှိပ်ပြီး ချက်ချင်း Install လုပ်နိုင်ပါသည်။",
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlueText,
                        textAlign = TextAlign.Center
                    )
                }

                CinemaSecondaryButton(
                    text = if (isChecking) "စစ်ဆေးနေပါသည်..." else "ပြန်လည်စစ်ဆေးမည်",
                    icon = Icons.Rounded.Refresh,
                    onClick = onRecheck,
                    enabled = !isChecking,
                    loading = isChecking,
                    accentColor = ElectricBlue,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "force_update_recheck_button"
                )

                if (!isMandatory) {
                    CinemaSecondaryButton(
                        text = "နောက်မှ Update လုပ်မည်",
                        onClick = onDismissOptional,
                        accentColor = SoftBlueText,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "optional_update_dismiss_button"
                    )
                }
            }
        }
    }
}
