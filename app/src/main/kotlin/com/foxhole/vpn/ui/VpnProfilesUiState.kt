package com.foxhole.vpn.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

internal class VpnProfilesUiState {
    var expandedProfile by mutableStateOf<String?>(null)
    val listState = LazyListState()
}
