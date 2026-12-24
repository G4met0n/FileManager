package com.meatproxy.filemanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.GlassRole
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive, draggable HyperOS fast-scroller for LazyColumn (§1.5, §9.17).
 * Uses GPU-composited translationY + FmGlassSurface so scrolling stays locked at 60/120 FPS.
 */
@Composable
fun LazyFastScroller(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    topPadding: Dp = 68.dp,
    bottomPadding: Dp = 112.dp,
    sectionLabelForIndex: (Int) -> String? = { null }
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val reducedMotion = FmMotion.isReducedMotion

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var isVisible by remember { mutableStateOf(false) }

    val isScrollable by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > info.visibleItemsInfo.size && info.totalItemsCount > 2
        }
    }

    val scrollFraction by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            val visible = info.visibleItemsInfo.size
            if (total <= visible || visible == 0) {
                0f
            } else {
                val maxFirstIndex = (total - visible).coerceAtLeast(1)
                val firstSize = info.visibleItemsInfo.firstOrNull()?.size?.coerceAtLeast(1) ?: 1
                val sub = (listState.firstVisibleItemScrollOffset.toFloat() / firstSize).coerceIn(0f, 1f)
                ((listState.firstVisibleItemIndex + sub) / maxFirstIndex.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    LaunchedEffect(listState.isScrollInProgress, isDragging, isScrollable) {
        if (!isScrollable) {
            isVisible = false
            return@LaunchedEffect
        }
        if (listState.isScrollInProgress || isDragging) {
            isVisible = true
        } else {
            delay(1200)
            isVisible = false
        }
    }

    val activeFraction = if (isDragging) dragFraction else scrollFraction
    val currentLabel = remember(activeFraction, isDragging, listState.firstVisibleItemIndex) {
        if (!isDragging) null
        else {
            val total = listState.layoutInfo.totalItemsCount
            val idx = if (total > 0) {
                (activeFraction * (total - 1)).roundToInt().coerceIn(0, total - 1)
            } else 0
            sectionLabelForIndex(idx)?.takeIf { it.isNotBlank() }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(top = topPadding, bottom = bottomPadding)
    ) {
        val thumbSizeDp = 38.dp
        val touchHeightDp = 52.dp
        val trackHeightPx = with(density) { (maxHeight - touchHeightDp).toPx().coerceAtLeast(1f) }

        AnimatedVisibility(
            visible = isVisible && isScrollable,
            enter = fadeIn(FmMotion.fadeSpec(140, reducedMotion)),
            exit = fadeOut(FmMotion.fadeSpec(220, reducedMotion)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .graphicsLayer {
                    translationY = activeFraction * trackHeightPx
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                AnimatedVisibility(
                    visible = isDragging && !currentLabel.isNullOrBlank(),
                    enter = fadeIn(FmMotion.fadeSpec(120, reducedMotion)) + scaleIn(
                        initialScale = if (reducedMotion) 1f else 0.86f,
                        animationSpec = FmMotion.floatSpec(FmMotion.Springs.PillFluid, reducedMotion)
                    ),
                    exit = fadeOut(FmMotion.fadeSpec(140, reducedMotion)) + scaleOut(
                        targetScale = if (reducedMotion) 1f else 0.9f,
                        animationSpec = FmMotion.floatSpec(FmMotion.Springs.SnappyControl, reducedMotion)
                    )
                ) {
                    FmGlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        role = GlassRole.FLOATING_CHROME
                    ) {
                        Text(
                            text = currentLabel.orEmpty(),
                            color = FmColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }

                if (isDragging && !currentLabel.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = touchHeightDp)
                        .pointerInput(trackHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragFraction = scrollFraction
                                    isDragging = true
                                },
                                onDragEnd = { isDragging = false },
                                onDragCancel = { isDragging = false },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val next = (dragFraction + dragAmount / trackHeightPx).coerceIn(0f, 1f)
                                    dragFraction = next
                                    val info = listState.layoutInfo
                                    val maxIndex = (info.totalItemsCount - info.visibleItemsInfo.size)
                                        .coerceAtLeast(0)
                                    val targetIndex = (next * maxIndex).roundToInt().coerceIn(0, maxIndex)
                                    scope.launch {
                                        listState.scrollToItem(targetIndex)
                                    }
                                }
                            )
                        },
                    contentAlignment = Alignment.CenterEnd
                ) {
                    FmGlassSurface(
                        shape = CircleShape,
                        role = GlassRole.FLOATING_CHROME,
                        containerColorOverride = FmColors.FastScrollerBg,
                        modifier = Modifier.size(thumbSizeDp)
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UnfoldMore,
                                contentDescription = "Fast scroll",
                                tint = FmColors.FastScrollerIcon,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
