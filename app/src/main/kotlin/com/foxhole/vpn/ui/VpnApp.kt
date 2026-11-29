package com.foxhole.vpn.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.view.View
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.core.importer.PortableProfileExportFailure
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnAppRoute
import com.foxhole.vpn.VpnAppRouting
import com.foxhole.vpn.VpnController
import com.foxhole.vpn.VpnImportResult
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.appupdates.VpnAppUpdateState
import com.foxhole.vpn.journal.AppJournal
import com.foxhole.vpn.readProfileClipboard
import com.foxhole.vpn.router.RouterBetaNoticePreferences
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterProfileProbeState
import com.foxhole.vpn.router.RouterProfileSelection
import com.foxhole.vpn.router.RouterWizardCoordinator
import com.foxhole.vpn.router.RouterWizardPath
import com.foxhole.vpn.router.RouterWizardStage
import com.foxhole.vpn.router.RouterWizardState
import com.foxhole.vpn.shareVpnProfile
import com.foxhole.vpn.updates.VpnDataUpdateState
import com.foxhole.vpn.withRule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun VpnApp(
    controller: VpnController,
    state: VpnUiState,
    settings: VpnSettings,
    actions: VpnUiActions,
    importedFileText: String?,
    externalError: String?,
    dataUpdate: VpnDataUpdateState = VpnDataUpdateState(),
    appUpdate: VpnAppUpdateState = VpnAppUpdateState(),
    openAppUpdate: Boolean = false,
    routerWizard: RouterWizardCoordinator? = null,
    routerProfileProbe: com.foxhole.vpn.router.RouterProfileAutoProbe? = null,
    routerControl: RouterControlCoordinator? = null,
    exportRouterProfile: (
        suspend (
            com.foxhole.vpn.router.RouterPhoneTransferRequest
        ) -> RouterProfileSelection?
    )? = null,
    dataUpdateSource: kotlinx.coroutines.flow.StateFlow<VpnDataUpdateState>? = null,
    homeVisible: Boolean = true,
) {
    VpnNoticeScope {
        if (dataUpdateSource != null) VpnBackgroundUpdateErrorNotice(dataUpdateSource, settings)
        VpnAppContent(
            controller,
            state,
            settings,
            actions,
            importedFileText,
            externalError,
            dataUpdate,
            appUpdate,
            openAppUpdate,
            routerWizard,
            routerProfileProbe,
            routerControl,
            exportRouterProfile,
            homeVisible,
        )
    }
}

