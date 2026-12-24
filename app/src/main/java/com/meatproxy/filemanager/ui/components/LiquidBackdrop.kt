package com.meatproxy.filemanager.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt

/**
 * Shared rounded-rectangle Signed Distance Field helpers for AGSL Liquid Glass optics
 * (inspired by Kyant0/AndroidLiquidGlass).
 */
private const val ROUNDED_RECT_SDF_AGSL = """
float radiusAt(float2 centeredCoord, float4 radii) {
    if (centeredCoord.x >= 0.0) {
        if (centeredCoord.y <= 0.0) return radii.y;
        else return radii.z;
    } else {
        if (centeredCoord.y <= 0.0) return radii.x;
        else return radii.w;
    }
}

float sdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    float outside = length(max(cornerCoord, 0.0)) - radius;
    float inside = min(max(cornerCoord.x, cornerCoord.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 coord, float2 halfSize, float radius) {
    float2 cornerCoord = abs(coord) - (halfSize - float2(radius));
    if (cornerCoord.x >= 0.0 || cornerCoord.y >= 0.0) {
        return sign(coord) * normalize(max(cornerCoord, 0.0));
    } else {
        float gradX = step(cornerCoord.y, cornerCoord.x);
        return sign(coord) * float2(gradX, 1.0 - gradX);
    }
}
"""

/**
 * AGSL rounded-rect optical lens refraction with chromatic dispersion along curved glass edges.
 */
private const val LIQUID_LENS_REFRACTION_AGSL = """
uniform shader content;
uniform float2 size;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float chromaticAberration;

$ROUNDED_RECT_SDF_AGSL

float circleMap(float x) {
    return 1.0 - sqrt(max(0.0, 1.0 - x * x));
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0, 1.0));
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float sd = sdRoundedRect(centeredCoord, halfSize, radius);
    if (-sd >= refractionHeight) {
        return content.eval(coord);
    }
    sd = min(sd, 0.0);

    float edgeRatio = clamp(1.0 - (-sd / max(refractionHeight, 1.0)), 0.0, 1.0);
    float d = circleMap(edgeRatio) * refractionAmount;
    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 centerDir = length(centeredCoord) > 0.001 ? normalize(centeredCoord) : float2(0.0, 0.0);
    float2 rawGrad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius) + depthEffect * centerDir;
    float2 grad = length(rawGrad) > 0.001 ? normalize(rawGrad) : float2(0.0, 0.0);

    float2 refractedCoord = coord + d * grad;

    if (chromaticAberration <= 0.001) {
        return content.eval(refractedCoord);
    }

    float dispersionIntensity = chromaticAberration * ((centeredCoord.x * centeredCoord.y) / max(halfSize.x * halfSize.y, 1.0));
    float2 dispersedCoord = d * grad * dispersionIntensity;

    half4 color = half4(0.0);

    half4 red = content.eval(refractedCoord + dispersedCoord);
    color.r += red.r / 3.5;
    color.a += red.a / 7.0;

    half4 orange = content.eval(refractedCoord + dispersedCoord * (2.0 / 3.0));
    color.r += orange.r / 3.5;
    color.g += orange.g / 7.0;
    color.a += orange.a / 7.0;

    half4 yellow = content.eval(refractedCoord + dispersedCoord * (1.0 / 3.0));
    color.r += yellow.r / 3.5;
    color.g += yellow.g / 3.5;
    color.a += yellow.a / 7.0;

    half4 green = content.eval(refractedCoord);
    color.g += green.g / 3.5;
    color.a += green.a / 7.0;

    half4 cyan = content.eval(refractedCoord - dispersedCoord * (1.0 / 3.0));
    color.g += cyan.g / 3.5;
    color.b += cyan.b / 3.0;
    color.a += cyan.a / 7.0;

    half4 blue = content.eval(refractedCoord - dispersedCoord * (2.0 / 3.0));
    color.b += blue.b / 3.0;
    color.a += blue.a / 7.0;

    half4 purple = content.eval(refractedCoord - dispersedCoord);
    color.r += purple.r / 7.0;
    color.b += purple.b / 3.0;
    color.a += purple.a / 7.0;

    return color;
}
"""

/**
 * AGSL directional SDF specular rim highlight (45-degree specular glass bevel gleam).
 */
