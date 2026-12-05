package com.foxhole.vpn.ui.motion

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.foxhole.vpn.ui.LocalVpnColors
import com.foxhole.vpn.ui.LocalVpnPalette
import com.foxhole.vpn.ui.LocalVpnSystemPalette

internal data class ModalAppearance(val surface: Color, val scrim: Color, val secondary: Color, val faint: Color)

internal val LocalModalSurface = staticCompositionLocalOf<Color?> { null }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun modalAppearance(): ModalAppearance {
    val colors = LocalVpnColors.current
    if (LocalVpnSystemPalette.current) {
        val scheme = androidx.compose.material3.MaterialTheme.colorScheme
        return modalAppearanceFor(
            LocalModalSurface.current ?: scheme.surface,
            scheme.surfaceContainerLow,
            scheme.onSurface,
            scheme.onSurfaceVariant,
            scheme.outline
        )
    }
    val custom = LocalVpnPalette.current != null
    val parent = LocalModalSurface.current ?: colors.background
    return remember(colors, custom, parent) {
        if (custom) {
            modalAppearanceFor(parent, colors.panel, colors.foreground, colors.muted, colors.faint)
        } else {
            // Keep the Original material itself intact, including its warm dark and OLED variants.
            val scrim = Color.Black.copy(alpha = if (colors.light) .48f else .64f)
            ModalAppearance(
                colors.panel,
                scrim,
                readableModalInk(colors.muted, colors.foreground, colors.panel),
                readableModalInk(colors.faint, colors.foreground, colors.panel)
            )
        }
    }
}

private fun ratio(a: Color, b: Color): Float {
    val x = a.luminance() + .05f
    val y = b.luminance() + .05f
    return maxOf(x, y) / minOf(x, y)
}

private fun tint(base: Color, target: Color, step: Int): Color =
    target.copy(alpha = step / 32f).compositeOver(base)

internal fun readableModalInk(ink: Color, foreground: Color, surface: Color): Color =
    (0..32).asSequence().map { tint(ink, foreground, it) }.firstOrNull { ratio(it, surface) >= 4.5f } ?: foreground

private fun modalAppearanceFor(parent: Color, base: Color, text: Color, secondary: Color, faint: Color): ModalAppearance {
    fun separation(surface: Color, scrim: Color): Float =
        minOf(ratio(surface, scrim.compositeOver(parent)), ratio(surface, scrim.compositeOver(surface)))
    val normalScrim = Color.Black.copy(alpha = .48f)
    fun surfaceFor(scrim: Color): Color = (0..32).asSequence()
        .map { tint(base, text, it) }.firstOrNull { separation(it, scrim) >= 2f } ?: base
    val moderateScrim = if (separation(base, normalScrim) >= 2f) normalScrim else Color.Black.copy(alpha = .72f)
    val moderateSurface = surfaceFor(moderateScrim)
    // Deepen the background dim before sacrificing the theme's primary text contrast.
    val scrim = if (ratio(moderateSurface, text) >= 4.5f) moderateScrim else Color.Black.copy(alpha = .88f)
    val surface = if (scrim == moderateScrim) moderateSurface else surfaceFor(scrim)
    return ModalAppearance(
        surface,
        scrim,
        readableModalInk(secondary, text, surface),
        readableModalInk(faint, text, surface)
    )
}

@Composable
internal fun ModalWindowDim(scrim: Color) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    DisposableEffect(window, scrim) {
        val prior = window?.attributes?.dimAmount
        window?.setDimAmount(scrim.alpha)
        onDispose { if (prior != null) window?.setDimAmount(prior) }
    }
}
