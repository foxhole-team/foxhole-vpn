package com.foxhole.vpn.ui

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnApplication
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.ui.palette.DEFAULT_PALETTE_ACCENT
import com.foxhole.vpn.ui.palette.EXISTING_VPN_PALETTE
import com.foxhole.vpn.ui.palette.VpnPalette
import com.foxhole.vpn.ui.palette.VpnPaletteCatalog
import com.foxhole.vpn.ui.palette.VpnPaletteSelection
import com.foxhole.vpn.ui.palette.VpnPaletteStore
import com.foxhole.vpn.updateVpnAppSettings
import kotlinx.coroutines.launch

@Composable
internal fun VpnPaletteSettings(enabled: Boolean, divided: Boolean = false) {
    val context = LocalContext.current
    val store = VpnPaletteStore.get(context)
    val selection by store.selection.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val saveError = stringResource(R.string.vpn_palette_save_error)
    fun save(write: suspend () -> Boolean) {
        scope.launch { if (!write()) Toast.makeText(context, saveError, Toast.LENGTH_LONG).show() }
    }
    val controller = (context.applicationContext as VpnApplication).controller
    val settings by controller.settings.collectAsStateWithLifecycle()
    fun setMode(mode: VpnTheme) = save {
        val previous = controller.settings.value
        if (previous.theme != mode) {
            updateVpnAppSettings(
                controller,
                previous.copy(theme = mode),
                previousAppearance = previous
            )
        }
        controller.settings.value.theme == mode && store.selectPalette(EXISTING_VPN_PALETTE)
    }
    VpnPaletteRows(enabled, settings.theme, selection, divided, ::setMode) { id -> save { store.selectPalette(id) } }
    PaletteRowDivider(divided)
    VpnPaletteAccentRow(enabled, settings.theme, selection) { id, choice -> save { store.selectAccent(id, choice) } }
}

@Composable
private fun PaletteRowDivider(visible: Boolean) {
    if (visible) androidx.compose.material3.HorizontalDivider(color = LocalVpnColors.current.border)
}

@Composable
private fun VpnPaletteRows(
    enabled: Boolean,
    theme: VpnTheme,
    selection: VpnPaletteSelection,
    divided: Boolean,
    onMode: (VpnTheme) -> Unit,
    select: (String) -> Unit,
) {
    val palette = selection.palette
    val dark = isSystemInDarkTheme()
    val fixed = theme.takeUnless { it == VpnTheme.SYSTEM } ?: if (dark) VpnTheme.DARK else VpnTheme.LIGHT
    val system = selection.paletteId == EXISTING_VPN_PALETTE && theme == VpnTheme.SYSTEM
    val accent = selection.accentIdFor(EXISTING_VPN_PALETTE)
    val originalName = stringResource(R.string.vpn_palette_existing)
    val systemName = stringResource(R.string.vpn_theme_system)
    val originalPreview = originalThemeSwatches(fixed, accent)
    val systemPreview = originalThemeSwatches(VpnTheme.SYSTEM, accent)
    fun preview(p: VpnPalette) = listOf(
        p.colors.background,
        p.panelAlt,
        p.colors.muted,
        p.colors.foreground,
        p.accentFor(selection.accentIdFor(p.id)).accent
    )
    AppearanceSettingRow(R.string.vpn_palette_label, R.drawable.lin_theme) {
        VpnChoiceDropdown(
            palette?.label ?: if (system) systemName else originalName,
            enabled,
            palettePreview = palette?.let(::preview) ?: if (system) systemPreview else originalPreview,
        ) { dismiss ->
            PaletteChoice(systemName, system, systemPreview) {
                dismiss()
                onMode(VpnTheme.SYSTEM)
            }
            PaletteChoice(originalName, selection.paletteId == EXISTING_VPN_PALETTE && !system, originalPreview) {
                dismiss()
                onMode(fixed)
            }
            VpnPaletteCatalog.all.forEach { item ->
                PaletteChoice(item.label, item == palette, preview(item)) {
                    dismiss()
                    select(item.id)
                }
            }
        }
    }
    if (selection.paletteId == EXISTING_VPN_PALETTE && !system) {
        PaletteRowDivider(divided)
        AppearanceSettingRow(R.string.vpn_theme, R.drawable.lin_theme) {
            VpnChoiceDropdown(stringResource(themeLabel(fixed)), enabled, palettePreview = originalPreview) { dismiss ->
                VpnTheme.entries.filterNot { it == VpnTheme.SYSTEM }.forEach { mode ->
                    PaletteChoice(
                        stringResource(themeLabel(mode)),
                        mode == fixed,
                        originalThemeSwatches(mode, accent)
                    ) {
                        dismiss()
                        onMode(mode)
                    }
                }
            }
        }
    }
}

