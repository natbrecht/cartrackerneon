package com.nathan.cartracker.neon.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathan.cartracker.neon.domain.formatting.formatCleanNumber
import com.nathan.cartracker.neon.domain.formatting.formatDate
import com.nathan.cartracker.neon.domain.formatting.formatFixed
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.TrackerStatus
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.ui.common.EventOccurrencePlot
import com.nathan.cartracker.neon.ui.common.ProgressRing
import com.nathan.cartracker.neon.ui.common.SleekProgressBar
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlin.math.abs

/**
 * Renders any of the 3 tracker types (Service, Limit, Event Logger) across all
 * 4 card sizes (half/full width × smallest/full height) with exact visual fidelity.
 */
@Composable
fun TrackerCard(
    tracker: TrackerWidget,
    currentMileage: Int,
    modifier: Modifier = Modifier,
) {
    val isLimit = tracker.type == TrackerType.LIMIT
    val isEvent = tracker.type == TrackerType.EVENT
    val onlyOneMetric = isLimit || (tracker.isMileageBased != tracker.isTimeBased)

    val status = remember(tracker, currentMileage) {
        TrackerStatus.of(tracker, currentMileage)
    }

    val timeColor = AppColors.statusColor(status.timeProgress)
    val mileageColor = AppColors.statusColor(status.mileageProgress)
    val limitColor = AppColors.statusColor(status.progress)

    val dotColor = when {
        status.isReminderOverdue -> AppColors.Red
        isEvent -> AppColors.Gold
        else -> AppColors.statusColor(status.progress)
    }

    val isRed = !isEvent && (status.progress >= 0.96 || status.isReminderOverdue)
    val outlineColor = if (isRed) AppColors.Red else AppColors.Gold
    val cardBgColor = dotColor.copy(alpha = 0.06f).compositeOver(AppColors.Surface)

    val isFullWidth = tracker.widthType == CardWidth.FULL || isEvent
    val isFullHeight = tracker.heightType == CardHeight.FULL || isEvent
    val isSmallest = !isFullHeight
    val isDetailed = isFullWidth && isFullHeight

    val contentPadding = when {
        isSmallest -> PaddingValues(horizontal = 12.dp, vertical = 10.dp)
        isDetailed -> PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        else -> PaddingValues(16.dp)
    }
    val dotOffset = when {
        isSmallest -> 15.dp
        isDetailed -> 17.dp
        else -> 21.dp
    }

    val shape = RoundedCornerShape(24.dp)

    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(cardBgColor)
            .border(
                width = 1.5.dp,
                color = outlineColor.copy(alpha = if (isRed) 0.7f else 0.25f),
                shape = shape,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            when {
                isEvent -> EventCardContent(tracker = tracker)
                isLimit -> LimitCardContent(
                    tracker = tracker,
                    status = status,
                    limitColor = limitColor,
                    dotColor = dotColor,
                    isFullWidth = isFullWidth,
                    isFullHeight = isFullHeight,
                )
                else -> ServiceCardContent(
                    tracker = tracker,
                    status = status,
                    mileageColor = mileageColor,
                    timeColor = timeColor,
                    dotColor = dotColor,
                    isRed = isRed,
                    onlyOneMetric = onlyOneMetric,
                    isFullWidth = isFullWidth,
                    isFullHeight = isFullHeight,
                )
            }
        }

        // Top-right glowing status dot
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = dotOffset, end = dotOffset)
                .size(8.dp)
                .shadow(
                    elevation = 4.dp,
                    shape = CircleShape,
                    ambientColor = dotColor,
                    spotColor = dotColor,
                )
                .background(dotColor, CircleShape),
        )
    }
}

@Composable
private fun CardHeader(
    name: String,
    singleLine: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                color = AppColors.TextPrimary,
            ),
            maxLines = if (singleLine) 1 else 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(18.dp))
    }
}

@Composable
private fun CardStatRow(
    label: String,
    value: String,
    valueColor: Color = Color.White,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 10.sp,
                color = AppColors.TextSecondary.copy(alpha = 0.8f),
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
            ),
            maxLines = 1,
        )
    }
}

