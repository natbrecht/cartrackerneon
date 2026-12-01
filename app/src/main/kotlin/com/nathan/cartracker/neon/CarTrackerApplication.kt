package com.nathan.cartracker.neon

import android.app.Application
import com.nathan.cartracker.neon.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class CarTrackerApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.reminderNotificationManager.ensureChannels()

        appScope.launch {
            container.reminderSettingsRepository.awaitLoaded()
            container.reminderScheduler.syncPeriodicSchedule(
                enabled = container.reminderSettingsRepository.currentSettings.enabled,
            )

            // Whenever trackers or vehicles change, immediately dismiss any resolved notifications.
            container.carRepository.awaitLoaded()
            container.carRepository.state
                .drop(1)
                .collect {
                    container.reminderScheduler.reconcileResolvedNotifications()
                }
        }
    }
}
