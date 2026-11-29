package com.foxhole.vpn.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes

internal data class VpnHelpTopic(
    val id: String,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
    val blocks: List<HelpBlock>
)
