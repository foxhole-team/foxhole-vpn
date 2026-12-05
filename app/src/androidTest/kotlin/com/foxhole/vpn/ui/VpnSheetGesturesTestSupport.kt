package com.foxhole.vpn.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp

internal fun ComposeTestRule.swipeVpnSheetFromTop() {
    val sheets = onAllNodesWithTag(VPN_SHEET_SURFACE_TAG)
    val last = sheets.fetchSemanticsNodes().lastIndex
    val distance = with(density) { 300.dp.toPx() }
    sheets[last].performTouchInput {
        val start = Offset(center.x, 4.dp.toPx())
        swipe(start, start + Offset(0f, distance), 100)
    }
}
