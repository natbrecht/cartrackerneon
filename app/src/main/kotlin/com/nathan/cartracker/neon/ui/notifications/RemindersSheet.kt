package com.nathan.cartracker.neon.ui.notifications

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nathan.cartracker.neon.domain.notifications.AlertSeverity
import com.nathan.cartracker.neon.domain.notifications.TrackerAlert
import com.nathan.cartracker.neon.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersModalHost(
    isSheetOpen: Boolean,
    onDismissSheet: () -> Unit,
    viewModel: RemindersViewModel,
    onOpenTracker: (carId: String, trackerId: String) -> Unit,
    onFeedback: (ReminderFeedback) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { onFeedback(it) }
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.refreshPermission()
        onPauseOrDispose { }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshPermission()
        if (granted) {
            onFeedback(ReminderFeedback("Notifications enabled."))
        }
    }

    fun openSystemNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        runCatching { context.startActivity(intent) }
    }

    if (!isSheetOpen) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 6.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, top = 12.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(
                text = "Maintenance Reminders",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 20.sp,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Background checks run every 12 hours and notify you when services or limit checks are due.",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (!state.hasPermission) {
                PermissionPromptBanner(
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openSystemNotificationSettings()
                        }
                    },
                    onOpenSettings = ::openSystemNotificationSettings,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            ReminderToggleRow(
                title = "Background Reminders",
                subtitle = if (state.settings.enabled) {
                    "Scheduled automatically even after reboot"
                } else {
                    "Paused — no background notifications will be sent"
                },
                checked = state.settings.enabled,
                onCheckedChange = { enabled ->
                    viewModel.setEnabled(enabled)
                    if (enabled && !state.hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
            )

            Spacer(modifier = Modifier.height(10.dp))

            ReminderToggleRow(
                title = "Include Upcoming (Due Soon)",
                subtitle = "Warn before intervals hit 100% or within your reminder window",
                checked = state.settings.notifyDueSoon,
                onCheckedChange = viewModel::setNotifyDueSoon,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    if (!state.hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        viewModel.checkAndNotifyNow()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AppColors.Gold,
                    contentColor = AppColors.TextOnGold,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Check & Notify Now",
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "ACTIVE ALERTS (${state.alerts.size})",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextTertiary,
                ),
            )
            Spacer(modifier = Modifier.height(10.dp))

            if (state.alerts.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(AppColors.SurfaceElevated)
                        .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = AppColors.Green,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "All trackers across your vehicles look healthy.",
                        style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextSecondary),
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (alert in state.alerts) {
                        AlertPreviewRow(
                            alert = alert,
                            onClick = {
                                onDismissSheet()
                                onOpenTracker(alert.carId, alert.trackerId)
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPromptBanner(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Yellow.copy(alpha = 0.10f))
            .border(1.dp, AppColors.Yellow.copy(alpha = 0.35f), shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.NotificationsOff,
                contentDescription = null,
                tint = AppColors.Yellow,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Notifications are blocked",
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Yellow,
                ),
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Grant notification permission so Android can deliver background service reminders.",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 12.sp,
                color = AppColors.TextSecondary,
            ),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRequestPermission) {
                Text("Allow", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = onOpenSettings) {
                Text("App Settings", color = AppColors.TextSecondary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ReminderToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.SurfaceElevated)
            .border(1.dp, Color.White.copy(alpha = 0.05f), shape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 12.sp,
                    color = AppColors.TextSecondary,
                ),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = AppColors.TextOnGold,
                checkedTrackColor = AppColors.Gold,
                uncheckedThumbColor = AppColors.TextSecondary,
                uncheckedTrackColor = AppColors.Surface,
                uncheckedBorderColor = AppColors.BorderLight,
            ),
        )
    }
}

@Composable
private fun AlertPreviewRow(
    alert: TrackerAlert,
    onClick: () -> Unit,
) {
    val accent = if (alert.severity == AlertSeverity.OVERDUE) AppColors.Red else AppColors.Yellow
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.SurfaceElevated)
            .border(1.dp, accent.copy(alpha = 0.30f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .shadow(4.dp, CircleShape, ambientColor = accent, spotColor = accent)
                .background(accent, CircleShape),
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = alert.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = alert.summary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                ),
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = AppColors.TextTertiary,
            modifier = Modifier.size(18.dp),
        )
    }
}
