package com.foxhole.vpn.ui

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

@Composable
internal fun vpnNeutralButtonColors(): ButtonColors {
    val colors = LocalVpnColors.current
    return if (!colors.light && !LocalVpnSystemPalette.current) {
        ButtonDefaults.buttonColors(
            containerColor = colors.foreground,
            contentColor = colors.background,
            disabledContainerColor = colors.panel,
            disabledContentColor = colors.muted,
        )
    } else {
        ButtonDefaults.buttonColors()
    }
}

@Composable
internal fun vpnNeutralOutlinedButtonColors(): ButtonColors {
    val colors = LocalVpnColors.current
    return if (!colors.light && !LocalVpnSystemPalette.current) {
        ButtonDefaults.outlinedButtonColors(
            contentColor = colors.foreground,
            disabledContentColor = colors.muted,
        )
    } else {
        ButtonDefaults.outlinedButtonColors()
    }
}

@Composable
internal fun vpnNeutralTextButtonColors(): ButtonColors {
    val colors = LocalVpnColors.current
    return if (!colors.light && !LocalVpnSystemPalette.current) {
        ButtonDefaults.textButtonColors(
            contentColor = colors.foreground,
            disabledContentColor = colors.muted,
        )
    } else {
        ButtonDefaults.textButtonColors()
    }
}

@Composable
internal fun vpnPrimaryButtonColors(disconnect: Boolean): ButtonColors {
    val colors = LocalVpnColors.current
    val fill = if (disconnect) vpnDeleteColor() else androidx.compose.material3.MaterialTheme.colorScheme.primary
    return ButtonDefaults.buttonColors(
        containerColor = fill,
        contentColor = if (!disconnect) colors.background else if (fill.luminance() > .18f) Color.Black else Color.White,
    )
}

@Composable
internal fun vpnUpdateCheckColors(): ButtonColors {
    val colors = LocalVpnColors.current
    val scheme = androidx.compose.material3.MaterialTheme.colorScheme
    return ButtonDefaults.buttonColors(
        containerColor = scheme.primary,
        contentColor = if (colors.monochrome) colors.background else androidx.compose.ui.graphics.Color.White,
    )
}
