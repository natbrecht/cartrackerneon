package com.nathan.cartracker.neon.data.repository

import com.nathan.cartracker.neon.data.storage.KeyValueStorage
import com.nathan.cartracker.neon.domain.notifications.AlertSeverity
import com.nathan.cartracker.neon.domain.notifications.NotifiedRecord
import com.nathan.cartracker.neon.domain.notifications.TrackerAlert
import com.nathan.cartracker.neon.domain.notifications.TrackerAlertEvaluator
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

data class ReminderSettings(
    val enabled: Boolean = true,
    val notifyDueSoon: Boolean = true,
    val lastNotified: Map<String, NotifiedRecord> = emptyMap(),
)

data class ReminderSettingsStoreState(
    val settings: ReminderSettings = ReminderSettings(),
    val isLoading: Boolean = true,
)

class ReminderSettingsRepository(
    private val storage: KeyValueStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    externalScope: CoroutineScope? = null,
) {
    private val scope = externalScope ?: CoroutineScope(SupervisorJob() + ioDispatcher)
    private val persistMutex = Mutex()
    private val json = Json

    private val _state = MutableStateFlow(ReminderSettingsStoreState())
    val state: StateFlow<ReminderSettingsStoreState> = _state.asStateFlow()

    val currentSettings: ReminderSettings
        get() = _state.value.settings

    private val initialLoadJob: Job = scope.launch { loadInitial() }

    suspend fun awaitLoaded() {
        initialLoadJob.join()
    }

    private suspend fun loadInitial() {
        val loaded = withContext(ioDispatcher) {
            try {
                val raw = storage.getString(KEY_REMINDER_SETTINGS)
                if (raw != null) decode(raw) else ReminderSettings()
            } catch (_: Exception) {
                ReminderSettings()
            }
        }
        synchronized(this) {
            if (_state.value.isLoading) {
                _state.value = ReminderSettingsStoreState(settings = loaded, isLoading = false)
            }
        }
    }

    fun setEnabled(enabled: Boolean) {
        update { it.copy(enabled = enabled) }
    }

    fun setNotifyDueSoon(notifyDueSoon: Boolean) {
        update { it.copy(notifyDueSoon = notifyDueSoon) }
    }

    fun recordDispatched(
        dispatched: List<TrackerAlert>,
        activeAlerts: List<TrackerAlert>,
        todayEpochDay: Long,
    ) {
        update { current ->
            val pruned = TrackerAlertEvaluator.pruneHistory(current.lastNotified, activeAlerts)
                .toMutableMap()
            for (alert in dispatched) {
                pruned[alert.key] = NotifiedRecord(
                    severity = alert.severity,
                    epochDay = todayEpochDay,
                )
            }
            current.copy(lastNotified = pruned)
        }
    }

    fun pruneResolved(activeAlerts: List<TrackerAlert>) {
        update { current ->
            val pruned = TrackerAlertEvaluator.pruneHistory(current.lastNotified, activeAlerts)
            if (pruned == current.lastNotified) return@update current
            current.copy(lastNotified = pruned)
        }
    }

    private fun update(transform: (ReminderSettings) -> ReminderSettings) {
        synchronized(this) {
            val current = _state.value.settings
            val next = transform(current)
            if (next == current && !_state.value.isLoading) return
            _state.value = ReminderSettingsStoreState(settings = next, isLoading = false)
        }
        scope.launch {
            persistMutex.withLock {
                val latest = _state.value.settings
                withContext(ioDispatcher) {
                    runCatching {
                        storage.putString(KEY_REMINDER_SETTINGS, encode(latest))
                    }
                }
            }
        }
    }

    private fun encode(settings: ReminderSettings): String {
        val obj = buildJsonObject {
            put("enabled", settings.enabled)
            put("notifyDueSoon", settings.notifyDueSoon)
            put(
                "lastNotified",
                buildJsonObject {
                    for ((key, record) in settings.lastNotified) {
                        put(
                            key,
                            buildJsonObject {
                                put("severity", record.severity.wireValue)
                                put("epochDay", record.epochDay)
                            },
                        )
                    }
                },
            )
        }
        return json.encodeToString(JsonElement.serializer(), obj)
    }

    private fun decode(raw: String): ReminderSettings {
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return ReminderSettings()
        val enabled = (root["enabled"] as? JsonPrimitive)?.booleanOrNull ?: true
        val notifyDueSoon = (root["notifyDueSoon"] as? JsonPrimitive)?.booleanOrNull ?: true
        val historyObj = root["lastNotified"] as? JsonObject
        val history = LinkedHashMap<String, NotifiedRecord>()
        if (historyObj != null) {
            for ((key, value) in historyObj) {
                val entry = value as? JsonObject ?: continue
                val sev = AlertSeverity.fromWire((entry["severity"] as? JsonPrimitive)?.content)
                val day = (entry["epochDay"] as? JsonPrimitive)?.longOrNull
                if (sev != null && day != null) {
                    history[key] = NotifiedRecord(severity = sev, epochDay = day)
                }
            }
        }
        return ReminderSettings(
            enabled = enabled,
            notifyDueSoon = notifyDueSoon,
            lastNotified = history,
        )
    }

    companion object {
        const val KEY_REMINDER_SETTINGS = "reminder_settings_v1"
    }
}
