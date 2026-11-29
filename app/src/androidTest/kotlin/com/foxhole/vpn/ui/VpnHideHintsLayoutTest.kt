package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnSettings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class VpnHideHintsLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test fun topSettingHidesHelpButtonsAndReturnsTheHeaderSpace() {
        val hidden = mutableStateOf(false)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val title = R.string.router_updates_title
        val description = context.getString(R.string.router_help_open, context.getString(title))
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK, hideHints = hidden.value) {
                Column {
                    Box(Modifier.height(128.dp)) {
                        VpnSettingsDetailScreen(VpnSettingsDetail.HELP, VpnSettings(hideHints = hidden.value),
                            onSettings = {}, onHideHints = { hidden.value = it })
                    }
                    VpnRouterSheetContent(title, R.drawable.lin_settings, titleHelp = R.string.router_help_setup_pair,
                        scrollable = false) { Text("Content") }
                }
            }
        }
        val toggle = compose.onNode(androidx.compose.ui.test.hasContentDescription(context.getString(R.string.settings_hide_hints)) and hasClickAction())
        val help = compose.onNodeWithContentDescription(description)
        val heading = compose.onNode(hasText(context.getString(title)) and !hasClickAction())
        toggle.assertIsOff()
        val minimumTouchPx = 48 * context.resources.displayMetrics.density
        assertTrue(toggle.fetchSemanticsNode().boundsInRoot.height + 1 >= minimumTouchPx)
        help.assertExists()
        val before = heading.fetchSemanticsNode().boundsInRoot.width
        toggle.performClick().assertIsOn()
        help.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.vpn_help)).assertExists()
        assertTrue(heading.fetchSemanticsNode().boundsInRoot.width > before + 20)
        compose.onNodeWithText("Content").assertExists()
        toggle.performClick().assertIsOff()
        help.assertExists()
        assertEquals(before, heading.fetchSemanticsNode().boundsInRoot.width, 1f)
    }
}
