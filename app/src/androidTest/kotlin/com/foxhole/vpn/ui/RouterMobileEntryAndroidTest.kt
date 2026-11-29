package com.foxhole.vpn.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterManagementAccess
import org.junit.Rule
import org.junit.Test

class RouterMobileEntryAndroidTest {
    @get:Rule val compose = createComposeRule()
    private fun assertUnavailableRow(status: Int) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val title = hasText(context.getString(R.string.router_status_title))
        val value = hasText(context.getString(status).uppercase(context.resources.configuration.locales[0]))
        compose.onNode(title).assertDoesNotExist()
        compose.onNode(value).assertIsDisplayed()
        compose.onAllNodes(value).assertCountEquals(1)
    }
    @Test fun pairedMobilePanelWrapsItsContentAndKeepsRouterActionsOffScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { VpnUiTheme(com.foxhole.vpn.VpnTheme.NIGHT) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("compact-cellular")) {
                RouterCompactNotice(paired = true, message = R.string.router_management_unavailable_mobile)
            }
        } }
        assertUnavailableRow(R.string.router_management_unavailable_mobile)
        compose.onNodeWithText(context.getString(R.string.router_management_unavailable_title), ignoreCase = true).assertDoesNotExist()
        val height = compose.onNodeWithTag("compact-cellular").fetchSemanticsNode().boundsInRoot.height / compose.density.density
        org.junit.Assert.assertTrue("Cellular notice height was $height dp", height in 160f..300f)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test fun activeVpnBlockShowsOnlyTheCompactUnavailableNotice() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val blocked = RouterControlState(stage = RouterControlStage.OFFLINE, entryAccess = RouterManagementAccess.VPN_ACTIVE)
        val remote = blocked.copy(entryAccess = RouterManagementAccess.REMOTE)
        org.junit.Assert.assertNull(remote.copy(stage = RouterControlStage.CONNECTED).compactAccessMessage())
        org.junit.Assert.assertEquals(R.string.router_management_unavailable_home_network, remote.compactAccessMessage())
        compose.setContent { VpnUiTheme(com.foxhole.vpn.VpnTheme.NIGHT) { VpnBottomSheet(onDismiss = {}) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.testTag("compact-vpn-block")) {
                RouterCompactNotice(paired = true, message = requireNotNull(blocked.compactAccessMessage()))
            }
        } } }
        assertUnavailableRow(R.string.router_management_unavailable_title)
        compose.onNodeWithText(context.getString(R.string.router_management_unavailable_vpn)).assertIsDisplayed()
        val height = compose.onNodeWithTag("compact-vpn-block").fetchSemanticsNode().boundsInRoot.height / compose.density.density
        org.junit.Assert.assertTrue("Blocked VPN notice height was $height dp", height in 160f..300f)
    }

    @Test fun unpairedCellularShowsOnlyTheWifiInstructionAndNoAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { VpnUiTheme(com.foxhole.vpn.VpnTheme.NIGHT) { RouterCompactNotice(paired = false, message = R.string.router_unpaired_mobile) } }
        compose.onNodeWithText(context.getString(R.string.router_unpaired_mobile)).assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }
}
