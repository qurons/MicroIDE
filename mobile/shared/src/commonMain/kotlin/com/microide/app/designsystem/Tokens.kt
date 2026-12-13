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
 * Design tokens (MI-013). Feature code uses [MicroIdeTheme] / MaterialTheme values, never raw colors.
 * Palette: teal primary (PCB/solder-mask feel), amber accent for warnings/hardware states.
 */
internal object Palette {
    val Teal10 = Color(0xFF00201C)
    val Teal20 = Color(0xFF003731)
    val Teal30 = Color(0xFF005048)
    val Teal40 = Color(0xFF006A60)
    val Teal80 = Color(0xFF53DBC9)
    val Teal90 = Color(0xFF74F8E5)

    val Amber30 = Color(0xFF5C4300)
    val Amber40 = Color(0xFF7A5900)
    val Amber80 = Color(0xFFF7BD48)
    val Amber90 = Color(0xFFFFDEA6)

    val Red20 = Color(0xFF690005)
    val Red40 = Color(0xFFBA1A1A)
    val Red80 = Color(0xFFFFB4AB)
    val Red90 = Color(0xFFFFDAD6)

    val Neutral6 = Color(0xFF0E1513)
    val Neutral10 = Color(0xFF161D1B)
    val Neutral12 = Color(0xFF1A2120)
    val Neutral90 = Color(0xFFDDE4E1)
    val Neutral95 = Color(0xFFECF2EF)
    val Neutral98 = Color(0xFFF4FBF8)
    val NeutralVariant30 = Color(0xFF3F4946)
    val NeutralVariant50 = Color(0xFF6F7976)
    val NeutralVariant80 = Color(0xFFBEC9C5)
    val NeutralVariant90 = Color(0xFFDAE5E1)
}

internal val LightColors = lightColorScheme(
    primary = Palette.Teal40,
    onPrimary = Color.White,
    primaryContainer = Palette.Teal90,
    onPrimaryContainer = Palette.Teal10,
    secondary = Palette.Amber40,
    onSecondary = Color.White,
    secondaryContainer = Palette.Amber90,
    onSecondaryContainer = Palette.Amber30,
    error = Palette.Red40,
    onError = Color.White,
    errorContainer = Palette.Red90,
    onErrorContainer = Palette.Red20,
    background = Palette.Neutral98,
    onBackground = Palette.Neutral10,
    surface = Palette.Neutral98,
    onSurface = Palette.Neutral10,
    surfaceVariant = Palette.NeutralVariant90,
    onSurfaceVariant = Palette.NeutralVariant30,
    surfaceContainer = Palette.Neutral95,
    outline = Palette.NeutralVariant50,
)

internal val DarkColors = darkColorScheme(
    primary = Palette.Teal80,
    onPrimary = Palette.Teal20,
    primaryContainer = Palette.Teal30,
    onPrimaryContainer = Palette.Teal90,
    secondary = Palette.Amber80,
    onSecondary = Palette.Amber30,
    secondaryContainer = Palette.Amber30,
    onSecondaryContainer = Palette.Amber90,
    error = Palette.Red80,
    onError = Palette.Red20,
    errorContainer = Palette.Red40,
    onErrorContainer = Palette.Red90,
    background = Palette.Neutral6,
    onBackground = Palette.Neutral90,
    surface = Palette.Neutral6,
    onSurface = Palette.Neutral90,
    surfaceVariant = Palette.NeutralVariant30,
    onSurfaceVariant = Palette.NeutralVariant80,
    surfaceContainer = Palette.Neutral12,
    outline = Palette.NeutralVariant50,
)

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
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

/** Minimum touch target (Material / WCAG 2.5.5 guidance). */
val MinTouchTarget: Dp = 48.dp
