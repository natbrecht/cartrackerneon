package com.nathan.cartracker.neon.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Gold-obsidian palette shared with the original Car Tracker app.
 */
object AppColors {
    val Background = Color(0xFF08090B)
    val Surface = Color(0xFF0F1115)
    val SurfaceElevated = Color(0xFF15181E)
    val BorderLight = Color(0xFF222631)

    val GoldLight = Color(0xFFFFE66D)
    val Gold = Color(0xFFFFC72C)
    val GoldMid = Color(0xFFFFC000)
    val GoldDeep = Color(0xFFD49700)
    val GoldContainer = Color(0xFF1C1800)
    val OnGoldContainer = Color(0xFFFFE57F)
    val TextOnGold = Color(0xFF0A0A0A)

    val TextPrimary = Color(0xFFF3F4F6)
    val TextSecondary = Color(0xFF9CA3AF)
    val TextTertiary = Color(0xFF6B7280)

    val Green = Color(0xFF10B981)
    val Yellow = Color(0xFFF59E0B)
    val Red = Color(0xFFEF4444)

    val SeverityAmber = Color(0xFFFFC107)
    val SeverityGreen = Color(0xFF4CAF50)

    // Live gauge palette
    val GaugeTrack = Color(0xFF1B1E25)
    val GaugeTick = Color(0xFF4B5160)
    val GaugeRailTrack = Color(0xFF22252D)
    val GaugeGrid = Color(0xFF1A1D24)
    val SpiritBackground = Color(0xFF0C0E12)
    val SpiritCrosshair = Color(0xFF1D2128)
    val SpiritRing = Color(0xFF2A2E38)
    val MirroredDivider = Color(0xFF1F232B)

    val GoldGradient: Brush = Brush.horizontalGradient(
        colors = listOf(GoldLight, GoldMid, GoldDeep),
    )

    const val GREEN_THRESHOLD = 80
    const val YELLOW_THRESHOLD = 95

    fun statusColor(progressRatio: Double): Color {
        val percentage = progressRatio * 100.0
        return when {
            percentage <= GREEN_THRESHOLD -> Green
            percentage <= YELLOW_THRESHOLD -> Yellow
            else -> Red
        }
    }

    /** Color for an event-log severity rating (1.0 = healthy .. 5.0 = critical). */
    fun severityColor(severity: Double): Color = when {
        severity >= 4.0 -> Red
        severity >= 2.5 -> SeverityAmber
        else -> SeverityGreen
    }
}
