package com.foxhole.vpn.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R

@Composable
internal fun VpnAboutContent(modifier: Modifier = Modifier) {
    val links = LocalUriHandler.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.vpn_about_repositories),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        REPOSITORIES_AND_FEEDBACK.forEach { (name, url) ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .clickable(role = Role.Button) { runCatching { links.openUri(url) } },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.lin_link),
                    null,
                    Modifier.size(20.dp),
                    tint = LocalVpnColors.current.muted
                )
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Icon(
                    painterResource(R.drawable.lin_chevron_right),
                    null,
                    Modifier.size(20.dp),
                    tint = LocalVpnColors.current.muted
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(R.string.vpn_licenses_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        COMPONENT_LICENSES.forEach { (component, license) ->
            ComponentLicenseRow(component, license)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun ComponentLicenseRow(component: String, license: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(component, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            license,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val REPOSITORIES_AND_FEEDBACK = listOf(
    "FoxHole VPN" to "https://github.com/foxhole-team/foxhole-vpn",
    "FoxHole Guard" to "https://github.com/foxhole-team/foxhole-guard",
    "FoxHole Core" to "https://github.com/foxhole-team/foxhole-core",
    "FoxHole DB" to "https://github.com/foxhole-team/foxhole-db",
    "Telegram" to "https://t.me/foxhole_team",
)

private val COMPONENT_LICENSES = listOf(
    "FoxHole VPN" to "GPL-3.0-or-later",
    "FoxHole Core" to "GPL-3.0-or-later",
    "Rust standard library" to "MIT OR Apache-2.0",
    "rustls" to "Apache-2.0 OR ISC OR MIT",
    "AndroidX / Jetpack Compose" to "Apache-2.0",
    "AndroidX graphics-path" to "Apache-2.0",
    "Kotlin / kotlinx" to "Apache-2.0",
    "OkHttp" to "Apache-2.0",
    "JSch" to "BSD-3-Clause AND ISC",
    "ZXing Android Embedded" to "Apache-2.0",
    "Tiny5" to "OFL-1.1",
    "JetBrains Mono" to "OFL-1.1",
    "Tabler Icons" to "MIT",
    "flag-icons" to "MIT",
)