@Composable
private fun VpnAppContent(
    controller: VpnController,
    state: VpnUiState,
    settings: VpnSettings,
    actions: VpnUiActions,
    importedFileText: String?,
    externalError: String?,
    dataUpdate: VpnDataUpdateState,
    appUpdate: VpnAppUpdateState,
    openAppUpdate: Boolean,
    routerWizard: RouterWizardCoordinator?,
    routerProfileProbe: com.foxhole.vpn.router.RouterProfileAutoProbe?,
    routerControl: RouterControlCoordinator?,
    exportRouterProfile: (suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> RouterProfileSelection?)?,
    homeVisible: Boolean,
) {
    val onRouterEntryRequest = actions.onRouterEntryRequest
    val context = LocalContext.current
    val resourcesState = rememberUpdatedState(LocalResources.current)
    val scope = rememberCoroutineScope()
    val notices = requireNotNull(LocalVpnNotices.current)

    val navigation = remember { VpnSheetNavigation() }
    val helpState = rememberVpnHelpState()
    val betaNoticePreferences = remember(context.applicationContext) { RouterBetaNoticePreferences(context) }
    val routerBetaNoticeVisiblePageState = rememberSaveable { mutableStateOf(false) }
    val profilesUiState = remember { mutableStateOf(VpnProfilesUiState()) }
    val scenariosUi = remember { VpnScenariosUiState() }
    val appPickerEntryState = rememberSaveable { mutableStateOf<Long?>(null) }
    val importTextState = remember { mutableStateOf("") }
    val pendingInsecureInputState = remember { mutableStateOf<String?>(null) }
    var pendingInsecureInput by pendingInsecureInputState
    val clipboardRequestState = remember { mutableStateOf<ClipboardImportRequest?>(null) }
    var clipboardRequest by clipboardRequestState
    val busyState = remember { mutableStateOf(false) }
    val journal = remember(context.applicationContext) { AppJournal.shared(context) }
    val savingJournalState = remember { mutableStateOf(false) }
    val journalExport = rememberJournalExport(context, scope, journal, savingJournalState, resourcesState, notices)
    val routerState = routerWizard?.let { it.state.collectAsStateWithLifecycle().value }
    val profileProbeState = routerProfileProbe?.state?.collectAsStateWithLifecycle()?.value
    val routerControlState = routerControl?.let { it.state.collectAsStateWithLifecycle().value }
    val routerUpdateAvailable = routerControl?.availableRouterUpdateIds?.collectAsStateWithLifecycle()?.value?.isNotEmpty() == true
    LaunchedEffect(routerControl) { routerControl?.loadPairingState() }
    val routerJobState = remember(routerWizard) { mutableStateOf<Job?>(null) }
    var routerJob by routerJobState
    DisposableEffect(routerWizard) {
        onDispose {
            routerJob?.cancel()
            routerWizard?.close()
        }
    }
    DisposableEffect(routerControl) { onDispose { routerControl?.close() } }
    ShowWizardFailure(resourcesState, notices, navigation, routerState)
    ObserveWizardStage(routerWizard, routerControl, navigation, routerState)
    fun routerAction(secret: CharArray? = null, action: suspend () -> Unit) {
        launchRouterWizardAction(secret, action, routerWizard, scope, routerJobState)
    }
    OpenRequestedAppUpdate(actions, openAppUpdate, navigation, pendingInsecureInputState, clipboardRequestState)

    val topBarHaptics = LocalHapticFeedback.current
    fun openTopPage(page: VpnSheetPage) {
        topBarHaptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
        clipboardRequest = null
        pendingInsecureInput = null
        navigation.open(page)
    }

    fun entryCurrent(entry: VpnSheetEntry): Boolean = navigation.current?.id == entry.id
    val profilePages = VpnProfilePageActions(
        profilesUiState, importTextState, pendingInsecureInputState, clipboardRequestState, busyState,
        controller, context, resourcesState, scope, notices, navigation, ::entryCurrent,
    )

    fun back(entry: VpnSheetEntry) {
        navigateBackFromVpnSheet(entry, routerWizard, routerControl, navigation, profilesUiState, importTextState, pendingInsecureInputState, clipboardRequestState, routerJobState)
    }

    fun close(entry: VpnSheetEntry) {
        closeVpnSheet(entry, routerWizard, routerControl, navigation, profilesUiState, importTextState, pendingInsecureInputState, clipboardRequestState, routerJobState)
    }

    suspend fun inspectRouterAddress(address: String, setupAddress: Boolean = false) {
        inspectEnteredRouterAddress(address, setupAddress, routerWizard, resourcesState, notices, navigation, ::back)
    }
    fun continueRouterDiscovery(entry: VpnSheetEntry, reset: Boolean?) {
        continueOwnedDiscovery(entry, reset, routerWizard, ::entryCurrent, onRouterEntryRequest, resourcesState, notices, navigation, ::routerAction)
    }

    fun canEditRouting(): Boolean { return routingEditsAllowed(controller, busyState) }

    fun routingAction(transform: (VpnAppRouting) -> VpnAppRouting) {
        applyVpnRoutingAction(
            transform,
            controller,
            resourcesState,
            notices,
            journal,
            profilePages::profileAction,
            ::canEditRouting
        )
    }

    val appPicker = rememberRoutingAppPicker(
        controller,
        context,
        navigation,
        appPickerEntryState,
        profilePages,
        ::canEditRouting
    )

    ProcessImportedFile(
        actions,
        importedFileText,
        navigation,
        importTextState,
        pendingInsecureInputState,
        clipboardRequestState
    )
    ShowExternalError(actions, externalError, notices)
    ShowControllerMessage(state, notices)
    DismissStaleConfirmation(controller, state, navigation, ::back)

    val presentation = VpnPagePresentation(
        screenHost = VpnPageHost(
            controller = controller,
            state = state,
            settings = settings,
            actions = actions,
            dataUpdate = dataUpdate,
            appUpdate = appUpdate,
            homeVisible = homeVisible,
            notices = notices,
            context = context,
            resourcesState = resourcesState,
            scope = scope,
        ),
        routerPages = VpnRouterPages(
            routerWizard = routerWizard,
            routerControl = routerControl,
            betaNoticePreferences = betaNoticePreferences,
            routerBetaNoticeVisiblePageState = routerBetaNoticeVisiblePageState,
            routerControlState = routerControlState,
            routerUpdateAvailable = routerUpdateAvailable,
            exportRouterProfile = exportRouterProfile,
            routerState = routerState,
            profileProbeState = profileProbeState,
            routerJobState = routerJobState,
            routerAction = ::routerAction,
            inspectRouterAddress = ::inspectRouterAddress,
            continueRouterDiscovery = ::continueRouterDiscovery,
        ),
        sheetNav = VpnPageNavigation(
            navigation = navigation,
            openTopPage = ::openTopPage,
            helpState = helpState,
            entryCurrent = ::entryCurrent,
            back = ::back,
            close = ::close,
        ),
        profilePages = profilePages,
        routingPages = VpnRoutingPages(
            scenariosUi = scenariosUi,
            appPickerEntryState = appPickerEntryState,
            canEditRouting = ::canEditRouting,
            routingAction = ::routingAction,
            appPicker = appPicker,
        ),
        journalPage = VpnJournalPageState(
            journal = journal,
            savingJournalState = savingJournalState,
            journalExport = journalExport,
        ),
    )
    presentation.VpnHomeSurface()

    presentation.VpnOpenSheet()
}

internal data class ClipboardImportRequest(val ownerEntryId: Long, val input: String? = null, val token: Any = Any())

private fun runHomeConnectionAction(
    controller: VpnController,
    actions: VpnUiActions,
    notices: VpnNoticeState,
    requestDisconnectCue: (Long) -> Unit,
) {
    notices.dismiss()
    val current = controller.state.value
    if (primaryActionEnabled(current)) {
        when (primaryAction(current)) {
            VpnPrimaryAction.DISCONNECT -> {
                controller.disconnect()
                if (current.isConnected && current.hasOwnedTunnel) {
                    current.connectionId?.let(requestDisconnectCue)
                }
            }
            VpnPrimaryAction.CONNECT -> actions.connect()
        }
    }
}

private fun openDiscoveredRouterSetup(
    routerWizard: RouterWizardCoordinator,
    openRouterSetup: ((String) -> Unit)?,
    context: Context,
    resourcesBinding: State<Resources>,
    notices: VpnNoticeState,
    routerState: RouterWizardState,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    val resources by resourcesBinding
    val address = routerState.address
    if (entryCurrent(entry) && com.foxhole.vpn.router.routerLanAddress(address) != null) {
        try {
            check(
                routerWizard.webReturn.prepare()
            ) { "router_web_setup_unavailable" }
            if (openRouterSetup != null) {
                openRouterSetup(address)
            } else {
                context.startActivity(
                    android.content.Intent(
                        android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse(
                            "http://$address/cgi-bin/luci/admin/services/foxhole/pin"
                        )
                    )
                )
            }
        } catch (_: Exception) {
            notices.show(
                resources.getString(R.string.vpn_router_error_unavailable),
                error = true
            )
        }
    }
}

