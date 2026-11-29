package com.foxhole.vpn.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R

@Composable
internal fun vpnUpdateBlue() = when {
    LocalVpnColors.current.monochrome -> LocalVpnColors.current.foreground
    LocalVpnColors.current.light -> Color(0xFF125F9F)
    else -> Color(0xFF72B9FF)
}

@Composable
internal fun VpnAppUpdateDot(
    modifier: Modifier = Modifier,
    animate: Boolean = true,
    descriptionRes: Int = R.string.vpn_app_update_required
) {
    val color = vpnUpdateBlue()
    val description = stringResource(descriptionRes)
    val active = LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle().value
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    val windowCanAnimate = animate && active.isAtLeast(Lifecycle.State.RESUMED) && LocalWindowInfo.current.isWindowFocused
    val pulse = if (windowCanAnimate &&
        scale > 0f && !rememberSkyPowerSaving()
    ) {
        rememberInfiniteTransition(label = "available-update").animateFloat(
            0f,
            1f,
            animationSpec = infiniteRepeatable(tween(2000, easing = LinearEasing)),
            label = "ring"
        )
    } else {
        null
    }
    Canvas(modifier.size(10.dp).semantics { stateDescription = description }) {
        val core = 2.dp.toPx()
        val phase = pulse?.value ?: 1f
        if (phase < .7f) {
            val t = 1f - phase / .7f
            val edge = .7.dp.toPx()
            drawCircle(
                color,
                core + (size.minDimension / 2 - edge / 2 - core) * (1f - t * t),
                alpha = .60f * t * t,
                style = Stroke(edge)
            )
        }
        drawCircle(color, core)
    }
}
