package com.nathan.cartracker.neon.domain.model

/**
 * Fuel economy figures for a car's refuel history using the full-tank span method.
 *
 * Full fill-ups establish known tank-level anchors:
 * - The first full fill-up (and any partial top-ups before it) contributes to totals
 *   only, since no prior full-tank anchor exists.
 * - Partial fill-ups after a full-tank anchor accumulate their liters and cost until
 *   the next full fill-up closes the span, producing an accurate L/100km across the
 *   entire multi-stop distance.
 * - Trailing partial fill-ups after the last full tank contribute to totals and are
 *   tracked in [pendingPartialLiters] / [pendingPartialCount] without skewing averages.
 *
 * Expects [logs] sorted by mileage (then date) ascending, which CarRepository guarantees.
 */
data class FuelStats(
    val totalLiters: Double,
    val totalCost: Double,
    val avgConsumption: Double?,
    val lastConsumption: Double?,
    val costPerKm: Double?,
    val intervalConsumptions: Map<String, Double>,
    val combinedIntervalIds: Set<String> = emptySet(),
    val pendingPartialLiters: Double = 0.0,
    val pendingPartialCount: Int = 0,
) {
    companion object {
        fun compute(logs: List<FuelLog>): FuelStats {
            val intervals = LinkedHashMap<String, Double>()
            val combinedIds = LinkedHashSet<String>()

            var anchorMileage: Int? = null
            var pendingLiters = 0.0
            var pendingCost = 0.0
            var pendingPartials = 0

            var measuredDistance = 0L
            var measuredLiters = 0.0
            var measuredCost = 0.0
            var lastConsumption: Double? = null

            for (log in logs) {
                if (anchorMileage == null) {
                    if (log.isFullTank) {
                        anchorMileage = log.mileage
                    }
                    continue
                }

                if (!log.isFullTank) {
                    pendingLiters += log.liters
                    pendingCost += log.totalCost
                    pendingPartials++
                } else {
                    val distance = log.mileage - anchorMileage
                    val spanLiters = pendingLiters + log.liters
                    val spanCost = pendingCost + log.totalCost

                    if (distance > 0) {
                        val consumption = spanLiters / distance.toDouble() * 100.0
                        intervals[log.id] = consumption
                        if (pendingPartials > 0) {
                            combinedIds.add(log.id)
                        }
                        measuredDistance += distance.toLong()
                        measuredLiters += spanLiters
                        measuredCost += spanCost
                        lastConsumption = consumption
                    }

                    anchorMileage = log.mileage
                    pendingLiters = 0.0
                    pendingCost = 0.0
                    pendingPartials = 0
                }
            }

            val avg = if (measuredDistance > 0L) {
                measuredLiters / measuredDistance.toDouble() * 100.0
            } else {
                null
            }
            val costPerKm = if (measuredDistance > 0L) {
                measuredCost / measuredDistance.toDouble()
            } else {
                null
            }

            return FuelStats(
                totalLiters = logs.sumOf { it.liters },
                totalCost = logs.sumOf { it.totalCost },
                avgConsumption = avg,
                lastConsumption = lastConsumption,
                costPerKm = costPerKm,
                intervalConsumptions = intervals,
                combinedIntervalIds = combinedIds,
                pendingPartialLiters = pendingLiters,
                pendingPartialCount = pendingPartials,
            )
        }
    }
}
