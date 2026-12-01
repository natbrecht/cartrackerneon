package com.nathan.cartracker.neon.domain.model

import java.time.LocalDateTime

/**
 * Full JSON snapshot of all customizable in-app state:
 * vehicles (odometers, maintenance/limit/event trackers, card sizes/order,
 * event logs, fuel logs), the active vehicle selection, and live gauge
 * settings (selected layout, relative mode, simulator flag, OBD adapter,
 * load/RPM gauge zones).
 */
data class AppBackup(
    val version: Int = CURRENT_VERSION,
    val exportedAt: LocalDateTime,
    val cars: List<Car>? = null,
    val activeCarId: String? = null,
    val liveSettings: LiveSettings? = null,
) {
    /** Concise summary shown before overwriting current app data. */
    fun describe(): String {
        val parts = mutableListOf<String>()
        cars?.let { carList ->
            val carCount = carList.size
            val trackerCount = carList.sumOf { it.widgets.size }
            val fuelCount = carList.sumOf { it.fuelLogs.size }
            parts.add(
                "${plural(carCount, "vehicle")}, " +
                    "${plural(trackerCount, "tracker")}, " +
                    plural(fuelCount, "fuel log"),
            )
        }
        liveSettings?.let { settings ->
            val layout = settings.layout
            parts.add("live gauges (${layout.letter} · ${layout.title})")
        }
        return parts.joinToString(" + ")
    }

    companion object {
        const val CURRENT_VERSION = 1

        private fun plural(count: Int, word: String): String =
            "$count $word${if (count == 1) "" else "s"}"

        fun defaultFilename(now: LocalDateTime = LocalDateTime.now()): String {
            val y = now.year.toString().padStart(4, '0')
            val m = now.monthValue.toString().padStart(2, '0')
            val d = now.dayOfMonth.toString().padStart(2, '0')
            return "car-tracker-backup-$y-$m-$d.json"
        }
    }
}
