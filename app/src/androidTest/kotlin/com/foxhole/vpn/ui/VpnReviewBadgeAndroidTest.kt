package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.router.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VpnReviewBadgeAndroidTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun routerSignalBrightensGraduallyAndDimsOnLoss() {
        val connected = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) {
            Box(Modifier.size(240.dp, 144.dp).background(Color.Black).testTag("router-signal")) {
                VpnRouterIllustration(Modifier.matchParentSize(), connected = connected.value, unavailable = !connected.value)
            }
        } }
        fun intensity(): Long {
            val image = compose.onNodeWithTag("router-signal").captureToImage().asAndroidBitmap()
            var total = 0L
            for (y in image.height / 12 until image.height * 4 / 10) {
                for (x in image.width / 3 until image.width * 2 / 3) total += image.getPixel(x, y) and 255
            }
            return total
        }
        compose.mainClock.advanceTimeByFrame()
        val dim = intensity()
        compose.runOnIdle { connected.value = true }
        compose.mainClock.advanceTimeBy(160)
        val middle = intensity()
        compose.mainClock.advanceTimeBy(500)
        org.junit.Assert.assertTrue(dim < middle && middle < intensity())
        compose.runOnIdle { connected.value = false }
        compose.mainClock.advanceTimeBy(550)
        assertEquals(dim, intensity())
    }

    @Test fun addRouterIsHiddenOnMobileAndDisabledWhileWifiIsConnecting() {
        val mobile = mutableStateOf(true)
        val ready = mutableStateOf(false)
        var added = 0
        compose.setContent { VpnUiTheme(VpnTheme.DARK) { VpnRouterAddAction(mobile.value, ready.value) { added++ } } }
        val add = compose.onNodeWithContentDescription(context.getString(R.string.router_review_add_router))
        add.assertDoesNotExist()
        compose.runOnIdle { mobile.value = false }
        add.assertIsNotEnabled()
        compose.runOnIdle { ready.value = true }
        add.performClick()
        compose.runOnIdle { assertEquals(1, added); mobile.value = true }
        add.assertDoesNotExist()
    }

    @Test fun onlyConfirmedResultsShowCurrentOrRequired() {
        val current = RouterUpdateStatus(true, "a".repeat(64), 1, "1.0.9-r2", "1.0.9-r2",
            RouterUpdateAvailability.CURRENT, null, null, false, RouterUpdateAuto(true,86400,null,null,null),
            emptyList(), null,null,null)
        val state = mutableStateOf(RouterUpdateControlState(supported = true, status = current))
        val checking = mutableStateOf(false)
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) { Column {
            VpnRouterPackageUpdates(state.value, true, {}, checking = checking.value, loadNotes = { null })
        } } }
        val latest = compose.onNodeWithText(context.getString(R.string.router_updates_current))
        val required = compose.onNodeWithText(context.getString(R.string.router_package_update_required))
        latest.assertIsDisplayed()
        compose.runOnIdle { checking.value = true }
        latest.assertDoesNotExist()
        compose.runOnIdle {
            checking.value = false
            state.value = state.value.copy(status = current.copy(availability = RouterUpdateAvailability.AVAILABLE,
                availableVersion = "1.0.10-r2"))
        }
        latest.assertDoesNotExist()
        required.assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(unreachable = true) }
        required.assertDoesNotExist()
        latest.assertDoesNotExist()
    }

    @Test fun plusInkAlignsWithTheProfileContentEdgeForBothHintSettings() {
        val hideHints = mutableStateOf(false)
        compose.setContent { VpnUiTheme(VpnTheme.DARK, hideHints = hideHints.value) {
            Box(Modifier.width(320.dp).testTag("profile-viewport")) {
                VpnProfilesSheet(VpnUiState(), false, VpnProfilesUiState(), {}, {}, {}, { _, _ -> })
            }
        } }
        val edge = compose.onNodeWithTag("profile-viewport").fetchSemanticsNode().boundsInRoot.right
        val glyph = compose.onNodeWithContentDescription(context.getString(R.string.vpn_no_profile), useUnmergedTree = true)
        for (hide in listOf(false, true)) {
            compose.runOnIdle { hideHints.value = hide }
            val bounds = glyph.fetchSemanticsNode().boundsInRoot
            val density = compose.density.density
            assertEquals(24f * density, bounds.width, 1.1f)
            // The rounded stroke extends from x=4 to x=20 on the original 24-unit plus.
            assertEquals(edge - 20f * density, bounds.right - 4f * density, 1.5f)
        }
    }
}
