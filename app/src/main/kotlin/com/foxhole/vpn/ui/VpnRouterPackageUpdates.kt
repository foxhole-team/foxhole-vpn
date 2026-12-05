package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterEngineImpact
import com.foxhole.vpn.router.RouterUpdateAvailability
import com.foxhole.vpn.router.RouterUpdateControlState
import com.foxhole.vpn.router.RouterUpdateFailureReason
import com.foxhole.vpn.router.RouterUpdateOperation
import com.foxhole.vpn.router.RouterUpdateStatus

@Composable
internal fun VpnRouterPackageUpdateRow(state: RouterUpdateControlState, enabled: Boolean, onOpen: () -> Unit) {
    VpnRouterTableRow(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onOpen)) {
        Icon(painterResource(R.drawable.lin_refresh), null, Modifier.size(20.dp))
        Text(
            stringResource(R.string.router_updates_title),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Column(Modifier.weight(0.75f), horizontalAlignment = Alignment.End) {
            state.status?.currentVersion?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text(
                stringResource(updateAvailabilityLabel(state)),
                style = MaterialTheme.typography.bodySmall,
                color = LocalVpnColors.current.muted
            )
        }
        Icon(painterResource(R.drawable.lin_chevron_right), null, Modifier.size(20.dp))
    }
    HorizontalDivider()
}

@Composable
internal fun VpnRouterPackageUpdates(
    state: RouterUpdateControlState,
    enabled: Boolean,
    onAuto: (Boolean) -> Unit,
    checking: Boolean = false,
    loadNotes: suspend (String) -> String? = com.foxhole.vpn.router.RouterPackageReleaseNotes::read
) {
    val status = state.status
    val checked = status?.autoUpdate?.enabled == true
    RouterAutoUpdateRow(state, enabled, onAuto, checked)
    androidx.compose.material3.HorizontalDivider()
    androidx.compose.foundation.layout.Spacer(Modifier.height(12.dp))
    val target = status?.availableVersion?.takeIf {
        status.availability == RouterUpdateAvailability.AVAILABLE && !state.deviceCheckedCurrent
    }
    val rows = packageVersionRows(status, target, state)
    VpnRouterReviewTable(rows)
    val failure = state.failure ?: if (state.deviceCheckedCurrent) null else status?.autoUpdate?.suspendedReason ?: status?.failureReason
    val statusLabel = packageUpdateLabel(failure, state, checking)
    val hasResult = hasPackageCheckResult(checking, state, failure)
    val available = statusLabel == R.string.router_updates_available
    // Storage admission is still enforced by the router.
    if (failure != RouterUpdateFailureReason.NO_SPACE) {
        RouterPackageResult(
            state,
            failure,
            statusLabel,
            hasResult,
            available
        )
    }
    RouterUpdatedVersionNotes(loadNotes, status, target)
    val progress = state.job?.progress?.takeIf { it.running && it.operation == RouterUpdateOperation.APPLY }
        ?: status?.activeAutomaticJob?.takeIf { it.running && it.operation == RouterUpdateOperation.APPLY }
    if (progress != null) {
        Column(
            Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LinearProgressIndicator(progress = { progress.progressPercent / 100f }, modifier = Modifier.fillMaxWidth())
            Text(stringResource(R.string.router_updates_progress, progress.progressPercent))
        }
    }
    if (state.canApply && state.plan?.impact == RouterEngineImpact.RECONNECT_REQUIRED) {
        Text(stringResource(R.string.router_updates_reconnect_note), style = MaterialTheme.typography.bodySmall)
    }
    if (status?.supported == true && !status.autoUpdate.enabled) {
        com.foxhole.vpn.router.RouterUpdateNotificationAccess()
    }
}

@Composable
private fun AvailableUpdatePanel(colors: VpnColors, tint: Color, available: Boolean) {
    Surface(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = colors.panel,
        border = BorderStroke(1.dp, if (colors.monochrome) colors.foreground else tint)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painterResource(if (available) R.drawable.lin_download else R.drawable.lin_check),
                null,
                Modifier.size(20.dp),
                tint = tint
            )
            Text(
                stringResource(
                    if (available) R.string.router_package_update_required else R.string.router_updates_current
                ).uppercase(java.util.Locale.ROOT),
                style = MaterialTheme.typography.titleSmall,
                color = colors.foreground
            )
        }
    }
}

