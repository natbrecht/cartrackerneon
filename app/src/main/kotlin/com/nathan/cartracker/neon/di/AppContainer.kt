package com.nathan.cartracker.neon.di

import android.content.Context
import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.data.repository.LiveSettingsRepository
import com.nathan.cartracker.neon.data.repository.ReminderSettingsRepository
import com.nathan.cartracker.neon.data.storage.SharedPrefsStorage
import com.nathan.cartracker.neon.notifications.ReminderNotificationManager
import com.nathan.cartracker.neon.notifications.ReminderScheduler
import com.nathan.cartracker.neon.obd.AndroidBluetoothTransport
import com.nathan.cartracker.neon.obd.ObdTransport

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val storage = SharedPrefsStorage(appContext)

    val carRepository: CarRepository = CarRepository(storage = storage)
    val liveSettingsRepository: LiveSettingsRepository = LiveSettingsRepository(storage = storage)
    val reminderSettingsRepository: ReminderSettingsRepository =
        ReminderSettingsRepository(storage = storage)
    val obdTransport: ObdTransport = AndroidBluetoothTransport(context = appContext)

    val reminderNotificationManager: ReminderNotificationManager =
        ReminderNotificationManager(context = appContext)
    val reminderScheduler: ReminderScheduler = ReminderScheduler(
        appContext = appContext,
        carRepository = carRepository,
        reminderSettingsRepository = reminderSettingsRepository,
        notificationManager = reminderNotificationManager,
    )
}
