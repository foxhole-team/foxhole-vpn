package com.foxhole.vpn.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class VpnScenariosUiState {
    val listState = LazyListState()
    val webListState = LazyListState()
    var webView by mutableStateOf(false)
}
