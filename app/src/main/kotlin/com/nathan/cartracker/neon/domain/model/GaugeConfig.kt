package com.nathan.cartracker.neon.domain.model

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

enum class Zone {
    GREEN,
    YELLOW,
    NEUTRAL,
}

/**
 * Scale and zones of one live gauge:
 * green = [greenLow, greenHigh],
 * yellow = [yellowLow, greenLow) and (greenHigh, yellowHigh],
 * everything else neutral.
 */
data class GaugeConfig(
    val label: String,
    val unit: String,
    val step: Double,
    val min: Double,
    val max: Double,
    val yellowLow: Double,
    val greenLow: Double,
    val greenHigh: Double,
    val yellowHigh: Double,
) {
    val isValid: Boolean
        get() = min < max &&
            min <= yellowLow &&
            yellowLow <= greenLow &&
            greenLow < greenHigh &&
            greenHigh <= yellowHigh &&
            yellowHigh <= max

    /** Middle of the green zone; relative values are measured from here. */
    val target: Double
        get() = (greenLow + greenHigh) / 2.0

    fun fraction(v: Double): Double =
        ((v - min) / (max - min)).coerceIn(0.0, 1.0)

    fun isOutside(v: Double): Boolean = v < min || v > max

    fun zoneOf(v: Double): Zone = when {
        v in greenLow..greenHigh -> Zone.GREEN
        (v >= yellowLow && v < greenLow) || (v > greenHigh && v <= yellowHigh) -> Zone.YELLOW
        else -> Zone.NEUTRAL
    }

    /** The number shown on a gauge: absolute, or signed distance from [target]. */
    fun format(v: Double, relative: Boolean): String {
        if (!relative) return formatNumber(roundHalfAwayFromZero(v / step) * step)
        val delta = roundHalfAwayFromZero((v - target) / step) * step
        val prefix = when {
            delta > 0.0 -> "+"
            delta < 0.0 -> "−" // Unicode minus U+2212
            else -> "±"
        }
        return "$prefix${formatNumber(abs(delta))}"
    }

    /** Scale label, e.g. "60%" or "1500". */
    fun scaleLabel(v: Double): String =
        "${formatNumber(v)}${if (unit == "%") "%" else ""}"

    companion object {
        val DefaultLoad = GaugeConfig(
            label = "LOAD",
            unit = "%",
            step = 1.0,
            min = 60.0,
            max = 100.0,
            yellowLow = 70.0,
            greenLow = 75.0,
            greenHigh = 85.0,
            yellowHigh = 90.0,
        )

        val DefaultRpm = GaugeConfig(
            label = "RPM",
            unit = "rpm",
            step = 10.0,
            min = 1500.0,
            max = 2500.0,
            yellowLow = 1650.0,
            greenLow = 1800.0,
            greenHigh = 2200.0,
            yellowHigh = 2350.0,
        )

        private fun roundHalfAwayFromZero(v: Double): Double =
            if (v >= 0.0) floor(v + 0.5) else -floor(-v + 0.5)

        private fun formatNumber(v: Double): String {
            val rounded = roundHalfAwayFromZero(v)
            return if (v == rounded) {
                rounded.toLong().toString()
            } else {
                String.format(Locale.US, "%.1f", v)
            }
        }
    }
}
