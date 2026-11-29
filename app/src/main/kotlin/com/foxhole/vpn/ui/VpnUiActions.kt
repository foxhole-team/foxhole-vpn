package com.foxhole.vpn.ui

internal data class VpnUiActions(
    val connect: () -> Unit,
    val chooseFile: () -> Unit,
    val systemSettings: () -> Unit,
    val consumeFile: () -> Unit,
    val updateData: () -> Unit = {},
    val chooseQr: () -> Unit = {},
    val consumeError: () -> Unit = {},
    val checkAppUpdate: () -> Unit = {},
    val appUpdateAction: () -> Unit = {},
    val consumeAppUpdate: () -> Unit = {},
    val onRouterEntryRequest: ((() -> Unit) -> Unit)? = null,
    val onRouterHomeEnableRequest: ((() -> Unit) -> Unit)? = null,
    val openRouterSetup: ((String) -> Unit)? = null,
)
