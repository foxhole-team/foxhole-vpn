package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnLicenseState
import com.foxhole.vpn.VpnUpdateNoticeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun VpnAppStartup(
    license: VpnLicenseState,
    notice: VpnUpdateNoticeState,
    onAcceptLicense: (Boolean) -> Unit,
    onAcknowledgeNotice: () -> Unit,
    onClose: () -> Unit,
    hideHints: Boolean = com.foxhole.vpn.VpnSettings().hideHints,
    hintsEnabled: Boolean = true,
    onHideHints: (suspend (Boolean) -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    VpnLicenseGate(license, onAcceptLicense, onClose) {
        content()
        if (notice.loaded && !notice.acknowledged) {
            key(notice.retryGeneration) {
                VpnUpdateNoticeSheet(
                    notice.saving,
                    notice.storageError,
                    hideHints,
                    hintsEnabled,
                    onHideHints,
                    onAcknowledgeNotice
                )
            }
        }
    }
}

@Composable
private fun VpnUpdateNoticeSheet(
    saving: Boolean,
    storageError: Boolean,
    hideHints: Boolean,
    hintsEnabled: Boolean,
    onHideHints: (suspend (Boolean) -> Unit)?,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val writingBinding = remember { mutableStateOf(false) }
    var writing by writingBinding
    val hintErrorBinding = remember { mutableStateOf(false) }
    var hintError by hintErrorBinding
    val enabled = hintsEnabled && onHideHints != null && !saving && !writing
    VpnBottomSheet(onDismiss = { if (!saving && !writing) onDismiss() }, gesturesEnabled = !saving && !writing) {
        Column(
            Modifier.fillMaxWidth().vpnSheetVerticalScroll()
                .padding(horizontal = 20.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.lin_refresh), null, Modifier.size(24.dp))
                Text(
                    stringResource(R.string.vpn_release_notes_title),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )
                if (saving) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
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
                            R.drawable.lin_profiles to R.string.vpn_release_notes_performance_107,
                            R.drawable.lin_apps to R.string.vpn_release_notes_home_screen_107,
                            R.drawable.lin_theme to R.string.vpn_release_notes_night_widgets_107,
                            R.drawable.lin_eye_off to R.string.vpn_release_notes_hide_hints_107,
                            R.drawable.lin_router to R.string.vpn_release_notes_router_management_107,
                            R.drawable.lin_refresh to R.string.vpn_release_notes_home_vpn_107,
                            R.drawable.lin_router to R.string.vpn_release_notes_router_wifi_management,
                            R.drawable.lin_theme to R.string.vpn_release_notes_interface_107,
                            R.drawable.lin_theme to R.string.vpn_release_notes_widget_design_107,
                            R.drawable.lin_power to R.string.vpn_release_notes_compact_widget_107,
                        )
                        notes.forEachIndexed { index, (icon, note) ->
                            if (index > 0) HorizontalDivider(color = LocalVpnColors.current.border)
                            VpnReleaseNoteRow(icon, note)
                        }
                    }
                }
                Surface(Modifier.fillMaxWidth(), shape = cardShape, border = cardBorder, color = cardColor) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(
                            min = 48.dp
                        ).toggleable(
                            hideHints,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = { value ->
                                saveUpdateHintPreference(onHideHints, scope, writingBinding, hintErrorBinding, value)
                            }
                        ).padding(
                            horizontal = 16.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(
                            12.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            stringResource(R.string.vpn_notice_hide_app_hints),
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Box(
                            Modifier.clearAndSetSemantics {}
                        ) { VpnSwitch(hideHints, onCheckedChange = null, enabled = enabled) }
                    }
                }
                if (storageError || hintError) {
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

private fun saveUpdateHintPreference(
    onHideHints: (suspend (Boolean) -> Unit)?,
    scope: CoroutineScope,
    writingBinding: MutableState<Boolean>,
    hintErrorBinding: MutableState<Boolean>,
    value: Boolean,
) {
    var writing by writingBinding
    var hintError by hintErrorBinding
    if (onHideHints != null && !writing) {
        writing = true
        scope.launch {
            try {
                onHideHints(value)
                hintError = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { hintError = true } finally { writing = false }
        }
    }
}
