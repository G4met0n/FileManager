package com.meatproxy.filemanager.ui.motion

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.pow

@Immutable
data class MotionConfig(
    val reducedMotion: Boolean = false
)

val LocalFmMotionConfig = staticCompositionLocalOf { MotionConfig(reducedMotion = false) }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Centralized HyperOS 4 + iOS spring physics token specification.
 * All presets favor grounded, controlled deceleration (minimal overshoot) with smooth
 * interruptibility and velocity handoff.
 */
object FmMotion {

    val isReducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalFmMotionConfig.current.reducedMotion

    /** Exact spring constants: (dampingRatio, stiffness). */
    object Springs {
        // Crisp tactile controls: press-scale, switches, chips, chevrons
        const val SNAPPY_DAMPING = 0.86f
        const val SNAPPY_STIFFNESS = 850f

        // Floating nav pill & selection overlay glide (subtle liquid settle)
        const val PILL_DAMPING = 0.80f
        const val PILL_STIFFNESS = 520f

        // Shared-element & container morphs (Search FAB <-> Pill, Browse tile <-> screen)
        const val MORPH_DAMPING = 0.88f
        const val MORPH_STIFFNESS = 460f

        // Screen push / pop & folder drill-down (grounded deceleration, zero bounce)
        const val PUSH_DAMPING = 0.94f
        const val PUSH_STIFFNESS = 420f

        // Modal dialogs, bottom sheets & anchored popups
        const val SHEET_DAMPING = 0.88f
        const val SHEET_STIFFNESS = 400f

        // LazyColumn / Grid item placement reorder & group collapse
        const val REORDER_DAMPING = 0.92f
        const val REORDER_STIFFNESS = 500f

        val SnappyControl: SpringSpec<Float> = spring(
            dampingRatio = SNAPPY_DAMPING,
            stiffness = SNAPPY_STIFFNESS
        )

        val PillFluid: SpringSpec<Float> = spring(
            dampingRatio = PILL_DAMPING,
            stiffness = PILL_STIFFNESS
        )

        val ContainerMorph: SpringSpec<Float> = spring(
            dampingRatio = MORPH_DAMPING,
            stiffness = MORPH_STIFFNESS
        )

        val ScreenPush: SpringSpec<Float> = spring(
            dampingRatio = PUSH_DAMPING,
            stiffness = PUSH_STIFFNESS
        )

        val ScreenPushOffset: SpringSpec<IntOffset> = spring(
            dampingRatio = PUSH_DAMPING,
            stiffness = PUSH_STIFFNESS
        )

        val ModalSheet: SpringSpec<Float> = spring(
            dampingRatio = SHEET_DAMPING,
            stiffness = SHEET_STIFFNESS
        )

        val ListReorderOffset: SpringSpec<IntOffset> = spring(
            dampingRatio = REORDER_DAMPING,
            stiffness = REORDER_STIFFNESS
        )

        val ContainerBounds: SpringSpec<Rect> = spring(
            dampingRatio = MORPH_DAMPING,
            stiffness = MORPH_STIFFNESS
        )
    }

    fun floatSpec(
        normal: SpringSpec<Float>,
        reducedMotion: Boolean
    ): FiniteAnimationSpec<Float> = if (reducedMotion) snap() else normal

    fun fadeSpec(
        durationMs: Int = 180,
        reducedMotion: Boolean
    ): FiniteAnimationSpec<Float> = if (reducedMotion) tween(90) else tween(durationMs)

    fun offsetSpec(
        normal: SpringSpec<IntOffset>,
        reducedMotion: Boolean
    ): FiniteAnimationSpec<IntOffset> = if (reducedMotion) snap() else normal

    @OptIn(ExperimentalSharedTransitionApi::class)
    fun boundsTransform(reducedMotion: Boolean): BoundsTransform = BoundsTransform { _, _ ->
        if (reducedMotion) snap() else Springs.ContainerBounds
    }

