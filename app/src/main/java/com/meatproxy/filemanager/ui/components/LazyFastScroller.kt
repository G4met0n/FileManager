package com.meatproxy.filemanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive, draggable HyperOS fast-scroller for LazyColumn (§1.5, §9.17).
 * - Tracks list scroll position smoothly along the vertical track (offset phase, 60 FPS).
 * - Dragging the thumb scrubs accurately through the list and shows a floating section label pill.
 * - Auto-hides when content fits on screen or 1.2 s after scrolling/dragging stops.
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
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(250)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(0, (activeFraction * trackHeightPx).roundToInt())
                }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 6.dp)
            ) {
                // Floating section pill while actively dragging
                AnimatedVisibility(
                    visible = isDragging && !currentLabel.isNullOrBlank(),
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(160))
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FmColors.PopupSurface,
                        shadowElevation = 6.dp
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

                // Generous touch target around the 38dp round thumb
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
                    Surface(
                        modifier = Modifier.size(thumbSizeDp),
                        shape = CircleShape,
                        color = FmColors.FastScrollerBg,
                        shadowElevation = if (FmColors.isDark) 4.dp else 6.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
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
