package com.meatproxy.filemanager.ui.components

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import kotlin.math.sign

enum class MainTab {
    RECENT,
    BROWSE
}

/**
 * Floating bottom navigation pill (Recent / Browse) + separate circular Search button (§2).
 *
 * Inspired by Kyant0/AndroidLiquidGlass (`LiquidBottomTabs` + `DampedDragAnimation`):
 * - Zero-slop instant finger-follow: pressing anywhere on the pill immediately glides/teleports
 *   the glass thumb directly under the finger and swells it like a liquid lens.
 * - Velocity-driven shape deformation: faster horizontal motion dynamically stretches `scaleX`
 *   and compresses `scaleY` through a damped spring, settling organically at rest.
 * - Rubber-band panel drift (±4dp) and subtle pill swell while interacting.
 * - Real optical Liquid Glass backdrop refraction + 45° SDF rim highlight on Android 13+.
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
        val material = FmMaterial.current
        val isGlass = material.effectiveStyle != VisualStyle.STANDARD
        val isLiquid = material.effectiveStyle == VisualStyle.LIQUID_GLASS
        val liquidBackdrop = LocalLiquidBackdrop.current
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
                        colors = if (isLiquid) {
                            listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.08f),
                                bgColor.copy(alpha = 0.24f)
                            )
                        } else if (isGlass) {
                            listOf(
                                Color.Transparent,
                                bgColor.copy(alpha = 0.20f),
                                bgColor.copy(alpha = 0.48f)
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
                var isInteracting by remember { mutableStateOf(false) }

                // Continuous thumb position in [0f..1f] (0f = Recent, 1f = Browse)
                val thumbAnim = remember {
                    Animatable(if (selectedTab == MainTab.RECENT) 0f else 1f)
                }
                // Damped press progress [0f..1f] for liquid glass swell & lens intensification
                val pressAnim = remember { Animatable(0f) }
                // Damped velocity for organic velocity-based squish & stretch deformation
                val velocityAnim = remember { Animatable(0f) }
                // Rubber-band pill drift in px (±4dp)
                val panelDriftAnim = remember { Animatable(0f) }

                val thumbFollowSpec = remember { spring<Float>(dampingRatio = 0.86f, stiffness = 920f) }
                val thumbSettleSpec = remember { spring<Float>(dampingRatio = 0.80f, stiffness = 620f) }
                val pressSpec = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 520f) }
                val velocityDecaySpec = remember { spring<Float>(dampingRatio = 0.50f, stiffness = 260f) }
                val panelReturnSpec = remember { spring<Float>(dampingRatio = 0.75f, stiffness = 340f) }

                // Sync when selectedTab changes externally (e.g. hardware back button)
                val targetIndex = if (selectedTab == MainTab.RECENT) 0f else 1f
                LaunchedEffect(targetIndex, isInteracting, reducedMotion) {
                    if (!isInteracting) {
                        if (reducedMotion) {
                            thumbAnim.snapTo(targetIndex)
                            velocityAnim.snapTo(0f)
                        } else {
                            val delta = targetIndex - thumbAnim.value
                            if (abs(delta) > 0.01f) {
                                // Kick velocity so programmatic / back transitions also stretch smoothly
                                launch {
                                    velocityAnim.animateTo(delta * 5.5f, spring(0.8f, 900f))
                                    velocityAnim.animateTo(0f, velocityDecaySpec)
                                }
                            }
                            thumbAnim.animateTo(
                                targetValue = targetIndex,
                                animationSpec = thumbSettleSpec
                            )
                        }
                    }
                }

                val activeFraction = thumbAnim.value.coerceIn(0f, 1f)
                val pillShape = RoundedCornerShape(30.dp)
                val thumbShape = RoundedCornerShape(26.dp)

                Box(
                    modifier = Modifier.graphicsLayer {
                        if (!reducedMotion) {
                            val p = pressAnim.value
                            val s = 1f + p * 0.032f
                            scaleX = s
                            scaleY = s
                            translationX = panelDriftAnim.value
                        }
                    }
                ) {
                    FmGlassSurface(
                        shape = pillShape,
                        role = GlassRole.FLOATING_CHROME,
                        reactiveSheen = true
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .width(224.dp)
                                .height(60.dp)
                                .padding(4.dp)
                                .pointerInput(Unit) {
                                    val segPx = (size.width / 2f).coerceAtLeast(1f)
                                    val maxDriftPx = 4.dp.toPx()
                                    val touchSlopPx = viewConfiguration.touchSlop
                                    val velocityTracker = VelocityTracker()

                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        isInteracting = true
                                        velocityTracker.resetTracking()
                                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                                        val startX = down.position.x
                                        var lastFingerFrac = ((startX - segPx * 0.5f) / segPx).coerceIn(0f, 1f)
                                        var hoveredTab = if (lastFingerFrac >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        var lastX = startX
                                        var lastTimeMs = down.uptimeMillis
                                        var totalTravelPx = 0f

                                        // 1. Immediately swell & glide/teleport thumb directly under the finger
                                        //    (does NOT switch screens until finger is lifted!).
                                        scope.launch {
                                            if (!latestReducedMotion) {
                                                pressAnim.animateTo(1f, pressSpec)
                                            }
                                        }
                                        val jumpDelta = lastFingerFrac - thumbAnim.value
                                        scope.launch {
                                            if (latestReducedMotion) {
                                                thumbAnim.snapTo(lastFingerFrac)
                                            } else {
                                                if (abs(jumpDelta) > 0.04f) {
                                                    launch {
                                                        velocityAnim.animateTo(
                                                            (jumpDelta * 7.5f).coerceIn(-8f, 8f),
                                                            spring(0.85f, 1100f)
                                                        )
                                                        velocityAnim.animateTo(0f, velocityDecaySpec)
                                                    }
                                                }
                                                thumbAnim.animateTo(lastFingerFrac, thumbFollowSpec)
                                            }
                                        }
                                        if (hoveredTab != latestSelectedTab) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }

                                        // 2. Track continuous finger movement with velocity-driven deformation
                                        //    (still waiting until finger is lifted before switching screens).
                                        val pointerId = down.id
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                ?: event.changes.firstOrNull()
                                                ?: break

                                            if (!change.pressed) {
                                                change.consume()
                                                break
                                            }

                                            val pos = change.position
                                            val dx = pos.x - lastX
                                            val dtMs = (change.uptimeMillis - lastTimeMs).coerceAtLeast(1L)
                                            lastX = pos.x
                                            lastTimeMs = change.uptimeMillis
                                            totalTravelPx += abs(dx)

                                            if (abs(dx) > 0.25f) {
                                                change.consume()
                                                velocityTracker.addPosition(change.uptimeMillis, pos)

                                                val fingerFrac = ((pos.x - segPx * 0.5f) / segPx).coerceIn(0f, 1f)
                                                lastFingerFrac = fingerFrac
                                                val instVel = ((dx / segPx) / (dtMs / 1000f)).coerceIn(-12f, 12f)

                                                val dragOffsetNorm = ((pos.x - startX) / size.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                                                val driftTarget = maxDriftPx * dragOffsetNorm.sign *
                                                    (1f - (1f - abs(dragOffsetNorm)) * (1f - abs(dragOffsetNorm)))

                                                scope.launch {
                                                    if (latestReducedMotion) {
                                                        thumbAnim.snapTo(fingerFrac)
                                                    } else {
                                                        thumbAnim.animateTo(fingerFrac, thumbFollowSpec)
                                                    }
                                                }
                                                if (!latestReducedMotion) {
                                                    scope.launch {
                                                        velocityAnim.animateTo(instVel, spring(0.65f, 420f))
                                                    }
                                                    scope.launch {
                                                        panelDriftAnim.snapTo(driftTarget)
                                                    }
                                                }

                                                val nextHover = if (fingerFrac >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                                if (nextHover != hoveredTab) {
                                                    hoveredTab = nextHover
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }

                                        // 3. Finger lifted: commit target tab strictly on release!
                                        //    Quick taps use lastFingerFrac directly (zero bounce-back even on 10ms taps);
                                        //    swipes project velocity from lastFingerFrac.
                                        val isTap = totalTravelPx < touchSlopPx
                                        val releaseVelPx = if (isTap) 0f else velocityTracker.calculateVelocity().x
                                        val releaseVelFrac = (releaseVelPx / segPx).coerceIn(-10f, 10f)
                                        val decisionPoint = if (isTap) lastFingerFrac else (lastFingerFrac + releaseVelFrac * 0.055f)
                                        val finalTab = if (decisionPoint >= 0.5f) MainTab.BROWSE else MainTab.RECENT
                                        val finalFrac = if (finalTab == MainTab.RECENT) 0f else 1f
                                        isInteracting = false

                                        if (finalTab != latestSelectedTab) {
                                            latestOnSelectTab(finalTab)
                                        }

                                        scope.launch {
                                            if (latestReducedMotion) {
                                                thumbAnim.snapTo(finalFrac)
                                                pressAnim.snapTo(0f)
                                                velocityAnim.snapTo(0f)
                                                panelDriftAnim.snapTo(0f)
                                            } else {
                                                launch {
                                                    thumbAnim.animateTo(
                                                        targetValue = finalFrac,
                                                        initialVelocity = releaseVelFrac,
                                                        animationSpec = thumbSettleSpec
                                                    )
                                                }
                                                launch { pressAnim.animateTo(0f, pressSpec) }
                                                launch { velocityAnim.animateTo(0f, velocityDecaySpec) }
                                                launch { panelDriftAnim.animateTo(0f, panelReturnSpec) }
                                            }
                                        }
                                    }
                                }
                        ) {
                            val segmentWidth = maxWidth / 2
                            val segmentWidthPx = constraints.maxWidth / 2f

                            // GPU-composited liquid glass sliding thumb with velocity-driven squish & stretch
                            Box(
                                modifier = Modifier
                                    .width(segmentWidth)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        val frac = thumbAnim.value.coerceIn(0f, 1f)
                                        translationX = frac * segmentWidthPx
                                        if (!reducedMotion) {
                                            val press = pressAnim.value.coerceIn(0f, 1.2f)
                                            val speed = abs(velocityAnim.value)
                                            // Kyant0-inspired velocity deformation: stretches horizontally & compresses vertically
                                            val stretchX = (speed * 0.032f).coerceIn(0f, 0.22f)
                                            val squishY = (speed * 0.015f).coerceIn(0f, 0.11f)
                                            val pressSwell = 1f + press * 0.10f
                                            scaleX = pressSwell + stretchX
                                            scaleY = (pressSwell - squishY).coerceAtLeast(0.84f)
                                        }
                                    }
                                    .clip(thumbShape)
                                    .let { m ->
                                        if (isLiquid && liquidBackdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            // Crystal-clear magnifying glass thumb lens in Liquid Glass mode
                                            m
                                                .liquidGlassBackdrop(
                                                    backdropState = liquidBackdrop,
                                                    shape = thumbShape,
                                                    blurRadius = 4.dp,
                                                    saturation = 1.65f,
                                                    enableLensRefraction = true,
                                                    refractionHeight = 12.dp,
                                                    refractionAmount = 16.dp,
                                                    chromaticAberration = true,
                                                    depthEffect = true
                                                )
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = if (isDark) {
                                                            listOf(
                                                                Color.White.copy(alpha = 0.22f),
                                                                Color.White.copy(alpha = 0.09f)
                                                            )
                                                        } else {
                                                            listOf(
                                                                Color.White.copy(alpha = 0.65f),
                                                                Color.White.copy(alpha = 0.36f)
                                                            )
                                                        }
                                                    )
                                                )
                                                .liquidGlassRimHighlight(
                                                    shape = thumbShape,
                                                    color = Color.White.copy(alpha = if (isDark) 0.85f else 0.96f),
                                                    strokeWidth = 1.35.dp,
                                                    angleDegrees = 45f,
                                                    falloff = 1.1f,
                                                    additiveBlend = isDark
                                                )
                                        } else {
                                            m
                                                .background(
                                                    Brush.verticalGradient(
                                                        colors = if (isGlass) {
                                                            listOf(
                                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.72f else 0.88f),
                                                                FmColors.BottomNavSelected.copy(alpha = if (isDark) 0.56f else 0.74f)
                                                            )
                                                        } else {
                                                            listOf(
                                                                FmColors.BottomNavSelected,
                                                                FmColors.BottomNavSelected.copy(alpha = 0.94f)
                                                            )
                                                        }
                                                    )
                                                )
                                                .border(
                                                    width = if (isInteracting) 1.dp else 0.6.dp,
                                                    color = if (isInteracting) {
                                                        if (isDark) Color.White.copy(alpha = 0.34f) else Color.Black.copy(alpha = 0.14f)
                                                    } else {
                                                        FmColors.BottomNavHighlight
                                                    },
                                                    shape = thumbShape
                                                )
                                        }
                                    }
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
                                    modifier = Modifier.weight(1f)
                                )
                                BottomNavSegment(
                                    icon = Icons.Filled.Folder,
                                    label = "Browse",
                                    selected = activeFraction >= 0.5f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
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
                        .pressScale(searchInteraction, pressedScale = 0.90f)
                        .size(58.dp)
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
    modifier: Modifier = Modifier
) {
    val tint = if (selected) FmColors.TextPrimary else FmColors.TextPrimary.copy(alpha = 0.72f)
    Column(
        modifier = modifier.fillMaxHeight(),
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
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}
