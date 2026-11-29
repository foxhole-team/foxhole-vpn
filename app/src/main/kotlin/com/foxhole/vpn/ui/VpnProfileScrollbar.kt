package com.foxhole.vpn.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal const val VPN_PROFILE_SCROLLBAR_TAG = "vpn-profile-scrollbar"

internal data class VpnProfileScrollThumb(val top: Float, val height: Float)

internal fun vpnProfileScrollThumb(offset: Int, viewport: Int, content: Int, track: Float, minimum: Float): VpnProfileScrollThumb? {
    if (offset !in 0 until Int.MAX_VALUE) return null
    if (viewport !in 1 until Int.MAX_VALUE) return null
    if (content <= viewport || content == Int.MAX_VALUE) return null
    if (!track.isFinite() || track <= 0) return null
    if (!minimum.isFinite() || minimum <= 0) return null
    val height = (track * viewport.toFloat() / content).coerceIn(minimum.coerceAtMost(track), track)
    val top = (track - height) * offset.coerceAtMost(content - viewport).toFloat() / (content - viewport)
    return VpnProfileScrollThumb(top, height)
}

@Composable
internal fun vpnProfileScrollbarGutter(state: LazyListState): Dp {
    val visible by remember(state) { derivedStateOf { state.canScrollForward || state.canScrollBackward } }
    return if (visible) 8.dp else 0.dp
}

@Composable
internal fun VpnProfileScrollbar(
    state: LazyListState,
    modifier: Modifier = Modifier,
    tag: String = VPN_PROFILE_SCROLLBAR_TAG
) {
    if (vpnProfileScrollbarGutter(state) == 0.dp) return
    val colors = LocalVpnColors.current
    Canvas(modifier.testTag(tag)) {
        val indicator = state.scrollIndicatorState ?: return@Canvas
        val inset = 2.dp.toPx()
        val track = size.height - inset * 2
        val thumb = vpnProfileScrollThumb(indicator.scrollOffset, indicator.viewportSize, indicator.contentSize, track, 24.dp.toPx())
            ?: return@Canvas
        val width = 4.dp.toPx()
        val x = if (layoutDirection == LayoutDirection.Ltr) size.width - width else 0f
        val corner = CornerRadius(width * .5f)
        drawRoundRect(colors.border.copy(alpha = .5f), Offset(x, inset), Size(width, track), corner)
        drawRoundRect(colors.muted.copy(alpha = .9f), Offset(x, inset + thumb.top), Size(width, thumb.height), corner)
    }
}
