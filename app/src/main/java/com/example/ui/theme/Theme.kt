package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

enum class ThemeMode(val arabicName: String) {
    SYSTEM("تلقائي حسب الجهاز"),
    EMERALD_NIGHT("ليل زمردي"),
    PARCHMENT_DAY("نهار رق المصحف"),
    AMOLED("أسود كامل (AMOLED)"),
    SEPIA("سيبيا للقراءة")
}

fun paletteFor(mode: ThemeMode, systemDark: Boolean): NoorPalette = when (mode) {
    ThemeMode.SYSTEM -> if (systemDark) EmeraldNightPalette else ParchmentDayPalette
    ThemeMode.EMERALD_NIGHT -> EmeraldNightPalette
    ThemeMode.PARCHMENT_DAY -> ParchmentDayPalette
    ThemeMode.AMOLED -> AmoledNightPalette
    ThemeMode.SEPIA -> SepiaReadingPalette
}

private fun NoorPalette.toColorScheme() = if (isDark) {
    darkColorScheme(
        primary = accent,
        onPrimary = background,
        primaryContainer = elevated,
        onPrimaryContainer = accentLight,
        secondary = highlight,
        onSecondary = background,
        secondaryContainer = card,
        onSecondaryContainer = text,
        tertiary = accentSoft,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = card,
        onSurfaceVariant = textSecondary,
        surfaceContainer = card,
        surfaceContainerHigh = elevated,
        surfaceContainerLow = surface,
        error = error,
        outline = accentMuted
    )
} else {
    lightColorScheme(
        primary = accent,
        onPrimary = background,
        primaryContainer = elevated,
        onPrimaryContainer = accentLight,
        secondary = highlight,
        onSecondary = background,
        secondaryContainer = elevated,
        onSecondaryContainer = text,
        tertiary = accentSoft,
        background = background,
        onBackground = text,
        surface = surface,
        onSurface = text,
        surfaceVariant = card,
        onSurfaceVariant = textSecondary,
        surfaceContainer = card,
        surfaceContainerHigh = elevated,
        surfaceContainerLow = surface,
        error = error,
        outline = accentMuted
    )
}

@Composable
fun MyApplicationTheme(
    themeMode: ThemeMode = ThemeMode.EMERALD_NIGHT,
    content: @Composable () -> Unit
) {
    val palette = paletteFor(themeMode, isSystemInDarkTheme())
    CompositionLocalProvider(
        LocalLayoutDirection provides if (com.example.i18n.Tongue.language.rightToLeft) LayoutDirection.Rtl else LayoutDirection.Ltr,
        LocalNoorPalette provides palette
    ) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = Typography,
            content = content
        )
    }
}
