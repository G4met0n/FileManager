package com.meatproxy.filemanager.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.motion.SharedTransitionKeys
import com.meatproxy.filemanager.ui.motion.fmSharedBounds
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.GlassRole
import com.meatproxy.filemanager.ui.theme.VisualStyle
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class MainTab {
    RECENT,
    BROWSE
}

/**
 * Floating bottom navigation pill (Recent / Browse) + separate circular Search button (§2).
 *
 * Upgraded with:
 * - Single interruptible [Animatable] + [VelocityTracker] for genuine iOS velocity handoff
 *   and mid-flight gesture/tap redirection.
 * - GPU-composited `graphicsLayer { translationX; scaleX; scaleY }` (zero layout thrash).
 * - [FmGlassSurface] adapting cleanly across Standard, Frosted Glass, Liquid Glass, and Performance Mode.
 * - Shared-bounds Search morph anchor (`SharedTransitionKeys.SEARCH_CONTAINER`).
 */
@Composable
fun FloatingBottomNavigation(
    visible: Boolean,
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = FmMotion.isReducedMotion

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(FmMotion.fadeSpec(160, reducedMotion)) + slideInVertically(
            animationSpec = FmMotion.offsetSpec(FmMotion.Springs.ScreenPushOffset, reducedMotion),
            initialOffsetY = { it / 2 }
        ),
        exit = fadeOut(FmMotion.fadeSpec(130, reducedMotion)) + slideOutVertically(
            animationSpec = FmMotion.offsetSpec(FmMotion.Springs.ScreenPushOffset, reducedMotion),
            targetOffsetY = { it / 2 }
        ),
        modifier = modifier
    ) {
        val bgColor = FmColors.Background
        val isDark = FmColors.isDark
        val isGlass = FmMaterial.current.effectiveStyle != VisualStyle.STANDARD
        val haptic = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val latestSelectedTab by rememberUpdatedState(selectedTab)
        val latestOnSelectTab by rememberUpdatedState(onSelectTab)
        val latestReducedMotion by rememberUpdatedState(reducedMotion)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = if (isGlass) {
                            listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.25f),
                                bgColor.copy(alpha = 0.55f)
                            )
                        } else {
                            listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.78f),
                                bgColor.copy(alpha = 0.96f)
                            )
                        }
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
                val bubbleAnim = remember {
                    Animatable(if (selectedTab == MainTab.RECENT) 0f else 1f)
                }

                // Smoothly redirect from exact current position whenever selectedTab changes externally
                val targetIndex = if (selectedTab == MainTab.RECENT) 0f else 1f
                LaunchedEffect(targetIndex, isDragging, reducedMotion) {
                    if (!isDragging) {
                        if (reducedMotion) {
                            bubbleAnim.snapTo(targetIndex)
                        } else {
                            bubbleAnim.animateTo(
                                targetValue = targetIndex,
                                animationSpec = FmMotion.Springs.PillFluid
                            )
                        }
                    }
                }

                val dragScaleX by animateFloatAsState(
                    targetValue = if (isDragging && !reducedMotion) 1.07f else 1f,
                    animationSpec = FmMotion.floatSpec(FmMotion.Springs.SnappyControl, reducedMotion),
                    label = "drag_scale_x"
                )
                val dragScaleY by animateFloatAsState(
                    targetValue = if (isDragging && !reducedMotion) 1.05f else 1f,
                    animationSpec = FmMotion.floatSpec(FmMotion.Springs.SnappyControl, reducedMotion),
                    label = "drag_scale_y"
                )

                val activeFraction = bubbleAnim.value.coerceIn(0f, 1f)

                FmGlassSurface(
                    shape = RoundedCornerShape(29.dp),
                    role = GlassRole.FLOATING_CHROME,
                    reactiveSheen = true
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .width(220.dp)
                            .height(58.dp)
                            .padding(4.dp)
                            .pointerInput(Unit) {
                                val segPx = (size.width / 2f).coerceAtLeast(1f)
                                val velocityTracker = VelocityTracker()
                                detectHorizontalDragGestures(
                                    onDragStart = { startOffset ->
                                        velocityTracker.resetTracking()
                                        isDragging = true
                                        val startFrac = ((startOffset.x - segPx * 0.5f) / segPx).coerceIn(0f, 1f)
                                        scope.launch { bubbleAnim.snapTo(startFrac) }
                                    },
                                    onDragEnd = {
                                        val velPxPerSec = velocityTracker.calculateVelocity().x
                                        val velFraction = (velPxPerSec / segPx).coerceIn(-10f, 10f)
                                        val projected = (bubbleAnim.value + velFraction * 0.08f)
                                        val targetTab = if (projected >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        val targetFloat = if (targetTab == MainTab.RECENT) 0f else 1f
                                        isDragging = false
                                        if (targetTab != latestSelectedTab) {
                                            latestOnSelectTab(targetTab)
                                        }
                                        scope.launch {
                                            if (latestReducedMotion) {
                                                bubbleAnim.snapTo(targetFloat)
                                            } else {
                                                bubbleAnim.animateTo(
                                                    targetValue = targetFloat,
                                                    initialVelocity = velFraction,
                                                    animationSpec = FmMotion.Springs.PillFluid
                                                )
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                        val targetFloat = if (latestSelectedTab == MainTab.RECENT) 0f else 1f
                                        scope.launch {
                                            if (latestReducedMotion) {
                                                bubbleAnim.snapTo(targetFloat)
                                            } else {
                                                bubbleAnim.animateTo(
                                                    targetValue = targetFloat,
                                                    animationSpec = FmMotion.Springs.PillFluid
                                                )
                                            }
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        val prevTab = if (bubbleAnim.value >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        val nextFrac = (bubbleAnim.value + dragAmount / segPx).coerceIn(0f, 1f)
                                        scope.launch { bubbleAnim.snapTo(nextFrac) }
                                        val nextTab = if (nextFrac >= 0.5f) MainTab.BROWSE else MainTab.RECENT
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

                        // GPU-composited sliding selection bubble
                        Box(
                            modifier = Modifier
                                .width(segmentWidth)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val frac = bubbleAnim.value.coerceIn(0f, 1f)
                                    val midSlide = 1f - abs(frac - 0.5f) * 2f
                                    translationX = frac * segmentWidthPx
                                    scaleX = if (reducedMotion) 1f else dragScaleX + midSlide * 0.05f
                                    scaleY = if (reducedMotion) 1f else dragScaleY - (if (isDragging) 0f else midSlide * 0.03f)
                                }
                                .clip(RoundedCornerShape(25.dp))
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (isDragging) {
                                            listOf(
                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.90f else 0.96f),
                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.76f else 0.88f)
                                            )
                                        } else {
                                            listOf(
                                                FmColors.BottomNavSelected.copy(alpha = if (isGlass) 0.86f else 1f),
                                                FmColors.BottomNavSelected.copy(alpha = if (isGlass) 0.76f else 0.94f)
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

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                        ) {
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

                val searchInteraction = remember { MutableInteractionSource() }
                FmGlassSurface(
                    shape = CircleShape,
                    role = GlassRole.FLOATING_CHROME,
                    reactiveSheen = true,
                    modifier = Modifier
                        .fmSharedBounds(SharedTransitionKeys.SEARCH_CONTAINER)
                        .pressScale(searchInteraction, pressedScale = 0.92f)
                        .size(56.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable(
                                interactionSource = searchInteraction,
                                indication = null,
                                onClick = onSearchClick
                            ),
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
