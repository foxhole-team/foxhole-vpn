package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.routerStatusPresentation

@Composable
internal fun VpnRouterStatusCard(
    state: RouterControlState,
    onProfileClick: (() -> Unit)? = null,
    onLocalTrafficClick: (() -> Unit)? = null
) {
    val status = routerStatusPresentation(state)
    val style = MaterialTheme.typography.bodyMedium
    val colors = LocalVpnColors.current
    val rowHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
        style.lineHeight.toDp() + 8.dp
    }.coerceAtLeast(40.dp)
    val profileChevronHeight = vpnFlagIconSize(style, 1, 1).height
    val localTraffic = com.foxhole.vpn.router.routerCountryDirectControl(
        state.preferences,
        state.routerCountryCode,
        state.snapshot
    )
    val unknown = stringResource(R.string.router_review_status_unknown)
    val rowShape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
    // Paint the panel without clipping the smaller rounded outline of its last row.
    Column(
        Modifier.fillMaxWidth().background(
            MaterialTheme.colorScheme.surface,
            androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
        )
            .padding(horizontal = 3.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = rowHeight.coerceAtLeast(48.dp))
                .border(BorderStroke(1.dp, colors.border), rowShape).clip(rowShape)
                .clickable(
                    enabled = onProfileClick != null && state.controlsAvailable,
                    onClick = { onProfileClick?.invoke() }
                )
                .padding(horizontal = 8.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(R.drawable.lin_profiles), null, Modifier.size(20.dp), tint = colors.muted)
            Text(
                stringResource(R.string.router_status_profile),
                style = style,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            Text(
                status.profileName ?: if (status.connected == null) unknown else stringResource(R.string.router_status_no_profile),
                Modifier.weight(1f),
                textAlign = TextAlign.End,
                style = style,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (onProfileClick != null) {
                Icon(
                    painterResource(R.drawable.router_status_chevron),
                    null,
                    Modifier.size(width = profileChevronHeight * (10f / 18f), height = profileChevronHeight),
                    tint = colors.muted
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = rowHeight.coerceAtLeast(48.dp))
                .border(BorderStroke(1.dp, colors.border), rowShape).clip(rowShape)
                .clickable(enabled = onLocalTrafficClick != null && state.controlsAvailable && localTraffic.canChange, onClick = {
                    onLocalTrafficClick?.invoke()
                }).padding(horizontal = 8.dp).semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(R.drawable.router_review_globe), null, Modifier.size(20.dp), tint = colors.muted)
            Text(
                stringResource(R.string.router_status_location),
                Modifier.weight(1f),
                style = style,
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (status.countryCode != null) {
                VpnFlagIcon(countryCode = status.countryCode, style = style)
                Text(status.countryCode, style = style)
            } else {
                Text(
                    if (status.localTraffic == false) stringResource(R.string.router_status_local_off) else unknown,
                    Modifier.weight(1f),
                    textAlign = TextAlign.End,
                    style = style,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
