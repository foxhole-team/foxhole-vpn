package com.foxhole.vpn.ui.motion

import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

internal val LocalSoftHeader = staticCompositionLocalOf { false }

@Composable
internal fun SheetHeaderActions(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalSoftHeader provides true, content = content)
}

@Composable
internal fun SheetIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!LocalSoftHeader.current) {
        IconButton(onClick, modifier, enabled, content = content)
        return
    }
    com.foxhole.vpn.ui.VpnSoftToolbarAction(onClick, modifier, enabled, content = content)
}
