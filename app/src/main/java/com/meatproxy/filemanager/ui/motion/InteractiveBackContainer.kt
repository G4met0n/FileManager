package com.meatproxy.filemanager.ui.motion

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Interactive HyperOS 4 + iOS fluid back container supporting:
 * 1. Native Android 13–15 [PredictiveBackHandler] live progress tracking.
 * 2. Left-edge horizontal swipe gesture with [VelocityTracker] velocity handoff on all API levels.
 * 3. GPU-composited translationX, scale, and dynamic corner-radius morphing (`0dp -> 28dp`).
 * 4. Automatic instant pass-through under Performance Mode / Reduced Motion.
 */
@Composable
fun InteractiveBackContainer(
    enabled: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = FmMotion.isReducedMotion
    val latestOnBack = rememberUpdatedState(onBack)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val edgeSlopPx = with(density) { 28.dp.toPx() }
    val maxCornerDp = 28.dp
    val progress = remember { Animatable(0f) }

    if (enabled && !reducedMotion) {
        PredictiveBackHandler(enabled = true) { backEvents ->
            try {
                backEvents.collect { event ->
                    progress.snapTo(event.progress.coerceIn(0f, 1f))
                }
                progress.animateTo(1f, animationSpec = FmMotion.Springs.ScreenPush)
                latestOnBack.value()
            } catch (_: CancellationException) {
                progress.animateTo(0f, animationSpec = FmMotion.Springs.ScreenPush)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .let { m ->
                if (enabled && !reducedMotion) {
                    m.pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        var isEdgeGesture = false
                        detectHorizontalDragGestures(
                            onDragStart = { start ->
                                isEdgeGesture = start.x <= edgeSlopPx
                                velocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                if (!isEdgeGesture) return@detectHorizontalDragGestures
                                isEdgeGesture = false
                                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                val velFraction = (velocityTracker.calculateVelocity().x / widthPx).coerceIn(-8f, 8f)
                                val shouldPop = progress.value > 0.32f || velFraction > 1.2f
                                scope.launch {
                                    if (shouldPop) {
                                        progress.animateTo(
                                            targetValue = 1f,
                                            initialVelocity = velFraction,
                                            animationSpec = FmMotion.Springs.ScreenPush
                                        )
                                        latestOnBack.value()
                                    } else {
                                        progress.animateTo(
                                            targetValue = 0f,
                                            initialVelocity = velFraction,
                                            animationSpec = FmMotion.Springs.ScreenPush
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                if (!isEdgeGesture) return@detectHorizontalDragGestures
                                isEdgeGesture = false
                                scope.launch {
                                    progress.animateTo(0f, animationSpec = FmMotion.Springs.ScreenPush)
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                if (!isEdgeGesture) return@detectHorizontalDragGestures
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val widthPx = size.width.toFloat().coerceAtLeast(1f)
                                val next = (progress.value + dragAmount / widthPx).coerceIn(0f, 1f)
                                scope.launch { progress.snapTo(next) }
                            }
                        )
                    }
                } else {
                    m
                }
            }
            .graphicsLayer {
                val p = progress.value.coerceIn(0f, 1f)
                if (p > 0.001f) {
                    translationX = size.width * p * 0.45f
                    val s = 1f - p * 0.06f
                    scaleX = s
                    scaleY = s
                    shape = RoundedCornerShape(maxCornerDp * p)
                    clip = true
                }
            }
    ) {
        content()
    }
}
