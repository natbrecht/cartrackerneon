package com.nathan.cartracker.neon.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EditRoad
import androidx.compose.material.icons.rounded.ImportExport
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatFixedOrDash
import com.nathan.cartracker.neon.domain.model.Car
import com.nathan.cartracker.neon.domain.model.FuelStats
import com.nathan.cartracker.neon.ui.backup.BackupModalHost
import com.nathan.cartracker.neon.ui.backup.BackupViewModel
import com.nathan.cartracker.neon.ui.common.HeaderCircleButton
import com.nathan.cartracker.neon.ui.common.SnackbarTone
import com.nathan.cartracker.neon.ui.common.StyledSnackbarHost
import com.nathan.cartracker.neon.ui.notifications.RemindersModalHost
import com.nathan.cartracker.neon.ui.notifications.RemindersViewModel
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    backupViewModel: BackupViewModel,
    remindersViewModel: RemindersViewModel,
    onOpenTrackerDetail: (String) -> Unit,
    onOpenCarTracker: (carId: String, trackerId: String) -> Unit,
    onOpenAddTracker: () -> Unit,
    onOpenFuelLogs: () -> Unit,
    onOpenLiveGauges: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val remindersState by remindersViewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    var snackbarTone by remember { mutableStateOf(SnackbarTone.GOLD) }
    val coroutineScope = rememberCoroutineScope()

    var showBackupSheet by remember { mutableStateOf(false) }
    var showRemindersSheet by remember { mutableStateOf(false) }
    var showCarSelector by remember { mutableStateOf(false) }
    var showAddCarDialog by remember { mutableStateOf(false) }
    var showMileageDialog by remember { mutableStateOf(false) }
    var carToRename by remember { mutableStateOf<Car?>(null) }

    Scaffold(
        containerColor = AppColors.Background,
        snackbarHost = { StyledSnackbarHost(hostState = snackbarHostState, tone = snackbarTone) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
        ) {
            when {
                state.isLoading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AppColors.Gold)
                    }
                }
                state.activeCar == null -> {
                    NoCarsEmptyState(
                        onAddCar = { showAddCarDialog = true },
                        onRestoreBackup = { showBackupSheet = true },
                    )
                }
                else -> {
                    val car = state.activeCar!!
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        // Top Header: Car selector + action buttons
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        showCarSelector = true
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = car.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 24.sp,
                                        letterSpacing = (-0.5).sp,
                                    ),
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Switch vehicle",
                                    tint = AppColors.TextPrimary.copy(alpha = 0.8f),
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box {
                                    HeaderCircleButton(
                                        icon = if (remindersState.settings.enabled) {
                                            Icons.Rounded.Notifications
                                        } else {
                                            Icons.Rounded.NotificationsOff
                                        },
                                        tint = when {
                                            !remindersState.settings.enabled -> AppColors.TextTertiary
                                            remindersState.overdueCount > 0 -> AppColors.Red
                                            remindersState.alerts.isNotEmpty() -> AppColors.Yellow
                                            else -> Color.White.copy(alpha = 0.7f)
                                        },
                                        contentDescription = "Maintenance reminders",
                                        onClick = { showRemindersSheet = true },
                                    )
                                    if (remindersState.alerts.isNotEmpty() && remindersState.settings.enabled) {
                                        val badgeColor = if (remindersState.overdueCount > 0) {
                                            AppColors.Red
                                        } else {
                                            AppColors.Yellow
                                        }
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 2.dp, end = 2.dp)
                                                .size(9.dp)
                                                .shadow(4.dp, CircleShape, ambientColor = badgeColor, spotColor = badgeColor)
                                                .background(badgeColor, CircleShape)
                                                .border(1.5.dp, AppColors.Background, CircleShape),
                                        )
                                    }
                                }
                                HeaderCircleButton(
                                    icon = Icons.Rounded.ImportExport,
                                    tint = Color.White.copy(alpha = 0.7f),
                                    contentDescription = "Export / import JSON",
                                    onClick = { showBackupSheet = true },
                                )
                                HeaderCircleButton(
                                    icon = Icons.Rounded.Speed,
                                    tint = AppColors.Gold,
                                    contentDescription = "Live gauges",
                                    onClick = onOpenLiveGauges,
                                )
                                HeaderCircleButton(
                                    icon = Icons.Rounded.Add,
                                    tint = Color.White,
                                    contentDescription = "Add tracker",
                                    onClick = onOpenAddTracker,
                                )
                            }
                        }

                        // Odometer Summary Card
                        OdometerSummaryCard(
                            currentMileage = car.currentMileage,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showMileageDialog = true
                            },
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        )

                        // Fuel Economy Summary Card
                        FuelEconomySummaryCard(
                            fuelLogCount = car.fuelLogs.size,
                            stats = state.fuelStats,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFuelLogs()
                            },
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                        )

                        // Section Title: Service Categories
                        Text(
                            text = "Service Categories",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.2).sp,
                            ),
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        )

                        // Trackers Grid or Empty State
                        if (car.widgets.isEmpty()) {
                            NoTrackersEmptyState()
                        } else {
                            ReorderableTrackerGrid(
                                trackers = car.widgets,
                                currentMileage = car.currentMileage,
                                onTrackerClick = onOpenTrackerDetail,
                                onReorder = viewModel::reorderTrackers,
                                modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Dialogs & Bottom Sheets
    if (showCarSelector) {
        CarSelectorBottomSheet(
            cars = state.cars,
            activeCarId = state.activeCar?.id,
            onDismiss = { showCarSelector = false },
            onSelectCar = viewModel::selectCar,
            onAddCarClick = { showAddCarDialog = true },
            onRenameCarClick = { carToRename = it },
            onDeleteCarClick = { viewModel.deleteCar(it.id) },
        )
    }

    if (showMileageDialog && state.activeCar != null) {
        val activeCar = state.activeCar!!
        UpdateMileageDialog(
            currentMileage = activeCar.currentMileage,
            onDismiss = { showMileageDialog = false },
            onConfirm = { newMileage -> viewModel.updateCarMileage(activeCar.id, newMileage) },
        )
    }

    if (showAddCarDialog) {
        AddCarDialog(
            onDismiss = { showAddCarDialog = false },
            onConfirm = viewModel::addCar,
        )
    }

    carToRename?.let { target ->
        RenameCarDialog(
            car = target,
            onDismiss = { carToRename = null },
            onConfirm = { newName -> viewModel.updateCarName(target.id, newName) },
        )
    }

    BackupModalHost(
        isSheetOpen = showBackupSheet,
        onDismissSheet = { showBackupSheet = false },
        viewModel = backupViewModel,
        onFeedback = { feedback ->
            snackbarTone = if (feedback.isError) SnackbarTone.RED else SnackbarTone.GOLD
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(feedback.message)
            }
        },
    )

    RemindersModalHost(
        isSheetOpen = showRemindersSheet,
        onDismissSheet = { showRemindersSheet = false },
        viewModel = remindersViewModel,
        onOpenTracker = onOpenCarTracker,
        onFeedback = { feedback ->
            snackbarTone = if (feedback.isError) SnackbarTone.RED else SnackbarTone.GOLD
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(feedback.message)
            }
        },
    )
}

