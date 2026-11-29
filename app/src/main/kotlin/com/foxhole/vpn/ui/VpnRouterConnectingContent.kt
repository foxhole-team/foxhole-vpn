package com.foxhole.vpn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
    val opacity by animateFloatAsState(
        if (connecting) 0f else 1f,
        animationSpec = VpnSheetMotion.fastEffectsSpec(),
        label = "router-hub-content-opacity"
    )
    Box(modifier.fillMaxWidth().testTag("router-hub-connection-area")) {
        Column(
            Modifier.fillMaxWidth().vpnSheetVerticalScroll().graphicsLayer {
                alpha = opacity
                translationY = (1f - opacity) * with(density) { 8.dp.toPx() }
            }.then(if (connecting) Modifier.clearAndSetSemantics { } else Modifier),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        AnimatedVisibility(
            connecting,
            modifier = Modifier.align(Alignment.Center)
                .then(if (connecting) Modifier else Modifier.clearAndSetSemantics { }),
            enter = fadeIn(VpnSheetMotion.fastEffectsSpec()),
            exit = fadeOut(VpnSheetMotion.fastEffectsSpec())
        ) {
            RouterDataProgress()
        }
    }
}
