package com.foxhole.vpn.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.router.RouterInstallCatalog
import com.foxhole.vpn.router.RouterInstallProtocol
import com.foxhole.vpn.router.routerLanDeviceUsesVpn
import java.util.Locale
import com.foxhole.vpn.ui.motion.SheetIconButton as IconButton

@Composable
internal fun VpnChoiceDropdown(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    leadingIcon: Int? = null,
    labelColor: Color? = null,
    menuMaxHeight: Dp = 320.dp,
    labelStyle: TextStyle? = null,
    tag: String? = null,
    fullWidth: Boolean = false,
    preferAbove: Boolean = false,
    alignRight: Boolean = true,
    leadingFlagCountry: String? = null,
    palettePreview: List<Color> = emptyList(),
    leadingSample: String? = null,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val expandedBinding = remember { mutableStateOf(false) }
    var expanded by expandedBinding
    androidx.compose.runtime.LaunchedEffect(enabled) { if (!enabled) expanded = false }
    val menuVisibility = remember { MutableTransitionState(false) }
    menuVisibility.targetState = expanded && enabled
    var anchorWidthPx by remember { mutableStateOf(0) }
    val density = LocalDensity.current
    val windowWidthPx = LocalWindowInfo.current.containerSize.width
    val marginPx = with(density) { 16.dp.roundToPx() }
    val availableWidthPx = (windowWidthPx - 2 * marginPx).coerceAtLeast(1)
    val menuMaxWidth = with(density) { availableWidthPx.toDp() }
    val anchorWidth = with(density) {
        anchorWidthPx.coerceIn(48.dp.roundToPx().coerceAtMost(availableWidthPx), availableWidthPx).toDp()
    }
    val colors = LocalVpnColors.current
    val shape = RoundedCornerShape(24.dp)
    Box(modifier) {
        Box {
            VpnValuePickerButton(
                onClick = { expanded = !expanded },
                enabled = enabled,
                labelColor = labelColor,
                modifier = Modifier.heightIn(min = 40.dp).widthIn(max = menuMaxWidth)
                    .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                    .onSizeChanged { anchorWidthPx = it.width }
                    .then(if (tag != null) Modifier.testTag("$tag-anchor") else Modifier),
            ) {
                if (palettePreview.isNotEmpty()) {
                    VpnPaletteSwatches(palettePreview.takeLast(2))
                    Spacer(Modifier.width(2.dp))
                }
                DropdownSelectedLabel(leadingFlagCountry, labelStyle, leadingIcon, label, leadingSample)
            }
            if (preferAbove || alignRight) {
                if (enabled && (menuVisibility.currentState || menuVisibility.targetState)) {
                    VpnDropdownPopup(menuMaxHeight, tag, preferAbove, alignRight, content, expandedBinding, menuVisibility, marginPx, menuMaxWidth, anchorWidth, colors, shape)
                }
            } else {
                VpnDropdownMenu(enabled, menuMaxHeight, tag, fullWidth, content, expandedBinding, menuMaxWidth, anchorWidth, shape)
            }
        }
    }
}

@Composable
internal fun VpnValuePickerButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    labelColor: Color? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val colors = LocalVpnColors.current
    val ink = com.foxhole.vpn.ui.motion.readableModalInk(
        labelColor ?: colors.foreground,
        colors.foreground,
        colors.panel
    )
    val disabledInk = com.foxhole.vpn.ui.motion.readableModalInk(colors.muted, colors.foreground, colors.panel)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.panel,
            contentColor = ink,
            disabledContainerColor = colors.panel,
            disabledContentColor = disabledInk,
        ),
        border = BorderStroke(1.dp, colors.border),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
        modifier = modifier.heightIn(min = 40.dp),
        content = content,
    )
}

@Composable
private fun DropdownSelectedLabel(
    leadingFlagCountry: String?,
    labelStyle: TextStyle?,
    leadingIcon: Int?,
    label: String,
    leadingSample: String?,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (leadingFlagCountry != null) {
            VpnFlagIcon(
                leadingFlagCountry,
                labelStyle ?: MaterialTheme.typography.bodyMedium
            )
        } else if (leadingIcon != null) {
            Icon(painterResource(leadingIcon), null, Modifier.size(16.dp))
        } else if (leadingSample != null) {
            Text(
                leadingSample,
                Modifier.clearAndSetSemantics {},
                style = labelStyle ?: MaterialTheme.typography.bodyMedium
            )
        }
        Text(
            label,
            Modifier.weight(1f, fill = false),
            style = labelStyle ?: MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Icon(painterResource(R.drawable.lin_chevron_down), null, Modifier.size(16.dp))
    }
}

