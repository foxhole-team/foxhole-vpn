package com.foxhole.vpn.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import org.junit.Rule
import org.junit.Test
import org.junit.Assume.assumeTrue

/** Run on a dedicated target with Android's active cellular transport and Wi-Fi disconnected. */
class RouterMobileNetworkAndroidTest {
    @get:Rule val compose = createComposeRule()
    @Test fun onlyAnUnpairedCellularEntrySuppressesManagementActions() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("mobileNetworkTest") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val paired = mutableStateOf(false)
        compose.setContent { VpnUiTheme(com.foxhole.vpn.VpnTheme.NIGHT) {
            if (rememberRouterMobileNetwork(!paired.value)) RouterCompactNotice(paired = false, message = R.string.router_unpaired_mobile)
            else androidx.compose.foundation.layout.Column {
                Text("normal-entry")
                VpnRouterAddAction(rememberRouterMobileNetwork(), enabled = true, onAdd = {})
            }
        } }
        compose.onNodeWithText(context.getString(R.string.router_unpaired_mobile)).assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
        compose.runOnIdle { paired.value = true }
        compose.onNodeWithText("normal-entry").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.router_review_add_router)).assertDoesNotExist()
    }
}