private fun shareSelectedProfile(
    controller: VpnController,
    context: Context,
    resourcesBinding: State<Resources>,
    notices: VpnNoticeState,
    busyBinding: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
    profile: VpnProfileSummary,
) {
    val resources by resourcesBinding
    val busy by busyBinding
    if (entryCurrent(entry) && !busy && controller.state.value.isReady) {
        profileAction {
            try {
                shareVpnProfile(
                    context,
                    requireNotNull(controller.exportProfile(profile.id))
                )
            } catch (
                cancelled: CancellationException
            ) { throw cancelled } catch (_: PortableProfileExportFailure) {
                notices.show(
                    resources.getString(R.string.vpn_error_export_profile),
                    error = true
                )
            } catch (_: Exception) {
                notices.show(
                    resources.getString(R.string.vpn_error_action_failed),
                    error = true
                )
            }
        }
    }
}

private fun sendSelectedProfile(
    controller: VpnController,
    routerControl: RouterControlCoordinator?,
    exportRouterProfile: (suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> RouterProfileSelection?)?,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    resourcesBinding: State<Resources>,
    notices: VpnNoticeState,
    busyBinding: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
    profile: VpnProfileSummary,
) {
    val resources by resourcesBinding
    val busy by busyBinding
    val currentEntry = entryCurrent(entry) && !busy
    if (currentEntry && routerControl != null && controller.state.value.isReady) {
        onRouterEntryRequest?.invoke {
            if (entryCurrent(entry) && !busy) {
                profileAction {
                    try {
                        val selection = exportRouterProfile?.invoke(com.foxhole.vpn.router.RouterPhoneTransferRequest(profile.id, profile.selectedProtocolOptionId))
                        if (selection != null) {
                            routerControl.phoneTransfers.sendSelection(selection)
                        } else {
                            routerControl.phoneTransfers.sendProfile(profile.name, requireNotNull(controller.exportProfile(profile.id)))
                        }
                        val failure = routerControl.state.value.error
                        if (failure == null) {
                            notices.show(resources.getString(R.string.vpn_profile_sent_to_router))
                        } else {
                            notices.show(resources.getString(routerWizardErrorLabel(failure)), error = true)
                        }
                    } catch (
                        cancelled: CancellationException
                    ) { throw cancelled } catch (
                        _: PortableProfileExportFailure
                    ) {
                        notices.show(resources.getString(R.string.vpn_error_export_profile), error = true)
                    } catch (
                        _: Exception
                    ) { notices.show(resources.getString(R.string.vpn_error_action_failed), error = true) }
                }
            }
        } ?: notices.show(resources.getString(R.string.vpn_router_error_unavailable), error = true)
    }
}

@Composable
private fun VpnRouterDiscoveryPage(
    routerWizard: RouterWizardCoordinator?,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    resourcesBinding: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    routerState: RouterWizardState?,
    routerJobBinding: MutableState<Job?>,
    routerActionAction: (CharArray?, suspend () -> Unit) -> Unit,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    continueRouterDiscovery: (VpnSheetEntry, Boolean?) -> Unit,
    entry: VpnSheetEntry,
) {
    val resources by resourcesBinding
    val routerJob by routerJobBinding
    fun routerAction(secret: CharArray? = null, action: suspend () -> Unit) = routerActionAction(secret, action)
    if (routerWizard != null) {
        VpnRouterEntrySheet(
            setupEnabled = routerWizard.setupAvailable,
            canInstallRouter = routerWizard.canInstallRouter,
            canInspectRouter = routerWizard.canInspectRouter,
            installationCatalog = routerWizard.installationCatalog,
            discovery = routerState?.discovery,
            finding = routerState?.busy == true,
            onFind = {
                if (entryCurrent(entry) && !routerWizard.hasPhysicalWifi()) {
                    notices.show(
                        resources.getString(R.string.vpn_router_error_wifi),
                        error = true
                    )
                } else {
                    requestRouterAccessForEntry(
                        { entryCurrent(entry) },
                        onRouterEntryRequest,
                        {
                            notices.show(
                                resources.getString(R.string.vpn_router_error_unavailable),
                                error = true
                            )
                        }
                    ) {
                        routerWizard.begin(
                            RouterWizardPath.PAIR,
                            null,
                            addingNew = routerWizard.isAddingRouter,
                            keepNotFoundPresentation = true
                        )
                        routerAction {
                            routerWizard.findRouter(
                                openPairing = true,
                                excludeCurrent = true
                            )
                            val found = routerWizard.state.value
                            if (entryCurrent(entry) && found.error == null && found.stage in
                                setOf(RouterWizardStage.LOGIN, RouterWizardStage.PIN_SETUP_REQUIRED)
                            ) {
                                navigation.push(VpnSheetPage.RouterWizard)
                            }
                        }
                    }
                }
            },
            onSetup = { continueRouterDiscovery(entry, null) },
            onCancelDiscovery = {
                if (entryCurrent(entry)) {
                    routerJob?.cancel()
                    routerWizard.begin(
                        RouterWizardPath.PAIR,
                        null,
                        addingNew = routerWizard.isAddingRouter
                    )
                }
            },
            onPair = {
                if (entryCurrent(entry)) {
                    routerWizard.begin(
                        RouterWizardPath.PAIR,
                        null,
                        addingNew = routerWizard.isAddingRouter
                    )
                    navigation.push(VpnSheetPage.RouterWizard)
                }
            },
            onConnect = { reset -> continueRouterDiscovery(entry, reset) }
        )
    }
}

