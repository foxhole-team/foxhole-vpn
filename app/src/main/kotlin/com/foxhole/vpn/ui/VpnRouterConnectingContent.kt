package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

@Composable
internal fun VpnRouterConnectingContent(
    connecting: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val opacity = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(connecting) {
        opacity.animateTo(if (connecting) 0f else 1f, androidx.compose.animation.core.tween(220))
    }
    Box(
        modifier.fillMaxWidth().testTag("router-hub-connection-area"),
        contentAlignment = androidx.compose.ui.Alignment.BottomCenter
    ) {
        Column(
            Modifier.fillMaxWidth().vpnSheetVerticalScroll().graphicsLayer {
                alpha = opacity.value
                translationY = (1f - opacity.value) * with(density) { 4.dp.toPx() }
            }.then(if (connecting) Modifier.clearAndSetSemantics { } else Modifier),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        androidx.compose.animation.AnimatedVisibility(
            visible = connecting,
            modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
            enter = androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(110))
        ) {
            Column(
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                com.foxhole.vpn.ui.motion.FoxLoadingMark(
                    androidx.compose.material3.MaterialTheme.colorScheme.primary,
                    Modifier.size(28.dp)
                )
                androidx.compose.material3.Text(
                    androidx.compose.ui.res.stringResource(com.foxhole.vpn.R.string.router_connecting_caption),
                    style = androidx.compose.material3.MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}
