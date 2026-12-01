package com.nathan.cartracker.neon.domain.notifications

import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.TrackerStatus
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

enum class AlertSeverity(val wireValue: String) {
    DUE_SOON("due_soon"),
    OVERDUE("overdue");

    companion object {
        fun fromWire(value: String?): AlertSeverity? =
            entries.firstOrNull { it.wireValue == value }
    }
}

data class TrackerAlert(
    val carId: String,
    val carName: String,
    val trackerId: String,
    val trackerName: String,
    val severity: AlertSeverity,
    val title: String,
    val summary: String,
) {
    val key: String
        get() = "$carId:$trackerId"
}

data class NotifiedRecord(
    val severity: AlertSeverity,
    val epochDay: Long,
)

/**
 * Pure domain evaluator that determines which trackers across all vehicles
 * require background reminder notifications and deduplicates alerts over time.
 */
object TrackerAlertEvaluator {

    const val DEFAULT_SERVICE_LEAD_DAYS: Int = 14
    const val DEFAULT_LIMIT_LEAD_DAYS: Int = 3
    const val DEFAULT_OVERDUE_REPEAT_DAYS: Long = 7L

    private const val DUE_SOON_PROGRESS_THRESHOLD: Double = 0.80
    private const val CRITICAL_PROGRESS_THRESHOLD: Double = 0.96

    fun evaluate(
        cars: List<Car>,
        now: LocalDateTime = LocalDateTime.now(),
        includeDueSoon: Boolean = true,
    ): List<TrackerAlert> {
        val alerts = mutableListOf<TrackerAlert>()

        for (car in cars) {
            for (tracker in car.widgets) {
                val alert = evaluateTracker(
                    car = car,
                    tracker = tracker,
                    now = now,
                    includeDueSoon = includeDueSoon,
                )
                if (alert != null) {
                    alerts.add(alert)
                }
            }
        }

        return alerts.sortedWith(
            compareBy<TrackerAlert>(
                { if (it.severity == AlertSeverity.OVERDUE) 0 else 1 },
                { it.carName.lowercase() },
                { it.trackerName.lowercase() },
            ),
        )
    }

    /**
     * Picks alerts that should be posted right now, suppressing duplicate spam:
     * - New alerts notify immediately.
     * - Escalations from DUE_SOON -> OVERDUE notify immediately.
     * - Persistent OVERDUE alerts re-notify after [overdueRepeatDays].
     * - [forceNotify] bypasses cooldowns (used for manual "Check & Notify Now").
     */
    fun selectAlertsToDispatch(
        alerts: List<TrackerAlert>,
        previous: Map<String, NotifiedRecord>,
        todayEpochDay: Long,
        overdueRepeatDays: Long = DEFAULT_OVERDUE_REPEAT_DAYS,
        forceNotify: Boolean = false,
    ): List<TrackerAlert> {
        if (forceNotify) return alerts
        return alerts.filter { alert ->
            val prev = previous[alert.key]
            when {
                prev == null -> true
                prev.severity == AlertSeverity.DUE_SOON && alert.severity == AlertSeverity.OVERDUE -> true
                alert.severity == AlertSeverity.OVERDUE &&
                    todayEpochDay - prev.epochDay >= overdueRepeatDays -> true
                else -> false
            }
        }
    }

    /** Drops history entries for trackers that are no longer alerting (resolved or deleted). */
    fun pruneHistory(
        previous: Map<String, NotifiedRecord>,
        activeAlerts: List<TrackerAlert>,
    ): Map<String, NotifiedRecord> {
        val activeKeys = activeAlerts.mapTo(HashSet()) { it.key }
        return previous.filterKeys { it in activeKeys }
    }

    private fun evaluateTracker(
        car: Car,
        tracker: TrackerWidget,
        now: LocalDateTime,
        includeDueSoon: Boolean,
    ): TrackerAlert? = when (tracker.type) {
        TrackerType.EVENT -> null
        TrackerType.SERVICE -> evaluateService(car, tracker, now, includeDueSoon)
        TrackerType.LIMIT -> evaluateLimit(car, tracker, now, includeDueSoon)
    }