@Composable
private fun VpnPaletteAccentRow(
    enabled: Boolean,
    theme: VpnTheme,
    selection: VpnPaletteSelection,
    onAccent: (String, String) -> Unit,
) {
    val palette = selection.palette
    val paletteId = palette?.id ?: EXISTING_VPN_PALETTE
    val base = LocalVpnColors.current
    val defaultColor = vpnMaterialSchemeFor(base).primary
    fun accentPreview(id: String): List<Color> = listOf(
        palette?.accentFor(id)?.accent ?: originalVpnAccent(id, base, defaultColor)
    )
    val names = mapOf(
        "default" to R.string.vpn_palette_accent_default,
        "mint" to R.string.vpn_palette_accent_mint,
        "coral" to R.string.vpn_palette_accent_coral,
        "gold" to R.string.vpn_palette_accent_gold,
        "blue" to R.string.vpn_palette_accent_blue,
    )
    val system = palette == null && theme == VpnTheme.SYSTEM
    if (base.monochrome || system) {
        AppearanceSettingRow(R.string.vpn_palette_accent, R.drawable.lin_theme) {
            VpnChoiceDropdown(
                stringResource(R.string.vpn_palette_accent_default),
                enabled = false,
                palettePreview = if (system && Build.VERSION.SDK_INT >= 31) {
                    listOf(
                        MaterialTheme.colorScheme.primary
                    )
                } else {
                    emptyList()
                }
            ) {}
        }
        return
    }
    val selected = selection.accentIdFor(paletteId).takeIf(names::containsKey) ?: DEFAULT_PALETTE_ACCENT
    AppearanceSettingRow(R.string.vpn_palette_accent, R.drawable.lin_theme) {
        VpnChoiceDropdown(
            stringResource(names.getValue(selected)),
            enabled,
            palettePreview = accentPreview(selected)
        ) { dismiss ->
            names.forEach { (id, label) ->
                PaletteChoice(stringResource(label), selected == id, accentPreview(id)) {
                    dismiss()
                    onAccent(paletteId, id)
                }
            }
        }
    }
}

@Composable
private fun originalThemeSwatches(mode: VpnTheme, accentId: String): List<Color> {
    val dark = isSystemInDarkTheme()
    if (mode == VpnTheme.SYSTEM && Build.VERSION.SDK_INT < 31) return emptyList()
    val colors = vpnColorsFor(mode, dark)
    val scheme = if (mode == VpnTheme.SYSTEM && Build.VERSION.SDK_INT >= 31) {
        val context = LocalContext.current
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        vpnMaterialSchemeFor(colors)
    }
    return listOf(
        scheme.background,
        scheme.surface,
        scheme.onSurfaceVariant,
        scheme.onBackground,
        if (mode == VpnTheme.SYSTEM) scheme.primary else originalVpnAccent(accentId, colors, scheme.primary)
    )
}

@Composable
private fun PaletteChoice(label: String, selected: Boolean, swatch: List<Color>, onClick: () -> Unit) {
    val palette = LocalVpnColors.current
    val surface = com.foxhole.vpn.ui.motion.modalAppearance().surface
    val check = com.foxhole.vpn.ui.motion.readableModalInk(
        MaterialTheme.colorScheme.primary,
        palette.foreground,
        surface
    )
    DropdownMenuItem(
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (swatch.isNotEmpty()) VpnPaletteSwatches(swatch)
                Text(
                    label,
                    color = palette.foreground,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                )
            }
        },
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected },
        trailingIcon = {
            if (selected) {
                Icon(painterResource(R.drawable.lin_check), null, Modifier.size(18.dp), tint = check)
            }
        }
    )
}

@Composable
internal fun VpnPaletteSwatches(colors: List<Color>) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        colors.forEach { color ->
            Box(
                Modifier.size(9.dp).background(color, CircleShape)
                    .border(.5.dp, LocalVpnColors.current.foreground.copy(alpha = .4f), CircleShape)
            )
        }
    }
}

internal fun originalVpnAccent(id: String, base: VpnColors, defaultColor: Color): Color {
    if (base.monochrome) return defaultColor
    if (id == DEFAULT_PALETTE_ACCENT) return if (base.light) Color(0xFFA94E00) else Color(0xFFF07A14)
    val palette = VpnPaletteCatalog.find(if (base.light) "foxhole.mint-arcade-day" else "foxhole.mint-arcade-night")
    return palette?.accentFor(id)?.accent ?: defaultColor
}
