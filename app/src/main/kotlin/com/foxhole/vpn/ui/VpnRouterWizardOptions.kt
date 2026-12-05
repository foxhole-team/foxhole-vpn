package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.router.RouterUpdateFailureReason
import com.foxhole.vpn.router.RouterWizardOptions
import java.util.Locale

@Composable
internal fun RouterOptionsContent(
    options: RouterWizardOptions,
    profiles: List<VpnProfileSummary>,
    enabled: Boolean,
    supportsHome: Boolean,
    supportsRemote: Boolean,
    setupCompleted: Boolean,
    serverInstalled: Boolean,
    autoUpdateUnconfirmed: Boolean,
    autoUpdateFailure: RouterUpdateFailureReason?,
    onChange: (RouterWizardOptions) -> Unit,
) {
    RouterCompletedOptions(options, enabled, setupCompleted, autoUpdateUnconfirmed, autoUpdateFailure, onChange)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        VpnRouterTableRow(Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.lin_profiles), null, Modifier.size(20.dp))
            VpnHelpLabel(
                stringResource(R.string.vpn_router_profile_title),
                R.string.vpn_router_profile_title,
                R.string.router_help_profile,
                Modifier.weight(1f)
            )
        }
        VpnRouterProfileDropdown(profiles, options.profileId, enabled) { onChange(options.copy(profileId = it)) }
        HorizontalDivider()
        VpnRouterTableRow(Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.router_review_globe), null, Modifier.size(20.dp))
            Text(
                stringResource(R.string.router_review_local_traffic),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            VpnRouterCountryFlag(
                options.countryCode,
                enabled,
                onSelect = { onChange(options.copy(countryCode = it, countryAuto = false)) },
                autoSelected = options.countryAuto,
                onAuto = { onChange(options.copy(countryAuto = true)) }
            )
            VpnRouterHelpButton(R.string.router_review_local_traffic, R.string.router_help_country_source)
            RouterSettingsSwitch(
                options.countrySitesDirect,
                onCheckedChange = {
                    onChange(options.copy(countrySitesDirect = it))
                },
                enabled = enabled
            )
        }
        HorizontalDivider()
        RouterHomeOptions(options, enabled, supportsHome, supportsRemote, setupCompleted, serverInstalled, onChange)
    }
}

