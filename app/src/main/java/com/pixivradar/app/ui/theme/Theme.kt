package com.pixivradar.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class AppThemeMode(val label: String) {
    LIGHT("浅色美术馆"),
    DARK("深色暗房"),
    SYSTEM("跟随系统")
}

data class RadarPalette(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val cardElevated: Color,
    val soft: Color,
    val border: Color,
    val borderStrong: Color,
    val ink: Color,
    val muted: Color,
    val dim: Color,
    val accent: Color,
    val accentBg: Color,
    val accentBorder: Color,
    val humanFg: Color,
    val humanBg: Color,
    val aiFg: Color,
    val aiBg: Color,
    val roseFg: Color,
    val roseBg: Color,
    val amberFg: Color,
    val amberBg: Color,
    val onAccent: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val navBg: Color
)

/**
 * Editorial Ivory — Warm art gallery aesthetic designed to frame illustrations cleanly.
 */
private val EditorialIvoryPalette = RadarPalette(
    isDark = false,
    bg = Color(0xFFF6F4EF),
    card = Color(0xFFFFFFFF),
    cardElevated = Color(0xFFFCFAF6),
    soft = Color(0xFFEEEAE1),
    border = Color(0xFFE5DFD3),
    borderStrong = Color(0xFFD2C9B8),
    ink = Color(0xFF17171B),
    muted = Color(0xFF605D66),
    dim = Color(0xFF76717E),
    accent = Color(0xFF1D4E89),
    accentBg = Color(0x161D4E89),
    accentBorder = Color(0x451D4E89),
    humanFg = Color(0xFF147A59),
    humanBg = Color(0x16147A59),
    aiFg = Color(0xFF6B46C1),
    aiBg = Color(0x166B46C1),
    roseFg = Color(0xFFC43B4B),
    roseBg = Color(0x16C43B4B),
    amberFg = Color(0xFF9A5206),
    amberBg = Color(0x18B3620A),
    onAccent = Color(0xFFFFFFFF),
    heroStart = Color(0xFF1B2438),
    heroEnd = Color(0xFF2B416E),
    navBg = Color(0xD9FFFFFF)
)

/**
 * Obsidian Studio — Darkroom gallery aesthetic for color-accurate late-night curation.
 */
private val ObsidianStudioPalette = RadarPalette(
    isDark = true,
    bg = Color(0xFF0D0E12),
    card = Color(0xFF161820),
    cardElevated = Color(0xFF1D202B),
    soft = Color(0xFF232734),
    border = Color(0xFF2B3040),
    borderStrong = Color(0xFF3C4358),
    ink = Color(0xFFF3F1EC),
    muted = Color(0xFF9EA2B0),
    dim = Color(0xFF8A8F9E),
    accent = Color(0xFF6EA8FE),
    accentBg = Color(0x246EA8FE),
    accentBorder = Color(0x556EA8FE),
    humanFg = Color(0xFF3FD6A3),
    humanBg = Color(0x223FD6A3),
    aiFg = Color(0xFFB39DFF),
    aiBg = Color(0x22B39DFF),
    roseFg = Color(0xFFFB7185),
    roseBg = Color(0x22FB7185),
    amberFg = Color(0xFFFBBF24),
    amberBg = Color(0x22FBBF24),
    onAccent = Color(0xFF091B36),
    heroStart = Color(0xFF161D30),
    heroEnd = Color(0xFF253459),
    navBg = Color(0xD9171A23)
)


/** Design tokens: type scale (badge floor 11sp). */
object RadarType {
    val Display = 22.sp
    val Title = 17.sp
    val Subtitle = 15.sp
    val Body = 13.5.sp
    val Caption = 12.sp
    val Badge = 11.sp
}

/** Design tokens: corner radius scale. */
object RadarRadius {
    val Small = 10.dp
    val Medium = 14.dp
    val Large = 20.dp
    val Pill = 999.dp
}

/** Design tokens: 4dp spacing baseline; page margin 16, card padding 14, min touch target 48. */
object RadarSpacing {
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 12.dp
    val Lg: Dp = 16.dp
    val Xl: Dp = 20.dp
    val Page: Dp = 16.dp
    val Card: Dp = 14.dp
    val TouchTarget: Dp = 48.dp
}

