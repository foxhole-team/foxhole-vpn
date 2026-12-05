package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.routerControlText as text

@Composable
internal fun RouterDashboardSheet(
    title: Int,
    icon: Int,
    onDismiss: () -> Unit,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    VpnBottomSheet(onDismiss = onDismiss) {
        VpnRouterSheetContent(title, icon, footer = footer, content = content)
    }
}

@Composable
internal fun RouterControlInteractions.RouterProfilePicker(
    dialogs: RouterServerDialogs,
    enabled: Boolean,
    onAdd: (() -> Unit)?
) {
    val snapshot = state.snapshot
    val owner = state.selectedRouterId
    val revision = snapshot?.revision
    var held by remember(owner, revision) { mutableStateOf<String?>(null) }
    val servers = snapshot?.servers.orEmpty()
    val ready = enabled && current && state.controlsAvailable && !state.busy && !state.routerVpnStopPending
    val dismiss = { dialogs.profileChooserOpen = false }
    VpnBottomSheet(onDismiss = dismiss) {
        VpnSheetContent(
            R.string.router_choose_profile_title,
            R.drawable.lin_profiles,
            busy = state.busy,
            actions = {
                if (onAdd != null) {
                    com.foxhole.vpn.ui.motion.SheetIconButton(
                        onClick = onAdd,
                        enabled = ready,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            painterResource(R.drawable.lin_plus),
                            stringResource(R.string.router_transfer_add),
                            Modifier.size(24.dp)
                        )
                    }
                }
            }
        ) {
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).vpnSheetVerticalScroll(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RouterVpnProfileChoiceContent(
                    servers,
                    state.selectedServerId ?: snapshot?.desiredServerId,
                    ready,
                    editable = ready && !state.routerVpnStopAction,
                    onHold = { held = it }
                ) { id ->
                    val latest = coordinator.state.value
                    if (current && latest.canChooseRunningProfile() &&
                        latest.matchesRouter(owner, revision)
                    ) {
                        coordinator.tunnel.selectServer(id)
                    }
                }
            }
        }
    }
    val id = held ?: return
    val name = servers.firstOrNull { it.text("id") == id }?.text("name") ?: return
    HeldProfileActions(id, name, owner, revision, ready) { held = null }
}

@Composable
private fun RouterControlInteractions.HeldProfileActions(
    id: String,
    name: String,
    owner: String?,
    revision: Long?,
    ready: Boolean,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    var removing by remember(id, owner, revision) { mutableStateOf(false) }
    fun ownsSelection() = current && revision != null && coordinator.state.value.matchesRouter(owner, revision)
    RouterDashboardSheet(
        R.string.router_server_profile_actions,
        R.drawable.lin_profiles,
        { dismiss() },
        footer = {
            VpnRouterProfileActionsFooter(
                ready,
                onShare = {
                    networkAction {
                        if (ownsSelection()) {
                            coordinator.profiles.showServer(
                                id
                            ) { com.foxhole.vpn.shareVpnProfile(context, it) }
                        }
                    }
                },
                onRemove = { removing = true }
            )
        }
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        VpnCompactAction(
            stringResource(R.string.router_save_to_phone),
            R.drawable.lin_download,
            ready,
            onClick = { networkAction { if (ownsSelection() && coordinator.profiles.importServer(id)) dismiss() } },
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
    if (removing) {
        RouterConfirmationModal(
            R.string.vpn_remove,
            R.string.vpn_remove,
            enabled = ready,
            busy = state.busy,
            onDismiss = { removing = false },
            onConfirm = {
                networkAction {
                    if (revision != null && ownsSelection()) {
                        coordinator.profiles.removeServer(id, revision)
                        if (current && coordinator.state.value.error == null) {
                            removing = false
                            dismiss()
                        }
                    }
                }
            }
        ) { Text(stringResource(R.string.router_control_remove_body, name)) }
    }
}

private fun com.foxhole.vpn.router.RouterControlState.canChooseRunningProfile() = controlsAvailable && !routerVpnStopAction

private fun com.foxhole.vpn.router.RouterControlState.matchesRouter(id: String?, revision: Long?): Boolean =
    selectedRouterId == id && snapshot?.revision == revision
