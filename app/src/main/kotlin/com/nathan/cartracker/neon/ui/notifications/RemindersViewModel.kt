package com.nathan.cartracker.neon.ui.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.data.repository.ReminderSettings
import com.nathan.cartracker.neon.data.repository.ReminderSettingsRepository
import com.nathan.cartracker.neon.domain.notifications.AlertSeverity
import com.nathan.cartracker.neon.domain.notifications.TrackerAlert
import com.nathan.cartracker.neon.domain.notifications.TrackerAlertEvaluator
import com.nathan.cartracker.neon.notifications.ReminderCheckResult
import com.nathan.cartracker.neon.notifications.ReminderNotificationManager
import com.nathan.cartracker.neon.notifications.ReminderScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RemindersUiState(
    val settings: ReminderSettings = ReminderSettings(),
    val alerts: List<TrackerAlert> = emptyList(),
    val hasPermission: Boolean = true,
) {
    val overdueCount: Int
        get() = alerts.count { it.severity == AlertSeverity.OVERDUE }
}

data class ReminderFeedback(
    val message: String,
    val isError: Boolean = false,
)

class RemindersViewModel(
    private val carRepository: CarRepository,
    private val reminderSettingsRepository: ReminderSettingsRepository,
    private val reminderScheduler: ReminderScheduler,
    private val notificationManager: ReminderNotificationManager,
) : ViewModel() {

    private val permissionGranted = MutableStateFlow(notificationManager.hasNotificationPermission())

    private val _feedback = MutableSharedFlow<ReminderFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<ReminderFeedback> = _feedback.asSharedFlow()

    val uiState: StateFlow<RemindersUiState> = combine(
        carRepository.state,
        reminderSettingsRepository.state,
        permissionGranted,
    ) { carStore, reminderStore, hasPerm ->
        val settings = reminderStore.settings
        val alerts = TrackerAlertEvaluator.evaluate(
            cars = carStore.cars,
            includeDueSoon = settings.notifyDueSoon,
        )
        RemindersUiState(
            settings = settings,
            alerts = alerts,
            hasPermission = hasPerm,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RemindersUiState(
            settings = reminderSettingsRepository.currentSettings,
            alerts = TrackerAlertEvaluator.evaluate(
                cars = carRepository.state.value.cars,
                includeDueSoon = reminderSettingsRepository.currentSettings.notifyDueSoon,
            ),
            hasPermission = permissionGranted.value,
        ),
    )

    fun refreshPermission() {
        permissionGranted.value = notificationManager.hasNotificationPermission()
    }

    fun setEnabled(enabled: Boolean) {
        reminderSettingsRepository.setEnabled(enabled)
        reminderScheduler.syncPeriodicSchedule(enabled)
    }

    fun setNotifyDueSoon(notifyDueSoon: Boolean) {
        reminderSettingsRepository.setNotifyDueSoon(notifyDueSoon)
        viewModelScope.launch {
            reminderScheduler.reconcileResolvedNotifications()
        }
    }

    fun checkAndNotifyNow() {
        viewModelScope.launch {
            refreshPermission()
            when (val result = reminderScheduler.runCheck(forceNotify = true)) {
                ReminderCheckResult.Disabled -> {
                    _feedback.tryEmit(ReminderFeedback("Background reminders are disabled.", isError = true))
                }
                is ReminderCheckResult.PermissionMissing -> {
                    _feedback.tryEmit(
                        ReminderFeedback(
                            "Allow notifications first to send reminder alerts.",
                            isError = true,
                        ),
                    )
                }
                is ReminderCheckResult.Dispatched -> {
                    val msg = when {
                        result.sentCount > 0 ->
                            "Sent ${result.sentCount} reminder notification${if (result.sentCount == 1) "" else "s"}."
                        else -> "All tracked items across your vehicles are healthy!"
                    }
                    _feedback.tryEmit(ReminderFeedback(msg))
                }
            }
        }
    }

    companion object {
        fun factory(
            carRepository: CarRepository,
            reminderSettingsRepository: ReminderSettingsRepository,
            reminderScheduler: ReminderScheduler,
            notificationManager: ReminderNotificationManager,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                RemindersViewModel(
                    carRepository = carRepository,
                    reminderSettingsRepository = reminderSettingsRepository,
                    reminderScheduler = reminderScheduler,
                    notificationManager = notificationManager,
                ) as T
        }
    }
}
