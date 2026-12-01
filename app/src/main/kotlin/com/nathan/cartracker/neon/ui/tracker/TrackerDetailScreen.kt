package com.nathan.cartracker.neon.ui.tracker

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RuleFolder
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.formatting.formatDate
import com.nathan.cartracker.neon.domain.formatting.severityLabel
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.ui.common.AppDatePickerDialog
import com.nathan.cartracker.neon.ui.common.AppTextField
import com.nathan.cartracker.neon.ui.common.ConfirmAlertDialog
import com.nathan.cartracker.neon.ui.common.DateField
import com.nathan.cartracker.neon.ui.common.DetailRow
import com.nathan.cartracker.neon.ui.common.EventOccurrencePlot
import com.nathan.cartracker.neon.ui.common.ProgressRing
import com.nathan.cartracker.neon.ui.common.SectionCard
import com.nathan.cartracker.neon.ui.common.SnackbarTone
import com.nathan.cartracker.neon.ui.common.StyledSnackbarHost
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerDetailScreen(
    viewModel: TrackerDetailViewModel,
    onNavigateBack: () -> Unit,
    onEditTracker: (String) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsState()
    val haptic = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }
    var snackbarTone by remember { mutableStateOf(SnackbarTone.GOLD) }
    val coroutineScope = rememberCoroutineScope()

    var useMileageAxis by remember { mutableStateOf(false) }
    var showDeleteTrackerDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showUpdateValueDialog by remember { mutableStateOf(false) }
    var showLogOccurrenceDialog by remember { mutableStateOf(false) }
    var occurrenceToDelete by remember { mutableStateOf<EventLog?>(null) }

    val tracker = uiState.tracker
    val status = uiState.status

    // Pop cleanly if tracker was removed externally (e.g. restore or deletion)
    LaunchedEffect(uiState.isLoaded, uiState.hasCar, tracker) {
        if (uiState.isLoaded && uiState.hasCar && tracker == null) {
            onNavigateBack()
        }
    }

    if (!uiState.hasCar) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.Background), contentAlignment = Alignment.Center) {
            Text("No car selected", color = AppColors.TextSecondary)
        }
        return
    }
    if (tracker == null || status == null) return

    val isEvent = tracker.type == TrackerType.EVENT
    val isLimit = tracker.type == TrackerType.LIMIT
    val isOverdue = status.isActionRequired(tracker)
    val timeColor = AppColors.statusColor(status.timeProgress)
    val mileageColor = AppColors.statusColor(status.mileageProgress)
    val statusColor = when {
        isEvent -> AppColors.Gold
        status.isReminderOverdue -> AppColors.Red
        else -> AppColors.statusColor(status.progress)
    }

    fun showToast(message: String, tone: SnackbarTone) {
        snackbarTone = tone
        coroutineScope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = AppColors.Background,
        snackbarHost = { StyledSnackbarHost(hostState = snackbarHostState, tone = snackbarTone) },
        topBar = {
            TopAppBar(
                title = {},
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
                    IconButton(onClick = { onEditTracker(tracker.id) }) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit tracker",
                            tint = AppColors.Gold,
                        )
                    }
                    IconButton(onClick = { showDeleteTrackerDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Delete tracker",
                            tint = AppColors.Red,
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
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            // Header
            Text(
                text = tracker.name,
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                ),
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .shadow(6.dp, CircleShape, ambientColor = statusColor, spotColor = statusColor)
                        .background(statusColor, CircleShape),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isEvent -> "Event Logger"
                        isOverdue -> "Action Required"
                        else -> "Service Healthy"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(32.dp))

            if (isEvent) {
                // Occurrence Trend Plot
                SectionCard(
                    title = "Occurrence Trend",
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    iconTint = AppColors.Gold,
                    action = {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(AppColors.Surface)
                                .border(1.dp, AppColors.BorderLight, RoundedCornerShape(10.dp))
                                .padding(2.dp),
                        ) {
                            AxisToggleTab(
                                text = "Time",
                                active = !useMileageAxis,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useMileageAxis = false
                                },
                            )
                            AxisToggleTab(
                                text = "Distance",
                                active = useMileageAxis,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useMileageAxis = true
                                },
                            )
                        }
                    },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.01f))
                            .padding(8.dp),
                    ) {
                        EventOccurrencePlot(
                            eventLogs = tracker.eventLogs ?: emptyList(),
                            useMileageAxis = useMileageAxis,
                            themeColor = AppColors.Gold,
                            isMini = false,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                val sortedOccurrences = remember(tracker.eventLogs) {
                    (tracker.eventLogs ?: emptyList()).sortedByDescending { it.date }
                }
                Text(
                    text = "Logged Occurrences (${sortedOccurrences.size})",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = AppColors.TextPrimary,
                    ),
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (sortedOccurrences.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(AppColors.Surface)
                            .border(1.dp, Color.White.copy(alpha = 0.03f), RoundedCornerShape(20.dp))
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RuleFolder,
                            contentDescription = null,
                            tint = AppColors.TextSecondary.copy(alpha = 0.3f),
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No occurrences logged yet.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = AppColors.TextSecondary,
                                fontStyle = FontStyle.Italic,
                            ),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap the button below to log the first event.",
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = AppColors.TextSecondary.copy(alpha = 0.6f),
                            ),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (log in sortedOccurrences) {
                            OccurrenceCard(
                                log = log,
                                onDeleteClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    occurrenceToDelete = log
                                },
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        showLogOccurrenceDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Gold,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(imageVector = Icons.Rounded.AddCircleOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "LOG OCCURRENCE",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )
                }
            } else {
                // Rings
                val percentText = "${(status.progress * 100.0).roundToInt()}%"
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (isLimit) {
                        BigProgressRing(
                            progress = status.progress,
                            color = statusColor,
                            percentText = percentText,
                            label = if (isOverdue) "ALERT" else "VALUE LIMIT",
                            isOverdue = isOverdue,
                        )
                    } else if (tracker.isMileageBased && tracker.isTimeBased) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            SmallProgressRing(
                                progress = status.mileageProgress,
                                color = mileageColor,
                                label = "MILEAGE",
                            )
                            SmallProgressRing(
                                progress = status.timeProgress,
                                color = timeColor,
                                label = "TIME",
                            )
                        }
                    } else {
                        BigProgressRing(
                            progress = status.progress,
                            color = statusColor,
                            percentText = percentText,
                            label = when {
                                isOverdue -> "OVERDUE"
                                tracker.isMileageBased -> "MILEAGE"
                                else -> "TIME"
                            },
                            isOverdue = isOverdue,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(40.dp))

                if (isLimit) {
                    val unit = tracker.unit.orEmpty()
                    SectionCard(
                        title = "Value Details",
                        icon = Icons.Rounded.BarChart,
                        iconTint = statusColor,
                    ) {
                        DetailRow("Current Value", "${formatCleanNumber(tracker.currentValue ?: 0.0)} $unit".trim())
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Maximum Limit", "${formatCleanNumber(tracker.maxValue ?: 100.0)} $unit".trim())
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Last Updated Mileage", "${tracker.lastDoneMileage} km")
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Last Updated Date", formatDate(tracker.lastDoneDate))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow(
                            label = if (status.isReminderOverdue) "Overdue For Update By" else "Time Until Next Update",
                            value = if (status.isReminderOverdue) {
                                "${status.daysSince - status.reminderDays} days"
                            } else {
                                "${status.reminderDays - status.daysSince} days"
                            },
                            valueColor = statusColor,
                        )
                    }
                    Spacer(modifier = Modifier.height(40.dp))
                }

                if (!isLimit && tracker.isMileageBased) {
                    SectionCard(
                        title = "Mileage Tracker",
                        icon = Icons.Rounded.Speed,
                        iconTint = mileageColor,
                    ) {
                        DetailRow("Current Odometer", "${uiState.currentMileage} km")
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Last Serviced At", "${tracker.lastDoneMileage} km")
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Next Service Due", "${tracker.targetMileage} km")
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow(
                            label = if (status.isMileageOverdue) "Overdue By" else "Remaining Distance",
                            value = "${abs(status.mileageRemaining)} km",
                            valueColor = mileageColor,
                        )
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }

                if (!isLimit && (tracker.isTimeBased || !tracker.isMileageBased)) {
                    SectionCard(
                        title = "Time Tracker",
                        icon = Icons.Rounded.CalendarToday,
                        iconTint = timeColor,
                    ) {
                        DetailRow("Last Serviced Date", formatDate(tracker.lastDoneDate))
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                        DetailRow("Days Elapsed", "${status.daysSince} days")
                        if (tracker.isTimeBased) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                            DetailRow("Next Service Due", formatDate(tracker.targetDate))
                            HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                            DetailRow(
                                label = if (status.isTimeOverdue) "Overdue By" else "Remaining Time",
                                value = "${abs(status.timeRemaining)} days",
                                valueColor = timeColor,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(40.dp))
                }

                Button(
                    onClick = {
                        if (isLimit) showUpdateValueDialog = true else showResetDialog = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(vertical = 18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = statusColor,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = if (isLimit) Icons.Rounded.EditNote else Icons.Rounded.RestartAlt,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isLimit) "UPDATE CURRENT VALUE" else "RESET / MARK DONE TODAY",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp,
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))
        }
    }

    // --- Dialogs ---

    if (showDeleteTrackerDialog) {
        ConfirmAlertDialog(
            title = "Delete Tracker?",
            message = "Are you sure you want to delete \"${tracker.name}\"? This action cannot be undone.",
            confirmText = "Delete",
            confirmColor = AppColors.Red,
            onDismiss = { showDeleteTrackerDialog = false },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showDeleteTrackerDialog = false
                viewModel.deleteTracker()
                onNavigateBack()
            },
        )
    }

    if (showResetDialog) {
        ConfirmAlertDialog(
            title = "Mark Service Done?",
            message = "This will update this service to today's date and set the last serviced mileage to the current car mileage (${uiState.currentMileage} km).",
            confirmText = "Confirm",
            onDismiss = { showResetDialog = false },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showResetDialog = false
                viewModel.resetServiceTracker()
                showToast("\"${tracker.name}\" has been reset for today!", SnackbarTone.GREEN)
            },
        )
    }

    if (showUpdateValueDialog) {
        UpdateLimitValueDialog(
            tracker = tracker,
            currentMileage = uiState.currentMileage,
            onDismiss = { showUpdateValueDialog = false },
            onSave = { newValue, odometer ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showUpdateValueDialog = false
                viewModel.updateLimitValue(newValue, odometer)
                val ratio = (newValue / (tracker.maxValue ?: 1.0)).coerceIn(0.0, 2.0)
                val tone = when {
                    ratio * 100 <= AppColors.GREEN_THRESHOLD -> SnackbarTone.GREEN
                    ratio * 100 <= AppColors.YELLOW_THRESHOLD -> SnackbarTone.YELLOW
                    else -> SnackbarTone.RED
                }
                showToast(
                    "\"${tracker.name}\" value updated to ${formatCleanNumber(newValue)} ${tracker.unit.orEmpty()}!".trim(),
                    tone,
                )
            },
        )
    }

    if (showLogOccurrenceDialog) {
        LogOccurrenceDialog(
            currentMileage = uiState.currentMileage,
            onDismiss = { showLogOccurrenceDialog = false },
            onSave = { date, odometer, severity, notes ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showLogOccurrenceDialog = false
                viewModel.logEventOccurrence(date, odometer, severity, notes)
                val tone = when {
                    severity >= 4.0 -> SnackbarTone.RED
                    severity >= 2.5 -> SnackbarTone.YELLOW
                    else -> SnackbarTone.GREEN
                }
                showToast("Logged occurrence at $odometer km successfully!", tone)
            },
        )
    }

    occurrenceToDelete?.let { log ->
        ConfirmAlertDialog(
            title = "Delete Log Entry?",
            message = "Remove log occurrence at ${log.mileage} km? This will update the plot.",
            confirmText = "Delete",
            confirmColor = AppColors.Red,
            onDismiss = { occurrenceToDelete = null },
            onConfirm = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.deleteEventOccurrence(log.id)
                occurrenceToDelete = null
            },
        )
    }
}

