package com.nathan.cartracker.neon.domain

import com.nathan.cartracker.neon.data.repository.InMemoryKeyValueStorage
import com.nathan.cartracker.neon.data.repository.ReminderSettingsRepository
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.domain.notifications.AlertSeverity
import com.nathan.cartracker.neon.domain.notifications.NotifiedRecord
import com.nathan.cartracker.neon.domain.notifications.TrackerAlertEvaluator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class TrackerAlertEvaluatorTest {

    private val now = LocalDateTime.of(2026, 6, 15, 9, 0)

    private fun service(
        id: String,
        name: String,
        daysAgo: Long,
        lastMileage: Int,
        mileageInterval: Int = 10_000,
        timeIntervalDays: Int = 365,
        isMileageBased: Boolean = true,
        isTimeBased: Boolean = true,
        reminderDays: Int? = null,
    ) = TrackerWidget(
        id = id,
        name = name,
        lastDoneDate = now.minusDays(daysAgo),
        lastDoneMileage = lastMileage,
        isMileageBased = isMileageBased,
        isTimeBased = isTimeBased,
        mileageInterval = mileageInterval,
        timeIntervalDays = timeIntervalDays,
        type = TrackerType.SERVICE,
        reminderDays = reminderDays,
    )

    private fun limit(
        id: String,
        name: String,
        daysAgo: Long,
        currentValue: Double,
        maxValue: Double,
        unit: String = "g",
        reminderDays: Int = 30,
    ) = TrackerWidget(
        id = id,
        name = name,
        lastDoneDate = now.minusDays(daysAgo),
        lastDoneMileage = 100_000,
        isMileageBased = false,
        isTimeBased = false,
        mileageInterval = 0,
        timeIntervalDays = 0,
        type = TrackerType.LIMIT,
        currentValue = currentValue,
        maxValue = maxValue,
        unit = unit,
        reminderDays = reminderDays,
    )

    @Test
    fun `healthy trackers and event loggers emit zero alerts`() {
        val car = Car(
            id = "c1",
            name = "Golf GTI",
            currentMileage = 124_000,
            widgets = listOf(
                service("s1", "Oil", daysAgo = 90, lastMileage = 120_000),
                limit("l1", "DPF Ash", daysAgo = 10, currentValue = 25.0, maxValue = 60.0),
                TrackerWidget(
                    id = "e1",
                    name = "Cold Start",
                    lastDoneDate = now.minusDays(400),
                    lastDoneMileage = 0,
                    isMileageBased = false,
                    isTimeBased = false,
                    mileageInterval = 0,
                    timeIntervalDays = 0,
                    type = TrackerType.EVENT,
                ),
            ),
            fuelLogs = emptyList(),
        )
        assertTrue(TrackerAlertEvaluator.evaluate(listOf(car), now).isEmpty())
    }

    @Test
    fun `classifies overdue and due-soon service and limit trackers with overdue sorted first`() {
        val car = Car(
            id = "c1",
            name = "Golf GTI",
            currentMileage = 130_500,
            widgets = listOf(
                // Overdue by mileage (500 km overdue)
                service("s-over", "Engine Oil", daysAgo = 100, lastMileage = 120_000),
                // Due soon by custom service reminderDays (20 days left <= 30)
                service(
                    id = "s-soon",
                    name = "MOT Inspection",
                    daysAgo = 345,
                    lastMileage = 130_000,
                    isMileageBased = false,
                    isTimeBased = true,
                    timeIntervalDays = 365,
                    reminderDays = 30,
                ),
                // Limit update overdue (35 > 30 days)
                limit("l-over", "DPF Ash", daysAgo = 35, currentValue = 30.0, maxValue = 60.0),
                // Limit approaching max (51 / 60 = 85% > 80%)
                limit("l-soon", "Brake Wear", daysAgo = 5, currentValue = 51.0, maxValue = 60.0, unit = "%"),
            ),
            fuelLogs = emptyList(),
        )

        val all = TrackerAlertEvaluator.evaluate(listOf(car), now, includeDueSoon = true)
        assertEquals(4, all.size)
        // Overdue items come first
        assertEquals(AlertSeverity.OVERDUE, all[0].severity)
        assertEquals(AlertSeverity.OVERDUE, all[1].severity)
        assertEquals(AlertSeverity.DUE_SOON, all[2].severity)
        assertEquals(AlertSeverity.DUE_SOON, all[3].severity)

        val overdueOnly = TrackerAlertEvaluator.evaluate(listOf(car), now, includeDueSoon = false)
        assertEquals(setOf("s-over", "l-over"), overdueOnly.map { it.trackerId }.toSet())
    }

    @Test
    fun `deduplication suppresses repeat spam, escalates immediately, and repeats overdue weekly`() {
        val car = Car(
            id = "c1",
            name = "Golf GTI",
            currentMileage = 130_500,
            widgets = listOf(
                service("s-over", "Engine Oil", daysAgo = 100, lastMileage = 120_000),
                service(
                    id = "s-soon",
                    name = "Brake Fluid",
                    daysAgo = 355,
                    lastMileage = 130_000,
                    isMileageBased = false,
                    isTimeBased = true,
                    timeIntervalDays = 365,
                ),
            ),
            fuelLogs = emptyList(),
        )

        val alerts = TrackerAlertEvaluator.evaluate(listOf(car), now)
        val day0 = 20_000L

        // First check dispatches both
        val first = TrackerAlertEvaluator.selectAlertsToDispatch(alerts, emptyMap(), todayEpochDay = day0)
        assertEquals(2, first.size)

        val historyAfterDay0 = mapOf(
            "c1:s-over" to NotifiedRecord(AlertSeverity.OVERDUE, day0),
            "c1:s-soon" to NotifiedRecord(AlertSeverity.DUE_SOON, day0),
        )

        // Same day or 3 days later: suppressed
        assertTrue(
            TrackerAlertEvaluator.selectAlertsToDispatch(alerts, historyAfterDay0, todayEpochDay = day0 + 3).isEmpty(),
        )

        // Escalation: if s-soon becomes OVERDUE on day0 + 1, it dispatches immediately
        val escalated = alerts.map {
            if (it.trackerId == "s-soon") it.copy(severity = AlertSeverity.OVERDUE) else it
        }
        val escalatedDispatch = TrackerAlertEvaluator.selectAlertsToDispatch(
            escalated,
            historyAfterDay0,
            todayEpochDay = day0 + 1,
        )
        assertEquals(listOf("s-soon"), escalatedDispatch.map { it.trackerId })

        // After 7 days, persistent OVERDUE re-notifies; DUE_SOON does not spam
        val weekLater = TrackerAlertEvaluator.selectAlertsToDispatch(
            alerts,
            historyAfterDay0,
            todayEpochDay = day0 + 7,
        )
        assertEquals(listOf("s-over"), weekLater.map { it.trackerId })

        // forceNotify bypasses cooldown
        val forced = TrackerAlertEvaluator.selectAlertsToDispatch(
            alerts,
            historyAfterDay0,
            todayEpochDay = day0,
            forceNotify = true,
        )
        assertEquals(2, forced.size)

        // Pruning drops resolved items cleanly
        val pruned = TrackerAlertEvaluator.pruneHistory(
            historyAfterDay0,
            activeAlerts = alerts.filter { it.trackerId == "s-over" },
        )
        assertEquals(setOf("c1:s-over"), pruned.keys)
    }

    @Test
    fun `ReminderSettingsRepository persists settings and notification history`() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val storage = InMemoryKeyValueStorage()

        val repo1 = ReminderSettingsRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo1.awaitLoaded()
        assertTrue(repo1.currentSettings.enabled)
        assertTrue(repo1.currentSettings.notifyDueSoon)

        repo1.setEnabled(false)
        repo1.setNotifyDueSoon(false)
        val car = Car(
            id = "c1",
            name = "Golf GTI",
            currentMileage = 131_000,
            widgets = listOf(service("s1", "Oil", daysAgo = 100, lastMileage = 120_000)),
            fuelLogs = emptyList(),
        )
        val active = TrackerAlertEvaluator.evaluate(listOf(car), now)
        repo1.recordDispatched(active, active, todayEpochDay = 20_100L)
        advanceUntilIdle()

        val repo2 = ReminderSettingsRepository(storage, ioDispatcher = dispatcher, externalScope = backgroundScope)
        repo2.awaitLoaded()
        assertFalse(repo2.currentSettings.enabled)
        assertFalse(repo2.currentSettings.notifyDueSoon)
        assertEquals(
            NotifiedRecord(AlertSeverity.OVERDUE, 20_100L),
            repo2.currentSettings.lastNotified["c1:s1"],
        )
    }
}
