package com.foxhole.vpn.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterCountryDirectConfirmation
import com.foxhole.vpn.router.removeRemoteClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import com.foxhole.vpn.router.routerControlText as text
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton
import com.foxhole.vpn.ui.motion.SheetIconButton as IconButton

internal data class RouterActionTarget(val id: String, val remote: Boolean = false, val device: Boolean = false)
internal enum class ControlPage { LOADING, HUB, ROUTER_VPN, CLIENTS, DEVICE, ACTIONS, CREATE, PROFILE, SETTINGS, PROTOCOLS, ENGINE_PLAN, ENGINE_JOB, UPDATES, PHONE_PROFILES, HOME_SERVER, ABOUT, PAIRINGS }

internal val ControlPage.isHubPage: Boolean
    get() = this == ControlPage.HUB || this == ControlPage.LOADING

private fun RouterControlState.matchesRevision(owner: String?, expected: Long?): Boolean =
    selectedRouterId == owner && expected != null && snapshot?.revision == expected

@Composable
internal fun VpnRouterControlSheet(
    coordinator: RouterControlCoordinator,
    onPair: () -> Unit,
    onUnpaired: () -> Unit = onPair,
    requestAccess: ((() -> Unit) -> Unit),
    requestHomeEnable: ((() -> Unit) -> Unit),
    enabled: Boolean = true,
    onAddRouter: () -> Unit = onPair,
    profileProbe: com.foxhole.vpn.router.RouterProfileProbeState? = null,
    canInstallRouter: Boolean = false,
    canInspectRouter: Boolean = true,
    onRetryPairing: () -> Unit = onPair,
    phoneProfileRequests: List<com.foxhole.vpn.router.RouterPhoneTransferRequest> = emptyList(),
    exportPhoneProfile: (
        suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> com.foxhole.vpn.router.RouterProfileSelection?
    )? = null,
) {
    val entry = RouterManagementEntry(
        onPair = onPair,
        requestAccess = requestAccess,
        requestHomeEnable = requestHomeEnable,
        enabled = enabled,
        onAddRouter = onAddRouter,
        profileProbe = profileProbe,
        canInstallRouter = canInstallRouter,
        canInspectRouter = canInspectRouter,
        onRetryPairing = onRetryPairing,
    )
    RouterControlContent(coordinator, entry, onUnpaired, phoneProfileRequests, exportPhoneProfile)
}

@Composable
private fun LoadMissingRouterModel(coordinator: RouterControlCoordinator, state: RouterControlState, enabled: Boolean) {
    val id = state.selectedRouterId ?: return
    if (!enabled || state.stage != RouterControlStage.CONNECTED) return
    LaunchedEffect(id, coordinator) {
        if (state.savedRouters.any { it.id == id && it.model == null }) coordinator.loadSavedRouterModel(id)
    }
}

