package com.foxhole.vpn.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R

@Composable
internal fun VpnHintsSwitch(checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val colors = LocalVpnColors.current
    val label = stringResource(R.string.settings_hide_hints)
    val thumb = colors.foreground.copy(alpha = if (enabled) 1f else .38f)
    val position by animateDpAsState(if (checked) 23.dp else 2.dp, tween(150), label = "hintsVisibility")
    Box(
        Modifier.size(52.dp, 48.dp).clip(CircleShape)
            .toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(46.dp, 25.dp).background(colors.panel, CircleShape).border(1.dp, thumb, CircleShape)) {
            Box(
                Modifier.align(Alignment.CenterStart).offset(x = position).size(21.dp)
                    .background(thumb, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(if (checked) R.drawable.lin_eye_off else R.drawable.lin_eye),
                    null,
                    Modifier.size(16.dp),
                    tint = colors.panel
                )
            }
        }
    }
}
