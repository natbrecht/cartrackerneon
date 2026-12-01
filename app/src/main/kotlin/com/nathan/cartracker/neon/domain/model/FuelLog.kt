package com.nathan.cartracker.neon.domain.model

import java.time.LocalDateTime

data class FuelLog(
    val id: String,
    val date: LocalDateTime,
    val mileage: Int,
    val liters: Double,
    val pricePerLiter: Double,
    val isFullTank: Boolean = true,
) {
    val totalCost: Double
        get() = liters * pricePerLiter
}
