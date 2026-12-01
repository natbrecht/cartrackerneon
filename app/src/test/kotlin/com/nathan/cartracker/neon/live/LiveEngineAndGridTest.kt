package com.nathan.cartracker.neon.live

import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.LiveLayout
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.domain.model.Zone
import com.nathan.cartracker.neon.obd.DriveSimulator
import com.nathan.cartracker.neon.ui.home.StaggeredTrackerLayoutEngine
import com.nathan.cartracker.neon.ui.live.Hysteresis
import com.nathan.cartracker.neon.ui.live.LiveGaugeEngine
import com.nathan.cartracker.neon.ui.live.pipDesignSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

class LiveEngineAndGridTest {

    @Test
    fun `GaugeConfig zones, formatting, validation, and clamping`() {
        val load = GaugeConfig.DefaultLoad
        assertEquals(Zone.GREEN, load.zoneOf(80.0))
        assertEquals(Zone.GREEN, load.zoneOf(75.0))
        assertEquals(Zone.YELLOW, load.zoneOf(72.0))
        assertEquals(Zone.YELLOW, load.zoneOf(88.0))
        assertEquals(Zone.NEUTRAL, load.zoneOf(65.0))
        assertEquals(Zone.NEUTRAL, load.zoneOf(95.0))
        assertEquals(Zone.GREEN, GaugeConfig.DefaultRpm.zoneOf(2000.0))

        assertEquals("80", load.format(79.6, relative = false))
        assertEquals("−8", load.format(72.0, relative = true))
        assertEquals("+6", load.format(86.4, relative = true))
        assertEquals("±0", load.format(80.0, relative = true))
        assertEquals("2300", GaugeConfig.DefaultRpm.format(2303.0, relative = false))
        assertEquals("+300", GaugeConfig.DefaultRpm.format(2300.0, relative = true))
        assertEquals("60%", load.scaleLabel(60.0))
        assertEquals("1500", GaugeConfig.DefaultRpm.scaleLabel(1500.0))

        assertTrue(load.isValid)
        assertFalse(load.copy(greenHigh = 74.0).isValid)
        assertFalse(load.copy(yellowHigh = 101.0).isValid)
        assertTrue(load.copy(yellowLow = 75.0).isValid)

        assertEquals(0.5, load.fraction(80.0), 1e-9)
        assertEquals(0.0, load.fraction(10.0), 1e-9)
        assertEquals(1.0, load.fraction(120.0), 1e-9)
        assertTrue(load.isOutside(59.0))
    }

    @Test
    fun `Hysteresis switches only after dwell time`() {
        val h = Hysteresis(350L)
        assertFalse(h.update(true, 0L))
        assertFalse(h.update(true, 300L))
        assertTrue(h.update(true, 360L))
        // Short dip out of green doesn't turn it off
        assertTrue(h.update(false, 400L))
        assertTrue(h.update(true, 500L))
        // Sustained dip does
        assertTrue(h.update(false, 600L))
        assertFalse(h.update(false, 960L))
    }

    @Test
    fun `LiveGaugeEngine eases towards values, lights glow after dwell, and bounds 3s trail`() {
        val engine = LiveGaugeEngine(GaugeConfig.DefaultLoad, GaugeConfig.DefaultRpm).apply {
            jumpTo(40.0, 1200.0)
        }
        engine.feed(80.0, 2000.0)
        var t = 0L
        repeat(60) {
            t += 16L
            engine.tick(t, 0.016)
        }
        assertEquals(80.0, engine.dispLoad, 0.5)
        assertEquals(2000.0, engine.dispRpm, 10.0)
        assertTrue(engine.bothInGreen)
        assertEquals(Zone.GREEN, engine.loadReading.zone)

        val trailEngine = LiveGaugeEngine(GaugeConfig.DefaultLoad, GaugeConfig.DefaultRpm)
        for (i in 0..500) {
            trailEngine.tick(i * 10L, 0.01)
        }
        assertTrue(trailEngine.trail.size in 299..302)
    }

    @Test
    fun `DriveSimulator stays in bounds and visits all script phases`() {
        val sim = DriveSimulator(Random(1))
        val phases = mutableSetOf<String>()
        repeat(500) {
            val s = sim.step(0.1)
            assertTrue(s.load in 0.0..100.0)
            assertTrue(s.rpm in 700.0..4500.0)
            phases.add(s.phase)
        }
        assertEquals(DriveSimulator.SCRIPT.size, phases.size)
    }

    @Test
    fun `StaggeredTrackerLayoutEngine packs half and full cards without overlap`() {
        val now = LocalDateTime.of(2026, 1, 1, 0, 0)
        fun card(id: String, w: CardWidth, h: CardHeight, t: TrackerType = TrackerType.SERVICE) = TrackerWidget(
            id = id,
            name = id,
            lastDoneDate = now,
            lastDoneMileage = 0,
            isMileageBased = true,
            isTimeBased = false,
            mileageInterval = 10_000,
            timeIntervalDays = 365,
            widthType = w,
            heightType = h,
            type = t,
        )

        val items = listOf(
            card("a", CardWidth.HALF, CardHeight.SMALLEST),
            card("b", CardWidth.HALF, CardHeight.FULL),
            card("c", CardWidth.HALF, CardHeight.SMALLEST),
            card("d", CardWidth.FULL, CardHeight.FULL, TrackerType.EVENT),
        )

        val geo = StaggeredTrackerLayoutEngine.compute(
            trackers = items,
            totalWidthPx = 363f,
            spacingPx = 10f,
            minSmallestHeightPx = 83f,
            minFullHeightPx = 130f,
        )

        assertEquals(4, geo.placements.size)
        // 'a' top-left, 'b' top-right, 'c' goes under shorter 'a' on left, 'd' spans full width below both
        assertEquals(0f, geo.placements[0].x, 0.5f)
        assertEquals(0f, geo.placements[0].y, 0.5f)
        assertTrue(geo.placements[1].x > 170f)
        assertEquals(0f, geo.placements[1].y, 0.5f)
        assertEquals(0f, geo.placements[2].x, 0.5f)
        assertTrue(geo.placements[2].y > geo.placements[0].height)
        assertEquals(0f, geo.placements[3].x, 0.5f)
        assertEquals(363f, geo.placements[3].width, 0.5f)
        assertTrue(geo.placements[3].y >= geo.placements[2].y + geo.placements[2].height)
    }

    @Test
    fun `every LiveLayout PiP aspect ratio stays strictly within Android PiP bounds`() {
        for (layout in LiveLayout.entries) {
            val (w, h) = pipDesignSize(layout)
            val ratio = w / h
            assertTrue(
                "Layout ${layout.letter} PiP ratio $ratio must be within Android bounds [0.42, 2.39]",
                ratio in 0.42f..2.39f,
            )
        }
    }
}
