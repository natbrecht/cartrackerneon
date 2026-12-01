package com.nathan.cartracker.neon.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nathan.cartracker.neon.CarTrackerApplication

/**
 * Periodic WorkManager job that inspects all saved vehicles and posts reminder
 * notifications for overdue or upcoming maintenance and limit trackers.
 */
class TrackerReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? CarTrackerApplication ?: return Result.success()
        app.container.reminderScheduler.runCheck(forceNotify = false)
        return Result.success()
    }
}
