package com.foxhole.vpn.ui

import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.view.View
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.result.ActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.ProtocolChoiceAction
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnAppRouting
import com.foxhole.vpn.VpnController
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.appupdates.VpnAppUpdateState
import com.foxhole.vpn.journal.AppJournal
import com.foxhole.vpn.profileRemovalCurrent
import com.foxhole.vpn.protocolChangeCurrent
import com.foxhole.vpn.protocolChangeRequest
import com.foxhole.vpn.protocolChoiceAction
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterProfileProbeState
import com.foxhole.vpn.router.RouterProfileSelection
import com.foxhole.vpn.router.RouterWizardCoordinator
import com.foxhole.vpn.router.RouterWizardPath
import com.foxhole.vpn.router.removeProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import com.foxhole.vpn.ui.VpnSoftAction as Button
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton

@Composable
private fun VpnConfirmationContent(
    title: Int,
    body: String,
    icon: Int,
    enabled: Boolean,
    onBack: () -> Unit,
    onContinue: () -> Unit
) {
    VpnSheetContent(title, icon) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.weight(1f, fill = false).vpnSheetVerticalScroll()) {
                Text(body, style = MaterialTheme.typography.bodyMedium)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).heightIn(min = VpnActionMinHeight)) {
                    Text(stringResource(R.string.vpn_cancel))
                }
                Button(
                    onClick = onContinue,
                    enabled = enabled,
                    modifier = Modifier.weight(1f).heightIn(min = VpnActionMinHeight)
                ) {
                    Text(stringResource(R.string.vpn_continue))
                }
            }
        }
    }
}

@Composable
internal fun VpnRouterControlSheetPage(
    controller: VpnController,
    state: VpnUiState,
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator?,
    exportRouterProfile: (suspend (com.foxhole.vpn.router.RouterPhoneTransferRequest) -> RouterProfileSelection?)?,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    onRouterHomeEnableRequest: ((() -> Unit) -> Unit)?,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    profileProbeState: RouterProfileProbeState?,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    val resources by resourcesState
    if (routerControl != null) {
        VpnRouterControlSheet(
            routerControl,
            phoneProfileRequests = remember(state.profiles) {
                state.profiles.flatMap {
                    com.foxhole.vpn.router.routerPhoneTransferRequests(
                        it.id,
                        it.protocolOptions.map { option -> option.id }
                    )
                }
            },
            exportPhoneProfile = { request ->
                if (exportRouterProfile != null) {
                    exportRouterProfile(request)
                } else {
                    com.foxhole.vpn.router.RouterPhoneProfileExport(
                        controller
                    ).requested(request)
                }
            },
            canInstallRouter = routerWizard?.canInstallRouter == true,
            canInspectRouter = routerWizard?.canInspectRouter == true,
            profileProbe = profileProbeState,
            onRetryPairing = {
                retryPairingFromControl(
                    routerWizard,
                    routerControl,
                    onRouterEntryRequest,
                    notices,
                    navigation,
                    entryCurrent,
                    entry,
                    resourcesState
                )
            },
            onPair = {
                if (entryCurrent(entry)) {
                    routerWizard?.begin(RouterWizardPath.PAIR, null)
                    navigation.replace(VpnSheetPage.RouterEntry)
                }
            },
            onAddRouter = {
                addRouterFromControl(routerWizard, routerControl, navigation, entryCurrent, entry)
            },
            onUnpaired = {
                closeUnpairedControl(routerWizard, routerControl, navigation, entryCurrent, entry)
            },
            requestAccess = { action ->
                requestRouterAccessForEntry(
                    { entryCurrent(entry) },
                    onRouterEntryRequest,
                    {
                        notices.show(
                            resources.getString(R.string.vpn_router_error_unavailable),
                            error = true
                        )
                    },
                    action
                )
            },
            requestHomeEnable = { action ->
                requestSmartHomeConsent(onRouterHomeEnableRequest, notices, entryCurrent, entry, resourcesState, action)
            },
            enabled = entryCurrent(entry)
        )
    }
}

