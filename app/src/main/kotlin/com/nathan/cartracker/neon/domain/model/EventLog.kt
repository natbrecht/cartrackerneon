package com.nathan.cartracker.neon.domain.model

import java.time.LocalDateTime

data class EventLog(
    val id: String,
    val date: LocalDateTime,
    val mileage: Int,
    val severity: Double, // 1.0 to 5.0
    val notes: String,
)
