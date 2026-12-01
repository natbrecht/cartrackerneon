package com.nathan.cartracker.neon.domain.model

import java.time.LocalDateTime

enum class TrackerType(val wireValue: String) {
    SERVICE("service"),
    LIMIT("limit"),
    EVENT("event");

    companion object {
        fun fromWire(value: String?): TrackerType =
            entries.firstOrNull { it.wireValue == value } ?: SERVICE
    }
}

enum class CardWidth(val wireValue: String) {
    HALF("half"),
    FULL("full");

    companion object {
        fun fromWire(value: String?): CardWidth =
            entries.firstOrNull { it.wireValue == value } ?: HALF
    }
}

enum class CardHeight(val wireValue: String) {
    SMALLEST("smallest"),
    FULL("full");

    companion object {
        fun fromWire(value: String?): CardHeight =
            entries.firstOrNull { it.wireValue == value } ?: FULL
    }
}

data class TrackerWidget(
    val id: String,
    val name: String,
    val lastDoneDate: LocalDateTime,
    val lastDoneMileage: Int,
    val isMileageBased: Boolean,
    val isTimeBased: Boolean,
    val mileageInterval: Int,
    val timeIntervalDays: Int,
    val colorValue: Long = DEFAULT_COLOR_VALUE,
    val widthType: CardWidth = CardWidth.HALF,
    val heightType: CardHeight = CardHeight.FULL,
    val type: TrackerType = TrackerType.SERVICE,
    val currentValue: Double? = null,
    val maxValue: Double? = null,
    val unit: String? = null,
    val reminderDays: Int? = null,
    val eventLogs: List<EventLog>? = null,
) {
    val targetMileage: Int
        get() = lastDoneMileage + mileageInterval

    val targetDate: LocalDateTime
        get() = lastDoneDate.plusDays(timeIntervalDays.toLong())

    companion object {
        const val DEFAULT_COLOR_VALUE: Long = 0xFF2196F3L
    }
}
