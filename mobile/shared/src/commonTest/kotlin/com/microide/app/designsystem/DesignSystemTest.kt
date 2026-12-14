package com.microide.app.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** MI-013 / MI-161 automated checks: WCAG 2.1 AA contrast on light/dark schemes, >=48dp touch target, responsive breakpoints. */
class DesignSystemTest {

    private fun assertSchemeMeetsWcagAA(name: String, scheme: ColorScheme) {
        val pairs = listOf(
            "onPrimary/primary" to (scheme.onPrimary to scheme.primary),
            "onPrimaryContainer/primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
            "onSecondary/secondary" to (scheme.onSecondary to scheme.secondary),
            "onSecondaryContainer/secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
            "onError/error" to (scheme.onError to scheme.error),
            "onErrorContainer/errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
            "onBackground/background" to (scheme.onBackground to scheme.background),
            "onSurface/surface" to (scheme.onSurface to scheme.surface),
            "onSurfaceVariant/surfaceVariant" to (scheme.onSurfaceVariant to scheme.surfaceVariant),
        )
        for ((label, colors) in pairs) {
            val ratio = ContrastChecker.contrastRatio(colors.first, colors.second)
            assertTrue(
                ratio >= ContrastChecker.WCAG_AA_NORMAL_TEXT,
                "$name $label contrast ratio $ratio < ${ContrastChecker.WCAG_AA_NORMAL_TEXT}",
            )
        }
    }

    @Test
    fun lightAndDarkColorSchemesMeetWcagAA() {
        assertSchemeMeetsWcagAA("Light", LightColors)
        assertSchemeMeetsWcagAA("Dark", DarkColors)
    }

    @Test
    fun minimumTouchTargetMeetsAccessibilityGuideline() {
        assertTrue(MinTouchTarget >= 48.dp)
    }

    @Test
    fun responsiveBreakpointsScaleForPhoneLandscapeAndTablet() {
        assertEquals(WindowSizeClass.COMPACT, ResponsiveBreakpoints.classify(390))
        assertEquals(1, ResponsiveBreakpoints.gridColumns(390))

        assertEquals(WindowSizeClass.MEDIUM, ResponsiveBreakpoints.classify(720))
        assertEquals(2, ResponsiveBreakpoints.gridColumns(720))

        assertEquals(WindowSizeClass.EXPANDED, ResponsiveBreakpoints.classify(1024))
        assertEquals(3, ResponsiveBreakpoints.gridColumns(1024))
    }
}
