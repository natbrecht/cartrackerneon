package com.nathan.cartracker.neon.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.LiveSettingsRepository
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.domain.model.LiveSettings
import com.nathan.cartracker.neon.obd.BtDevice
import com.nathan.cartracker.neon.obd.ObdTransport
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LiveSettingsViewModel(
    private val liveSettingsRepository: LiveSettingsRepository,
    private val obdTransport: ObdTransport,
) : ViewModel() {

    val settings: StateFlow<LiveSettings> = liveSettingsRepository.state
        .map { it.settings }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = liveSettingsRepository.currentSettings,
        )

    fun hasBluetoothPermission(): Boolean = obdTransport.hasPermission()

    fun loadBondedDevicesSorted(): Result<List<BtDevice>> =
        obdTransport.bondedDevices().map { list ->
            list.sortedByDescending { if (it.looksLikeObd) 1 else 0 }
        }

    fun selectLayout(layout: LiveLayout) {
        save(settings.value.copy(layout = layout))
    }

    fun setRelative(relative: Boolean) {
        save(settings.value.copy(relative = relative))
    }

    fun setSimulate(simulate: Boolean) {
        save(settings.value.copy(simulate = simulate))
    }

    fun updateLoadConfig(config: GaugeConfig) {
        if (config.isValid) save(settings.value.copy(load = config))
    }

    fun updateRpmConfig(config: GaugeConfig) {
        if (config.isValid) save(settings.value.copy(rpm = config))
    }

    fun resetZonesToDefaults() {
        save(
            settings.value.copy(
                load = GaugeConfig.DefaultLoad,
                rpm = GaugeConfig.DefaultRpm,
            ),
        )
    }

    fun selectAdapter(device: BtDevice) {
        save(
            settings.value.copy(
                deviceAddress = device.address,
                deviceName = device.name,
                simulate = false,
            ),
        )
    }

    private fun save(next: LiveSettings) {
        viewModelScope.launch {
            liveSettingsRepository.update(next)
        }
    }

    companion object {
        fun factory(
            liveSettingsRepository: LiveSettingsRepository,
            obdTransport: ObdTransport,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LiveSettingsViewModel(liveSettingsRepository, obdTransport) as T
        }
    }
}
