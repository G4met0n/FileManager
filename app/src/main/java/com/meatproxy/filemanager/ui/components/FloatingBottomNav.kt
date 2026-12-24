package com.meatproxy.filemanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.theme.FmColors
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MainTab {
    RECENT,
    BROWSE
}

/**
 * Floating bottom navigation pill (Recent / Browse) + separate circular Search button (§2).
 * Supports both tapping and smooth HyperOS-style horizontal swiping across the pill with
 * liquid-glass stretch and real-time bubble tracking.
 */
@Composable
fun FloatingBottomNavigation(
    visible: Boolean,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { it / 2 },
        exit = fadeOut() + slideOutVertically { it / 2 },
        modifier = modifier
    ) {
        val bgColor = FmColors.Background
        val isDark = FmColors.isDark
        val haptic = LocalHapticFeedback.current
        val latestSelectedTab by rememberUpdatedState(selectedTab)
        val latestOnSelectTab by rememberUpdatedState(onSelectTab)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            bgColor.copy(alpha = 0.78f),
                            bgColor.copy(alpha = 0.96f)
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(top = 18.dp, bottom = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                var isDragging by remember { mutableStateOf(false) }
                var dragFraction by remember { mutableFloatStateOf(if (selectedTab == MainTab.RECENT) 0f else 1f) }

                val targetIndex = if (selectedTab == MainTab.RECENT) 0f else 1f
                val settledFraction by animateFloatAsState(
                    targetValue = targetIndex,
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "nav_bubble"
                )
                val activeFraction = if (isDragging) dragFraction else settledFraction

                val dragScaleX by animateFloatAsState(
                    targetValue = if (isDragging) 1.09f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "drag_scale_x"
                )
                val dragScaleY by animateFloatAsState(
                    targetValue = if (isDragging) 1.07f else 1f,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                    label = "drag_scale_y"
                )
                val midSlide = 1f - abs(activeFraction - 0.5f) * 2f
                val bubbleScaleX = dragScaleX + midSlide * 0.06f
                val bubbleScaleY = dragScaleY - (if (isDragging) 0f else midSlide * 0.04f)

                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(29.dp),
                    color = FmColors.BottomNavBg,
                    shadowElevation = if (isDark) 0.dp else 10.dp
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .width(220.dp)
                            .height(58.dp)
                            .clip(RoundedCornerShape(29.dp))
                            .border(1.dp, FmColors.BottomNavBorder, RoundedCornerShape(29.dp))
                            .padding(4.dp)
                            .pointerInput(Unit) {
                                val segPx = (size.width / 2f).coerceAtLeast(1f)
                                detectHorizontalDragGestures(
                                    onDragStart = { startOffset ->
                                        isDragging = true
                                        val startFrac = ((startOffset.x - segPx * 0.5f) / segPx).coerceIn(0f, 1f)
                                        dragFraction = startFrac
                                    },
                                    onDragEnd = {
                                        val target = if (dragFraction >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        isDragging = false
                                        if (target != latestSelectedTab) {
                                            latestOnSelectTab(target)
                                        }
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val prevTab = if (dragFraction >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        dragFraction = (dragFraction + dragAmount / segPx).coerceIn(0f, 1f)
                                        val nextTab = if (dragFraction >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        if (nextTab != prevTab) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            latestOnSelectTab(nextTab)
                                        }
                                    }
                                )
                            }
                    ) {
                        val segmentWidth = maxWidth / 2
                        val segmentWidthPx = constraints.maxWidth / 2f

                        Box(
                            modifier = Modifier
                                .offset { IntOffset((activeFraction * segmentWidthPx).roundToInt(), 0) }
                                .width(segmentWidth)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    scaleX = bubbleScaleX
                                    scaleY = bubbleScaleY
                                }
                                .clip(RoundedCornerShape(25.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (isDragging) {
                                            listOf(
                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.92f else 0.96f),
                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.78f else 0.88f)
                                            )
                                        } else {
                                            listOf(
                                                FmColors.BottomNavSelected.copy(alpha = 1f),
                                                FmColors.BottomNavSelected.copy(alpha = 0.94f)
                                            )
                                        }
                                    )
                                )
                                .border(
                                    width = if (isDragging) 1.dp else 0.5.dp,
                                    color = if (isDragging) {
                                        if (isDark) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.14f)
                                    } else {
                                        FmColors.BottomNavHighlight
                                    },
                                    shape = RoundedCornerShape(25.dp)
                                )
                        )

                        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                            BottomNavSegment(
                                icon = Icons.Filled.Schedule,
                                label = "Recent",
                                selected = activeFraction < 0.5f,
                                onClick = { onSelectTab(MainTab.RECENT) },
                                modifier = Modifier.weight(1f)
                            )
                            BottomNavSegment(
                                icon = Icons.Filled.Folder,
                                label = "Browse",
                                selected = activeFraction >= 0.5f,
                                onClick = { onSelectTab(MainTab.BROWSE) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                androidx.compose.material3.Surface(
                    shape = CircleShape,
                    color = FmColors.BottomNavBg,
                    shadowElevation = if (isDark) 0.dp else 10.dp
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(1.dp, FmColors.BottomNavBorder, CircleShape)
                            .clickable(onClick = onSearchClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search files",
                            tint = FmColors.TextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomNavSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (selected) FmColors.TextPrimary else FmColors.TextPrimary.copy(alpha = 0.7f)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(25.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1
        )
    }
}
