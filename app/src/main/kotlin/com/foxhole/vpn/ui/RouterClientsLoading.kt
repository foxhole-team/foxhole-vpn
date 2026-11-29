package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun rememberRouterClientsReady(active: Boolean, routerId: String?, refresh: suspend () -> Unit): Boolean {
    var outgoingReady by remember(routerId) { mutableStateOf(false) }
    if (!active) return outgoingReady
    var ready by remember(routerId) { mutableStateOf(false) }
    val latestRefresh by rememberUpdatedState(refresh)
    SideEffect { outgoingReady = ready }
    LaunchedEffect(routerId) {
        coroutineScope {
            launch { delay(1_000L) }
            latestRefresh()
        }
        ready = true
    }
    return ready
}

@Composable
internal fun RouterClientsLoading() {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 80.dp).testTag("router-clients-loading"),
        contentAlignment = Alignment.Center
    ) {
        RouterDataProgress()
    }
}

@Composable
internal fun RouterDataProgress(label: Int = R.string.router_loader_data) {
    Column(
        Modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        RouterPixelLoader(Modifier.size(28.dp))
        VpnPendingLabel(stringResource(label))
    }
}
