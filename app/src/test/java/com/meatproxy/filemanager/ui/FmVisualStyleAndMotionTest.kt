package com.meatproxy.filemanager.ui

import android.os.Build
import com.meatproxy.filemanager.ui.motion.FmMotion
import com.meatproxy.filemanager.ui.theme.DeviceRenderCapabilities
import com.meatproxy.filemanager.ui.theme.GlassRole
import com.meatproxy.filemanager.ui.theme.VisualStyle
import com.meatproxy.filemanager.ui.theme.resolveMaterialTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FmVisualStyleAndMotionTest {

    private val modernCaps = DeviceRenderCapabilities(
        sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE,
        isLowRamDevice = false,
        isPowerSaveMode = false,
        isReducedMotionSystem = false,
        isHighContrastText = false
    )

    private val legacyCaps = DeviceRenderCapabilities(
        sdkInt = Build.VERSION_CODES.Q, // API 29 (< API 31)
        isLowRamDevice = false,
        isPowerSaveMode = false,
        isReducedMotionSystem = false,
        isHighContrastText = false
    )

    private val lowRamCaps = modernCaps.copy(isLowRamDevice = true)
    private val batterySaverCaps = modernCaps.copy(isPowerSaveMode = true)

    @Test
    fun performanceModeOverridesGlassAndShadersWhilePreservingRequestedStyle() {
        for (isDark in listOf(true, false)) {
            for (style in listOf(VisualStyle.FROSTED_GLASS, VisualStyle.LIQUID_GLASS)) {
                val tokens = resolveMaterialTokens(
                    isDark = isDark,
                    requestedStyle = style,
                    performanceMode = true,
                    capabilities = modernCaps
                )
                assertEquals(style, tokens.requestedStyle)
                assertEquals(VisualStyle.STANDARD, tokens.effectiveStyle)
                assertTrue(tokens.performanceMode)
                assertFalse(tokens.useBackdropBlur)
                assertFalse(tokens.useSpecularSheen)
                assertFalse(tokens.useAgslRefraction)
                assertFalse(tokens.blurEnabledFor(GlassRole.FLOATING_CHROME))
                assertFalse(tokens.blurEnabledFor(GlassRole.TOP_BAR))
                assertFalse(tokens.blurEnabledFor(GlassRole.POPUP_AND_DIALOG))
            }
        }
    }

    @Test
    fun cardsNeverEnableBackdropBlurEvenInLiquidGlass() {
        for (isDark in listOf(true, false)) {
            for (style in VisualStyle.entries) {
                val tokens = resolveMaterialTokens(
                    isDark = isDark,
                    requestedStyle = style,
                    performanceMode = false,
                    capabilities = modernCaps
                )
                assertFalse(
                    "Scrollable cards must never invoke backdrop blur passes",
                    tokens.blurEnabledFor(GlassRole.CARD)
                )
            }
        }
    }

    @Test
    fun frostedAndLiquidGlassEnableBlurOnModernDevicesAndRespectContrastFloors() {
        for (isDark in listOf(true, false)) {
            for (style in listOf(VisualStyle.FROSTED_GLASS, VisualStyle.LIQUID_GLASS)) {
                val tokens = resolveMaterialTokens(
                    isDark = isDark,
                    requestedStyle = style,
                    performanceMode = false,
                    capabilities = modernCaps
                )
                assertTrue(tokens.useBackdropBlur)
                assertTrue(tokens.blurEnabledFor(GlassRole.FLOATING_CHROME))
                assertTrue(tokens.blurEnabledFor(GlassRole.TOP_BAR))
                assertTrue(tokens.blurEnabledFor(GlassRole.POPUP_AND_DIALOG))

                val minChromeAlpha = if (style == VisualStyle.LIQUID_GLASS) 0.20f else 0.50f
                val minSurfaceAlpha = if (isDark) 0.64f else 0.68f
                assertTrue(tokens.chromeContainerColor.alpha >= minChromeAlpha)
                assertTrue(tokens.popupContainerColor.alpha >= minSurfaceAlpha)
                assertTrue(tokens.dialogContainerColor.alpha >= minSurfaceAlpha)
                assertTrue(tokens.topBarContainerColor.alpha >= minSurfaceAlpha)

                if (style == VisualStyle.LIQUID_GLASS) {
                    assertTrue(tokens.useSpecularSheen)
                    assertTrue(tokens.useAgslRefraction)
                } else {
                    assertFalse(tokens.useSpecularSheen)
                    assertFalse(tokens.useAgslRefraction)
                }
            }
        }
    }

    @Test
    fun legacyLowRamAndBatterySaverTriggerHighContrastFallbackWithoutBlur() {
        val fallbackCaps = listOf(legacyCaps, lowRamCaps, batterySaverCaps)
        for (caps in fallbackCaps) {
            for (isDark in listOf(true, false)) {
                val tokens = resolveMaterialTokens(
                    isDark = isDark,
                    requestedStyle = VisualStyle.LIQUID_GLASS,
                    performanceMode = false,
                    capabilities = caps
                )
                assertFalse(tokens.useBackdropBlur)
                assertFalse(tokens.useAgslRefraction)
                assertTrue(tokens.isBlurFallbackActive)
                assertTrue(
                    "Fallback surfaces must raise alpha >= 0.90 for legibility",
                    tokens.chromeContainerColor.alpha >= 0.90f
                )
            }
        }
    }

    @Test
    fun nonLinearScrollCollapseCurvesAreMonotonicAndClamped() {
        assertEquals(0f, FmMotion.easeOutCollapse(-0.5f), 0.0001f)
        assertEquals(0f, FmMotion.easeOutCollapse(0f), 0.0001f)
        assertEquals(1f, FmMotion.easeOutCollapse(1f), 0.0001f)
        assertEquals(1f, FmMotion.easeOutCollapse(1.8f), 0.0001f)

        var prev = 0f
        for (i in 1..20) {
            val t = i / 20f
            val cur = FmMotion.easeOutCollapse(t)
            assertTrue("easeOutCollapse must be monotonically increasing", cur >= prev)
            prev = cur
        }
        // Ease-out should progress faster early on (at t=0.5, value > 0.5)
        assertTrue(FmMotion.easeOutCollapse(0.5f) > 0.7f)

        assertEquals(0f, FmMotion.smoothstep(0.2f, 0.9f, 0.1f), 0.0001f)
        assertEquals(1f, FmMotion.smoothstep(0.2f, 0.9f, 0.95f), 0.0001f)
        assertEquals(0.5f, FmMotion.smoothstep(0.2f, 0.8f, 0.5f), 0.0001f)
    }

    @Test
    fun staggerSuppressionProtectsFastScrollAndReducedMotion() {
        // Initial viewport item within cap should animate
        assertFalse(
            FmMotion.shouldSuppressStagger(
                slotIndex = 2,
                maxStaggerSlots = 6,
                scrollVelocityDpPerSec = 0f,
                reducedMotion = false,
                hasScrolledPastInitial = false
            )
        )
        // Past max slots -> suppressed
        assertTrue(
            FmMotion.shouldSuppressStagger(
                slotIndex = 6,
                maxStaggerSlots = 6,
                scrollVelocityDpPerSec = 0f,
                reducedMotion = false,
                hasScrolledPastInitial = false
            )
        )
        // Fast scroll -> suppressed
        assertTrue(
            FmMotion.shouldSuppressStagger(
                slotIndex = 1,
                maxStaggerSlots = 6,
                scrollVelocityDpPerSec = 950f,
                reducedMotion = false,
                hasScrolledPastInitial = false
            )
        )
        // Performance mode / reduced motion -> suppressed
        assertTrue(
            FmMotion.shouldSuppressStagger(
                slotIndex = 0,
                maxStaggerSlots = 6,
                scrollVelocityDpPerSec = 0f,
                reducedMotion = true,
                hasScrolledPastInitial = false
            )
        )
    }
}
