package com.foxhole.vpn.ui

import android.content.Context
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.foxhole.vpn.R
import com.foxhole.vpn.RoutingSuccessNotice
import com.foxhole.vpn.VpnAppRouting
import com.foxhole.vpn.VpnController
import com.foxhole.vpn.VpnImportResult
import com.foxhole.vpn.engine.EngineException
import com.foxhole.vpn.engine.EngineFailure
import com.foxhole.vpn.journal.AppJournal
import com.foxhole.vpn.journal.AppJournalEvent
import com.foxhole.vpn.journal.AppJournalResult
import com.foxhole.vpn.readProfileClipboard
import com.foxhole.vpn.router.RouterControlCoordinator
import com.foxhole.vpn.router.RouterWizardCoordinator
import com.foxhole.vpn.router.RouterWizardStage
import com.foxhole.vpn.routingSuccessNotice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

private suspend fun awaitClipboardWindowFocus(view: View): Boolean = suspendCancellableCoroutine { continuation ->
    if (view.hasWindowFocus()) {
        continuation.resume(true)
        return@suspendCancellableCoroutine
    }
    val handler = Handler(Looper.getMainLooper())
    var observer = view.viewTreeObserver
    var finished = false
    lateinit var focus: ViewTreeObserver.OnWindowFocusChangeListener
    lateinit var attachment: View.OnAttachStateChangeListener
    lateinit var timeout: Runnable
    fun cleanup() {
        if (observer.isAlive) observer.removeOnWindowFocusChangeListener(focus)
        view.removeOnAttachStateChangeListener(attachment)
        handler.removeCallbacks(timeout)
    }
    fun finish(value: Boolean) {
        if (finished) return
        finished = true
        cleanup()
        if (continuation.isActive) continuation.resume(value)
    }
    focus = ViewTreeObserver.OnWindowFocusChangeListener { focused -> if (focused && view.hasWindowFocus()) finish(true) }
    attachment = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(attached: View) {
            if (!observer.isAlive) {
                observer = attached.viewTreeObserver
                observer.addOnWindowFocusChangeListener(focus)
            }
            if (attached.hasWindowFocus()) finish(true)
        }
        override fun onViewDetachedFromWindow(detached: View) { finish(false) }
    }
    timeout = Runnable { finish(false) }
    if (observer.isAlive) observer.addOnWindowFocusChangeListener(focus)
    view.addOnAttachStateChangeListener(attachment)
    // Window focus is an Android event; a test-clock timeout can outrun its delivery.
    handler.postDelayed(timeout, 2_000L)
    continuation.invokeOnCancellation {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (!finished) {
                finished = true
                cleanup()
            }
        } else {
            handler.post {
                if (!finished) {
                    finished = true
                    cleanup()
                }
            }
        }
    }
    if (view.hasWindowFocus()) finish(true)
}

internal fun launchRouterWizardAction(
    secret: CharArray?,
    action: suspend () -> Unit,
    routerWizard: RouterWizardCoordinator?,
    scope: CoroutineScope,
    routerJobState: MutableState<Job?>,
) {
    var routerJob by routerJobState
    if (routerWizard == null || routerJob?.isActive == true) {
        secret?.fill('\u0000')
        return
    }
    routerJob = scope.launch {
        try { action() } finally { secret?.fill('\u0000') }
    }.also { job -> job.invokeOnCompletion { secret?.fill('\u0000') } }
}

internal fun profileEditsAllowed(
    controller: VpnController,
    busyState: MutableState<Boolean>,
): Boolean {
    val busy by busyState
    val current = controller.state.value
    return !busy && current.isReady && !current.canDisconnect && !current.isConnected
}

internal fun navigateBackFromVpnSheet(
    entry: VpnSheetEntry,
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator?,
    navigation: VpnSheetNavigation,
    profilesUiState: MutableState<VpnProfilesUiState>,
    importTextState: MutableState<String>,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    routerJobState: MutableState<Job?>,
) {
    var profilesUi by profilesUiState
    var importText by importTextState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    val routerJob by routerJobState
    if (navigation.back(entry.id)) {
        if (entry.page == VpnSheetPage.RouterWizard) {
            routerJob?.cancel()
            routerWizard?.close()
        }
        if (entry.page == VpnSheetPage.RouterControl) routerControl?.close()
        if (entry.page == VpnSheetPage.ImportSources || entry.page == VpnSheetPage.InsecureConsent) clipboardRequest = null
        if (entry.page == VpnSheetPage.InsecureConsent) pendingInsecureInput = null
        if (navigation.current == null) {
            importText = ""
            pendingInsecureInput = null
            profilesUi = VpnProfilesUiState()
        }
    }
}

