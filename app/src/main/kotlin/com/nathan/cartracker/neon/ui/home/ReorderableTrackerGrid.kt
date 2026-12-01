package com.nathan.cartracker.neon.ui.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.nathan.cartracker.neon.domain.model.CardHeight
import com.nathan.cartracker.neon.domain.model.CardWidth
import com.nathan.cartracker.neon.domain.model.TrackerType
import com.nathan.cartracker.neon.domain.model.TrackerWidget
import com.nathan.cartracker.neon.ui.theme.AppColors
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Pure, deterministic 2-column variable-span staggered placement result. */
data class TrackerGridPlacement(
    val id: String,
    val index: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    fun contains(px: Float, py: Float): Boolean =
        px in x..(x + width) && py in y..(y + height)
}

data class TrackerGridGeometry(
    val placements: List<TrackerGridPlacement>,
    val totalHeight: Float,
)

object StaggeredTrackerLayoutEngine {
    fun compute(
        trackers: List<TrackerWidget>,
        totalWidthPx: Float,
        spacingPx: Float,
        minSmallestHeightPx: Float,
        minFullHeightPx: Float,
    ): TrackerGridGeometry {
        if (trackers.isEmpty() || totalWidthPx <= 0f) {
            return TrackerGridGeometry(emptyList(), 0f)
        }

        val cellUnit = ((totalWidthPx - 7f * spacingPx) / 8f).coerceAtLeast(1f)
        val halfWidth = (totalWidthPx - spacingPx) / 2f
        val smallestHeight = max(minSmallestHeightPx, cellUnit * 2f + spacingPx)
        val fullHeight = max(minFullHeightPx, cellUnit * 3f + 2f * spacingPx)

        val colY = floatArrayOf(0f, 0f)
        val placements = ArrayList<TrackerGridPlacement>(trackers.size)

        trackers.forEachIndexed { index, tracker ->
            val isFullWidth = tracker.widthType == CardWidth.FULL || tracker.type == TrackerType.EVENT
            val isSmallest = tracker.heightType == CardHeight.SMALLEST && tracker.type != TrackerType.EVENT
            val itemHeight = if (isSmallest) smallestHeight else fullHeight

            if (isFullWidth) {
                val y = max(colY[0], colY[1])
                placements.add(
                    TrackerGridPlacement(
                        id = tracker.id,
                        index = index,
                        x = 0f,
                        y = y,
                        width = totalWidthPx,
                        height = itemHeight,
                    ),
                )
                val nextY = y + itemHeight + spacingPx
                colY[0] = nextY
                colY[1] = nextY
            } else {
                val col = if (colY[0] <= colY[1]) 0 else 1
                val x = if (col == 0) 0f else halfWidth + spacingPx
                val y = colY[col]
                placements.add(
                    TrackerGridPlacement(
                        id = tracker.id,
                        index = index,
                        x = x,
                        y = y,
                        width = halfWidth,
                        height = itemHeight,
                    ),
                )
                colY[col] = y + itemHeight + spacingPx
            }
        }

        val totalHeight = (max(colY[0], colY[1]) - spacingPx).coerceAtLeast(0f)
        return TrackerGridGeometry(placements = placements, totalHeight = totalHeight)
    }
}

/**
 * 2-column staggered grid supporting variable width (half/full) and height
 * (compact/full) tracker cards, with smooth long-press drag-and-drop reordering.
 */
