package com.foxhole.vpn.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.foxhole.vpn.R

@Composable
internal fun VpnImportSheet(
    enabled: Boolean,
    onPaste: () -> Unit,
    onFile: () -> Unit,
    onManual: () -> Unit,
    onQr: () -> Unit,
) {
    VpnSheetContent(R.string.vpn_no_profile, R.drawable.lin_plus, Modifier.vpnSheetVerticalScroll()) {
        for ((label, action) in listOf(
            R.string.vpn_import_from_clipboard to onPaste,
            R.string.vpn_import_file to onFile,
            R.string.vpn_import_qr to onQr,
            R.string.vpn_import_manual to onManual,
        )) {
            SettingsRow(label, enabled = enabled, onClick = action)
        }
    }
}
