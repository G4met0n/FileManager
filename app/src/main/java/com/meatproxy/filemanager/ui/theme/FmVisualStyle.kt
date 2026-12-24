package com.meatproxy.filemanager.ui.theme

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState

/**
 * User-selectable surface material style persisted in DataStore.
 */
enum class VisualStyle(val label: String, val description: String) {
    STANDARD(
        label = "Standard (Solid)",
        description = "High-contrast opaque surfaces with zero blur overhead"
    ),
    FROSTED_GLASS(
        label = "Frosted Glass",
        description = "Translucent blurred surfaces with subtle tint and hairline borders"
    ),
    LIQUID_GLASS(
        label = "Liquid Glass",
        description = "Layered optical depth with specular edge highlights and reactive sheen"
    )
}

/**
 * Surface classification used to cap blur layers strictly to floating chrome and overlays
 * (never applying backdrop blur to dense scrollable cards/rows).
 */
enum class GlassRole {
    /** Floating bottom nav pill, search FAB, selection pill, fast-scroller section pill. */
    FLOATING_CHROME,
    /** Collapsing top bars — blur ramps smoothly with scroll progress (zero cost at scroll 0). */
    TOP_BAR,
    /** Anchored popups, modal dialogs, and modal bottom sheets. */
    POPUP_AND_DIALOG,
    /** Browse & Settings cards — tinted/rimmed to match material style with ZERO blur passes. */
    CARD
}

@Immutable
data class DeviceRenderCapabilities(
    val sdkInt: Int,
    val isLowRamDevice: Boolean,
    val isPowerSaveMode: Boolean,
    val isReducedMotionSystem: Boolean,
    val isHighContrastText: Boolean
) {
    /** Hardware RenderEffect backdrop blur requires Android 12+ (API 31). */
    val supportsBackdropBlur: Boolean
        get() = sdkInt >= Build.VERSION_CODES.S && !isLowRamDevice && !isPowerSaveMode && !isHighContrastText

    /** AGSL RuntimeShader requires Android 13+ (API 33). */
    val supportsAgslShader: Boolean
        get() = sdkInt >= Build.VERSION_CODES.TIRAMISU && !isLowRamDevice && !isPowerSaveMode

    /** True when system accessibility or power saver requests reduced transparency. */
    val reducedTransparency: Boolean
        get() = isLowRamDevice || isPowerSaveMode || isHighContrastText

    companion object {
        val Default = DeviceRenderCapabilities(
            sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
            isLowRamDevice = false,
            isPowerSaveMode = false,
            isReducedMotionSystem = false,
            isHighContrastText = false
        )

        fun detect(context: Context): DeviceRenderCapabilities {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            val animatorScale = runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                )
            }.getOrDefault(1f)
            val highTextContrast = runCatching {
                Settings.Secure.getInt(
                    context.contentResolver,
                    "high_text_contrast_enabled",
                    0
                ) == 1
            }.getOrDefault(false)

            return DeviceRenderCapabilities(
                sdkInt = Build.VERSION.SDK_INT,
                isLowRamDevice = am?.isLowRamDevice == true,
                isPowerSaveMode = pm?.isPowerSaveMode == true,
                isReducedMotionSystem = animatorScale == 0f,
                isHighContrastText = highTextContrast
            )
        }
    }
}

@Immutable
data class FmMaterialTokens(
    val requestedStyle: VisualStyle,
    val effectiveStyle: VisualStyle,
    val performanceMode: Boolean,
    val isDark: Boolean,
    val useBackdropBlur: Boolean,
    val useSpecularSheen: Boolean,
    val useAgslRefraction: Boolean,
    val isBlurFallbackActive: Boolean,
    val blurRadius: Dp,
    val noiseFactor: Float,
    val chromeContainerColor: Color,
    val topBarContainerColor: Color,
    val popupContainerColor: Color,
    val dialogContainerColor: Color,
    val cardContainerColor: Color,
    val borderTopHighlight: Color,
    val borderMidEdge: Color,
    val borderBottomEdge: Color,
    val cardBorderTop: Color,
    val cardBorderBottom: Color,
    val sheenColor: Color,
    val innerGlowColor: Color
) {
    fun containerColorFor(role: GlassRole): Color = when (role) {
        GlassRole.FLOATING_CHROME -> chromeContainerColor
        GlassRole.TOP_BAR -> topBarContainerColor
        GlassRole.POPUP_AND_DIALOG -> popupContainerColor
        GlassRole.CARD -> cardContainerColor
    }

    fun blurEnabledFor(role: GlassRole): Boolean =
        useBackdropBlur && role != GlassRole.CARD && effectiveStyle != VisualStyle.STANDARD
}