    private fun evaluateService(
        car: Car,
        tracker: TrackerWidget,
        now: LocalDateTime,
        includeDueSoon: Boolean,
    ): TrackerAlert? {
        val status = TrackerStatus.of(tracker, car.currentMileage, now)
        val isOverdue = status.isActionRequired(tracker)

        if (isOverdue) {
            val reasons = mutableListOf<String>()
            if (tracker.isMileageBased && status.isMileageOverdue) {
                reasons.add(
                    if (status.mileageRemaining == 0) "Due now" else "${abs(status.mileageRemaining)} km overdue",
                )
            }
            if (tracker.isTimeBased && status.isTimeOverdue) {
                reasons.add(
                    if (status.timeRemaining == 0) "Due today" else "${abs(status.timeRemaining)} d overdue",
                )
            }
            val detail = reasons.ifEmpty { listOf("Service due") }.joinToString(" · ")
            return TrackerAlert(
                carId = car.id,
                carName = car.name,
                trackerId = tracker.id,
                trackerName = tracker.name,
                severity = AlertSeverity.OVERDUE,
                title = "${tracker.name} — Overdue",
                summary = "${car.name} · $detail",
            )
        }

        if (!includeDueSoon) return null

        val leadDays = tracker.reminderDays?.takeIf { it > 0 } ?: DEFAULT_SERVICE_LEAD_DAYS
        val timeSoon = tracker.isTimeBased &&
            (status.timeRemaining in 1..leadDays || status.timeProgress > DUE_SOON_PROGRESS_THRESHOLD)
        val mileageSoon = tracker.isMileageBased && status.mileageProgress > DUE_SOON_PROGRESS_THRESHOLD

        if (!timeSoon && !mileageSoon) return null

        val reasons = mutableListOf<String>()
        if (mileageSoon) reasons.add("${status.mileageRemaining} km left")
        if (timeSoon) reasons.add("${status.timeRemaining} d left")
        return TrackerAlert(
            carId = car.id,
            carName = car.name,
            trackerId = tracker.id,
            trackerName = tracker.name,
            severity = AlertSeverity.DUE_SOON,
            title = "${tracker.name} — Due Soon",
            summary = "${car.name} · ${reasons.joinToString(" · ")}",
        )
    }

    private fun evaluateLimit(
        car: Car,
        tracker: TrackerWidget,
        now: LocalDateTime,
        includeDueSoon: Boolean,
    ): TrackerAlert? {
        val status = TrackerStatus.of(tracker, car.currentMileage, now)
        val limitCritical = status.progress >= CRITICAL_PROGRESS_THRESHOLD
        val updateOverdue = status.isReminderOverdue
        val unit = tracker.unit.orEmpty().trim()
        val unitSuffix = if (unit.isNotEmpty()) " $unit" else ""
        val curText = formatCleanNumber(tracker.currentValue ?: 0.0)
        val maxText = formatCleanNumber(tracker.maxValue ?: 100.0)
        val pct = (status.progress * 100.0).roundToInt()

        if (limitCritical || updateOverdue) {
            val title = when {
                limitCritical && updateOverdue -> "${tracker.name} — Action Required"
                limitCritical -> "${tracker.name} — Limit Reached"
                else -> "${tracker.name} — Update Overdue"
            }
            val reasons = mutableListOf<String>()
            if (limitCritical) {
                reasons.add("$curText / $maxText$unitSuffix ($pct%)")
            }
            if (updateOverdue) {
                val overdueDays = status.daysSince - status.reminderDays
                reasons.add("Check overdue by $overdueDays d")
            }
            return TrackerAlert(
                carId = car.id,
                carName = car.name,
                trackerId = tracker.id,
                trackerName = tracker.name,
                severity = AlertSeverity.OVERDUE,
                title = title,
                summary = "${car.name} · ${reasons.joinToString(" · ")}",
            )
        }

        if (!includeDueSoon) return null

        val limitWarning = status.progress > DUE_SOON_PROGRESS_THRESHOLD
        val daysUntilCheck = status.reminderDays - status.daysSince
        val checkSoon = daysUntilCheck in 0..DEFAULT_LIMIT_LEAD_DAYS

        if (!limitWarning && !checkSoon) return null

        val reasons = mutableListOf<String>()
        if (limitWarning) {
            reasons.add("$curText / $maxText$unitSuffix ($pct%)")
        }
        if (checkSoon) {
            reasons.add(if (daysUntilCheck == 0) "Check due today" else "Check due in $daysUntilCheck d")
        }
        val title = if (limitWarning) {
            "${tracker.name} — Approaching Limit"
        } else {
            "${tracker.name} — Update Due Soon"
        }
        return TrackerAlert(
            carId = car.id,
            carName = car.name,
            trackerId = tracker.id,
            trackerName = tracker.name,
            severity = AlertSeverity.DUE_SOON,
            title = title,
            summary = "${car.name} · ${reasons.joinToString(" · ")}",
        )
    }
}
