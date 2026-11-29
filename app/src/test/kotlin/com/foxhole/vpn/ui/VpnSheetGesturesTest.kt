package com.foxhole.vpn.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class VpnSheetGesturesTest {
    @Test fun scrollOriginOwnsRemainderAndFlingUntilTheNextPointerDown() = runBlocking {
        val gestures = VpnSheetGestures()
        gestures.begin()
        gestures.claimForContent()
        val available = Offset(7f, 110f)
        assertEquals(Offset(0f, 110f), gestures.onPostScroll(Offset(0f, 15f), available, NestedScrollSource.UserInput))
        assertEquals(Offset(0f, 110f), gestures.onPostScroll(Offset.Zero, available, NestedScrollSource.UserInput))
        assertEquals(Velocity(0f, 900f), gestures.onPostFling(Velocity.Zero, Velocity(20f, 900f)))

        gestures.begin()
        assertEquals(Offset.Zero, gestures.onPostScroll(Offset.Zero, available, NestedScrollSource.UserInput))
        assertEquals(Velocity.Zero, gestures.onPostFling(Velocity.Zero, Velocity(0f, 900f)))
    }

    @Test fun aNestedListThatConsumedPartOfTheDragKeepsTheRest() {
        val gestures = VpnSheetGestures()
        gestures.begin()
        gestures.onPostScroll(Offset(0f, -15f), Offset.Zero, NestedScrollSource.UserInput)
        assertEquals(Offset(0f, 25f), gestures.onPostScroll(Offset.Zero, Offset(0f, 25f), NestedScrollSource.UserInput))
    }
}
