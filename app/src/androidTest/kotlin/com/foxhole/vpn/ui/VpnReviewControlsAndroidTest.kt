package com.foxhole.vpn.ui

import androidx.compose.material3.ButtonColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.router.RouterBetaNoticePreferences
import com.foxhole.vpn.updates.VpnDataUpdatePhase
import com.foxhole.vpn.updates.VpnDataUpdateState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class VpnReviewControlsAndroidTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun helpMatchesTheSettingsRowTitleAndFilledNightActionsAreWhite() {
        var expected = TextUnit.Unspecified
        var palette: ButtonColors? = null
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) {
            val font = MaterialTheme.typography.bodyLarge.fontSize
            val current = vpnNeutralButtonColors()
            SideEffect { expected = font; palette = current }
            VpnHelpContent()
        } }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(context.getString(R.string.vpn_help_add_title), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals(expected, layouts.single().layoutInput.style.fontSize)
        assertEquals(Color.White, palette?.containerColor)
        assertEquals(Color.Black, palette?.contentColor)
    }

    @Test fun betaContinueWorksIndependentlyOfTheOptOutCheckbox() {
        var count = 0
        val prefs = RouterBetaNoticePreferences(context)
        val original = prefs.isSuppressed()
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) { VpnRouterBetaNoticeFooter(prefs) { count++ } } }
        compose.onNodeWithText(context.getString(R.string.router_discovery_continue)).assertIsDisplayed().performClick()
        assertEquals(1, count); assertEquals(original, prefs.isSuppressed())
    }

    @Test fun failedBackgroundCheckUsesTheOrdinaryTransientNotice() {
        val flow = MutableStateFlow(VpnDataUpdateState())
        val gate = BackgroundErrorNoticeGate()
        var notices: VpnNoticeState? = null
        compose.setContent { VpnUiTheme(VpnTheme.NIGHT) { VpnNoticeScope {
            notices = LocalVpnNotices.current
            VpnBackgroundUpdateErrorNotice(flow, VpnSettings(), gate)
            VpnNoticeWindow()
        } } }
        compose.runOnIdle { flow.value = VpnDataUpdateState(VpnDataUpdatePhase.ERROR, failureSequence = 1) }
        compose.waitUntil(5_000) { notices?.current?.text == context.getString(R.string.vpn_background_update_failure) }
        compose.runOnIdle { assertEquals(true, notices?.current?.error); assertEquals(false, notices?.current?.persistent) }
    }
}