@Composable
private fun OdometerSummaryCard(
    currentMileage: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        AppColors.Gold.copy(alpha = 0.06f),
                        AppColors.Gold.copy(alpha = 0.02f),
                    ),
                ),
            )
            .border(1.5.dp, AppColors.Gold.copy(alpha = 0.15f), shape)
            .clickable(onClick = onClick)
            .padding(24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = "CURRENT ODOMETER",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Gold.copy(alpha = 0.8f),
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "$currentMileage km",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                ),
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(AppColors.Gold.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.EditRoad,
                contentDescription = "Edit odometer",
                tint = AppColors.Gold,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun FuelEconomySummaryCard(
    fuelLogCount: Int,
    stats: FuelStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        AppColors.Gold.copy(alpha = 0.06f),
                        AppColors.Gold.copy(alpha = 0.02f),
                    ),
                ),
            )
            .border(1.5.dp, AppColors.Gold.copy(alpha = 0.15f), shape)
            .clickable(onClick = onClick)
            .padding(24.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "FUEL ECONOMY",
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Gold,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            if (stats.avgConsumption == null) {
                Text(
                    text = if (fuelLogCount == 0) {
                        "Log refuels to calculate stats"
                    } else {
                        "Log 2 full tanks to calculate stats"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = AppColors.TextSecondary,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = formatFixedOrDash(stats.avgConsumption, 1),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            color = Color.White,
                        ),
                    )
                    Text(
                        text = " L/100km",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = AppColors.TextSecondary,
                        ),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "${formatFixedOrDash(stats.lastConsumption, 1)} L/100km since last refuel  •  ${formatFixedOrDash(stats.costPerKm, 2)} CZK/km",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(AppColors.Gold.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalGasStation,
                contentDescription = "Fuel logs",
                tint = AppColors.Gold,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
private fun NoTrackersEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.BuildCircle,
            contentDescription = null,
            tint = AppColors.TextSecondary.copy(alpha = 0.3f),
            modifier = Modifier.size(72.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No Trackers Added Yet",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Tap the \"+\" icon at the top right to start tracking filters, oils, spark plugs, etc.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun NoCarsEmptyState(
    onAddCar: () -> Unit,
    onRestoreBackup: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.DirectionsCar,
            contentDescription = null,
            tint = AppColors.Gold,
            modifier = Modifier.size(80.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Welcome to Car Tracker",
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Let's add your first car to begin tracking its maintenance items.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onAddCar,
            colors = ButtonDefaults.buttonColors(
                containerColor = AppColors.Gold,
                contentColor = AppColors.TextOnGold,
            ),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Add My Car", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(onClick = onRestoreBackup) {
            Icon(
                imageVector = Icons.Rounded.ImportExport,
                contentDescription = null,
                tint = AppColors.Gold,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Restore from JSON", color = AppColors.Gold, fontWeight = FontWeight.SemiBold)
        }
    }
}
