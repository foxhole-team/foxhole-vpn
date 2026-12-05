package com.foxhole.vpn.ui.palette

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

private fun onSolid(color: Color): Color {
    val luminance = color.luminance()
    return if ((luminance + 0.05f) / 0.05f >= 1.05f / (luminance + 0.05f)) Color.Black else Color.White
}

internal fun VpnPalette.scheme(accentId: String): ColorScheme {
    val c = colors
    val choice = accentFor(accentId)
    val base = if (c.light) lightColorScheme() else darkColorScheme()
    return base.copy(
        primary = choice.accent, onPrimary = choice.onAccent,
        primaryContainer = panelAlt, onPrimaryContainer = c.foreground,
        inversePrimary = choice.onAccent,
        secondary = information, onSecondary = onSolid(information),
        secondaryContainer = panelAlt, onSecondaryContainer = c.foreground,
        tertiary = data, onTertiary = onSolid(data),
        tertiaryContainer = panelAlt, onTertiaryContainer = c.foreground,
        background = c.background, onBackground = c.foreground,
        surface = c.panel, onSurface = c.foreground,
        surfaceVariant = panelAlt, onSurfaceVariant = c.muted,
        surfaceTint = choice.accent,
        inverseSurface = c.foreground, inverseOnSurface = c.background,
        error = error, onError = onSolid(error),
        errorContainer = panelAlt, onErrorContainer = error,
        outline = c.border, outlineVariant = c.border, scrim = Color.Black,
        surfaceBright = panelAlt, surfaceDim = c.background,
        surfaceContainerLowest = c.background, surfaceContainerLow = c.panel,
        surfaceContainer = c.panel, surfaceContainerHigh = panelAlt,
        surfaceContainerHighest = panelAlt,
    )
}
