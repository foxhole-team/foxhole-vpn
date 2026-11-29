package com.foxhole.vpn.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.foxhole.vpn.VpnRoutingMode
import com.foxhole.vpn.VpnTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VpnPendingLabelAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun connectionLabelSweepsWhilePendingAndSettlesWithoutResizing() {
        val pending = mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VpnUiTheme(VpnTheme.NIGHT) {
                Box(Modifier.fillMaxWidth().background(Color.Black).testTag("status")) {
                    VpnScenarioConnectionText("Connecting", Color.White, VpnRoutingMode.WHOLE_DEVICE,
                        Modifier.fillMaxWidth(), pending = pending.value)
                }
            }
        }
        val status = compose.onNodeWithTag("status")
        fun image() = status.captureToImage().asAndroidBitmap()
        compose.mainClock.advanceTimeBy(120)
        val first = image()
        compose.mainClock.advanceTimeBy(580)
        val middle = image()
        assertFalse(first.sameAs(middle))
        compose.runOnIdle { pending.value = false }
        compose.mainClock.advanceTimeByFrame()
        val still = image()
        compose.mainClock.advanceTimeBy(600)
        assertTrue(still.sameAs(image()))
        assertTrue(first.width == still.width && first.height == still.height)
    }
}
