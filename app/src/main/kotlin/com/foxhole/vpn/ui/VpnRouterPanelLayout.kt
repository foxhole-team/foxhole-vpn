package com.foxhole.vpn.ui

import android.content.Context
import android.content.res.Resources
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterWizardError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import com.foxhole.vpn.router.routerControlText as text
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton
import com.foxhole.vpn.ui.motion.SheetIconButton as IconButton

private fun RouterControlState.needsPairingRecovery(error: RouterWizardError?): Boolean =
    stage != RouterControlStage.CONNECTED &&
        (stage == RouterControlStage.PAIRING_REQUIRED || error == RouterWizardError.PIN || error == RouterWizardError.IDENTITY)

@Composable
private fun ControlClientDetails(item: JsonObject?) {
    Text(item?.text("name").orEmpty(), style = MaterialTheme.typography.titleMedium)
    Text(item?.text("endpoint").orEmpty(), style = MaterialTheme.typography.bodyMedium)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlClients(
    state: RouterControlState,
    enabled: Boolean,
    listState: LazyListState,
    onViewClient: (String) -> Unit,
    onClientActions: (String) -> Unit
) {
    val clients = state.snapshot?.clients.orEmpty()
    val stackedStatus = LocalConfiguration.current.screenWidthDp <= 360 || LocalDensity.current.fontScale > 1.3f
    VpnSheetLazyColumn(Modifier.fillMaxWidth(), state = listState, verticalArrangement = Arrangement.spacedBy(0.dp)) {
        item {
            if (!state.controlsAvailable && !state.busy) {
                Text(
                    stringResource(
                        if (state.stage == RouterControlStage.DISABLED) R.string.router_review_control_disabled else R.string.router_review_unavailable
                    )
                )
            }
            if (state.clientCreationNeedsSetup) {
                Text(
                    stringResource(R.string.router_control_client_template),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (clients.isEmpty() && state.stage == RouterControlStage.CONNECTED && state.snapshot != null) {
            item {
                Text(stringResource(R.string.router_review_no_clients), style = MaterialTheme.typography.bodySmall)
            }
        }
        items(clients, key = { "remote:" + it.text("id") }) { client ->
            val id = client.text("id").orEmpty()
            val online = state.remoteClients.singleOrNull { it.id == id }?.online
            VpnRouterTableRow(
                Modifier.animateItem(
                    fadeInSpec = null,
                    fadeOutSpec = null,
                    placementSpec = VpnSheetMotion.defaultSpatialSpec()
                )
                    .fillMaxWidth().heightIn(min = 52.dp).combinedClickable(
                        enabled = enabled,
                        onClick = { onViewClient(id) },
                        onLongClick = { onClientActions(id) }
                    )
            ) {
                Icon(painterResource(R.drawable.lin_profiles), null, Modifier.size(20.dp))
                val status = stringResource(
                    when (online) {
                        true -> R.string.router_review_online
                        false -> R.string.router_review_offline
                        null -> R.string.router_review_status_unknown
                    }
                )
                Column(Modifier.weight(1f)) {
                    Text(client.text("name").orEmpty(), style = MaterialTheme.typography.bodyMedium)
                    if (stackedStatus) {
                        Text(
                            status,
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalVpnColors.current.muted
                        )
                    }
                }
                if (!stackedStatus) {
                    Text(
                        status,
                        Modifier.widthIn(max = 112.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalVpnColors.current.muted,
                        textAlign = TextAlign.End
                    )
                }
                Icon(painterResource(R.drawable.lin_chevron_right), null, Modifier.size(20.dp))
            }
            HorizontalDivider()
        }
    }
}

private fun controlPageHelp(page: ControlPage, remote: Boolean): Int =
    when (page) {
        ControlPage.PROTOCOLS, ControlPage.ENGINE_PLAN, ControlPage.ENGINE_JOB -> R.string.router_engines_help
        ControlPage.UPDATES -> R.string.router_updates_scope
        ControlPage.SETTINGS -> R.string.router_review_settings_help
        ControlPage.CREATE -> R.string.router_control_create_help
        else -> if (remote) R.string.router_control_clients_help else R.string.router_control_vpn_help
    }

private fun controlPageTitle(page: ControlPage, state: RouterControlState): Int =
    when (page) {
        ControlPage.CREATE -> R.string.router_review_create_profile
        ControlPage.PROFILE -> R.string.router_control_client_details
        ControlPage.ACTIONS -> R.string.vpn_profile_actions_title
        ControlPage.LOADING, ControlPage.HUB -> R.string.router_review_management
        ControlPage.ABOUT -> R.string.router_about_title
        ControlPage.HOME_SERVER -> if (state.vpnServer.job == null) R.string.router_server_enable_title else R.string.router_home_server
        ControlPage.PHONE_PROFILES -> R.string.router_transfer_title
        ControlPage.ROUTER_VPN -> R.string.router_home_devices_sheet
        ControlPage.PAIRINGS -> R.string.router_saved_connections
        ControlPage.CLIENTS -> R.string.router_review_vpn_clients
        ControlPage.DEVICE -> R.string.router_review_device_routing
        ControlPage.UPDATES -> R.string.router_package_update_screen
        ControlPage.SETTINGS -> R.string.router_review_settings
        ControlPage.PROTOCOLS, ControlPage.ENGINE_PLAN, ControlPage.ENGINE_JOB -> R.string.router_engines_title
    }

internal class RouterManagementEntry(
    val onPair: () -> Unit,
    val requestAccess: ((() -> Unit) -> Unit),
    val requestHomeEnable: ((() -> Unit) -> Unit),
    val enabled: Boolean,
    val onAddRouter: () -> Unit,
    val profileProbe: com.foxhole.vpn.router.RouterProfileProbeState?,
    val canInstallRouter: Boolean,
    val canInspectRouter: Boolean,
    val onRetryPairing: () -> Unit,
)

internal class RouterPanelEnvironment(
    val stateState: State<RouterControlState>,
    val scope: CoroutineScope,
    val resources: Resources,
    val context: Context,
    val notices: VpnNoticeState,
    val lifecycle: Lifecycle,
    val controlInteractions: RouterControlInteractions,
)

internal class RouterPaneNavigation(
    val landing: ControlPage,
)

internal class RouterPaneProfiles(
    val phoneProfileRequests: List<com.foxhole.vpn.router.RouterPhoneTransferRequest>,
    val exportPhoneProfile: (
        suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> com.foxhole.vpn.router.RouterProfileSelection?
    )?,
    val phonePicker: RouterPhonePickerState,
    val clientsListState: LazyListState,
)

internal class RouterPaneUpdates(
    val updateAvailable: Boolean,
    val enginesListState: LazyListState,
    val serverPublicIpAckState: MutableState<Boolean>,
    val aboutLoadingState: MutableState<Boolean>,
)

internal class RouterPagePresentation(
    val pageActions: RouterPageActions,
    val history: RouterPaneHistory,
    val facts: RouterPageFacts,
    val mobileNetwork: Boolean,
    val localMemory: RouterPanelMemory,
    val selectionMemory: SelectedRouterMemory,
    val activationMemory: RouterDiscoveryVisibility,
    val entry: RouterManagementEntry,
    val panel: RouterPanelEnvironment,
    val navigation: RouterPaneNavigation,
    val profiles: RouterPaneProfiles,
    val updates: RouterPaneUpdates,
)

@Composable
private fun RouterPagePresentation.RouterHeaderProfileTransfer(
    shownPage: ControlPage,
    rootPage: Boolean,
    enabled: Boolean,
) {
    val phoneProfileRequests = profiles.phoneProfileRequests
    val exportPhoneProfile = profiles.exportPhoneProfile
    val state by panel.stateState
    val openPhoneProfiles = history::openPhoneProfiles
    if (shownPage == ControlPage.ROUTER_VPN && exportPhoneProfile != null && phoneProfileRequests.isNotEmpty()) {
        IconButton(
            onClick = openPhoneProfiles,
            enabled = enabled && state.controlsAvailable && !state.engines.running,
            modifier = Modifier.size(48.dp).testTag("router-add-phone-profiles")
        ) {
            Icon(
                painterResource(if (rootPage) R.drawable.lin_profiles else R.drawable.lin_plus),
                stringResource(R.string.router_transfer_add),
                Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun RouterPagePresentation.RouterFooterPairingRecovery(
    shownPage: ControlPage,
    enabled: Boolean,
) {
    val profileProbe = entry.profileProbe
    val onRetryPairing = entry.onRetryPairing
    val state by panel.stateState
    val discoveryPending by activationMemory.pending
    if (!shownPage.isHubPage && !discoveryPending && state.needsPairingRecovery(profileProbe?.error)
    ) {
        Text(
            stringResource(R.string.router_profile_probe_failed),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            colors = vpnNeutralOutlinedButtonColors(),
            onClick = onRetryPairing,
            enabled = enabled && !discoveryPending && !state.busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight)
        ) {
            Text(stringResource(R.string.router_profile_retry_pairing))
        }
    }
}

@Composable
private fun RouterPagePresentation.RouterHeaderSettings(
    rootPage: Boolean,
    enabled: Boolean,
) {
    val state by panel.stateState
    val updateAvailable = updates.updateAvailable
    var page by localMemory.navigation.page
    val discoveryPending by activationMemory.pending
    if (rootPage && !state.managementAccessUnavailable) {
        IconButton(
            onClick = {
                page = ControlPage.SETTINGS
            },
            modifier = Modifier.size(
                48.dp
            ),
            enabled = enabled && !discoveryPending && !state.busy && state.preferences != null
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.lin_settings),
                    stringResource(R.string.router_review_settings),
                    Modifier.size(22.dp)
                )
                if (updateAvailable) {
                    VpnAppUpdateDot(
                        Modifier.align(Alignment.TopEnd),
                        descriptionRes = R.string.router_package_update_required
                    )
                }
            }
        }
    }
}

@Composable
private fun RouterPagePresentation.RouterPageHeaderActions(
    shownPage: ControlPage,
    rootPage: Boolean,
    enabled: Boolean,
) {
    val onAddRouter = entry.onAddRouter
    val state by panel.stateState
    val onMobile = mobileNetwork
    val phonePicker = profiles.phonePicker
    val discoveryPending by activationMemory.pending
    val openPhoneProfiles = history::openPhoneProfiles
    RouterHeaderProfileTransfer(shownPage, rootPage, enabled)
    if (shownPage == ControlPage.PHONE_PROFILES) {
        IconButton(
            onClick = openPhoneProfiles,
            enabled = enabled && !phonePicker.busy && state.controlsAvailable
        ) {
            Icon(
                painterResource(R.drawable.lin_refresh),
                stringResource(R.string.router_transfer_retry),
                Modifier.size(22.dp)
            )
        }
    }

    if (rootPage) {
        VpnRouterAddAction(
            mobile = !state.showAddRouter(onMobile),
            enabled = enabled && state.canAddRouter && !discoveryPending,
            onAdd = onAddRouter,
        )
    }
    if (shownPage.isHubPage && !onMobile) {
        RouterSavedPairingsAction(
            state,
            enabled && state.pairingsAvailable(discoveryPending)
        ) { localMemory.navigation.page.value = ControlPage.PAIRINGS }
    }
    RouterHeaderSettings(rootPage, enabled)
}

@Composable
private fun RouterPagePresentation.RouterPageContent(
    shownPage: ControlPage,
    enabled: Boolean,
    canAct: Boolean,
) {
    when (shownPage) {
        ControlPage.ABOUT -> RouterAboutContent(panel.stateState.value, loading = updates.aboutLoadingState.value)
        ControlPage.HOME_SERVER -> RouterServerActionContent(
            panel.stateState.value,
            updates.serverPublicIpAckState.value,
            onPublicIpAck = { updates.serverPublicIpAckState.value = it },
            onReadStatus = {
                panel.controlInteractions.networkAction { panel.controlInteractions.coordinator.vpnServer.refreshJob() }
            }
        )

        ControlPage.LOADING, ControlPage.HUB -> panel.controlInteractions.RouterOverviewPageContent(
            entry.onPair,
            entry.profileProbe,
            entry.onRetryPairing,
            localMemory.navigation.page,
            pageActions::retryDiscovery,
            pageActions::removeRouter,
            { show, available -> RouterHubListButtons(show, available) },
            facts.discovering,
            facts.discoveryReady,
            pageActions::chooseRouterProfile,
            pageActions::toggleRouterVpn,
            enabled,
        )
        ControlPage.PHONE_PROFILES -> panel.controlInteractions.RouterPhoneProfilesPageContent(
            profiles.phonePicker,
            localMemory.navigation.page,
            history::openPhoneProfiles,
            shownPage,
            enabled
        )
        ControlPage.PAIRINGS -> Column(Modifier.fillMaxWidth().vpnSheetVerticalScroll()) {
            RouterSavedPairingsList(panel.stateState.value, enabled, { id ->
                pageActions.dashboard()
                pageActions.selectRouter(id)
            }, pageActions::removeRouter)
        }
        ControlPage.ROUTER_VPN -> Column(Modifier.fillMaxWidth()) {
            panel.controlInteractions.RouterVpnPageContent(
                localMemory.devices.pending.value,
                localMemory.devices.failed.value,
                pageActions::requestDevices
            ) { id ->
                localMemory.profiles.target.value = RouterActionTarget(id, device = true)
                localMemory.navigation.page.value = ControlPage.DEVICE
            }
        }
        ControlPage.PROTOCOLS -> panel.controlInteractions.RouterProtocolsPageContent(
            localMemory.navigation.page,
            updates.enginesListState,
            localMemory.engines.selection,
            shownPage,
            canAct
        )
        ControlPage.CLIENTS -> ControlClients(
            panel.stateState.value,
            canAct && shownPage == localMemory.navigation.page.value,
            profiles.clientsListState,
            onViewClient = pageActions::openClient,
            onClientActions = pageActions::openClient
        )
        else -> Column(
            Modifier.fillMaxWidth().vpnSheetVerticalScroll(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (shownPage) {
                ControlPage.SETTINGS -> panel.controlInteractions.RouterSettingsPageContent(entry.requestHomeEnable, updates.updateAvailable, panel.scope, localMemory.navigation.page, panel.lifecycle, selectionMemory.countryConfirmation, selectionMemory.serverDialogs, updates.serverPublicIpAckState, pageActions::removeRouter, shownPage, enabled)
                ControlPage.DEVICE -> panel.controlInteractions.RouterDevicePageContent(
                    localMemory.profiles.target,
                    facts.device,
                    canAct
                )
                ControlPage.UPDATES -> panel.controlInteractions.RouterUpdatesPageContent(
                    selectionMemory.checkingPackage,
                    localMemory.navigation.page,
                    activationMemory.pending,
                    shownPage,
                    enabled
                )
                ControlPage.ENGINE_PLAN -> VpnRouterProtocolPlan(panel.stateState.value.engines.plan)
                ControlPage.ENGINE_JOB -> VpnRouterProtocolJob(panel.stateState.value.engines.job)
                ControlPage.CREATE -> RouterCreateClientPageContent(
                    localMemory.navigation.page,
                    localMemory.profiles.clientName,
                    shownPage,
                    canAct
                )
                ControlPage.PROFILE -> panel.controlInteractions.RouterProfilePageContent(panel.resources, panel.notices, localMemory.navigation.page, localMemory.profiles.target, localMemory.profiles.qrPending, localMemory.profiles.qrProfile, facts.item, shownPage, canAct)
                ControlPage.ACTIONS -> ControlClientDetails(facts.item)
                ControlPage.LOADING, ControlPage.HUB, ControlPage.ROUTER_VPN, ControlPage.CLIENTS, ControlPage.PAIRINGS, ControlPage.PROTOCOLS -> Unit
            }
        }
    }
}

@Composable
private fun RouterPagePresentation.RouterPageFooter(
    shownPage: ControlPage,
    enabled: Boolean,
    canAct: Boolean,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RouterFooterPairingRecovery(shownPage, enabled)
        RouterFooterCommands(shownPage, enabled, canAct)
    }
}

@Composable
internal fun RouterPagePresentation.RouterManagementPageFrame() {
    val enabled = entry.enabled
    val canInstallRouter = entry.canInstallRouter
    val canInspectRouter = entry.canInspectRouter
    val state by panel.stateState
    val scope = panel.scope
    val landing = navigation.landing
    val page by localMemory.navigation.page
    val target by localMemory.profiles.target
    val devicesExpanded by localMemory.devices.expanded
    val devicesPending by localMemory.devices.pending
    val canAct = facts.canAct
    val discovering = facts.discovering
    androidx.compose.runtime.LaunchedEffect(state.selectedRouterId, page) {
        if (page == ControlPage.ROUTER_VPN) {
            localMemory.devices.expanded.value = true
            if (localMemory.devices.owner.value != state.selectedRouterId) pageActions.requestDevices()
        }
    }
    AnimatedContent(
        page,
        modifier = Modifier.fillMaxWidth(),
        contentKey = {
            if (it == ControlPage.LOADING) ControlPage.HUB else it
        },
        transitionSpec = {
            VpnSheetMotion.pageTransition(
                animateSize = enabled,
                forward = targetState !in setOf(ControlPage.HUB, ControlPage.LOADING)
            )
        },
        label = "router-control-navigation"
    ) { shownPage ->
        val rootPage = shownPage == landing
        val enabled = enabled && shownPage == page
        val canAct = canAct && shownPage == page
        val title = if (rootPage) {
            R.string.router_review_management
        } else {
            controlPageTitle(shownPage, state)
        }
        VpnRouterSheetContent(
            title,
            R.drawable.lin_router,
            busy = showRouterPageBusy(shownPage, state.busy && !discovering, devicesExpanded && devicesPending),
            naturalHeight = true,
            modifier = if (shownPage == ControlPage.HUB || shownPage == ControlPage.LOADING) {
                Modifier.height((routerWindowHeight() * .62f).coerceAtMost(680.dp))
            } else {
                Modifier
            },
            titleHelpContent = entry.pageHelpContent(shownPage, rootPage),
            titleHelp = pageHelpResource(shownPage, rootPage, target?.remote == true),
            actions = {
                if (shownPage == ControlPage.ROUTER_VPN) {
                    RouterOfflineFilter(state, enabled) {
                        scope.launch { panel.controlInteractions.coordinator.home.setHideOfflineDevices(it) }
                    }
                }
                RouterPageHeaderActions(shownPage, rootPage, enabled)
            },
            titleMaxLines = if (shownPage == ControlPage.UPDATES) 2 else 1,
            actionsBeforeHelp = !rootPage,
            scrollable = false,
            footer = {
                RouterPageFooter(shownPage, enabled, canAct)
            },
        ) {
            RouterPageContent(shownPage, enabled, canAct)
        }
    }
}

private suspend fun RouterControlCoordinator.refreshDisplayedEngineJob() {
    val job = state.value.engines.job
    if (job?.running == true) {
        engines.refreshJob(
            job.jobId
        )
    } else {
        engines.refresh()
    }
}

@Composable
private fun RouterPagePresentation.RouterFooterCommands(shownPage: ControlPage, enabled: Boolean, canAct: Boolean) {
    when (shownPage) {
        ControlPage.ABOUT, ControlPage.PAIRINGS -> Unit
        ControlPage.HOME_SERVER -> panel.controlInteractions.RouterHomeServerFooterContent(
            localMemory.navigation.page,
            updates.serverPublicIpAckState
        )

        ControlPage.LOADING, ControlPage.HUB -> Unit
        ControlPage.PHONE_PROFILES -> RouterPhoneProfilesFooterContent(entry.requestAccess, profiles.phonePicker, panel.resources, panel.notices, localMemory.navigation.page, localMemory.profiles.expanded, history::back, enabled, canAct)
        ControlPage.ROUTER_VPN -> Unit
        ControlPage.CLIENTS -> panel.controlInteractions.RouterClientsFooterContent(
            localMemory.navigation.page,
            localMemory.profiles.clientName,
            facts.clientsReady,
            canAct
        )
        ControlPage.SETTINGS -> Unit
        ControlPage.DEVICE -> Unit
        ControlPage.UPDATES -> panel.controlInteractions.RouterUpdatesFooterContent(
            selectionMemory.checkingPackage,
            activationMemory.pending,
            enabled
        )
        ControlPage.PROTOCOLS -> panel.controlInteractions.RouterProtocolsFooterContent(
            localMemory.navigation.page,
            localMemory.engines.selection,
            canAct
        )
        ControlPage.ENGINE_PLAN -> panel.controlInteractions.RouterEnginePlanFooterContent(
            localMemory.navigation.page,
            localMemory.engines.selection,
            canAct
        )
        ControlPage.ENGINE_JOB -> OutlinedButton(
            colors = vpnNeutralOutlinedButtonColors(),
            onClick = {
                panel.controlInteractions.networkAction {
                    panel.controlInteractions.coordinator.refreshDisplayedEngineJob()
                }
            },
            enabled = canAct,
            modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight)
        ) {
            Text(stringResource(R.string.router_engines_check_status))
        }
        ControlPage.CREATE -> panel.controlInteractions.RouterCreateClientFooterContent(
            localMemory.navigation.page,
            localMemory.profiles.clientName,
            history::back,
            canAct
        )
        ControlPage.ACTIONS, ControlPage.PROFILE -> panel.controlInteractions.RouterClientActionsFooterContent(
            panel.context,
            localMemory.profiles.target,
            localMemory.profiles.removalRevision,
            selectionMemory.removalTarget,
            facts.item,
            canAct
        )
    }
}

private fun RouterManagementEntry.pageHelpContent(shownPage: ControlPage, rootPage: Boolean): (@Composable () -> Unit)? =
    if (shownPage == ControlPage.ROUTER_VPN) {
        {
            RouterVpnCombinedHelp()
        }
    } else if (shownPage == ControlPage.SETTINGS) {
        {
            RouterSettingsCombinedHelp()
        }
    } else if (rootPage) {
        {
            VpnHelpBlocks(
                vpnRouterHelpBlocks(canInstallRouter, canInspectRouter),
                scope = "router-overview"
            )
        }
    } else {
        null
    }

private fun pageHelpResource(shownPage: ControlPage, rootPage: Boolean, remote: Boolean): Int? =
    if (shownPage == ControlPage.ROUTER_VPN) {
        R.string.router_control_vpn_help
    } else if (rootPage) {
        R.string.router_help_setup_pair
    } else if (!(shownPage == ControlPage.PROFILE && remote) && shownPage !in setOf(ControlPage.ROUTER_VPN, ControlPage.CLIENTS, ControlPage.HOME_SERVER, ControlPage.ABOUT)) {
        controlPageHelp(shownPage, remote)
    } else {
        null
    }

private fun showRouterPageBusy(page: ControlPage, working: Boolean, loadingDevices: Boolean): Boolean =
    working && page !in setOf(ControlPage.CLIENTS, ControlPage.PHONE_PROFILES, ControlPage.PROFILE) &&
        !(page == ControlPage.ROUTER_VPN && loadingDevices)

@Composable
internal fun routerWindowHeight(): androidx.compose.ui.unit.Dp {
    val window = androidx.compose.ui.platform.LocalWindowInfo.current
    return with(LocalDensity.current) { window.containerSize.height.toDp() }
}
