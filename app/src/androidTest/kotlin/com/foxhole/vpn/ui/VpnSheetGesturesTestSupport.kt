package com.foxhole.vpn.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.R

internal fun ComposeTestRule.swipeVpnSheetHandle() {
    val label = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.vpn_sheet_handle)
    val handles = onAllNodesWithContentDescription(label)
    val last = handles.fetchSemanticsNodes().lastIndex
    val distance = with(density) { 300.dp.toPx() }
    handles[last].performTouchInput { swipe(center, center + Offset(0f, distance), 100) }
}
