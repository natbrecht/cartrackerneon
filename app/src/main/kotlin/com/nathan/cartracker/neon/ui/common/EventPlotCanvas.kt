package com.nathan.cartracker.neon.ui.common

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import com.nathan.cartracker.neon.R
import com.nathan.cartracker.neon.domain.formatting.epochMillisToLocalDateTime
import com.nathan.cartracker.neon.domain.formatting.formatDateShort
import com.nathan.cartracker.neon.domain.formatting.formatFixed
import com.nathan.cartracker.neon.domain.formatting.toEpochMillis
import com.nathan.cartracker.neon.domain.model.EventLog
import com.nathan.cartracker.neon.ui.theme.AppColors
import java.time.LocalDateTime
import kotlin.math.hypot
import kotlin.math.max

/**
 * Custom scatter plot of logged occurrences against time or odometer distance,
 * matching `CustomPlotWidget` in both mini (home card) and full interactive modes.
 */
@Composable
fun EventOccurrencePlot(
    eventLogs: List<EventLog>,
    useMileageAxis: Boolean,
    modifier: Modifier = Modifier,
    themeColor: Color = AppColors.Gold,
    isMini: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val regularTypeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.outfit_regular) ?: Typeface.DEFAULT
    }
    val boldTypeface = remember(context) {
        ResourcesCompat.getFont(context, R.font.outfit_bold) ?: Typeface.DEFAULT_BOLD
    }

    var selectedIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(useMileageAxis, eventLogs.size) {
        selectedIndex = null
    }

    val sortedLogs = remember(eventLogs, useMileageAxis) {
        if (useMileageAxis) {
            eventLogs.sortedBy { it.mileage }
        } else {
            eventLogs.sortedBy { it.date }
        }
    }

    val chronologicalLogs = remember(eventLogs) {
        eventLogs.sortedBy { it.date }
    }

    val (minX, maxX) = remember(sortedLogs, useMileageAxis) {
        if (sortedLogs.isEmpty()) {
            if (useMileageAxis) {
                0.0 to 1000.0
            } else {
                val now = LocalDateTime.now()
                now.minusDays(30).toEpochMillis().toDouble() to now.toEpochMillis().toDouble()
            }
        } else if (useMileageAxis) {
            var lo = sortedLogs.first().mileage.toDouble()
            var hi = sortedLogs.last().mileage.toDouble()
            if (lo == hi) {
                lo = max(0.0, lo - 500.0)
                hi += 500.0
            }
            lo to hi
        } else {
            var lo = sortedLogs.first().date.toEpochMillis().toDouble()
            var hi = sortedLogs.last().date.toEpochMillis().toDouble()
            if (lo == hi) {
                val dayMs = 24.0 * 60.0 * 60.0 * 1000.0
                lo -= dayMs
                hi += dayMs
            }
            lo to hi
        }
    }

    val minY = 0.0
    val maxY = max(5.0, chronologicalLogs.size.toDouble() + 1.0)

    val hitRadiusPx = with(density) { 32.dp.toPx() }
    val leftPadPx = with(density) { (if (isMini) 15.dp else 35.dp).toPx() }
    val rightPadPx = with(density) { (if (isMini) 5.dp else 15.dp).toPx() }
    val topPadPx = with(density) { (if (isMini) 5.dp else 15.dp).toPx() }
    val bottomPadPx = with(density) { (if (isMini) 15.dp else 25.dp).toPx() }

    val tapModifier = if (isMini) {
        Modifier
    } else {
        Modifier.pointerInput(sortedLogs, chronologicalLogs, useMileageAxis, minX, maxX, maxY) {
            detectTapGestures { offset ->
                if (sortedLogs.isEmpty()) return@detectTapGestures
                val chartW = size.width - leftPadPx - rightPadPx
                val chartH = size.height - topPadPx - bottomPadPx
                if (chartW <= 0f || chartH <= 0f) return@detectTapGestures

                var bestDist = Float.POSITIVE_INFINITY
                var bestIdx: Int? = null
                sortedLogs.forEachIndexed { idx, log ->
                    val xVal = if (useMileageAxis) {
                        log.mileage.toDouble()
                    } else {
                        log.date.toEpochMillis().toDouble()
                    }
                    val xRatio = ((xVal - minX) / (maxX - minX)).toFloat()
                    val logIdx = chronologicalLogs.indexOfFirst { it.id == log.id }
                    val logNum = if (logIdx >= 0) logIdx + 1 else 1
                    val yRatio = ((logNum.toDouble() - minY) / (maxY - minY)).toFloat()

                    val px = leftPadPx + xRatio * chartW
                    val py = topPadPx + (1f - yRatio) * chartH
                    val dist = hypot(offset.x - px, offset.y - py)
                    if (dist < bestDist && dist < hitRadiusPx) {
                        bestDist = dist
                        bestIdx = idx
                    }
                }
                if (bestIdx != selectedIndex) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                selectedIndex = if (selectedIndex == bestIdx) null else bestIdx
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(tapModifier),
    ) {
        val chartW = size.width - leftPadPx - rightPadPx
        val chartH = size.height - topPadPx - bottomPadPx
        if (chartW <= 0f || chartH <= 0f) return@Canvas

        // Y gridlines & labels at exact integer steps
        val yMaxInt = maxY.toInt()
        val yMinInt = minY.toInt()
        val range = maxY - minY
        val step = when {
            range > 50.0 -> 10
            range > 20.0 -> 5
            range > 10.0 -> 2
            else -> 1
        }

        val yLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AppColors.TextSecondary.toArgb()
            textSize = 10.dp.toPx()
            typeface = boldTypeface
            textAlign = Paint.Align.RIGHT
        }

        var yVal = yMinInt
        while (yVal <= yMaxInt) {
            val yRatio = ((yVal.toDouble() - minY) / (maxY - minY)).toFloat()
            val py = topPadPx + (1f - yRatio) * chartH
            drawLine(
                color = AppColors.BorderLight,
                start = Offset(leftPadPx, py),
                end = Offset(size.width - rightPadPx, py),
                strokeWidth = 1.dp.toPx(),
            )
            if (!isMini) {
                drawIntoCanvas { canvas ->
                    val fm = yLabelPaint.fontMetrics
                    val baseline = py - (fm.ascent + fm.descent) / 2f
                    canvas.nativeCanvas.drawText(
                        yVal.toString(),
                        leftPadPx - 6.dp.toPx(),
                        baseline,
                        yLabelPaint,
                    )
                }
            }
            yVal += step
        }

        // X axis labels
        if (!isMini && sortedLogs.isNotEmpty()) {
            val xValues = mutableListOf(minX, maxX)
            if (maxX - minX > 0.001) {
                xValues.add(minX + (maxX - minX) / 2.0)
            }
            val xLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AppColors.TextSecondary.toArgb()
                textSize = 9.dp.toPx()
                typeface = regularTypeface
                textAlign = Paint.Align.LEFT
            }
            val labelY = size.height - bottomPadPx + 6.dp.toPx() - xLabelPaint.fontMetrics.ascent

            for (xv in xValues) {
                val text = formatXLabel(xv, useMileageAxis)
                val xRatio = ((xv - minX) / (maxX - minX)).toFloat()
                val px = leftPadPx + xRatio * chartW
                val textW = xLabelPaint.measureText(text)
                val clampedX = (px - textW / 2f).coerceIn(leftPadPx, (size.width - rightPadPx - textW).coerceAtLeast(leftPadPx))
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawText(text, clampedX, labelY, xLabelPaint)
                }
            }
        }

        // Empty state
        if (sortedLogs.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AppColors.TextSecondary.copy(alpha = 0.6f).toArgb()
                textSize = (if (isMini) 10.dp else 12.dp).toPx()
                typeface = Typeface.create(regularTypeface, Typeface.ITALIC)
                textAlign = Paint.Align.CENTER
            }
            val text = if (isMini) "No logs" else "No logged occurrences yet"
            val fm = emptyPaint.fontMetrics
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    text,
                    leftPadPx + chartW / 2f,
                    topPadPx + chartH / 2f - (fm.ascent + fm.descent) / 2f,
                    emptyPaint,
                )
            }
            return@Canvas
        }

        // Compute pixel coordinates for logs
        val points = sortedLogs.map { log ->
            val xVal = if (useMileageAxis) {
                log.mileage.toDouble()
            } else {
                log.date.toEpochMillis().toDouble()
            }
            val xRatio = ((xVal - minX) / (maxX - minX)).toFloat()
            val logIdx = chronologicalLogs.indexOfFirst { it.id == log.id }
            val logNum = if (logIdx >= 0) logIdx + 1 else 1
            val yRatio = ((logNum.toDouble() - minY) / (maxY - minY)).toFloat()
            Offset(
                x = leftPadPx + xRatio * chartW,
                y = topPadPx + (1f - yRatio) * chartH,
            )
        }

        val dotRadius = (if (isMini) 3.5.dp else 5.dp).toPx()
        val borderStroke = (if (isMini) 1.5.dp else 2.dp).toPx()

        for (pt in points) {
            drawCircle(color = Color.White, radius = dotRadius, center = pt)
            drawCircle(
                color = themeColor,
                radius = dotRadius,
                center = pt,
                style = Stroke(width = borderStroke),
            )
        }

        // Selected point highlight + tooltip
        val selIdx = selectedIndex
        if (!isMini && selIdx != null && selIdx in points.indices) {
            val pt = points[selIdx]
            val log = sortedLogs[selIdx]

            drawCircle(
                color = themeColor.copy(alpha = 0.4f),
                radius = dotRadius + 4.dp.toPx(),
                center = pt,
            )
            drawCircle(
                color = themeColor,
                radius = dotRadius,
                center = pt,
            )

            drawIntoCanvas { canvas ->
                val logIdx = chronologicalLogs.indexOfFirst { it.id == log.id }
                val logNumber = if (logIdx >= 0) logIdx + 1 else 1
                val lines = buildList {
                    add("Log #$logNumber")
                    add("Severity: ${formatFixed(log.severity, 1)}")
                    add(
                        if (useMileageAxis) {
                            "Odo: ${log.mileage} km"
                        } else {
                            "Date: ${formatDateShort(log.date)}"
                        },
                    )
                    val trimmed = log.notes.trim()
                    if (trimmed.isNotEmpty()) {
                        add(if (trimmed.length > 25) "${trimmed.take(22)}..." else trimmed)
                    }
                }

                val paints = lines.mapIndexed { idx, _ ->
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = (if (idx == 0) 10.dp else 9.dp).toPx()
                        color = if (idx == 0) {
                            Color.White.toArgb()
                        } else {
                            Color.White.copy(alpha = 0.72f).toArgb()
                        }
                        typeface = when (idx) {
                            0 -> boldTypeface
                            3 -> Typeface.create(regularTypeface, Typeface.ITALIC)
                            else -> regularTypeface
                        }
                    }
                }

                val maxTextW = lines.indices.maxOf { i -> paints[i].measureText(lines[i]) }
                    .coerceAtLeast(80.dp.toPx())
                val padH = 8.dp.toPx()
                val padV = 6.dp.toPx()
                val lineStep = 12.5.dp.toPx()
                val tooltipW = maxTextW + padH * 2f
                val tooltipH = lines.size * lineStep + padV * 2f

                var tx = pt.x - tooltipW / 2f
                var ty = pt.y - tooltipH - 10.dp.toPx()
                if (tx < leftPadPx) tx = leftPadPx
                if (tx + tooltipW > size.width - rightPadPx) {
                    tx = (size.width - rightPadPx - tooltipW).coerceAtLeast(leftPadPx)
                }
                if (ty < topPadPx) {
                    ty = pt.y + 12.dp.toPx()
                }

                val rect = RectF(tx, ty, tx + tooltipW, ty + tooltipH)
                val cornerR = 8.dp.toPx()

                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.Black.copy(alpha = 0.35f).toArgb()
                    maskFilter = BlurMaskFilter(4.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AppColors.SurfaceElevated.toArgb()
                    style = Paint.Style.FILL
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = themeColor.copy(alpha = 0.5f).toArgb()
                    style = Paint.Style.STROKE
                    strokeWidth = 1.dp.toPx()
                }

                val native = canvas.nativeCanvas
                native.drawRoundRect(rect, cornerR, cornerR, shadowPaint)
                native.drawRoundRect(rect, cornerR, cornerR, bgPaint)
                native.drawRoundRect(rect, cornerR, cornerR, borderPaint)

                var baselineY = ty + padV - paints[0].fontMetrics.ascent
                lines.forEachIndexed { idx, line ->
                    native.drawText(line, tx + padH, baselineY, paints[idx])
                    baselineY += lineStep
                }
            }
        }
    }
}

private fun formatXLabel(value: Double, useMileageAxis: Boolean): String =
    if (useMileageAxis) {
        if (value >= 1000.0) "${formatFixed(value / 1000.0, 1)}k km" else "${value.toInt()} km"
    } else {
        formatDateShort(epochMillisToLocalDateTime(value.toLong()))
    }