internal fun closeVpnSheet(
    entry: VpnSheetEntry,
    routerWizard: RouterWizardCoordinator?,
    routerControl: RouterControlCoordinator?,
    navigation: VpnSheetNavigation,
    profilesUiState: MutableState<VpnProfilesUiState>,
    importTextState: MutableState<String>,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    routerJobState: MutableState<Job?>,
) {
    var profilesUi by profilesUiState
    var importText by importTextState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    val routerJob by routerJobState
    if (navigation.current?.id == entry.id) {
        if (entry.page == VpnSheetPage.RouterWizard || entry.page == VpnSheetPage.RouterEntry) {
            routerJob?.cancel()
            routerWizard?.close()
        }
        if (entry.page == VpnSheetPage.RouterControl) routerControl?.close()
        navigation.close(entry.id)
        profilesUi = VpnProfilesUiState()
        importText = ""
        pendingInsecureInput = null
        clipboardRequest = null
    }
}

internal suspend fun inspectEnteredRouterAddress(
    address: String,
    setupAddress: Boolean,
    routerWizard: RouterWizardCoordinator?,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    back: (VpnSheetEntry) -> Unit,
) {
    val resources by resourcesState
    val wizard = routerWizard ?: return
    if (setupAddress) wizard.inspectSetupAddress(address) else wizard.inspectAddress(address)
    val inspected = wizard.state.value
    if (inspected.stage == RouterWizardStage.IDENTITY && inspected.error == null && !inspected.busy) {
        if (inspected.identityChanged) {
            notices.show(resources.getString(R.string.vpn_router_error_identity), error = true)
            navigation.current?.takeIf { it.page == VpnSheetPage.RouterWizard }?.let(back)
        } else {
            wizard.acceptIdentity()
        }
    }
}

internal fun applyVpnImportResult(
    result: VpnImportResult,
    expectedEntryId: Long,
    importRequest: Boolean,
    input: String?,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    importTextState: MutableState<String>,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
) {
    val resources by resourcesState
    var importText by importTextState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    val currentEntry = navigation.current?.id == expectedEntryId
    when (result) {
        is VpnImportResult.Success -> {
            notices.show(
                resources.getString(R.string.vpn_import_result, result.added, result.updated, result.rejected),
                error = result.rejected > 0
            )
            if (currentEntry && importRequest && input == importText) {
                importText = ""
                pendingInsecureInput = null
            }
            if (currentEntry && navigation.current?.page != VpnSheetPage.Profiles) {
                navigation.open(
                    VpnSheetPage.Profiles
                )
            }
        }
        is VpnImportResult.Failure -> notices.show(result.message, error = true)
        VpnImportResult.NeedsInsecureTlsConsent -> {
            if (currentEntry && importRequest && input == importText) {
                clipboardRequest = null
                pendingInsecureInput = input
                navigation.push(VpnSheetPage.InsecureConsent)
            } else if (!importRequest) {
                notices.show(
                    resources.getString(R.string.vpn_error_subscription_failed),
                    error = true
                )
            }
        }
    }
}

internal fun launchVpnProfileAction(
    action: suspend () -> Unit,
    resourcesState: State<Resources>,
    scope: CoroutineScope,
    notices: VpnNoticeState,
    busyState: MutableState<Boolean>,
) {
    val resources by resourcesState
    var busy by busyState
    if (busy) return
    busy = true
    scope.launch {
        try { action() } catch (
            cancelled: CancellationException
        ) { throw cancelled } catch (failure: EngineException) {
            val resource = if (failure.reason == EngineFailure.WIREGUARD_DOMAIN_PLATFORM) {
                R.string.vpn_wireguard_domains_android11
            } else {
                R.string.vpn_error_action_failed
            }
            notices.show(resources.getString(resource), error = true)
        } catch (_: Exception) {
            notices.show(
                resources.getString(R.string.vpn_error_action_failed),
                error = true
            )
        } finally { busy = false }
    }
}

internal fun routingEditsAllowed(
    controller: VpnController,
    busyState: MutableState<Boolean>,
): Boolean {
    val busy by busyState
    val current = controller.state.value
    return !busy && current.isReady && !current.isBusy && !current.hasPendingStart &&
        (!current.hasOwnedTunnel || current.isConnected)
}

internal fun applyVpnRoutingAction(
    transform: (VpnAppRouting) -> VpnAppRouting,
    controller: VpnController,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    journal: AppJournal,
    profileAction: (suspend () -> Unit) -> Unit,
    canEditRouting: () -> Boolean,
) {
    val resources by resourcesState
    if (canEditRouting()) {
        profileAction {
            val connection = controller.state.value.takeIf { it.isConnected }?.connectionId
            var applied: Pair<VpnAppRouting, VpnAppRouting>? = null
            journal.record(AppJournalEvent.SCENARIO_APPLY_STARTED)
            try {
                controller.updateAppRouting { before -> transform(before).also { applied = before to it } }
            } catch (cancelled: CancellationException) { throw cancelled } catch (failure: Exception) {
                journal.record(AppJournalEvent.SCENARIO_APPLY_FAILED, AppJournalResult.UNKNOWN)
                throw failure
            }
            val (before, after) = applied ?: return@profileAction
            if (controller.settings.value.appRouting != after) return@profileAction
            if (before != after) journal.record(AppJournalEvent.SCENARIO_APPLIED, AppJournalResult.SUCCESS)
            val current = controller.state.value
            val live = connection != null && current.isConnected && current.connectionId == connection
            val message = when (routingSuccessNotice(before, after, live)) {
                RoutingSuccessNotice.SCENARIO -> R.string.vpn_routing_scenario_applied
                RoutingSuccessNotice.APP_REMOVED -> R.string.vpn_routing_app_removed
                RoutingSuccessNotice.RULES -> R.string.vpn_routing_rules_applied
                null -> return@profileAction
            }
            notices.show(resources.getString(message), success = true)
        }
    }
}