@Composable
private fun VpnRouterWizardPage(
    state: VpnUiState,
    routerWizard: RouterWizardCoordinator?,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    openRouterSetup: ((String) -> Unit)?,
    context: Context,
    resourcesState: State<Resources>,
    resourcesBinding: State<Resources>,
    notices: VpnNoticeState,
    routerState: RouterWizardState?,
    routerJobBinding: MutableState<Job?>,
    routerActionAction: (CharArray?, suspend () -> Unit) -> Unit,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    back: (VpnSheetEntry) -> Unit,
    inspectRouterAddressAction: suspend (String, Boolean) -> Unit,
    entry: VpnSheetEntry,
) {
    val resources by resourcesBinding
    val routerJob by routerJobBinding
    fun routerAction(secret: CharArray? = null, action: suspend () -> Unit) = routerActionAction(secret, action)
    suspend fun inspectRouterAddress(
        address: String,
        setupAddress: Boolean = false
    ) = inspectRouterAddressAction(address, setupAddress)
    if (routerWizard != null && routerState != null) {
        VpnRouterWizardSheet(
            routerState,
            state.profiles,
            routerWizard.supportsHomeAutodetection,
            routerWizard.supportsRemoteProfile,
            routerWizard.installationCatalog,
            VpnWizardPageActions(
                routerWizard,
                { entryCurrent(entry) },
                ::routerAction,
                { routerJob },
                requestAccess = { perform ->
                    requestRouterAccessForEntry(
                        { entryCurrent(entry) },
                        onRouterEntryRequest,
                        {
                            notices.show(
                                resources.getString(
                                    R.string.vpn_router_error_unavailable
                                ),
                                error = true
                            )
                        },
                        perform,
                    )
                },
                inspectAddress = ::inspectRouterAddress,
                failure = {
                    notices.show(
                        resources.getString(R.string.vpn_router_error_network),
                        error = true
                    )
                },
                openSetup = {
                    openDiscoveredRouterSetup(
                        routerWizard,
                        openRouterSetup,
                        context,
                        resourcesState,
                        notices,
                        routerState,
                        entryCurrent,
                        entry
                    )
                },
            ).actions(),
            onBack = { back(entry) }
        )
    }
}

@Composable
private fun VpnTextImportPage(
    state: VpnUiState,
    actions: VpnUiActions,
    context: Context,
    importTextBinding: MutableState<String>,
    busyBinding: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    back: (VpnSheetEntry) -> Unit,
    importProfileAction: (Boolean, String) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
) {
    var importText by importTextBinding
    var busy by busyBinding
    fun importProfile(allowInsecure: Boolean, input: String = importText) = importProfileAction(allowInsecure, input)
    VpnSheetContent(
        R.string.vpn_import,
        R.drawable.lin_plus,
        busy = busy
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f, fill = false).vpnSheetVerticalScroll(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    importText,
                    onValueChange = { if (entryCurrent(entry) && it.length <= 1024 * 1024) importText = it },
                    modifier = Modifier.fillMaxWidth().heightIn(max = 230.dp),
                    enabled = !pageBusy && state.isReady,
                    label = { Text(stringResource(R.string.vpn_import_text)) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = androidx.compose.ui.text.style.TextDirection.Ltr
                    ),
                    minLines = 4,
                    maxLines = 7
                )
                Row {
                    TextButton(
                        onClick = {
                            if (entryCurrent(entry)) {
                                readProfileClipboard(context)?.let {
                                    importText = it
                                }
                            }
                        },
                        enabled = !pageBusy && state.isReady
                    ) {
                        Icon(
                            painterResource(R.drawable.lin_clipboard),
                            null,
                            Modifier.size(24.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.vpn_import_clipboard))
                    }
                    TextButton(
                        onClick = { if (entryCurrent(entry)) actions.chooseFile() },
                        enabled = !pageBusy && state.isReady
                    ) {
                        Icon(
                            painterResource(R.drawable.lin_file),
                            null,
                            Modifier.size(24.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.vpn_import_file))
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        back(entry)
                    },
                    enabled = !busy,
                    modifier = Modifier.weight(
                        1f
                    ).heightIn(min = 56.dp)
                ) { Text(stringResource(R.string.vpn_cancel)) }
                Button(
                    onClick = {
                        if (entryCurrent(entry)) importProfile(false)
                    },
                    enabled = !pageBusy && state.isReady && importText.isNotBlank(),
                    modifier = Modifier.weight(
                        1f
                    ).heightIn(min = 56.dp)
                ) {
                    Text(
                        stringResource(
                            if (busy) R.string.vpn_import_busy else R.string.vpn_import
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnImportConsentPage(
    navigation: VpnSheetNavigation,
    importTextBinding: MutableState<String>,
    pendingInsecureInputBinding: MutableState<String?>,
    clipboardRequestBinding: MutableState<ClipboardImportRequest?>,
    busyBinding: MutableState<Boolean>,
    canImportProfiles: () -> Boolean,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    back: (VpnSheetEntry) -> Unit,
    importClipboardRequest: (ClipboardImportRequest, Boolean) -> Unit,
    importProfileAction: (Boolean, String) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
) {
    val importText by importTextBinding
    var pendingInsecureInput by pendingInsecureInputBinding
    val clipboardRequest by clipboardRequestBinding
    val busy by busyBinding
    fun importProfile(allowInsecure: Boolean, input: String = importText) = importProfileAction(allowInsecure, input)
    VpnSheetContent(
        R.string.vpn_insecure_title,
        R.drawable.lin_warning
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f, fill = false).vpnSheetVerticalScroll()) {
                Text(
                    stringResource(R.string.vpn_insecure_body),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        back(entry)
                    },
                    modifier = Modifier.weight(
                        1f
                    ).heightIn(min = 56.dp)
                ) { Text(stringResource(R.string.vpn_cancel)) }
                Button(
                    onClick = {
                        val input = pendingInsecureInput
                        val clipboard = clipboardRequest
                        val currentEntry = entryCurrent(entry) && !busy
                        if (currentEntry && input != null && canImportProfiles()) {
                            if (clipboard != null && clipboard.input == input) {
                                if (navigation.back(entry.id)) {
                                    pendingInsecureInput = null
                                    importClipboardRequest(clipboard, true)
                                }
                            } else if (clipboard == null && input == importText) {
                                back(entry)
                                importProfile(true, input)
                            }
                        }
                    },
                    enabled = !pageBusy && matchesConsentInput(pendingInsecureInput, clipboardRequest, importText) && canImportProfiles(),
                    modifier = Modifier.weight(1f).heightIn(min = 56.dp)
                ) {
                    Text(stringResource(R.string.vpn_insecure_accept))
                }
            }
        }
    }
}

private class VpnPageHost(
    val controller: VpnController,
    val state: VpnUiState,
    val settings: VpnSettings,
    val actions: VpnUiActions,
    val dataUpdate: VpnDataUpdateState,
    val appUpdate: VpnAppUpdateState,
    val homeVisible: Boolean,
    val notices: VpnNoticeState,
    val context: Context,
    val resourcesState: State<Resources>,
    val scope: CoroutineScope,
)

