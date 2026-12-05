package com.foxhole.vpn.ui.motion

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun contrast(first: Color, second: Color): Float {
    val a = first.luminance() + .05f
    val b = second.luminance() + .05f
    return maxOf(a, b) / minOf(a, b)
}

internal fun softButtonInk(face: Color, preferred: Color): Color {
    if (contrast(face, preferred) >= 4.5f) return preferred
    return if (contrast(face, Color.Black) >= contrast(face, Color.White)) Color.Black else Color.White
}

internal fun softButtonTone(surface: Color, tint: Color, highlighted: Boolean = false): Color =
    lerp(surface, tint, if (highlighted) .18f else .065f)

@Composable
internal fun SoftActionSurface(
    onClick: () -> Unit,
    face: Color,
    ink: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(14.dp),
    onLongClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(0.dp),
    inset: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    val resolver = LocalContext.current.contentResolver
    val reduce = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    val depth by animateFloatAsState(
        if (pressed && enabled && !reduce) 1f else 0f,
        tween(if (reduce) 0 else if (pressed) 90 else 170),
        label = "soft-action-press"
    )
    Box(
        modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).combinedClickable(
            interactionSource = interactions,
            indication = null,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        ),
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true
    ) {
        Box(
            Modifier.padding(horizontal = inset + 2.dp, vertical = inset + 3.dp).graphicsLayer {
                scaleX = 1f - .025f * depth
                scaleY = scaleX
                translationY = 1.dp.toPx() * depth
            }.then(
                if (com.foxhole.vpn.ui.LocalVpnSystemPalette.current) {
                    Modifier.clip(
                        shape
                    ).background(face)
                } else {
                    raisedButtonFace(face, shape, depth, enabled)
                }
            )
                .indication(interactions, ripple(bounded = true, color = ink))
                .drawWithContent {
                    drawContent()
                    if (focused && enabled) {
                        val half = minOf(14.dp.toPx(), size.width * .17f)
                        val y = size.height - 4.dp.toPx()
                        drawLine(ink, Offset(center.x - half, y), Offset(center.x + half, y), 2.dp.toPx())
                    }
                }.padding(padding),
            contentAlignment = Alignment.Center,
            propagateMinConstraints = false
        ) {
            CompositionLocalProvider(LocalContentColor provides ink) { content() }
        }
    }
}

@Composable
private fun raisedButtonFace(face: Color, shape: Shape, depth: Float, enabled: Boolean): Modifier {
    val brush = remember(face, enabled) {
        val top = if (enabled) lerp(face, Color.White, .032f) else face
        Brush.verticalGradient(listOf(top, lerp(face, Color.Black, .035f)))
    }
    return Modifier.shadow(
        if (enabled) (2f - depth).dp else 0.dp,
        shape,
        clip = false,
        ambientColor = Color.Black,
        spotColor = lerp(Color.Black, face, .28f)
    ).clip(shape).background(brush, shape)
}
