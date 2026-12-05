package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnLicenseState
import com.foxhole.vpn.VpnUpdateNoticeState

@Composable
internal fun VpnAppStartup(
    license: VpnLicenseState,
    notice: VpnUpdateNoticeState,
    onAcceptLicense: (Boolean) -> Unit,
    onAcknowledgeNotice: () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    VpnLicenseGate(license, onAcceptLicense, onClose) {
        content()
        if (notice.loaded && !notice.acknowledged) {
            key(notice.retryGeneration) {
                VpnUpdateNoticeSheet(
                    notice.saving,
                    notice.storageError,
                    onDismiss = onAcknowledgeNotice,
                )
            }
        }
    }
}

@Composable
private fun VpnUpdateNoticeSheet(
    saving: Boolean,
    storageError: Boolean,
    onDismiss: () -> Unit,
) {
    VpnBottomSheet(onDismiss = { if (!saving) onDismiss() }, gesturesEnabled = !saving) {
        Column(
            Modifier.fillMaxWidth().vpnSheetVerticalScroll()
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.lin_refresh), null, Modifier.size(22.dp))
                VpnToolbarTitle(
                    stringResource(R.string.vpn_release_notes_title).uppercase(java.util.Locale.ROOT),
                    Modifier.weight(1f)
                )
                if (saving) {
                    com.foxhole.vpn.ui.motion.FoxLoadingMark(
                        MaterialTheme.colorScheme.primary,
                        Modifier.size(20.dp),
                        com.foxhole.vpn.ui.motion.LoadingMark.APPLY,
                    )
                }
            }
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val cardShape = MaterialTheme.shapes.small
                val cardBorder = BorderStroke(1.dp, LocalVpnColors.current.border)
                val cardColor = LocalVpnColors.current.panel
                Surface(
                    Modifier.fillMaxWidth().testTag("vpn-release-notes-card"),
                    shape = cardShape,
                    border = cardBorder,
                    color = cardColor
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val notes = listOf(
                            R.drawable.lin_theme to R.string.release_110_palette,
                            R.drawable.lin_router to R.string.release_110_nav,
                            R.drawable.lin_power to R.string.release_110_tiles,
                            R.drawable.lin_profiles to R.string.release_110_home,
                            R.drawable.lin_router to R.string.release_110_router,
                        )
                        notes.forEachIndexed { index, (icon, note) ->
                            if (index > 0) HorizontalDivider(color = LocalVpnColors.current.border)
                            VpnReleaseNoteRow(icon, note)
                        }
                    }
                }
                Surface(
                    Modifier.fillMaxWidth().testTag("vpn-release-settings-card"),
                    shape = cardShape,
                    border = cardBorder,
                    color = cardColor
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        VpnPaletteSettings(enabled = !saving, divided = true)
                    }
                }
                if (storageError) {
                    Text(
                        stringResource(R.string.vpn_release_notes_storage_error),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun VpnReleaseNoteRow(icon: Int, text: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}
