package com.nathan.cartracker.neon.domain.model

data class Car(
    val id: String,
    val name: String,
    val currentMileage: Int,
    val widgets: List<TrackerWidget>,
    val fuelLogs: List<FuelLog>,
)
