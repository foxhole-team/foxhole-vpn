package com.foxhole.vpn.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.ui.vpnBrandLabel
import com.foxhole.vpn.ui.vpnBrandTitleStyle
import com.foxhole.vpn.ui.vpnCapitalCentered

@Composable
internal fun WelcomeBrand(modifier: Modifier = Modifier) {
    val name = vpnBrandLabel()
    val style = vpnBrandTitleStyle()
    Row(
        modifier.heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Image(
            com.foxhole.vpn.ui.launcher.foxCoatPainter(),
            null,
            Modifier.size(30.dp)
        )
        Text(
            name,
            Modifier.vpnCapitalCentered(style, name.text),
            style = style,
            color = com.foxhole.vpn.ui.LocalVpnColors.current.foreground
        )
    }
}