private class VpnRouterPages(
    val routerWizard: RouterWizardCoordinator?,
    val routerControl: RouterControlCoordinator?,
    val betaNoticePreferences: RouterBetaNoticePreferences,
    val routerBetaNoticeVisiblePageState: MutableState<Boolean>,
    val routerControlState: RouterControlState?,
    val routerUpdateAvailable: Boolean,
    val exportRouterProfile: (suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> RouterProfileSelection?)?,
    val routerState: RouterWizardState?,
    val profileProbeState: RouterProfileProbeState?,
    val routerJobState: MutableState<Job?>,
    val routerAction: (CharArray?, suspend () -> Unit) -> Unit,
    val inspectRouterAddress: suspend (String, Boolean) -> Unit,
    val continueRouterDiscovery: (VpnSheetEntry, Boolean?) -> Unit,
)

private class VpnPageNavigation(
    val navigation: VpnSheetNavigation,
    val openTopPage: (VpnSheetPage) -> Unit,
    val helpState: VpnHelpState,
    val entryCurrent: (VpnSheetEntry) -> Boolean,
    val back: (VpnSheetEntry) -> Unit,
    val close: (VpnSheetEntry) -> Unit,
)

private class VpnProfilePageActions(
    val profilesUiState: MutableState<VpnProfilesUiState>,
    val importTextState: MutableState<String>,
    val pendingInsecureInputState: MutableState<String?>,
    val clipboardRequestState: MutableState<ClipboardImportRequest?>,
    val busyState: MutableState<Boolean>,
    private val controller: VpnController,
    private val context: Context,
    private val resourcesState: State<Resources>,
    private val scope: CoroutineScope,
    private val notices: VpnNoticeState,
    private val navigation: VpnSheetNavigation,
    private val entryCurrent: (VpnSheetEntry) -> Boolean,
) {
    private val resources by resourcesState
    private val busy by busyState
    private var importText by importTextState
    private var pendingInsecureInput by pendingInsecureInputState
    private var clipboardRequest by clipboardRequestState

    fun canEditProfiles(): Boolean { return profileEditsAllowed(controller, busyState) }

    fun canImportProfiles(): Boolean = !busy && controller.state.value.isReady

    fun openImport() {
        if (!canImportProfiles()) return
        importText = ""
        pendingInsecureInput = null
        clipboardRequest = null
        navigation.push(VpnSheetPage.ImportText)
    }

    fun acceptResult(result: VpnImportResult, expectedEntryId: Long, importRequest: Boolean = true, input: String? = null) {
        applyVpnImportResult(result, expectedEntryId, importRequest, input, resourcesState, notices, navigation, importTextState, pendingInsecureInputState, clipboardRequestState)
    }

    fun profileAction(action: suspend () -> Unit) {
        launchVpnProfileAction(action, resourcesState, scope, notices, busyState)
    }

    fun clipboardOwnerCurrent(request: ClipboardImportRequest): Boolean =
        ownsClipboardImport(request, navigation, clipboardRequestState)

    fun acceptClipboardResult(result: VpnImportResult, request: ClipboardImportRequest) {
        applyClipboardImportResult(
            result,
            request,
            resourcesState,
            notices,
            navigation,
            pendingInsecureInputState,
            clipboardRequestState,
            ::clipboardOwnerCurrent
        )
    }

    fun importClipboardRequest(request: ClipboardImportRequest, allowInsecure: Boolean) {
        readApprovedClipboardProfile(request, allowInsecure, controller, resourcesState, notices, clipboardRequestState, ::canImportProfiles, ::profileAction, ::clipboardOwnerCurrent, ::acceptClipboardResult)
    }

    fun pasteClipboard(entry: VpnSheetEntry, view: View) {
        pasteVpnProfile(entry, view, controller, context, resourcesState, notices, pendingInsecureInputState, clipboardRequestState, ::canImportProfiles, entryCurrent, ::profileAction, ::clipboardOwnerCurrent, ::acceptClipboardResult)
    }

    fun importProfile(allowInsecure: Boolean, input: String = importText) {
        if (navigation.current?.page != VpnSheetPage.ImportText || !canImportProfiles()) return
        if (input.isBlank() || input != importText) return
        val entryId = requireNotNull(navigation.current).id
        profileAction {
            try {
                acceptResult(
                    controller.importProfiles(input, allowInsecure),
                    entryId,
                    input = input
                )
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
                notices.show(
                    resources.getString(R.string.vpn_error_import_failed),
                    error = true
                )
            }
        }
    }
}

private class VpnRoutingPages(
    val scenariosUi: VpnScenariosUiState,
    val appPickerEntryState: MutableState<Long?>,
    val canEditRouting: () -> Boolean,
    val routingAction: ((VpnAppRouting) -> VpnAppRouting) -> Unit,
    val appPicker: ManagedActivityResultLauncher<Intent, ActivityResult>,
)

private class VpnJournalPageState(
    val journal: AppJournal,
    val savingJournalState: MutableState<Boolean>,
    val journalExport: ManagedActivityResultLauncher<String, Uri?>,
)

private class VpnPagePresentation(
    val screenHost: VpnPageHost,
    val routerPages: VpnRouterPages,
    val sheetNav: VpnPageNavigation,
    val profilePages: VpnProfilePageActions,
    val routingPages: VpnRoutingPages,
    val journalPage: VpnJournalPageState,
)

