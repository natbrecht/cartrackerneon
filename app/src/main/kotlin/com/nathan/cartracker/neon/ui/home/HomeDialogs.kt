package com.nathan.cartracker.neon.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.ui.common.AppTextField
import com.nathan.cartracker.neon.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarSelectorBottomSheet(
    cars: List<Car>,
    activeCarId: String?,
    onDismiss: () -> Unit,
    onSelectCar: (String) -> Unit,
    onAddCarClick: () -> Unit,
    onRenameCarClick: (Car) -> Unit,
    onDeleteCarClick: (Car) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Select Vehicle",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
                IconButton(
                    onClick = {
                        onDismiss()
                        onAddCarClick()
                    },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddCircleOutline,
                        contentDescription = "Add vehicle",
                        tint = AppColors.Gold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(cars, key = { it.id }) { car ->
                    val isSelected = car.id == activeCarId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectCar(car.id)
                                onDismiss()
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = car.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) AppColors.Gold else AppColors.TextPrimary,
                                ),
                            )
                            Text(
                                text = "${car.currentMileage} km",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = AppColors.TextSecondary,
                                ),
                            )
                        }
                        IconButton(
                            onClick = {
                                onDismiss()
                                onRenameCarClick(car)
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Rename Car",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (!isSelected) {
                            IconButton(
                                onClick = {
                                    onDismiss()
                                    onDeleteCarClick(car)
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = "Delete Car",
                                    tint = AppColors.TextSecondary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = AppColors.Gold,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
fun UpdateMileageDialog(
    currentMileage: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    var mileageText by remember(currentMileage) { mutableStateOf(currentMileage.toString()) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = { Text("Update Odometer", fontWeight = FontWeight.Bold) },
        text = {
            AppTextField(
                value = mileageText,
                onValueChange = {
                    mileageText = it
                    error = null
                },
                label = "Mileage (km)",
                placeholder = "e.g. 125000",
                errorText = error,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Gold)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = mileageText.trim().toIntOrNull()
                    if (parsed == null || parsed < 0) {
                        error = "Please enter a valid mileage"
                    } else {
                        onConfirm(parsed)
                        onDismiss()
                    }
                },
            ) {
                Text("Update", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun AddCarDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, mileage: Int) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var mileage by remember { mutableStateOf("0") }
    var nameError by remember { mutableStateOf<String?>(null) }
    var mileageError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = { Text("Add Vehicle", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = "Car Name",
                    errorText = nameError,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                AppTextField(
                    value = mileage,
                    onValueChange = {
                        mileage = it
                        mileageError = null
                    },
                    label = "Current Mileage (km)",
                    errorText = mileageError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Gold)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    val parsedMileage = mileage.trim().toIntOrNull()
                    var valid = true
                    if (trimmed.isEmpty()) {
                        nameError = "Please enter car name"
                        valid = false
                    }
                    if (parsedMileage == null || parsedMileage < 0) {
                        mileageError = "Please enter mileage"
                        valid = false
                    }
                    if (valid) {
                        onConfirm(trimmed, parsedMileage!!)
                        onDismiss()
                    }
                },
            ) {
                Text("Add", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
fun RenameCarDialog(
    car: Car,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(car.id) { mutableStateOf(car.name) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = { Text("Rename Vehicle", fontWeight = FontWeight.Bold) },
        text = {
            AppTextField(
                value = name,
                onValueChange = {
                    name = it
                    error = null
                },
                label = "Car Name",
                errorText = error,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = AppColors.Gold)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        error = "Please enter a car name"
                    } else {
                        onConfirm(trimmed)
                        onDismiss()
                    }
                },
            ) {
                Text("Save", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )
}
