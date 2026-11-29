package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.DeviceLocationStatus
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnDeviceLocation
import com.foxhole.vpn.VpnLocation
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VpnGlobeRestorationAndroidTest {
    @get:Rule
    val compose = createComposeRule()

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun coldArrivalTicksOnceAcrossRecreatedHomeContent() {
        val entrance = GlobeEntranceGate()
        val generation = mutableIntStateOf(0)
        val ticks = mutableListOf<HapticFeedbackType>()
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks += hapticFeedbackType
            }
        }
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                    key(generation.intValue) {
                        VpnPlanet(GlobeRoute(null, null), false, null, null, entrance = entrance)
                    }
                }
            }
        }
        compose.waitUntil(8_000) { HapticFeedbackType.VirtualKey in ticks }
        compose.runOnIdle { generation.intValue++ }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals(listOf(HapticFeedbackType.VirtualKey), ticks.toList()) }
    }

    @Test
    fun coldFlightStartsOnVisibleHomeWithNoLocation() {
        val entrance = GlobeEntranceGate()
        val visible = mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                VpnPlanet(GlobeRoute(null, null), false, null, null, entrance = entrance,
                    homeVisible = visible.value)
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        compose.runOnIdle { assertTrue(entrance.isPending()); visible.value = true }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(80)
        compose.runOnIdle { assertFalse(entrance.isPending()) }
        compose.mainClock.autoAdvance = true
        compose.waitUntil(8_000) { !entrance.isPending() }
    }

    @Test
    fun newlyValidatedExitDuringColdArrivalConfirmsExactlyOnce() {
        val entrance = GlobeEntranceGate()
        val exit = mutableStateOf<VpnLocation?>(null)
        val claims = mutableListOf<Long>()
        val ticks = mutableListOf<HapticFeedbackType>()
        val feedback = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { ticks += hapticFeedbackType }
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides feedback) {
                VpnUiTheme(VpnTheme.DARK) {
                    val server = exit.value
                    val route = GlobeRoute(GlobeCoordinates.from(Device.latitude, Device.longitude),
                        GlobeCoordinates.from(server?.latitude, server?.longitude))
                    VpnPlanet(route, server != null, Device, server, entrance = entrance,
                        connectionId = server?.let { 23L }, claimConnectionCue = { claims += it; true })
                }
            }
        }
        compose.waitUntil(8_000) {
            compose.mainClock.advanceTimeByFrame()
            !entrance.isPending()
        }
        compose.runOnIdle { exit.value = VpnLocation("DE", "Exit", "Germany", "203.0.113.8", 52.0, 13.0) }
        compose.mainClock.advanceTimeBy(3_000)
        compose.runOnIdle {
            assertEquals(listOf(23L), claims)
            assertEquals(listOf(HapticFeedbackType.Confirm), ticks)
        }
    }

    @Test
    fun manualOrientationAndDismissedIntroSurviveSavedStateRestoration() {
        val restoration = StateRestorationTester(compose)
        val state = mutableStateOf(readyState())
        restoration.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                VpnHome(
                    state.value,
                    onPrimary = { throw AssertionError("Unexpected VPN command") },
                    onProfiles = { throw AssertionError("Unexpected profile picker") },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        awaitGlobeReady()
        val globe = compose.onNodeWithContentDescription(text(R.string.vpn_globe))
        compose.onNodeWithText(Device.city).assertIsDisplayed()
        globe.performClick()
        awaitGlobeReady()
        compose.onNodeWithText(Device.city).assertDoesNotExist()
        val initial = globe.captureToImage().asAndroidBitmap()
        globe.performTouchInput {
            swipe(Offset(width * .4f, height * .55f), Offset(width * .65f, height * .6f), 300L)
        }
        awaitGlobeReady()
        compose.onNodeWithText(Device.city).assertDoesNotExist()
        val moved = globe.captureToImage().asAndroidBitmap()
        assertFalse(initial.sameAs(moved))

        restoration.emulateSavedInstanceStateRestore()
        awaitGlobeReady()

        compose.onNodeWithText(Device.city).assertDoesNotExist()
        assertTrue("manual globe orientation must survive restoration", moved.sameAs(globe.captureToImage().asAndroidBitmap()))
    }

    @Test
    fun routeChangeCancelsFingerDownWithoutSynthesizingATapOrRecentering() {
        val state = mutableStateOf(readyState())
        show(state)
        awaitGlobeReady()
        val globe = compose.onNodeWithContentDescription(text(R.string.vpn_globe))
        globe.performClick()
        awaitGlobeReady()
        val actions = globe.fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle {
            assertTrue(actions.single { it.label == text(R.string.vpn_globe_right) }.action())
        }
        awaitGlobeReady()
        compose.onNodeWithText(Device.city).assertDoesNotExist()
        val before = globe.captureToImage().asAndroidBitmap()

        globe.performTouchInput { down(Offset(width * .35f, height * .5f)) }
        compose.runOnIdle {
            val current = state.value.deviceLocation
            // Change the route key without changing its float geometry, isolating a phantom recenter.
            state.value = state.value.copy(
                deviceLocation = current.copy(
                    location = requireNotNull(current.location).copy(longitude = requireNotNull(Device.longitude) + 1e-9),
                ),
            )
        }
        compose.waitForIdle()
        globe.performTouchInput { up() }
        awaitGlobeReady()

        compose.onNodeWithText(Device.city).assertDoesNotExist()
        assertTrue("a cancelled finger-down is not a request to center the globe", before.sameAs(globe.captureToImage().asAndroidBitmap()))
    }

    private fun show(state: MutableState<VpnUiState>) {
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                VpnHome(
                    state.value,
                    onPrimary = { throw AssertionError("Unexpected VPN command") },
                    onProfiles = { throw AssertionError("Unexpected profile picker") },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    private fun awaitGlobeReady() {
        val globe = compose.onNodeWithContentDescription(text(R.string.vpn_globe))
        compose.waitUntil(5_000) {
            !globe.fetchSemanticsNode().config.contains(SemanticsProperties.StateDescription)
        }
        compose.waitForIdle()
    }

    private fun text(id: Int): String = context.getString(id)

    private fun readyState() = VpnUiState(
        isReady = true,
        profiles = listOf(Profile),
        selectedProfileId = Profile.id,
        deviceLocation = VpnDeviceLocation(Device, DeviceLocationStatus.CURRENT),
    )

    private companion object {
        val Profile = VpnProfileSummary("owned-restoration-profile", "Owned profile", "VLESS")
        val Device = VpnLocation("AU", "Owned device city", "Owned country", "192.0.2.8", -33.0, 151.0)
    }
}