private class EndChoicePosition(private val margin: Int, private val preferAbove: Boolean) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val spaceX = (windowSize.width - popupContentSize.width).coerceAtLeast(0)
        val spaceY = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val insetX = minOf(margin, spaceX / 2)
        val insetY = minOf(margin, spaceY / 2)
        val left = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val below = windowSize.height - insetY - anchorBounds.bottom
        val above = anchorBounds.top - insetY
        val fitsPreferredSide = popupContentSize.height <= if (preferAbove) above else below
        val openAbove = if (fitsPreferredSide) preferAbove else above > below
        val top = if (openAbove) anchorBounds.top - popupContentSize.height else anchorBounds.bottom
        return IntOffset(left.coerceIn(insetX, spaceX - insetX), top.coerceIn(insetY, spaceY - insetY))
    }
}

@Composable
internal fun VpnRouterProtocolDropdown(
    catalog: RouterInstallCatalog?,
    selected: Set<RouterInstallProtocol>,
    enabled: Boolean,
    onSelect: (Set<RouterInstallProtocol>) -> Unit,
) {
    val empty = stringResource(R.string.vpn_router_choose_protocols)
    val summary = RouterInstallProtocol.entries.filter { it in selected }.joinToString(" · ") { it.label }
        .ifBlank { empty }
    VpnChoiceDropdown(summary, enabled && catalog != null, leadingIcon = R.drawable.lin_power) {
        catalog?.availableProtocols?.forEach { protocol ->
            val checked = protocol in selected
            DropdownMenuItem(
                text = { Text(protocol.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = { Checkbox(checked, onCheckedChange = null) },
                onClick = { onSelect(if (checked) selected - protocol else selected + protocol) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
internal fun VpnRouterProfileDropdown(
    profiles: List<VpnProfileSummary>,
    selectedId: String?,
    enabled: Boolean,
    onSelect: (String?) -> Unit,
) {
    val none = stringResource(R.string.vpn_router_no_profile)
    VpnChoiceDropdown(
        profiles.firstOrNull { it.id == selectedId }?.name ?: none,
        enabled,
        leadingIcon = R.drawable.lin_profiles,
        alignRight = true,
        tag = "vpn-router-profile"
    ) { dismiss ->
        VpnRouterProfileMenuItem(none, selectedId == null) {
            dismiss()
            onSelect(null)
        }
        profiles.forEach { profile ->
            VpnRouterProfileMenuItem(profile.name, selectedId == profile.id) {
                dismiss()
                onSelect(profile.id)
            }
        }
    }
}

@Composable
private fun VpnRouterProfileMenuItem(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) Icon(painterResource(R.drawable.lin_check), null, Modifier.size(20.dp))
    }
}

@Composable
internal fun VpnRouterCountryFlag(
    code: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    autoSelected: Boolean = false,
    onAuto: (() -> Unit)? = null,
    selectionRequested: Boolean = false,
    onSelectionDismiss: () -> Unit = {}
) {
    val locale = LocalConfiguration.current.locales[0]
    val countries = remember(locale) {
        Locale.getISOCountries().map { it to Locale("", it).getDisplayCountry(locale) }.sortedBy { it.second }
    }
    val normalizedCode = code.trim().uppercase(Locale.ROOT)
    val country = countries.firstOrNull { it.first == normalizedCode }
    val description = if (country == null) {
        stringResource(R.string.router_review_country_unknown_description)
    } else {
        stringResource(R.string.router_review_country_description, country.second)
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.size(48.dp).semantics { contentDescription = description }
        ) {
            RouterCountryAsset(normalizedCode, compact = true)
        }
        if ((expanded || selectionRequested) && enabled) {
            VpnBottomSheet(
                onDismiss = {
                    expanded = false
                    onSelectionDismiss()
                }
            ) {
                VpnSheetContent(R.string.router_control_choose_country, R.drawable.router_country_unknown) {
                    VpnSheetLazyColumn(Modifier.fillMaxWidth().testTag("router-country-list")) {
                        if (onAuto != null) {
                            item {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.router_review_country_auto),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    leadingIcon = { RouterCountryAsset(normalizedCode) },
                                    trailingIcon = { Checkbox(autoSelected, onCheckedChange = null) },
                                    onClick = {
                                        expanded = false
                                        onAuto()
                                        onSelectionDismiss()
                                    },
                                )
                                HorizontalDivider()
                            }
                        }
                        items(countries, key = { it.first }) { (iso, name) ->
                            DropdownMenuItem(
                                text = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { RouterCountryAsset(iso) },
                                onClick = {
                                    expanded = false
                                    onSelect(iso)
                                    onSelectionDismiss()
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RouterCountryAsset(country: String, compact: Boolean = false) {
    VpnFlagIcon(
        country,
        MaterialTheme.typography.bodyMedium,
        showUnknown = true,
        iconSize = if (compact) {
            androidx.compose.ui.unit.DpSize(
                24.dp,
                16.dp
            )
        } else {
            androidx.compose.ui.unit.DpSize(30.dp, 20.dp)
        }
    )
}

@Composable
internal fun VpnRouterDeviceRouteDropdown(route: String?, enabled: Boolean, onSelect: (Boolean) -> Unit) {
    val usesVpn = routerLanDeviceUsesVpn(route)
    val label = stringResource(
        if (usesVpn) {
            R.string.router_review_device_vpn
        } else {
            R.string.router_review_direct
        }
    )
    VpnChoiceDropdown(
        label,
        enabled,
        leadingIcon = if (usesVpn) R.drawable.lin_power else R.drawable.router_review_globe,
        labelColor = if (usesVpn) routerConnectColor() else null,
        menuMaxHeight = 240.dp,
        alignRight = true,
    ) { dismiss ->
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(R.string.router_review_device_vpn),
                    color = routerConnectColor(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    painterResource(R.drawable.lin_power),
                    null,
                    Modifier.size(20.dp),
                    tint = routerConnectColor()
                )
            },
            onClick = {
                dismiss()
                onSelect(true)
            }
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(R.string.router_review_direct),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = { Icon(painterResource(R.drawable.router_review_globe), null, Modifier.size(20.dp)) },
            onClick = {
                dismiss()
                onSelect(false)
            }
        )
    }
}

@Composable
private fun VpnDropdownPopup(
    menuMaxHeight: Dp,
    tag: String?,
    preferAbove: Boolean,
    alignRight: Boolean,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    expandedBinding: MutableState<Boolean>,
    menuVisibility: MutableTransitionState<Boolean>,
    marginPx: Int,
    menuMaxWidth: Dp,
    anchorWidth: Dp,
    colors: VpnColors,
    shape: RoundedCornerShape,
) {
    var expanded by expandedBinding
    Popup(
        popupPositionProvider = remember(marginPx, preferAbove) {
            EndChoicePosition(marginPx, preferAbove)
        },
        onDismissRequest = { expanded = false },
        properties = PopupProperties(focusable = true),
    ) {
        val end = if (androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else 0f
        val origin = TransformOrigin(if (alignRight) end else .5f, if (preferAbove) 1f else 0f)
        AnimatedVisibility(
            visibleState = menuVisibility,
            enter = fadeIn(tween(120)) + scaleIn(tween(120), initialScale = .96f, transformOrigin = origin),
            exit = fadeOut(tween(90)) + scaleOut(tween(90), targetScale = .96f, transformOrigin = origin)
        ) {
            Surface(
                shape = shape,
                color = colors.panel,
                contentColor = colors.foreground,
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.then(
                    if (preferAbove) {
                        Modifier.width(minOf(anchorWidth, menuMaxWidth))
                    } else {
                        Modifier.widthIn(
                            min = minOf(anchorWidth, menuMaxWidth),
                            max = menuMaxWidth
                        )
                    }
                ).heightIn(max = menuMaxHeight)
                    .then(if (tag != null) Modifier.testTag("$tag-menu") else Modifier)
            ) {
                Column(
                    Modifier.then(if (preferAbove) Modifier else Modifier.width(IntrinsicSize.Max))
                        .verticalScroll(rememberScrollState()).padding(vertical = 4.dp)
                ) {
                    content.invoke(this, { expanded = false })
                }
            }
        }
    }
}

@Composable
private fun VpnDropdownMenu(
    enabled: Boolean,
    menuMaxHeight: Dp,
    tag: String?,
    fullWidth: Boolean,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
    expandedBinding: MutableState<Boolean>,
    menuMaxWidth: Dp,
    anchorWidth: Dp,
    shape: RoundedCornerShape,
) {
    var expanded by expandedBinding
    val colors = LocalVpnColors.current
    DropdownMenu(
        expanded = expanded && enabled,
        onDismissRequest = { expanded = false },
        shape = shape,
        containerColor = colors.panel,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.then(
            if (fullWidth) {
                Modifier.width(
                    anchorWidth
                )
            } else {
                Modifier.widthIn(min = anchorWidth, max = menuMaxWidth)
            }
        )
            .heightIn(max = menuMaxHeight)
            .then(if (tag != null) Modifier.testTag("$tag-menu") else Modifier),
    ) { content.invoke(this, { expanded = false }) }
}