@Composable
private fun VpnPagePresentation.VpnHomeToolbarContent(brandModifier: Modifier) {
    Box(brandModifier, contentAlignment = Alignment.CenterStart) { VpnBrand() }
    IconButton(
        onClick = { if (profilePages.canImportProfiles()) sheetNav.openTopPage(VpnSheetPage.ImportSources) },
        enabled = !profilePages.busyState.value && screenHost.state.isReady
    ) {
        Icon(painterResource(R.drawable.lin_plus), stringResource(R.string.vpn_no_profile))
    }
    IconButton(
        onClick = { sheetNav.openTopPage(VpnSheetPage.Scenarios) },
        enabled = screenHost.state.isReady
    ) {
        Icon(painterResource(R.drawable.lin_apps), stringResource(R.string.vpn_scenarios))
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = !screenHost.settings.hideRouterManagement && (routerPages.routerWizard != null || routerPages.routerControl != null),
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120)) +
            androidx.compose.animation.expandHorizontally(androidx.compose.animation.core.tween(120), expandFrom = Alignment.End),
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90)) +
            androidx.compose.animation.shrinkHorizontally(androidx.compose.animation.core.tween(90), shrinkTowards = Alignment.End),
    ) {
        IconButton(
            onClick = {
                if (routerPages.routerControlState?.selectedRouterId == null) {
                    routerPages.routerWizard?.begin(
                        RouterWizardPath.PAIR,
                        null
                    )
                }
                routerPages.routerBetaNoticeVisiblePageState.value = !routerPages.betaNoticePreferences.isSuppressed()
                sheetNav.openTopPage(
                    if (routerPages.routerControlState?.selectedRouterId != null) {
                        VpnSheetPage.RouterControl
                    } else {
                        VpnSheetPage.RouterEntry
                    }
                )
            }
        ) {
            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.lin_router), stringResource(R.string.vpn_router))
                if (routerPages.routerUpdateAvailable) {
                    VpnAppUpdateDot(
                        Modifier.align(Alignment.TopEnd),
                        animate = sheetNav.navigation.current == null,
                        descriptionRes = R.string.router_package_update_required
                    )
                }
            }
        }
    }
    IconButton(onClick = { sheetNav.openTopPage(VpnSheetPage.Settings) }) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.lin_settings), stringResource(R.string.vpn_settings))
            if (screenHost.appUpdate.hasUpdate) {
                VpnAppUpdateDot(
                    Modifier.align(Alignment.TopEnd),
                    animate = sheetNav.navigation.current == null
                )
            }
        }
    }
}

@Composable
private fun VpnPagePresentation.VpnSelectedProfileActions(
    entry: VpnSheetEntry,
    pageBusy: Boolean,
    page: VpnSheetPage.ProfileActions,
) {
    val profile = screenHost.state.profiles.firstOrNull { it.id == page.profileId }
    if (profile == null) {
        LaunchedEffect(entry.id) { if (sheetNav.entryCurrent(entry)) sheetNav.back(entry) }
    } else {
        VpnProfileActionsSheet(
            profile,
            pageBusy,
            shareEnabled = !pageBusy && screenHost.state.isReady,
            editable = !pageBusy && profilePages.canEditProfiles(),
            routerPaired = routerPages.routerControlState?.preferences?.pairingId != null,
            onShare = {
                shareSelectedProfile(screenHost.controller, screenHost.context, screenHost.resourcesState, screenHost.notices, profilePages.busyState, sheetNav.entryCurrent, profilePages::profileAction, entry, profile)
            },
            onSendToRouter = {
                sendSelectedProfile(screenHost.controller, routerPages.routerControl, routerPages.exportRouterProfile, screenHost.actions.onRouterEntryRequest, screenHost.resourcesState, screenHost.notices, profilePages.busyState, sheetNav.entryCurrent, profilePages::profileAction, entry, profile)
            },
            onRefresh = {
                if (sheetNav.entryCurrent(entry) && profilePages.canEditProfiles() && profile.refreshable) {
                    profilePages.profileAction {
                        try {
                            profilePages.acceptResult(
                                screenHost.controller.refreshSubscription(profile.id),
                                entry.id,
                                importRequest = false
                            )
                        } catch (
                            cancelled: CancellationException
                        ) { throw cancelled } catch (_: Exception) {
                            screenHost.notices.show(
                                screenHost.resourcesState.value.getString(
                                    R.string.vpn_error_subscription_failed
                                ),
                                error = true
                            )
                        }
                    }
                }
            },
            onRemove = {
                if (sheetNav.entryCurrent(entry) && profilePages.canEditProfiles()) {
                    sheetNav.navigation.push(
                        VpnSheetPage.RemoveConfirmation(
                            profile.id,
                            screenHost.controller.state.value.profileRevision
                        )
                    )
                }
            },
        )
    }
}

@Composable
private fun VpnPagePresentation.VpnHomeSurface() {
    Surface(
        Modifier.fillMaxSize(),
        color = LocalVpnColors.current.background,
        contentColor = LocalVpnColors.current.foreground
    ) {
        VpnNoticeWindow()
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().zIndex(1f).padding(start = 8.dp, end = 11.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                VpnHomeToolbarContent(Modifier.weight(1f).padding(start = 12.dp))
            }
            VpnHome(
                screenHost.state,
                onPrimary = { requestDisconnectCue ->
                    runHomeConnectionAction(
                        screenHost.controller,
                        screenHost.actions,
                        screenHost.notices,
                        requestDisconnectCue
                    )
                },
                onProfiles = {
                    profilePages.clipboardRequestState.value = null
                    profilePages.pendingInsecureInputState.value = null
                    if (screenHost.controller.state.value.profiles.isEmpty()) {
                        if (profilePages.canImportProfiles()) sheetNav.navigation.open(VpnSheetPage.ImportSources)
                    } else {
                        sheetNav.navigation.open(VpnSheetPage.Profiles)
                    }
                },
                modifier = Modifier.weight(1f),
                dataUpdate = screenHost.dataUpdate,
                onDataUpdate = screenHost.actions.updateData,
                claimConnectionCue = screenHost.controller::claimConnectionCue,
                appUpdate = screenHost.appUpdate,
                onAppUpdate = screenHost.actions.appUpdateAction,
                routingMode = screenHost.settings.appRouting.mode,
                homeVisible = screenHost.homeVisible && sheetNav.navigation.current == null
            )
        }
    }
}

