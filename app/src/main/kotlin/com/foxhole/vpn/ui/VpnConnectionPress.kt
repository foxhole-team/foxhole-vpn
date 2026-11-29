package com.foxhole.vpn.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
internal fun vpnConnectionButtonClick(enabled: Boolean, onClick: () -> Unit): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        if (enabled) {
            haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
            onClick()
        }
    }
}