    /**
     * Non-linear HyperOS ease-out transfer curve for large-title collapse.
     * Responsive right at scroll start, tapering softly into collapsed state.
     */
    fun easeOutCollapse(rawFraction: Float): Float {
        val t = rawFraction.coerceIn(0f, 1f)
        return 1f - (1f - t).pow(2.2f)
    }

    /**
     * Smooth Hermite S-curve between [edge0] and [edge1] for collapsed toolbar title
     * & glass chrome ramp-in so there is zero harsh pop-in.
     */
    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Evaluates whether fast-scroll stagger suppression should bypass item entrance animations.
     */
    fun shouldSuppressStagger(
        slotIndex: Int,
        maxStaggerSlots: Int,
        scrollVelocityDpPerSec: Float,
        reducedMotion: Boolean,
        hasScrolledPastInitial: Boolean
    ): Boolean {
        if (reducedMotion) return true
        if (hasScrolledPastInitial) return true
        if (slotIndex < 0 || slotIndex >= maxStaggerSlots) return true
        return abs(scrollVelocityDpPerSec) > 600f
    }
}

object SharedTransitionKeys {
    const val SEARCH_CONTAINER = "shared_search_container"
    fun browseCategory(name: String) = "shared_browse_cat_$name"
    fun browseCollection(name: String) = "shared_browse_col_$name"
    fun browseSource(id: String) = "shared_browse_src_$id"
}

/**
 * Draw-phase continuous collapse provider for [LazyListState].
 * Uses actual measured height of item 0 (when available) so scrolling never jumps
 * abruptly at item index boundaries and causes ZERO recompositions per scroll frame.
 */
@Composable
fun rememberScrollCollapseFraction(
    listState: LazyListState,
    collapseRangeDp: Dp = 76.dp
): () -> Float {
    val rangePx = with(LocalDensity.current) { collapseRangeDp.toPx().coerceAtLeast(1f) }
    return remember(listState, rangePx) {
        {
            val raw = if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                val firstItemHeight = listState.layoutInfo.visibleItemsInfo
                    .firstOrNull { it.index == 0 }?.size?.toFloat()
                val effectiveRange = if (firstItemHeight != null && firstItemHeight > 24f) {
                    minOf(rangePx, firstItemHeight)
                } else {
                    rangePx
                }
                (listState.firstVisibleItemScrollOffset / effectiveRange).coerceIn(0f, 1f)
            }
            FmMotion.easeOutCollapse(raw)
        }
    }
}

/**
 * Draw-phase continuous collapse provider for [ScrollState] (e.g., SettingsScreen).
 */
@Composable
fun rememberScrollCollapseFraction(
    scrollState: ScrollState,
    collapseRangeDp: Dp = 76.dp
): () -> Float {
    val rangePx = with(LocalDensity.current) { collapseRangeDp.toPx().coerceAtLeast(1f) }
    return remember(scrollState, rangePx) {
        {
            val raw = (scrollState.value / rangePx).coerceIn(0f, 1f)
            FmMotion.easeOutCollapse(raw)
        }
    }
}

@Stable
class StaggeredRevealState(
    val generation: Long,
    val maxStaggerSlots: Int = 6
) {
    var hasScrolledPastInitial by mutableStateOf(false)
    var scrollVelocityDpPerSec by mutableStateOf(0f)
}

/**
 * Tracks initial viewport reveal state and suppresses staggered entrance animations
 * immediately when the user flings/scrolls fast so large directories remain locked at 60/120 FPS.
 */
