package com.nathan.cartracker.neon.ui.tracker

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.ui.common.AppDatePickerDialog
import com.nathan.cartracker.neon.ui.common.AppTextField
import com.nathan.cartracker.neon.ui.common.DateField
import com.nathan.cartracker.neon.ui.common.SnackbarTone
import com.nathan.cartracker.neon.ui.common.StyledSnackbarHost
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTrackerScreen(
    viewModel: AddEditTrackerViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AppColors.Background,
        snackbarHost = { StyledSnackbarHost(hostState = snackbarHostState, tone = SnackbarTone.RED) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.isEditing) "Edit Tracker" else "Add Tracker",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    navigationIconContentColor = AppColors.Gold,
                    actionIconContentColor = AppColors.Gold,
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            when (val outcome = viewModel.save()) {
                                TrackerSaveOutcome.Saved -> onNavigateBack()
                                is TrackerSaveOutcome.ValidationBanner -> {
                                    coroutineScope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(outcome.message)
                                    }
                                }
                                TrackerSaveOutcome.FieldErrors -> Unit
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Save tracker",
                            tint = AppColors.Gold,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            AppTextField(
                value = state.name,
                onValueChange = viewModel::onNameChanged,
                label = "Category Name",
                placeholder = "e.g. Engine Oil, Spark Plugs, DPF Ash Level",
                errorText = state.nameError,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )

            Spacer(modifier = Modifier.height(20.dp))

            // 3-way Type Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.Surface)
                    .border(1.dp, AppColors.BorderLight, RoundedCornerShape(16.dp))
                    .padding(4.dp),
            ) {
                TypeSegmentOption(
                    label = "Service",
                    selected = state.type == TrackerType.SERVICE,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onTypeSelected(TrackerType.SERVICE)
                    },
                    modifier = Modifier.weight(1f),
                )
                TypeSegmentOption(
                    label = "Limit",
                    selected = state.type == TrackerType.LIMIT,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onTypeSelected(TrackerType.LIMIT)
                    },
                    modifier = Modifier.weight(1f),
                )
                TypeSegmentOption(
                    label = "Event Logger",
                    selected = state.type == TrackerType.EVENT,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.onTypeSelected(TrackerType.EVENT)
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (state.type != TrackerType.EVENT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CardSizeDropdown(
                        label = "Widget Width",
                        selectedLabel = if (state.widthType == CardWidth.HALF) "Half Screen" else "Full Screen",
                        options = listOf(
                            CardWidth.HALF to "Half Screen",
                            CardWidth.FULL to "Full Screen",
                        ),
                        onSelected = viewModel::onWidthChanged,
                        modifier = Modifier.weight(1f),
                    )
                    CardSizeDropdown(
                        label = "Widget Height",
                        selectedLabel = if (state.heightType == CardHeight.SMALLEST) "Smallest (Compact)" else "Full (Detailed)",
                        options = listOf(
                            CardHeight.SMALLEST to "Smallest (Compact)",
                            CardHeight.FULL to "Full (Detailed)",
                        ),
                        onSelected = viewModel::onHeightChanged,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(modifier = Modifier.height(24.dp))
            }

            when (state.type) {
                TrackerType.SERVICE -> {
                    FormSectionTitle("Service Log Details")
                    Spacer(modifier = Modifier.height(12.dp))
                    AppTextField(
                        value = state.lastDoneMileage,
                        onValueChange = viewModel::onLastDoneMileageChanged,
                        label = "At which mileage it was done (km)",
                        placeholder = "e.g. 120000",
                        errorText = state.lastDoneMileageError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    DateField(
                        label = "At which date it was done",
                        date = state.lastDoneDate,
                        onClick = { showDatePicker = true },
                    )

                    Spacer(modifier = Modifier.height(28.dp))
                    FormSectionTitle("Tracking Targets")
                    Spacer(modifier = Modifier.height(12.dp))

                    TrackingToggleCard(
                        title = "Mileage-Based Tracking",
                        checked = state.isMileageBased,
                        onCheckedChange = viewModel::onMileageBasedChanged,
                        fieldLabel = "Due in (km from done mileage)",
                        fieldValue = state.mileageInterval,
                        fieldError = state.mileageIntervalError,
                        onFieldChange = viewModel::onMileageIntervalChanged,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TrackingToggleCard(
                        title = "Time-Based Tracking",
                        checked = state.isTimeBased,
                        onCheckedChange = viewModel::onTimeBasedChanged,
                        fieldLabel = "Due in (days from done date)",
                        fieldValue = state.timeIntervalDays,
                        fieldError = state.timeIntervalError,
                        onFieldChange = viewModel::onTimeIntervalChanged,
                        extraContent = {
                            Spacer(modifier = Modifier.height(10.dp))
                            AppTextField(
                                value = state.serviceReminderDays,
                                onValueChange = viewModel::onServiceReminderDaysChanged,
                                label = "Notify before due (days, optional)",
                                placeholder = "Default: 14",
                                errorText = state.serviceReminderDaysError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        },
                    )
                }

                TrackerType.LIMIT -> {
                    FormSectionTitle("Value Tracker Details")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppTextField(
                            value = state.currentValue,
                            onValueChange = viewModel::onCurrentValueChanged,
                            label = "Current Value",
                            placeholder = "e.g. 12.5",
                            errorText = state.currentValueError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                        AppTextField(
                            value = state.maxValue,
                            onValueChange = viewModel::onMaxValueChanged,
                            label = "Max Limit",
                            placeholder = "e.g. 60.0",
                            errorText = state.maxValueError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppTextField(
                            value = state.unit,
                            onValueChange = viewModel::onUnitChanged,
                            label = "Unit",
                            placeholder = "e.g. g, %, psi, l",
                            errorText = state.unitError,
                            modifier = Modifier.weight(1f),
                        )
                        AppTextField(
                            value = state.reminderDays,
                            onValueChange = viewModel::onReminderDaysChanged,
                            label = "Reminder (days)",
                            placeholder = "e.g. 30",
                            errorText = state.reminderDaysError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    AppTextField(
                        value = state.lastDoneMileage,
                        onValueChange = viewModel::onLastDoneMileageChanged,
                        label = "Last Updated Odometer (km)",
                        placeholder = "e.g. 120000",
                        errorText = state.lastDoneMileageError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    DateField(
                        label = "Last Updated Date",
                        date = state.lastDoneDate,
                        onClick = { showDatePicker = true },
                    )
                }

                TrackerType.EVENT -> Unit
            }

            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = state.lastDoneDate,
            onDismiss = { showDatePicker = false },
            onDateSelected = viewModel::onLastDoneDateChanged,
        )
    }
}

@Composable
private fun FormSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            fontWeight = FontWeight.Bold,
            color = AppColors.Gold,
        ),
    )
}

@Composable
private fun TypeSegmentOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) AppColors.Gold else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = if (selected) AppColors.TextOnGold else AppColors.TextSecondary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> CardSizeDropdown(
    label: String,
    selectedLabel: String,
    options: List<Pair<T, String>>,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label, color = AppColors.TextSecondary) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = RoundedCornerShape(16.dp),
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = AppColors.TextPrimary,
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AppColors.Surface,
                unfocusedContainerColor = AppColors.Surface,
                focusedBorderColor = AppColors.Gold,
                unfocusedBorderColor = AppColors.BorderLight,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = AppColors.SurfaceElevated,
        ) {
            for ((value, text) in options) {
                DropdownMenuItem(
                    text = { Text(text, color = AppColors.TextPrimary) },
                    onClick = {
                        expanded = false
                        onSelected(value)
                    },
                )
            }
        }
    }
}

@Composable
private fun TrackingToggleCard(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    fieldLabel: String,
    fieldValue: String,
    fieldError: String?,
    onFieldChange: (String) -> Unit,
    extraContent: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.BorderLight, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AppColors.TextOnGold,
                    checkedTrackColor = AppColors.Gold,
                    uncheckedThumbColor = AppColors.TextSecondary,
                    uncheckedTrackColor = AppColors.SurfaceElevated,
                    uncheckedBorderColor = AppColors.BorderLight,
                ),
            )
        }
        if (checked) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = Color.White.copy(alpha = 0.10f),
            )
            AppTextField(
                value = fieldValue,
                onValueChange = onFieldChange,
                label = fieldLabel,
                errorText = fieldError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            extraContent?.invoke()
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
