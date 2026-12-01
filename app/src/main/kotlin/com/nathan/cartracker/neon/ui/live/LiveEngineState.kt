package com.nathan.cartracker.neon.ui.live

import com.nathan.cartracker.neon.domain.model.GaugeConfig
import com.nathan.cartracker.neon.domain.model.Zone
import kotlin.math.min

/** Snapshot of what a single gauge needs to paint itself. */
data class GaugeReading(
    val cfg: GaugeConfig,
    val value: Double,
    val zone: Zone,
    val glow: Boolean,
)

data class TrailPoint(
    val rpm: Double,
    val load: Double,
)

data class GlowState(
    val load: Boolean = false,
    val rpm: Boolean = false,
) {
    val both: Boolean
        get() = load && rpm
}

/**
 * Switches only after the target state has held for [dwellMs], so the gold
 * band doesn't flicker when a value hovers on a zone edge.
 */
class Hysteresis(private val dwellMs: Long) {
    var value: Boolean = false
        private set

    private var sinceMs: Long? = null

    fun update(target: Boolean, nowMs: Long): Boolean {
        if (target == value) {
            sinceMs = null
        } else {
            val started = sinceMs
            if (started == null) {
                sinceMs = nowMs
            } else if (nowMs - started >= dwellMs) {
                value = target
                sinceMs = null
            }
        }
        return value
    }
}

/**
 * Pure smoothed live-gauge engine: eases displayed values at frame rate towards
 * raw ~10 Hz samples, tracks green-zone hysteresis glow, and retains a 3 s trail.
 */
class LiveGaugeEngine(
    @Volatile var loadConfig: GaugeConfig,
    @Volatile var rpmConfig: GaugeConfig,
    @Volatile var relative: Boolean = false,
    val showLabels: Boolean = false,
) {
    @Volatile var rawLoad: Double = 80.0
        private set
    @Volatile var rawRpm: Double = 1950.0
        private set
    var dispLoad: Double = 80.0
        private set
    var dispRpm: Double = 1950.0
        private set
    @Volatile var hasData: Boolean = false
        private set

    private val glowLoadHysteresis = Hysteresis(DWELL_MS)
    private val glowRpmHysteresis = Hysteresis(DWELL_MS)

    var glow: GlowState = GlowState()
        private set

    private val _trail = ArrayDeque<TrailPoint>()
    private val _trailTimesMs = ArrayDeque<Long>()

    val trail: List<TrailPoint>
        get() = _trail

    val loadReading: GaugeReading
        get() = GaugeReading(loadConfig, dispLoad, loadConfig.zoneOf(dispLoad), glow.load)

    val rpmReading: GaugeReading
        get() = GaugeReading(rpmConfig, dispRpm, rpmConfig.zoneOf(dispRpm), glow.rpm)

    val bothInGreen: Boolean
        get() = glow.both

    fun feed(load: Double, rpm: Double) {
        rawLoad = load
        rawRpm = rpm
        hasData = true
    }

    /** Sets displayed values immediately without easing (used in tests/snapshots). */
    fun jumpTo(load: Double, rpm: Double) {
        feed(load, rpm)
        dispLoad = load
        dispRpm = rpm
    }

    /** Advances easing, hysteresis, and trail. Returns true if [glow] changed. */
    fun tick(nowMs: Long, dtSec: Double): Boolean {
        val alpha = min(1.0, dtSec * 10.0)
        dispLoad += (rawLoad - dispLoad) * alpha
        dispRpm += (rawRpm - dispRpm) * alpha

        val nextGlow = GlowState(
            load = glowLoadHysteresis.update(loadConfig.zoneOf(dispLoad) == Zone.GREEN, nowMs),
            rpm = glowRpmHysteresis.update(rpmConfig.zoneOf(dispRpm) == Zone.GREEN, nowMs),
        )
        val glowChanged = nextGlow != glow
        if (glowChanged) glow = nextGlow

        _trail.addLast(TrailPoint(rpm = dispRpm, load = dispLoad))
        _trailTimesMs.addLast(nowMs)
        while (_trailTimesMs.isNotEmpty() && nowMs - _trailTimesMs.first() > TRAIL_WINDOW_MS) {
            _trailTimesMs.removeFirst()
            _trail.removeFirst()
        }
        return glowChanged
    }

    companion object {
        const val DWELL_MS = 350L
        const val TRAIL_WINDOW_MS = 3_000L
    }
}
