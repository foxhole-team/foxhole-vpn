package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import com.foxhole.vpn.router.RouterDiscoveryIssue
import com.foxhole.vpn.router.RouterDiscoveryKind
import com.foxhole.vpn.router.RouterDiscoveryResult
import com.foxhole.vpn.router.RouterInstallCatalog

@Composable
internal fun VpnRouterEntrySheet(
    onSetup: () -> Unit,
    onPair: () -> Unit,
    setupEnabled: Boolean = true,
    canInstallRouter: Boolean = false,
    canInspectRouter: Boolean = true,
    installationCatalog: RouterInstallCatalog? = null,
    onFind: (() -> Unit)? = null,
    discovery: RouterDiscoveryResult? = null,
    finding: Boolean = false,
    onConnect: ((Boolean) -> Unit)? = null,
    onCancelDiscovery: (() -> Unit)? = null,
    wifiConnected: Boolean? = null,
) {
    val observedWifi by rememberRouterWifiConnected()
    val connected = wifiConnected ?: observedWifi
    val notFound = discovery?.kind == RouterDiscoveryKind.NOT_FOUND
    if (finding || notFound) {
        val noDevices = discoveryEmptyMessage(discovery?.issue)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RouterConnectionSearchMessage(finding, noDevices, Modifier.heightIn(min = 176.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (finding) {
                    OutlinedButton(
                        colors = vpnNeutralOutlinedButtonColors(),
                        onClick = { onCancelDiscovery?.invoke() },
                        enabled = onCancelDiscovery != null,
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Text(stringResource(R.string.router_discovery_cancel))
                    }
                } else {
                    OutlinedButton(
                        colors = vpnNeutralOutlinedButtonColors(),
                        onClick = { onFind?.invoke() },
                        enabled = connected && onFind != null,
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                    ) {
                        Icon(painterResource(R.drawable.lin_refresh), null, Modifier.size(20.dp))
                        Text(stringResource(R.string.router_review_retry_search), Modifier.padding(start = 8.dp))
                    }
                    androidx.compose.material3.IconButton(onClick = onPair, modifier = Modifier.size(52.dp)) {
                        Icon(
                            painterResource(R.drawable.lin_edit),
                            stringResource(R.string.router_review_enter_manually),
                            Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
        return
    }
    VpnRouterSheetContent(
        when (discovery?.kind) {
            RouterDiscoveryKind.INSTALLED -> R.string.router_discovery_ready_to_pair
            RouterDiscoveryKind.SSH_AVAILABLE -> R.string.router_review_router_found
            else -> R.string.router_review_management
        },
        R.drawable.lin_router,
        titleMaxLines = 2,
        busy = finding,
        titleHelp = R.string.router_help_setup_pair,
        titleHelpContent = {
            VpnHelpBlocks(
                vpnRouterHelpBlocks(canInstallRouter, canInspectRouter),
                scope = "router-overview"
            )
        },
        actions = {
            if (discovery?.kind !in setOf(RouterDiscoveryKind.INSTALLED, RouterDiscoveryKind.SSH_AVAILABLE)) {
                androidx.compose.material3.IconButton(
                    onClick = onPair,
                    enabled = !finding,
                    modifier = Modifier.size(48.dp)
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.ui.res.painterResource(R.drawable.lin_edit),
                        stringResource(R.string.router_review_enter_manually),
                        Modifier.size(24.dp)
                    )
                }
            }
        },
        footer = {
            RouterDiscoveryFooter(onSetup, onPair, setupEnabled, onFind, discovery, finding, onConnect, onCancelDiscovery, connected, notFound)
        },
    ) {
        val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val illustrationHeight = if (windowHeight < 600.dp) 120.dp else 176.dp
        Box(Modifier.fillMaxWidth().height(illustrationHeight), contentAlignment = Alignment.Center) {
            VpnRouterIllustration(
                Modifier.fillMaxSize(),
                searching = finding,
                connected = discovery?.kind == RouterDiscoveryKind.INSTALLED
            )
        }
        RouterFindBetaBadge()
        VpnDiscoveredRouterDetails(canInstallRouter, canInspectRouter, installationCatalog, discovery, notFound)
    }
}

@Composable
private fun RouterDiscoveryAction(
    finding: Boolean,
    connected: Boolean,
    onFind: (() -> Unit)?,
    notFound: Boolean,
) {
    OutlinedButton(
        colors = vpnNeutralOutlinedButtonColors(),
        onClick = { onFind?.invoke() },
        enabled = !finding && connected && onFind != null,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) {
        Text(
            stringResource(
                if (notFound) {
                    R.string.router_review_retry_search
                } else {
                    R.string.router_review_find_router
                }
            )
        )
    }
}

private fun discoveryEmptyMessage(issue: RouterDiscoveryIssue?): Int =
    when (issue) {
        RouterDiscoveryIssue.ALREADY_ADDED -> R.string.router_find_already_added
        RouterDiscoveryIssue.TLS -> R.string.router_discovery_tls
        RouterDiscoveryIssue.UPDATE_VERIFICATION, RouterDiscoveryIssue.PACKAGE_STATUS -> R.string.router_discovery_package_check
        else -> R.string.router_search_no_devices
    }

private fun discoveryIssueMessage(issue: RouterDiscoveryIssue, kind: RouterDiscoveryKind): Int =
    when (issue) {
        RouterDiscoveryIssue.ALREADY_ADDED -> R.string.router_find_already_added
        RouterDiscoveryIssue.API_UNAVAILABLE -> if (kind == RouterDiscoveryKind.SSH_AVAILABLE) {
            R.string.router_discovery_ssh_only
        } else {
            R.string.router_discovery_api_absent
        }
        RouterDiscoveryIssue.TIMEOUT -> R.string.router_discovery_timeout
        RouterDiscoveryIssue.TLS -> R.string.router_discovery_tls
        RouterDiscoveryIssue.NETWORK -> R.string.router_discovery_network
        RouterDiscoveryIssue.UPDATE_VERIFICATION, RouterDiscoveryIssue.PACKAGE_STATUS -> R.string.router_discovery_package_check
    }

private fun discoveryKindMessage(kind: RouterDiscoveryKind, canInstallRouter: Boolean, canInspectRouter: Boolean): Int =
    when (kind) {
        RouterDiscoveryKind.INSTALLED -> R.string.router_review_package_present
        RouterDiscoveryKind.SSH_AVAILABLE -> if (canInstallRouter) R.string.router_review_setup_available else if (canInspectRouter) R.string.help_router_install_unavailable else R.string.help_router_install_manual
        RouterDiscoveryKind.UNKNOWN -> R.string.router_review_package_unknown
        RouterDiscoveryKind.NOT_FOUND -> R.string.router_review_not_found
    }

@Composable
private fun RouterDiscoveryFooter(
    onSetup: () -> Unit,
    onPair: () -> Unit,
    setupEnabled: Boolean,
    onFind: (() -> Unit)?,
    discovery: RouterDiscoveryResult?,
    finding: Boolean,
    onConnect: ((Boolean) -> Unit)?,
    onCancelDiscovery: (() -> Unit)?,
    connected: Boolean,
    notFound: Boolean,
) {
    when (discovery?.kind) {
        RouterDiscoveryKind.INSTALLED, RouterDiscoveryKind.SSH_AVAILABLE -> Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                colors = vpnNeutralOutlinedButtonColors(),
                onClick = { onCancelDiscovery?.invoke() },
                enabled = !finding && onCancelDiscovery != null,
                modifier = Modifier.weight(1f).heightIn(min = 52.dp)
            ) {
                Text(stringResource(R.string.router_discovery_cancel))
            }
            if (discovery?.kind == RouterDiscoveryKind.INSTALLED) {
                OutlinedButton(
                    onClick = { onConnect?.invoke(false) ?: onPair() },
                    enabled = !finding,
                    border = BorderStroke(1.5.dp, routerConnectColor()),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = routerConnectColor()),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) {
                    Text(stringResource(R.string.router_discovery_continue))
                }
            } else {
                OutlinedButton(
                    colors = vpnNeutralOutlinedButtonColors(),
                    onClick = onSetup,
                    enabled = !finding && setupEnabled,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp)
                ) {
                    Text(stringResource(R.string.router_discovery_continue))
                }
            }
        }
        else -> {
            RouterDiscoveryAction(finding, connected, onFind, notFound)
        }
    }
}

