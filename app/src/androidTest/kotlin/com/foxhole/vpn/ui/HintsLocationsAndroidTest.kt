package com.foxhole.vpn.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnLicenseState
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnUpdateNoticeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class HintsLocationsAndroidTest {
    @get:Rule val compose = createComposeRule()

    @Test fun whatsNewAndHelpShareTheSavedChoiceWithoutAcknowledgingTheNotice() {
        val page = mutableStateOf(0)
        val hidden = mutableStateOf(VpnSettings().hideHints)
        var acknowledged = false
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.settings_hide_hints)
        compose.setContent {
            val settings = VpnSettings(hideHints = hidden.value)
            VpnUiTheme(VpnTheme.NIGHT, hideHints = hidden.value) {
                when (page.value) {
                    0 -> VpnSettingsScreen(onSettingsDetail = { page.value = 1 })
                    1 -> VpnSettingsDetailScreen(VpnSettingsDetail.HELP, settings, busy = true, onSettings = { hidden.value = it.hideHints })
                    else -> VpnAppStartup(VpnLicenseState(loaded = true, accepted = true), VpnUpdateNoticeState(loaded = true),
                        onAcceptLicense = {}, onAcknowledgeNotice = { acknowledged = true }, onClose = {}, hideHints = hidden.value, onHideHints = { hidden.value = it }) { Text("Home") }
                }
            }
        }
        fun toggle() = compose.onNode(hasContentDescription(label) and isToggleable())
        compose.onNodeWithText(label).assertDoesNotExist()
        toggle().assertDoesNotExist()
        compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.vpn_help))
            .performScrollTo().performClick()
        compose.onNodeWithContentDescription(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.vpn_working)).assertDoesNotExist()
        toggle().assertIsOn().performClick().assertIsOff()
        compose.runOnIdle { page.value = 2 }
        val notes = compose.onNodeWithTag("vpn-release-notes-card").getUnclippedBoundsInRoot()
        val noticeSwitch = compose.onNode(hasText(InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.vpn_notice_hide_app_hints)) and isToggleable())
        noticeSwitch.performScrollTo().assertIsDisplayed()
        val control = noticeSwitch.getUnclippedBoundsInRoot()
        assertEquals(notes.left, control.left)
        assertEquals(notes.right, control.right)
        noticeSwitch.assertIsOff().performClick().assertIsOn()
        compose.runOnIdle { assertFalse(acknowledged); page.value = 1 }
        toggle().assertIsOn()
    }
}
