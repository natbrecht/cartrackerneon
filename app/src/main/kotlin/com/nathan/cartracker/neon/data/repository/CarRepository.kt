package com.nathan.cartracker.neon.data.repository

import com.nathan.cartracker.neon.data.storage.KeyValueStorage
import com.nathan.cartracker.neon.domain.backup.BackupJsonCodec
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.TrackerWidget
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
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

data class CarStoreState(
    val cars: List<Car> = emptyList(),
    val activeCarId: String? = null,
    val isLoading: Boolean = true,
) {
    val activeCar: Car?
        get() {
            if (activeCarId == null || cars.isEmpty()) return null
            return cars.firstOrNull { it.id == activeCarId } ?: cars.first()
        }
}

class CarRepository(
    private val storage: KeyValueStorage,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowProvider: () -> LocalDateTime = { LocalDateTime.now() },
    externalScope: CoroutineScope? = null,
) {
    private val scope = externalScope ?: CoroutineScope(SupervisorJob() + ioDispatcher)
    private val persistMutex = Mutex()
    private val lastGeneratedId = AtomicLong(0L)

    private val _state = MutableStateFlow(CarStoreState())
    val state: StateFlow<CarStoreState> = _state.asStateFlow()

    private val initialLoadJob: Job = scope.launch { loadInitial() }

    suspend fun awaitLoaded() {
        initialLoadJob.join()
    }

    fun nextId(): String {
        while (true) {
            val prev = lastGeneratedId.get()
            val candidate = max(System.currentTimeMillis(), prev + 1L)
            if (lastGeneratedId.compareAndSet(prev, candidate)) {
                return candidate.toString()
            }
        }
    }

    private suspend fun loadInitial() {
        val loaded = withContext(ioDispatcher) {
            try {
                val carsJson = storage.getString(KEY_CARS)
                val storedActiveId = storage.getString(KEY_ACTIVE_CAR)
                if (carsJson != null) {
                    val decoded = BackupJsonCodec.decodeCars(carsJson).map { car ->
                        car.copy(fuelLogs = sortedByMileage(car.fuelLogs))
                    }
                    val resolvedActive = if (decoded.any { it.id == storedActiveId }) {
                        storedActiveId
                    } else {
                        decoded.firstOrNull()?.id
                    }
                    CarStoreState(cars = decoded, activeCarId = resolvedActive, isLoading = false)
                } else {
                    val defaults = createDefaultState()
                    persistSnapshot(defaults.cars, defaults.activeCarId)
                    defaults
                }
            } catch (_: Exception) {
                backupUnreadableData()
                val defaults = createDefaultState()
                persistSnapshot(defaults.cars, defaults.activeCarId)
                defaults
            }
        }
        // Only apply loaded state if no local write has already superseded it (e.g. restore).
        synchronized(this) {
            if (_state.value.isLoading) {
                _state.value = loaded
            }
        }
    }

    private fun backupUnreadableData() {
        runCatching {
            val raw = storage.getString(KEY_CARS)
            if (raw != null) {
                storage.putString(KEY_CARS_UNREADABLE_BACKUP, raw)
            }
        }
    }

    private fun createDefaultState(): CarStoreState {
        val now = nowProvider()
        val defaultWidgets = listOf(
            TrackerWidget(
                id = "w-oil",
                name = "Engine Oil & Filter",
                lastDoneDate = now.minusDays(90),
                lastDoneMileage = 120_000,
                isMileageBased = true,
                isTimeBased = true,
                mileageInterval = 10_000,
                timeIntervalDays = 365,
                colorValue = 0xFFE57373L,
            ),
            TrackerWidget(
                id = "w-cabin",
                name = "Cabin Air Filter",
                lastDoneDate = now.minusDays(180),
                lastDoneMileage = 115_000,
                isMileageBased = true,
                isTimeBased = false,
                mileageInterval = 20_000,
                timeIntervalDays = 365,
                colorValue = 0xFF81C784L,
            ),
            TrackerWidget(
                id = "w-spark",
                name = "Spark Plugs",
                lastDoneDate = now.minusDays(365),
                lastDoneMileage = 100_000,
                isMileageBased = true,
                isTimeBased = true,
                mileageInterval = 60_000,
                timeIntervalDays = 1095,
                colorValue = 0xFF64B5F6L,
            ),
        )

        val defaultFuelLogs = listOf(
            FuelLog(
                id = "fl-1",
                date = now.minusDays(10),
                mileage = 123_800,
                liters = 45.0,
                pricePerLiter = 38.50,
            ),
            FuelLog(
                id = "fl-2",
                date = now.minusDays(2),
                mileage = 124_500,
                liters = 47.0,
                pricePerLiter = 39.20,
            ),
        )

        val defaultCar = Car(
            id = DEFAULT_CAR_ID,
            name = "Golf GTI",
            currentMileage = 124_500,
            widgets = defaultWidgets,
            fuelLogs = defaultFuelLogs,
        )

        return CarStoreState(
            cars = listOf(defaultCar),
            activeCarId = DEFAULT_CAR_ID,
            isLoading = false,
        )
    }

    private fun persistSnapshot(cars: List<Car>, activeCarId: String?) {
        runCatching {
            val encoded = BackupJsonCodec.encodeCars(cars)
            storage.putString(KEY_CARS, encoded)
            if (activeCarId != null) {
                storage.putString(KEY_ACTIVE_CAR, activeCarId)
            } else {
                storage.remove(KEY_ACTIVE_CAR)
            }
        }
    }

    private fun mutate(transform: (CarStoreState) -> CarStoreState?) {
        val next = synchronized(this) {
            val current = _state.value
            val updated = transform(current) ?: return
            _state.value = updated
            updated
        }
        scope.launch {
            persistMutex.withLock {
                // Always persist the latest state to prevent stale overwrites.
                val latest = _state.value
                withContext(ioDispatcher) {
                    persistSnapshot(latest.cars, latest.activeCarId)
                }
            }
        }
    }

    private fun updateCar(carId: String?, transform: (Car) -> Car) {
        if (carId == null) return
        mutate { current ->
            val index = current.cars.indexOfFirst { it.id == carId }
            if (index == -1) return@mutate null
            val updatedCars = current.cars.toMutableList()
            updatedCars[index] = transform(updatedCars[index])
            current.copy(cars = updatedCars)
        }
    }

    private fun updateActiveCar(transform: (Car) -> Car) {
        mutate { current ->
            val activeId = current.activeCarId ?: return@mutate null
            val index = current.cars.indexOfFirst { it.id == activeId }
            if (index == -1) return@mutate null
            val updatedCars = current.cars.toMutableList()
            updatedCars[index] = transform(updatedCars[index])
            current.copy(cars = updatedCars)
        }
    }

    private fun updateActiveWidget(
        widgetId: String,
        transform: (TrackerWidget, Car) -> TrackerWidget,
    ) {
        mutate { current ->
            val activeId = current.activeCarId ?: return@mutate null
            val carIndex = current.cars.indexOfFirst { it.id == activeId }
            if (carIndex == -1) return@mutate null
            val car = current.cars[carIndex]
            val widgetIndex = car.widgets.indexOfFirst { it.id == widgetId }
            if (widgetIndex == -1) return@mutate null

            val updatedWidgets = car.widgets.toMutableList()
            updatedWidgets[widgetIndex] = transform(updatedWidgets[widgetIndex], car)
            val updatedCars = current.cars.toMutableList()
            updatedCars[carIndex] = car.copy(widgets = updatedWidgets)
            current.copy(cars = updatedCars)
        }
    }

    // --- Car CRUD ---

    fun addCar(name: String, currentMileage: Int) {
        val newCar = Car(
            id = nextId(),
            name = name,
            currentMileage = currentMileage,
            widgets = emptyList(),
            fuelLogs = emptyList(),
        )
        mutate { current ->
            current.copy(
                cars = current.cars + newCar,
                activeCarId = newCar.id,
                isLoading = false,
            )
        }
    }

    fun updateCarMileage(carId: String, newMileage: Int) {
        updateCar(carId) { it.copy(currentMileage = newMileage) }
    }

    fun updateCarName(carId: String, newName: String) {
        updateCar(carId) { it.copy(name = newName) }
    }

    fun selectCar(carId: String) {
        mutate { current ->
            if (current.cars.none { it.id == carId }) return@mutate null
            current.copy(activeCarId = carId)
        }
    }

    fun deleteCar(carId: String) {
        mutate { current ->
            val remaining = current.cars.filterNot { it.id == carId }
            if (remaining.size == current.cars.size) return@mutate null
            val nextActive = if (current.activeCarId == carId) {
                remaining.firstOrNull()?.id
            } else {
                current.activeCarId
            }
            current.copy(cars = remaining, activeCarId = nextActive)
        }
    }

    // --- Tracker Widget CRUD (Active Car) ---

    fun addTrackerWidget(widget: TrackerWidget) {
        updateActiveCar { car -> car.copy(widgets = car.widgets + widget) }
    }

    fun updateTrackerWidget(updatedWidget: TrackerWidget) {
        updateActiveWidget(updatedWidget.id) { _, _ -> updatedWidget }
    }

    fun deleteTrackerWidget(widgetId: String) {
        updateActiveCar { car ->
            car.copy(widgets = car.widgets.filterNot { it.id == widgetId })
        }
    }

    /** Marks a tracker as done today at the car's current odometer. */
    fun resetTrackerWidget(widgetId: String, now: LocalDateTime = nowProvider()) {
        updateActiveWidget(widgetId) { widget, car ->
            widget.copy(
                lastDoneDate = now,
                lastDoneMileage = car.currentMileage,
            )
        }
    }

    fun reorderTrackerWidgets(oldIndex: Int, newIndex: Int) {
        updateActiveCar { car ->
            if (oldIndex !in car.widgets.indices || newIndex !in car.widgets.indices || oldIndex == newIndex) {
                return@updateActiveCar car
            }
            val list = car.widgets.toMutableList()
            val moved = list.removeAt(oldIndex)
            list.add(newIndex, moved)
            car.copy(widgets = list)
        }
    }

    /** Updates a limit tracker's measured value and raises the car's odometer if higher. */
    fun updateLimitValue(
        widgetId: String,
        newValue: Double,
        odometer: Int,
        now: LocalDateTime = nowProvider(),
    ) {
        mutate { current ->
            val activeId = current.activeCarId ?: return@mutate null
            val carIndex = current.cars.indexOfFirst { it.id == activeId }
            if (carIndex == -1) return@mutate null
            val car = current.cars[carIndex]
            val widgetIndex = car.widgets.indexOfFirst { it.id == widgetId }
            if (widgetIndex == -1) return@mutate null

            val updatedWidgets = car.widgets.toMutableList()
            updatedWidgets[widgetIndex] = updatedWidgets[widgetIndex].copy(
                currentValue = newValue,
                lastDoneDate = now,
                lastDoneMileage = odometer,
            )
            val updatedCars = current.cars.toMutableList()
            updatedCars[carIndex] = car.copy(
                widgets = updatedWidgets,
                currentMileage = max(car.currentMileage, odometer),
            )
            current.copy(cars = updatedCars)
        }
    }

    /** Logs an event occurrence and raises the car's odometer if higher. */
    fun logEventOccurrence(widgetId: String, eventLog: EventLog) {
        mutate { current ->
            val activeId = current.activeCarId ?: return@mutate null
            val carIndex = current.cars.indexOfFirst { it.id == activeId }
            if (carIndex == -1) return@mutate null
            val car = current.cars[carIndex]
            val widgetIndex = car.widgets.indexOfFirst { it.id == widgetId }
            if (widgetIndex == -1) return@mutate null

            val widget = car.widgets[widgetIndex]
            val updatedWidgets = car.widgets.toMutableList()
            updatedWidgets[widgetIndex] = widget.copy(
                eventLogs = (widget.eventLogs ?: emptyList()) + eventLog,
            )
            val updatedCars = current.cars.toMutableList()
            updatedCars[carIndex] = car.copy(
                widgets = updatedWidgets,
                currentMileage = max(car.currentMileage, eventLog.mileage),
            )
            current.copy(cars = updatedCars)
        }
    }

    fun deleteEventOccurrence(widgetId: String, eventLogId: String) {
        updateActiveWidget(widgetId) { widget, _ ->
            widget.copy(
                eventLogs = (widget.eventLogs ?: emptyList()).filterNot { it.id == eventLogId },
            )
        }
    }

    // --- Fuel Logs CRUD (kept sorted ascending by mileage) ---

    /** Adds a refuel; also raises the car's odometer if the refuel is newer. */
    fun addFuelLog(log: FuelLog) {
        updateActiveCar { car ->
            car.copy(
                fuelLogs = sortedByMileage(car.fuelLogs + log),
                currentMileage = max(car.currentMileage, log.mileage),
            )
        }
    }

    fun deleteFuelLog(logId: String) {
        updateActiveCar { car ->
            car.copy(fuelLogs = car.fuelLogs.filterNot { it.id == logId })
        }
    }

    /** Updates a fuel log and re-sorts; does not alter the car's odometer. */
    fun updateFuelLog(updatedLog: FuelLog) {
        mutate { current ->
            val activeId = current.activeCarId ?: return@mutate null
            val carIndex = current.cars.indexOfFirst { it.id == activeId }
            if (carIndex == -1) return@mutate null
            val car = current.cars[carIndex]
            val logIndex = car.fuelLogs.indexOfFirst { it.id == updatedLog.id }
            if (logIndex == -1) return@mutate null

            val updatedLogs = car.fuelLogs.toMutableList()
            updatedLogs[logIndex] = updatedLog
            val updatedCars = current.cars.toMutableList()
            updatedCars[carIndex] = car.copy(fuelLogs = sortedByMileage(updatedLogs))
            current.copy(cars = updatedCars)
        }
    }

    /** Replaces all vehicles and the active selection (used when restoring a backup). */
    suspend fun replaceAll(cars: List<Car>, activeCarId: String?) {
        val normalized = cars.map { car ->
            car.copy(fuelLogs = sortedByMileage(car.fuelLogs))
        }
        val resolvedActive = if (normalized.any { it.id == activeCarId }) {
            activeCarId
        } else {
            normalized.firstOrNull()?.id
        }
        val next = CarStoreState(
            cars = normalized,
            activeCarId = resolvedActive,
            isLoading = false,
        )
        synchronized(this) {
            _state.value = next
        }
        persistMutex.withLock {
            withContext(ioDispatcher) {
                persistSnapshot(next.cars, next.activeCarId)
            }
        }
    }

    companion object {
        const val KEY_CARS = "cars_data"
        const val KEY_ACTIVE_CAR = "active_car_id"
        const val KEY_CARS_UNREADABLE_BACKUP = "cars_data_unreadable_backup"
        const val DEFAULT_CAR_ID = "default-car-1"

        private fun sortedByMileage(logs: List<FuelLog>): List<FuelLog> =
            logs.sortedWith(compareBy<FuelLog>({ it.mileage }, { it.date }))
    }
}