@Composable
private fun VpnPagePresentation.VpnSelectedPage(
    sheetView: View,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
) {
    when (val page = entry.page) {
        VpnSheetPage.RouterControl -> VpnRouterControlSheetPage(screenHost.controller, screenHost.state, routerPages.routerWizard, routerPages.routerControl, routerPages.exportRouterProfile, screenHost.actions.onRouterEntryRequest, screenHost.actions.onRouterHomeEnableRequest, screenHost.resourcesState, screenHost.notices, sheetNav.navigation, routerPages.profileProbeState, sheetNav.entryCurrent, entry)
        VpnSheetPage.RouterEntry -> VpnRouterDiscoveryPage(routerPages.routerWizard, screenHost.actions.onRouterEntryRequest, screenHost.resourcesState, screenHost.notices, sheetNav.navigation, routerPages.routerState, routerPages.routerJobState, routerPages.routerAction, sheetNav.entryCurrent, routerPages.continueRouterDiscovery, entry)
        VpnSheetPage.RouterWizard -> VpnRouterWizardPage(screenHost.state, routerPages.routerWizard, screenHost.actions.onRouterEntryRequest, screenHost.actions.openRouterSetup, screenHost.context, screenHost.resourcesState, screenHost.resourcesState, screenHost.notices, routerPages.routerState, routerPages.routerJobState, routerPages.routerAction, sheetNav.entryCurrent, sheetNav.back, routerPages.inspectRouterAddress, entry)
        VpnSheetPage.Scenarios -> VpnScenariosSheetPage(screenHost.settings, screenHost.resourcesState, screenHost.notices, sheetNav.navigation, routingPages.scenariosUi, routingPages.appPickerEntryState, profilePages.busyState, sheetNav.entryCurrent, routingPages.canEditRouting, routingPages.routingAction, routingPages.appPicker, entry, pageBusy)
        VpnSheetPage.ScenarioSettings -> VpnScenarioSettingsSheetPage(
            screenHost.settings,
            profilePages.busyState,
            sheetNav.entryCurrent,
            routingPages.canEditRouting,
            routingPages.routingAction,
            entry,
            pageBusy
        )
        VpnSheetPage.Settings -> VpnSettingsSheetPage(
            screenHost.appUpdate,
            sheetNav.navigation,
            sheetNav.entryCurrent,
            entry
        )
        VpnSheetPage.AppJournal -> VpnJournalSheetPage(
            screenHost.resourcesState,
            screenHost.notices,
            sheetNav.navigation,
            journalPage.journal,
            journalPage.savingJournalState,
            journalPage.journalExport,
            sheetNav.entryCurrent,
            entry
        )
        VpnSheetPage.AppJournalSettings -> VpnAppJournalSettingsSheet(journalPage.journal)
        VpnSheetPage.AppUpdate -> VpnAppUpdateSheetPage(
            screenHost.actions,
            screenHost.appUpdate,
            sheetNav.entryCurrent,
            entry
        )
        is VpnSheetPage.SettingsDetail -> VpnSettingsDetailSheetPage(screenHost.controller, screenHost.settings, screenHost.context, screenHost.resourcesState, screenHost.scope, screenHost.notices, sheetNav.helpState, profilePages.busyState, sheetNav.entryCurrent, profilePages::profileAction, entry, pageBusy, page)
        VpnSheetPage.Profiles -> VpnProfilesSheetPage(screenHost.controller, screenHost.state, sheetNav.navigation, profilePages.profilesUiState, profilePages.pendingInsecureInputState, profilePages.clipboardRequestState, profilePages.busyState, profilePages::canEditProfiles, profilePages::canImportProfiles, sheetNav.entryCurrent, profilePages::profileAction, entry)
        is VpnSheetPage.ProfileActions -> VpnSelectedProfileActions(entry, pageBusy, page)
        is VpnSheetPage.ProtocolConfirmation -> VpnProtocolConfirmationSheetPage(screenHost.controller, screenHost.state, profilePages.busyState, sheetNav.entryCurrent, sheetNav.back, profilePages::profileAction, entry, pageBusy, page)
        is VpnSheetPage.RemoveConfirmation -> VpnRemoveConfirmationSheetPage(screenHost.controller, screenHost.state, profilePages::canEditProfiles, sheetNav.entryCurrent, sheetNav.back, profilePages::profileAction, entry, pageBusy, page)
        VpnSheetPage.ImportSources -> VpnImportSourcesSheetPage(screenHost.state, screenHost.actions, profilePages::canImportProfiles, sheetNav.entryCurrent, sheetNav.close, profilePages::openImport, profilePages::pasteClipboard, entry, sheetView, pageBusy)
        VpnSheetPage.ImportText -> VpnTextImportPage(screenHost.state, screenHost.actions, screenHost.context, profilePages.importTextState, profilePages.busyState, sheetNav.entryCurrent, sheetNav.back, profilePages::importProfile, entry, pageBusy)
        VpnSheetPage.InsecureConsent -> VpnImportConsentPage(sheetNav.navigation, profilePages.importTextState, profilePages.pendingInsecureInputState, profilePages.clipboardRequestState, profilePages.busyState, profilePages::canImportProfiles, sheetNav.entryCurrent, sheetNav.back, profilePages::importClipboardRequest, profilePages::importProfile, entry, pageBusy)
    }
}

@Composable
private fun VpnPagePresentation.VpnSheetBody(
    shown: VpnSheetEntry,
    unpairedMobile: Boolean,
    showRouterBetaNotice: Boolean,
) {
    val sheetFocus = LocalFocusManager.current
    val sheetKeyboard = LocalSoftwareKeyboardController.current
    val sheetView = LocalView.current
    LaunchedEffect(shown.id) {
        if (shown.page != VpnSheetPage.ImportText) {
            sheetFocus.clearFocus(force = true)
            sheetKeyboard?.hide()
        }
    }
    if (unpairedMobile) {
        RouterCompactNotice(paired = false, message = R.string.router_unpaired_mobile)
    } else if (showRouterBetaNotice) {
        VpnRouterBetaNoticeContent()
    } else {
        Box(Modifier.fillMaxWidth()) {
            VpnSheetPageTransition(shown, animateSize = true) { entry ->
                VpnSelectedPage(sheetView, entry, profilePages.busyState.value || !sheetNav.entryCurrent(entry))
            }
        }
    }
}

