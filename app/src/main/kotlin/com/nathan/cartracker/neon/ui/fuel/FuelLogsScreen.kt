package com.nathan.cartracker.neon.ui.fuel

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatDate
import com.nathan.cartracker.neon.domain.formatting.formatFixed
import com.nathan.cartracker.neon.domain.model.FuelLog
import com.nathan.cartracker.neon.domain.model.FuelStats
import com.nathan.cartracker.neon.ui.common.ConfirmAlertDialog
import com.nathan.cartracker.neon.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FuelLogsScreen(
    viewModel: FuelLogsViewModel,
    onNavigateBack: () -> Unit,
    onAddFuelLog: () -> Unit,
    onEditFuelLog: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    var logToDelete by remember { mutableStateOf<FuelLog?>(null) }

    Scaffold(
        containerColor = AppColors.Background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Fuel Tracker",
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
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onAddFuelLog) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add fuel log",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (!state.hasCar) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("No car selected", color = AppColors.TextSecondary)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary") {
                FuelSummaryHeaderCard(stats = state.stats)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Refuel Logs History",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                    ),
                )
            }

            if (state.displayLogs.isEmpty()) {
                item(key = "empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                            contentDescription = null,
                            tint = AppColors.TextSecondary.copy(alpha = 0.3f),
                            modifier = Modifier.size(60.dp),
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No Refuels Logged",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tap the \"+\" icon at the top right to log your first refuel.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            } else {
                items(state.displayLogs, key = { it.id }) { log ->
                    FuelLogRowCard(
                        log = log,
                        intervalConsumption = state.stats.intervalConsumptions[log.id],
                        isCombinedInterval = log.id in state.stats.combinedIntervalIds,
                        onClick = { onEditFuelLog(log.id) },
                        onDeleteClick = { logToDelete = log },
                    )
                }
            }

            item(key = "bottomSpacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    logToDelete?.let { log ->
        ConfirmAlertDialog(
            title = "Delete Fuel Log?",
            message = "Are you sure you want to delete this fuel record?",
            confirmText = "Delete",
            confirmColor = AppColors.Red,
            onDismiss = { logToDelete = null },
            onConfirm = {
                viewModel.deleteFuelLog(log.id)
                logToDelete = null
            },
        )
    }
}

@Composable
private fun FuelSummaryHeaderCard(stats: FuelStats) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        AppColors.Gold.copy(alpha = 0.12f),
                        AppColors.Gold.copy(alpha = 0.04f),
                    ),
                ),
            )
            .border(1.5.dp, AppColors.Gold.copy(alpha = 0.20f), shape)
            .padding(24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "AVERAGE CONSUMPTION",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Gold,
                    ),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stats.avgConsumption?.let { "${formatFixed(it, 1)} L/100km" } ?: "---",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        letterSpacing = (-0.5).sp,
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
                    imageVector = Icons.Rounded.LocalGasStation,
                    contentDescription = null,
                    tint = AppColors.Gold,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FuelStatColumn(
                label = "Cost per km",
                value = stats.costPerKm?.let { "${formatFixed(it, 2)} CZK/km" } ?: "---",
            )
            FuelStatColumn(
                label = "Total Spent",
                value = "${formatFixed(stats.totalCost, 0)} CZK",
            )
            FuelStatColumn(
                label = "Total Liters",
                value = "${formatFixed(stats.totalLiters, 0)} L",
            )
        }
        if (stats.pendingPartialCount > 0) {
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "${formatFixed(stats.pendingPartialLiters, 1)} L from ${stats.pendingPartialCount} partial top-up${if (stats.pendingPartialCount == 1) "" else "s"} pending next full tank",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 11.sp,
                    color = AppColors.Yellow.copy(alpha = 0.9f),
                    fontWeight = FontWeight.Medium,
                ),
            )
        }
    }
}

@Composable
private fun FuelStatColumn(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 12.sp,
                color = AppColors.TextSecondary,
            ),
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Bold,
                color = Color.White,
            ),
        )
    }
}

@Composable
private fun FuelLogRowCard(
    log: FuelLog,
    intervalConsumption: Double?,
    isCombinedInterval: Boolean,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AppColors.Surface)
            .border(1.dp, Color.White.copy(alpha = 0.05f), shape)
            .clickable(onClick = onClick)
            .padding(18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatDate(log.date),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${log.mileage} km",
                style = MaterialTheme.typography.bodyMedium.copy(color = AppColors.TextSecondary),
            )
            if (!log.isFullTank) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppColors.Yellow.copy(alpha = 0.12f))
                        .border(1.dp, AppColors.Yellow.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Partial fill-up",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Yellow,
                    )
                }
            } else if (intervalConsumption != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(AppColors.Gold.copy(alpha = 0.10f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "${formatFixed(intervalConsumption, 1)} L/100km",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppColors.Gold,
                        )
                    }
                    if (isCombinedInterval) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "incl. partial",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AppColors.TextSecondary,
                            )
                        }
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${formatFixed(log.totalCost, 0)} CZK",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${formatFixed(log.liters, 1)} L @ ${formatFixed(log.pricePerLiter, 2)} CZK/L",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 12.sp,
                        color = AppColors.TextSecondary,
                    ),
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = "Delete fuel log",
                    tint = AppColors.Red,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
