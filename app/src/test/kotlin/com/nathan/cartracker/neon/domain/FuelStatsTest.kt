package com.nathan.cartracker.neon.domain

import com.nathan.cartracker.neon.domain.formatting.formatFixed
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.FuelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FuelStatsTest {

    private fun log(
        id: String,
        mileage: Int,
        liters: Double,
        price: Double,
        isFullTank: Boolean = true,
    ) = FuelLog(
        id = id,
        date = LocalDateTime.of(2026, 1, 1, 0, 0),
        mileage = mileage,
        liters = liters,
        pricePerLiter = price,
        isFullTank = isFullTank,
    )

    @Test
    fun `no logs`() {
        val s = FuelStats.compute(emptyList())
        assertEquals(0.0, s.totalLiters, 1e-9)
        assertEquals(0.0, s.totalCost, 1e-9)
        assertNull(s.avgConsumption)
        assertNull(s.lastConsumption)
        assertNull(s.costPerKm)
        assertTrue(s.intervalConsumptions.isEmpty())
    }

    @Test
    fun `single log only contributes to totals`() {
        val s = FuelStats.compute(listOf(log("a", 1000, 40.0, 40.0)))
        assertEquals(40.0, s.totalLiters, 1e-9)
        assertEquals(1600.0, s.totalCost, 1e-9)
        assertNull(s.avgConsumption)
        assertNull(s.lastConsumption)
        assertNull(s.costPerKm)
    }

    @Test
    fun `full tank method ignores first fill-up for consumption`() {
        val s = FuelStats.compute(
            listOf(
                log("a", 1000, 40.0, 40.0),
                log("b", 1500, 30.0, 40.0),
                log("c", 2000, 35.0, 40.0),
            ),
        )
        assertEquals(105.0, s.totalLiters, 1e-9)
        assertEquals(4200.0, s.totalCost, 1e-9)
        assertEquals(6.5, s.avgConsumption!!, 1e-9)
        assertEquals(7.0, s.lastConsumption!!, 1e-9)
        assertEquals(2.6, s.costPerKm!!, 1e-9)
        assertEquals(listOf("b", "c"), s.intervalConsumptions.keys.toList())
        assertEquals(6.0, s.intervalConsumptions["b"]!!, 1e-9)
    }

    @Test
    fun `zero-distance refuels do not divide by zero`() {
        val s = FuelStats.compute(listOf(log("a", 1000, 40.0, 40.0), log("b", 1000, 10.0, 40.0)))
        assertNull(s.avgConsumption)
        assertNull(s.lastConsumption)
        assertNull(s.costPerKm)
        assertTrue(s.intervalConsumptions.isEmpty())
    }

    @Test
    fun `demo data numbers match home card`() {
        val s = FuelStats.compute(
            listOf(
                log("fl-1", 123_800, 45.0, 38.5),
                log("fl-2", 124_500, 47.0, 39.2),
            ),
        )
        assertEquals("6.7", formatFixed(s.avgConsumption!!, 1))
        assertEquals("6.7", formatFixed(s.lastConsumption!!, 1))
        assertEquals("2.63", formatFixed(s.costPerKm!!, 2))
        assertTrue(s.combinedIntervalIds.isEmpty())
        assertEquals(0, s.pendingPartialCount)
        assertEquals(0.0, s.pendingPartialLiters, 1e-9)
    }

    @Test
    fun `partial fill-ups between full tanks roll cleanly into closing full tank`() {
        // F0 @ 1000 (anchor), P1 @ 1300 (+15 L), P2 @ 1550 (+20 L), F1 @ 1800 (+25 L)
        // Span = 800 km, burned = 15 + 20 + 25 = 60 L => 7.5 L/100km, cost = 60 * 40 / 800 = 3.0 CZK/km
        val s = FuelStats.compute(
            listOf(
                log("f0", 1000, 40.0, 40.0, isFullTank = true),
                log("p1", 1300, 15.0, 40.0, isFullTank = false),
                log("p2", 1550, 20.0, 40.0, isFullTank = false),
                log("f1", 1800, 25.0, 40.0, isFullTank = true),
            ),
        )
        assertEquals(100.0, s.totalLiters, 1e-9)
        assertEquals(4000.0, s.totalCost, 1e-9)
        assertEquals(7.5, s.avgConsumption!!, 1e-9)
        assertEquals(7.5, s.lastConsumption!!, 1e-9)
        assertEquals(3.0, s.costPerKm!!, 1e-9)
        assertEquals(listOf("f1"), s.intervalConsumptions.keys.toList())
        assertEquals(7.5, s.intervalConsumptions["f1"]!!, 1e-9)
        assertEquals(setOf("f1"), s.combinedIntervalIds)
        assertEquals(0, s.pendingPartialCount)
        assertEquals(0.0, s.pendingPartialLiters, 1e-9)
    }

    @Test
    fun `trailing partial fill-ups stay pending without corrupting averages`() {
        val s = FuelStats.compute(
            listOf(
                log("f0", 1000, 40.0, 40.0, isFullTank = true),
                log("f1", 1500, 30.0, 40.0, isFullTank = true),
                log("p2", 1700, 12.5, 42.0, isFullTank = false),
            ),
        )
        assertEquals(82.5, s.totalLiters, 1e-9)
        assertEquals(40.0 * 40.0 + 30.0 * 40.0 + 12.5 * 42.0, s.totalCost, 1e-9)
        assertEquals(6.0, s.avgConsumption!!, 1e-9)
        assertEquals(6.0, s.lastConsumption!!, 1e-9)
        assertEquals(2.4, s.costPerKm!!, 1e-9)
        assertEquals(listOf("f1"), s.intervalConsumptions.keys.toList())
        assertTrue(s.combinedIntervalIds.isEmpty())
        assertEquals(1, s.pendingPartialCount)
        assertEquals(12.5, s.pendingPartialLiters, 1e-9)
    }

    @Test
    fun `leading partial fill-ups before first full tank only contribute to totals`() {
        val s = FuelStats.compute(
            listOf(
                log("p0", 800, 15.0, 38.0, isFullTank = false),
                log("f1", 1000, 45.0, 40.0, isFullTank = true),
                log("f2", 1500, 35.0, 40.0, isFullTank = true),
            ),
        )
        assertEquals(95.0, s.totalLiters, 1e-9)
        assertEquals(7.0, s.avgConsumption!!, 1e-9)
        assertEquals(7.0, s.lastConsumption!!, 1e-9)
        assertEquals(listOf("f2"), s.intervalConsumptions.keys.toList())
        assertTrue(s.combinedIntervalIds.isEmpty())
    }

    @Test
    fun `only partial fill-ups or single full tank yield null economy metrics`() {
        val onlyPartials = FuelStats.compute(
            listOf(
                log("p1", 1000, 10.0, 40.0, isFullTank = false),
                log("p2", 1200, 15.0, 40.0, isFullTank = false),
            ),
        )
        assertEquals(25.0, onlyPartials.totalLiters, 1e-9)
        assertNull(onlyPartials.avgConsumption)
        assertNull(onlyPartials.lastConsumption)
        assertNull(onlyPartials.costPerKm)

        val oneFullAndPartial = FuelStats.compute(
            listOf(
                log("f1", 1000, 40.0, 40.0, isFullTank = true),
                log("p2", 1250, 18.0, 40.0, isFullTank = false),
            ),
        )
        assertEquals(58.0, oneFullAndPartial.totalLiters, 1e-9)
        assertNull(oneFullAndPartial.avgConsumption)
        assertEquals(1, oneFullAndPartial.pendingPartialCount)
        assertEquals(18.0, oneFullAndPartial.pendingPartialLiters, 1e-9)
    }
}
