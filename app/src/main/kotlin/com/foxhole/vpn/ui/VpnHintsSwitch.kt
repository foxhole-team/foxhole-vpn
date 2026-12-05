package com.foxhole.vpn.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R

@Composable
internal fun VpnHintsSwitch(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    VpnVisibilitySwitch(checked, enabled, stringResource(R.string.settings_hide_hints), onChange)

@Composable
internal fun VpnVisibilitySwitch(
    checked: Boolean,
    enabled: Boolean,
    label: String,
    onChange: ((Boolean) -> Unit)?,
    showLabel: String = stringResource(R.string.switch_show_hints),
) {
    val interaction = if (onChange == null) {
        Modifier
    } else {
        Modifier.clip(CircleShape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics {
                contentDescription = label
                stateDescription = if (checked) label else showLabel
            }
    }
    Box(Modifier.size(64.dp, 48.dp).then(interaction).padding(start = 2.dp), contentAlignment = Alignment.CenterStart) {
        VpnIconSwitchFace(checked, enabled, if (checked) R.drawable.lin_eye_off else R.drawable.lin_eye)
    }
}

internal data class IconToggleOption(@DrawableRes val icon: Int, val label: String)

@Composable
internal fun VpnIconToggle(
    checked: Boolean,
    enabled: Boolean,
    first: IconToggleOption,
    second: IconToggleOption,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    indicatorModifier: Modifier = Modifier,
    onChange: ((Boolean) -> Unit)?,
) {
    val selected = if (checked) second else first
    val interaction = if (onChange == null) {
        Modifier
    } else {
        Modifier.clip(CircleShape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics {
                contentDescription = "${first.label} / ${second.label}"
                stateDescription = selected.label
            }
    }
    Box(modifier.size(56.dp, VpnToolbarTouchSize).then(interaction), contentAlignment = Alignment.Center) {
        Box(
            Modifier.offset(x = 2.dp)
        ) { VpnIconSwitchFace(checked, enabled || busy, selected.icon, busy, indicatorModifier) }
    }
}

@Composable
private fun VpnIconSwitchFace(
    checked: Boolean,
    enabled: Boolean,
    @DrawableRes icon: Int,
    busy: Boolean = false,
    indicatorModifier: Modifier = Modifier,
) {
    val colors = LocalVpnColors.current
    val system = LocalVpnSystemPalette.current
    val face = vpnToolbarFaceColor()
    val thumb = com.foxhole.vpn.ui.motion.softButtonTone(face, colors.foreground, highlighted = true)
    val iconColor = com.foxhole.vpn.ui.motion.softButtonInk(thumb, if (enabled) colors.foreground else colors.muted)
    val offset by animateDpAsState(if (checked) 24.dp else 2.dp, tween(150), label = "iconTogglePosition")
    Box(
        Modifier.size(48.dp, 26.dp).then(if (system) Modifier else Modifier.shadow(2.dp, CircleShape))
            .background(face, CircleShape).border(1.dp, colors.border, CircleShape),
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = offset).then(indicatorModifier)
                .size(22.dp).background(thumb, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(16.dp), color = iconColor, strokeWidth = 2.dp)
            } else {
                Icon(painterResource(icon), null, Modifier.size(15.dp), tint = iconColor)
            }
        }
    }
}
