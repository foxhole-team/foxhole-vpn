package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnProfileSummary
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VpnBottomSheetAndroidTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun scrolledBodyKeepsTheEntireFirstDragAndTheNextDragFromTheTopDismisses() {
        val visible = mutableStateOf(true)
        lateinit var scroll: ScrollState
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                if (visible.value) VpnBottomSheet(onDismiss = { visible.value = false }) {
                    scroll = rememberScrollState(40)
                    Column(Modifier.fillMaxWidth().height(300.dp).testTag("body").vpnSheetVerticalScroll(scroll)) {
                        repeat(24) { Text("Row $it", Modifier.height(48.dp)) }
                    }
                }
            }
        }
        val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.vpn_sheet_handle)
        val handle = compose.onNodeWithContentDescription(label)
        val before = handle.fetchSemanticsNode().positionOnScreen.y
        val body = compose.onNodeWithTag("body")
        compose.runOnIdle { assertTrue(scroll.canScrollBackward) }
        body.performTouchInput {
            down(Offset(width * .5f, height * .1f))
            moveBy(Offset(0f, height * .35f))
            moveBy(Offset(0f, height * .45f))
        }
        compose.runOnIdle { assertEquals(0, scroll.value) }
        assertEquals(before, handle.fetchSemanticsNode().positionOnScreen.y, 1f)
        body.performTouchInput { up() }
        compose.runOnIdle { assertTrue(visible.value) }
        body.performTouchInput { swipe(Offset(width * .5f, height * .1f), Offset(width * .5f, height * .95f), 100) }
        compose.runOnIdle { assertFalse(visible.value) }
    }

    @Test
    fun profileMenuFitsLongNamesBeyondItsAnchorAndStaysInsideANarrowWindow() {
        val longName = "Long profile name with several words"
        var selected = ""
        compose.setContent {
            val actual = LocalWindowInfo.current
            val widthPx = with(LocalDensity.current) { 220.dp.roundToPx() }
            val narrow = remember(actual, widthPx) { object : WindowInfo by actual {
                override val containerSize: IntSize get() = IntSize(widthPx, actual.containerSize.height)
            } }
            CompositionLocalProvider(LocalWindowInfo provides narrow) {
                VpnUiTheme(VpnTheme.DARK) {
                    Box(Modifier.fillMaxWidth().testTag("window"), contentAlignment = Alignment.CenterEnd) {
                        VpnRouterProfileDropdown(listOf(VpnProfileSummary("one", "P", "VLESS"),
                            VpnProfileSummary("two", longName, "VLESS")), "one", true) { selected = it.orEmpty() }
                    }
                }
            }
        }
        val window = compose.onNodeWithTag("window").fetchSemanticsNode()
        val anchor = compose.onNodeWithTag("vpn-router-profile-anchor")
        val anchorWidth = anchor.fetchSemanticsNode().size.width
        anchor.performClick()
        val menu = compose.onNodeWithTag("vpn-router-profile-menu").fetchSemanticsNode()
        val marginPx = with(compose.density) { 16.dp.roundToPx() }
        val narrowWindowPx = with(compose.density) { 220.dp.roundToPx() }
        val availablePx = narrowWindowPx - 2 * marginPx
        val left = menu.positionOnScreen.x
        val right = left + menu.size.width
        val bounds = "menu=[$left, $right] width=${menu.size.width}, anchor=$anchorWidth, narrow window=$narrowWindowPx, margin=$marginPx"
        assertTrue(bounds, menu.size.width > anchorWidth)
        assertTrue(bounds, menu.size.width <= availablePx)
        assertTrue(bounds, left >= window.positionOnScreen.x + marginPx - 1f)
        assertTrue(bounds, right <= window.positionOnScreen.x + window.size.width - marginPx + 1f)
        compose.onNodeWithText(longName).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("two", selected) }
    }

    @Test
    fun pageChangesStayAlignedAndARapidBackFinishesWithoutLeavingOldContent() {
        val navigation = VpnSheetNavigation().apply { open(VpnSheetPage.Settings) }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                Column(Modifier.width(360.dp)) {
                    VpnSheetPageTransition(requireNotNull(navigation.current)) { entry ->
                        val settings = entry.page == VpnSheetPage.Settings
                        Text(if (settings) "Owned settings" else "Owned profiles",
                            Modifier.fillMaxWidth().height(if (settings) 100.dp else 200.dp))
                    }
                }
            }
        }
        val left = compose.onNodeWithText("Owned settings").fetchSemanticsNode().boundsInRoot.left
        compose.runOnIdle { navigation.push(VpnSheetPage.Profiles) }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeBy(64)
        assertEquals(left, compose.onNodeWithText("Owned profiles").fetchSemanticsNode().boundsInRoot.left, 1f)
        compose.runOnIdle { assertTrue(navigation.back(requireNotNull(navigation.current).id)) }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val restored = compose.onNodeWithText("Owned settings").assertIsDisplayed().fetchSemanticsNode()
        assertEquals(with(compose.density) { 100.dp.roundToPx() }, restored.size.height)
        compose.onNodeWithText("Owned profiles").assertDoesNotExist()
    }

    @Test
    fun openingCanBeDismissedBeforeItSettlesAndReopened() {
        val visible = mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                if (visible.value) VpnBottomSheet(onDismiss = { visible.value = false }) {
                    Text("Owned sheet", Modifier.fillMaxWidth().height(600.dp))
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
            .performSemanticsAction(SemanticsActions.Dismiss) { it() }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertFalse(visible.value) }
        compose.onNodeWithText("Owned sheet").assertDoesNotExist()

        compose.runOnIdle { visible.value = true }
        val reopened = compose.onNodeWithText("Owned sheet")
        // The new Dialog's anchors need Android layout between test-clock frames.
        compose.waitUntil(5_000) {
            compose.mainClock.advanceTimeByFrame()
            compose.waitForIdle()
            reopened.isDisplayed()
        }
        reopened.assertIsDisplayed()
        compose.runOnIdle { assertTrue(visible.value) }
    }

    @Test
    fun downwardDragDismissesTallSheetWithoutAnIntermediateAnchor() {
        val visible = mutableStateOf(true)
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                if (visible.value) VpnBottomSheet(onDismiss = { visible.value = false }) {
                    Text("Owned sheet", Modifier.fillMaxWidth().height(600.dp))
                }
            }
        }
        compose.onNodeWithText("Owned sheet").assertIsDisplayed()
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).performTouchInput {
            swipe(Offset(width * .5f, height * .1f), Offset(width * .5f, height * .95f), 100)
        }
        compose.runOnIdle { assertFalse(visible.value) }
        compose.onNodeWithText("Owned sheet").assertDoesNotExist()
    }

    @Test
    fun downwardHandleGestureDismissesNestedContentWhileSystemBackNavigates() {
        val visible = mutableStateOf(true)
        var backCalls = 0
        compose.setContent {
            VpnUiTheme(VpnTheme.DARK) {
                if (visible.value) VpnBottomSheet(onDismiss = { visible.value = false }, onBack = { backCalls++ }) {
                    Text("Owned nested sheet", Modifier.fillMaxWidth().height(600.dp))
                }
            }
        }
        compose.onNodeWithText(InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.vpn_close)).assertDoesNotExist()
        androidx.test.espresso.Espresso.pressBack()
        compose.runOnIdle { assertTrue(visible.value); assertEquals(1, backCalls) }
        compose.swipeVpnSheetHandle()
        compose.runOnIdle { assertFalse(visible.value); assertEquals(1, backCalls) }
    }
}
