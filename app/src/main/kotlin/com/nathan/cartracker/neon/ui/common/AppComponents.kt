package com.nathan.cartracker.neon.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatDate
import com.nathan.cartracker.neon.ui.theme.AppColors
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

@Composable
fun HeaderCircleButton(
    icon: ImageVector,
    tint: Color,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    errorText: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    labelColor: Color = AppColors.TextSecondary,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label, color = labelColor) },
        placeholder = placeholder?.let {
            { Text(it, color = AppColors.TextSecondary.copy(alpha = 0.5f)) }
        },
        supportingText = errorText?.let {
            { Text(it, color = AppColors.Red) }
        },
        isError = errorText != null,
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(16.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            fontWeight = FontWeight.SemiBold,
            color = AppColors.TextPrimary,
        ),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = AppColors.Surface,
            unfocusedContainerColor = AppColors.Surface,
            errorContainerColor = AppColors.Surface,
            focusedBorderColor = AppColors.Gold,
            unfocusedBorderColor = AppColors.BorderLight,
            errorBorderColor = AppColors.Red,
            cursorColor = AppColors.Gold,
            focusedLabelColor = labelColor,
            unfocusedLabelColor = labelColor,
        ),
    )
}

@Composable
fun DateField(
    label: String,
    date: LocalDateTime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val corner = if (compact) 12.dp else 16.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(corner))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.BorderLight, RoundedCornerShape(corner))
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (compact) 16.dp else 20.dp,
                vertical = if (compact) 12.dp else 16.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = AppColors.TextSecondary,
                    fontSize = if (compact) 10.sp else 12.sp,
                ),
            )
            Spacer(modifier = Modifier.height(if (compact) 2.dp else 4.dp))
            Text(
                text = formatDate(date),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 13.sp else 16.sp,
                    color = AppColors.TextPrimary,
                ),
            )
        }
        Icon(
            imageVector = Icons.Rounded.CalendarMonth,
            contentDescription = "Select date",
            tint = AppColors.Gold,
            modifier = Modifier.size(if (compact) 20.dp else 24.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDatePickerDialog(
    initialDate: LocalDateTime,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDateTime) -> Unit,
) {
    val minMillis = LocalDate.of(2000, 1, 1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val maxMillis = LocalDate.now().plusDays(1)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
    val initialMillis = initialDate.toLocalDate()
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
        .coerceIn(minMillis, maxMillis)

    val state = rememberDatePickerState(
        initialSelectedDateMillis = initialMillis,
        yearRange = 2000..(LocalDate.now().year + 1),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                utcTimeMillis in minMillis..maxMillis
        },
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = DatePickerDefaults.colors(containerColor = AppColors.Surface),
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val pickedDate = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onDateSelected(pickedDate.atStartOfDay())
                    }
                    onDismiss()
                },
            ) {
                Text("OK", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.TextSecondary)
            }
        },
    ) {
        DatePicker(
            state = state,
            colors = DatePickerDefaults.colors(
                containerColor = AppColors.Surface,
                titleContentColor = AppColors.TextSecondary,
                headlineContentColor = AppColors.TextPrimary,
                weekdayContentColor = AppColors.TextSecondary,
                dayContentColor = AppColors.TextPrimary,
                selectedDayContainerColor = AppColors.Gold,
                selectedDayContentColor = AppColors.TextOnGold,
                todayDateBorderColor = AppColors.Gold,
                todayContentColor = AppColors.Gold,
                selectedYearContainerColor = AppColors.Gold,
                selectedYearContentColor = AppColors.TextOnGold,
                currentYearContentColor = AppColors.Gold,
                navigationContentColor = AppColors.Gold,
            ),
        )
    }
}

@Composable
fun SectionCard(
    title: String,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(AppColors.Surface)
            .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                ),
                modifier = Modifier.weight(1f),
            )
            if (action != null) {
                action()
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        content()
    }
}

@Composable
fun DetailRow(
    label: String,
    value: String,
    valueColor: Color = AppColors.TextPrimary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = AppColors.TextSecondary.copy(alpha = 0.7f),
            ),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold,
                color = valueColor,
            ),
        )
    }
}

@Composable
fun ConfirmAlertDialog(
    title: String,
    message: String,
    confirmText: String,
    confirmColor: Color = AppColors.Gold,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextSecondary),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Gold)
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = confirmColor, fontWeight = FontWeight.Bold)
            }
        },
    )
}

enum class SnackbarTone {
    GOLD,
    RED,
    GREEN,
    YELLOW,
    NEUTRAL,
}

@Composable
fun StyledSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    tone: SnackbarTone = SnackbarTone.GOLD,
) {
    SnackbarHost(
        hostState = hostState,
        modifier = modifier.padding(16.dp),
    ) { data: SnackbarData ->
        val (bg, fg) = when (tone) {
            SnackbarTone.GOLD -> AppColors.Gold to AppColors.TextOnGold
            SnackbarTone.RED -> AppColors.Red to Color.White
            SnackbarTone.GREEN -> AppColors.Green to AppColors.TextOnGold
            SnackbarTone.YELLOW -> AppColors.Yellow to AppColors.TextOnGold
            SnackbarTone.NEUTRAL -> AppColors.SurfaceElevated to AppColors.TextPrimary
        }
        Snackbar(
            containerColor = bg,
            contentColor = fg,
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(
                text = data.visuals.message,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = fg,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}
