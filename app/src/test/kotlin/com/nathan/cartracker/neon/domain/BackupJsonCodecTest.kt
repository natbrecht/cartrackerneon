package com.nathan.cartracker.neon.domain

import com.nathan.cartracker.neon.data.repository.CarRepository
import com.nathan.cartracker.neon.data.repository.InMemoryKeyValueStorage
import com.nathan.cartracker.neon.data.repository.LiveSettingsRepository
import com.nathan.cartracker.neon.domain.backup.BackupJsonCodec
import com.nathan.cartracker.neon.domain.backup.BackupParseException
import com.nathan.cartracker.neon.domain.model.AppBackup
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.domain.model.LiveSettings
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class BackupJsonCodecTest {

    @Test
    fun `full export and import round-trips all vehicles, trackers, fuel logs, and live settings`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage1 = InMemoryKeyValueStorage()
        val cars1 = CarRepository(storage1, ioDispatcher = dispatcher, externalScope = backgroundScope)
        val live1 = LiveSettingsRepository(storage1, ioDispatcher = dispatcher, externalScope = backgroundScope)
        cars1.awaitLoaded()
        live1.awaitLoaded()

        cars1.addCar("Octavia RS", 88_400)
        cars1.addTrackerWidget(
            TrackerWidget(
                id = "t-service",
                name = "DSG Oil",
                lastDoneDate = LocalDateTime.of(2026, 2, 14, 0, 0),
                lastDoneMileage = 60_000,
                isMileageBased = true,
                isTimeBased = true,
                mileageInterval = 60_000,
                timeIntervalDays = 1095,
                colorValue = 0xFF2196F3L,
                widthType = CardWidth.FULL,
                heightType = CardHeight.SMALLEST,
                type = TrackerType.SERVICE,
            ),
        )
        cars1.addTrackerWidget(
            TrackerWidget(
                id = "t-limit",
                name = "DPF Ash",
                lastDoneDate = LocalDateTime.of(2026, 5, 1, 0, 0),
                lastDoneMileage = 85_000,
                isMileageBased = false,
                isTimeBased = false,
                mileageInterval = 0,
                timeIntervalDays = 0,
                colorValue = 0xFFFFC72CL,
                widthType = CardWidth.HALF,
                heightType = CardHeight.FULL,
                type = TrackerType.LIMIT,
                currentValue = 41.5,
                maxValue = 70.0,
                unit = "g",
                reminderDays = 45,
            ),
        )
        cars1.addTrackerWidget(
            TrackerWidget(
                id = "t-event",
                name = "Cold Start",
                lastDoneDate = LocalDateTime.of(2026, 6, 10, 0, 0),
                lastDoneMileage = 0,
                isMileageBased = false,
                isTimeBased = false,
                mileageInterval = 0,
                timeIntervalDays = 0,
                colorValue = 0xFFEF4444L,
                widthType = CardWidth.FULL,
                heightType = CardHeight.FULL,
                type = TrackerType.EVENT,
                eventLogs = listOf(
                    EventLog(
                        id = "e1",
                        date = LocalDateTime.of(2026, 6, 1, 0, 0),
                        mileage = 87_000,
                        severity = 3.0,
                        notes = "Slight rattle",
                    ),
                ),
            ),
        )
        cars1.addFuelLog(
            FuelLog(
                id = "f-1",
                date = LocalDateTime.of(2026, 6, 5, 0, 0),
                mileage = 88_000,
                liters = 48.2,
                pricePerLiter = 37.9,
            ),
        )
        cars1.addFuelLog(
            FuelLog(
                id = "f-2",
                date = LocalDateTime.of(2026, 6, 12, 0, 0),
                mileage = 88_650,
                liters = 44.5,
                pricePerLiter = 38.4,
                isFullTank = false,
            ),
        )

        val customLive = LiveSettings(
            layout = LiveLayout.K,
            relative = true,
            simulate = true,
            deviceAddress = "AA:BB:CC:DD:EE:FF",
            deviceName = "Vgate iCar 2",
            load = GaugeConfig.DefaultLoad.copy(
                min = 50.0,
                max = 98.0,
                yellowLow = 65.0,
                greenLow = 72.0,
                greenHigh = 84.0,
                yellowHigh = 92.0,
            ),
            rpm = GaugeConfig.DefaultRpm.copy(
                min = 1200.0,
                max = 3000.0,
                yellowLow = 1500.0,
                greenLow = 1700.0,
                greenHigh = 2100.0,
                yellowHigh = 2400.0,
            ),
        )
        live1.update(customLive)
        advanceUntilIdle()

        val exported = AppBackup(
            version = 1,
            exportedAt = LocalDateTime.of(2026, 11, 21, 10, 30),
            cars = cars1.state.value.cars,
            activeCarId = cars1.state.value.activeCarId,
            liveSettings = live1.currentSettings,
        )
        val prettyJson = BackupJsonCodec.encodeBackupPretty(exported)

        // Fresh install
        val storage2 = InMemoryKeyValueStorage()
        val cars2 = CarRepository(storage2, ioDispatcher = dispatcher, externalScope = backgroundScope)
        val live2 = LiveSettingsRepository(storage2, ioDispatcher = dispatcher, externalScope = backgroundScope)
        cars2.awaitLoaded()
        live2.awaitLoaded()

        val parsed = BackupJsonCodec.decodeBackup(prettyJson)
        assertTrue(parsed.describe().contains("2 vehicles"))
        assertTrue(parsed.describe().contains("6 trackers"))
        assertTrue(parsed.describe().contains("4 fuel logs"))
        assertTrue(parsed.describe().contains("K · Twin bars"))

        cars2.replaceAll(parsed.cars!!, parsed.activeCarId)
        live2.update(parsed.liveSettings!!)
        advanceUntilIdle()

        val restoredCar = cars2.state.value.activeCar!!
        assertEquals(2, cars2.state.value.cars.size)
        assertEquals("Octavia RS", restoredCar.name)
        assertEquals(88_650, restoredCar.currentMileage)
        assertEquals(listOf("t-service", "t-limit", "t-event"), restoredCar.widgets.map { it.id })
        assertEquals(CardWidth.FULL, restoredCar.widgets[0].widthType)
        assertEquals(CardHeight.SMALLEST, restoredCar.widgets[0].heightType)
        assertEquals(41.5, restoredCar.widgets[1].currentValue!!, 1e-9)
        assertEquals("g", restoredCar.widgets[1].unit)
        assertEquals(45, restoredCar.widgets[1].reminderDays)
        assertEquals("Slight rattle", restoredCar.widgets[2].eventLogs!!.single().notes)
        assertEquals(listOf("f-1", "f-2"), restoredCar.fuelLogs.map { it.id })
        assertTrue(restoredCar.fuelLogs[0].isFullTank)
        assertFalse(restoredCar.fuelLogs[1].isFullTank)

        assertEquals(customLive, live2.currentSettings)

        // Verify persistence survives app restart
        val cars3 = CarRepository(storage2, ioDispatcher = dispatcher, externalScope = backgroundScope)
        val live3 = LiveSettingsRepository(storage2, ioDispatcher = dispatcher, externalScope = backgroundScope)
        cars3.awaitLoaded()
        live3.awaitLoaded()
        assertEquals("Octavia RS", cars3.state.value.activeCar!!.name)
        assertEquals(3, cars3.state.value.activeCar!!.widgets.size)
        assertEquals(customLive, live3.currentSettings)
    }

    @Test
    fun `imports exact Flutter golftracker export with unsigned colorValue, Dart microseconds, and legacy widgetSize`() {
        val flutterExportJson = """
            {
              "version": 1,
              "exportedAt": "2026-11-21T20:15:32.456789",
              "activeCarId": "car-golf",
              "cars": [
                {
                  "id": "car-golf",
                  "name": "Golf 7.5 GTI",
                  "currentMileage": 142500,
                  "widgets": [
                    {
                      "id": "w-oil",
                      "name": "Engine Oil",
                      "lastDoneDate": "2026-08-23T14:22:10.123456",
                      "lastDoneMileage": 135000,
                      "isMileageBased": true,
                      "isTimeBased": true,
                      "mileageInterval": 10000,
                      "timeIntervalDays": 365,
                      "colorValue": 4293227379,
                      "widthType": "half",
                      "heightType": "full",
                      "type": "service",
                      "currentValue": null,
                      "maxValue": null,
                      "unit": null,
                      "reminderDays": null,
                      "eventLogs": null
                    },
                    {
                      "id": "w-legacy-small",
                      "name": "Legacy Filter",
                      "lastDoneDate": "2026-01-01T00:00:00.000",
                      "lastDoneMileage": 120000,
                      "colorValue": 4280391411,
                      "widgetSize": "small"
                    },
                    {
                      "id": "w-legacy-med",
                      "name": "Legacy Medium",
                      "lastDoneDate": "2026-01-02",
                      "lastDoneMileage": 120000,
                      "colorValue": 0,
                      "widgetSize": "medium"
                    },
                    {
                      "id": "w-legacy-large",
                      "name": "Legacy Large",
                      "lastDoneDate": "2026-01-03T12:00:00Z",
                      "lastDoneMileage": 120000,
                      "colorValue": 4294952748,
                      "widgetSize": "large"
                    },
                    {
                      "id": "w-dpf",
                      "name": "DPF Ash",
                      "lastDoneDate": "2026-10-01T00:00:00.000",
                      "lastDoneMileage": 141000,
                      "isMileageBased": false,
                      "isTimeBased": false,
                      "mileageInterval": 0,
                      "timeIntervalDays": 0,
                      "colorValue": 4280391411,
                      "widthType": "full",
                      "heightType": "smallest",
                      "type": "limit",
                      "currentValue": 38,
                      "maxValue": 60,
                      "unit": "g",
                      "reminderDays": 30,
                      "eventLogs": null
                    }
                  ],
                  "fuelLogs": [
                    {
                      "id": "fl-2",
                      "date": "2026-11-10T09:15:00.000",
                      "mileage": 142500,
                      "liters": 46,
                      "pricePerLiter": 39.5
                    },
                    {
                      "id": "fl-1",
                      "date": "2026-11-01 08:00:00",
                      "mileage": 141800,
                      "liters": 44.2,
                      "pricePerLiter": 38.9
                    }
                  ]
                }
              ],
              "liveSettings": {
                "layout": "i",
                "relative": true,
                "simulate": false,
                "deviceAddress": "00:11:22:33:44:55",
                "deviceName": "Vgate iCar2",
                "load": {
                  "min": 55,
                  "max": 100,
                  "yellowLow": 68,
                  "greenLow": 74,
                  "greenHigh": 86,
                  "yellowHigh": 92
                },
                "rpm": {
                  "min": 90,
                  "max": 10
                }
              }
            }
        """.trimIndent()

        val backup = BackupJsonCodec.decodeBackup(flutterExportJson)
        assertEquals(1, backup.version)
        assertEquals("car-golf", backup.activeCarId)
        val car = backup.cars!!.single()
        assertEquals("Golf 7.5 GTI", car.name)
        assertEquals(5, car.widgets.size)

        // Unsigned 32-bit ARGB colorValue preserved as Long
        assertEquals(0xFFE57373L, car.widgets[0].colorValue)

        // Legacy widgetSize mapping & defaults
        val small = car.widgets[1]
        assertEquals(CardWidth.HALF, small.widthType)
        assertEquals(CardHeight.SMALLEST, small.heightType)
        assertEquals(TrackerType.SERVICE, small.type)
        assertTrue(small.isMileageBased)
        assertFalse(small.isTimeBased)
        assertEquals(10_000, small.mileageInterval)

        val med = car.widgets[2]
        assertEquals(CardWidth.HALF, med.widthType)
        assertEquals(CardHeight.FULL, med.heightType)

        val large = car.widgets[3]
        assertEquals(CardWidth.FULL, large.widthType)
        assertEquals(CardHeight.FULL, large.heightType)

        // Limit integer JSON values read as Double
        val limit = car.widgets[4]
        assertEquals(TrackerType.LIMIT, limit.type)
        assertEquals(38.0, limit.currentValue!!, 1e-9)
        assertEquals(60.0, limit.maxValue!!, 1e-9)

        // Legacy Flutter fuelLogs without isFullTank default to true
        assertTrue(car.fuelLogs.all { it.isFullTank })

        // Live settings: valid load kept, invalid rpm falls back to defaultRpm
        val live = backup.liveSettings!!
        assertEquals(LiveLayout.I, live.layout)
        assertTrue(live.relative)
        assertEquals("00:11:22:33:44:55", live.deviceAddress)
        assertEquals(55.0, live.load.min, 1e-9)
        assertEquals(GaugeConfig.DefaultRpm, live.rpm)
    }

    @Test
    fun `partial backup with only liveSettings preserves vehicles`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryKeyValueStorage()
        val cars = CarRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        val live = LiveSettingsRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        cars.awaitLoaded()
        live.awaitLoaded()

        cars.addCar("Keep Me", 12_345)
        advanceUntilIdle()

        val raw = """{"liveSettings": {"layout": "d", "relative": true}}"""
        val parsed = BackupJsonCodec.decodeBackup(raw)
        assertNull(parsed.cars)
        assertNotNull(parsed.liveSettings)

        if (parsed.cars != null) cars.replaceAll(parsed.cars, parsed.activeCarId)
        if (parsed.liveSettings != null) live.update(parsed.liveSettings)
        advanceUntilIdle()

        assertEquals("Keep Me", cars.state.value.activeCar!!.name)
        assertEquals(LiveLayout.D, live.currentSettings.layout)
        assertTrue(live.currentSettings.relative)
    }

    @Test
    fun `rejects invalid JSON payloads cleanly`() {
        val invalidPayloads = listOf(
            "",
            "   ",
            "{not json",
            "[]",
            "{}",
            """{"cars": "nope"}""",
            """{"cars": [{"id": 123}]}""",
            """{"liveSettings": 42}""",
            """{"version": 0, "cars": []}""",
            """{"version": "1", "cars": []}""",
            """{"cars": [], "activeCarId": 99}""",
        )
        for (payload in invalidPayloads) {
            var threw = false
            try {
                BackupJsonCodec.decodeBackup(payload)
            } catch (_: BackupParseException) {
                threw = true
            }
            assertTrue("Expected BackupParseException for payload: $payload", threw)
        }
    }

    @Test
    fun `defaultFilename formats ISO date`() {
        assertEquals(
            "car-tracker-backup-2026-03-05.json",
            AppBackup.defaultFilename(LocalDateTime.of(2026, 3, 5, 14, 0)),
        )
    }
}
