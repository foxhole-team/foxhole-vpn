package com.foxhole.vpn.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterControlState
import com.foxhole.vpn.ui.motion.SheetIconButton as IconButton

@Composable
internal fun RouterSavedPairingsAction(state: RouterControlState, enabled: Boolean, onClick: () -> Unit) {
    if (state.savedRouters.size > 2) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(
                painterResource(R.drawable.router_pairings),
                stringResource(R.string.router_saved_connections),
                Modifier.size(22.dp)
            )
        }
    }
}

@Composable
internal fun RouterSavedPairingsList(
    state: RouterControlState,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    state.savedRouters.forEach { router ->
        key(router.id) {
            val name = router.label ?: stringResource(R.string.router_review_saved_number, router.number)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).heightIn(min = 52.dp).clickable(enabled = enabled, role = Role.Button) {
                        onSelect(router.id)
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = router.id == state.selectedRouterId, onClick = null, enabled = enabled)
                    Column {
                        Text(
                            router.model ?: stringResource(R.string.router_saved_model_unknown),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(name, style = MaterialTheme.typography.bodySmall)
                    }
                }
                IconButton(onClick = { onRemove(router.id) }, enabled = enabled) {
                    Icon(
                        painterResource(R.drawable.lin_trash),
                        stringResource(R.string.router_pairing_remove) + " · " + name
                    )
                }
            }
        }
    }
}

internal fun RouterControlState.pairingsAvailable(searching: Boolean): Boolean =
    !searching && !busy && stage !in setOf(com.foxhole.vpn.router.RouterControlStage.LOADING, com.foxhole.vpn.router.RouterControlStage.CONNECTING)
