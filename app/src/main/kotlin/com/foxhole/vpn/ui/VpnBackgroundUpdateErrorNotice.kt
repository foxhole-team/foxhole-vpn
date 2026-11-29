package com.foxhole.vpn.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.refresh.refreshIntervalMillis
import com.foxhole.vpn.updates.VpnDataUpdatePhase
import com.foxhole.vpn.updates.VpnDataUpdateState
import kotlinx.coroutines.flow.StateFlow

private val processErrorNotice = BackgroundErrorNoticeGate()

@Composable
internal fun VpnBackgroundUpdateErrorNotice(
    source: StateFlow<VpnDataUpdateState>,
    settings: VpnSettings,
    gate: BackgroundErrorNoticeGate = processErrorNotice
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val notices = requireNotNull(LocalVpnNotices.current)
    val message by rememberUpdatedState(stringResource(R.string.vpn_background_update_failure))
    val current by rememberUpdatedState(settings)
    LaunchedEffect(source, lifecycle, notices, gate) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            gate.entered(source.value.failureSequence)
            source.collect { state ->
                val automaticFailure = current.autoCheckConnectionData && state.phase == VpnDataUpdatePhase.ERROR
                if (automaticFailure &&
                    gate.claim(
                        state.failureSequence, SystemClock.elapsedRealtime(),
                        refreshIntervalMillis(current.connectionDataCheckIntervalHours, 24)
                    ) && notices.canShowUpdateFailure()
                ) {
                    notices.show(message, error = true)
                }
            }
        }
    }
}

private fun VpnNoticeState.canShowUpdateFailure(): Boolean = current?.persistent != true && current?.runtime != true
