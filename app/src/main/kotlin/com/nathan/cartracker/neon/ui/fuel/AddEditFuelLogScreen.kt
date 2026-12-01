package com.nathan.cartracker.neon.ui.fuel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatFixed
import com.nathan.cartracker.neon.ui.common.AppDatePickerDialog
import com.nathan.cartracker.neon.ui.common.AppTextField
import com.nathan.cartracker.neon.ui.common.DateField
import com.nathan.cartracker.neon.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditFuelLogScreen(
    viewModel: AddEditFuelLogViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    var showDatePicker by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AppColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (state.isEditing) "Edit Fuel Log" else "Add Fuel Log",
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
                            if (viewModel.save()) {
                                onNavigateBack()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Save fuel log",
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
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            DateField(
                label = "Refuel Date",
                date = state.date,
                onClick = { showDatePicker = true },
            )

            AppTextField(
                value = state.mileage,
                onValueChange = viewModel::onMileageChanged,
                label = "Odometer Reading (km)",
                placeholder = "e.g. 124500",
                errorText = state.mileageError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            AppTextField(
                value = state.liters,
                onValueChange = viewModel::onLitersChanged,
                label = "Fuel Volume (liters)",
                placeholder = "e.g. 45.0",
                errorText = state.litersError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )

            AppTextField(
                value = state.pricePerLiter,
                onValueChange = viewModel::onPriceChanged,
                label = "Price per liter (CZK)",
                placeholder = "e.g. 38.50",
                errorText = state.priceError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )

            // Full Tank vs Partial Fill-Up Toggle
            val toggleShape = RoundedCornerShape(20.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(toggleShape)
                    .background(AppColors.Surface)
                    .border(
                        width = 1.dp,
                        color = if (state.isFullTank) AppColors.BorderLight else AppColors.Yellow.copy(alpha = 0.35f),
                        shape = toggleShape,
                    )
                    .clickable { viewModel.onFullTankChanged(!state.isFullTank) }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.isFullTank) "Full Tank Fill-Up" else "Partial Fill-Up",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (state.isFullTank) AppColors.TextPrimary else AppColors.Yellow,
                        ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (state.isFullTank) {
                            "Calculates L/100km from your previous full tank."
                        } else {
                            "Liters & cost roll into your next full tank without skewing averages."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 12.sp,
                            color = AppColors.TextSecondary,
                        ),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = state.isFullTank,
                    onCheckedChange = viewModel::onFullTankChanged,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AppColors.TextOnGold,
                        checkedTrackColor = AppColors.Gold,
                        uncheckedThumbColor = AppColors.TextSecondary,
                        uncheckedTrackColor = AppColors.SurfaceElevated,
                        uncheckedBorderColor = AppColors.BorderLight,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Live Total Cost Summary Card
            val totalCost = state.estimatedTotalCost
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(AppColors.SurfaceElevated)
                    .border(1.dp, Color.White.copy(alpha = 0.05f), RoundedCornerShape(20.dp))
                    .padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Total Estimated Cost",
                    style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextSecondary),
                )
                Text(
                    text = totalCost?.let { "${formatFixed(it, 0)} CZK" } ?: "---",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (totalCost != null) AppColors.Gold else Color.White,
                    ),
                )
            }
        }
    }

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = state.date,
            onDismiss = { showDatePicker = false },
            onDateSelected = viewModel::onDateChanged,
        )
    }
}
