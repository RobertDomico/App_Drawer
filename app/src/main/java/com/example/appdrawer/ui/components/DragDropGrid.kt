package com.example.appdrawer.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Stable
class GridDragDropState(
    val lazyGridState: LazyGridState,
    private val haptic: HapticFeedback,
    val longPressSlopPx: Float,
    private val dragThresholdPx: Float,
    private val edgeScrollZonePx: Float,
    private val maxScrollStepPx: Float,
) {
    var headerItemCount: Int = 0
    var itemCount: Int = 0
    var canDragCallback: (dataIndex: Int) -> Boolean = { true }
    var canDropCallback: (dataIndex: Int) -> Boolean = { true }
    var onMoveCallback: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> }
    var canDropOnTargetCallback: (fromIndex: Int, targetIndex: Int) -> Boolean = { _, _ -> false }
    var onDropOnTargetCallback: ((fromIndex: Int, targetIndex: Int) -> Unit)? = null
    var isPointerOutsideCallback: (pointerInGrid: Offset) -> Boolean = { false }
    var onDropOutsideCallback: ((fromIndex: Int) -> Unit)? = null
    var onLongPressWithoutDragCallback: (dataIndex: Int) -> Unit = {}

    var draggingKey by mutableStateOf<Any?>(null)
        private set

    var draggingDataIndex by mutableStateOf<Int?>(null)
        private set

    var hoveredDropTargetKey by mutableStateOf<Any?>(null)
        private set

    var hoveredDropTargetDataIndex by mutableStateOf<Int?>(null)
        private set

    var isDraggedOutside by mutableStateOf(false)
        private set

    var pointerPosition by mutableStateOf(Offset.Zero)
        private set

    var grabOffset by mutableStateOf(Offset.Zero)
        private set

    var draggedItemSize by mutableStateOf(IntSize.Zero)
        private set

    var autoScrollSpeed by mutableFloatStateOf(0f)
        private set

    private var startPointerPosition: Offset = Offset.Zero
    private var hasDraggedBeyondSlop: Boolean = false

    val isDragging: Boolean
        get() = draggingKey != null

    val isDropTargetMode: Boolean
        get() = onDropOnTargetCallback != null

    fun onDragStart(offset: Offset): Boolean {
        val layoutInfo = lazyGridState.layoutInfo
        val beforePadding = layoutInfo.beforeContentPadding
        val hit = findItemAt(
            x = offset.x,
            y = offset.y - beforePadding,
            items = layoutInfo.visibleItemsInfo,
            insetFraction = 0f,
        ) ?: return false

        val dataIdx = hit.index - headerItemCount
        if (dataIdx !in 0 until itemCount) return false

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (!canDragCallback(dataIdx)) {
            onLongPressWithoutDragCallback(dataIdx)
            return true
        }

        draggingKey = hit.key
        draggingDataIndex = dataIdx
        hoveredDropTargetKey = null
        hoveredDropTargetDataIndex = null
        isDraggedOutside = false
        startPointerPosition = offset
        pointerPosition = offset
        val itemTopLeft = Offset(
            x = hit.offset.x.toFloat(),
            y = (hit.offset.y + beforePadding).toFloat(),
        )
        grabOffset = offset - itemTopLeft
        draggedItemSize = hit.size
        hasDraggedBeyondSlop = false
        autoScrollSpeed = 0f
        return true
    }

    fun onDrag(dragAmount: Offset) {
        if (draggingKey == null) return
        pointerPosition += dragAmount
        if (!hasDraggedBeyondSlop && (pointerPosition - startPointerPosition).getDistance() > dragThresholdPx) {
            hasDraggedBeyondSlop = true
        }
        if (hasDraggedBeyondSlop) {
            val outside = (onDropOutsideCallback != null) && isPointerOutsideCallback(pointerPosition)
            if (outside) {
                if (!isDraggedOutside) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                isDraggedOutside = true
                hoveredDropTargetKey = null
                hoveredDropTargetDataIndex = null
                autoScrollSpeed = 0f
            } else {
                isDraggedOutside = false
                updateTargetAtCurrentPointer()
                updateAutoScrollSpeed()
            }
        }
    }

    fun onDragEnd() {
        if (draggingKey == null) return
        val wasDrag = hasDraggedBeyondSlop
        val wasOutside = isDraggedOutside
        val dataIdx = draggingDataIndex
        val dropTargetIdx = hoveredDropTargetDataIndex
        val dropCallback = onDropOnTargetCallback
        val dropOutsideCallback = onDropOutsideCallback
        reset()
        if (!wasDrag && dataIdx != null && dataIdx in 0 until itemCount) {
            onLongPressWithoutDragCallback(dataIdx)
        } else if (
            wasDrag &&
            wasOutside &&
            dropOutsideCallback != null &&
            dataIdx != null &&
            dataIdx in 0 until itemCount
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            dropOutsideCallback(dataIdx)
        } else if (
            wasDrag &&
            dropCallback != null &&
            dataIdx != null &&
            dropTargetIdx != null &&
            dataIdx in 0 until itemCount &&
            dropTargetIdx in 0 until itemCount
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            dropCallback(dataIdx, dropTargetIdx)
        }
    }

    fun onDragCancel() {
        reset()
    }

    fun updateTargetAtCurrentPointer() {
        if (isDropTargetMode) {
            updateHoveredDropTarget()
        } else {
            checkForSwapAtCurrentPointer()
        }
    }

    private fun updateHoveredDropTarget() {
        val currentKey = draggingKey ?: return
        val currentDataIdx = draggingDataIndex ?: return
        val layoutInfo = lazyGridState.layoutInfo
        val target = findItemAt(
            x = pointerPosition.x,
            y = pointerPosition.y - layoutInfo.beforeContentPadding,
            items = layoutInfo.visibleItemsInfo,
            insetFraction = 0.08f,
        )
        val targetDataIdx = target?.let { it.index - headerItemCount }
        val isValidTarget = target != null &&
            target.key != currentKey &&
            targetDataIdx != null &&
            targetDataIdx in 0 until itemCount &&
            canDropOnTargetCallback(currentDataIdx, targetDataIdx)

        if (isValidTarget) {
            if (hoveredDropTargetKey != target.key) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            hoveredDropTargetKey = target.key
            hoveredDropTargetDataIndex = targetDataIdx
        } else {
            hoveredDropTargetKey = null
            hoveredDropTargetDataIndex = null
        }
    }

    private fun checkForSwapAtCurrentPointer() {
        val currentKey = draggingKey ?: return
        val currentDataIdx = draggingDataIndex ?: return
        val layoutInfo = lazyGridState.layoutInfo
        val target = findItemAt(
            x = pointerPosition.x,
            y = pointerPosition.y - layoutInfo.beforeContentPadding,
            items = layoutInfo.visibleItemsInfo,
            insetFraction = 0.14f,
        ) ?: return

        if (target.key == currentKey) return
        val targetDataIdx = target.index - headerItemCount
        if (
            targetDataIdx !in 0 until itemCount ||
            targetDataIdx == currentDataIdx ||
            !canDropCallback(targetDataIdx)
        ) {
            return
        }

        onMoveCallback(currentDataIdx, targetDataIdx)
        draggingDataIndex = targetDataIdx
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    private fun updateAutoScrollSpeed() {
        val viewportHeight = lazyGridState.layoutInfo.viewportSize.height.toFloat()
        if (viewportHeight <= 0f) {
            autoScrollSpeed = 0f
            return
        }
        val y = pointerPosition.y
        autoScrollSpeed = when {
            y < edgeScrollZonePx -> {
                val factor = ((edgeScrollZonePx - y) / edgeScrollZonePx).coerceIn(0f, 1f)
                -maxScrollStepPx * factor
            }

            y > viewportHeight - edgeScrollZonePx -> {
                val factor = ((y - (viewportHeight - edgeScrollZonePx)) / edgeScrollZonePx)
                    .coerceIn(0f, 1f)
                maxScrollStepPx * factor
            }

            else -> 0f
        }
    }

    private fun findItemAt(
        x: Float,
        y: Float,
        items: List<LazyGridItemInfo>,
        insetFraction: Float,
    ): LazyGridItemInfo? {
        for (item in items) {
            if (item.index < headerItemCount) continue
            val insetX = item.size.width * insetFraction
            val insetY = item.size.height * insetFraction
            val left = item.offset.x + insetX
            val right = item.offset.x + item.size.width - insetX
            val top = item.offset.y + insetY
            val bottom = item.offset.y + item.size.height - insetY
            if (x in left..right && y in top..bottom) {
                return item
            }
        }
        return null
    }

    private fun reset() {
        draggingKey = null
        draggingDataIndex = null
        hoveredDropTargetKey = null
        hoveredDropTargetDataIndex = null
        isDraggedOutside = false
        autoScrollSpeed = 0f
        hasDraggedBeyondSlop = false
    }
}

