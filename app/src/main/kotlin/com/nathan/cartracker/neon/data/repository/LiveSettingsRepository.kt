package com.nathan.cartracker.neon.data.repository

import com.nathan.cartracker.neon.data.storage.KeyValueStorage
import com.nathan.cartracker.neon.domain.backup.BackupJsonCodec
import com.nathan.cartracker.neon.domain.model.LiveSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class LiveSettingsState(
    val settings: LiveSettings = LiveSettings(),
    val isLoaded: Boolean = false,
)

class LiveSettingsRepository(
    private val storage: KeyValueStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    externalScope: CoroutineScope? = null,
) {
    private val scope = externalScope ?: CoroutineScope(SupervisorJob() + ioDispatcher)
    private val persistMutex = Mutex()
    private var hasLocalUpdate = false

    private val _state = MutableStateFlow(LiveSettingsState())
    val state: StateFlow<LiveSettingsState> = _state.asStateFlow()

    val currentSettings: LiveSettings
        get() = _state.value.settings

    private val initialLoadJob: Job = scope.launch { loadInitial() }

    suspend fun awaitLoaded() {
        initialLoadJob.join()
    }

    private suspend fun loadInitial() {
        val loaded = withContext(ioDispatcher) {
            runCatching {
                val raw = storage.getString(KEY_LIVE_SETTINGS)
                if (raw != null) BackupJsonCodec.decodeLiveSettings(raw) else LiveSettings()
            }.getOrDefault(LiveSettings())
        }
        synchronized(this) {
            if (!hasLocalUpdate) {
                _state.value = LiveSettingsState(settings = loaded, isLoaded = true)
            }
        }
    }

    suspend fun update(settings: LiveSettings) {
        synchronized(this) {
            hasLocalUpdate = true
            _state.value = LiveSettingsState(settings = settings, isLoaded = true)
        }
        persistMutex.withLock {
            val latest = _state.value.settings
            withContext(ioDispatcher) {
                runCatching {
                    storage.putString(KEY_LIVE_SETTINGS, BackupJsonCodec.encodeLiveSettings(latest))
                }
            }
        }
    }

    companion object {
        const val KEY_LIVE_SETTINGS = "live_settings"
    }
}
