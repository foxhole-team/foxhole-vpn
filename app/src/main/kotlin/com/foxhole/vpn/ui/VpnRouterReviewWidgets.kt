package com.foxhole.vpn.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.foxhole.vpn.R
import kotlinx.coroutines.flow.first

@Composable
internal fun VpnRouterReviewTable(
    rows: List<Pair<String, String>>,
    icons: List<Int> = emptyList(),
    countryCodes: Map<Int, String> = emptyMap(),
    headers: Pair<String, String>? = null,
    loadingLabel: String? = null,
    valueIndicators: Map<Int, Color> = emptyMap(),
    dense: Boolean = false,
    decorateValue: (
        String
    ) -> androidx.compose.ui.text.AnnotatedString = { androidx.compose.ui.text.AnnotatedString(it) }
) {
    Surface(
        modifier = Modifier.fillMaxWidth().then(
            if (loadingLabel == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = loadingLabel },
        ),
        shape = MaterialTheme.shapes.medium,
        color = LocalVpnColors.current.panel,
        border = BorderStroke(1.dp, LocalVpnColors.current.border),
    ) {
        Column {
            headers?.let { (first, second) ->
                VpnRouterTableRow(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics { heading() },
                    dense = dense
                ) {
                    androidx.compose.foundation.layout.Spacer(Modifier.size(20.dp))
                    Text(first, Modifier.weight(.42f), style = MaterialTheme.typography.labelMedium)
                    Text(
                        second,
                        Modifier.weight(.58f),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.End
                    )
                }
            }
            rows.forEachIndexed { index, (label, value) ->
                if (index > 0 || headers != null) HorizontalDivider()
                VpnRouterTableRow(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp).semantics(mergeDescendants = true) {},
                    dense = dense
                ) {
                    if (loadingLabel != null) {
                        val tint = LocalVpnColors.current.muted.copy(alpha = .22f)
                        Box(Modifier.size(20.dp).background(tint, CircleShape))
                        Box(Modifier.weight(.42f)) {
                            Box(Modifier.fillMaxWidth(.78f).height(9.dp).background(tint, RoundedCornerShape(3.dp)))
                        }
                        Box(Modifier.weight(.58f), contentAlignment = Alignment.CenterEnd) {
                            Box(Modifier.fillMaxWidth(.56f).height(9.dp).background(tint, RoundedCornerShape(3.dp)))
                        }
                        return@VpnRouterTableRow
                    }
                    Icon(
                        painterResource(icons.getOrNull(index) ?: R.drawable.lin_info),
                        null,
                        Modifier.size(20.dp),
                        tint = LocalVpnColors.current.muted
                    )
                    Text(
                        label,
                        Modifier.weight(.42f),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalVpnColors.current.muted
                    )
                    val flag = countryCodes[index]
                    val indicator = valueIndicators[index]
                    if (flag != null || indicator != null) {
                        Row(
                            Modifier.weight(.58f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
                        ) {
                            if (flag != null) {
                                VpnFlagIcon(
                                    countryCode = flag,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (indicator != null) Box(Modifier.size(6.dp).background(indicator, CircleShape))
                            Text(value, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                        }
                    } else {
                        Text(
                            decorateValue(value),
                            Modifier.weight(.58f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.End
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun routerConnectColor(): Color = LocalVpnColors.current.connected

@Composable
internal fun routerActionConnectColor(): Color = routerConnectColor()

@Composable
internal fun VpnRouterIllustration(
    modifier: Modifier = Modifier,
    searching: Boolean = false,
    connected: Boolean = false,

    unavailable: Boolean = false
) {
    com.foxhole.vpn.router.scene.RouterScene(

        status = when { searching -> "SEARCHING"
            unavailable -> "OFFLINE"
            connected -> "ONLINE"
            else -> "READY" },
        vpn = null,
        exclusions = null,
        telemetry = null,
        modifier = modifier
    )
}

internal fun routerSignalOpacity(progress: Float, index: Int): Float =
    ((progress - .10f - index * .20f) / .22f).coerceIn(0f, 1f)

@Composable
internal fun RouterSettingsSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val colors = LocalVpnColors.current
    val scheme = MaterialTheme.colorScheme
    if (!colors.light && !colors.monochrome && scheme.primary == colors.connected) {
        val routerScheme = androidx.compose.runtime.remember(
            scheme,
            colors.muted
        ) { scheme.copy(primary = colors.muted) }
        MaterialTheme(colorScheme = routerScheme) { VpnSwitch(checked, onCheckedChange, enabled) }
    } else {
        VpnSwitch(checked, onCheckedChange, enabled)
    }
}

@Composable
internal fun RouterPrimaryActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: Int? = null,
    outlineTint: androidx.compose.ui.graphics.Color? = null,
    minimumHeight: androidx.compose.ui.unit.Dp = 64.dp
) {
    val outline = outlineTint?.let { if (enabled) it else MaterialTheme.colorScheme.outline.copy(alpha = .38f) }
    val colors = if (outline == null) {
        vpnUpdateCheckColors()
    } else {
        androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
            contentColor = outline,
            disabledContentColor = outline,
        )
    }
    com.foxhole.vpn.ui.VpnSoftAction(
        onClick = vpnConnectionButtonClick(enabled, onClick),
        enabled = enabled,
        modifier = modifier.heightIn(min = minimumHeight),
        colors = colors,
        border = outline?.let { androidx.compose.foundation.BorderStroke(1.dp, it) }
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(22.dp))
            androidx.compose.foundation.layout.Spacer(Modifier.size(12.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
    }
}
