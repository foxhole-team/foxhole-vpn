package com.foxhole.vpn.ui

import android.content.Context
import android.content.res.Resources
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterEngineImpact
import com.foxhole.vpn.router.RouterEngineOperation
import com.foxhole.vpn.router.RouterInstallProtocol
import com.foxhole.vpn.router.createRemoteClient
import com.foxhole.vpn.router.routerVpnServerEnabled
import com.foxhole.vpn.shareVpnProfile
import kotlinx.serialization.json.JsonObject
import com.foxhole.vpn.ui.VpnSoftAction as Button
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton

@Composable
private fun ControlCreateFooter(
    enabled: Boolean,
    name: String,
    onCancel: () -> Unit,
    onCreate: () -> Unit,
    showCancel: Boolean = true
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showCancel) {
            OutlinedButton(
                colors = vpnNeutralOutlinedButtonColors(),
                onClick = onCancel,
                modifier = Modifier.weight(1f).heightIn(min = VpnActionMinHeight),
                enabled = enabled
            ) {
                Text(stringResource(R.string.vpn_cancel))
            }
        }
        Button(
            colors = vpnNeutralButtonColors(),
            onClick = onCreate,
            modifier = Modifier.weight(1f).heightIn(min = VpnActionMinHeight),
            enabled = enabled && name.trim().isNotEmpty() && name.none(Char::isISOControl)
        ) {
            ControlActionLabel(R.string.router_control_create, R.drawable.lin_plus)
        }
    }
}

@Composable
private fun ControlActionLabel(
    label: Int,
    icon: Int,
    tint: androidx.compose.ui.graphics.Color = androidx.compose.material3.LocalContentColor.current
) {
    Icon(
        painterResource(icon),
        null,
        Modifier.size(18.dp),
        tint = if (icon == R.drawable.lin_trash) vpnDeleteColor() else tint
    )
    Text(stringResource(label), Modifier.padding(start = 8.dp))
}

@Composable
internal fun RouterControlInteractions.RouterHomeServerFooterContent(
    pageState: MutableState<ControlPage>,
    serverPublicIpAckState: MutableState<Boolean>,
) {
    var page by pageState
    val serverPublicIpAck by serverPublicIpAckState
    RouterServerActionFooter(
        state,
        serverPublicIpAck,
        onConfirm = {
            val expected = state.vpnServer.plan?.planSha256
            networkAction {
                val latest = coordinator.state.value
                val onServerPage = current && page == ControlPage.HOME_SERVER
                if (onServerPage && expected != null && latest.vpnServer.plan?.planSha256 == expected) {
                    coordinator.home.setPublicIpConfirmed(true)
                    if (current && page == ControlPage.HOME_SERVER) {
                        coordinator.vpnServer.setEnabled(
                            true
                        )
                    }
                    if (current && coordinator.state.value.vpnServer.job == null && routerVpnServerEnabled(coordinator.state.value.snapshot) == true) {
                        page = ControlPage.SETTINGS
                    }
                }
            }
        }
    )
}

@Composable
internal fun RouterPhoneProfilesFooterContent(
    requestAccess: ((() -> Unit) -> Unit),
    phonePicker: RouterPhonePickerState,
    resources: Resources,
    notices: VpnNoticeState,
    pageState: MutableState<ControlPage>,
    profilesExpandedState: MutableState<Boolean>,
    back: () -> Unit,
    enabled: Boolean,
    canAct: Boolean,
) {
    var page by pageState
    var profilesExpanded by profilesExpandedState
    RouterPhoneProfilesFooter(
        enabled = enabled && !phonePicker.busy,
        sending = phonePicker.sending,
        canSave = canAct && phonePicker.current && phonePicker.selected.isNotEmpty(),
        onCancel = back,
        onSave = {
            phonePicker.save(requestAccess) { result ->
                if (result.complete) {
                    notices.show(
                        resources.getString(
                            R.string.router_transfer_done,
                            result.confirmedChoiceIds.size
                        )
                    )
                    profilesExpanded = true
                    page = ControlPage.HUB
                } else if (result.confirmedChoiceIds.isNotEmpty()) {
                    notices.show(
                        resources.getString(
                            R.string.router_transfer_partial,
                            result.confirmedChoiceIds.size,
                            result.requested
                        ),
                        error = true
                    )
                }
            }
        }
    )
}

@Composable
internal fun RouterControlInteractions.RouterClientsFooterContent(
    pageState: MutableState<ControlPage>,
    clientNameState: MutableState<String>,
    clientsReady: Boolean,
    canAct: Boolean,
) {
    var page by pageState
    var clientName by clientNameState
    if (clientsReady && state.hasConfirmedDirectIp) {
        Button(
            colors = vpnNeutralButtonColors(),
            onClick = {
                clientName = ""
                page = ControlPage.CREATE
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight),
            enabled = canAct && !state.clientCreationNeedsSetup,
        ) { ControlActionLabel(R.string.router_review_create_profile, R.drawable.lin_plus) }
    }
}