@Composable
internal fun VpnScenariosSheetPage(
    settings: VpnSettings,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    scenariosUi: VpnScenariosUiState,
    appPickerEntryState: MutableState<Long?>,
    busyState: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    canEditRouting: () -> Boolean,
    routingAction: ((VpnAppRouting) -> VpnAppRouting) -> Unit,
    appPicker: ManagedActivityResultLauncher<Intent, ActivityResult>,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
) {
    val resources by resourcesState
    var appPickerEntry by appPickerEntryState
    var busy by busyState
    VpnScenariosSheet(
        settings.appRouting,
        enabled = !pageBusy && canEditRouting(),
        busy = busy,
        ui = scenariosUi,
        onChange = { if (entryCurrent(entry)) routingAction(it) },
        onAdd = {
            if (entryCurrent(entry) && canEditRouting()) {
                val intent = Intent(Intent.ACTION_PICK_ACTIVITY)
                    .putExtra(
                        Intent.EXTRA_INTENT,
                        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    )
                    .putExtra(
                        Intent.EXTRA_TITLE,
                        resources.getString(R.string.vpn_add_application)
                    )
                try {
                    appPickerEntry = entry.id
                    appPicker.launch(intent)
                } catch (_: RuntimeException) {
                    appPickerEntry = null
                    notices.show(
                        resources.getString(R.string.vpn_app_picker_unavailable),
                        error = true
                    )
                }
            }
        },
        onSettings = {
            if (entryCurrent(entry) && !busy) {
                navigation.push(
                    VpnSheetPage.ScenarioSettings
                )
            }
        }
    )
}

@Composable
internal fun VpnScenarioSettingsSheetPage(
    settings: VpnSettings,
    busyState: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    canEditRouting: () -> Boolean,
    routingAction: ((VpnAppRouting) -> VpnAppRouting) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
) {
    var busy by busyState
    VpnScenarioSettingsSheet(
        settings.appRouting,
        enabled = !pageBusy && canEditRouting(),
        busy = busy,
        onChange = { if (entryCurrent(entry)) routingAction(it) }
    )
}

@Composable
internal fun VpnSettingsSheetPage(
    appUpdate: VpnAppUpdateState,
    navigation: VpnSheetNavigation,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    VpnSettingsScreen(
        updateAvailable = appUpdate.hasUpdate,
        modifier = Modifier,
        onSettingsDetail = {
            if (entryCurrent(
                    entry
                )
            ) {
                navigation.push(VpnSheetPage.SettingsDetail(it))
            }
        },
        onAppUpdate = { if (entryCurrent(entry)) navigation.push(VpnSheetPage.AppUpdate) },
        onAppJournal = { if (entryCurrent(entry)) navigation.push(VpnSheetPage.AppJournal) }
    )
}

@Composable
internal fun VpnJournalSheetPage(
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    journal: AppJournal,
    savingJournalState: MutableState<Boolean>,
    journalExport: ManagedActivityResultLauncher<String, Uri?>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    val resources by resourcesState
    var savingJournal by savingJournalState
    VpnAppJournalSheet(
        journal,
        saving = savingJournal,
        onSave = {
            if (entryCurrent(entry) && !savingJournal) {
                savingJournal = true
                try {
                    journalExport.launch(
                        AppJournal.exportFileName()
                    )
                } catch (_: RuntimeException) {
                    savingJournal = false
                    notices.show(
                        resources.getString(R.string.vpn_app_journal_save_failed),
                        error = true
                    )
                }
            }
        },
        onSettings = {
            if (entryCurrent(
                    entry
                )
            ) {
                navigation.push(VpnSheetPage.AppJournalSettings)
            }
        }
    )
}

@Composable
internal fun VpnAppUpdateSheetPage(
    actions: VpnUiActions,
    appUpdate: VpnAppUpdateState,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    VpnAppUpdateSheet(
        appUpdate,
        onAction = { if (entryCurrent(entry)) actions.appUpdateAction() },
        onCheck = { if (entryCurrent(entry)) actions.checkAppUpdate() }
    )
}

