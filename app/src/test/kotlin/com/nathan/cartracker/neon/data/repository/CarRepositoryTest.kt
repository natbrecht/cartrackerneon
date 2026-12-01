package com.nathan.cartracker.neon.data.repository

import com.nathan.cartracker.neon.data.storage.KeyValueStorage
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.ui.tracker.TrackerDetailViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class InMemoryKeyValueStorage(
    initial: Map<String, String> = emptyMap(),
) : KeyValueStorage {
    private val map = initial.toMutableMap()
    override fun getString(key: String): String? = synchronized(map) { map[key] }
    override fun putString(key: String, value: String) = synchronized(map) { map[key] = value }
    override fun remove(key: String) = synchronized(map) { map.remove(key); Unit }
}

@OptIn(ExperimentalCoroutinesApi::class)
class CarRepositoryTest {

    private fun serviceWidget(id: String, lastDoneMileage: Int = 1000) = TrackerWidget(
        id = id,
        name = "Tracker $id",
        lastDoneDate = LocalDateTime.of(2026, 1, 1, 0, 0),
        lastDoneMileage = lastDoneMileage,
        isMileageBased = true,
        isTimeBased = false,
        mileageInterval = 10_000,
        timeIntervalDays = 365,
        colorValue = 0xFF2196F3L,
    )

    private fun fuelLog(id: String, mileage: Int) = FuelLog(
        id = id,
        date = LocalDateTime.of(2026, 1, 1, 0, 0),
        mileage = mileage,
        liters = 40.0,
        pricePerLiter = 40.0,
    )

    @Test
    fun `first launch creates demo car and persists it`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryKeyValueStorage()

        val repo = CarRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        assertEquals(1, repo.state.value.cars.size)
        assertEquals("Golf GTI", repo.state.value.activeCar!!.name)
        assertEquals(124_500, repo.state.value.activeCar!!.currentMileage)
        assertEquals(listOf("w-oil", "w-cabin", "w-spark"), repo.state.value.activeCar!!.widgets.map { it.id })
        assertEquals(2, repo.state.value.activeCar!!.fuelLogs.size)

