package com.microide.app.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Obsidian Studio Design System tokens (Dark + Light, MI-013).
 * Deep obsidian surfaces with 1dp hairline borders, electric cyan primary accents, and emerald
 * hardware/build status indicators — paired with a crisp alabaster/slate Light mode.
 * Every foreground/background pair is verified >= 4.5:1 (WCAG 2.1 AA) by DesignSystemTest.
 */
internal object Palette {
    // Electric Cyan (Primary)
    val CyanDark = Color(0xFF38BDF8)
    val OnCyanDark = Color(0xFF062033)
    val CyanContainerDark = Color(0xFF0E344C)
    val OnCyanContainerDark = Color(0xFFBAE6FD)

    val CyanLight = Color(0xFF0369A1)
    val CyanContainerLight = Color(0xFFE0F2FE)
    val OnCyanContainerLight = Color(0xFF082F49)

    // Emerald (Secondary — USB Connected / Build Succeeded / Synced)
    val EmeraldDark = Color(0xFF34D399)
    val OnEmeraldDark = Color(0xFF042419)
    val EmeraldContainerDark = Color(0xFF0A3327)
    val OnEmeraldContainerDark = Color(0xFFA7F3D0)

    val EmeraldLight = Color(0xFF047857)
    val EmeraldContainerLight = Color(0xFFD1FAE5)
    val OnEmeraldContainerLight = Color(0xFF064E3B)

    // Amber (Tertiary — Dirty / Warning / Local)
    val AmberDark = Color(0xFFFBBF24)
    val OnAmberDark = Color(0xFF2E1F00)
    val AmberContainerDark = Color(0xFF3B2A04)
    val OnAmberContainerDark = Color(0xFFFDE68A)

    val AmberLight = Color(0xFFB45309)
    val AmberContainerLight = Color(0xFFFEF3C7)
    val OnAmberContainerLight = Color(0xFF451A03)

    // Rose (Error)
    val RoseDark = Color(0xFFFB7185)
    val OnRoseDark = Color(0xFF3B0712)
    val RoseContainerDark = Color(0xFF4C0519)
    val OnRoseContainerDark = Color(0xFFFFE4E6)

    val RoseLight = Color(0xFFBE123C)
    val RoseContainerLight = Color(0xFFFFE4E6)
    val OnRoseContainerLight = Color(0xFF4C0519)

    // Obsidian Dark Surfaces
    val ObsidianBg = Color(0xFF0B0E14)
    val ObsidianSurface = Color(0xFF131822)
    val ObsidianSurfaceHigh = Color(0xFF1A2130)
    val ObsidianSurfaceVariant = Color(0xFF18202E)
    val ObsidianText = Color(0xFFF1F5F9)
    val ObsidianMuted = Color(0xFFA5B4CB)
    val ObsidianBorder = Color(0xFF263042)
    val ObsidianBorderSubtle = Color(0xFF1E2736)

    // Obsidian Light Surfaces (Architectural Alabaster / Porcelain)
    val LightBg = Color(0xFFF4F6FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceHigh = Color(0xFFEAF0F7)
    val LightSurfaceVariant = Color(0xFFE5EBF4)
    val LightText = Color(0xFF0F172A)
    val LightMuted = Color(0xFF334155)
    val LightBorder = Color(0xFFCBD5E1)
    val LightBorderSubtle = Color(0xFFDCE3EE)
}

internal val LightColors = lightColorScheme(
    primary = Palette.CyanLight,
    onPrimary = Color.White,
    primaryContainer = Palette.CyanContainerLight,
    onPrimaryContainer = Palette.OnCyanContainerLight,
    secondary = Palette.EmeraldLight,
    onSecondary = Color.White,
    secondaryContainer = Palette.EmeraldContainerLight,
    onSecondaryContainer = Palette.OnEmeraldContainerLight,
    tertiary = Palette.AmberLight,
    onTertiary = Color.White,
    tertiaryContainer = Palette.AmberContainerLight,
    onTertiaryContainer = Palette.OnAmberContainerLight,
    error = Palette.RoseLight,
    onError = Color.White,
    errorContainer = Palette.RoseContainerLight,
    onErrorContainer = Palette.OnRoseContainerLight,
    background = Palette.LightBg,
    onBackground = Palette.LightText,
    surface = Palette.LightBg,
    onSurface = Palette.LightText,
    surfaceVariant = Palette.LightSurfaceVariant,
    onSurfaceVariant = Palette.LightMuted,
    surfaceContainerLowest = Palette.LightSurface,
    surfaceContainerLow = Palette.LightSurface,
    surfaceContainer = Palette.LightSurface,
    surfaceContainerHigh = Palette.LightSurfaceHigh,
    surfaceContainerHighest = Palette.LightSurfaceVariant,
    outline = Palette.LightBorder,
    outlineVariant = Palette.LightBorderSubtle,
)

internal val DarkColors = darkColorScheme(
    primary = Palette.CyanDark,
    onPrimary = Palette.OnCyanDark,
    primaryContainer = Palette.CyanContainerDark,
    onPrimaryContainer = Palette.OnCyanContainerDark,
    secondary = Palette.EmeraldDark,
    onSecondary = Palette.OnEmeraldDark,
    secondaryContainer = Palette.EmeraldContainerDark,
    onSecondaryContainer = Palette.OnEmeraldContainerDark,
    tertiary = Palette.AmberDark,
    onTertiary = Palette.OnAmberDark,
    tertiaryContainer = Palette.AmberContainerDark,
    onTertiaryContainer = Palette.OnAmberContainerDark,
    error = Palette.RoseDark,
    onError = Palette.OnRoseDark,
    errorContainer = Palette.RoseContainerDark,
    onErrorContainer = Palette.OnRoseContainerDark,
    background = Palette.ObsidianBg,
    onBackground = Palette.ObsidianText,
    surface = Palette.ObsidianBg,
    onSurface = Palette.ObsidianText,
    surfaceVariant = Palette.ObsidianSurfaceVariant,
    onSurfaceVariant = Palette.ObsidianMuted,
    surfaceContainerLowest = Color(0xFF080A0F),
    surfaceContainerLow = Palette.ObsidianSurface,
    surfaceContainer = Palette.ObsidianSurface,
    surfaceContainerHigh = Palette.ObsidianSurfaceHigh,
    surfaceContainerHighest = Color(0xFF222B3C),
    outline = Palette.ObsidianBorder,
    outlineVariant = Palette.ObsidianBorderSubtle,
)

/** Dedicated dark code/console well colors (used for build logs and serial stream in both themes). */
object CodeWellColors {
    val Background = Color(0xFF090C11)
    val Text = Color(0xFFE2E8F0)
    val Muted = Color(0xFF64748B)
    val RxGreen = Color(0xFF4ADE80)
    val TxCyan = Color(0xFF38BDF8)
    val WarnAmber = Color(0xFFFBBF24)
    val ErrorRose = Color(0xFFFB7185)
}

/** 4dp grid spacing scale. */
@Immutable
data class Spacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
)

internal val MicroIdeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Minimum touch target (Material / WCAG 2.5.5 guidance). */
val MinTouchTarget: Dp = 48.dp