@Composable
private fun EventCardContent(tracker: TrackerWidget) {
    val logs = tracker.eventLogs ?: emptyList()
    val avgSeverity = if (logs.isEmpty()) 0.0 else logs.sumOf { it.severity } / logs.size.toDouble()
    val lastLog = remember(logs) { logs.maxByOrNull { it.date } }

    Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(11f).fillMaxHeight()) {
            CardHeader(name = tracker.name, singleLine = false)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Event Logger",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = AppColors.TextSecondary,
                    fontSize = 10.sp,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.01f))
                    .border(1.dp, Color.White.copy(alpha = 0.03f), RoundedCornerShape(12.dp))
                    .padding(4.dp),
            ) {
                EventOccurrencePlot(
                    eventLogs = logs,
                    useMileageAxis = false,
                    themeColor = AppColors.Gold,
                    isMini = true,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(10f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.02f))
                .border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            CardStatRow("Total Logs", logs.size.toString())
            CardStatRow(
                label = "Avg. Severity",
                value = if (logs.isEmpty()) "-" else formatFixed(avgSeverity, 1),
                valueColor = if (logs.isEmpty()) Color.White else AppColors.severityColor(avgSeverity),
            )
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 3.dp),
                color = Color.White.copy(alpha = 0.10f),
            )
            CardStatRow("Last Odo", lastLog?.let { "${it.mileage} km" } ?: "-")
            CardStatRow("Last Date", lastLog?.let { formatDate(it.date) } ?: "-")
        }
    }
}