@Composable
internal fun VpnSettingsDetailSheetPage(
    controller: VpnController,
    settings: VpnSettings,
    context: Context,
    resourcesState: State<Resources>,
    scope: CoroutineScope,
    notices: VpnNoticeState,
    helpState: VpnHelpState,
    busyState: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
    page: VpnSheetPage.SettingsDetail,
) {
    val resources by resourcesState
    var busy by busyState
    VpnSettingsDetailScreen(
        page.detail,
        settings,
        helpState = helpState,
        modifier = Modifier,
        onHideHints = { value ->
            if (entryCurrent(entry)) {
                profileAction {
                    com.foxhole.vpn.updateVpnAppSettings(
                        controller,
                        settings.copy(hideHints = value),
                        previousAppearance = settings
                    )
                }
            }
        },
        onSettings = { updated ->
            if (entryCurrent(entry)) {
                if (page.detail == VpnSettingsDetail.APPEARANCE) {
                    val previous = settings
                    scope.launch {
                        try {
                            if (updated.language != previous.language) {
                                check(
                                    com.foxhole.vpn.selectVpnAppLanguage(
                                        context,
                                        controller,
                                        updated.language
                                    )
                                ) {
                                    "App language change remains pending"
                                }
                            }
                            com.foxhole.vpn.updateVpnAppSettings(
                                controller,
                                updated,
                                previousAppearance = previous
                            )
                            val applied = controller.settings.value
                            check(
                                (updated.hideRouterManagement == previous.hideRouterManagement || applied.hideRouterManagement == updated.hideRouterManagement) &&
                                    (updated.theme == previous.theme || applied.theme == updated.theme) &&
                                    (updated.fontStyle == previous.fontStyle || applied.fontStyle == updated.fontStyle)
                            ) {
                                "Appearance change remains pending"
                            }
                        } catch (
                            cancelled: CancellationException
                        ) { throw cancelled } catch (_: Exception) {
                            notices.show(
                                resources.getString(R.string.vpn_error_action_failed),
                                error = true
                            )
                        }
                    }
                } else {
                    profileAction {
                        com.foxhole.vpn.updateVpnAppSettings(
                            controller,
                            updated
                        )
                    }
                }
            }
        },
        enabled = !pageBusy,
        busy = busy
    )
}

@Composable
internal fun VpnProfilesSheetPage(
    controller: VpnController,
    state: VpnUiState,
    navigation: VpnSheetNavigation,
    profilesUiState: MutableState<VpnProfilesUiState>,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    busyState: MutableState<Boolean>,
    canEditProfiles: () -> Boolean,
    canImportProfiles: () -> Boolean,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
) {
    val profilesUi by profilesUiState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    val busy by busyState
    VpnProfilesSheet(
        state,
        busy,
        profilesUi,
        onAdd = {
            if (entryCurrent(entry) && canImportProfiles()) {
                clipboardRequest = null
                pendingInsecureInput = null
                navigation.push(VpnSheetPage.ImportSources)
            }
        },
        onSelect = {
            if (entryCurrent(entry) && canEditProfiles()) {
                controller.selectProfile(
                    it
                )
            }
        },
        onActions = { profile ->
            if (entryCurrent(entry) && !busy && controller.state.value.isReady) {
                navigation.push(VpnSheetPage.ProfileActions(profile.id))
            }
        },
        onSelectProtocol = { profile, option ->
            if (entryCurrent(entry) && !busy) {
                when (
                    protocolChoiceAction(
                        controller.state.value,
                        profile,
                        option
                    )
                ) {
                    ProtocolChoiceAction.IMMEDIATE -> profileAction {
                        controller.selectProtocol(
                            profile,
                            option
                        )
                    }
                    ProtocolChoiceAction.CONFIRM -> protocolChangeRequest(
                        controller.state.value,
                        profile,
                        option
                    )?.let {
                        navigation.push(VpnSheetPage.ProtocolConfirmation(it))
                    }
                    ProtocolChoiceAction.NONE -> Unit
                }
            }
        },
        interactionAllowed = { entryCurrent(entry) }
    )
}

@Composable
internal fun VpnProtocolConfirmationSheetPage(
    controller: VpnController,
    state: VpnUiState,
    busyState: MutableState<Boolean>,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    back: (VpnSheetEntry) -> Unit,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
    page: VpnSheetPage.ProtocolConfirmation,
) {
    val busy by busyState
    VpnConfirmationContent(
        R.string.vpn_protocol_change_title,
        stringResource(R.string.vpn_protocol_change_body),
        R.drawable.lin_warning,
        enabled = !pageBusy && protocolChangeCurrent(page.request, state),
        onBack = { back(entry) },
        onContinue = vpnConnectionButtonClick(
            !pageBusy && protocolChangeCurrent(page.request, state)
        ) {
            if (entryCurrent(entry) && !busy && protocolChangeCurrent(page.request, controller.state.value)) {
                back(entry)
                profileAction { controller.confirmProtocolChange(page.request) }
            }
        }
    )
}

