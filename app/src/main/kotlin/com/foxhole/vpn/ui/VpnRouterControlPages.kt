package com.foxhole.vpn.ui

import android.content.res.Resources
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlPreferences
import com.foxhole.vpn.router.RouterControlSnapshot
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterCountryDirectConfirmation
import com.foxhole.vpn.router.RouterEngineOperation
import com.foxhole.vpn.router.RouterInstallProtocol
import com.foxhole.vpn.router.RouterLanDevice
import com.foxhole.vpn.router.RouterLanDeviceKind
import com.foxhole.vpn.router.RouterUpdateAvailability
import com.foxhole.vpn.router.RouterWizardError
import com.foxhole.vpn.router.routerDisplayCountryCode
import com.foxhole.vpn.router.routerLanDeviceKind
import com.foxhole.vpn.router.routerVpnServerEnabled
import com.foxhole.vpn.router.visibleRouterLanDevices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import com.foxhole.vpn.router.routerControlText as text

@Composable
private fun ControlHubFooter(state: RouterControlState, enabled: Boolean, onPair: () -> Unit, onRefresh: () -> Unit) {
    if (state.stage == RouterControlStage.PAIRING_REQUIRED) return
    if (state.stage == RouterControlStage.UNPAIRED && state.entryAccess?.canDiscover == true) {
        OutlinedButton(
            colors = vpnNeutralOutlinedButtonColors(),
            onClick = onPair,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = enabled && !state.busy
        ) {
            Text(stringResource(R.string.vpn_router_pair))
        }
    } else if (state.stage != RouterControlStage.CONNECTED) {
        OutlinedButton(
            colors = vpnNeutralOutlinedButtonColors(),
            onClick = onRefresh,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            enabled = enabled && !state.busy
        ) {
            Text(stringResource(R.string.vpn_refresh))
        }
    }
}

private val RouterManagementRowInset = 12.dp