@Composable
private fun packageVersionRows(
    status: RouterUpdateStatus?,
    target: String?,
    state: RouterUpdateControlState,
): List<Pair<String, String>> =
    buildList {
        val installed = status?.currentVersion
        add(stringResource(R.string.router_package_installed_version) to (installed ?: "—"))
        if (target != null && target != installed) {
            add(
                stringResource(R.string.router_package_target_version) to target
            )
        }
        state.plan?.changes?.filter { it.id != "foxhole" }?.forEach {
            add(
                it.id to (it.fromVersion + " → " + it.toVersion)
            )
        }
    }

@Composable
private fun packageUpdateLabel(
    failure: RouterUpdateFailureReason?,
    state: RouterUpdateControlState,
    checking: Boolean,
): Int =
    when {
        failure != null -> routerUpdateFailureLabel(failure)
        state.unreachable -> R.string.router_updates_unreachable
        else -> updateAvailabilityLabel(state, checking)
    }

private fun hasPackageCheckResult(
    checking: Boolean,
    state: RouterUpdateControlState,
    failure: RouterUpdateFailureReason?,
): Boolean =
    !checking && !state.running && !state.unreachable && state.supported == true && failure == null

@Composable
internal fun VpnRouterPackageUpdateFooter(
    state: RouterUpdateControlState,
    enabled: Boolean,
    onCheck: () -> Unit,
    onApply: () -> Unit,
    onRefresh: () -> Unit,
    checking: Boolean = false
) {
    val checkingNow = isCheckingPackage(checking, state)
    val refresh = needsStatusRefresh(state)
    com.foxhole.vpn.ui.VpnSoftAction(
        colors = vpnUpdateCheckColors(),
        onClick = when { state.canApply -> onApply
            refresh -> onRefresh
            else -> onCheck },
        enabled = enabled && !checkingNow && (state.canApply || refresh || state.canCheck),
        modifier = Modifier.fillMaxWidth().heightIn(min = VpnActionMinHeight)
    ) {
        Text(
            stringResource(
                if (checkingNow) {
                    R.string.router_updates_checking
                } else if (state.canApply) {
                    R.string.router_updates_apply
                } else if (refresh) {
                    R.string.router_updates_status
                } else {
                    R.string.router_updates_check_entry
                }
            )
        )
    }
}

private fun isCheckingPackage(checking: Boolean, state: RouterUpdateControlState): Boolean =
    checking || state.deviceDownloading || state.pending?.operation == RouterUpdateOperation.CHECK ||
        listOfNotNull(state.job?.progress, state.status?.activeAutomaticJob).any {
            it.running && it.operation == RouterUpdateOperation.CHECK
        }

private fun needsStatusRefresh(state: RouterUpdateControlState): Boolean =
    state.running || state.unreachable || state.supported == null ||
        state.status?.availability == RouterUpdateAvailability.AVAILABLE && state.plan == null

private fun updateAvailabilityLabel(state: RouterUpdateControlState, checking: Boolean = false): Int = when {
    state.applied -> R.string.router_update_applied
    state.deviceDownloading || checking -> R.string.router_updates_checking
    state.deviceCheckedCurrent -> R.string.router_updates_current
    state.pending?.operation == RouterUpdateOperation.APPLY -> R.string.router_updates_uncertain
    state.pending?.operation == RouterUpdateOperation.CHECK ||
        state.job?.progress?.let { it.running && it.operation == RouterUpdateOperation.CHECK } == true ||
        state.status?.activeAutomaticJob?.let {
            it.running && it.operation == RouterUpdateOperation.CHECK
        } == true -> R.string.router_updates_checking
    state.pending != null || state.reconnecting -> R.string.router_updates_waiting
    state.job?.running == true || state.status?.busy == true || state.status?.activeAutomaticJob?.running == true -> R.string.router_updates_running
    state.supported == false -> R.string.router_updates_unsupported
    else -> when (state.status?.availability) {
        RouterUpdateAvailability.CURRENT -> R.string.router_updates_current
        RouterUpdateAvailability.AVAILABLE -> R.string.router_updates_available
        RouterUpdateAvailability.UNSUPPORTED -> R.string.router_updates_unsupported
        RouterUpdateAvailability.CHECK_FAILED -> R.string.router_updates_check_failed
        else -> R.string.router_updates_not_checked
    }
}