@Composable
internal fun VpnRemoveConfirmationSheetPage(
    controller: VpnController,
    state: VpnUiState,
    canEditProfiles: () -> Boolean,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    back: (VpnSheetEntry) -> Unit,
    profileAction: (suspend () -> Unit) -> Unit,
    entry: VpnSheetEntry,
    pageBusy: Boolean,
    page: VpnSheetPage.RemoveConfirmation,
) {
    VpnConfirmationContent(
        R.string.vpn_remove_title,
        stringResource(
            R.string.vpn_remove_body,
            state.profiles.firstOrNull {
                it.id == page.profileId
            }?.name.orEmpty()
        ),
        R.drawable.lin_trash,
        enabled = !pageBusy && profileRemovalCurrent(state, page.profileId, page.profileRevision),
        onBack = {
            back(entry)
        },
        onContinue = {
            if (entryCurrent(entry) && canEditProfiles() && profileRemovalCurrent(controller.state.value, page.profileId, page.profileRevision)) {
                back(entry)
                profileAction {
                    controller.removeProfile(
                        page.profileId,
                        page.profileRevision
                    )
                }
            }
        }
    )
}

@Composable
internal fun VpnImportSourcesSheetPage(
    state: VpnUiState,
    actions: VpnUiActions,
    canImportProfiles: () -> Boolean,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    close: (VpnSheetEntry) -> Unit,
    openImport: () -> Unit,
    pasteClipboard: (VpnSheetEntry, View) -> Unit,
    entry: VpnSheetEntry,
    sheetView: View,
    pageBusy: Boolean,
) {
    VpnImportSheet(
        enabled = !pageBusy && state.isReady,
        onPaste = { pasteClipboard(entry, sheetView) },
        onManual = { if (entryCurrent(entry)) openImport() },
        onFile = {
            if (entryCurrent(entry) && canImportProfiles()) {
                close(entry)
                actions.chooseFile()
            }
        },
        onQr = {
            if (entryCurrent(entry) && canImportProfiles()) {
                close(entry)
                actions.chooseQr()
            }
        }
    )
}

private fun retryPairingFromControl(
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator,
    onRouterEntryRequest: ((() -> Unit) -> Unit)?,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
    resourcesBinding: State<Resources>,
) {
    val resources by resourcesBinding
    if (entryCurrent(entry) && routerWizard != null) {
        if (!routerWizard.hasPhysicalWifi()) {
            notices.show(
                resources.getString(R.string.router_profile_pair_wifi),
                error = true
            )
        } else {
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
                }
            ) {
                routerControl.close()
                routerWizard.beginPairingRetry()
                navigation.push(VpnSheetPage.RouterWizard)
            }
        }
    }
}

private fun addRouterFromControl(
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator,
    navigation: VpnSheetNavigation,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    if (entryCurrent(entry) && routerWizard != null && routerControl.state.value.canAddRouter) {
        routerWizard.begin(RouterWizardPath.PAIR, null, addingNew = true)
        navigation.replace(VpnSheetPage.RouterEntry)
        routerControl.close()
    }
}

private fun closeUnpairedControl(
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator,
    navigation: VpnSheetNavigation,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
) {
    if (entryCurrent(entry) && routerControl.state.value.selectedRouterId == null) {
        routerWizard?.begin(RouterWizardPath.PAIR, null)
        navigation.replace(VpnSheetPage.RouterEntry)
    }
}

private fun requestSmartHomeConsent(
    onRouterHomeEnableRequest: ((() -> Unit) -> Unit)?,
    notices: VpnNoticeState,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    entry: VpnSheetEntry,
    resourcesBinding: State<Resources>,
    action: () -> Unit,
) {
    val resources by resourcesBinding
    if (entryCurrent(entry)) {
        if (onRouterHomeEnableRequest == null) {
            notices.show(
                resources.getString(R.string.vpn_router_error_unavailable),
                error = true
            )
        } else {
            onRouterHomeEnableRequest { if (entryCurrent(entry)) action() }
        }
    }
}