@Composable
private fun LimitCardContent(
    tracker: TrackerWidget,
    status: TrackerStatus,
    limitColor: Color,
    dotColor: Color,
    isFullWidth: Boolean,
    isFullHeight: Boolean,
) {
    val valueStr = "${formatFixed(tracker.currentValue ?: 0.0, 1)} / ${formatFixed(tracker.maxValue ?: 100.0, 1)} ${tracker.unit.orEmpty()}".trim()
    val reminderText = if (status.isReminderOverdue) {
        "⚠ Update overdue by ${status.daysSince - status.reminderDays}d"
    } else {
        "Update due in ${status.reminderDays - status.daysSince}d"
    }

    when {
        !isFullWidth && !isFullHeight -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardHeader(name = tracker.name, singleLine = true)
                Text(
                    text = valueStr,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        fontSize = 12.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LimitBarRow(progress = status.progress, color = limitColor)
            }
        }
        isFullWidth && !isFullHeight -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(5f)) {
                    CardHeader(name = tracker.name, singleLine = true)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(6f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = valueStr,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 12.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    LimitBarRow(progress = status.progress, color = limitColor)
                }
            }
        }
        !isFullWidth && isFullHeight -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardHeader(name = tracker.name, singleLine = false)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = valueStr,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 15.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = reminderText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (status.isReminderOverdue) AppColors.Red else AppColors.TextSecondary,
                            fontSize = 10.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LimitBarRow(progress = status.progress, color = limitColor)
            }
        }
        else -> {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(11f).fillMaxHeight()) {
                    CardHeader(name = tracker.name, singleLine = false)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (status.isReminderOverdue) "Update Required" else "Value Healthy",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = dotColor,
                            fontSize = 11.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ProgressRing(
                            progress = status.progress,
                            color = limitColor,
                            size = 64.dp,
                            strokeWidth = 6.dp,
                        ) {
                            Text(
                                text = "${(status.progress * 100.0).toInt()}%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 16.sp,
                                    color = Color.White,
                                ),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier
                        .weight(10f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.02f))
                        .border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    val unit = tracker.unit.orEmpty()
                    CardStatRow("Current", "${formatCleanNumber(tracker.currentValue ?: 0.0)} $unit".trim())
                    CardStatRow("Limit", "${formatCleanNumber(tracker.maxValue ?: 100.0)} $unit".trim())
                    CardStatRow("Last Odo", "${tracker.lastDoneMileage} km")
                    CardStatRow("Last Done", formatDate(tracker.lastDoneDate))
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 3.dp),
                        color = Color.White.copy(alpha = 0.10f),
                    )
                    CardStatRow(
                        label = if (status.isReminderOverdue) "Overdue" else "Update due",
                        value = if (status.isReminderOverdue) {
                            "${status.daysSince - status.reminderDays} d"
                        } else {
                            "${status.reminderDays - status.daysSince} d"
                        },
                        valueColor = dotColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun LimitBarRow(progress: Double, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.BarChart,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(14.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        SleekProgressBar(
            progress = progress,
            activeColor = color,
            height = 8.dp,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ServiceCardContent(
    tracker: TrackerWidget,
    status: TrackerStatus,
    mileageColor: Color,
    timeColor: Color,
    dotColor: Color,
    isRed: Boolean,
    onlyOneMetric: Boolean,
    isFullWidth: Boolean,
    isFullHeight: Boolean,
) {
    val remainingText = remember(tracker, status) {
        val parts = mutableListOf<String>()
        if (tracker.isMileageBased) {
            parts.add(
                if (status.mileageRemaining <= 0) {
                    "${abs(status.mileageRemaining)} km overdue"
                } else {
                    "${status.mileageRemaining} km left"
                },
            )
        }
        if (tracker.isTimeBased) {
            parts.add(
                if (status.timeRemaining <= 0) {
                    "${abs(status.timeRemaining)} days overdue"
                } else {
                    "${status.timeRemaining} days left"
                },
            )
        }
        parts.joinToString("\n")
    }

    when {
        !isFullWidth && !isFullHeight -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardHeader(name = tracker.name, singleLine = true)
                ServiceBars(
                    tracker = tracker,
                    status = status,
                    mileageColor = mileageColor,
                    timeColor = timeColor,
                )
            }
        }
        isFullWidth && !isFullHeight -> {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(5f)) {
                    CardHeader(name = tracker.name, singleLine = true)
                }
                Spacer(modifier = Modifier.width(12.dp))
                Box(modifier = Modifier.weight(6f), contentAlignment = Alignment.Center) {
                    ServiceBars(
                        tracker = tracker,
                        status = status,
                        mileageColor = mileageColor,
                        timeColor = timeColor,
                    )
                }
            }
        }
        !isFullWidth && isFullHeight -> {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                CardHeader(name = tracker.name, singleLine = false)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        text = remainingText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = if (isRed) AppColors.Red.copy(alpha = 0.9f) else AppColors.TextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ServiceBars(
                    tracker = tracker,
                    status = status,
                    mileageColor = mileageColor,
                    timeColor = timeColor,
                )
            }
        }
        else -> {
            Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(11f).fillMaxHeight()) {
                    CardHeader(name = tracker.name, singleLine = false)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isRed) "Action Required" else "Service Healthy",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = dotColor,
                            fontSize = 11.sp,
                        ),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    if (onlyOneMetric) {
                        val ringProgress = if (tracker.isMileageBased) status.mileageProgress else status.timeProgress
                        val ringColor = if (tracker.isMileageBased) mileageColor else timeColor
                        val ringIcon = if (tracker.isMileageBased) Icons.Rounded.Speed else Icons.Rounded.CalendarMonth
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            ProgressRing(
                                progress = ringProgress,
                                color = ringColor,
                                size = 64.dp,
                                strokeWidth = 6.dp,
                            ) {
                                Icon(
                                    imageVector = ringIcon,
                                    contentDescription = null,
                                    tint = ringColor,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                        ServiceBars(
                            tracker = tracker,
                            status = status,
                            mileageColor = mileageColor,
                            timeColor = timeColor,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier
                        .weight(10f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.02f))
                        .border(1.dp, Color.White.copy(alpha = 0.04f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (tracker.isMileageBased) {
                        CardStatRow("Last Done", "${tracker.lastDoneMileage} km")
                        CardStatRow("Target Due", "${tracker.targetMileage} km")
                        CardStatRow(
                            label = if (status.mileageRemaining <= 0) "Overdue" else "Remaining",
                            value = "${abs(status.mileageRemaining)} km",
                            valueColor = mileageColor,
                        )
                        if (tracker.isTimeBased) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 3.dp),
                                color = Color.White.copy(alpha = 0.10f),
                            )
                        }
                    }
                    if (tracker.isTimeBased) {
                        CardStatRow("Last Done", formatDate(tracker.lastDoneDate))
                        CardStatRow("Target Due", formatDate(tracker.targetDate))
                        CardStatRow(
                            label = if (status.timeRemaining <= 0) "Overdue" else "Remaining",
                            value = "${abs(status.timeRemaining)} d",
                            valueColor = timeColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceBars(
    tracker: TrackerWidget,
    status: TrackerStatus,
    mileageColor: Color,
    timeColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (tracker.isMileageBased) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Speed,
                    contentDescription = null,
                    tint = mileageColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                SleekProgressBar(
                    progress = status.mileageProgress,
                    activeColor = mileageColor,
                    height = 8.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (tracker.isTimeBased) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CalendarMonth,
                    contentDescription = null,
                    tint = timeColor,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                SleekProgressBar(
                    progress = status.timeProgress,
                    activeColor = timeColor,
                    height = 8.dp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
