package com.foxhole.vpn.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

@Immutable
internal data class VpnColors(
    val background: Color,
    val foreground: Color,
    val muted: Color,
    val faint: Color,
    val panel: Color,
    val border: Color,
    val connected: Color,
    val light: Boolean,
    val monochrome: Boolean = false,
    val globeLandTint: Color? = null,
    val globeDeviceTint: Color? = null,
    val globeServerTint: Color? = null,
)
