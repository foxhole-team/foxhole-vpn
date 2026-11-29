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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.luminance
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
        val switch = compose.onNodeWithContentDescription("$apps / $websites")
        val track = compose.onNodeWithTag("vpn-routing-track", useUnmergedTree = true).assertHeightIsEqualTo(24.dp)
        val outer = compose.onNodeWithTag("vpn-routing-view", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(track.fetchSemanticsNode().boundsInRoot.center.x > outer.center.x)
        fun checkInset(web: Boolean) {
            val node = track.fetchSemanticsNode()
            val screen = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            try {
                val inset = with(compose.density) { 1.5.dp.toPx().toInt() }
                val inside = with(compose.density) { 3.5.dp.toPx().toInt() }
                val y = node.positionOnScreen.y.roundToInt() + node.size.height / 2
                fun light(offset: Int): Float {
                    val x = node.positionOnScreen.x.roundToInt() + if (web) node.size.width - 1 - offset else offset
                    return Color(screen.getPixel(x, y)).luminance()
                }
                assertTrue(light(inside) > light(inset) + 0.2f)
            } finally {
                screen.recycle()
            }
        }
        checkInset(false)
        switch.assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp).assertIsOff()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, apps))
        fun helpLabel(title: Int) = context.getString(R.string.router_help_open, context.getString(title))
        compose.onNode(hasContentDescription(helpLabel(R.string.vpn_app_rules)) and
            hasAnySibling(hasTestTag("vpn-routing-view"))).performClick()
        compose.onNodeWithText(context.getString(R.string.site_routing_modes_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_mask_format)).assertDoesNotExist()
        Espresso.pressBack()
        switch.performClick().assertIsOn()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, websites))
        compose.waitForIdle()
        checkInset(true)
        compose.onNode(hasContentDescription(helpLabel(R.string.vpn_web_rules)) and
            hasAnySibling(hasTestTag("vpn-routing-view"))).performClick()
        compose.onNodeWithText(context.getString(R.string.site_mask_format)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_mask_exact_example)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.site_routing_modes_title)).assertDoesNotExist()
    }

    @Test fun everyTapAcrossTheTrackSwitchesOnceAndKeepsItsOutlineInBothThemes() {
        val theme = mutableStateOf(VpnTheme.DARK)
        val busy = mutableStateOf(false)
        val ui = VpnScenariosUiState()
        var haptics = 0
        val feedback = object : androidx.compose.ui.hapticfeedback.HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: androidx.compose.ui.hapticfeedback.HapticFeedbackType) { haptics++ }
        }
        compose.setContent { VpnUiTheme(theme.value) {
            VpnBottomSheet(onDismiss = {}) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalHapticFeedback provides feedback) {
                    VpnScenariosSheet(VpnAppRouting(), true, busy.value, ui, {}, {}, {})
                }
            }
        } }
        val track = compose.onNodeWithTag("vpn-routing-track", useUnmergedTree = true)
            .assertWidthIsEqualTo(56.dp).assertHeightIsEqualTo(24.dp)
        val switch = compose.onNodeWithTag("vpn-routing-view").assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        fun checkOutline(mode: VpnTheme) {
            val expected = (if (mode == VpnTheme.NIGHT) Color.White else vpnColorsFor(mode, systemDark = true).border).toArgb()
            // PixelCopy captures the actual dialog surface in its own coordinate space.
            val pixels = track.captureToImage().toPixelMap()
            val x = pixels.width / 2
            val stroke = with(compose.density) { 1.dp.roundToPx() }.coerceAtLeast(1)
            for (top in listOf(true, false)) {
                val edge = (0 until stroke).map { offset ->
                    pixels[x, if (top) offset else pixels.height - 1 - offset].toArgb()
                }
                assertTrue("Track border $mode web=${ui.webView} top=$top expected=${expected.toUInt().toString(16)} " +
                    "pixels=${edge.map { it.toUInt().toString(16) }}", expected in edge)
            }
        }
        var expectedPulses = 0
        fun tapAndCheck(xFraction: Float, yFraction: Float, websites: Boolean) {
            var point = Offset.Zero
            track.performTouchInput {
                point = Offset((width - 1) * xFraction, (height - 1) * yFraction)
                click(point)
            }
            if (websites) switch.assertIsOn() else switch.assertIsOff()
            expectedPulses++
            compose.runOnIdle {
                org.junit.Assert.assertEquals("View after tap at $point", websites, ui.webView)
                org.junit.Assert.assertEquals("Haptic requests after tap at $point", expectedPulses, haptics)
            }
        }
        for (mode in listOf(VpnTheme.DARK, VpnTheme.NIGHT)) {
            compose.runOnIdle { theme.value = mode }
            checkOutline(mode)
            tapAndCheck(.003f, .5f, true)
            checkOutline(mode)
            tapAndCheck(.003f, .5f, false)
        }
        for ((x, y) in listOf(.25f to .5f, .5f to .5f, .75f to .5f, .99f to .5f, .5f to .01f, .5f to .86f)) {
            tapAndCheck(x, y, true)
            tapAndCheck(x, y, false)
        }
        compose.runOnIdle { busy.value = true }
        switch.assertIsNotEnabled()
        track.performTouchInput { click(center) }
        switch.assertIsOff()
        compose.runOnIdle { org.junit.Assert.assertEquals(expectedPulses, haptics) }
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
