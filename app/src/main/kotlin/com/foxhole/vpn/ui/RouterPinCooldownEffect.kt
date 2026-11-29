package com.foxhole.vpn.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import com.foxhole.vpn.router.routerPinCooldownRemaining
import kotlinx.coroutines.delay

@Composable
internal fun rememberRouterPinCooldown(until: Long?): State<Int> =
    produceState(routerPinCooldownRemaining(until), until) {
        value = routerPinCooldownRemaining(until)
        while (value > 0) {
            delay(1000)
            value = routerPinCooldownRemaining(until)
        }
    }
