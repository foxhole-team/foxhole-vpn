package com.foxhole.vpn.ui

import com.foxhole.vpn.router.RouterVpnChange
import com.foxhole.vpn.router.RouterManagementAccess
import com.foxhole.vpn.router.RouterControlSnapshot
import com.foxhole.vpn.router.RouterControlStage
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonArray
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.router.RouterControlState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class VpnRouterHubGeometryTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private var density = 0f
    private fun show(height: Int) {
        compose.setContent {
            density = LocalDensity.current.density
            VpnUiTheme(VpnTheme.NIGHT) {
                VpnRouterConnectingContent(false, Modifier.width(320.dp).height(height.dp)) {
                    VpnRouterHubStatusAndActions(RouterControlState(), {}, {}) {
                        VpnRouterHubManagementButtons(true, true, {}, {})
                    }
                }
            }
        }
    }
    private fun action(id: Int) = compose.onNode(hasText(context.getString(id), ignoreCase = true) and hasClickAction())


    @Test fun switchProfileConfirmationActionsShareTouchableHeightAndOneRow() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            VpnUiTheme(VpnTheme.NIGHT) {
                RouterConfirmationModal(R.string.router_choose_profile_title, R.string.router_switch_profile,
                    enabled = true, busy = false, onDismiss = {}, onConfirm = {}) {}
            }
        }
        fun action(id: Int) = compose.onNode(hasClickAction() and hasText(context.getString(id))).assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val cancel = action(R.string.vpn_cancel)
        val switch = action(R.string.router_switch_profile)
        assertEquals(cancel.top, switch.top, 0f)
        assertEquals(cancel.bottom, switch.bottom, 0f)
        // Equal weights may split an odd physical pixel between the two actions.
        assertEquals(cancel.width, switch.width, 1f)
        org.junit.Assert.assertTrue(cancel.right <= switch.left || switch.right <= cancel.left)
        org.junit.Assert.assertTrue(cancel.height >= with(compose.density) { 48.dp.roundToPx() })
    }

    @Test fun routerDiscoveryAndVpnChangesShowOneCenteredLineBelowTheArtwork() {
        val stages = mutableStateOf(RouterControlState(stage = RouterControlStage.CONNECTING))
        val discovering = mutableStateOf(true)
        val none = JsonArray(emptyList())
        val connected = RouterControlSnapshot(4L, JsonObject(emptyMap()), none, none, none, emptyList(), emptyList(), "selected", true)
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) {
            Box(Modifier.width(320.dp).height(580.dp)) {
                VpnRouterHub(state = stages.value, enabled = true, onSelect = {}, discovering = discovering.value, onProfileChoose = {},
                    onConnect = {}, onLocalTraffic = {}, management = {})
            }
        } }
        var statusSlot: androidx.compose.ui.geometry.Size? = null
        fun row(value: Int) {
            val resource = context.getString(value)
            val label = if (value == R.string.router_management_unavailable_title) {
                resource.uppercase(context.resources.configuration.locales[0])
            } else {
                resource
            }
            compose.onNodeWithText(context.getString(R.string.router_status_title)).assertDoesNotExist()
            compose.onAllNodes(hasText(label)).assertCountEquals(1)
            val bounds = compose.onNodeWithText(label).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            statusSlot?.let { expected -> assertEquals("Status slot must survive a change of label", expected, bounds.size) }
            statusSlot = bounds.size
            val artwork = compose.onNodeWithTag("router-management-vector").fetchSemanticsNode().boundsInRoot
            assertEquals(artwork.center.x, bounds.center.x, 1f)
            org.junit.Assert.assertTrue("art=$artwork, status=$bounds", bounds.top >= artwork.bottom &&
                bounds.top - artwork.bottom <= with(compose.density) { 16.dp.toPx() })
        }
        row(R.string.router_loader_connecting)
        val area = compose.onNodeWithTag("router-hub-connection-area", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val loader = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val caption = compose.onNodeWithText(context.getString(R.string.router_loader_data), ignoreCase = true, useUnmergedTree = true)
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue("spinner=$loader, caption=$caption", caption.top >= loader.bottom)
        assertEquals(area.center.y, (loader.top + caption.bottom) / 2f, 1.5f)
        assertEquals(area.center.x, loader.center.x, 1.5f)
        assertEquals(area.center.x, caption.center.x, 1.5f)
        compose.runOnIdle {
            discovering.value = false
            stages.value = RouterControlState(stage = RouterControlStage.OFFLINE, entryAccess = RouterManagementAccess.MOBILE)
        }
        row(R.string.router_management_unavailable_title)
        compose.onNodeWithText(context.getString(R.string.router_management_unavailable_mobile)).assertIsDisplayed()
        compose.runOnIdle { stages.value = RouterControlState(stage = RouterControlStage.CONNECTED, snapshot = connected) }
        row(R.string.router_status_connected)
        val art = compose.onNodeWithTag("router-management-vector").fetchSemanticsNode().boundsInRoot
        val status = compose.onNodeWithText(context.getString(R.string.router_status_connected)).fetchSemanticsNode().boundsInRoot
        val profile = compose.onNode(hasClickAction() and hasText(context.getString(R.string.router_status_profile))).fetchSemanticsNode().boundsInRoot
        assertEquals(status.top - art.bottom, profile.top - status.bottom, 1.2f)
        for (target in listOf(null, "selected")) {
            compose.runOnIdle { stages.value = stages.value.copy(vpnChange = RouterVpnChange(target, 5L)) }
            row(R.string.router_vpn_updating_status)
            compose.onNodeWithText(context.getString(R.string.router_loader_connecting)).assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.router_status_connected)).assertDoesNotExist()
        }
        compose.runOnIdle { stages.value = stages.value.copy(stage = RouterControlStage.OFFLINE) }
        row(R.string.router_management_unavailable_title)
        compose.onNodeWithText(context.getString(R.string.router_vpn_updating_status)).assertDoesNotExist()
    }

    @Test fun actionsStartEightDpAfterTheLastTableRow() {
        show(430)
        val last = action(R.string.router_status_location).fetchSemanticsNode().boundsInRoot
        val manage = action(R.string.router_review_router_vpn).fetchSemanticsNode().boundsInRoot
        val clients = action(R.string.router_review_vpn_clients).fetchSemanticsNode().boundsInRoot
        assertEquals(8f * density, manage.top - last.bottom, 1.2f)
        assertEquals(manage.top, clients.top, 1f)
    }

    @Test fun shortHubKeepsBothManagementActionsReachable() {
        show(150)
        action(R.string.router_review_vpn_clients).performScrollTo().assertIsDisplayed()
        action(R.string.router_review_router_vpn).assertIsDisplayed()
    }
}
