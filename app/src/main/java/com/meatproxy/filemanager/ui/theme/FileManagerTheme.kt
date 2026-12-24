package com.meatproxy.filemanager.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val FmDarkColorScheme = darkColorScheme(
    primary = DarkFmPalette.accentBlue,
    onPrimary = DarkFmPalette.textPrimary,
    secondary = DarkFmPalette.amberActive,
    onSecondary = DarkFmPalette.background,
    background = DarkFmPalette.background,
    onBackground = DarkFmPalette.textPrimary,
    surface = DarkFmPalette.surfaceCard,
    onSurface = DarkFmPalette.textPrimary,
    surfaceVariant = DarkFmPalette.searchFieldBg,
    onSurfaceVariant = DarkFmPalette.textSecondary,
    outline = DarkFmPalette.divider,
    error = DarkFmPalette.dangerRed,
    onError = DarkFmPalette.textPrimary,
)

private val FmLightColorScheme = lightColorScheme(
    primary = LightFmPalette.accentBlue,
    onPrimary = LightFmPalette.surfaceCard,
    secondary = LightFmPalette.amberActive,
    onSecondary = LightFmPalette.textPrimary,
    background = LightFmPalette.background,
    onBackground = LightFmPalette.textPrimary,
    surface = LightFmPalette.surfaceCard,
    onSurface = LightFmPalette.textPrimary,
    surfaceVariant = LightFmPalette.searchFieldBg,
    onSurfaceVariant = LightFmPalette.textSecondary,
    outline = LightFmPalette.divider,
    error = LightFmPalette.dangerRed,
    onError = LightFmPalette.surfaceCard,
)

private fun buildTypography(palette: FmColorPalette): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        color = palette.textPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = palette.textPrimary
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = palette.textSectionHeader
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        color = palette.textPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        color = palette.textPrimary
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        color = palette.textSecondary
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = palette.textPrimary
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        color = palette.textSecondary
    )
)

@Composable
fun resolveIsDarkTheme(themeMode: ThemeMode): Boolean {
    return when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
}

@Composable
fun FileManagerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    visualStyle: VisualStyle = VisualStyle.STANDARD,
    performanceMode: Boolean = false,
    content: @Composable () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = resolveIsDarkTheme(themeMode)
    val palette = if (isDark) DarkFmPalette else LightFmPalette
    val colorScheme = if (isDark) FmDarkColorScheme else FmLightColorScheme

    val capabilities = androidx.compose.runtime.remember(context) {
        DeviceRenderCapabilities.detect(context)
    }
    val materialTokens = androidx.compose.runtime.remember(isDark, visualStyle, performanceMode, capabilities) {
        resolveMaterialTokens(
            isDark = isDark,
            requestedStyle = visualStyle,
            performanceMode = performanceMode,
            capabilities = capabilities
        )
    }
    val motionConfig = androidx.compose.runtime.remember(performanceMode, capabilities.isReducedMotionSystem) {
        com.meatproxy.filemanager.ui.motion.MotionConfig(
            reducedMotion = performanceMode || capabilities.isReducedMotionSystem
        )
    }

    CompositionLocalProvider(
        LocalFmColors provides palette,
        LocalFmVisualStyle provides visualStyle,
        LocalFmPerformanceMode provides performanceMode,
        LocalFmCapabilities provides capabilities,
        LocalFmMaterial provides materialTokens,
        com.meatproxy.filemanager.ui.motion.LocalFmMotionConfig provides motionConfig
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildTypography(palette),
            content = content
        )
    }
}