@Composable
internal fun RouterControlInteractions.RouterUpdatesFooterContent(
    checkingPackageState: MutableState<Boolean>,
    discoveryPendingState: MutableState<Boolean>,
    enabled: Boolean,
) {
    var checkingPackage by checkingPackageState
    val discoveryPending by discoveryPendingState
    VpnRouterPackageUpdateFooter(
        state.updates,
        enabled && !discoveryPending && !state.busy && state.preferences?.enabled == true && state.stage != RouterControlStage.PAIRING_REQUIRED,
        onCheck = {
            networkAction {
                if (!checkingPackage) {
                    checkingPackage = true
                    try { coordinator.packageUpdates.check() } finally { checkingPackage = false }
                }
            }
        },
        onApply = {
            state.updates.plan?.let { plan ->
                networkAction {
                    coordinator.packageUpdates.applyPlan(
                        plan.planId,
                        plan.planSha256
                    )
                }
            }
        },
        onRefresh = { networkAction { coordinator.packageUpdates.refresh() } },
        checking = checkingPackage
    )
}

@Composable
internal fun RouterControlInteractions.RouterProtocolsFooterContent(
    pageState: MutableState<ControlPage>,
    engineSelectionState: MutableState<Set<RouterInstallProtocol>>,
    canAct: Boolean,
) {
    var page by pageState
    val engineSelection by engineSelectionState
    if (engineSelection.isNotEmpty() && !state.engines.running) {
        Button(
            colors = vpnNeutralButtonColors(),
            onClick = {
                networkAction {
                    coordinator.engines.plan(RouterEngineOperation.ADD, engineSelection)
                    if (coordinator.state.value.engines.plan != null) page = ControlPage.ENGINE_PLAN
                }
            },
            enabled = canAct,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight),
        ) { Text(stringResource(R.string.vpn_continue)) }
    } else {
        OutlinedButton(
            colors = vpnNeutralOutlinedButtonColors(),
            onClick = {
                networkAction { coordinator.engines.refresh() }
            },
            enabled = canAct,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight)
        ) { Text(stringResource(R.string.router_engines_check_status)) }
    }
}

@Composable
internal fun RouterControlInteractions.RouterEnginePlanFooterContent(
    pageState: MutableState<ControlPage>,
    engineSelectionState: MutableState<Set<RouterInstallProtocol>>,
    canAct: Boolean,
) {
    var page by pageState
    var engineSelection by engineSelectionState
    val plan = state.engines.plan
    val apply: () -> Unit = {
        if (plan != null) {
            networkAction {
                coordinator.engines.applyPlan(plan.planId, plan.planSha256)
                if (coordinator.state.value.engines.job?.planId == plan.planId && coordinator.state.value.engines.failure == null && coordinator.state.value.error == null) {
                    engineSelection = emptySet()
                    page = ControlPage.ENGINE_JOB
                }
            }
        }
    }
    if (plan?.operation == RouterEngineOperation.REMOVE) {
        OutlinedButton(
            onClick = apply,
            enabled = canAct,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight),
            border = BorderStroke(1.dp, vpnDeleteColor()),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = vpnDeleteColor())
        ) {
            ControlActionLabel(R.string.vpn_remove, R.drawable.lin_trash)
        }
    } else {
        Button(
            colors = vpnNeutralButtonColors(),
            onClick = apply,
            enabled = canAct && plan != null,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight)
        ) {
            Text(
                stringResource(
                    if (plan?.operation == RouterEngineOperation.ADD) {
                        R.string.vpn_router_install
                    } else if (plan?.impact == RouterEngineImpact.RECONNECT_REQUIRED) R.string.router_engines_update_reconnect else R.string.router_engines_update
                )
            )
        }
    }
}

@Composable
internal fun RouterControlInteractions.RouterCreateClientFooterContent(
    pageState: MutableState<ControlPage>,
    clientNameState: MutableState<String>,
    back: () -> Unit,
    canAct: Boolean,
) {
    var page by pageState
    val clientName by clientNameState
    ControlCreateFooter(
        canAct && state.hasConfirmedDirectIp,
        clientName,
        onCancel = back,
        onCreate = {
            networkAction {
                coordinator.profiles.createRemoteClient(clientName)
                if (coordinator.state.value.error == null) {
                    page = ControlPage.CLIENTS
                }
            }
        }
    )
}

@Composable
internal fun RouterControlInteractions.RouterClientActionsFooterContent(
    context: Context,
    targetBackingState: MutableState<RouterActionTarget?>,
    removalRevisionState: MutableState<Long?>,
    removalTargetState: MutableState<RouterActionTarget?>,
    item: JsonObject?,
    canAct: Boolean,
) {
    val target by targetBackingState
    var removalRevision by removalRevisionState
    var removalTarget by removalTargetState
    VpnRouterProfileActionsFooter(
        canAct && item != null,
        onShare = {
            target?.let { selected ->
                networkAction {
                    if (selected.remote) {
                        coordinator.profiles.showRemoteClient(
                            selected.id
                        ) { shareVpnProfile(context, it) }
                    } else {
                        coordinator.profiles.showServer(
                            selected.id
                        ) { shareVpnProfile(context, it) }
                    }
                }
            }
        },
        onRemove = {
            removalRevision = state.snapshot?.revision
            removalTarget = target
        }
    )
}
