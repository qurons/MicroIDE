package com.microide.app.designsystem

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Responsive window breakpoints (MI-161) aligned with Material 3 adaptive guidance (Compact phone,
 * Medium landscape/foldable, Expanded tablet).
 */
enum class WindowSizeClass { COMPACT, MEDIUM, EXPANDED }

object ResponsiveBreakpoints {
    const val MEDIUM_MIN_DP = 600
    const val EXPANDED_MIN_DP = 840

    fun classify(widthDp: Int): WindowSizeClass = when {
        widthDp >= EXPANDED_MIN_DP -> WindowSizeClass.EXPANDED
        widthDp >= MEDIUM_MIN_DP -> WindowSizeClass.MEDIUM
        else -> WindowSizeClass.COMPACT
    }

    fun gridColumns(widthDp: Int): Int = when (classify(widthDp)) {
        WindowSizeClass.COMPACT -> 1
        WindowSizeClass.MEDIUM -> 2
        WindowSizeClass.EXPANDED -> 3
    }
}

/**
 * WCAG 2.1 contrast ratio helper (MI-013 / MI-161) used in automated tests to guarantee light and dark
 * theme color pairs meet >= 4.5:1 AA normal-text contrast.
 */
object ContrastChecker {

    const val WCAG_AA_NORMAL_TEXT = 4.5
    const val WCAG_AA_LARGE_TEXT = 3.0

    fun relativeLuminance(color: Color): Double {
        fun linear(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = relativeLuminance(foreground)
        val l2 = relativeLuminance(background)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    fun meetsWcagAA(foreground: Color, background: Color): Boolean =
        contrastRatio(foreground, background) >= WCAG_AA_NORMAL_TEXT
}