private const val LIQUID_RIM_HIGHLIGHT_AGSL = """
uniform float2 size;
uniform float4 cornerRadii;
layout(color) uniform half4 color;
uniform float angle;
uniform float falloff;

$ROUNDED_RECT_SDF_AGSL

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0, 1.0));
    float2 centeredCoord = coord - halfSize;
    float radius = radiusAt(centeredCoord, cornerRadii);

    float gradRadius = min(radius * 1.5, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centeredCoord, halfSize, gradRadius);
    float2 normal = float2(cos(angle), sin(angle));
    float d = dot(grad, normal);
    float intensity = pow(abs(d), falloff);
    return color * half(intensity);
}
"""

/**
 * Holds a single root [GraphicsLayer] captured from `NavHost` so direct sibling overlays
 * (floating bottom nav, floating selection bar) can apply real optical blur, vibrancy,
 * and AGSL lens refraction without ever risking recursive draw crashes.
 */
@Stable
class LiquidBackdropState {
    var layer: GraphicsLayer? = null
        internal set
    var rootPositionInWindow: Offset = Offset.Zero
        internal set
    var isRecording: Boolean = false
        internal set
}

val LocalLiquidBackdrop = compositionLocalOf<LiquidBackdropState?> { null }

/**
 * Attaches a backdrop recorder to a root container (e.g. `NavHost`).
 * When [enabled] is false (Standard / Performance Mode), incurs zero GraphicsLayer overhead.
 */
fun Modifier.liquidBackdropSource(
    state: LiquidBackdropState,
    enabled: Boolean
): Modifier = if (!enabled) {
    this
} else {
    composed {
        val graphicsLayer = rememberGraphicsLayer()
        state.layer = graphicsLayer
        this
            .onGloballyPositioned { coords ->
                state.rootPositionInWindow = coords.positionInWindow()
            }
            .drawWithContent {
                if (size.width >= 1f && size.height >= 1f) {
                    state.isRecording = true
                    try {
                        graphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                    } finally {
                        state.isRecording = false
                    }
                    drawLayer(graphicsLayer)
                } else {
                    drawContent()
                }
            }
    }
}

/**
 * Renders live refracted/blurred backdrop behind a sibling glass composable.
 * - API 33+ (Android 13–15): Vibrancy ColorMatrix -> Gaussian Blur -> AGSL SDF Lens Refraction + Dispersion.
 * - API 31–32 (Android 12): Vibrancy ColorMatrix -> Gaussian Blur.
 * - API 26–30 or when [backdropState] is null: no-op (falls back to translucent surface tint).
 */
fun Modifier.liquidGlassBackdrop(
    backdropState: LiquidBackdropState?,
    shape: Shape,
    blurRadius: Dp,
    saturation: Float = 1.45f,
    enableLensRefraction: Boolean = true,
    refractionHeight: Dp = 18.dp,
    refractionAmount: Dp = 20.dp,
    chromaticAberration: Boolean = true,
    depthEffect: Boolean = true
): Modifier {
    if (backdropState == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return this
    }
    return composed {
        val effectLayer = rememberGraphicsLayer()
        var childPosInWindow by remember { mutableStateOf(Offset.Zero) }
        val refractionShader = remember(enableLensRefraction) {
            if (enableLensRefraction && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(LIQUID_LENS_REFRACTION_AGSL) }.getOrNull()
            } else {
                null
            }
        }

        this
            .onGloballyPositioned { coords ->
                childPosInWindow = coords.positionInWindow()
            }
            .drawBehind {
                val sourceLayer = backdropState.layer ?: return@drawBehind
                if (backdropState.isRecording) return@drawBehind
                val w = size.width.roundToInt()
                val h = size.height.roundToInt()
                if (w < 2 || h < 2) return@drawBehind

                val relativeOffset = childPosInWindow - backdropState.rootPositionInWindow

                runCatching {
                    effectLayer.record(size = IntSize(w, h)) {
                        translate(left = -relativeOffset.x, top = -relativeOffset.y) {
                            drawLayer(sourceLayer)
                        }
                    }

                    val blurPx = blurRadius.toPx().coerceAtLeast(0.5f)
                    val vibrancyEffect = buildVibrancyRenderEffect(saturation)
                    val blurEffect = RenderEffect.createBlurEffect(
                        blurPx,
                        blurPx,
                        Shader.TileMode.CLAMP
                    )
                    val blurredVibrant = if (vibrancyEffect != null) {
                        RenderEffect.createChainEffect(blurEffect, vibrancyEffect)
                    } else {
                        blurEffect
                    }

                    val finalEffect = if (
                        refractionShader != null &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        val radii = extractCornerRadii(shape, size, layoutDirection, this)
                        val maxHalf = size.minDimension * 0.5f
                        val refH = refractionHeight.toPx().coerceIn(2f, maxHalf)
                        val refA = refractionAmount.toPx().coerceAtLeast(1f)
                        refractionShader.setFloatUniform("size", size.width, size.height)
                        refractionShader.setFloatUniform(
                            "cornerRadii",
                            radii[0],
                            radii[1],
                            radii[2],
                            radii[3]
                        )
                        refractionShader.setFloatUniform("refractionHeight", refH)
                        refractionShader.setFloatUniform("refractionAmount", -refA)
                        refractionShader.setFloatUniform("depthEffect", if (depthEffect) 0.55f else 0f)
                        refractionShader.setFloatUniform(
                            "chromaticAberration",
                            if (chromaticAberration) 1f else 0f
                        )
                        val lensEffect = RenderEffect.createRuntimeShaderEffect(
                            refractionShader,
                            "content"
                        )
                        RenderEffect.createChainEffect(lensEffect, blurredVibrant)
                    } else {
                        blurredVibrant
                    }

                    effectLayer.renderEffect = finalEffect.asComposeRenderEffect()
                    drawLayer(effectLayer)
                }
            }
    }
}

