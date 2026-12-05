package com.foxhole.vpn.ui

import androidx.compose.ui.test.*
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnAppRouting
import com.foxhole.vpn.VpnTheme
import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VpnRoutingHelpAndroidTest {
    @get:Rule val compose = createComposeRule()
    @Test fun helpFollowsTheSelectedAppsOrAddressesSection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ui = VpnScenariosUiState()
        compose.setContent { VpnUiTheme(VpnTheme.DARK) {
            VpnBottomSheet(onDismiss = {}) {
                VpnScenariosSheet(VpnAppRouting(), true, false, ui, {}, {}, {})
            }
        } }
        val apps = context.getString(R.string.vpn_routing_view_applications)
        val websites = context.getString(R.string.vpn_routing_view_websites)
        val toggle = compose.onNodeWithTag("vpn-routing-view")
        toggle.assertContentDescriptionEquals("$apps / $websites").assertIsOff()
        toggle.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        fun helpLabel(title: Int) = context.getString(R.string.router_help_open, context.getString(title))
        compose.onNode(hasContentDescription(helpLabel(R.string.vpn_app_rules)) and
            hasAnySibling(hasTestTag("vpn-routing-view"))).performClick()
        compose.onNodeWithText(context.getString(R.string.site_routing_modes_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_mask_format)).assertDoesNotExist()
        Espresso.pressBack()
        toggle.performClick().assertIsOn()
        compose.onNode(hasContentDescription(helpLabel(R.string.vpn_web_rules)) and
            hasAnySibling(hasTestTag("vpn-routing-view"))).performClick()
        compose.onNodeWithText(context.getString(R.string.site_mask_format)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_mask_exact_example)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_routing_modes_title)).assertDoesNotExist()
    }

    @Test fun eitherHalfOfTheRoutingSwitchChangesTheDisplayedMode() {
        val ui = VpnScenariosUiState()
        val theme = mutableStateOf(VpnTheme.DARK)
        val busy = mutableStateOf(false)
        compose.setContent {
            VpnUiTheme(theme.value) {
                VpnScenariosSheet(VpnAppRouting(), true, busy.value, ui, {}, {}, {})
            }
        }
        val toggle = compose.onNodeWithTag("vpn-routing-view")
        val mark = compose.onNodeWithTag("vpn-routing-track", useUnmergedTree = true)
        for (mode in listOf(VpnTheme.DARK, VpnTheme.LIGHT, VpnTheme.NIGHT)) {
            compose.runOnIdle { theme.value = mode }
            toggle.assertIsOff()
            val first = mark.fetchSemanticsNode().boundsInRoot
            toggle.performTouchInput { click(center.copy(x = center.x * .5f)) }
            toggle.assertIsOn()
            compose.waitForIdle()
            assertTrue(mark.fetchSemanticsNode().boundsInRoot.left > first.left)
            toggle.performTouchInput { click(center.copy(x = center.x * 1.5f)) }
            toggle.assertIsOff()
        }
        compose.runOnIdle { busy.value = true }
        toggle.assertIsNotEnabled()

    }
    @Test fun longWebsiteExamplesUseVerticalRowsAtLargeFontScale() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { VpnUiTheme(VpnTheme.DARK) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(density.density, 2f)) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.width(320.dp)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())) { VpnWebsiteMaskHelp() }
            }
        } }
        val example = compose.onNodeWithText(context.getString(R.string.site_mask_exact_example)).fetchSemanticsNode().boundsInRoot
        val scope = compose.onNodeWithText(context.getString(R.string.site_mask_exact_scope)).fetchSemanticsNode().boundsInRoot
        org.junit.Assert.assertTrue(scope.top >= example.bottom)
        compose.onNodeWithText(context.getString(R.string.site_mask_range_example)).performScrollTo().assertIsDisplayed()
    }

    @Test fun inspectOnlyRouterHelpExplainsThatNoPackageWillBeInstalled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent { VpnUiTheme(VpnTheme.DARK) {
            VpnRouterHelpButton(R.string.help_router_title, R.string.router_help_setup_pair,
                canInstallRouter = false, canInspectRouter = true, actionLabelRes = R.string.help_router_open)
        } }
        compose.onNodeWithText(context.getString(R.string.help_router_open))
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(context.getString(R.string.help_router_install_unavailable)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.help_router_install_available)).assertDoesNotExist()
    }

}
