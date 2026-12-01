package com.nathan.cartracker.neon.domain.model

data class LiveSettings(
    val layout: LiveLayout = LiveLayout.G,
    val relative: Boolean = false,
    val simulate: Boolean = false,
    val deviceAddress: String? = null,
    val deviceName: String? = null,
    val load: GaugeConfig = GaugeConfig.DefaultLoad,
    val rpm: GaugeConfig = GaugeConfig.DefaultRpm,
)
