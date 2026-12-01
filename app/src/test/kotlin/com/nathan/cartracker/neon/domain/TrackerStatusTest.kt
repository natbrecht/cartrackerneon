package com.nathan.cartracker.neon.domain

import com.nathan.cartracker.neon.domain.model.TrackerStatus
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class TrackerStatusTest {

    private val now = LocalDateTime.of(2026, 6, 1, 12, 0)

    private fun tracker(
        type: TrackerType = TrackerType.SERVICE,
        mileage: Boolean = true,
        time: Boolean = true,
        daysAgo: Long = 0,
        lastDoneMileage: Int = 100_000,
        currentValue: Double? = null,
        maxValue: Double? = null,
        reminderDays: Int? = null,
    ) = TrackerWidget(
        id = "t",
        name = "t",
        lastDoneDate = now.minusDays(daysAgo),
        lastDoneMileage = lastDoneMileage,
        isMileageBased = mileage,
        isTimeBased = time,
        mileageInterval = if (type == TrackerType.SERVICE) 10_000 else 0,
        timeIntervalDays = if (type == TrackerType.SERVICE) 100 else 0,
        colorValue = 0L,
        type = type,
        currentValue = currentValue,
        maxValue = maxValue,
        reminderDays = reminderDays,
    )

    @Test
    fun `service uses the worse of mileage and time`() {
        val s = TrackerStatus.of(tracker(daysAgo = 20), 105_000, now = now)
        assertEquals(0.5, s.mileageProgress, 1e-9)
        assertEquals(0.2, s.timeProgress, 1e-9)
        assertEquals(0.5, s.progress, 1e-9)
        assertEquals(5_000, s.mileageRemaining)
        assertEquals(80, s.timeRemaining)
        assertFalse(s.isMileageOverdue)
        assertFalse(s.isTimeOverdue)
    }

    @Test
    fun `service only counts the enabled metric`() {
        assertEquals(0.2, TrackerStatus.of(tracker(mileage = false, daysAgo = 20), 105_000, now).progress, 1e-9)
        assertEquals(0.5, TrackerStatus.of(tracker(time = false, daysAgo = 90), 105_000, now).progress, 1e-9)
        assertEquals(0.0, TrackerStatus.of(tracker(mileage = false, time = false), 105_000, now).progress, 1e-9)
    }

    @Test
    fun `overdue values are negative and progress is clamped at 200 percent`() {
        val s = TrackerStatus.of(tracker(daysAgo = 500), 140_000, now)
        assertEquals(-30_000, s.mileageRemaining)
        assertEquals(-400, s.timeRemaining)
        assertTrue(s.isMileageOverdue)
        assertTrue(s.isTimeOverdue)
        assertEquals(2.0, s.progress, 1e-9)
    }

    @Test
    fun `due exactly today counts as overdue`() {
        val s = TrackerStatus.of(tracker(daysAgo = 100), 110_000, now)
        assertTrue(s.isTimeOverdue)
        assertTrue(s.isMileageOverdue)
        assertEquals(1.0, s.progress, 1e-9)
    }

    @Test
    fun `limit progress is value over max and reminder defaults to 30 days`() {
        val s = TrackerStatus.of(
            tracker(type = TrackerType.LIMIT, currentValue = 30.0, maxValue = 60.0, reminderDays = 14, daysAgo = 3),
            0,
            now,
        )
        assertEquals(0.5, s.progress, 1e-9)
        assertEquals(14, s.reminderDays)
        assertFalse(s.isReminderOverdue)

        val fresh = TrackerStatus.of(tracker(type = TrackerType.LIMIT, currentValue = 1.0, maxValue = 10.0, daysAgo = 30), 0, now)
        val stale = TrackerStatus.of(tracker(type = TrackerType.LIMIT, currentValue = 1.0, maxValue = 10.0, daysAgo = 31), 0, now)
        assertEquals(30, fresh.reminderDays)
        assertFalse(fresh.isReminderOverdue)
        assertTrue(stale.isReminderOverdue)
    }

    @Test
    fun `event loggers have zero progress and no reminder`() {
        val s = TrackerStatus.of(tracker(type = TrackerType.EVENT, daysAgo = 999), 0, now)
        assertEquals(0.0, s.progress, 1e-9)
        assertFalse(s.isReminderOverdue)
    }
}
