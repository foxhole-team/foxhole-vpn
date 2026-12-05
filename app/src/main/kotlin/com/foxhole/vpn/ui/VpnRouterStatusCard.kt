package com.foxhole.vpn.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.routerStatusPresentation
import com.foxhole.vpn.router.routerControlText as text

@Composable
internal fun RouterProfileButton(state: RouterControlState, enabled: Boolean, onClick: () -> Unit) {
    val servers = state.snapshot?.servers.orEmpty()
    val selected = servers.firstOrNull { it.text("id") == (state.selectedServerId ?: state.snapshot?.desiredServerId) }
    val label = selected?.text("name") ?: stringResource(R.string.router_choose_profile_title)
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        VpnProfileChoiceButton(label, enabled && state.controlsAvailable, onClick)
    }
}

@Composable
internal fun RouterExclusionBadge(state: RouterControlState, enabled: Boolean, onClick: () -> Unit) {
    val status = routerStatusPresentation(state)
    val traffic = com.foxhole.vpn.router.routerCountryDirectControl(
        state.preferences,
        state.routerCountryCode,
        state.snapshot
    )
    val style = MaterialTheme.typography.labelSmall
    val size = vpnFlagIconSize(style)
    val shape = androidx.compose.foundation.shape.CircleShape
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(
            Modifier.clip(shape).clickable(
                enabled = enabled && state.controlsAvailable && traffic.canChange,
                role = androidx.compose.ui.semantics.Role.Button,
                onClick = onClick
            )
                .border(1.dp, LocalVpnColors.current.muted, shape).padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(stringResource(R.string.router_exclusion_badge), style = style)
            if (status.countryCode != null) {
                VpnFlagIcon(
                    countryCode = status.countryCode,
                    style = style,
                    modifier = Modifier.semantics { contentDescription = status.countryCode }
                )
            } else {
                Text(
                    stringResource(
                        if (status.localTraffic == false) {
                            R.string.router_status_local_off
                        } else {
                            R.string.router_review_status_unknown
                        }
                    ),
                    style = style
                )
            }
            if (state.stage == RouterControlStage.CONNECTED && state.snapshot?.gamesDirect == true) {
                Icon(
                    painterResource(R.drawable.router_gamepad),
                    stringResource(R.string.router_gamepad_description),
                    modifier = Modifier.size(size),
                    tint = LocalVpnColors.current.muted
                )
            }
        }
    }
}

@Composable
internal fun RouterHubConnectionStatus(state: RouterControlState, discovering: Boolean) {
    val connected = routerStatusPresentation(state).connected
    val vpnPending = state.stage == RouterControlStage.CONNECTED && state.vpnChange != null
    val connecting = discovering || state.stage == RouterControlStage.CONNECTING
    val value = when {
        connecting -> R.string.router_loader_connecting
        state.stage == RouterControlStage.OFFLINE || state.managementAccessUnavailable -> R.string.router_management_unavailable_title
        vpnPending -> R.string.router_vpn_updating_status
        connected == true -> R.string.router_status_connected
        connected == false -> R.string.router_status_disconnected
        else -> R.string.router_review_status_unknown
    }
    val tint = when (value) {
        R.string.router_status_connected -> routerConnectColor()
        R.string.router_status_disconnected -> MaterialTheme.colorScheme.error
        else -> LocalVpnColors.current.muted
    }
    RouterHubStatusLine(
        value,
        pending = value == R.string.router_vpn_updating_status || value == R.string.router_loader_connecting,
        tint = tint
    )
}