internal fun routerUpdateFailureLabel(reason: RouterUpdateFailureReason): Int = when (reason) {
    RouterUpdateFailureReason.UNSUPPORTED_TARGET -> R.string.router_updates_unsupported
    RouterUpdateFailureReason.NOT_CHECKED -> R.string.router_updates_not_checked
    RouterUpdateFailureReason.RELEASE_UNAVAILABLE -> R.string.router_updates_release_unavailable
    RouterUpdateFailureReason.AUTHENTICATION_FAILED -> R.string.router_updates_auth_failed
    RouterUpdateFailureReason.STALE_PLAN, RouterUpdateFailureReason.STALE_SESSION -> R.string.router_updates_stale
    RouterUpdateFailureReason.BUSY -> R.string.router_engines_busy
    RouterUpdateFailureReason.NO_SPACE -> R.string.router_updates_no_space
    RouterUpdateFailureReason.DOWNLOAD_FAILED -> R.string.router_updates_download_failed
    RouterUpdateFailureReason.PACKAGE_VERIFICATION_FAILED, RouterUpdateFailureReason.DOWNGRADE_REJECTED,
    RouterUpdateFailureReason.VERSION_IDENTITY_CONFLICT -> R.string.router_updates_verification_failed
    RouterUpdateFailureReason.ROLLBACK_UNAVAILABLE -> R.string.router_updates_rollback_unavailable
    RouterUpdateFailureReason.RAM_STAGE_UNAVAILABLE -> R.string.router_updates_ram_unavailable
    RouterUpdateFailureReason.ROUTER_UNAVAILABLE -> R.string.router_updates_unreachable
    RouterUpdateFailureReason.RECOVERY_REQUIRED -> R.string.router_engines_recovery
    RouterUpdateFailureReason.LEGACY_CONNECTION_ACTIVE -> R.string.router_updates_disconnect_before_update
    RouterUpdateFailureReason.INVALID_REQUEST -> R.string.router_updates_invalid_response
}

@Composable
private fun RouterAutoUpdateRow(
    state: RouterUpdateControlState,
    enabled: Boolean,
    onAuto: (Boolean) -> Unit,
    checked: Boolean,
) {
    val active = enabled && state.canSetAuto
    VpnSettingsItemRow(
        R.string.router_updates_auto,
        R.drawable.lin_refresh,
        modifier = Modifier.toggleable(checked, enabled = active, role = Role.Switch, onValueChange = onAuto)
    ) {
        RouterSettingsSwitch(checked, onCheckedChange = null, enabled = active)
    }
}

@Composable
private fun RouterPackageResult(
    state: RouterUpdateControlState,
    failure: RouterUpdateFailureReason?,
    statusLabel: Int,
    hasResult: Boolean,
    available: Boolean,
) {
    if (hasResult && (available || statusLabel == R.string.router_updates_current)) {
        val colors = LocalVpnColors.current
        val tint = if (available) MaterialTheme.colorScheme.primary else colors.connected
        AvailableUpdatePanel(colors, tint, available)
        if (available) Text(stringResource(statusLabel), style = MaterialTheme.typography.bodyMedium)
    } else {
        Text(
            stringResource(statusLabel).uppercase(java.util.Locale.ROOT),
            style = MaterialTheme.typography.titleSmall,
            color = if (failure != null || state.unreachable) MaterialTheme.colorScheme.error else androidx.compose.material3.LocalContentColor.current,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

@Composable
private fun RouterUpdatedVersionNotes(
    loadNotes: suspend (String) -> String?,
    status: RouterUpdateStatus?,
    target: String?,
) {
    if (target != null && status != null && target != status.currentVersion) {
        androidx.compose.runtime.key(status.routerId, target, status.lastCheckedAtUnixMs) {
            val body = androidx.compose.runtime.produceState<String?>(null) {
                value = loadNotes(target).orEmpty()
            }.value
            Text(
                stringResource(R.string.router_package_release_notes).uppercase(java.util.Locale.ROOT),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                body?.ifBlank { stringResource(R.string.router_package_notes_unavailable) }
                    ?: stringResource(R.string.router_package_notes_loading),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}