@Composable
fun rememberGridDragDropState(
    lazyGridState: LazyGridState,
    headerItemCount: Int,
    itemCount: Int,
    onMove: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onLongPressWithoutDrag: (dataIndex: Int) -> Unit,
    canDrag: (dataIndex: Int) -> Boolean = { true },
    canDrop: (dataIndex: Int) -> Boolean = { true },
    canDropOnTarget: (fromIndex: Int, targetIndex: Int) -> Boolean = { _, _ -> false },
    onDropOnTarget: ((fromIndex: Int, targetIndex: Int) -> Unit)? = null,
    isPointerOutside: (pointerInGrid: Offset) -> Boolean = { false },
    onDropOutside: ((fromIndex: Int) -> Unit)? = null,
    edgeScrollZone: Dp = 64.dp,
    maxScrollStep: Dp = 18.dp,
): GridDragDropState {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val edgeScrollZonePx = with(density) { edgeScrollZone.toPx() }
    val maxScrollStepPx = with(density) { maxScrollStep.toPx() }
    val longPressSlopPx = maxOf(viewConfig.touchSlop * 2f, with(density) { 20.dp.toPx() })
    val dragThresholdPx = maxOf(viewConfig.touchSlop * 2f, with(density) { 20.dp.toPx() })

    val state = remember(lazyGridState, edgeScrollZonePx, maxScrollStepPx) {
        GridDragDropState(
            lazyGridState = lazyGridState,
            haptic = haptic,
            longPressSlopPx = longPressSlopPx,
            dragThresholdPx = dragThresholdPx,
            edgeScrollZonePx = edgeScrollZonePx,
            maxScrollStepPx = maxScrollStepPx,
        )
    }

    state.headerItemCount = headerItemCount
    state.itemCount = itemCount
    state.canDragCallback = canDrag
    state.canDropCallback = canDrop
    state.onMoveCallback = onMove
    state.canDropOnTargetCallback = canDropOnTarget
    state.onDropOnTargetCallback = onDropOnTarget
    state.isPointerOutsideCallback = isPointerOutside
    state.onDropOutsideCallback = onDropOutside
    state.onLongPressWithoutDragCallback = onLongPressWithoutDrag

    LaunchedEffect(state.draggingKey) {
        if (state.draggingKey != null) {
            while (true) {
                val speed = state.autoScrollSpeed
                if (speed != 0f) {
                    lazyGridState.scrollBy(speed)
                    state.updateTargetAtCurrentPointer()
                }
                delay(16.milliseconds)
            }
        }
    }

    return state
}

