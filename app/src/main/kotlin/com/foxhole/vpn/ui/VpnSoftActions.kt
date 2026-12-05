package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.ui.motion.SoftActionSurface
import com.foxhole.vpn.ui.motion.softButtonInk
import com.foxhole.vpn.ui.motion.softButtonTone

@Composable
internal fun VpnSoftAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = if (LocalVpnSystemPalette.current) ButtonDefaults.shape else RoundedCornerShape(14.dp),
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val palette = LocalVpnColors.current
    val tint = (border?.brush as? SolidColor)?.value ?: colors.contentColor
    val raised = softButtonTone(palette.panel, tint)
    val face = if (enabled) colors.containerColor.compositeOver(raised) else palette.panel
    val ink = if (enabled) softButtonInk(face, colors.contentColor) else palette.muted
    SoftActionSurface(onClick, face, ink, modifier, enabled, shape, padding = contentPadding) {
        ProvideTextStyle(MaterialTheme.typography.labelLarge) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

@Composable
internal fun VpnSoftSecondaryAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = if (LocalVpnSystemPalette.current) ButtonDefaults.shape else RoundedCornerShape(14.dp),
    colors: ButtonColors = vpnNeutralOutlinedButtonColors(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    VpnSoftAction(onClick, modifier, enabled, shape, colors, border, contentPadding, content)
}

internal val VpnToolbarTouchSize = 48.dp
internal val VpnHomeContentEdge = 16.dp
internal val VpnToolbarFaceInset = 9.5.dp
internal val VpnToolbarFaceShape = RoundedCornerShape(12.dp)

@Composable
internal fun vpnToolbarFaceColor(): Color = LocalVpnColors.current.run { softButtonTone(panel, foreground) }

@Composable
internal fun VpnSoftToolbarAction(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = LocalVpnColors.current
    val ink = if (enabled) colors.foreground else colors.muted
    SoftActionSurface(
        onClick,
        vpnToolbarFaceColor(),
        ink,
        modifier.size(VpnToolbarTouchSize),
        enabled,
        VpnToolbarFaceShape,
        inset = VpnToolbarFaceInset - 2.dp,
    ) { androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) { content() } }
}