@Composable
private fun RouterControlContent(
    coordinator: RouterControlCoordinator,
    entry: RouterManagementEntry,
    onUnpaired: () -> Unit,
    phoneProfileRequests: List<com.foxhole.vpn.router.RouterPhoneTransferRequest>,
    exportPhoneProfile:
    (suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> com.foxhole.vpn.router.RouterProfileSelection?)?,
) {
    val requestAccess = entry.requestAccess
    val enabled = entry.enabled
    val onAddRouter = entry.onAddRouter
    val routerState = coordinator.state.collectAsStateWithLifecycle()
    val state by routerState
    val availableUpdateIds by coordinator.availableRouterUpdateIds.collectAsStateWithLifecycle()
    val updateAvailable = state.selectedRouterId?.let(availableUpdateIds::contains) == true
    val onMobile = rememberRouterMobileNetwork()
    val selectionMemory = remember(coordinator, state.selectedRouterId) { SelectedRouterMemory() }
    val networkGenerationState = rememberRouterNetworkGeneration()
    val networkGeneration by networkGenerationState
    LaunchedEffect(coordinator, networkGeneration) { coordinator.checkHomeVpnTransport() }
    val scope = rememberCoroutineScope()
    LoadMissingRouterModel(coordinator, state, enabled)
    val phonePicker = remember(coordinator, scope) { RouterPhonePickerState(coordinator, scope) }
    DisposableEffect(phonePicker) { onDispose { phonePicker.cancel() } }
    val resources = LocalResources.current
    val context = LocalContext.current
    RecordRouterUpdateNotice(routerState, context)
    val notices = requireNotNull(LocalVpnNotices.current)
    val visibility = rememberUpdatedState(enabled)
    var settledLanding by selectionMemory.landing
    val landing = if (state.preferences != null || state.savedRouters.isNotEmpty()) {
        ControlPage.HUB
    } else {
        settledLanding ?: ControlPage.LOADING
    }
    val localMemory = remember(coordinator) {
        RouterPanelMemory(if (state.preferences != null) ControlPage.HUB else ControlPage.LOADING)
    }
    var page by localMemory.navigation.page
    val clientsListState = rememberLazyListState()
    val enginesListState = rememberLazyListState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activationMemory = remember(coordinator, enabled) { RouterDiscoveryVisibility(enabled) }
    var discoveryPending by activationMemory.pending

    val serverPublicIpAckState = remember { mutableStateOf(false) }

    val aboutLoadingState = rememberRouterAboutLoading(coordinator, routerState, localMemory.navigation.page, enabled)
    PollRouterServerJob(coordinator, routerState, visibility)
    LeaveUnavailableClientPage(routerState, localMemory.navigation.page, localMemory.profiles.target)
    val controlInteractions = routerControlInteractions(coordinator, routerState, visibility, scope, requestAccess)
    val pageActions = RouterPageActions(controlInteractions, localMemory, selectionMemory, scope)
    controlInteractions.ObserveRouterSelection(
        enabled, requestAccess, onUnpaired, localMemory, selectionMemory, activationMemory,
        networkGenerationState, scope, lifecycle, clientsListState, enginesListState, resources, notices, pageActions::dashboard,
    )
    controlInteractions.ObserveRouterJobs(enabled, localMemory, lifecycle, resources, notices)
    val phoneProfilesParentState = remember { mutableStateOf(ControlPage.ROUTER_VPN) }
    val history = RouterPaneHistory(
        controlInteractions,
        localMemory,
        phonePicker,
        requestAccess,
        phoneProfileRequests,
        exportPhoneProfile,
        landing,
        phoneProfilesParentState,
    )
    LaunchedEffect(page, phoneProfileRequests, phonePicker.sending) {
        if (page == ControlPage.PHONE_PROFILES && !phonePicker.sending && phonePicker.lastRequests != phoneProfileRequests) {
            history.openPhoneProfiles()
        }
    }
    controlInteractions.ClearStalePhonePicker(phonePicker, localMemory.navigation.page)
    BackHandler(enabled && page != landing) { history.back() }
    val facts = controlInteractions.rememberRouterPageFacts(enabled, localMemory, activationMemory)
    controlInteractions.VerifyRouterActionTarget(requestAccess, enabled, localMemory)
    val compactAccessShown = ShowCompactRouterAccess(
        page,
        discoveryPending,
        routerState,
        enabled,
        onMobile,
        onAddRouter,
        pageActions,
        openPairings = { page = ControlPage.PAIRINGS },
    )
    if (compactAccessShown) {
        controlInteractions.RouterUnpairConfirmation(
            enabled,
            scope,
            selectionMemory.unpairId,
            localMemory.profiles.deletePackage,
            pageActions::dashboard
        )
        return
    }
    RouterPagePresentation(
        pageActions = pageActions, history = history, facts = facts, mobileNetwork = onMobile,
        localMemory = localMemory, selectionMemory = selectionMemory, activationMemory = activationMemory,
        entry = entry,
        panel = RouterPanelEnvironment(
            stateState = routerState,
            scope = scope,
            resources = resources,
            context = context,
            notices = notices,
            lifecycle = lifecycle,
            controlInteractions = controlInteractions,
        ),
        navigation = RouterPaneNavigation(
            landing = landing,
        ),
        profiles = RouterPaneProfiles(
            phoneProfileRequests = phoneProfileRequests,
            exportPhoneProfile = exportPhoneProfile,
            phonePicker = phonePicker,
            clientsListState = clientsListState,
        ),
        updates = RouterPaneUpdates(
            updateAvailable = updateAvailable,
            enginesListState = enginesListState,
            serverPublicIpAckState = serverPublicIpAckState,
            aboutLoadingState = aboutLoadingState,
        ),
    ).RouterManagementContent()
}