private val RouterManagementActionWidth = 48.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ControlRouterVpn(
    state: RouterControlState,
    profilesExpanded: Boolean,
    devicesExpanded: Boolean,
    onDevicesExpanded: (Boolean) -> Unit,
    devicesPending: Boolean,
    devicesFailed: Boolean,
    onRetryDevices: () -> Unit,
    onDevice: (String) -> Unit,
    onDeviceRoute: (String, Boolean) -> Unit,
    onProfilesExpanded: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onActions: (String) -> Unit
) {
    val snapshot = state.snapshot
    val devices = visibleRouterLanDevices(state.lanDevices, state.preferences?.hideOfflineDevices != false)
    val devicesReady = !devicesPending && !devicesFailed && !state.lanDevicesLoading && state.lanDevicesLoaded
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val deviceRouteWidth = minOf(152.dp, screenWidth * 0.38f)
    val protocolWidth = minOf(100.dp, screenWidth * 0.28f)
    Column(Modifier.fillMaxWidth().vpnSheetVerticalScroll(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val shape = MaterialTheme.shapes.medium
        val section = Modifier.fillMaxWidth().clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
        RouterProfileSection(
            section,
            state,
            profilesExpanded,
            onProfilesExpanded,
            snapshot,
            onActions,
            onSelect,
            protocolWidth
        )
        RouterLanDeviceSection(section, devicesExpanded, onDevicesExpanded, devicesPending, state, devicesReady, onRetryDevices, devices, onDevice, deviceRouteWidth, onDeviceRoute)
    }
}

@Composable
private fun RouterProfileSection(
    section: Modifier,
    state: RouterControlState,
    profilesExpanded: Boolean,
    onProfilesExpanded: (Boolean) -> Unit,
    snapshot: RouterControlSnapshot?,
    onActions: (String) -> Unit,
    onSelect: (String) -> Unit,
    protocolWidth: Dp,
) {
    Column(section) {
        if (!state.controlsAvailable && !state.busy) {
            Text(
                stringResource(
                    if (state.stage == RouterControlStage.DISABLED) R.string.router_review_control_disabled else R.string.router_review_unavailable
                ),
                Modifier.padding(horizontal = RouterManagementRowInset)
            )
        }
        ControlExpandableSection(
            R.string.router_review_profiles,
            R.drawable.lin_profiles,
            R.string.router_control_vpn_help,
            profilesExpanded,
            R.string.router_review_expand_profiles,
            R.string.router_review_collapse_profiles,
            onAdd = null,
            addEnabled = false
        ) {
            onProfilesExpanded(!profilesExpanded)
        }
        androidx.compose.runtime.key("router-profiles-content") {
            androidx.compose.animation.AnimatedVisibility(
                profilesExpanded,
                enter = androidx.compose.animation.expandVertically(VpnSheetMotion.defaultSpatialSpec()) +
                    androidx.compose.animation.fadeIn(VpnSheetMotion.fastEffectsSpec()),
                exit = androidx.compose.animation.shrinkVertically(VpnSheetMotion.defaultSpatialSpec()) +
                    androidx.compose.animation.fadeOut(VpnSheetMotion.fastEffectsSpec())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (snapshot?.servers.isNullOrEmpty()) {
                        Text(
                            stringResource(R.string.router_review_no_profiles),
                            Modifier.padding(horizontal = RouterManagementRowInset, vertical = 8.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    snapshot?.servers.orEmpty().forEach { server ->
                        val id = server.text("id").orEmpty()
                        androidx.compose.runtime.key(id) {
                            VpnRouterTableRow(
                                Modifier
                                    .fillMaxWidth().heightIn(min = 52.dp).combinedClickable(
                                        enabled = state.controlsAvailable && profilesExpanded,
                                        onClick = { onSelect(id) },
                                        onLongClick = { onActions(id) }
                                    )
                                    .padding(horizontal = RouterManagementRowInset)
                            ) {
                                Icon(painterResource(R.drawable.lin_profiles), null, Modifier.size(20.dp))
                                Text(
                                    server.text("name").orEmpty(),
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                                    ),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Box(Modifier.width(protocolWidth), contentAlignment = Alignment.CenterEnd) {
                                    VpnProtocolBadge(server.text("protocol").orEmpty())
                                }
                                Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterEnd) {
                                    RadioButton(
                                        state.selectedServerId == id,
                                        onClick = null,
                                        enabled = state.controlsAvailable && profilesExpanded
                                    )
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouterLanDeviceRow(
    state: RouterControlState,
    devicesExpanded: Boolean,
    onDevice: (String) -> Unit,
    device: RouterLanDevice,
    deviceRouteWidth: Dp,
    onDeviceRoute: (String, Boolean) -> Unit,
) {
    VpnRouterTableRow(
        Modifier
            .fillMaxWidth().heightIn(min = 52.dp).combinedClickable(
                enabled = state.controlsAvailable && devicesExpanded,
                onClick = { onDevice(device.id) },
                onLongClick = { onDevice(device.id) }
            )
            .padding(horizontal = RouterManagementRowInset)
    ) {
        Icon(
            painterResource(
                routerDeviceIcon(routerLanDeviceKind(device.name))
            ),
            null,
            Modifier.size(20.dp)
        )
        Column(Modifier.weight(1f)) {
            Text(
                device.name.takeIf { it.isNotBlank() } ?: device.address,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                ),
                maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
        }
        Box(Modifier.widthIn(max = deviceRouteWidth)) {
            VpnRouterDeviceRouteDropdown(
                device.route,
                state.controlsAvailable && devicesExpanded
            ) { vpn ->
                onDeviceRoute(device.id, vpn)
            }
        }
    }
}

@Composable
private fun RouterLanDeviceSection(
    section: Modifier,
    devicesExpanded: Boolean,
    onDevicesExpanded: (Boolean) -> Unit,
    devicesPending: Boolean,
    state: RouterControlState,
    devicesReady: Boolean,
    onRetryDevices: () -> Unit,
    devices: List<RouterLanDevice>,
    onDevice: (String) -> Unit,
    deviceRouteWidth: Dp,
    onDeviceRoute: (String, Boolean) -> Unit,
) {
    Column(section) {
        ControlExpandableSection(
            R.string.router_control_lan_clients,
            R.drawable.lin_router,
            R.string.router_control_lan_help,
            devicesExpanded,
            R.string.router_review_expand_devices,
            R.string.router_review_collapse_devices
        ) {
            onDevicesExpanded(!devicesExpanded)
        }
        androidx.compose.runtime.key("router-devices-content") {
            androidx.compose.animation.AnimatedVisibility(
                devicesExpanded,
                enter = androidx.compose.animation.expandVertically(VpnSheetMotion.defaultSpatialSpec()) +
                    androidx.compose.animation.fadeIn(VpnSheetMotion.fastEffectsSpec()),
                exit = androidx.compose.animation.shrinkVertically(VpnSheetMotion.defaultSpatialSpec()) +
                    androidx.compose.animation.fadeOut(VpnSheetMotion.fastEffectsSpec())
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (devicesPending || state.lanDevicesLoading) {
                        RouterLoading(R.string.router_loader_data)
                    } else if (!devicesReady) {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                stringResource(R.string.router_review_unavailable),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall
                            )
                            OutlinedButton(
                                colors = vpnNeutralOutlinedButtonColors(),
                                onClick = onRetryDevices,
                                enabled = !state.busy && !state.updates.running && !state.engines.running
                            ) {
                                Text(stringResource(R.string.vpn_refresh))
                            }
                        }
                    } else if (devices.isEmpty()) {
                        Text(
                            stringResource(
                                if (state.preferences?.hideOfflineDevices != false) {
                                    R.string.router_review_no_online_devices
                                } else {
                                    R.string.router_review_no_devices
                                }
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (devicesReady) {
                        devices.forEach { device ->
                            androidx.compose.runtime.key(device.id) {
                                RouterLanDeviceRow(
                                    state,
                                    devicesExpanded,
                                    onDevice,
                                    device,
                                    deviceRouteWidth,
                                    onDeviceRoute
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlRouterSettings(
    state: RouterControlState,
    supportsHome: Boolean,
    updateAvailable: Boolean,
    onUpdates: () -> Unit,
    onCountry: (String, Boolean) -> Unit,
    onCountryDirect: (Boolean) -> Unit,
    onCountryAuto: () -> Unit,
    onGamesDirect: (String, Long, Boolean) -> Unit,
    onHome: (Boolean) -> Unit,
    onVpnServer: (Boolean) -> Unit,
    onAbout: () -> Unit,
    onUnpair: () -> Unit,
    onHomeVpnManagement: (Boolean) -> Unit,
    onHideOffline: (Boolean) -> Unit
) {
    val preferences = state.preferences
    var countryEnableRequested by remember(state.selectedRouterId) { mutableStateOf(false) }
    LaunchedEffect(state.controlsAvailable) {
        if (!state.controlsAvailable) countryEnableRequested = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        ControlSwitch(
            R.string.router_home_server,
            routerVpnServerEnabled(state.snapshot) == true,
            state.controlsAvailable && routerVpnServerEnabled(state.snapshot) != null,
            onVpnServer
        )
        androidx.compose.animation.AnimatedVisibility(
            routerVpnServerEnabled(state.snapshot) == true,
            enter = androidx.compose.animation.expandVertically(VpnSheetMotion.defaultSpatialSpec()) + androidx.compose.animation.fadeIn(VpnSheetMotion.fastEffectsSpec()),
            exit = androidx.compose.animation.shrinkVertically(VpnSheetMotion.defaultSpatialSpec()) + androidx.compose.animation.fadeOut(VpnSheetMotion.fastEffectsSpec())
        ) {
            RouterHomeAccessOptions(preferences, state, onHomeVpnManagement, supportsHome, onHome)
        }
        val automatic = preferences?.countryAuto != false
        val directControl = com.foxhole.vpn.router.routerCountryDirectControl(
            preferences,
            state.routerCountryCode,
            state.snapshot
        )
        // Cached country is display-only while automatic discovery is pending.
        val displayCountry = directControl.displayedCountry(preferences, state)
        VpnSettingsItemRow(
            R.string.router_review_local_traffic,
            R.drawable.router_review_globe,
            iconColor = LocalVpnColors.current.muted.copy(alpha = if (state.controlsAvailable) 1f else .38f)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                VpnRouterCountryFlag(
                    displayCountry,
                    state.controlsAvailable,
                    onSelect = { code ->
                        val enable = countryEnableRequested || directControl.checked
                        countryEnableRequested = false
                        onCountry(code, enable)
                    },
                    autoSelected = automatic,
                    onAuto = if (countryEnableRequested) null else onCountryAuto,
                    selectionRequested = countryEnableRequested,
                    onSelectionDismiss = { countryEnableRequested = false }
                )
                RouterSettingsSwitch(
                    directControl.checked,
                    onCheckedChange = { checked ->
                        if (checked && directControl.enableCode == null) {
                            countryEnableRequested = true
                        } else {
                            onCountryDirect(checked)
                        }
                    },
                    enabled = state.controlsAvailable && (!directControl.checked || directControl.canChange)
                )
            }
        }
        RouterGamesPolicyRow(state, directControl.checked, onGamesDirect)
        ControlSwitch(
            R.string.router_control_hide_offline,
            preferences?.hideOfflineDevices != false,
            !state.busy && preferences != null,
            onHideOffline
        )
        // Keep protocol management implementation for the next router release.
        // Its settings entry is intentionally hidden in this client release.
        // if (state.engines.supported == true) ControlNavigationRow(R.string.router_engines_entry,
        //     R.drawable.lin_power, state.controlsAvailable, onEngines)
        ControlNavigationRow(
            R.string.router_package_update_screen,
            R.drawable.lin_refresh,
            !state.busy && preferences != null,
            onUpdates,
            updateAvailable = updateAvailable
        )
        ControlNavigationRow(R.string.router_about_title, R.drawable.lin_info, !state.busy, onAbout)
        ControlNavigationRow(
            R.string.router_pairing_remove,
            R.drawable.lin_trash,
            !state.busy && state.selectedRouterId != null,
            onUnpair
        )
    }
}

@Composable
private fun RouterHomeAccessOptions(
    preferences: RouterControlPreferences?,
    state: RouterControlState,
    onHomeVpnManagement: (Boolean) -> Unit,
    supportsHome: Boolean,
    onHome: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        ControlSwitch(
            R.string.router_control_home_vpn,
            preferences?.homeVpnManagementEnabled == true,
            !state.busy && state.controlsAvailable && routerVpnServerEnabled(state.snapshot) == true && preferences?.publicIpConfirmed == true,
            onHomeVpnManagement
        )
        ControlSwitch(
            R.string.router_smart_title,
            state.homeAutomationEffective,
            !state.busy && preferences != null && supportsHome && state.controlsAvailable && routerVpnServerEnabled(state.snapshot) == true &&
                preferences.homeVpnManagementEnabled && preferences.publicIpConfirmed,
            onHome
        )
    }
}

@Composable
private fun ControlNavigationRow(
    label: Int,
    icon: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    updateAvailable: Boolean = false
) {
    val alpha = if (enabled) 1f else .38f
    VpnSettingsItemRow(
        label,
        icon,
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        iconColor = (if (icon == R.drawable.lin_trash) vpnDeleteColor() else LocalVpnColors.current.muted).copy(
            alpha = alpha
        )
    ) {
        if (updateAvailable) VpnAppUpdateDot(descriptionRes = R.string.router_package_update_required)
        Icon(
            painterResource(R.drawable.lin_chevron_right),
            null,
            Modifier.size(24.dp),
            tint = LocalVpnColors.current.muted.copy(alpha = alpha)
        )
    }
}

@Composable
private fun ControlExpandableSection(
    label: Int,
    icon: Int,
    help: Int,
    expanded: Boolean,
    expandDescription: Int,
    collapseDescription: Int,
    onAdd: (() -> Unit)? = null,
    addEnabled: Boolean = true,
    showHelp: Boolean = false,
    onToggle: () -> Unit
) {
    val angle by animateFloatAsState(
        if (expanded) 180f else 0f,
        VpnSheetMotion.defaultSpatialSpec(),
        label = "router-section-chevron"
    )
    VpnRouterTableRow(
        Modifier.fillMaxWidth().clickable(onClick = onToggle)
            .padding(horizontal = RouterManagementRowInset)
    ) {
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        Text(
            stringResource(label),
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.bodyLarge
        )
        if (onAdd != null) {
            IconButton(
                onClick = onAdd,
                enabled = addEnabled,
                modifier = Modifier.testTag("router-add-phone-profiles")
            ) {
                Icon(
                    painterResource(R.drawable.lin_plus),
                    stringResource(R.string.router_transfer_add),
                    Modifier.size(22.dp)
                )
            }
        }
        if (showHelp) VpnRouterHelpButton(label, help, textStyle = MaterialTheme.typography.bodyLarge)
        IconButton(onClick = onToggle, modifier = Modifier.size(RouterManagementActionWidth)) {
            Icon(
                painterResource(R.drawable.lin_chevron_down),
                stringResource(if (expanded) collapseDescription else expandDescription),
                Modifier.rotate(angle)
            )
        }
    }
}

@Composable
private fun ControlSwitch(label: Int, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val icon = when (label) {
        R.string.router_control_vpn -> R.drawable.lin_power
        R.string.router_control_enable -> R.drawable.lin_settings
        R.string.router_smart_title, R.string.router_control_home_vpn -> R.drawable.lin_router
        R.string.router_home_server -> R.drawable.router_review_globe
        R.string.router_games_direct -> R.drawable.lin_apps
        R.string.router_control_hide_offline -> R.drawable.lin_eye_off
        else -> R.drawable.lin_info
    }
    VpnSettingsItemRow(label, icon, iconColor = LocalVpnColors.current.muted.copy(alpha = if (enabled) 1f else .38f)) {
        RouterSettingsSwitch(checked, onCheckedChange = onChange, enabled = enabled)
    }
}

private fun routerDeviceIcon(kind: RouterLanDeviceKind): Int =
    when (kind) {
        RouterLanDeviceKind.PHONE -> R.drawable.router_device_phone
        RouterLanDeviceKind.TABLET -> R.drawable.router_device_tablet
        RouterLanDeviceKind.COMPUTER -> R.drawable.router_device_computer
        RouterLanDeviceKind.UNKNOWN -> R.drawable.router_device_generic
    }

@Composable
internal fun RouterControlInteractions.RouterOverviewPageContent(
    onPair: () -> Unit,
    profileProbe: com.foxhole.vpn.router.RouterProfileProbeState?,
    onRetryPairing: () -> Unit,
    pageState: MutableState<ControlPage>,
    retryDiscovery: () -> Unit,
    countryConfirmationState: MutableState<RouterCountryDirectConfirmation?>,
    openClients: () -> Unit,
    discovering: Boolean,
    discoveryReady: Boolean,
    selectRouter: (String) -> Unit,
    chooseRouterProfile: () -> Unit,
    toggleRouterVpn: () -> Unit,
    enabled: Boolean,
) {
    var page by pageState
    var countryConfirmation by countryConfirmationState
    VpnRouterHub(
        state,
        enabled,
        selectRouter,
        discovering,
        chooseRouterProfile,
        toggleRouterVpn,
        onLocalTraffic = {
            val latest = coordinator.state.value
            val traffic = com.foxhole.vpn.router.routerCountryDirectControl(
                latest.preferences,
                latest.routerCountryCode,
                latest.snapshot
            )
            countryConfirmation = coordinator.routing.requestCountryDirectChange(!traffic.checked)
        }
    ) {
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
            if (state.stage == RouterControlStage.PAIRING_REQUIRED || profileProbe?.error in setOf(RouterWizardError.PIN, RouterWizardError.IDENTITY)) {
                OutlinedButton(
                    colors = vpnNeutralOutlinedButtonColors(),
                    onClick = onRetryPairing,
                    enabled = enabled && !discovering && !state.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) { Text(stringResource(R.string.router_profile_retry_pairing)) }
            } else if (discoveryReady || discovering) {
                VpnRouterHubManagementButtons(
                    state.remoteClientHubAvailable || discovering,
                    enabled && discoveryReady && !state.busy,
                    onVpn = { page = ControlPage.ROUTER_VPN },
                    onClients = openClients
                )
            } else {
                ControlHubFooter(state, enabled && !discovering, onPair, retryDiscovery)
            }
        }
    }
}

@Composable
internal fun RouterControlInteractions.RouterPhoneProfilesPageContent(
    phonePicker: RouterPhonePickerState,
    pageState: MutableState<ControlPage>,
    openPhoneProfiles: () -> Unit,
    shownPage: ControlPage,
    enabled: Boolean,
) {
    val page by pageState
    RouterPhoneProfilesContent(
        phonePicker,
        enabled && shownPage == page && state.controlsAvailable,
        openPhoneProfiles
    )
}

@Composable
internal fun RouterControlInteractions.RouterVpnPageContent(
    pageState: MutableState<ControlPage>,
    targetBackingState: MutableState<RouterActionTarget?>,
    devicesExpandedState: MutableState<Boolean>,
    profilesExpandedState: MutableState<Boolean>,
    devicesPendingState: MutableState<Boolean>,
    devicesFailedState: MutableState<Boolean>,
    retryDiscovery: () -> Unit,
    requestDevices: () -> Unit,
    dashboard: () -> Unit,
    shownPage: ControlPage,
    enabled: Boolean,
    canAct: Boolean,
) {
    var page by pageState
    var target by targetBackingState
    var devicesExpanded by devicesExpandedState
    var profilesExpanded by profilesExpandedState
    var devicesPending by devicesPendingState
    var devicesFailed by devicesFailedState
    ControlRouterVpn(
        if (enabled && shownPage == page) state else state.copy(busy = true),
        profilesExpanded,
        devicesExpanded,
        onDevicesExpanded = { value ->
            devicesExpanded = value
            if (value) {
                if (canAct) {
                    requestDevices()
                } else {
                    devicesPending = false
                    devicesFailed = true
                }
            }
        },
        devicesPending = devicesPending,
        devicesFailed = devicesFailed,
        onRetryDevices = {
            if (canAct) {
                requestDevices()
            } else {
                devicesExpanded = false
                dashboard()
                retryDiscovery()
            }
        },
        onDevice = { id ->
            target = RouterActionTarget(id, device = true)
            page = ControlPage.DEVICE
        },
        onDeviceRoute = { id, vpn -> networkAction { coordinator.devices.setLanClient(id, vpn) } },
        onProfilesExpanded = { profilesExpanded = it },
        onSelect = coordinator.tunnel::selectServer,
        onActions = { id ->
            target = RouterActionTarget(id)
            page = ControlPage.ACTIONS
        }
    )
}

@Composable
internal fun RouterControlInteractions.RouterProtocolsPageContent(
    pageState: MutableState<ControlPage>,
    enginesListState: LazyListState,
    engineSelectionState: MutableState<Set<RouterInstallProtocol>>,
    shownPage: ControlPage,
    canAct: Boolean,
) {
    var page by pageState
    var engineSelection by engineSelectionState
    VpnRouterProtocolsList(
        state.engines,
        engineSelection,
        enginesListState,
        canAct && shownPage == page,
        onSelect = { engineSelection = it },
        onUpdate = { protocol ->
            networkAction {
                coordinator.engines.plan(RouterEngineOperation.UPDATE, setOf(protocol))
                if (coordinator.state.value.engines.plan != null) page = ControlPage.ENGINE_PLAN
            }
        },
        onRemove = { protocol ->
            networkAction {
                coordinator.engines.plan(RouterEngineOperation.REMOVE, setOf(protocol))
                if (coordinator.state.value.engines.plan != null) page = ControlPage.ENGINE_PLAN
            }
        },
        onShowJob = { page = ControlPage.ENGINE_JOB }
    )
}

@Composable
internal fun RouterControlInteractions.RouterSettingsPageContent(
    requestHomeEnable: ((() -> Unit) -> Unit),
    updateAvailable: Boolean,
    scope: CoroutineScope,
    pageState: MutableState<ControlPage>,
    lifecycle: Lifecycle,
    countryConfirmationState: MutableState<RouterCountryDirectConfirmation?>,
    serverDialogs: RouterServerDialogs,
    serverPublicIpAckState: MutableState<Boolean>,
    removeRouter: (String) -> Unit,
    shownPage: ControlPage,
    enabled: Boolean,
) {
    var page by pageState
    var countryConfirmation by countryConfirmationState
    var serverPublicIpAck by serverPublicIpAckState
    ControlRouterSettings(
        if (enabled && shownPage == page) {
            state
        } else {
            state.copy(
                busy = true
            )
        },
        coordinator.smartHomeAvailable,
        onCountry = { code, direct ->
            proposeRouterCountry(countryConfirmationState, code, direct)
        },
        onCountryDirect = { direct -> countryConfirmation = coordinator.routing.requestCountryDirectChange(direct) },
        onCountryAuto = { networkAction { coordinator.routing.setCountryAuto(true) } },
        onGamesDirect = { routerId, revision, checked ->
            networkAction { coordinator.routing.setGamesDirect(routerId, revision, checked) }
        },
        onHome = { value ->
            changeSmartHome(requestHomeEnable, scope, lifecycle, value)
        },
        onVpnServer = { value ->
            changeRemoteServer(scope, serverDialogs, pageState, serverPublicIpAckState, value)
        },
        updateAvailable = updateAvailable,
        onUpdates = {
            openPairedUpdates(pageState)
        },
        onAbout = { page = ControlPage.ABOUT },
        onUnpair = { state.selectedRouterId?.let(removeRouter) },
        onHomeVpnManagement = { scope.launch { coordinator.home.setHomeVpnManagement(it) } },
        onHideOffline = { hidden ->
            scope.launch {
                coordinator.home.setHideOfflineDevices(
                    hidden
                )
            }
        },
    )
}

@Composable
internal fun RouterControlInteractions.RouterDevicePageContent(
    targetBackingState: MutableState<RouterActionTarget?>,
    device: RouterLanDevice?,
    canAct: Boolean,
) {
    val target by targetBackingState
    Text(
        device?.name?.takeIf {
            it.isNotBlank()
        } ?: device?.address.orEmpty(),
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        stringResource(R.string.router_review_current_route),
        style = MaterialTheme.typography.bodyMedium
    )
    VpnRouterDeviceRouteDropdown(device?.route, canAct && device != null) { vpn ->
        target?.let { selected ->
            networkAction {
                coordinator.devices.setLanClient(
                    selected.id,
                    vpn
                )
            }
        }
    }
    state.snapshot?.servers?.singleOrNull { it.text("id") == state.snapshot?.desiredServerId }?.text(
        "name"
    )?.let { name ->
        Text(
            stringResource(R.string.router_review_active_profile, name),
            style = MaterialTheme.typography.bodySmall,
            color = LocalVpnColors.current.muted
        )
    }
}

@Composable
internal fun RouterControlInteractions.RouterUpdatesPageContent(
    checkingPackageState: MutableState<Boolean>,
    pageState: MutableState<ControlPage>,
    discoveryPendingState: MutableState<Boolean>,
    shownPage: ControlPage,
    enabled: Boolean,
) {
    val checkingPackage by checkingPackageState
    val page by pageState
    val discoveryPending by discoveryPendingState
    VpnRouterPackageUpdates(
        state.updates,
        enabled && !discoveryPending && !state.busy &&
            state.stage == RouterControlStage.CONNECTED && shownPage == page,
        onAuto = { value -> networkAction { coordinator.packageUpdates.setAuto(value) } },
        checking = checkingPackage
    )
}

@Composable
internal fun RouterCreateClientPageContent(
    pageState: MutableState<ControlPage>,
    clientNameState: MutableState<String>,
    shownPage: ControlPage,
    canAct: Boolean,
) {
    val page by pageState
    var clientName by clientNameState
    Text(stringResource(R.string.router_control_create_help))
    OutlinedTextField(
        clientName,
        onValueChange = { if (shownPage == page && it.toByteArray(Charsets.UTF_8).size <= 48) clientName = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        enabled = canAct && shownPage == page,
        label = { Text(stringResource(R.string.router_review_profile_name)) }
    )
}

@Composable
internal fun RouterControlInteractions.RouterProfilePageContent(
    resources: Resources,
    notices: VpnNoticeState,
    pageState: MutableState<ControlPage>,
    targetBackingState: MutableState<RouterActionTarget?>,
    qrPendingState: MutableState<Boolean>,
    qrProfileState: MutableState<String?>,
    item: JsonObject?,
    shownPage: ControlPage,
    canAct: Boolean,
) {
    val page by pageState
    val target by targetBackingState
    val qrPending by qrPendingState
    val qrProfile by qrProfileState
    val owner = state.selectedRouterId
    val importing = remember(owner, target?.id) { mutableStateOf(false) }
    VpnRouterProfileManagementContent(
        item?.text("name").orEmpty(),
        "Hysteria2",
        qrProfile,
        qrPending,
        item?.get("provisioned") == JsonPrimitive(true),
        canAct && item != null && shownPage == page,
        importing = importing.value,
        onImport = {
            target?.let { selected ->
                networkAction {
                    val ownsProfile = page == ControlPage.PROFILE && selected == target
                    if (importing.value || !ownsProfile || owner != coordinator.state.value.selectedRouterId
                    ) {
                        return@networkAction
                    }
                    importing.value = true
                    try {
                        if (coordinator.profiles.importRemoteClient(selected.id)) {
                            notices.show(
                                resources.getString(R.string.router_control_imported),
                                success = true
                            )
                        }
                    } finally { importing.value = false }
                }
            }
        }
    )
}

private fun RouterControlInteractions.proposeRouterCountry(
    countryConfirmationBinding: MutableState<RouterCountryDirectConfirmation?>,
    code: String,
    direct: Boolean,
) {
    var countryConfirmation by countryConfirmationBinding
    val latest = coordinator.state.value
    val actual = com.foxhole.vpn.router.routerCountryDirectControl(
        latest.preferences,
        latest.routerCountryCode,
        latest.snapshot
    )
    if (!direct && !actual.checked) {
        networkAction {
            coordinator.routing.setCountry(
                code,
                false
            )
        }
    } else {
        countryConfirmation = coordinator.routing.requestCountryDirectChange(direct, code)
    }
}

private fun RouterControlInteractions.changeSmartHome(
    requestHomeEnable: ((() -> Unit) -> Unit),
    scope: CoroutineScope,
    lifecycle: Lifecycle,
    value: Boolean,
) {
    val expectedRouter = state.selectedRouterId
    if (value) {
        requestHomeEnable {
            if (current && scope.isActive && coordinator.state.value.selectedRouterId == expectedRouter) {
                scope.launch {
                    coordinator.home.setSmartHome(true) {
                        current && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
                    }
                }
            }
        }
    } else {
        scope.launch { coordinator.home.setSmartHome(false) }
    }
}

private fun RouterControlInteractions.changeRemoteServer(
    scope: CoroutineScope,
    serverDialogs: RouterServerDialogs,
    pageBinding: MutableState<ControlPage>,
    serverPublicIpAckBinding: MutableState<Boolean>,
    value: Boolean,
) {
    var page by pageBinding
    var serverPublicIpAck by serverPublicIpAckBinding
    networkAction {
        if (value) {
            coordinator.vpnServer.preparePlan()
            if (current && coordinator.state.value.vpnServer.plan != null) {
                serverPublicIpAck = coordinator.state.value.preferences?.publicIpConfirmed == true
                page = ControlPage.HOME_SERVER
            }
        } else {
            serverDialogs.serverRemoveComponent = false
            serverDialogs.serverDisableConfirmation = true
            scope.launch { networkAction { coordinator.vpnServer.preparePlan() } }
        }
    }
}

private fun RouterControlInteractions.openPairedUpdates(
    pageBinding: MutableState<ControlPage>,
) {
    var page by pageBinding
    page = ControlPage.UPDATES
    networkAction {
        coordinator.packageUpdates.refresh(statusOnly = true)
        val update = coordinator.state.value.updates
        val canRefresh = update.canCheck && !update.requiresVpnStop
        if (canRefresh && update.status?.availability == RouterUpdateAvailability.AVAILABLE && update.status.deviceDownloadRequired == false
        ) {
            coordinator.packageUpdates.refresh()
        }
    }
}

private fun com.foxhole.vpn.router.RouterCountryDirectControl.displayedCountry(preferences: RouterControlPreferences?, state: RouterControlState): String =
    if (checked) {
        disableCode.orEmpty()
    } else {
        routerDisplayCountryCode(preferences, state.routerCountryCode, state.snapshot?.countries).orEmpty()
    }

@Composable
private fun RouterGamesPolicyRow(
    state: RouterControlState,
    countryDirect: Boolean,
    onGamesDirect: (String, Long, Boolean) -> Unit
) {
    val gamesDirect = state.snapshot?.gamesDirect
    val routerId = state.selectedRouterId
    if (countryDirect && gamesDirect != null && routerId != null) {
        val revision = requireNotNull(state.snapshot).revision
        ControlSwitch(
            R.string.router_games_direct,
            gamesDirect,
            state.controlsAvailable
        ) { checked -> onGamesDirect(routerId, revision, checked) }
    }
}
