package com.nathan.cartracker.neon.domain.formatting

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.math.floor

private val SHORT_MONTHS = arrayOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/** Formats a date as `d.m.yyyy`, the format used throughout the app. */
fun formatDate(date: LocalDateTime): String =
    "${date.dayOfMonth}.${date.monthValue}.${date.year}"

/** Formats a date as `Jan 5`, used for plot axis labels and tooltips. */
fun formatDateShort(date: LocalDateTime): String =
    "${SHORT_MONTHS[date.monthValue - 1]} ${date.dayOfMonth}"

fun LocalDateTime.toEpochMillis(zoneId: ZoneId = ZoneId.systemDefault()): Long =
    atZone(zoneId).toInstant().toEpochMilli()

fun epochMillisToLocalDateTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDateTime =
    Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDateTime()

fun formatFixed(value: Double, digits: Int): String =
    String.format(Locale.US, "%.${digits}f", value)

fun formatFixedOrDash(value: Double?, digits: Int): String =
    value?.let { formatFixed(it, digits) } ?: "---"

/** Formats a numeric field value cleanly (trims `.0` for exact integers). */
fun formatCleanNumber(value: Double): String =
    if (value == floor(value) && !value.isInfinite()) {
        value.toLong().toString()
    } else {
        value.toString()
    }

/** Human-readable severity label for 1.0..5.0 event log ratings. */
fun severityLabel(severity: Double): String = when (severity) {
    1.0 -> "Healthy / Normal"
    2.0 -> "Minor Issue"
    3.0 -> "Moderate"
    4.0 -> "Severe"
    else -> "Critical / Bad"
}