@Composable
private fun RouterPagePresentation.RouterManagementContent() {
    RouterManagementPageFrame()
    val controlInteractions = panel.controlInteractions
    val enabled = entry.enabled
    controlInteractions.RouterCountryConfirmation(enabled, selectionMemory.countryConfirmation)
    RouterServerChoiceDialogs(
        enabled,
        localMemory.navigation.page,
        selectionMemory.serverDialogs,
        controlInteractions,
        onAdd = if (profiles.exportPhoneProfile == null) {
            null
        } else {
            (
                {
                    selectionMemory.serverDialogs.profileChooserOpen = false
                    history.openPhoneProfiles()
                }
                )
        }
    )
    controlInteractions.RouterUnpairConfirmation(
        enabled,
        panel.scope,
        selectionMemory.unpairId,
        localMemory.profiles.deletePackage,
        pageActions::dashboard
    )
    controlInteractions.RouterRemovalConfirmation(
        localMemory.navigation.page,
        localMemory.profiles.removalRevision,
        selectionMemory.removalTarget,
        localMemory.profiles.qrProfile,
        facts.canAct
    )
}

@Composable
internal fun VpnRouterAddAction(mobile: Boolean, enabled: Boolean, onAdd: () -> Unit) {
    if (mobile) return
    IconButton(onClick = onAdd, modifier = Modifier.size(48.dp), enabled = enabled) {
        Icon(
            painterResource(R.drawable.lin_plus),
            stringResource(R.string.router_review_add_router),
            Modifier.size(22.dp)
        )
    }
}

@Composable
internal fun RouterLoading(label: Int, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RouterPixelLoader(Modifier.size(28.dp))
            VpnPendingLabel(stringResource(label))
        }
    }
}

@Composable
internal fun VpnRouterHub(
    state: RouterControlState,
    enabled: Boolean,
    discovering: Boolean,
    onProfileChoose: () -> Unit,
    onConnect: () -> Unit,
    scene: @Composable (Modifier) -> Unit = { modifier ->
        VpnRouterIllustration(modifier, searching = discovering, connected = state.controlsAvailable)
    },
    management: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RouterArtworkFrame(Modifier.weight(1f).padding(top = 8.dp), scene = scene)
        VpnRouterConnectingContent(
            discovering || state.stage == RouterControlStage.CONNECTING,
            Modifier.fillMaxWidth()
        ) {
            if (state.showManagementUnavailable() && !discovering) {
                RouterManagementUnavailableContent(state)
            } else {
                VpnRouterHubStatusAndActions(
                    { RouterProfileButton(state, enabled && !discovering, onProfileChoose) }
                )
                val active = state.routerVpnStopAction
                val actionEnabled = hubActionsEnabled(enabled, discovering, state)
                management()
                RouterPrimaryActionButton(
                    stringResource(if (active) R.string.router_disconnect else R.string.router_connect),
                    onConnect,
                    modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight),
                    enabled = actionEnabled,
                    icon = R.drawable.lin_power,
                    outlineTint = if (active) MaterialTheme.colorScheme.error else routerActionConnectColor()
                )
            }
        }
    }
}

private fun hubActionsEnabled(enabled: Boolean, discovering: Boolean, state: RouterControlState): Boolean =
    enabled && !discovering && !state.busy && !state.routerVpnStopPending && (state.controlsAvailable || state.canStopVpn)

@Composable
internal fun VpnRouterHubStatusAndActions(
    actions: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        actions()
    }
}