@Composable
private fun VpnDiscoveredRouterDetails(
    canInstallRouter: Boolean,
    canInspectRouter: Boolean,
    installationCatalog: RouterInstallCatalog?,
    discovery: RouterDiscoveryResult?,
    notFound: Boolean,
) {
    if (discovery?.kind == RouterDiscoveryKind.INSTALLED || discovery?.kind == RouterDiscoveryKind.SSH_AVAILABLE) {
        if (discovery.kind == RouterDiscoveryKind.SSH_AVAILABLE) {
            Text(
                stringResource(R.string.router_discovery_setup_question),
                style = MaterialTheme.typography.bodyMedium
            )
        }
    } else {
        if (discovery == null) {
            RouterFindGuide(canInstallRouter, canInspectRouter)
        } else {
            val discoveryMessage = stringResource(
                discovery.issue?.let { issue ->
                    discoveryIssueMessage(issue, discovery.kind)
                } ?: discoveryKindMessage(discovery.kind, canInstallRouter, canInspectRouter)
            )
            Text(discoveryMessage, style = MaterialTheme.typography.bodyMedium)
        }
        if (!notFound) {
            Text(
                stringResource(R.string.router_review_compatibility),
                Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            val versions = (
                installationCatalog?.variants.orEmpty().flatMap { it.supportedOpenWrt } +
                    installationCatalog?.compactPlatforms.orEmpty().flatMap { it.supportedOpenWrt }
                ).distinct().sorted()
                .ifEmpty { com.foxhole.vpn.router.RouterSupportedBoard.entries.map { it.firmware }.distinct().sorted() }
            VpnRouterReviewTable(listOf("OpenWrt" to versions.joinToString(", ")))
            RouterFindModelTable()
        }
    }
}
