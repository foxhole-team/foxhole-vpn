package com.foxhole.vpn.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlState

@Composable
internal fun RouterOfflineFilter(state: RouterControlState, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val hidden = state.preferences?.hideOfflineDevices != false
    VpnVisibilitySwitch(
        hidden,
        enabled && !state.busy && state.preferences != null,
        stringResource(R.string.router_control_hide_offline),
        onChange,
        showLabel = stringResource(R.string.switch_show_offline),
    )
}
