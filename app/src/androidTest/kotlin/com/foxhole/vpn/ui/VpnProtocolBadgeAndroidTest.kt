package com.foxhole.vpn.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.VpnPhase
import com.foxhole.vpn.R
import androidx.test.platform.app.InstrumentationRegistry
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VpnProtocolBadgeAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun earthIsRaisedAboveStatusMetadataAndTheCompactProfileOpens() {
        val profile = VpnProfileSummary("owned", "Owned subscription", "HYSTERIA2")
        var opened = 0
        var windowHeight = 0
        compose.setContent {
            windowHeight = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height
            VpnUiTheme(VpnTheme.DARK) {
                VpnHome(VpnUiState(isReady = true, profiles = listOf(profile), selectedProfileId = profile.id), {}, { opened++ })
            }
        }
        val name = compose.onNodeWithText(profile.name, useUnmergedTree = true)
        val protocol = compose.onNodeWithText("Hysteria2", useUnmergedTree = true)
        name.assertIsDisplayed()
        protocol.assertIsDisplayed()
        val title = name.fetchSemanticsNode().boundsInRoot
        val badge = protocol.fetchSemanticsNode().boundsInRoot
        val area = compose.onNodeWithTag("vpn-home-globe-area").fetchSemanticsNode().boundsInRoot
        val globe = compose.onNodeWithTag("vpn-home-globe").fetchSemanticsNode().boundsInRoot
        val status = compose.onNodeWithTag("vpn-home-status").fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag("vpn-home-profile")
        val outline = compose.onNodeWithTag("vpn-home-profile-outline", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val node = compose.onNodeWithTag("vpn-home-globe").fetchSemanticsNode()
        val earthY = node.positionInWindow.y + node.size.width * GlobeCenterYFraction
        assertTrue("Earth centre $earthY must be above window midpoint", earthY < windowHeight / 2f)
        val lowerRim = globe.top + globe.width * (GlobeCenterYFraction + GLOBE_RADIUS_FRACTION)
        assertTrue("status=$status, lower rim=$lowerRim", status.top >= lowerRim)
        assertTrue(badge.top >= status.top && badge.bottom <= status.bottom + 1f)
        assertTrue(outline.top >= status.bottom)
        assertTrue(button.fetchSemanticsNode().boundsInRoot.height >= with(compose.density) { 48.dp.toPx() } - 1)
        assertTrue(kotlin.math.abs(badge.center.x - area.center.x) <= 2f)
        assertTrue(outline.width < area.width && outline.contains(title.center))
        assertTrue("Compact single-line outline", outline.height <= with(compose.density) { 29.dp.toPx() })
        assertTrue(kotlin.math.abs((title.left - outline.left) - (outline.right - title.right)) <= 2f)
        assertTrue(kotlin.math.abs((title.top - outline.top) - (outline.bottom - title.bottom)) <= 2f)
        val action = compose.onNodeWithTag("vpn-home-primary").fetchSemanticsNode().boundsInRoot
        assertTrue(kotlin.math.abs(action.width - action.height) <= 1f)
        assertTrue(action.top >= outline.bottom)
        org.junit.Assert.assertEquals((outline.bottom + area.bottom) / 2f, action.center.y, 1f)
        button.performClick()
        compose.runOnIdle { org.junit.Assert.assertEquals(1, opened) }
    }

    @Test fun expiryPlaceholderKeepsProfilePositionAndNeverShowsAnotherProfilesDate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expires = Instant.parse("2030-01-02T12:00:00Z").toEpochMilli()
        val dated = VpnProfileSummary("dated", "Dated", "HYSTERIA2", subscriptionExpiresAt = expires)
        val ordinary = VpnProfileSummary("ordinary", "Plain", "VLESS")
        val state = mutableStateOf(VpnUiState())
        val date = context.getString(R.string.vpn_subscription_until,
            requireNotNull(formatSubscriptionExpiry(expires, context.resources.configuration.locales[0], ZoneId.systemDefault())))
        compose.setContent { VpnUiTheme(VpnTheme.DARK) { VpnHome(state.value, {}, {}) } }
        val chip = compose.onNodeWithTag("vpn-home-profile")
        val before = chip.fetchSemanticsNode().boundsInRoot.top
        compose.onNodeWithTag("vpn-home-expiry-placeholder").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(startupExpiryOwnerKey = com.foxhole.vpn.storage.expiryOwnerKey(dated.id)) }
        val reserved = chip.fetchSemanticsNode().boundsInRoot.top
        assertTrue(reserved > before)
        compose.onNodeWithTag("vpn-home-expiry-placeholder").assertIsDisplayed()
        compose.onNodeWithText(date).assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(isReady = true, profiles = listOf(dated, ordinary), selectedProfileId = dated.id) }
        compose.onNodeWithText(date).assertIsDisplayed()
        compose.onNodeWithTag("vpn-home-expiry-placeholder").assertDoesNotExist()
        org.junit.Assert.assertEquals(reserved, chip.fetchSemanticsNode().boundsInRoot.top, 0f)
        compose.runOnIdle { state.value = state.value.copy(selectedProfileId = ordinary.id) }
        compose.onNodeWithText(date).assertDoesNotExist()
        compose.onNodeWithTag("vpn-home-expiry-placeholder").assertDoesNotExist()
        compose.onNodeWithTag("vpn-home-expiry-line").assertDoesNotExist()
        org.junit.Assert.assertEquals(before, chip.fetchSemanticsNode().boundsInRoot.top, 0f)
    }

    @Test fun onlyTheSelectedProfileExpiryAppearsBelowStatusWithoutBlockingControls() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val expires = Instant.parse("2030-01-02T12:00:00Z").toEpochMilli()
        val dated = VpnProfileSummary("dated", "Owned dated subscription", "VLESS", subscriptionExpiresAt = expires)
        val ordinary = VpnProfileSummary("ordinary", "Owned ordinary profile", "VLESS")
        val state = mutableStateOf(VpnUiState(isReady = true, profiles = listOf(dated, ordinary), selectedProfileId = dated.id))
        val label = context.getString(R.string.vpn_subscription_until,
            requireNotNull(formatSubscriptionExpiry(expires, context.resources.configuration.locales[0], ZoneId.systemDefault())))
        compose.setContent { VpnUiTheme(VpnTheme.DARK) { VpnHome(state.value, {}, {}) } }
        val expiry = compose.onNodeWithText(label)
        expiry.assertIsDisplayed()
        val scenario = context.getString(R.string.vpn_scenario_status_whole)
        val idle = context.getString(R.string.vpn_status_idle)
        val status = compose.onNodeWithText("$scenario. $idle").assertIsDisplayed()
        val badge = compose.onNodeWithText("VLESS", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val dateBounds = expiry.fetchSemanticsNode().boundsInRoot
        val statusBottom = status.fetchSemanticsNode().boundsInRoot.bottom
        val name = compose.onNodeWithText(dated.name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("status bottom=$statusBottom, badge=$badge, expiry=$dateBounds, name=$name",
            statusBottom <= badge.top && badge.bottom <= dateBounds.top && dateBounds.bottom <= name.top)
        assertTrue(kotlin.math.abs(badge.center.x - dateBounds.center.x) <= 1f)
        assertTrue(kotlin.math.abs(dateBounds.center.x - name.center.x) <= 1f)
        compose.onNodeWithContentDescription(context.getString(R.string.vpn_start)).assertIsEnabled()
        compose.runOnIdle { state.value = state.value.copy(selectedProfileId = ordinary.id) }
        compose.onNodeWithText(label).assertDoesNotExist()
        compose.runOnIdle {
            state.value = state.value.copy(selectedProfileId = dated.id, phase = VpnPhase.ERROR, hasOwnedTunnel = true, isReady = false)
        }
        compose.onNodeWithText(label).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.vpn_stop)).assertIsEnabled()
    }

    @Test fun profileOutlineUsesWhiteInNightAndTheExistingBorderInDark() {
        val theme = mutableStateOf(VpnTheme.DARK)
        val profile = VpnProfileSummary("test", "Review profile", "VLESS")
        compose.setContent { VpnUiTheme(theme.value) {
            VpnHome(VpnUiState(isReady = true, profiles = listOf(profile), selectedProfileId = profile.id), {}, {})
        } }
        for (mode in listOf(VpnTheme.DARK, VpnTheme.NIGHT)) {
            compose.runOnIdle { theme.value = mode }
            val pixels = compose.onNodeWithTag("vpn-home-profile-outline", useUnmergedTree = true).captureToImage().toPixelMap()
            val palette = vpnColorsFor(mode, systemDark = true)
            val expected = if (mode == VpnTheme.NIGHT) androidx.compose.ui.graphics.Color.White else palette.border
            val stroke = with(compose.density) { 1.dp.roundToPx() }.coerceAtLeast(1)
            assertTrue("Rendered profile border in $mode", (0 until stroke).any {
                pixels[pixels.width / 2, it].toArgb() == expected.toArgb()
            })
        }
    }
}