@Composable
fun rememberStaggeredRevealState(
    listState: LazyListState,
    datasetKey: Any?,
    maxStaggerSlots: Int = 6
): StaggeredRevealState {
    val density = LocalDensity.current
    var generation by remember { mutableLongStateOf(0L) }
    val state = remember(datasetKey) {
        generation += 1L
        StaggeredRevealState(generation = generation, maxStaggerSlots = maxStaggerSlots)
    }

    LaunchedEffect(listState, state) {
        var lastIndex = listState.firstVisibleItemIndex
        var lastOffset = listState.firstVisibleItemScrollOffset
        var lastTimeNanos = System.nanoTime()
        snapshotFlow {
            Triple(
                listState.firstVisibleItemIndex,
                listState.firstVisibleItemScrollOffset,
                listState.isScrollInProgress
            )
        }.collect { (idx, offset, scrolling) ->
            val now = System.nanoTime()
            val dtSec = ((now - lastTimeNanos) / 1_000_000_000f).coerceAtLeast(0.008f)
            if (idx > 0 || offset > 48) {
                state.hasScrolledPastInitial = true
            }
            val approxDeltaPx = if (idx == lastIndex) {
                (offset - lastOffset).toFloat()
            } else {
                (idx - lastIndex) * 200f
            }
            val velDp = abs(approxDeltaPx / density.density) / dtSec
            state.scrollVelocityDpPerSec = if (scrolling) velDp else 0f
            lastIndex = idx
            lastOffset = offset
            lastTimeNanos = now
        }
    }

    return state
}

/**
 * GPU-only staggered reveal for initial viewport items (translationY + alpha + scale).
 * Automatically bypassed on fast scrolling, items past [StaggeredRevealState.maxStaggerSlots],
 * or when Performance Mode / Reduced Motion is enabled.
 */
fun Modifier.staggeredReveal(
    slotIndex: Int,
    state: StaggeredRevealState
): Modifier = composed {
    val reducedMotion = FmMotion.isReducedMotion
    val suppress = FmMotion.shouldSuppressStagger(
        slotIndex = slotIndex,
        maxStaggerSlots = state.maxStaggerSlots,
        scrollVelocityDpPerSec = state.scrollVelocityDpPerSec,
        reducedMotion = reducedMotion,
        hasScrolledPastInitial = state.hasScrolledPastInitial
    )

    if (suppress) {
        return@composed this
    }

    val progress = remember(state.generation, slotIndex) { Animatable(0f) }
    LaunchedEffect(state.generation, slotIndex) {
        if (progress.value < 1f) {
            val delayMs = (slotIndex * 22L).coerceAtMost(132L)
            if (delayMs > 0L) delay(delayMs)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = FmMotion.Springs.ContainerMorph
            )
        }
    }

    val density = LocalDensity.current
    val slidePx = with(density) { 16.dp.toPx() }
    this.graphicsLayer {
        val p = progress.value.coerceIn(0f, 1f)
        alpha = p
        translationY = (1f - p) * slidePx
        val s = 0.97f + 0.03f * p
        scaleX = s
        scaleY = s
    }
}

/**
 * Safe shared-bounds modifier that participates in [SharedTransitionLayout] when available
 * and automatically becomes a no-op under Performance Mode / Reduced Motion.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.fmSharedBounds(key: String): Modifier = composed {
    val reducedMotion = FmMotion.isReducedMotion
    val sharedScope = LocalSharedTransitionScope.current
    val animatedScope = LocalNavAnimatedVisibilityScope.current
    if (reducedMotion || sharedScope == null || animatedScope == null) {
        this
    } else {
        with(sharedScope) {
            this@composed.sharedBounds(
                sharedContentState = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedScope,
                boundsTransform = FmMotion.boundsTransform(reducedMotion = false)
            )
        }
    }
}

/**
 * Safe shared-element modifier (e.g., morphing category title/icon into destination header).
 */
@OptIn(ExperimentalSharedTransitionApi::class)
fun Modifier.fmSharedElement(key: String): Modifier = composed {
    val reducedMotion = FmMotion.isReducedMotion
    val sharedScope = LocalSharedTransitionScope.current
    val animatedScope = LocalNavAnimatedVisibilityScope.current
    if (reducedMotion || sharedScope == null || animatedScope == null) {
        this
    } else {
        with(sharedScope) {
            this@composed.sharedElement(
                state = rememberSharedContentState(key = key),
                animatedVisibilityScope = animatedScope,
                boundsTransform = FmMotion.boundsTransform(reducedMotion = false)
            )
        }
    }
}
