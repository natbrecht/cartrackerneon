package com.nathan.cartracker.neon.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.nathan.cartracker.neon.MainActivity
import com.nathan.cartracker.neon.R
import com.nathan.cartracker.neon.domain.notifications.AlertSeverity
import com.nathan.cartracker.neon.domain.notifications.TrackerAlert

/**
 * Manages Android notification channels, deep-link PendingIntents, grouped
 * reminder notifications, and instant cancellation of resolved alerts.
 */
class ReminderNotificationManager(
    private val context: Context,
) {
    private val systemManager: NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun ensureChannels() {
        val manager = systemManager ?: return

        val overdue = NotificationChannel(
            CHANNEL_OVERDUE,
            "Overdue Maintenance & Limits",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Alerts when a service tracker or limit check is overdue or critical."
            enableLights(true)
            lightColor = GOLD_ARGB
        }

        val upcoming = NotificationChannel(
            CHANNEL_UPCOMING,
            "Upcoming Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Advance reminders when a service or check-in is approaching."
        }

        manager.createNotificationChannel(overdue)
        manager.createNotificationChannel(upcoming)
    }

    fun hasNotificationPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun postAlerts(
        alertsToDispatch: List<TrackerAlert>,
        allActiveAlerts: List<TrackerAlert>,
    ) {
        ensureChannels()
        cancelResolved(allActiveAlerts)

        if (alertsToDispatch.isEmpty() || !hasNotificationPermission()) return
        val manager = systemManager ?: return

        for (alert in alertsToDispatch) {
            val channelId = if (alert.severity == AlertSeverity.OVERDUE) {
                CHANNEL_OVERDUE
            } else {
                CHANNEL_UPCOMING
            }
            val priority = if (alert.severity == AlertSeverity.OVERDUE) {
                NotificationCompat.PRIORITY_HIGH
            } else {
                NotificationCompat.PRIORITY_DEFAULT
            }

            val notification = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(GOLD_ARGB)
                .setContentTitle(alert.title)
                .setContentText(alert.summary)
                .setStyle(NotificationCompat.BigTextStyle().bigText(alert.summary))
                .setPriority(priority)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setGroup(GROUP_KEY)
                .setContentIntent(buildDeepLinkIntent(alert))
                .build()

            manager.notify(tagFor(alert.key), notificationIdFor(alert.key), notification)
        }

        updateGroupSummary(allActiveAlerts)
    }

    fun cancelResolved(allActiveAlerts: List<TrackerAlert>) {
        val manager = systemManager ?: return
        val validTags = allActiveAlerts.mapTo(HashSet()) { tagFor(it.key) }

        val active = runCatching { manager.activeNotifications }.getOrNull() ?: return
        var remainingIndividual = 0
        for (sbn in active) {
            val tag = sbn.tag ?: continue
            if (!tag.startsWith(TAG_PREFIX)) continue
            if (tag !in validTags) {
                manager.cancel(tag, sbn.id)
            } else {
                remainingIndividual++
            }
        }

        if (remainingIndividual < 2) {
            manager.cancel(SUMMARY_TAG, SUMMARY_NOTIFICATION_ID)
        }
    }

    fun cancelAll() {
        systemManager?.cancelAll()
    }

    private fun updateGroupSummary(allActiveAlerts: List<TrackerAlert>) {
        val manager = systemManager ?: return
        val activeIndividual = runCatching {
            manager.activeNotifications.count { it.tag?.startsWith(TAG_PREFIX) == true }
        }.getOrDefault(0)

        if (activeIndividual < 2) {
            manager.cancel(SUMMARY_TAG, SUMMARY_NOTIFICATION_ID)
            return
        }

        val overdueCount = allActiveAlerts.count { it.severity == AlertSeverity.OVERDUE }
        val summaryChannel = if (overdueCount > 0) CHANNEL_OVERDUE else CHANNEL_UPCOMING
        val summaryTitle = if (overdueCount > 0) {
            "$overdueCount overdue · $activeIndividual reminders"
        } else {
            "$activeIndividual maintenance reminders"
        }

        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(summaryTitle)
        allActiveAlerts.take(5).forEach { alert ->
            inbox.addLine("${alert.trackerName} (${alert.carName})")
        }

        val openAppIntent = PendingIntent.getActivity(
            context,
            SUMMARY_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val summary = NotificationCompat.Builder(context, summaryChannel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(GOLD_ARGB)
            .setContentTitle(summaryTitle)
            .setContentText("Tap to view vehicle maintenance status")
            .setStyle(inbox)
            .setGroup(GROUP_KEY)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent)
            .build()

        manager.notify(SUMMARY_TAG, SUMMARY_NOTIFICATION_ID, summary)
    }

    private fun buildDeepLinkIntent(alert: TrackerAlert): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CAR_ID, alert.carId)
            putExtra(EXTRA_TRACKER_ID, alert.trackerId)
        }
        return PendingIntent.getActivity(
            context,
            notificationIdFor(alert.key),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val CHANNEL_OVERDUE = "tracker_overdue"
        const val CHANNEL_UPCOMING = "tracker_upcoming"
        const val GROUP_KEY = "com.nathan.cartracker.neon.TRACKER_REMINDERS"
        const val EXTRA_CAR_ID = "com.nathan.cartracker.neon.EXTRA_CAR_ID"
        const val EXTRA_TRACKER_ID = "com.nathan.cartracker.neon.EXTRA_TRACKER_ID"

        private const val TAG_PREFIX = "tracker:"
        private const val SUMMARY_TAG = "tracker_summary"
        private const val SUMMARY_NOTIFICATION_ID = 1000
        private const val GOLD_ARGB = 0xFFFFC72C.toInt()

        private fun tagFor(alertKey: String): String = "$TAG_PREFIX$alertKey"

        private fun notificationIdFor(alertKey: String): Int =
            2000 + (alertKey.hashCode() and 0x0FFF_FFFF)
    }
}
