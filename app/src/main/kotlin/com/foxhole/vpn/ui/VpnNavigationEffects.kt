package com.foxhole.vpn.ui

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnController
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.profileRemovalCurrent
import com.foxhole.vpn.protocolChangeCurrent
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterWizardCoordinator
import com.foxhole.vpn.router.RouterWizardPath
import com.foxhole.vpn.router.RouterWizardStage
import com.foxhole.vpn.router.RouterWizardState

private fun showsInlinePin(routerState: RouterWizardState?): Boolean =
    routerState?.let {
        it.path == com.foxhole.vpn.router.RouterWizardPath.PAIR &&
            it.stage == RouterWizardStage.LOGIN && it.error in setOf(
                com.foxhole.vpn.router.RouterWizardError.PIN,
                com.foxhole.vpn.router.RouterWizardError.LOCKED
            )
    } == true

private fun confirmationIsCurrent(entry: VpnSheetEntry, current: VpnUiState): Boolean =
    when (val page = entry.page) {
        is VpnSheetPage.ProtocolConfirmation -> protocolChangeCurrent(page.request, current)
        is VpnSheetPage.RemoveConfirmation -> profileRemovalCurrent(current, page.profileId, page.profileRevision)
        else -> true
    }

@Composable
internal fun ShowWizardFailure(
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    routerState: RouterWizardState?,
) {
    val resources by resourcesState
    LaunchedEffect(routerState?.error) {
        val inlinePin = showsInlinePin(routerState)
        val inlineSearch = navigation.current?.page == VpnSheetPage.RouterWizard &&
            routerState?.stage == RouterWizardStage.ADDRESS && routerState.error?.isInlineRouterSearchError() == true
        if (!inlinePin && !inlineSearch) {
            routerState?.error?.let { error ->
                val vpnBlocked = error == com.foxhole.vpn.router.RouterWizardError.VPN_ACTIVE
                notices.show(
                    resources.getString(
                        if (vpnBlocked) R.string.router_management_disconnect_vpn else routerWizardErrorLabel(error)
                    ),
                    error = !vpnBlocked
                )
            }
        }
    }
}

@Composable
internal fun ObserveWizardStage(
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator?,
    navigation: VpnSheetNavigation,
    routerState: RouterWizardState?,
) {
    LaunchedEffect(routerState?.stage) {
        if (routerState?.stage == RouterWizardStage.NEW_PIN) routerControl?.loadPairingState()
        if (routerState?.stage == RouterWizardStage.COMPLETE && navigation.current?.page == VpnSheetPage.RouterWizard && routerControl != null) {
            val completedEntryId = navigation.current?.id
            val pairedExisting = routerState?.installedInThisWizard == false
            routerWizard?.close()
            routerControl.loadPairingState()
            if (navigation.current?.id == completedEntryId) {
                if (pairedExisting) routerControl.preparePairedOpen()
                navigation.replace(VpnSheetPage.RouterControl)
            }
        }
    }
}

@Composable
internal fun OpenRequestedAppUpdate(
    actions: VpnUiActions,
    openAppUpdate: Boolean,
    navigation: VpnSheetNavigation,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
) {
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    LaunchedEffect(openAppUpdate) {
        if (openAppUpdate) {
            clipboardRequest = null
            pendingInsecureInput = null
            navigation.open(VpnSheetPage.AppUpdate)
            actions.consumeAppUpdate()
        }
    }
}

@Composable
internal fun ProcessImportedFile(
    actions: VpnUiActions,
    importedFileText: String?,
    navigation: VpnSheetNavigation,
    importTextState: MutableState<String>,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
) {
    var importText by importTextState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    LaunchedEffect(importedFileText) {
        if (importedFileText != null) {
            importText = importedFileText
            pendingInsecureInput = null
            clipboardRequest = null
            navigation.current?.takeIf { it.page == VpnSheetPage.InsecureConsent }?.let { navigation.back(it.id) }
            if (navigation.current?.page == VpnSheetPage.ImportText) {
                navigation.replace(VpnSheetPage.ImportText)
            } else {
                if (navigation.current == null) navigation.open(VpnSheetPage.ImportSources)
                navigation.push(VpnSheetPage.ImportText)
            }
            actions.consumeFile()
        }
    }
}

@Composable
internal fun ShowExternalError(
    actions: VpnUiActions,
    externalError: String?,
    notices: VpnNoticeState,
) {
    LaunchedEffect(externalError) {
        if (!externalError.isNullOrBlank()) {
            notices.show(externalError, error = true)
            actions.consumeError()
        }
    }
}

@Composable
internal fun ShowControllerMessage(
    state: VpnUiState,
    notices: VpnNoticeState,
    claimDnsNotice: (Long) -> Boolean,
) {
    val fallbackMessage = androidx.compose.ui.res.stringResource(
        com.foxhole.vpn.R.string.dns_provider_fallback_banner,
        "Cloudflare"
    )
    LaunchedEffect(state.connectionId, state.hasDefaultDnsFallback, state.message) {
        val ticket = state.connectionId ?: return@LaunchedEffect
        if (state.hasDefaultDnsFallback && state.message.isNullOrBlank() && claimDnsNotice(ticket)) {
            notices.show(fallbackMessage)
        }
    }
    LaunchedEffect(state.message) {
        val message = state.message
        if (message.isNullOrBlank()) {
            notices.clearRuntime()
        } else {
            notices.show(
                message,
                error = true,
                persistent = true,
                runtime = true
            )
        }
    }
}

@Composable
internal fun DismissStaleConfirmation(
    controller: VpnController,
    state: VpnUiState,
    navigation: VpnSheetNavigation,
    back: (VpnSheetEntry) -> Unit,
) {
    LaunchedEffect(state, navigation.current?.id) {
        val entry = navigation.current ?: return@LaunchedEffect
        val current = controller.state.value
        val valid = confirmationIsCurrent(entry, current)
        if (!valid) back(entry)
    }
}
