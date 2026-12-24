package com.meatproxy.filemanager.ui.components

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Surface
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meatproxy.filemanager.ui.theme.FmColors
import com.meatproxy.filemanager.ui.theme.FmMaterial
import com.meatproxy.filemanager.ui.theme.GlassRole
import com.meatproxy.filemanager.ui.theme.LocalHazeState
import com.meatproxy.filemanager.ui.theme.VisualStyle
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

/**
 * Lightweight AGSL shader (Android 13+ / API 33+) rendering a subtle liquid-glass
 * top/edge optical sheen and pointer-reactive specular highlight without extra render passes.
 */
private const val LIQUID_GLASS_SHEEN_AGSL = """
uniform float2 uSize;
uniform float2 uTouch;
uniform float uTouchAlpha;
layout(color) uniform half4 uSheenColor;
layout(color) uniform half4 uRimColor;

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0, 1.0));
    // Soft top-to-bottom curvature reflection
    float topBand = smoothstep(0.45, 0.0, uv.y) * 0.42;
    // Subtle bottom optical refraction glow
    float bottomRim = smoothstep(0.70, 1.0, uv.y) * 0.30;
    // Pointer-reactive radial specular sheen
    float dist = distance(fragCoord, uTouch);
    float radius = max(uSize.x, uSize.y) * 0.65;
    float touchGlow = smoothstep(radius, 0.0, dist) * uTouchAlpha * 0.85;

    half4 col = uSheenColor * half(topBand + touchGlow) + uRimColor * half(bottomRim);
    return col;
}
"""

/**
 * Centralized glass/solid surface primitive for floating chrome, popups, dialogs, and bars.
 * Automatically adapts to Standard (Solid), Frosted Glass, Liquid Glass, Performance Mode,
 * Light/Dark themes, and Android API/hardware capabilities with zero per-screen conditionals.
 */
@Composable
fun FmGlassSurface(
    shape: Shape,
    role: GlassRole,
    modifier: Modifier = Modifier,
    containerColorOverride: Color? = null,
    shadowElevation: Dp? = null,
    reactiveSheen: Boolean = false,
    enableBackdropBlur: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val material = FmMaterial.current
    val hazeState = if (enableBackdropBlur) LocalHazeState.current else null
    val isDark = material.isDark
    val effectiveStyle = material.effectiveStyle

    val rawColor = containerColorOverride ?: material.containerColorFor(role)
    val shouldBlur = enableBackdropBlur &&
        material.blurEnabledFor(role) &&
        hazeState != null &&
        rawColor != Color.Unspecified
    val baseColor = if (!shouldBlur && effectiveStyle != VisualStyle.STANDARD && rawColor != Color.Unspecified) {
        // When live backdrop blur is not active (e.g. inside NavHost or separate Dialog window),
        // keep a crisp translucent glass fill with guaranteed text contrast.
        rawColor.copy(alpha = rawColor.alpha.coerceAtLeast(0.88f))
    } else {
        rawColor
    }
    val resolvedShadow = shadowElevation ?: when {
        effectiveStyle == VisualStyle.STANDARD && isDark -> if (role == GlassRole.POPUP_AND_DIALOG) 4.dp else 0.dp
        isDark -> 6.dp
        else -> 10.dp
    }

    var touchPos by remember { mutableStateOf(Offset.Unspecified) }
    var isTouching by remember { mutableStateOf(false) }

    val borderBrush = remember(material, role) {
        when {
            role == GlassRole.CARD && effectiveStyle == VisualStyle.STANDARD -> null
            role == GlassRole.CARD -> Brush.verticalGradient(
                listOf(material.cardBorderTop, material.cardBorderBottom)
            )
            effectiveStyle == VisualStyle.STANDARD -> Brush.verticalGradient(
                listOf(material.borderTopHighlight, material.borderBottomEdge)
            )
            effectiveStyle == VisualStyle.FROSTED_GLASS -> Brush.verticalGradient(
                listOf(material.borderTopHighlight, material.borderMidEdge, material.borderBottomEdge)
            )
            else -> Brush.linearGradient(
                colors = listOf(
                    material.borderTopHighlight,
                    material.borderMidEdge,
                    material.borderBottomEdge
                ),
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
            )
        }
    }

    val hazeStyle = remember(shouldBlur, baseColor, material.blurRadius, material.noiseFactor) {
        if (!shouldBlur) null
        else HazeStyle(
            backgroundColor = baseColor,
            tint = HazeTint(color = baseColor),
            blurRadius = material.blurRadius,
            noiseFactor = material.noiseFactor
        )
    }

    val surfaceModifier = modifier
        .clip(shape)
        .let { m ->
            if (hazeState != null && hazeStyle != null) {
                m.hazeChild(state = hazeState, style = hazeStyle)
            } else {
                m.background(baseColor)
            }
        }
        .let { m ->
            if (material.useSpecularSheen) {
                if (reactiveSheen) {
                    m.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            touchPos = down.position
                            isTouching = true
                            waitForUpOrCancellation(pass = PointerEventPass.Initial)
                            isTouching = false
                        }
                    }
                } else {
                    m
                }
            } else {
                m
            }
        }
        .let { m ->
            if (material.useSpecularSheen) {
                m.liquidGlassSheenOverlay(
                    useAgsl = material.useAgslRefraction,
                    sheenColor = material.sheenColor,
                    rimColor = material.innerGlowColor,
                    touchOffset = touchPos,
                    touchAlpha = if (isTouching && reactiveSheen) 1f else 0f
                )
            } else if (effectiveStyle == VisualStyle.FROSTED_GLASS && role != GlassRole.CARD) {
                // Subtle frosted top specular sheen
                m.drawWithCache {
                    val topHighlight = Brush.verticalGradient(
                        colors = listOf(material.innerGlowColor, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.35f
                    )
                    onDrawWithContent {
                        drawContent()
                        drawRect(brush = topHighlight)
                    }
                }
            } else {
                m
            }
        }
        .let { m ->
            if (borderBrush != null) {
                val width = if (effectiveStyle == VisualStyle.LIQUID_GLASS && role != GlassRole.CARD) 1.dp else 0.85.dp
                m.border(width = width, brush = borderBrush, shape = shape)
            } else {
                m
            }
        }

    Surface(
        shape = shape,
        color = Color.Transparent,
        shadowElevation = resolvedShadow
    ) {
        Box(
            modifier = surfaceModifier,
            content = content
        )
    }
}

