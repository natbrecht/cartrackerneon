package com.nathan.cartracker.neon.notifications

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.data.repository.ReminderSettingsRepository
import com.nathan.cartracker.neon.domain.notifications.TrackerAlertEvaluator
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

sealed interface ReminderCheckResult {
    data object Disabled : ReminderCheckResult
    data class PermissionMissing(val activeCount: Int) : ReminderCheckResult
    data class Dispatched(val sentCount: Int, val activeCount: Int) : ReminderCheckResult
}

/**
 * Coordinates WorkManager periodic background scheduling and on-demand
 * evaluation/reconciliation of vehicle tracker reminders.
 */
class ReminderScheduler(
    private val appContext: Context,
    private val carRepository: CarRepository,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val notificationManager: ReminderNotificationManager,
    private val nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
) {
    fun syncPeriodicSchedule(enabled: Boolean) {
        val workManager = WorkManager.getInstance(appContext)
        if (enabled) {
            val request = PeriodicWorkRequestBuilder<TrackerReminderWorker>(
                repeatInterval = REPEAT_INTERVAL_HOURS,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
                flexTimeInterval = FLEX_INTERVAL_HOURS,
                flexTimeIntervalUnit = TimeUnit.HOURS,
            ).build()
            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        } else {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            notificationManager.cancelAll()
        }
    }

    /**
     * Evaluates all vehicles, prunes resolved notification state, cancels stale
     * system notifications, and posts any alerts eligible for dispatch.
     */
    suspend fun runCheck(forceNotify: Boolean = false): ReminderCheckResult {
        carRepository.awaitLoaded()
        reminderSettingsRepository.awaitLoaded()

        val settings = reminderSettingsRepository.currentSettings
        if (!settings.enabled && !forceNotify) {
            notificationManager.cancelAll()
            return ReminderCheckResult.Disabled
        }

        val now = nowProvider()
        val cars = carRepository.state.value.cars
        val activeAlerts = TrackerAlertEvaluator.evaluate(
            cars = cars,
            now = now,
            includeDueSoon = settings.notifyDueSoon,
        )

        notificationManager.cancelResolved(activeAlerts)
        reminderSettingsRepository.pruneResolved(activeAlerts)

        if (!notificationManager.hasNotificationPermission()) {
            return ReminderCheckResult.PermissionMissing(activeCount = activeAlerts.size)
        }

        val todayEpochDay = LocalDate.from(now).toEpochDay()
        val toDispatch = TrackerAlertEvaluator.selectAlertsToDispatch(
            alerts = activeAlerts,
            previous = reminderSettingsRepository.currentSettings.lastNotified,
            todayEpochDay = todayEpochDay,
            forceNotify = forceNotify,
        )

        if (toDispatch.isNotEmpty()) {
            notificationManager.postAlerts(
                alertsToDispatch = toDispatch,
                allActiveAlerts = activeAlerts,
            )
            reminderSettingsRepository.recordDispatched(
                dispatched = toDispatch,
                activeAlerts = activeAlerts,
                todayEpochDay = todayEpochDay,
            )
        }

        return ReminderCheckResult.Dispatched(
            sentCount = toDispatch.size,
            activeCount = activeAlerts.size,
        )
    }

    /** Immediately dismisses notifications for trackers that have been marked done, updated, or deleted. */
    fun reconcileResolvedNotifications() {
        val cars = carRepository.state.value.cars
        val settings = reminderSettingsRepository.currentSettings
        if (!settings.enabled) {
            notificationManager.cancelAll()
            return
        }
        val activeAlerts = TrackerAlertEvaluator.evaluate(
            cars = cars,
            now = nowProvider(),
            includeDueSoon = settings.notifyDueSoon,
        )
        notificationManager.cancelResolved(activeAlerts)
        reminderSettingsRepository.pruneResolved(activeAlerts)
    }

    companion object {
        const val UNIQUE_WORK_NAME = "car_tracker_periodic_reminders"
        private const val REPEAT_INTERVAL_HOURS = 12L
        private const val FLEX_INTERVAL_HOURS = 2L
    }
}