internal fun ownsClipboardImport(
    request: ClipboardImportRequest,
    navigation: VpnSheetNavigation,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
): Boolean {
    val clipboardRequest by clipboardRequestState
    return clipboardRequest?.token === request.token && clipboardRequest?.input == request.input &&
        navigation.current?.id == request.ownerEntryId && navigation.current?.page == VpnSheetPage.ImportSources
}

internal fun applyClipboardImportResult(
    result: VpnImportResult,
    request: ClipboardImportRequest,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    navigation: VpnSheetNavigation,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    clipboardOwnerCurrent: (ClipboardImportRequest) -> Boolean,
) {
    val resources by resourcesState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    val current = clipboardOwnerCurrent(request)
    when (result) {
        is VpnImportResult.Success -> {
            notices.show(
                resources.getString(R.string.vpn_import_result, result.added, result.updated, result.rejected),
                error = result.rejected > 0
            )
            if (current) {
                clipboardRequest = null
                pendingInsecureInput = null
                navigation.open(VpnSheetPage.Profiles)
            }
        }
        is VpnImportResult.Failure -> {
            notices.show(result.message, error = true)
            if (current) clipboardRequest = null
        }
        VpnImportResult.NeedsInsecureTlsConsent -> if (current) {
            pendingInsecureInput = request.input
            navigation.push(VpnSheetPage.InsecureConsent)
        }
    }
}

internal fun readApprovedClipboardProfile(
    request: ClipboardImportRequest,
    allowInsecure: Boolean,
    controller: VpnController,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    canImportProfiles: () -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    clipboardOwnerCurrent: (ClipboardImportRequest) -> Boolean,
    acceptClipboardResult: (VpnImportResult, ClipboardImportRequest) -> Unit,
) {
    val resources by resourcesState
    var clipboardRequest by clipboardRequestState
    val input = request.input ?: return
    if (!clipboardOwnerCurrent(request) || !canImportProfiles()) return
    profileAction {
        try {
            acceptClipboardResult(
                controller.importProfiles(input, allowInsecure),
                request
            )
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
            if (clipboardOwnerCurrent(request)) clipboardRequest = null
            notices.show(resources.getString(R.string.vpn_error_import_failed), error = true)
        }
    }
}

internal fun pasteVpnProfile(
    entry: VpnSheetEntry,
    view: View,
    controller: VpnController,
    context: Context,
    resourcesState: State<Resources>,
    notices: VpnNoticeState,
    pendingInsecureInputState: MutableState<String?>,
    clipboardRequestState: MutableState<ClipboardImportRequest?>,
    canImportProfiles: () -> Boolean,
    entryCurrent: (VpnSheetEntry) -> Boolean,
    profileAction: (suspend () -> Unit) -> Unit,
    clipboardOwnerCurrent: (ClipboardImportRequest) -> Boolean,
    acceptClipboardResult: (VpnImportResult, ClipboardImportRequest) -> Unit,
) {
    val resources by resourcesState
    var pendingInsecureInput by pendingInsecureInputState
    var clipboardRequest by clipboardRequestState
    if (!entryCurrent(entry) || entry.page != VpnSheetPage.ImportSources || !canImportProfiles()) return
    val request = ClipboardImportRequest(entry.id)
    clipboardRequest = request
    pendingInsecureInput = null
    profileAction {
        if (!awaitClipboardWindowFocus(view)) {
            if (clipboardOwnerCurrent(request)) {
                clipboardRequest = null
                notices.show(resources.getString(R.string.vpn_clipboard_focus_unavailable), error = true)
            }
            return@profileAction
        }
        if (!clipboardOwnerCurrent(request)) return@profileAction
        val input = readProfileClipboard(context)
        if (input == null) {
            clipboardRequest = null
            notices.show(resources.getString(R.string.vpn_clipboard_empty), error = true)
            return@profileAction
        }
        val captured = request.copy(input = input)
        clipboardRequest = captured
        try {
            acceptClipboardResult(
                controller.importProfiles(input, false),
                captured
            )
        } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
            if (clipboardOwnerCurrent(captured)) clipboardRequest = null
            notices.show(resources.getString(R.string.vpn_error_import_failed), error = true)
        }
    }
}
