package com.foxhole.vpn.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.VpnPhase
import com.foxhole.vpn.VpnTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VpnConnectionPressHapticsAndroidTest {
    @get:Rule val compose = createComposeRule()
    private val events = mutableListOf<HapticFeedbackType>()
    private val feedback = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { events += hapticFeedbackType }
    }

    @Test fun routerPrimarySendsOneClickForTouchAndAccessibilityAndNoneWhenDisabled() {
        val enabled = mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                VpnUiTheme(VpnTheme.DARK) {
                    RouterPrimaryActionButton("QA", { clicks++ }, Modifier.testTag("primary"), enabled = enabled.value)
                }
            }
        }
        val button = compose.onNodeWithTag("primary")
        button.assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertTrue(events.isEmpty()); assertEquals(0, clicks); enabled.value = true }
        button.performTouchInput { click() }
        button.performClick()
        compose.runOnIdle { assertEquals(List(2) { HapticFeedbackType.VirtualKey }, events); assertEquals(2, clicks) }
    }

    @Test fun homeStartStopAndConfirmedStopHaveDistinctCues() {
        val ready = VpnUiState(isReady = true, profiles = listOf(VpnProfileSummary("qa", "QA", "VLESS")), selectedProfileId = "qa")
        val state = mutableStateOf(VpnUiState())
        var clicks = 0
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                VpnUiTheme(VpnTheme.DARK) {
                    VpnHome(state.value, onPrimary = { rememberStop ->
                        clicks++
                        state.value.connectionId?.takeIf { state.value.isConnected }?.let(rememberStop)
                    }, onProfiles = {}, claimConnectionCue = { false }, homeVisible = false)
                }
            }
        }
        val power = compose.onNodeWithTag("vpn-home-primary")
        power.assertIsNotEnabled().performTouchInput { click() }
        compose.runOnIdle { assertTrue(events.isEmpty()); assertEquals(0, clicks); state.value = ready }
        power.performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.VirtualKey), events)
            state.value = ready.copy(phase = VpnPhase.CONNECTED, hasOwnedTunnel = true, connectionId = 11L)
        }
        power.performClick()
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.VirtualKey, HapticFeedbackType.VirtualKey), events)
            assertEquals(2, clicks)
            state.value = ready
        }
        compose.waitUntil(5_000) { HapticFeedbackType.Confirm in events }
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.VirtualKey, HapticFeedbackType.VirtualKey, HapticFeedbackType.Confirm), events)
        }
    }
}