@Composable
internal fun RouterSetupLicenseChoice(
    accepted: Boolean,
    enabled: Boolean,
    licenseGeneration: Long,
    hideAcceptedChoice: Boolean = false,
    onChange: (Boolean) -> Unit
) {
    var expanded by remember(licenseGeneration) { mutableStateOf(false) }
    if (!hideAcceptedChoice || !accepted) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(colors = vpnNeutralTextButtonColors(), onClick = { expanded = true }, enabled = enabled) {
                Text(stringResource(R.string.router_setup_license_title))
            }
        }
    }
    if (expanded) {
        VpnBottomSheet(
            onDismiss = { expanded = false },
            footerContent = {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    RouterLicenseAcceptedRow(accepted, enabled, onChange)
                }
            }
        ) {
            VpnRouterSheetContent(R.string.router_setup_license_title, R.drawable.lin_info) {
                Text(stringResource(R.string.router_setup_license_body), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun RouterLicenseAcceptedRow(accepted: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    VpnRouterTableRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.toggleable(
            value = accepted,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onChange
        )
    ) {
        Icon(painterResource(R.drawable.lin_info), null, Modifier.size(20.dp))
        Text(
            stringResource(R.string.router_setup_license_accept),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Checkbox(checked = accepted, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun RouterLocalRoutingChoice(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    VpnRouterTableRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onChange
        )
    ) {
        Icon(painterResource(R.drawable.lin_power), null, Modifier.size(20.dp))
        VpnHelpLabel(
            stringResource(R.string.router_setup_all_lan_vpn),
            R.string.router_setup_all_lan_vpn,
            R.string.router_setup_all_lan_vpn_help,
            Modifier.weight(1f)
        )
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
internal fun RouterAutoUpdateChoice(options: RouterWizardOptions, enabled: Boolean, onChange: (Boolean) -> Unit) {
    VpnRouterTableRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.toggleable(
            value = options.autoUpdateEnabled,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onChange
        )
    ) {
        Icon(painterResource(R.drawable.lin_download), null, Modifier.size(20.dp))
        Text(
            stringResource(R.string.vpn_router_setup_auto_updates),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Checkbox(checked = options.autoUpdateEnabled, onCheckedChange = null, enabled = enabled)
    }
    Text(stringResource(R.string.router_updates_scope), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.router_updates_auto_help), style = MaterialTheme.typography.bodySmall)
}

internal fun knownRouterHomeCountry(code: String?): String? = code?.uppercase(Locale.ROOT)?.takeIf {
    it in Locale.getISOCountries()
}

@Composable
private fun RouterHelpLabel(title: Int, help: Int) {
    VpnRouterTableRow(Modifier.fillMaxWidth()) {
        Icon(painterResource(R.drawable.router_review_globe), null, Modifier.size(20.dp))
        VpnHelpLabel(
            stringResource(title).uppercase(java.util.Locale.ROOT),
            title,
            help,
            Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium
        )
    }
}

@Composable
internal fun RouterCheckRow(
    label: Int,
    help: Int,
    checked: Boolean,
    enabled: Boolean,
    showHelp: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    VpnRouterTableRow(Modifier.fillMaxWidth()) {
        val icon = when (label) {
            R.string.vpn_router_auto_home, R.string.router_home_server, R.string.router_smart_title,
            R.string.router_control_home_vpn -> R.drawable.lin_router
            R.string.router_review_direct_ip -> R.drawable.router_review_globe
            R.string.router_review_phone_profile -> R.drawable.lin_profiles
            else -> R.drawable.lin_power
        }
        Icon(painterResource(icon), null, Modifier.size(20.dp))
        if (showHelp) {
            VpnHelpLabel(stringResource(label), label, help, Modifier.weight(1f))
        } else {
            Text(stringResource(label), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
        RouterSettingsSwitch(checked, onCheckedChange = onChange, enabled = enabled)
    }
    HorizontalDivider()
}

private fun wizardAutoUpdateFailureLabel(reason: RouterUpdateFailureReason): Int = when (reason) {
    RouterUpdateFailureReason.UNSUPPORTED_TARGET -> R.string.router_updates_unsupported
    RouterUpdateFailureReason.NOT_CHECKED -> R.string.router_updates_not_checked
    RouterUpdateFailureReason.RELEASE_UNAVAILABLE -> R.string.router_updates_release_unavailable
    RouterUpdateFailureReason.AUTHENTICATION_FAILED -> R.string.router_updates_auth_failed
    RouterUpdateFailureReason.STALE_PLAN, RouterUpdateFailureReason.STALE_SESSION -> R.string.router_updates_stale
    RouterUpdateFailureReason.BUSY -> R.string.router_engines_busy
    RouterUpdateFailureReason.NO_SPACE -> R.string.router_updates_no_space
    RouterUpdateFailureReason.DOWNLOAD_FAILED -> R.string.router_updates_download_failed
    RouterUpdateFailureReason.PACKAGE_VERIFICATION_FAILED, RouterUpdateFailureReason.DOWNGRADE_REJECTED,
    RouterUpdateFailureReason.VERSION_IDENTITY_CONFLICT -> R.string.router_updates_verification_failed
    RouterUpdateFailureReason.ROLLBACK_UNAVAILABLE -> R.string.router_updates_rollback_unavailable
    RouterUpdateFailureReason.RAM_STAGE_UNAVAILABLE -> R.string.router_updates_ram_unavailable
    RouterUpdateFailureReason.ROUTER_UNAVAILABLE -> R.string.router_updates_unreachable
    RouterUpdateFailureReason.RECOVERY_REQUIRED -> R.string.router_engines_recovery
    RouterUpdateFailureReason.LEGACY_CONNECTION_ACTIVE -> R.string.router_updates_disconnect_before_update
    RouterUpdateFailureReason.INVALID_REQUEST -> R.string.router_updates_invalid_response
}

@Composable
private fun RouterCompletedOptions(
    options: RouterWizardOptions,
    enabled: Boolean,
    setupCompleted: Boolean,
    autoUpdateUnconfirmed: Boolean,
    autoUpdateFailure: RouterUpdateFailureReason?,
    onChange: (RouterWizardOptions) -> Unit,
) {
    if (setupCompleted) {
        RouterAutoUpdateChoice(
            options,
            enabled && !autoUpdateUnconfirmed
        ) { onChange(options.copy(autoUpdateEnabled = it)) }
        autoUpdateFailure?.let {
            Text(stringResource(wizardAutoUpdateFailureLabel(it)), color = MaterialTheme.colorScheme.error)
        }
        if (autoUpdateUnconfirmed) {
            Text(
                stringResource(R.string.vpn_router_setup_auto_unknown),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun RouterHomeOptions(
    options: RouterWizardOptions,
    enabled: Boolean,
    supportsHome: Boolean,
    supportsRemote: Boolean,
    setupCompleted: Boolean,
    serverInstalled: Boolean,
    onChange: (RouterWizardOptions) -> Unit,
) {
    val showServerOptions = !setupCompleted || serverInstalled
    if (supportsHome && showServerOptions) {
        RouterHomeDetectionOption(options, enabled, setupCompleted, onChange)
    }
    if (supportsRemote && showServerOptions) {
        if (setupCompleted) {
            RouterCheckRow(
                R.string.router_control_home_vpn,
                R.string.router_control_home_vpn_help,
                options.publicIp && options.createRemoteProfile,
                enabled
            ) { checked ->
                onChange(
                    options.copy(
                        publicIp = checked,
                        createRemoteProfile = checked,
                        homeAutodetection = if (checked) options.homeAutodetection else false
                    )
                )
            }
            if (options.publicIp && options.createRemoteProfile) {
                Text(
                    stringResource(R.string.router_server_public_ip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        } else {
            RouterCheckRow(
                R.string.router_review_direct_ip,
                R.string.router_help_public_ip,
                options.publicIp,
                enabled
            ) {
                onChange(options.copy(publicIp = it, createRemoteProfile = it && options.createRemoteProfile))
            }
            if (options.publicIp) {
                RouterHelpLabel(R.string.router_review_remote_settings, R.string.router_review_remote_help)
                RouterCheckRow(
                    R.string.router_review_phone_profile,
                    R.string.router_review_remote_help,
                    options.createRemoteProfile,
                    enabled,
                    showHelp = false
                ) { onChange(options.copy(createRemoteProfile = it)) }
            }
        }
    }
}

@Composable
private fun RouterHomeDetectionOption(
    options: RouterWizardOptions,
    enabled: Boolean,
    setupCompleted: Boolean,
    onChange: (RouterWizardOptions) -> Unit,
) {
    RouterCheckRow(
        R.string.router_smart_title,
        R.string.router_help_home,
        options.homeAutodetection,
        enabled && (!setupCompleted || options.publicIp && options.createRemoteProfile)
    ) {
        onChange(options.copy(homeAutodetection = it))
    }
}
