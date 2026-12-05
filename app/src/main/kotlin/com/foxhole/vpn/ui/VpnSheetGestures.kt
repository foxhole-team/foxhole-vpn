package com.foxhole.vpn.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

internal val LocalVpnSheetGestures = staticCompositionLocalOf<VpnSheetGestures?> { null }

internal class VpnSheetGestures : NestedScrollConnection {
    var contentOwnsDrag = false
        private set

    fun begin() { contentOwnsDrag = false }
    fun claimForContent() { contentOwnsDrag = true }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && consumed.y != 0f) claimForContent()
        return if (contentOwnsDrag) Offset(0f, available.y) else Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (contentOwnsDrag) Velocity(0f, available.y) else Velocity.Zero
}

@Composable
private fun Modifier.sheetScrollOrigin(state: ScrollableState): Modifier {
    val gestures = LocalVpnSheetGestures.current ?: return this
    return pointerInput(gestures, state) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (state.canScrollBackward) gestures.claimForContent()
        }
    }
}

@Composable
internal fun Modifier.vpnSheetVerticalScroll(state: ScrollState = rememberScrollState()): Modifier =
    sheetScrollOrigin(state).verticalScroll(state)

@Composable
internal fun VpnSheetLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        modifier.sheetScrollOrigin(state),
        state = state,
        contentPadding = contentPadding,
        verticalArrangement = verticalArrangement,
        content = content
    )
}

@Composable
internal fun Modifier.routerSheetDismissSwipe(gestures: VpnSheetGestures, dismiss: () -> Unit): Modifier {
    val latest = androidx.compose.runtime.rememberUpdatedState(dismiss)
    return pointerInput(gestures) {
        val threshold = maxOf(52.dp.toPx(), viewConfiguration.touchSlop * 3f)
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            var owned = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Final)
                val change = event.changes.singleOrNull()
                if (change == null || change.id != down.id || gestures.contentOwnsDrag) break
                val delta = change.position - down.position
                val downwards = delta.y >= threshold && delta.y > kotlin.math.abs(delta.x) * 1.25f
                if (!change.isConsumed && downwards) owned = true
                if (owned) {
                    val released = !change.pressed && !change.isConsumed
                    change.consume()
                    if (released && downwards) latest.value()
                }
            } while (change.pressed)
        }
    }
}
