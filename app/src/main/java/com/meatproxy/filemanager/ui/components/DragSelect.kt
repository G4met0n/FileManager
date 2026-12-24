package com.meatproxy.filemanager.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Tracks currently visible selectable item bounds in root coordinates so drag-to-select
 * works seamlessly across both 4-column grids and single-column lists without fragile index math.
 */
@Stable
class DragSelectState {
    private val itemBounds = HashMap<String, Rect>(64)

    var containerBounds: Rect = Rect.Zero
        internal set

    var isDragging by mutableStateOf(false)
        internal set

    internal var autoScrollSpeedPx by mutableFloatStateOf(0f)
    internal var lastPointerRootPos: Offset = Offset.Zero
    internal var onAutoScrollTick: (() -> Unit)? = null

    fun updateItemBounds(path: String, bounds: Rect) {
        itemBounds[path] = bounds
    }

    fun removeItemBounds(path: String) {
        itemBounds.remove(path)
    }

    /**
     * Finds the selectable item under [rootPos], with tolerant gap snapping so dragging across
     * grid gutters or row spacing never flickers or drops selection.
     */
    fun hitTest(rootPos: Offset, gapTolerancePx: Float = 24f): String? {
        // 1. Direct hit
        for ((path, rect) in itemBounds) {
            if (rect.contains(rootPos)) return path
        }
        // 2. Nearest item within gap tolerance (handles grid column gutters & row gaps smoothly)
        var bestPath: String? = null
        var bestDistSq = Float.MAX_VALUE
        for ((path, rect) in itemBounds) {
            if (rootPos.y >= rect.top - gapTolerancePx && rootPos.y <= rect.bottom + gapTolerancePx) {
                val clampedX = rootPos.x.coerceIn(rect.left, rect.right)
                val clampedY = rootPos.y.coerceIn(rect.top, rect.bottom)
                val dx = rootPos.x - clampedX
                val dy = rootPos.y - clampedY
                val distSq = dx * dx + dy * dy
                if (distSq < bestDistSq && distSq <= gapTolerancePx * gapTolerancePx * 4f) {
                    bestDistSq = distSq
                    bestPath = path
                }
            }
        }
        return bestPath
    }
}

@Composable
fun rememberDragSelectState(): DragSelectState = remember { DragSelectState() }

/**
 * Registers a selectable item's bounds in [state] while composed.
 */
fun Modifier.dragSelectItem(
    state: DragSelectState?,
    path: String
): Modifier {
    if (state == null) return this
    return composed {
        DisposableEffect(state, path) {
            onDispose { state.removeItemBounds(path) }
        }
        onGloballyPositioned { coords ->
            if (coords.isAttached) {
                state.updateItemBounds(path, coords.boundsInRoot())
            }
        }
    }
}

/**
 * Enables HyperOS-style drag-to-select on any [LazyListState] container:
 * - **From normal mode**: Long-press an item and slide in any direction without lifting to
 *   range-select across rows & columns (with smooth edge auto-scroll).
 * - **Already in selection mode**: Slide horizontally/diagonally across items immediately (or
 *   long-press and slide vertically) to range-select or range-deselect. Dragging backwards
 *   smoothly deselects items back to the pre-drag state. Pure vertical swipes still scroll normally.
 */