/**
 * Draws the 45-degree AGSL SDF directional specular rim highlight (Android 13+) along [shape].
 */
fun Modifier.liquidGlassRimHighlight(
    shape: Shape,
    color: Color,
    strokeWidth: Dp = 1.25.dp,
    angleDegrees: Float = 45f,
    falloff: Float = 1.15f,
    additiveBlend: Boolean = true
): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return this
    }
    return this.drawWithCache {
        val shader = runCatching { RuntimeShader(LIQUID_RIM_HIGHLIGHT_AGSL) }.getOrNull()
        val outline = shape.createOutline(size, layoutDirection, this)
        val strokePx = strokeWidth.toPx()
        val path = Path().apply {
            when (outline) {
                is Outline.Rounded -> addRoundRect(outline.roundRect)
                is Outline.Rectangle -> addRect(outline.rect)
                is Outline.Generic -> addPath(outline.path)
            }
        }
        onDrawWithContent {
            drawContent()
            if (shader != null && size.width >= 2f && size.height >= 2f) {
                runCatching {
                    val radii = extractCornerRadii(shape, size, layoutDirection, this)
                    shader.setFloatUniform("size", size.width, size.height)
                    shader.setFloatUniform("cornerRadii", radii[0], radii[1], radii[2], radii[3])
                    shader.setColorUniform("color", color.toArgb())
                    shader.setFloatUniform("angle", angleDegrees * (PI / 180.0).toFloat())
                    shader.setFloatUniform("falloff", falloff)
                    drawPath(
                        path = path,
                        brush = ShaderBrush(shader),
                        style = Stroke(width = strokePx),
                        blendMode = if (additiveBlend) BlendMode.Plus else BlendMode.SrcOver
                    )
                }
            }
        }
    }
}

private fun buildVibrancyRenderEffect(saturation: Float): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || saturation == 1f) return null
    val matrix = ColorMatrix().apply { setSaturation(saturation) }
    return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix))
}

internal fun extractCornerRadii(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: DrawScope
): FloatArray {
    val maxRadius = (size.minDimension * 0.5f).coerceAtLeast(1f)
    val cornerShape = shape as? CornerBasedShape ?: return FloatArray(4) { maxRadius }
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val tl = (if (isLtr) cornerShape.topStart else cornerShape.topEnd).toPx(size, density)
    val tr = (if (isLtr) cornerShape.topEnd else cornerShape.topStart).toPx(size, density)
    val br = (if (isLtr) cornerShape.bottomEnd else cornerShape.bottomStart).toPx(size, density)
    val bl = (if (isLtr) cornerShape.bottomStart else cornerShape.bottomEnd).toPx(size, density)
    return floatArrayOf(
        tl.coerceIn(0f, maxRadius),
        tr.coerceIn(0f, maxRadius),
        br.coerceIn(0f, maxRadius),
        bl.coerceIn(0f, maxRadius)
    )
}
