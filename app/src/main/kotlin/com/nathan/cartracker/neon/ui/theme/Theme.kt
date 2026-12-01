package com.nathan.cartracker.neon.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val CarTrackerDarkColorScheme = darkColorScheme(
    primary = AppColors.Gold,
    onPrimary = AppColors.TextOnGold,
    primaryContainer = AppColors.GoldContainer,
    onPrimaryContainer = AppColors.OnGoldContainer,
    secondary = AppColors.GoldMid,
    onSecondary = AppColors.TextOnGold,
    secondaryContainer = AppColors.SurfaceElevated,
    onSecondaryContainer = AppColors.TextPrimary,
    background = AppColors.Background,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.Surface,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.SurfaceElevated,
    onSurfaceVariant = AppColors.TextSecondary,
    surfaceContainerLowest = AppColors.Background,
    surfaceContainerLow = AppColors.Surface,
    surfaceContainer = AppColors.Surface,
    surfaceContainerHigh = AppColors.SurfaceElevated,
    surfaceContainerHighest = AppColors.SurfaceElevated,
    outline = AppColors.BorderLight,
    outlineVariant = AppColors.BorderLight,
    error = AppColors.Red,
    onError = AppColors.TextPrimary,
)

@Composable
fun CarTrackerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = CarTrackerDarkColorScheme,
        typography = CarTrackerTypography,
        content = content,
    )
}
