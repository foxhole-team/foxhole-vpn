package com.foxhole.vpn.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

@Composable
internal fun Modifier.vpnPendingText(color: Color): Modifier {
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
        ?: Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    return if (scale.isFinite() && scale > 0f) {
        val phase = rememberInfiniteTransition(label = "router-status").animateFloat(
            0f,
            1f,
            infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
            label = "router-status-sweep"
        )
        val peak = lerp(color, if (color.luminance() < .5f) Color.White else Color.Black, .55f)
        graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val span = size.width.coerceAtLeast(1f)
            val left = (phase.value * 2 - 1) * span
            drawRect(
                Brush.horizontalGradient(listOf(color, peak, color), left, left + span),
                blendMode = BlendMode.SrcIn
            )
        }
    } else {
        this
    }
}

@Composable
internal fun VpnPendingLabel(text: String, color: Color = LocalVpnColors.current.foreground) {
    Text(
        text.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]),
        Modifier.vpnPendingText(color).semantics {
            liveRegion = LiveRegionMode.Polite
        },
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