/**
 * Pure deterministic resolver for [FmMaterialTokens] so theme behavior is unit-testable
 * across Dark/Light themes, VisualStyles, Performance Mode, and API/hardware capability tiers.
 */
fun resolveMaterialTokens(
    isDark: Boolean,
    requestedStyle: VisualStyle,
    performanceMode: Boolean,
    capabilities: DeviceRenderCapabilities
): FmMaterialTokens {
    val effectiveStyle = if (performanceMode) VisualStyle.STANDARD else requestedStyle
    val canBlur = effectiveStyle != VisualStyle.STANDARD && capabilities.supportsBackdropBlur
    val isFallback = effectiveStyle != VisualStyle.STANDARD && !canBlur

    return when (effectiveStyle) {
        VisualStyle.STANDARD -> {
            val palette = if (isDark) DarkFmPalette else LightFmPalette
            FmMaterialTokens(
                requestedStyle = requestedStyle,
                effectiveStyle = VisualStyle.STANDARD,
                performanceMode = performanceMode,
                isDark = isDark,
                useBackdropBlur = false,
                useSpecularSheen = false,
                useAgslRefraction = false,
                isBlurFallbackActive = false,
                blurRadius = 0.dp,
                noiseFactor = 0f,
                chromeContainerColor = palette.bottomNavBg,
                topBarContainerColor = palette.background,
                popupContainerColor = palette.popupSurface,
                dialogContainerColor = palette.dialogSurface,
                cardContainerColor = palette.surfaceCard,
                borderTopHighlight = palette.bottomNavBorder,
                borderMidEdge = palette.bottomNavBorder,
                borderBottomEdge = palette.bottomNavBorder,
                cardBorderTop = Color.Transparent,
                cardBorderBottom = Color.Transparent,
                sheenColor = Color.Transparent,
                innerGlowColor = Color.Transparent
            )
        }

        VisualStyle.FROSTED_GLASS -> {
            if (isDark) {
                FmMaterialTokens(
                    requestedStyle = requestedStyle,
                    effectiveStyle = VisualStyle.FROSTED_GLASS,
                    performanceMode = false,
                    isDark = true,
                    useBackdropBlur = canBlur,
                    useSpecularSheen = false,
                    useAgslRefraction = false,
                    isBlurFallbackActive = isFallback,
                    blurRadius = if (canBlur) 20.dp else 0.dp,
                    noiseFactor = if (canBlur) 0.03f else 0f,
                    chromeContainerColor = if (canBlur) Color(0x8816181E) else Color(0xE81A1A20),
                    topBarContainerColor = if (canBlur) Color(0xB3101116) else Color(0xEB101014),
                    popupContainerColor = if (canBlur) Color(0xC21C1D24) else Color(0xF0202026),
                    dialogContainerColor = if (canBlur) Color(0xCC202128) else Color(0xF224242A),
                    cardContainerColor = Color(0xFF1C1D23),
                    borderTopHighlight = Color(0x4AFFFFFF),
                    borderMidEdge = Color(0x20FFFFFF),
                    borderBottomEdge = Color(0x14FFFFFF),
                    cardBorderTop = Color(0x28FFFFFF),
                    cardBorderBottom = Color(0x0CFFFFFF),
                    sheenColor = Color(0x1CFFFFFF),
                    innerGlowColor = Color(0x1AFFFFFF)
                )
            } else {
                FmMaterialTokens(
                    requestedStyle = requestedStyle,
                    effectiveStyle = VisualStyle.FROSTED_GLASS,
                    performanceMode = false,
                    isDark = false,
                    useBackdropBlur = canBlur,
                    useSpecularSheen = false,
                    useAgslRefraction = false,
                    isBlurFallbackActive = isFallback,
                    blurRadius = if (canBlur) 20.dp else 0.dp,
                    noiseFactor = if (canBlur) 0.025f else 0f,
                    chromeContainerColor = if (canBlur) Color(0x9EFFFFFF) else Color(0xF0FFFFFF),
                    topBarContainerColor = if (canBlur) Color(0xB8F5F6FA) else Color(0xF2F5F5F7),
                    popupContainerColor = if (canBlur) Color(0xCCFFFFFF) else Color(0xF5FFFFFF),
                    dialogContainerColor = if (canBlur) Color(0xD6FFFFFF) else Color(0xF7FFFFFF),
                    cardContainerColor = Color(0xFFFFFFFF),
                    borderTopHighlight = Color(0xE8FFFFFF),
                    borderMidEdge = Color(0x18000000),
                    borderBottomEdge = Color(0x20000000),
                    cardBorderTop = Color(0xD8FFFFFF),
                    cardBorderBottom = Color(0x14000000),
                    sheenColor = Color(0x28FFFFFF),
                    innerGlowColor = Color(0x48FFFFFF)
                )
            }
        }

        VisualStyle.LIQUID_GLASS -> {
            val useAgsl = canBlur && capabilities.supportsAgslShader
            if (isDark) {
                FmMaterialTokens(
                    requestedStyle = requestedStyle,
                    effectiveStyle = VisualStyle.LIQUID_GLASS,
                    performanceMode = false,
                    isDark = true,
                    useBackdropBlur = canBlur,
                    useSpecularSheen = true,
                    useAgslRefraction = useAgsl,
                    isBlurFallbackActive = isFallback,
                    // Crisp optical blur (inspired by Kyant0/AndroidLiquidGlass) so refracted colors shine through
                    blurRadius = if (canBlur) 10.dp else 0.dp,
                    noiseFactor = if (canBlur) 0.012f else 0f,
                    chromeContainerColor = if (canBlur) Color(0x42141822) else Color(0xE6171A24),
                    topBarContainerColor = if (canBlur) Color(0xA60E1017) else Color(0xE810131C),
                    popupContainerColor = if (canBlur) Color(0xB8161922) else Color(0xEE1A1E28),
                    dialogContainerColor = if (canBlur) Color(0xC71A1D28) else Color(0xF01F2330),
                    cardContainerColor = Color(0xFF191C24),
                    borderTopHighlight = Color(0x99FFFFFF),
                    borderMidEdge = Color(0x2EFFFFFF),
                    borderBottomEdge = Color(0x6692C2FF),
                    cardBorderTop = Color(0x4AFFFFFF),
                    cardBorderBottom = Color(0x2E82B6FF),
                    sheenColor = Color(0x3DFFFFFF),
                    innerGlowColor = Color(0x3382B6FF)
                )
            } else {
                FmMaterialTokens(
                    requestedStyle = requestedStyle,
                    effectiveStyle = VisualStyle.LIQUID_GLASS,
                    performanceMode = false,
                    isDark = false,
                    useBackdropBlur = canBlur,
                    useSpecularSheen = true,
                    useAgslRefraction = useAgsl,
                    isBlurFallbackActive = isFallback,
                    blurRadius = if (canBlur) 10.dp else 0.dp,
                    noiseFactor = if (canBlur) 0.01f else 0f,
                    chromeContainerColor = if (canBlur) Color(0x5EFFFFFF) else Color(0xF0F7F9FF),
                    topBarContainerColor = if (canBlur) Color(0xB0F4F6FC) else Color(0xF0F4F6FC),
                    popupContainerColor = if (canBlur) Color(0xC2F7F9FF) else Color(0xF4F8FAFF),
                    dialogContainerColor = if (canBlur) Color(0xD0F8FAFF) else Color(0xF7F8FAFF),
                    cardContainerColor = Color(0xFFFAFBFF),
                    borderTopHighlight = Color(0xFFFFFFFF),
                    borderMidEdge = Color(0x24000000),
                    borderBottomEdge = Color(0x523580FC),
                    cardBorderTop = Color(0xF5FFFFFF),
                    cardBorderBottom = Color(0x2B3580FC),
                    sheenColor = Color(0x59FFFFFF),
                    innerGlowColor = Color(0x333580FC)
                )
            }
        }
    }
}

val LocalFmVisualStyle = staticCompositionLocalOf { VisualStyle.STANDARD }
val LocalFmPerformanceMode = staticCompositionLocalOf { false }
val LocalFmCapabilities = staticCompositionLocalOf { DeviceRenderCapabilities.Default }
val LocalFmMaterial = staticCompositionLocalOf {
    resolveMaterialTokens(
        isDark = true,
        requestedStyle = VisualStyle.STANDARD,
        performanceMode = false,
        capabilities = DeviceRenderCapabilities.Default
    )
}

/**
 * Single root backdrop blur source attached ONLY to the NavHost root container
 * so nested blurs can never happen.
 */
val LocalHazeState = compositionLocalOf<HazeState?> { null }

object FmMaterial {
    val current: FmMaterialTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalFmMaterial.current

    val visualStyle: VisualStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalFmVisualStyle.current

    val performanceMode: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalFmPerformanceMode.current
}