@Composable
private fun VpnPagePresentation.VpnOpenSheet() {
    sheetNav.navigation.current?.let { shown ->
        val routerSheet = shown.page in setOf(VpnSheetPage.RouterEntry, VpnSheetPage.RouterWizard, VpnSheetPage.RouterControl)
        val unpairedMobile = rememberRouterMobileNetwork(
            routerSheet && shown.page != VpnSheetPage.RouterControl &&
                routerPages.routerControlState?.selectedRouterId == null && routerPages.routerControlState?.savedRouters.orEmpty().isEmpty()
        )
        val showRouterBetaNotice = routerSheet && routerPages.routerBetaNoticeVisiblePageState.value && !unpairedMobile
        key(showRouterBetaNotice) {
            VpnBottomSheet(
                onDismiss = {
                    if (showRouterBetaNotice) {
                        if (sheetNav.entryCurrent(
                                shown
                            )
                        ) {
                            routerPages.routerBetaNoticeVisiblePageState.value = false
                        }
                    } else {
                        sheetNav.close(shown)
                    }
                },
                onBack = if (!showRouterBetaNotice && shown.depth > 0) ({ sheetNav.back(shown) }) else null,
                gesturesEnabled = gesturesAllowed(shown, showRouterBetaNotice),
                footerContent = if (showRouterBetaNotice) {
                    (
                        {
                            VpnRouterBetaNoticeFooter(routerPages.betaNoticePreferences) {
                                if (sheetNav.entryCurrent(
                                        shown
                                    )
                                ) {
                                    routerPages.routerBetaNoticeVisiblePageState.value = false
                                }
                            }
                        }
                        )
                } else {
                    null
                }
            ) {
                VpnSheetBody(shown, unpairedMobile, showRouterBetaNotice)
            }
        }
    }
}

private fun matchesConsentInput(pending: String?, clipboard: ClipboardImportRequest?, typed: String): Boolean =
    pending != null && if (clipboard != null) pending == clipboard.input else pending == typed

@Composable
private fun rememberJournalExport(
    context: Context,
    scope: CoroutineScope,
    journal: AppJournal,
    savingJournalState: MutableState<Boolean>,
    resourcesState: State<Resources>,
    notices: VpnNoticeState
): androidx.activity.compose.ManagedActivityResultLauncher<String, android.net.Uri?> {
    var savingJournal by savingJournalState
    val resources by resourcesState
    return rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { destination ->
        if (destination == null) {
            savingJournal = false
        } else {
            scope.launch {
                savingJournal = true
                try {
                    val saved = journal.saveTo(context.contentResolver, destination)
                    notices.show(
                        resources.getString(
                            if (saved) R.string.vpn_app_journal_saved else R.string.vpn_app_journal_save_failed
                        ),
                        error = !saved,
                        success = saved
                    )
                } finally { savingJournal = false }
            }
        }
    }
}

@Composable
private fun rememberRoutingAppPicker(
    controller: VpnController,
    context: Context,
    navigation: VpnSheetNavigation,
    appPickerEntryState: MutableState<Long?>,
    profilePages: VpnProfilePageActions,
    canEditRouting: () -> Boolean
): androidx.activity.compose.ManagedActivityResultLauncher<Intent, androidx.activity.result.ActivityResult> {
    var appPickerEntry by appPickerEntryState
    return rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val expectedEntry = appPickerEntry
        appPickerEntry = null
        val component = result.data?.component
        if (result.resultCode != Activity.RESULT_OK || component == null) return@rememberLauncherForActivityResult
        if (expectedEntry == null || navigation.current?.id != expectedEntry) return@rememberLauncherForActivityResult
        if (navigation.current?.page != VpnSheetPage.Scenarios || !canEditRouting()) return@rememberLauncherForActivityResult
        profilePages.profileAction {
            val packageName = withContext(Dispatchers.IO) {
                val activity = context.packageManager.getActivityInfo(component, 0)
                val launcher = Intent(
                    Intent.ACTION_MAIN
                ).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                check(
                    activity.enabled && activity.exported && context.packageManager.resolveActivity(launcher, 0) != null
                )
                activity.packageName.also { check(it != context.packageName) }
            }
            controller.updateAppRouting { routing ->
                if (routing.rules.any { it.packageName == packageName }) {
                    routing
                } else {
                    routing.withRule(packageName, VpnAppRoute.VPN)
                }
            }
        }
    }
}

private fun VpnPagePresentation.gesturesAllowed(shown: VpnSheetEntry, showRouterBetaNotice: Boolean): Boolean =
    !profilePages.busyState.value && (
        showRouterBetaNotice ||
            (
                (shown.page != VpnSheetPage.RouterControl || routerPages.routerControlState?.busy != true) &&
                    (shown.page !in setOf(VpnSheetPage.RouterWizard, VpnSheetPage.RouterEntry) || routerPages.routerState?.busy != true)
                )
        )

private fun continueOwnedDiscovery(
    entry: VpnSheetEntry,
    reset: Boolean?,
    routerWizard: RouterWizardCoordinator?,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    routerAction: (CharArray?, suspend () -> Unit) -> Unit,
) {
    val resources by resourcesState
    val wizard = routerWizard ?: return
    if (!entryCurrent(entry)) return
    requestRouterAccessForEntry(
        { entryCurrent(entry) },
        onRouterEntryRequest,
        { notices.show(resources.getString(R.string.vpn_router_error_unavailable), error = true) }
    ) {
        routerAction(null) {
            if (reset == null) wizard.installDiscovered() else wizard.connectDiscovered(reset)
            val found = wizard.state.value
            if (entryCurrent(entry) && found.error == null && found.stage != RouterWizardStage.ENTRY) {
                navigation.push(VpnSheetPage.RouterWizard)
            }
        }
    }
}
