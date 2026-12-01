package com.nathan.cartracker.neon.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data class TrackerDetailRoute(val trackerId: String) : NavKey

@Serializable
data class AddEditTrackerRoute(val trackerId: String? = null) : NavKey

@Serializable
data object FuelLogsRoute : NavKey

@Serializable
data class AddEditFuelLogRoute(val fuelLogId: String? = null) : NavKey

@Serializable
data object LiveRoute : NavKey

@Serializable
data object LiveSettingsRoute : NavKey