@Composable
fun ReorderableTrackerGrid(
    trackers: List<TrackerWidget>,
    currentMileage: Int,
    onTrackerClick: (String) -> Unit,
    onReorder: (oldIndex: Int, newIndex: Int) -> Unit,
    modifier: Modifier = Modifier,
    spacing: Dp = 10.dp,
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    var workingTrackers by remember { mutableStateOf(trackers) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragInitialIndex by remember { mutableIntStateOf(-1) }
    var dragOriginTopLeft by remember { mutableStateOf(Offset.Zero) }
    var dragTotalDelta by remember { mutableStateOf(Offset.Zero) }
    var lastSwapPointer by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(trackers, draggingId) {
        if (draggingId == null) {
            workingTrackers = trackers
        }
    }

    val latestOnReorder by rememberUpdatedState(onReorder)
    val latestOnClick by rememberUpdatedState(onTrackerClick)

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val totalWidthPx = with(density) { maxWidth.toPx() }
        val spacingPx = with(density) { spacing.toPx() }
        val minSmallestPx = with(density) { 86.dp.toPx() }
        val minFullPx = with(density) { 136.dp.toPx() }
        val swapHysteresisPx = with(density) { 14.dp.toPx() }

        val geometry = remember(workingTrackers, totalWidthPx, spacingPx) {
            StaggeredTrackerLayoutEngine.compute(
                trackers = workingTrackers,
                totalWidthPx = totalWidthPx,
                spacingPx = spacingPx,
                minSmallestHeightPx = minSmallestPx,
                minFullHeightPx = minFullPx,
            )
        }
        val latestGeometry by rememberUpdatedState(geometry)
        val latestWorking by rememberUpdatedState(workingTrackers)

        val totalHeightDp = with(density) { geometry.totalHeight.toDp() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(totalHeightDp),
        ) {
            for (placement in geometry.placements) {
                val tracker = workingTrackers.getOrNull(placement.index) ?: continue
                key(tracker.id) {
                    val isDragging = draggingId == tracker.id

                    val animatedX by animateFloatAsState(
                        targetValue = placement.x,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "cardX",
                    )
                    val animatedY by animateFloatAsState(
                        targetValue = placement.y,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "cardY",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (isDragging) 1.03f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "cardScale",
                    )

                    val renderX = if (isDragging) dragOriginTopLeft.x + dragTotalDelta.x else animatedX
                    val renderY = if (isDragging) dragOriginTopLeft.y + dragTotalDelta.y else animatedY

                    val widthDp = with(density) { placement.width.toDp() }
                    val heightDp = with(density) { placement.height.toDp() }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(renderX.roundToInt(), renderY.roundToInt()) }
                            .size(width = widthDp, height = heightDp)
                            .zIndex(if (isDragging) 10f else 0f)
                            .scale(scale)
                            .then(
                                if (isDragging) {
                                    Modifier.shadow(
                                        elevation = 16.dp,
                                        shape = RoundedCornerShape(24.dp),
                                        ambientColor = AppColors.Gold,
                                        spotColor = AppColors.Gold,
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clip(RoundedCornerShape(24.dp))
                            .semantics {
                                role = Role.Button
                                onClick {
                                    latestOnClick(tracker.id)
                                    true
                                }
                            }
                            .pointerInput(tracker.id) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                                    val touchSlop = viewConfiguration.touchSlop
                                    var movedBeyondSlop = false
                                    var releasedCleanly = false

                                    val timedOut = withTimeoutOrNull(longPressTimeoutMs) {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (change.changedToUpIgnoreConsumed()) {
                                                if (!change.isConsumed) releasedCleanly = true
                                                break
                                            }
                                            if ((change.position - down.position).getDistance() > touchSlop) {
                                                movedBeyondSlop = true
                                                break
                                            }
                                        }
                                    } == null

                                    if (releasedCleanly && !movedBeyondSlop) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnClick(tracker.id)
                                        return@awaitEachGesture
                                    }

                                    if (!timedOut || movedBeyondSlop) {
                                        // User scrolled or cancelled — leave events unconsumed for parent verticalScroll.
                                        return@awaitEachGesture
                                    }

                                    // Long-press activated: begin drag reorder and consume moves.
                                    val startPlacement = latestGeometry.placements
                                        .firstOrNull { it.id == tracker.id } ?: return@awaitEachGesture
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    draggingId = tracker.id
                                    dragInitialIndex = startPlacement.index
                                    dragOriginTopLeft = Offset(startPlacement.x, startPlacement.y)
                                    dragTotalDelta = Offset.Zero
                                    lastSwapPointer = Offset.Zero

                                    var completed = false
                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (change.changedToUpIgnoreConsumed()) {
                                                change.consume()
                                                completed = true
                                                break
                                            }
                                            val dragAmount = change.positionChange()
                                            change.consume()
                                            if (dragAmount != Offset.Zero) {
                                                dragTotalDelta += dragAmount

                                                val currentList = latestWorking
                                                val currentPlacements = latestGeometry.placements
                                                val myIndex = currentList.indexOfFirst { it.id == tracker.id }
                                                val myPlacement = currentPlacements.getOrNull(myIndex)
                                                if (myIndex != -1 && myPlacement != null) {
                                                    val centerX = dragOriginTopLeft.x + dragTotalDelta.x + myPlacement.width / 2f
                                                    val centerY = dragOriginTopLeft.y + dragTotalDelta.y + myPlacement.height / 2f

                                                    val movedSinceSwap = hypot(
                                                        dragTotalDelta.x - lastSwapPointer.x,
                                                        dragTotalDelta.y - lastSwapPointer.y,
                                                    )
                                                    if (movedSinceSwap >= swapHysteresisPx || lastSwapPointer == Offset.Zero) {
                                                        val target = currentPlacements.firstOrNull { p ->
                                                            p.id != tracker.id && p.contains(centerX, centerY)
                                                        }
                                                        if (target != null && target.index != myIndex) {
                                                            val reordered = currentList.toMutableList()
                                                            val moved = reordered.removeAt(myIndex)
                                                            reordered.add(target.index, moved)
                                                            workingTrackers = reordered
                                                            lastSwapPointer = dragTotalDelta
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    } finally {
                                        val finalIndex = latestWorking.indexOfFirst { it.id == tracker.id }
                                        val initialIdx = dragInitialIndex
                                        draggingId = null
                                        dragInitialIndex = -1
                                        dragTotalDelta = Offset.Zero
                                        lastSwapPointer = Offset.Zero
                                        if (completed && initialIdx >= 0 && finalIndex >= 0 && initialIdx != finalIndex) {
                                            latestOnReorder(initialIdx, finalIndex)
                                        } else if (!completed) {
                                            workingTrackers = trackers
                                        }
                                    }
                                }
                            },
                    ) {
                        TrackerCard(
                            tracker = tracker,
                            currentMileage = currentMileage,
                        )
                    }
                }
            }
        }
    }
}
