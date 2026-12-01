package com.nathan.cartracker.neon.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Circular progress ring with arbitrary content centered inside it.
 * Progress values above 1.0 render as a full ring.
 */
@Composable
fun ProgressRing(
    progress: Double,
    color: Color,
    size: Dp,
    strokeWidth: Dp,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val clamped = progress.toFloat().coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = clamped,
        animationSpec = tween(durationMillis = 600, easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)),
        label = "ringProgress",
    )

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
            val topLeft = Offset(inset, inset)

            // Background track
            drawArc(
                color = Color.White.copy(alpha = 0.05f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )

            // Foreground progress
            if (animatedProgress > 0f) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        content()
    }
}

/**
 * Animated horizontal glowing progress bar matching SleekProgressBar.
 */
@Composable
fun SleekProgressBar(
    progress: Double,
    activeColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
) {
    val target = progress.toFloat().coerceIn(0f, 1f)
    val isOverdue = progress >= 1.0
    var currentTarget by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(target) { currentTarget = target }

    val animatedValue by animateFloatAsState(
        targetValue = currentTarget,
        animationSpec = tween(durationMillis = 800, easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)),
        label = "sleekBar",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) {
        val radius = size.height / 2f
        val corner = CornerRadius(radius, radius)

        // Track
        drawRoundRect(
            color = Color.White.copy(alpha = 0.06f),
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )

        val fillWidth = (size.width * animatedValue).coerceAtLeast(0f)
        if (fillWidth > 0.5f) {
            // Subtle glow shadow underneath the bar
            val glowAlpha = if (isOverdue) 0.55f else 0.25f
            val blurRadius = if (isOverdue) 8.dp.toPx() else 4.dp.toPx()
            drawIntoCanvas { canvas ->
                val glowPaint = android.graphics.Paint().apply {
                    isAntiAlias = true
                    color = activeColor.copy(alpha = glowAlpha).toArgb()
                    maskFilter = android.graphics.BlurMaskFilter(
                        blurRadius,
                        android.graphics.BlurMaskFilter.Blur.NORMAL,
                    )
                }
                canvas.nativeCanvas.drawRoundRect(
                    0f,
                    1.dp.toPx(),
                    fillWidth,
                    size.height + 1.dp.toPx(),
                    radius,
                    radius,
                    glowPaint,
                )
            }

            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(activeColor.copy(alpha = 0.7f), activeColor),
                    startX = 0f,
                    endX = fillWidth,
                ),
                topLeft = Offset.Zero,
                size = Size(fillWidth, size.height),
                cornerRadius = corner,
            )
        }
    }
}