@Composable
internal fun VpnRouterHubManagementButtons(
    showClients: Boolean,
    enabled: Boolean,
    onVpn: () -> Unit,
    onClients: () -> Unit,
    loading: ControlPage? = null,
) {
    if (showClients) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ControlManagementButton(
                R.string.router_home_devices_sheet,
                R.drawable.lin_router,
                loading == ControlPage.ROUTER_VPN,
                enabled && loading == null,
                Modifier.weight(1f),
                onVpn
            )
            ControlManagementButton(
                R.string.router_review_vpn_clients,
                R.drawable.router_device_phone,
                loading == ControlPage.CLIENTS,
                enabled && loading == null,
                Modifier.weight(1f),
                onClients
            )
        }
    } else {
        ControlManagementButton(
            R.string.router_home_devices_sheet,
            R.drawable.lin_router,
            loading == ControlPage.ROUTER_VPN,
            enabled && loading == null,
            Modifier.fillMaxWidth(),
            onVpn
        )
    }
}

@Composable
private fun RouterManagementUnavailableContent(state: RouterControlState) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painterResource(R.drawable.lin_info),
            null,
            Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            stringResource(
                if (state.managementAccessBlockedByVpn) {
                    R.string.router_management_unavailable_vpn
                } else if (state.managementAccessMobile) {
                    R.string.router_management_unavailable_mobile
                } else {
                    R.string.router_management_unavailable_home_network
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ControlManagementButton(
    title: Int,
    icon: Int,
    loading: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    OutlinedButton(
        colors = vpnNeutralOutlinedButtonColors(),
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        if (loading) {
            RouterPixelLoader(Modifier.size(20.dp))
        } else {
            Icon(painterResource(icon), null, Modifier.size(20.dp))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            routerListButtonLabel(title, loading),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}

private fun RouterControlState.showManagementUnavailable(): Boolean =
    managementAccessUnavailable && (preferences != null || managementAccessMobile)

internal class RouterServerDialogs {
    var profileChooserOpen by mutableStateOf(false)
    var serverDisableConfirmation by mutableStateOf(false)
    var serverRemoveComponent by mutableStateOf(false)
}

internal class RouterControlInteractions(
    val coordinator: RouterControlCoordinator,
    routerState: State<RouterControlState>,
    visibility: State<Boolean>,
    val networkAction: (suspend () -> Unit) -> Unit,
) {
    val state by routerState
    val current by visibility
}

private suspend fun RouterControlInteractions.disableServer(
    serverDialogs: RouterServerDialogs,
    removeComponent: Boolean,
    expectedPlanSha: String?,
    expectedPairingId: String?,
    expectedRevision: Long?,
    onShowServer: () -> Unit,
) {
    val latest = coordinator.state.value
    val canDisable = current && latest.matchesRevision(expectedPairingId, expectedRevision)
    val matchesPlan = !removeComponent || expectedPlanSha != null && latest.vpnServer.plan?.planSha256 == expectedPlanSha
    if (canDisable && matchesPlan
    ) {
        coordinator.vpnServer.setEnabled(false, removeComponent)
        if (current && coordinator.state.value.error == null) {
            serverDialogs.serverDisableConfirmation = false
            if (coordinator.state.value.vpnServer.job != null) onShowServer()
        }
    }
}

@Composable
private fun RouterControlInteractions.RouterDisableServer(
    serverDialogs: RouterServerDialogs,
    enabled: Boolean,
    onShowServer: () -> Unit,
) {
    val plan = state.vpnServer.plan
    RouterConfirmationModal(
        R.string.router_server_disable_title,
        R.string.router_server_disable,
        enabled = enabled && state.controlsAvailable && state.snapshot != null &&
            (!serverDialogs.serverRemoveComponent || plan?.ownerPairingId == state.selectedRouterId && plan?.removalAvailable == true),
        busy = state.busy,
        icon = R.drawable.lin_power,
        onDismiss = { if (!state.busy) serverDialogs.serverDisableConfirmation = false },
        onConfirm = {
            val removeComponent = serverDialogs.serverRemoveComponent
            val expectedPlanSha = plan?.planSha256
            val expectedPairingId = state.selectedRouterId
            val expectedRevision = state.snapshot?.revision
            networkAction {
                disableServer(
                    serverDialogs,
                    removeComponent,
                    expectedPlanSha,
                    expectedPairingId,
                    expectedRevision,
                    onShowServer
                )
            }
        }
    ) {
        Text(stringResource(R.string.router_server_disable_body), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                serverDialogs.serverRemoveComponent,
                onCheckedChange = { checked ->
                    if (!checked || plan?.removalAvailable == true) serverDialogs.serverRemoveComponent = checked
                },
                enabled = !state.busy && plan?.removalAvailable == true
            )
            Text(
                stringResource(R.string.router_server_remove_component),
                style = MaterialTheme.typography.bodyMedium
            )
        }
        if (plan?.available == true && !plan.removalAvailable) {
            Text(
                stringResource(R.string.router_server_shared_component),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun RouterControlInteractions.RouterCountryConfirmation(
    enabled: Boolean,
    countryConfirmationBinding: MutableState<RouterCountryDirectConfirmation?>,
) {
    var countryConfirmation by countryConfirmationBinding
    countryConfirmation?.let { pending ->
        RouterConfirmationModal(
            if (pending.turnOn) R.string.router_local_traffic_enable_title else R.string.router_local_traffic_disable_title,
            R.string.router_local_traffic_confirm,
            titleMaxLines = Int.MAX_VALUE,
            enabled = enabled && state.controlsAvailable,
            busy = state.busy,
            destructive = false,
            icon = R.drawable.router_review_globe,
            onDismiss = {
                if (!state.busy) {
                    coordinator.routing.cancelCountryDirectChange(pending)
                    countryConfirmation = null
                }
            },
            onConfirm = {
                networkAction {
                    coordinator.routing.confirmCountryDirectChange(pending)
                    if (current) countryConfirmation = null
                }
            }
        ) { }
    }
}

@Composable
private fun RouterServerChoiceDialogs(
    enabled: Boolean,
    pageBinding: MutableState<ControlPage>,
    serverDialogs: RouterServerDialogs,
    controlInteractions: RouterControlInteractions,
    onAdd: (() -> Unit)?,
) {
    var page by pageBinding
    if (serverDialogs.profileChooserOpen || serverDialogs.serverDisableConfirmation) {
        if (serverDialogs.profileChooserOpen) controlInteractions.RouterProfilePicker(serverDialogs, enabled, onAdd)
        if (serverDialogs.serverDisableConfirmation) {
            controlInteractions.RouterDisableServer(serverDialogs, enabled) { page = ControlPage.HOME_SERVER }
        }
    }
}

@Composable
private fun RouterControlInteractions.RouterUnpairConfirmation(
    enabled: Boolean,
    scope: CoroutineScope,
    unpairIdBinding: MutableState<String?>,
    deletePackageBinding: MutableState<Boolean>,
    dashboard: () -> Unit,
) {
    var unpairId by unpairIdBinding
    var deletePackage by deletePackageBinding
    unpairId?.let { id ->
        val router = state.savedRouters.singleOrNull { it.id == id }
        RouterConfirmationModal(
            R.string.router_pairing_remove,
            R.string.router_pairing_remove,
            enabled = enabled && !state.busy && router != null &&
                state.canRemovePairing(id, deletePackage),
            busy = state.busy,
            onDismiss = { if (!state.busy) unpairId = null },
            onConfirm = {
                unpairSelectedRouter(id, scope, deletePackageBinding) {
                    unpairId = null
                    dashboard()
                }
            }
        ) {
            router?.let {
                Text(
                    it.label ?: stringResource(R.string.router_table_default_name, it.number),
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(stringResource(R.string.router_review_unpair_description))
            if (id == state.selectedRouterId) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        deletePackage,
                        onCheckedChange = { checked ->
                            if (!checked || state.packageRemovalAvailable) deletePackage = checked
                        },
                        enabled = !state.busy && (deletePackage || state.packageRemovalAvailable)
                    )
                    Text(
                        stringResource(R.string.router_review_delete_package),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun RouterControlInteractions.RouterRemovalConfirmation(
    pageBinding: MutableState<ControlPage>,
    removalRevisionBinding: MutableState<Long?>,
    removalTargetBinding: MutableState<RouterActionTarget?>,
    qrProfileBinding: MutableState<String?>,
    canAct: Boolean,
) {
    var page by pageBinding
    val removalRevision by removalRevisionBinding
    var removalTarget by removalTargetBinding
    var qrProfile by qrProfileBinding
    removalTarget?.let { selected ->
        val record = (if (selected.remote) state.snapshot?.clients else state.snapshot?.servers)
            ?.singleOrNull { it.text("id") == selected.id }
        val expectedPairingId = state.selectedRouterId
        RouterConfirmationModal(
            R.string.router_control_client_remove_title,
            R.string.vpn_remove,
            enabled = canAct && record != null && removalRevision == state.snapshot?.revision,
            busy = state.busy,
            onDismiss = { if (!state.busy) removalTarget = null },
            onConfirm = {
                removeSelectedRouterProfile(selected, expectedPairingId, removalRevision) {
                    removalTarget = null
                    qrProfile = null
                    page = if (selected.remote) ControlPage.CLIENTS else ControlPage.ROUTER_VPN
                }
            }
        ) {
            Text(
                stringResource(
                    if (!selected.remote) {
                        R.string.router_control_remove_body
                    } else if (record?.get("provisioned") == JsonPrimitive(true)) {
                        R.string.router_control_client_remove_body
                    } else {
                        R.string.router_control_client_remove_record_body
                    },
                    record?.text("name").orEmpty()
                )
            )
        }
    }
}

private fun RouterControlInteractions.unpairSelectedRouter(
    id: String,
    scope: CoroutineScope,
    deletePackage: State<Boolean>,
    onRemoved: () -> Unit,
) {
    val latest = coordinator.state.value
    if (current && !latest.busy && latest.savedRouters.any { it.id == id }) {
        val removePackage = deletePackage.value
        val action: suspend () -> Unit = {
            coordinator.unpair(id, deletePackage = removePackage)
            if (current && coordinator.state.value.savedRouters.none { it.id == id }) onRemoved()
        }
        if (removePackage) networkAction(action) else scope.launch { action() }
    }
}

private fun RouterControlInteractions.removeSelectedRouterProfile(
    selected: RouterActionTarget,
    expectedPairingId: String?,
    expectedRevision: Long?,
    onRemoved: () -> Unit,
) {
    networkAction {
        val latest = coordinator.state.value
        if (current && expectedRevision != null && latest.matchesRevision(expectedPairingId, expectedRevision)) {
            if (selected.remote) {
                coordinator.profiles.removeRemoteClient(selected.id, expectedRevision)
            } else {
                coordinator.profiles.removeServer(selected.id, expectedRevision)
            }
            if (current && coordinator.state.value.error == null) onRemoved()
        }
    }
}

private fun RouterControlState.canRemovePairing(id: String, removePackage: Boolean): Boolean =
    !removePackage || id == selectedRouterId && packageRemovalAvailable

@Composable
private fun ShowCompactRouterAccess(
    page: ControlPage,
    discoveryPending: Boolean,
    routerState: State<RouterControlState>,
    enabled: Boolean,
    onMobile: Boolean,
    onAddRouter: () -> Unit,
    pageActions: RouterPageActions,
    openPairings: () -> Unit
): Boolean {
    val state by routerState
    if (!discoveryPending && page in setOf(ControlPage.LOADING, ControlPage.HUB)) {
        val message = state.compactAccessMessage()
        if (message != null) {
            val local = state.entryAccess == com.foxhole.vpn.router.RouterManagementAccess.LOCAL
            RouterCompactNotice(
                paired = true,
                message = message,
                onRetry = if (local && enabled && !state.busy) pageActions::retryDiscovery else null
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (state.showAddRouter(onMobile)) {
                        VpnRouterAddAction(mobile = false, enabled = enabled && state.canAddRouter, onAdd = onAddRouter)
                    }
                    RouterSavedPairingsAction(state, enabled && !state.busy, openPairings)
                }
            }
            return true
        }
    }
    return false
}
