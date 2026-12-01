package com.nathan.cartracker.neon.domain.model

import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.max

/**
 * Progress of a tracker relative to the car's odometer and today's date.
 *
 * Progress ratios are clamped to 0..2, where 1.0 means "due now".
 */
data class TrackerStatus(
    val daysSince: Int,
    val timeRemaining: Int,
    val timeProgress: Double,
    val mileageRemaining: Int,
    val mileageProgress: Double,
    val progress: Double,
    val reminderDays: Int,
    val isReminderOverdue: Boolean,
) {
    val isTimeOverdue: Boolean
        get() = timeRemaining <= 0

    val isMileageOverdue: Boolean
        get() = mileageRemaining <= 0

    fun isActionRequired(tracker: TrackerWidget): Boolean = when (tracker.type) {
        TrackerType.LIMIT -> progress >= 0.96 || isReminderOverdue
        TrackerType.SERVICE -> when {
            tracker.isMileageBased && tracker.isTimeBased -> isMileageOverdue || isTimeOverdue
            tracker.isMileageBased -> isMileageOverdue
            tracker.isTimeBased -> isTimeOverdue
            else -> false
        }
        TrackerType.EVENT -> false
    }

    companion object {
        fun of(
            tracker: TrackerWidget,
            currentMileage: Int,
            now: LocalDateTime = LocalDateTime.now(),
        ): TrackerStatus {
            val daysSince = Duration.between(tracker.lastDoneDate, now).toDays().toInt()
            val timeProgress = if (tracker.timeIntervalDays > 0) {
                (daysSince.toDouble() / tracker.timeIntervalDays.toDouble()).coerceIn(0.0, 2.0)
            } else {
                0.0
            }
            val mileageProgress = if (tracker.mileageInterval > 0) {
                ((currentMileage - tracker.lastDoneMileage).toDouble() / tracker.mileageInterval.toDouble())
                    .coerceIn(0.0, 2.0)
            } else {
                0.0
            }

            val isLimit = tracker.type == TrackerType.LIMIT
            val reminderDays = tracker.reminderDays ?: 30

            val progress = when (tracker.type) {
                TrackerType.LIMIT -> {
                    val cur = tracker.currentValue ?: 0.0
                    val maxVal = tracker.maxValue ?: 1.0
                    when {
                        maxVal > 0.0 -> (cur / maxVal).coerceIn(0.0, 2.0)
                        cur > 0.0 -> 2.0
                        else -> 0.0
                    }
                }
                TrackerType.SERVICE -> when {
                    tracker.isMileageBased && tracker.isTimeBased -> max(mileageProgress, timeProgress)
                    tracker.isMileageBased -> mileageProgress
                    tracker.isTimeBased -> timeProgress
                    else -> 0.0
                }
                TrackerType.EVENT -> 0.0
            }

            return TrackerStatus(
                daysSince = daysSince,
                timeRemaining = tracker.timeIntervalDays - daysSince,
                timeProgress = timeProgress,
                mileageRemaining = tracker.targetMileage - currentMileage,
                mileageProgress = mileageProgress,
                progress = progress,
                reminderDays = reminderDays,
                isReminderOverdue = isLimit && daysSince > reminderDays,
            )
        }
    }
}