@Composable
private fun BigProgressRing(
    progress: Double,
    color: Color,
    percentText: String,
    label: String,
    isOverdue: Boolean,
) {
    ProgressRing(
        progress = progress,
        color = color,
        size = 220.dp,
        strokeWidth = 16.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentText,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 48.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp,
                ),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 2.sp,
                    color = if (isOverdue) AppColors.Red else AppColors.TextSecondary,
                ),
            )
        }
    }
}

@Composable
private fun SmallProgressRing(
    progress: Double,
    color: Color,
    label: String,
) {
    ProgressRing(
        progress = progress,
        color = color,
        size = 135.dp,
        strokeWidth = 12.dp,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${(progress * 100.0).roundToInt()}%",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun AxisToggleTab(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        targetValue = if (active) AppColors.Gold else Color.Transparent,
        label = "axisTabBg",
    )
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (active) Color.White else AppColors.TextSecondary,
        )
    }
}

@Composable
private fun OccurrenceCard(
    log: EventLog,
    onDeleteClick: () -> Unit,
) {
    val sevColor = AppColors.severityColor(log.severity)
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(shape)
            .background(AppColors.Surface)
            .border(1.dp, Color.White.copy(alpha = 0.04f), shape),
    ) {
        Box(
            modifier = Modifier
                .width(5.dp)
                .fillMaxHeight()
                .background(sevColor),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "${log.mileage} km",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AppColors.TextPrimary,
                        ),
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = formatDate(log.date),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = AppColors.TextSecondary,
                            fontSize = 11.sp,
                        ),
                    )
                }

                Row {
                    for (star in 1..5) {
                        val filled = star.toDouble() <= log.severity
                        Icon(
                            imageVector = if (filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = null,
                            tint = if (filled) sevColor else Color.White.copy(alpha = 0.12f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                IconButton(
                    onClick = onDeleteClick,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Delete occurrence",
                        tint = Color.White.copy(alpha = 0.38f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (log.notes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = log.notes,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = AppColors.TextSecondary,
                        fontStyle = FontStyle.Italic,
                        fontSize = 12.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun UpdateLimitValueDialog(
    tracker: TrackerWidget,
    currentMileage: Int,
    onDismiss: () -> Unit,
    onSave: (Double, Int) -> Unit,
) {
    var valueText by remember { mutableStateOf(tracker.currentValue?.let(::formatCleanNumber) ?: "") }
    var mileageText by remember { mutableStateOf(currentMileage.toString()) }
    var valueError by remember { mutableStateOf<String?>(null) }
    var mileageError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = { Text("Update ${tracker.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppTextField(
                    value = valueText,
                    onValueChange = {
                        valueText = it
                        valueError = null
                    },
                    label = "New Current Value (${tracker.unit.orEmpty()})",
                    errorText = valueError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                AppTextField(
                    value = mileageText,
                    onValueChange = {
                        mileageText = it
                        mileageError = null
                    },
                    label = "Current Odometer (km)",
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
                    val v = valueText.trim().replace(',', '.').toDoubleOrNull()
                    val m = mileageText.trim().toIntOrNull()
                    var valid = true
                    if (v == null || !v.isFinite()) {
                        valueError = "Please enter a valid number"
                        valid = false
                    }
                    if (m == null || m < 0) {
                        mileageError = "Please enter a valid mileage"
                        valid = false
                    }
                    if (valid) {
                        onSave(v!!, m!!)
                    }
                },
            ) {
                Text("Save", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )
}

@Composable
private fun LogOccurrenceDialog(
    currentMileage: Int,
    onDismiss: () -> Unit,
    onSave: (date: LocalDateTime, mileage: Int, severity: Double, notes: String) -> Unit,
) {
    var severity by remember { mutableDoubleStateOf(3.0) }
    var mileageText by remember { mutableStateOf(currentMileage.toString()) }
    var date by remember { mutableStateOf(LocalDateTime.now()) }
    var notes by remember { mutableStateOf("") }
    var mileageError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val sevColor = AppColors.severityColor(severity)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppColors.SurfaceElevated,
        title = { Text("Log Occurrence", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column {
                    Text(
                        text = "Severity Rating",
                        fontSize = 12.sp,
                        color = AppColors.TextSecondary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = severityLabel(severity),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = sevColor,
                    )
                    Slider(
                        value = severity.toFloat(),
                        onValueChange = { severity = it.roundToInt().toDouble().coerceIn(1.0, 5.0) },
                        valueRange = 1f..5f,
                        steps = 3,
                        colors = SliderDefaults.colors(
                            thumbColor = sevColor,
                            activeTrackColor = sevColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.10f),
                        ),
                    )
                }

                AppTextField(
                    value = mileageText,
                    onValueChange = {
                        mileageText = it
                        mileageError = null
                    },
                    label = "Odometer Reading (km)",
                    errorText = mileageError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )

                DateField(
                    label = "Date",
                    date = date,
                    compact = true,
                    onClick = { showDatePicker = true },
                )

                AppTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = "Notes",
                    placeholder = "e.g., Cylinder 3 misfire, warm engine.",
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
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
                    val odo = mileageText.trim().toIntOrNull()
                    if (odo == null || odo < 0) {
                        mileageError = "Please enter a valid mileage"
                    } else {
                        onSave(date, odo, severity, notes)
                    }
                },
            ) {
                Text("Log Event", color = AppColors.Gold, fontWeight = FontWeight.Bold)
            }
        },
    )

    if (showDatePicker) {
        AppDatePickerDialog(
            initialDate = date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date = it },
        )
    }
}