fun Modifier.dragSelectContainer(
    state: DragSelectState,
    listState: LazyListState,
    orderedPaths: List<String>,
    selectedPaths: Set<String>,
    onReplaceSelection: (Set<String>) -> Unit,
    orderedPathsProvider: (() -> List<String>)? = null
): Modifier = composed {
    val latestOrderedPaths by rememberUpdatedState(orderedPaths)
    val latestOrderedPathsProvider by rememberUpdatedState(orderedPathsProvider)
    val latestSelectedPaths by rememberUpdatedState(selectedPaths)
    val latestOnReplace by rememberUpdatedState(onReplaceSelection)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val edgeZonePx = with(density) { 72.dp.toPx() }
    val maxScrollPerFramePx = with(density) { 22.dp.toPx() }

    // Smooth 60fps edge auto-scroll while dragging near top or bottom of the list
    LaunchedEffect(state.isDragging) {
        if (!state.isDragging) return@LaunchedEffect
        while (state.isDragging) {
            withFrameNanos { }
            val speed = state.autoScrollSpeedPx
            if (speed != 0f) {
                listState.scrollBy(speed)
                state.onAutoScrollTick?.invoke()
            }
        }
    }

    this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                state.containerBounds = coords.boundsInRoot()
            }
        }
        .pointerInput(state, listState) {
            val touchSlop = viewConfiguration.touchSlop
            val longPressTimeout = viewConfiguration.longPressTimeoutMillis

            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val pointerId = down.id
                val downPos = down.position
                val downRootPos = state.containerBounds.topLeft + downPos
                val anchorPath = state.hitTest(downRootPos) ?: return@awaitEachGesture
                val downStartWallMs = System.currentTimeMillis()

                val wasSelectionMode = latestSelectedPaths.isNotEmpty()
                var dragActivated = false
                var activeOrderedPaths: List<String> = emptyList()
                var initialSelection: Set<String> = emptySet()
                var anchorIndex = -1
                var targetSelect = true
                var lastHoverIndex = -1

                fun resolvePaths(): List<String> {
                    if (activeOrderedPaths.isNotEmpty()) return activeOrderedPaths
                    val resolved = latestOrderedPathsProvider?.invoke() ?: latestOrderedPaths
                    activeOrderedPaths = resolved
                    return resolved
                }

                fun applyRangeAt(rootPos: Offset) {
                    val paths = resolvePaths()
                    if (paths.isEmpty() || anchorIndex !in paths.indices) return
                    val hitPath = state.hitTest(rootPos) ?: return
                    val hitIdx = paths.indexOf(hitPath)
                    if (hitIdx < 0 || hitIdx == lastHoverIndex) return
                    lastHoverIndex = hitIdx
                    val start = min(anchorIndex, hitIdx)
                    val end = max(anchorIndex, hitIdx)
                    val range = paths.subList(start, end + 1)
                    val updated = if (targetSelect) {
                        initialSelection + range
                    } else {
                        initialSelection - range.toSet()
                    }
                    latestOnReplace(updated)
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }

                fun activateDrag(currentRootPos: Offset) {
                    val paths = resolvePaths()
                    val idx = paths.indexOf(anchorPath)
                    if (idx < 0) return
                    dragActivated = true
                    state.isDragging = true
                    initialSelection = latestSelectedPaths
                    anchorIndex = idx
                    targetSelect = if (!wasSelectionMode) true else (anchorPath !in initialSelection)
                    lastHoverIndex = idx
                    val updated = if (targetSelect) {
                        initialSelection + anchorPath
                    } else {
                        initialSelection - anchorPath
                    }
                    latestOnReplace(updated)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    state.lastPointerRootPos = currentRootPos
                    state.onAutoScrollTick = { applyRangeAt(state.lastPointerRootPos) }
                    applyRangeAt(currentRootPos)
                }

                fun updateEdgeScroll(localY: Float) {
                    val height = state.containerBounds.height
                    if (height <= 0f) {
                        state.autoScrollSpeedPx = 0f
                        return
                    }
                    state.autoScrollSpeedPx = when {
                        localY < edgeZonePx -> {
                            val ratio = ((edgeZonePx - localY) / edgeZonePx).coerceIn(0f, 1f)
                            -maxScrollPerFramePx * ratio
                        }
                        localY > height - edgeZonePx -> {
                            val ratio = ((localY - (height - edgeZonePx)) / edgeZonePx).coerceIn(0f, 1f)
                            maxScrollPerFramePx * ratio
                        }
                        else -> 0f
                    }
                }

                var lastPos = downPos
                try {
                    while (true) {
                        val event = if (!dragActivated) {
                            val remaining = longPressTimeout - (System.currentTimeMillis() - downStartWallMs)
                            if (remaining <= 0L) {
                                null
                            } else {
                                withTimeoutOrNull(remaining) {
                                    awaitPointerEvent(pass = PointerEventPass.Initial)
                                }
                            }
                        } else {
                            awaitPointerEvent(pass = PointerEventPass.Initial)
                        }

                        if (event == null) {
                            // Long-press timeout elapsed while finger held still -> activate drag-select!
                            val currentRootPos = state.containerBounds.topLeft + lastPos
                            activateDrag(currentRootPos)
                            if (!dragActivated) break
                            updateEdgeScroll(lastPos.y)
                            continue
                        }

                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break

                        if (!change.pressed) {
                            if (dragActivated) {
                                change.consume()
                            }
                            break
                        }

                        lastPos = change.position
                        val dx = change.position.x - downPos.x
                        val dy = change.position.y - downPos.y
                        val distSq = dx * dx + dy * dy
                        val currentRootPos = state.containerBounds.topLeft + change.position

                        if (!dragActivated) {
                            if (distSq > touchSlop * touchSlop) {
                                if (wasSelectionMode && abs(dx) > abs(dy) * 0.8f) {
                                    // Instant horizontal/diagonal drag-select while already in selection mode
                                    change.consume()
                                    activateDrag(currentRootPos)
                                    updateEdgeScroll(change.position.y)
                                } else {
                                    // Vertical scroll or normal swipe: yield completely to LazyColumn
                                    break
                                }
                            }
                        } else {
                            change.consume()
                            state.lastPointerRootPos = currentRootPos
                            applyRangeAt(currentRootPos)
                            updateEdgeScroll(change.position.y)
                        }
                    }
                } finally {
                    state.isDragging = false
                    state.autoScrollSpeedPx = 0f
                    state.onAutoScrollTick = null
                }
            }
        }
}
