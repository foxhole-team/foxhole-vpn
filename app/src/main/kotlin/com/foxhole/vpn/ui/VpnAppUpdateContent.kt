package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.appupdates.VpnAppRelease
import com.foxhole.vpn.appupdates.VpnAppUpdateError
import com.foxhole.vpn.appupdates.VpnAppUpdatePhase
import com.foxhole.vpn.appupdates.VpnAppUpdateState

internal fun appUpdateErrorResource(error: VpnAppUpdateError?): Int = when (error) {
    VpnAppUpdateError.NETWORK -> R.string.vpn_app_update_error_network
    VpnAppUpdateError.RATE_LIMITED -> R.string.vpn_app_update_error_rate
    VpnAppUpdateError.METADATA, VpnAppUpdateError.VERIFICATION -> R.string.vpn_app_update_error_verify
    VpnAppUpdateError.STORAGE -> R.string.vpn_app_update_error_storage
    else -> R.string.vpn_app_update_error_install
}

@Composable
internal fun VpnAppUpdateCard(state: VpnAppUpdateState, onAction: () -> Unit) {
    val progress = if (state.phase == VpnAppUpdatePhase.DOWNLOADING && state.totalBytes > 0) {
        (state.downloadedBytes.toDouble() / state.totalBytes).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    VpnDataUpdateCard(
        title = stringResource(R.string.vpn_app_update_title),
        subtitle = appUpdateDetail(state),
        progress = progress,
        busy = state.isBusy,
        enabled = !state.isBusy,
        onClick = onAction,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
internal fun VpnAppUpdateSheet(state: VpnAppUpdateState, onAction: () -> Unit, onCheck: () -> Unit) {
    val release = state.release?.takeIf { it.manifest.isValid }
    val available = state.phase == VpnAppUpdatePhase.AVAILABLE && release != null
    val ready = state.phase == VpnAppUpdatePhase.READY && release != null
    val invalidRelease = release == null && state.phase in setOf(VpnAppUpdatePhase.AVAILABLE, VpnAppUpdatePhase.READY)
    val colors = LocalVpnColors.current
    val blue = vpnUpdateBlue()
    val status = appUpdateStatusText(invalidRelease, available, state)
    VpnAppUpdateDetails(state, onAction, onCheck, release, available, ready, invalidRelease, colors, blue, status)
}

@Composable
private fun AppUpdateActions(
    available: Boolean,
    onAction: () -> Unit,
    blue: Color,
    colors: VpnColors,
    ready: Boolean,
    state: VpnAppUpdateState,
    release: VpnAppRelease?,
    onCheck: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (available) {
            Button(
                onClick = onAction,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = blue,
                    contentColor = if (colors.light) Color.White else Color.Black
                )
            ) {
                Text(stringResource(R.string.vpn_app_update_download_github))
            }
        } else if (ready || (state.phase == VpnAppUpdatePhase.ERROR && release != null)) {
            Button(
                onClick = onAction,
                colors = vpnNeutralButtonColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(
                    stringResource(
                        if (ready) R.string.vpn_app_update_install_action else R.string.vpn_app_update_retry_download
                    )
                )
            }
        } else {
            Button(
                colors = vpnUpdateCheckColors(),
                onClick = onCheck,
                enabled = !state.isBusy && state.phase != VpnAppUpdatePhase.DISABLED,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Text(stringResource(R.string.vpn_app_update_check))
            }
        }
    }
}

@Composable
private fun appUpdateStatusText(invalidRelease: Boolean, available: Boolean, state: VpnAppUpdateState): String =
    when {
        invalidRelease -> stringResource(R.string.vpn_app_update_error_verify)
        available -> stringResource(R.string.vpn_app_update_required)
        else -> appUpdateDetail(state)
    }

@Composable
private fun appUpdateDetail(state: VpnAppUpdateState): String = when (state.phase) {
    VpnAppUpdatePhase.CHECKING -> stringResource(R.string.vpn_app_update_checking)
    VpnAppUpdatePhase.NO_RELEASE -> stringResource(R.string.vpn_app_update_current)
    VpnAppUpdatePhase.UP_TO_DATE -> stringResource(R.string.vpn_app_update_current)
    VpnAppUpdatePhase.AVAILABLE -> stringResource(
        R.string.vpn_app_update_available,
        state.release?.manifest?.versionName.orEmpty()
    )
    VpnAppUpdatePhase.DOWNLOADING -> if (state.totalBytes > 0) {
        stringResource(
            R.string.vpn_app_update_percent,
            (state.downloadedBytes.toDouble() / state.totalBytes * 100).toInt().coerceIn(0, 100)
        )
    } else {
        stringResource(R.string.vpn_app_update_downloading)
    }
    VpnAppUpdatePhase.VERIFYING -> stringResource(R.string.vpn_app_update_verifying)
    VpnAppUpdatePhase.READY -> stringResource(
        R.string.vpn_app_update_ready,
        state.release?.manifest?.versionName.orEmpty()
    )
    VpnAppUpdatePhase.ERROR -> stringResource(appUpdateErrorResource(state.error))
    VpnAppUpdatePhase.DISABLED -> stringResource(R.string.vpn_app_update_external_source)
    VpnAppUpdatePhase.IDLE -> stringResource(R.string.vpn_app_update_checking)
}

@Composable
private fun VpnAppUpdateDetails(
    state: VpnAppUpdateState,
    onAction: () -> Unit,
    onCheck: () -> Unit,
    release: VpnAppRelease?,
    available: Boolean,
    ready: Boolean,
    invalidRelease: Boolean,
    colors: VpnColors,
    blue: Color,
    status: String,
) {
    VpnSheetContent(
        R.string.vpn_app_update_title,
        R.drawable.lin_download,
        scrollableBody = true,
        footer = {
            AppUpdateActions(available, onAction, blue, colors, ready, state, release, onCheck)
        }
    ) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val marker = Modifier.size(32.dp)
            if (state.phase == VpnAppUpdatePhase.DOWNLOADING && state.totalBytes > 0) {
                CircularProgressIndicator(
                    progress = { (state.downloadedBytes.toDouble() / state.totalBytes).toFloat().coerceIn(0f, 1f) },
                    modifier = marker,
                    color = blue,
                    strokeWidth = 3.dp
                )
            } else if (state.isBusy) {
                CircularProgressIndicator(modifier = marker, strokeWidth = 3.dp)
            } else {
                val (icon, tint) = when {
                    state.phase in setOf(VpnAppUpdatePhase.IDLE, VpnAppUpdatePhase.UP_TO_DATE, VpnAppUpdatePhase.NO_RELEASE) ->
                        R.drawable.lin_check to
                            colors.connected
                    available || ready -> R.drawable.lin_download to blue
                    invalidRelease || state.phase == VpnAppUpdatePhase.ERROR -> R.drawable.lin_warning to MaterialTheme.colorScheme.error
                    else -> R.drawable.lin_info to colors.muted
                }
                Icon(painterResource(icon), contentDescription = null, modifier = marker, tint = tint)
            }
            Text(
                if (state.isBusy) {
                    status.uppercase(
                        androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                    )
                } else {
                    status
                },
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center
            )
            if (available && release != null) {
                Text(
                    stringResource(R.string.vpn_app_update_release_version, release.manifest.versionName),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
            if (ready) {
                Text(
                    stringResource(R.string.vpn_app_update_install_vpn_notice),
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