private fun Modifier.liquidGlassSheenOverlay(
    useAgsl: Boolean,
    sheenColor: Color,
    rimColor: Color,
    touchOffset: Offset,
    touchAlpha: Float
): Modifier = if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    this.drawWithCache {
        val shader = runCatching { RuntimeShader(LIQUID_GLASS_SHEEN_AGSL) }.getOrNull()
        onDrawWithContent {
            drawContent()
            if (shader != null) {
                runCatching {
                    shader.setFloatUniform("uSize", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                    val tx = if (touchOffset == Offset.Unspecified) size.width * 0.5f else touchOffset.x
                    val ty = if (touchOffset == Offset.Unspecified) size.height * 0.25f else touchOffset.y
                    shader.setFloatUniform("uTouch", tx, ty)
                    shader.setFloatUniform("uTouchAlpha", touchAlpha)
                    shader.setColorUniform("uSheenColor", sheenColor.toArgb())
                    shader.setColorUniform("uRimColor", rimColor.toArgb())
                    drawRect(brush = ShaderBrush(shader))
                }
            }
        }
    }
} else {
    this.drawWithContent {
        drawContent()
        // Multi-stop GPU Brush fallback (API 26–32)
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    sheenColor.copy(alpha = sheenColor.alpha * 0.55f),
                    Color.Transparent,
                    rimColor.copy(alpha = rimColor.alpha * 0.45f)
                )
            )
        )
        if (touchAlpha > 0.01f && touchOffset != Offset.Unspecified) {
            val radius = maxOf(size.width, size.height).coerceAtLeast(1f) * 0.65f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        sheenColor.copy(alpha = (sheenColor.alpha * touchAlpha).coerceIn(0f, 0.5f)),
                        Color.Transparent
                    ),
                    center = touchOffset,
                    radius = radius
                )
            )
        }
    }
}

/**
 * Scrollable card container (Browse / Settings) styled harmoniously with the active VisualStyle.
 * Never incurs backdrop blur passes (strict single-layer blur cap for 60/120 FPS scrolling).
 */
@Composable
fun FmCardContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val material = FmMaterial.current
    val shape = RoundedCornerShape(cornerRadius)
    val hasBorder = material.effectiveStyle != VisualStyle.STANDARD

    Column(
        modifier = modifier
            .clip(shape)
            .background(material.cardContainerColor)
            .let { m ->
                if (hasBorder) {
                    m.border(
                        width = 0.75.dp,
                        brush = Brush.verticalGradient(
                            listOf(material.cardBorderTop, material.cardBorderBottom)
                        ),
                        shape = shape
                    )
                } else {
                    m
                }
            },
        content = content
    )
}

/**
 * Centralized ModalBottomSheet wrapper that applies the active VisualStyle (Standard,
 * Frosted Glass, Liquid Glass) and high-contrast drag handle across all sheets in the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FmModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val material = FmMaterial.current
    val containerColor = material.dialogContainerColor
    val isGlass = material.effectiveStyle != VisualStyle.STANDARD

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = containerColor,
        scrimColor = Color.Black.copy(alpha = if (isGlass) 0.48f else 0.60f),
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isGlass) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Transparent,
                                        material.borderTopHighlight,
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 10.dp)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(FmColors.TextSecondary.copy(alpha = 0.45f))
                )
            }
        },
        content = content
    )
}