        // Second launch loads saved state
        val repo2 = CarRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo2.awaitLoaded()
        assertEquals(CarRepository.DEFAULT_CAR_ID, repo2.state.value.activeCarId)
    }

    @Test
    fun `car CRUD handles add, rename, mileage, select, and delete fallback`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = CarRepository(InMemoryKeyValueStorage(), ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        repo.addCar("Octavia", 50_000)
        assertEquals(2, repo.state.value.cars.size)
        assertEquals("Octavia", repo.state.value.activeCar!!.name)

        repo.updateCarName(CarRepository.DEFAULT_CAR_ID, "Golf R")
        repo.updateCarMileage(CarRepository.DEFAULT_CAR_ID, 130_000)
        assertEquals("Octavia", repo.state.value.activeCar!!.name)

        repo.selectCar("unknown-id")
        assertEquals("Octavia", repo.state.value.activeCar!!.name)

        repo.selectCar(CarRepository.DEFAULT_CAR_ID)
        assertEquals("Golf R", repo.state.value.activeCar!!.name)
        assertEquals(130_000, repo.state.value.activeCar!!.currentMileage)

        repo.deleteCar(repo.state.value.activeCarId!!)
        assertEquals(1, repo.state.value.cars.size)
        assertEquals("Octavia", repo.state.value.activeCar!!.name)

        repo.deleteCar(repo.state.value.activeCarId!!)
        assertTrue(repo.state.value.cars.isEmpty())
        assertNull(repo.state.value.activeCar)
    }

    @Test
    fun `tracker CRUD, reset, reorder, limit update, and event logging`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val now = LocalDateTime.of(2026, 11, 21, 10, 0)
        val repo = CarRepository(
            storage = InMemoryKeyValueStorage(),
            ioDispatcher = dispatcher,
            nowProvider = { now },
            externalScope = backgroundScope,
        )
        repo.awaitLoaded()

        repo.addTrackerWidget(serviceWidget("t1"))
        assertEquals("t1", repo.state.value.activeCar!!.widgets.last().id)

        repo.updateTrackerWidget(serviceWidget("t1").copy(name = "Brakes"))
        assertEquals("Brakes", repo.state.value.activeCar!!.widgets.last().name)

        repo.deleteTrackerWidget("t1")
        assertFalse(repo.state.value.activeCar!!.widgets.any { it.id == "t1" })

        repo.resetTrackerWidget("w-oil")
        val oil = repo.state.value.activeCar!!.widgets.first { it.id == "w-oil" }
        assertEquals(124_500, oil.lastDoneMileage)
        assertEquals(now, oil.lastDoneDate)

        repo.reorderTrackerWidgets(0, 2)
        assertEquals(listOf("w-cabin", "w-spark", "w-oil"), repo.state.value.activeCar!!.widgets.map { it.id })

        // Limit update raises car odometer if higher
        repo.addTrackerWidget(
            serviceWidget("lim").copy(type = TrackerType.LIMIT, currentValue = 10.0, maxValue = 60.0, unit = "g"),
        )
        repo.updateLimitValue("lim", 25.5, 126_000)
        assertEquals(126_000, repo.state.value.activeCar!!.currentMileage)
        assertEquals(25.5, repo.state.value.activeCar!!.widgets.first { it.id == "lim" }.currentValue!!, 1e-9)

        // Event log raises car odometer if higher
        repo.addTrackerWidget(serviceWidget("ev").copy(type = TrackerType.EVENT))
        repo.logEventOccurrence("ev", EventLog("e1", now, 127_500, 4.0, "Knock"))
        assertEquals(127_500, repo.state.value.activeCar!!.currentMileage)
        assertEquals(1, repo.state.value.activeCar!!.widgets.first { it.id == "ev" }.eventLogs!!.size)

        repo.deleteEventOccurrence("ev", "e1")
        assertTrue(repo.state.value.activeCar!!.widgets.first { it.id == "ev" }.eventLogs!!.isEmpty())
    }

    @Test
    fun `fuel logs stay sorted and updateFuelLog does not touch odometer`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = CarRepository(InMemoryKeyValueStorage(), ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        repo.addFuelLog(fuelLog("a", 124_000))
        assertEquals(listOf(123_800, 124_000, 124_500), repo.state.value.activeCar!!.fuelLogs.map { it.mileage })
        assertEquals(124_500, repo.state.value.activeCar!!.currentMileage)

        repo.addFuelLog(fuelLog("b", 125_000))
        assertEquals("b", repo.state.value.activeCar!!.fuelLogs.last().id)
        assertEquals(125_000, repo.state.value.activeCar!!.currentMileage)

        repo.updateFuelLog(fuelLog("fl-1", 130_000))
        assertEquals("fl-1", repo.state.value.activeCar!!.fuelLogs.last().id)
        assertEquals(125_000, repo.state.value.activeCar!!.currentMileage)

        repo.deleteFuelLog("fl-2")
        assertFalse(repo.state.value.activeCar!!.fuelLogs.any { it.id == "fl-2" })
    }

    @Test
    fun `unreadable stored data is backed up before demo data replaces it`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryKeyValueStorage(mapOf(CarRepository.KEY_CARS to """[{"id": 42}]"""))

        val repo = CarRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        assertEquals("Golf GTI", repo.state.value.activeCar!!.name)
        assertEquals("""[{"id": 42}]""", storage.getString(CarRepository.KEY_CARS_UNREADABLE_BACKUP))
    }

    @Test
    fun `replaceAll sorts out-of-order fuel logs and resolves stale activeCarId`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = CarRepository(InMemoryKeyValueStorage(), ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        repo.replaceAll(
            cars = listOf(
                Car(
                    id = "c1",
                    name = "Fabia",
                    currentMileage = 55_000,
                    widgets = emptyList(),
                    fuelLogs = listOf(fuelLog("f2", 55_000), fuelLog("f1", 54_000)),
                ),
            ),
            activeCarId = "missing-id",
        )
        advanceUntilIdle()

        assertEquals("c1", repo.state.value.activeCarId)
        assertEquals(listOf("f1", "f2"), repo.state.value.activeCar!!.fuelLogs.map { it.id })
    }

    @Test
    fun `TrackerDetailViewModel exposes loaded tracker synchronously on frame zero`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val repo = CarRepository(InMemoryKeyValueStorage(), ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo.awaitLoaded()

        val vm = TrackerDetailViewModel("w-oil", repo)
        val initial = vm.uiState.value
        assertTrue(initial.isLoaded)
        assertTrue(initial.hasCar)
        assertEquals("Engine Oil & Filter", initial.tracker?.name)
    }
}
