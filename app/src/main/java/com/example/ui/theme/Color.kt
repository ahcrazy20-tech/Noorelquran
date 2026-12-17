package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Semantic palette of the app. Every screen reads its colors from the active palette, so the
 * whole app follows the theme the user picks (Emerald night, Parchment day, AMOLED, Sepia).
 */
data class NoorPalette(
    val isDark: Boolean,
    /** App background. Also used as content color on top of [accent] / [highlight]. */
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevated: Color,
    /** Main accent (gold in dark themes). */
    val accent: Color,
    /** Main text on cards. */
    val accentLight: Color,
    val accentSoft: Color,
    val accentMuted: Color,
    val text: Color,
    val textSecondary: Color,
    val highlight: Color,
    val error: Color,
    val mushafPage: Color,
    val mushafInk: Color,
    val mushafBorder: Color,
    val mushafMarker: Color
)

val EmeraldNightPalette = NoorPalette(
    isDark = true,
    background = Color(0xFF071E19),
    surface = Color(0xFF0D2E26),
    card = Color(0xFF133C32),
    elevated = Color(0xFF1A4D40),
    accent = Color(0xFFD4AF37),
    accentLight = Color(0xFFF3E5AB),
    accentSoft = Color(0xFFE5C158),
    accentMuted = Color(0xFF9E8229),
    text = Color(0xFFF7F4EB),
    textSecondary = Color(0xFFB7CFC6),
    highlight = Color(0xFF2CE5B5),
    error = Color(0xFFFF6B6B),
    mushafPage = Color(0xFFFAF6EB),
    mushafInk = Color(0xFF1C160B),
    mushafBorder = Color(0xFFC8A24A),
    mushafMarker = Color(0xFF8A6A12)
)

val ParchmentDayPalette = NoorPalette(
    isDark = false,
    background = Color(0xFFF6F0E1),
    surface = Color(0xFFFBF7EC),
    card = Color(0xFFFFFDF7),
    elevated = Color(0xFFF0E6CF),
    accent = Color(0xFF0B5A47),
    accentLight = Color(0xFF2B2416),
    accentSoft = Color(0xFF8A6A12),
    accentMuted = Color(0xFFB99A52),
    text = Color(0xFF1C160B),
    textSecondary = Color(0xFF5C5240),
    highlight = Color(0xFF00796B),
    error = Color(0xFFB3261E),
    mushafPage = Color(0xFFFFFCF2),
    mushafInk = Color(0xFF1C160B),
    mushafBorder = Color(0xFFC8A24A),
    mushafMarker = Color(0xFF7A5C0E)
)

val AmoledNightPalette = NoorPalette(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF0A0A0A),
    card = Color(0xFF121212),
    elevated = Color(0xFF1E1E1E),
    accent = Color(0xFFE0BD52),
    accentLight = Color(0xFFEDE6D3),
    accentSoft = Color(0xFFE5C158),
    accentMuted = Color(0xFF8C7536),
    text = Color(0xFFEDE6D3),
    textSecondary = Color(0xFFA8A296),
    highlight = Color(0xFF4FD1B0),
    error = Color(0xFFFF7A7A),
    mushafPage = Color(0xFF000000),
    mushafInk = Color(0xFFEDE6D3),
    mushafBorder = Color(0xFF5E4E22),
    mushafMarker = Color(0xFFE0BD52)
)

val SepiaReadingPalette = NoorPalette(
    isDark = false,
    background = Color(0xFFEFE2C8),
    surface = Color(0xFFF5EAD3),
    card = Color(0xFFF9F0DC),
    elevated = Color(0xFFE8D7B4),
    accent = Color(0xFF7A4B12),
    accentLight = Color(0xFF3A2A14),
    accentSoft = Color(0xFF9C6B1E),
    accentMuted = Color(0xFFB08A50),
    text = Color(0xFF2E2210),
    textSecondary = Color(0xFF65543A),
    highlight = Color(0xFF2F6F5E),
    error = Color(0xFFA4281F),
    mushafPage = Color(0xFFF4E6C6),
    mushafInk = Color(0xFF2E2210),
    mushafBorder = Color(0xFFAD8546),
    mushafMarker = Color(0xFF7A4B12)
)

val LocalNoorPalette = staticCompositionLocalOf { EmeraldNightPalette }

/* Theme-aware aliases kept for the existing screens. */
val EmeraldDeep: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.background
val EmeraldSurface: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.surface
val EmeraldCard: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.card
val EmeraldElevated: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.elevated
val GoldPrimary: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.accent
val GoldLight: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.accentLight
val GoldAccent: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.accentSoft
val GoldMuted: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.accentMuted
val TextCream: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.text
val TextSecondarySage: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.textSecondary
val TealHighlight: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.highlight
val CoralError: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.error
val MushafParchment: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.mushafPage
val MushafInkDark: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.mushafInk
val MushafBorderGold: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.mushafBorder
val MushafMarker: Color @Composable @ReadOnlyComposable get() = LocalNoorPalette.current.mushafMarker