/** Unified shadow hierarchy (soft, wide shadows; glass only for chrome). */
object RadarElevation {
    val Card: Dp = 2.dp
    val Raised: Dp = 6.dp
    val Overlay: Dp = 12.dp
}

val LocalRadarPalette = staticCompositionLocalOf { EditorialIvoryPalette }

object RadarColors {
    val IsDark: Boolean @Composable get() = LocalRadarPalette.current.isDark
    val Bg: Color @Composable get() = LocalRadarPalette.current.bg
    val Card: Color @Composable get() = LocalRadarPalette.current.card
    val CardElevated: Color @Composable get() = LocalRadarPalette.current.cardElevated
    val Soft: Color @Composable get() = LocalRadarPalette.current.soft
    val Border: Color @Composable get() = LocalRadarPalette.current.border
    val BorderStrong: Color @Composable get() = LocalRadarPalette.current.borderStrong
    val Ink: Color @Composable get() = LocalRadarPalette.current.ink
    val Muted: Color @Composable get() = LocalRadarPalette.current.muted
    val Dim: Color @Composable get() = LocalRadarPalette.current.dim
    val Accent: Color @Composable get() = LocalRadarPalette.current.accent
    val AccentBg: Color @Composable get() = LocalRadarPalette.current.accentBg
    val AccentBorder: Color @Composable get() = LocalRadarPalette.current.accentBorder
    val HumanFg: Color @Composable get() = LocalRadarPalette.current.humanFg
    val HumanBg: Color @Composable get() = LocalRadarPalette.current.humanBg
    val AiFg: Color @Composable get() = LocalRadarPalette.current.aiFg
    val AiBg: Color @Composable get() = LocalRadarPalette.current.aiBg
    val RoseFg: Color @Composable get() = LocalRadarPalette.current.roseFg
    val RoseBg: Color @Composable get() = LocalRadarPalette.current.roseBg
    val DangerFg: Color @Composable get() = LocalRadarPalette.current.roseFg
    val DangerBg: Color @Composable get() = LocalRadarPalette.current.roseBg
    val AmberFg: Color @Composable get() = LocalRadarPalette.current.amberFg
    val AmberBg: Color @Composable get() = LocalRadarPalette.current.amberBg
    val OnAccent: Color @Composable get() = LocalRadarPalette.current.onAccent
    val HeroStart: Color @Composable get() = LocalRadarPalette.current.heroStart
    val HeroEnd: Color @Composable get() = LocalRadarPalette.current.heroEnd
    val NavBg: Color @Composable get() = LocalRadarPalette.current.navBg
}

private val GalleryTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontSize = 17.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.1.sp
    )
)

@Composable
fun PixivRadarTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val palette = if (useDark) ObsidianStudioPalette else EditorialIvoryPalette

    val colorScheme = if (useDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentBg,
            onPrimaryContainer = palette.accent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.accentBg,
            onSecondaryContainer = palette.accent,
            tertiary = palette.humanFg,
            onTertiary = palette.onAccent,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.soft,
            onSurfaceVariant = palette.muted,
            surfaceContainerLowest = palette.bg,
            surfaceContainerLow = palette.bg,
            surfaceContainer = palette.card,
            surfaceContainerHigh = palette.cardElevated,
            surfaceContainerHighest = palette.soft,
            outline = palette.border,
            outlineVariant = palette.border,
            error = palette.roseFg
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentBg,
            onPrimaryContainer = palette.accent,
            secondary = palette.accent,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.accentBg,
            onSecondaryContainer = palette.accent,
            tertiary = palette.humanFg,
            onTertiary = palette.onAccent,
            background = palette.bg,
            onBackground = palette.ink,
            surface = palette.card,
            onSurface = palette.ink,
            surfaceVariant = palette.soft,
            onSurfaceVariant = palette.muted,
            surfaceContainerLowest = palette.card,
            surfaceContainerLow = palette.bg,
            surfaceContainer = palette.card,
            surfaceContainerHigh = palette.cardElevated,
            surfaceContainerHighest = palette.soft,
            outline = palette.border,
            outlineVariant = palette.border,
            error = palette.roseFg
        )
    }

    CompositionLocalProvider(LocalRadarPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = GalleryTypography,
            content = content
        )
    }
}