fun Modifier.gridDragDropGesture(
    dragDropState: GridDragDropState,
    enabled: Boolean = true,
): Modifier {
    if (!enabled) return this
    return this.pointerInput(dragDropState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val longPress = awaitLongPress(
                down = down,
                slopPx = dragDropState.longPressSlopPx,
            ) ?: return@awaitEachGesture

            val handled = dragDropState.onDragStart(longPress.position)
            if (!handled) return@awaitEachGesture

            // Consume all subsequent events on PointerEventPass.Initial so child clickable()
            // never receives the UP event and never launches the app after a long press.
            var lastPosition = longPress.position
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    dragDropState.onDragCancel()
                    break
                }
                if (!change.pressed) {
                    change.consume()
                    dragDropState.onDragEnd()
                    break
                }
                val delta = change.position - lastPosition
                lastPosition = change.position
                change.consume()
                if (dragDropState.isDragging && delta != Offset.Zero) {
                    dragDropState.onDrag(delta)
                }
            }
        }
    }
}

private suspend fun AwaitPointerEventScope.awaitLongPress(
    down: PointerInputChange,
    slopPx: Float,
): PointerInputChange? {
    var currentChange = down
    var canceled = false
    val result = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null || !change.pressed || change.isConsumed) {
                canceled = true
                return@withTimeoutOrNull false
            }
            currentChange = change
            if ((change.position - down.position).getDistance() > slopPx) {
                canceled = true
                return@withTimeoutOrNull false
            }
        }
    }
    return if (result == null && !canceled) currentChange else null
}

@Composable
fun DragOverlayItem(
    dragDropState: GridDragDropState,
    modifier: Modifier = Modifier,
    isOverDropTarget: Boolean = false,
    originOffset: Offset = Offset.Zero,
    content: @Composable () -> Unit,
) {
    if (!dragDropState.isDragging) return
    val density = LocalDensity.current
    val size = dragDropState.draggedItemSize
    if (size.width <= 0 || size.height <= 0) return

    val widthDp = with(density) { size.width.toDp() }
    val heightDp = with(density) { size.height.toDp() }
    val topLeft = originOffset + dragDropState.pointerPosition - dragDropState.grabOffset
    val overlayScale by animateFloatAsState(
        targetValue = if (isOverDropTarget) 0.86f else 1.08f,
        animationSpec = tween(durationMillis = 120),
        label = "dragOverlayScale",
    )
    val overlayAlpha by animateFloatAsState(
        targetValue = if (isOverDropTarget) 0.88f else 0.96f,
        animationSpec = tween(durationMillis = 120),
        label = "dragOverlayAlpha",
    )

    Box(
        modifier = modifier
            .offset { IntOffset(topLeft.x.roundToInt(), topLeft.y.roundToInt()) }
            .size(width = widthDp, height = heightDp)
            .graphicsLayer {
                scaleX = overlayScale
                scaleY = overlayScale
                alpha = overlayAlpha
            },
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.9f),
            shadowElevation = 10.dp,
            tonalElevation = 4.dp,
        ) {
            content()
        }
    }
}
