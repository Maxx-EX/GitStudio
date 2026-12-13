package com.gitstudio.editor.ui.theme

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class GitPalette(
    val background: Color,
    val backgroundSoft: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceSunken: Color,
    val divider: Color,
    val primary: Color,
    val primaryDeep: Color,
    val primarySoft: Color,
    val secondary: Color,
    val secondarySoft: Color,
    val accent: Color,
    val accentSoft: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val added: Color,
    val addedBg: Color,
    val removed: Color,
    val removedBg: Color,
    val hunk: Color,
    val warning: Color,
    val warningBg: Color,
    val danger: Color,
    val dark: Boolean
)

val LocalPalette = staticCompositionLocalOf {
    GitPalette(
        Ink.Background, Ink.BackgroundSoft, Ink.Surface, Ink.SurfaceRaised, Ink.SurfaceSunken,
        Ink.Divider, Ink.Primary, Ink.PrimaryDeep, Ink.PrimarySoft, Ink.Secondary, Ink.SecondarySoft,
        Ink.Accent, Ink.AccentSoft, Ink.Text, Ink.TextSecondary, Ink.TextTertiary,
        Ink.Added, Ink.AddedBg, Ink.Removed, Ink.RemovedBg, Ink.Hunk,
        Ink.Warning, Ink.WarningBg, Ink.Danger, false
    )
}

private fun lightPalette() = GitPalette(
    Ink.Background, Ink.BackgroundSoft, Ink.Surface, Ink.SurfaceRaised, Ink.SurfaceSunken,
    Ink.Divider, Ink.Primary, Ink.PrimaryDeep, Ink.PrimarySoft, Ink.Secondary, Ink.SecondarySoft,
    Ink.Accent, Ink.AccentSoft, Ink.Text, Ink.TextSecondary, Ink.TextTertiary,
    Ink.Added, Ink.AddedBg, Ink.Removed, Ink.RemovedBg, Ink.Hunk,
    Ink.Warning, Ink.WarningBg, Ink.Danger, false
)

private fun darkPalette() = GitPalette(
    InkDark.Background, InkDark.BackgroundSoft, InkDark.Surface, InkDark.SurfaceRaised,
    InkDark.SurfaceSunken, InkDark.Divider, InkDark.Primary, InkDark.PrimaryDeep,
    InkDark.PrimarySoft, InkDark.Secondary, InkDark.SecondarySoft, InkDark.Accent,
    InkDark.AccentSoft, InkDark.Text, InkDark.TextSecondary, InkDark.TextTertiary,
    InkDark.Added, InkDark.AddedBg, InkDark.Removed, InkDark.RemovedBg, InkDark.Hunk,
    InkDark.Warning, InkDark.WarningBg, InkDark.Danger, true
)

private fun eyePalette() = GitPalette(
    InkEye.Background, InkEye.BackgroundSoft, InkEye.Surface, InkEye.SurfaceRaised,
    InkEye.SurfaceSunken, InkEye.Divider, InkEye.Primary, InkEye.PrimaryDeep,
    InkEye.PrimarySoft, InkEye.Secondary, InkEye.SecondarySoft, InkEye.Accent,
    InkEye.AccentSoft, InkEye.Text, InkEye.TextSecondary, InkEye.TextTertiary,
    InkEye.Added, InkEye.AddedBg, InkEye.Removed, InkEye.RemovedBg, InkEye.Hunk,
    InkEye.Warning, InkEye.WarningBg, InkEye.Danger, false
)

private fun paletteFor(mode: String, systemDark: Boolean): GitPalette = when (mode) {
    "DARK" -> darkPalette()
    "EYE" -> eyePalette()
    "SYSTEM" -> if (systemDark) darkPalette() else lightPalette()
    else -> lightPalette()
}

val GitTypography = Typography(
    displaySmall = TextStyle(fontSize = 26.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium)
)

val CodeFont = FontFamily.Monospace

@Composable
fun GitStudioTheme(mode: String = "LIGHT", content: @Composable () -> Unit) {
    val palette = paletteFor(mode, isSystemInDarkTheme())

    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = Color(0xFF101418),
            primaryContainer = palette.primarySoft,
            onPrimaryContainer = palette.primaryDeep,
            secondary = palette.secondary,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceSunken,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = Color.White,
            primaryContainer = palette.primarySoft,
            onPrimaryContainer = palette.primaryDeep,
            secondary = palette.secondary,
            onSecondary = Color.White,
            secondaryContainer = palette.secondarySoft,
            background = palette.background,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceSunken,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.divider,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = GitTypography,
            content = content
        )
    }
}

object GitTheme {
    val palette: GitPalette
        @Composable get() = LocalPalette.current
}