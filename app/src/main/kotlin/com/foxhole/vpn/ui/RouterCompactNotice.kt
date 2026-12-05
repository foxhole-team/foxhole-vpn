package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlStage
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.router.RouterManagementAccess
import com.foxhole.vpn.router.RouterWizardError

internal fun RouterControlState.compactAccessMessage(): Int? = when {
    managementAccessMobile -> R.string.router_management_unavailable_mobile
    managementAccessBlockedByVpn || (stage == RouterControlStage.OFFLINE && error == RouterWizardError.VPN_ACTIVE) ->
        R.string.router_management_unavailable_vpn
    stage == RouterControlStage.OFFLINE && entryAccess == RouterManagementAccess.LOCAL &&
        error in setOf(null, RouterWizardError.NETWORK, RouterWizardError.UNAVAILABLE) ->
        R.string.router_management_unavailable_title
    stage == RouterControlStage.OFFLINE && entryAccess == RouterManagementAccess.REMOTE ->
        R.string.router_management_unavailable_home_network
    preferences != null && (
        entryAccess == RouterManagementAccess.UNAVAILABLE ||
            stage == RouterControlStage.OFFLINE && error in setOf(
                null,
                RouterWizardError.NETWORK,
                RouterWizardError.UNAVAILABLE,
                RouterWizardError.WIFI,
                RouterWizardError.HOME_VPN
            )
        ) ->
        if (error == RouterWizardError.HOME_VPN) R.string.vpn_router_error_home_vpn else R.string.router_management_unavailable_home_network
    else -> null
}

@Composable
internal fun RouterCompactNotice(
    paired: Boolean,
    @androidx.annotation.StringRes message: Int,
    onRetry: (() -> Unit)? = null,
    selector: @Composable () -> Unit = {}
) {
    val mobile = message == R.string.router_management_unavailable_mobile || message == R.string.router_unpaired_mobile
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (mobile) 8.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!mobile) selector()
        com.foxhole.vpn.router.scene.RouterScene(
            if (mobile) "MOBILE" else "OFFLINE",
            null,
            null,
            null,
            Modifier.fillMaxWidth().height(if (mobile) 118.dp else 160.dp)
        )
        val networkStatus = message in setOf(
            R.string.router_management_unavailable_home_network,
            R.string.router_management_unavailable_mobile,
            R.string.router_management_unavailable_title
        )
        if (paired && !mobile) {
            RouterHubStatusLine(
                if (networkStatus) message else R.string.router_management_unavailable_title
            )
        }
        RouterNoticeAction(mobile, paired, onRetry)
        if (mobile || !paired || !networkStatus) {
            Text(
                stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RouterNoticeAction(mobile: Boolean, paired: Boolean, onRetry: (() -> Unit)?) {
    if (onRetry != null) {
        com.foxhole.vpn.ui.motion.SheetIconButton(onClick = onRetry, modifier = Modifier.size(48.dp)) {
            Icon(
                painterResource(R.drawable.lin_refresh),
                stringResource(R.string.vpn_refresh),
                Modifier.size(24.dp)
            )
        }
    } else if (!mobile) {
        Icon(
            painterResource(if (paired) R.drawable.lin_info else R.drawable.router_cellular_antenna),
            null,
            Modifier.size(if (paired) 36.dp else 24.dp)
        )
    }
}
