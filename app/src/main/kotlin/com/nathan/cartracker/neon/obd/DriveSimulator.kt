package com.nathan.cartracker.neon.obd

import kotlin.math.min
import kotlin.random.Random

/**
 * Scripted drive that produces load/RPM samples at ~10 Hz, matching the adapter.
 * Used for the live settings preview and the demo mode of the live page.
 */
class DriveSimulator(
    private val random: Random = Random.Default,
) {
    data class Segment(
        val seconds: Double,
        val targetLoad: Double,
        val targetRpm: Double,
        val phase: String,
    )

    data class Sample(
        val load: Double,
        val rpm: Double,
        val phase: String,
    )

    var load: Double = 80.0
        private set
    var rpm: Double = 1950.0
        private set

    private var segmentIndex: Int = 0
    private var segmentTime: Double = 0.0

    val phase: String
        get() = SCRIPT[segmentIndex].phase

    /** Advances the drive by [dt] seconds and returns the next sample. */
    fun step(dt: Double): Sample {
        segmentTime += dt
        if (segmentTime > SCRIPT[segmentIndex].seconds) {
            segmentTime = 0.0
            segmentIndex = (segmentIndex + 1) % SCRIPT.size
        }
        val segment = SCRIPT[segmentIndex]
        load = (
            load +
                (segment.targetLoad - load) * min(1.0, dt / 0.55) +
                (random.nextDouble() - 0.5) * 2.2
            ).coerceIn(0.0, 100.0)
        rpm = (
            rpm +
                (segment.targetRpm - rpm) * min(1.0, dt / 0.8) +
                (random.nextDouble() - 0.5) * 22.0
            ).coerceIn(700.0, 4500.0)
        return Sample(load = load, rpm = rpm, phase = segment.phase)
    }

    companion object {
        val SCRIPT: List<Segment> = listOf(
            Segment(3.0, 14.0, 800.0, "idle"),
            Segment(2.6, 94.0, 2500.0, "pulling away in 1st"),
            Segment(0.9, 35.0, 1650.0, "shift"),
            Segment(4.5, 81.0, 2020.0, "accelerating in 3rd"),
            Segment(4.0, 38.0, 1750.0, "cruising"),
            Segment(2.6, 97.0, 2900.0, "overtaking"),
            Segment(1.0, 30.0, 1900.0, "lift off"),
            Segment(6.0, 78.0, 1960.0, "steady hill climb"),
            Segment(3.2, 93.0, 1350.0, "lugging in too high a gear"),
            Segment(3.0, 0.0, 1700.0, "coasting, fuel cut"),
            Segment(3.5, 72.0, 2280.0, "on the edge"),
        )
    }
}
