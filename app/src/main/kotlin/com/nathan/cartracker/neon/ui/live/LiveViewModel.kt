package com.nathan.cartracker.neon.ui.live

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nathan.cartracker.neon.data.repository.LiveSettingsRepository
import com.nathan.cartracker.neon.domain.model.LiveSettings
import com.nathan.cartracker.neon.obd.DriveSimulator
import com.nathan.cartracker.neon.obd.ObdPoller
import com.nathan.cartracker.neon.obd.ObdState
import com.nathan.cartracker.neon.obd.ObdStatus
import com.nathan.cartracker.neon.obd.ObdTransport
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class LiveStatusTone {
    GOLD,
    GREEN,
    YELLOW,
    NEUTRAL,
}

data class LiveStatusBanner(
    val tone: LiveStatusTone,
    val text: String,
    val canRetry: Boolean = false,
    val openSettingsOnTap: Boolean = false,
)

data class LiveUiState(
    val settings: LiveSettings = LiveSettings(),
    val status: LiveStatusBanner = LiveStatusBanner(LiveStatusTone.NEUTRAL, "Choose your OBD adapter", openSettingsOnTap = true),
)

class LiveViewModel(
    private val liveSettingsRepository: LiveSettingsRepository,
    private val obdTransport: ObdTransport,
) : ViewModel() {

    val engine: LiveGaugeEngine = LiveGaugeEngine(
        loadConfig = liveSettingsRepository.currentSettings.load,
        rpmConfig = liveSettingsRepository.currentSettings.rpm,
        relative = liveSettingsRepository.currentSettings.relative,
        showLabels = false,
    )

    private val _uiState = MutableStateFlow(LiveUiState(settings = liveSettingsRepository.currentSettings))
    val uiState: StateFlow<LiveUiState> = _uiState.asStateFlow()

    private var sourceJob: Job? = null
    private var statusCollectorJob: Job? = null
    private var activeSimulate: Boolean? = null
    private var activeDeviceAddress: String? = null
    private var isForeground: Boolean = true

    init {
        viewModelScope.launch {
            liveSettingsRepository.state.collect { store ->
                applySettings(store.settings)
            }
        }
    }

    fun hasBluetoothPermission(): Boolean = obdTransport.hasPermission()

    /**
     * Keeps OBD/simulator active while the Live screen is started (both full-screen
     * and floating PiP mode) and releases the link when fully stopped in background.
     */
    fun setForeground(foreground: Boolean) {
        if (isForeground == foreground) return
        isForeground = foreground
        if (foreground) {
            restartSource(_uiState.value.settings)
        } else {
            stopSource()
        }
    }

    private fun applySettings(next: LiveSettings) {
        engine.loadConfig = next.load
        engine.rpmConfig = next.rpm
        engine.relative = next.relative

        val sourceChanged = activeSimulate != next.simulate || activeDeviceAddress != next.deviceAddress
        _uiState.update { it.copy(settings = next) }

        if (sourceChanged) {
            activeSimulate = next.simulate
            activeDeviceAddress = next.deviceAddress
            if (isForeground) {
                restartSource(next)
            }
        } else {
            // Refresh banner in case deviceName changed
            refreshIdleOrSimStatus(next)
        }
    }

    fun restartSource(settings: LiveSettings = _uiState.value.settings) {
        stopSource()
        if (!isForeground) return
        when {
            settings.simulate -> {
                _uiState.update {
                    it.copy(status = LiveStatusBanner(LiveStatusTone.GOLD, "Simulator"))
                }
                val sim = DriveSimulator()
                sourceJob = viewModelScope.launch {
                    while (isActive) {
                        val sample = sim.step(0.1)
                        engine.feed(sample.load, sample.rpm)
                        delay(100L)
                    }
                }
            }
            settings.deviceAddress != null -> {
                val poller = ObdPoller(transport = obdTransport)
                val deviceName = settings.deviceName ?: "Adapter"
                statusCollectorJob = viewModelScope.launch {
                    poller.status.collect { obd ->
                        _uiState.update { it.copy(status = mapObdBanner(obd, deviceName)) }
                    }
                }
                sourceJob = viewModelScope.launch {
                    poller.run(settings.deviceAddress) { load, rpm ->
                        engine.feed(load, rpm)
                    }
                }
            }
            else -> {
                _uiState.update {
                    it.copy(
                        status = LiveStatusBanner(
                            tone = LiveStatusTone.NEUTRAL,
                            text = "Choose your OBD adapter",
                            openSettingsOnTap = true,
                        ),
                    )
                }
            }
        }
    }

    private fun refreshIdleOrSimStatus(settings: LiveSettings) {
        if (settings.simulate) {
            _uiState.update { it.copy(status = LiveStatusBanner(LiveStatusTone.GOLD, "Simulator")) }
        } else if (settings.deviceAddress == null) {
            _uiState.update {
                it.copy(
                    status = LiveStatusBanner(
                        tone = LiveStatusTone.NEUTRAL,
                        text = "Choose your OBD adapter",
                        openSettingsOnTap = true,
                    ),
                )
            }
        }
    }

    private fun mapObdBanner(obd: ObdStatus, name: String): LiveStatusBanner = when (obd.state) {
        ObdState.LIVE -> LiveStatusBanner(
            tone = LiveStatusTone.GREEN,
            text = "$name · ${obd.hz.roundToInt()} Hz",
        )
        ObdState.NO_DATA -> LiveStatusBanner(
            tone = LiveStatusTone.YELLOW,
            text = obd.message,
        )
        ObdState.FAILED -> LiveStatusBanner(
            tone = LiveStatusTone.YELLOW,
            text = "${obd.message} · tap to retry",
            canRetry = true,
        )
        ObdState.CONNECTING, ObdState.INITIALIZING -> LiveStatusBanner(
            tone = LiveStatusTone.NEUTRAL,
            text = obd.message,
        )
    }

    private fun stopSource() {
        sourceJob?.cancel()
        sourceJob = null
        statusCollectorJob?.cancel()
        statusCollectorJob = null
    }

    override fun onCleared() {
        stopSource()
        super.onCleared()
    }

    companion object {
        fun factory(
            liveSettingsRepository: LiveSettingsRepository,
            obdTransport: ObdTransport,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                LiveViewModel(liveSettingsRepository, obdTransport) as T
        }
    }
}
