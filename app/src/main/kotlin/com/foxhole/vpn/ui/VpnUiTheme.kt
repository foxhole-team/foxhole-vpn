package com.foxhole.vpn.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnFontStyle
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.ui.palette.VpnPalette
import com.foxhole.vpn.ui.palette.VpnPaletteStore
import com.foxhole.vpn.ui.palette.scheme

private val DarkColors = VpnColors(
    Color(0xFF0B0A08),
    Color(0xFFF0E6D6),
    Color(0xFFB49A76),
    Color(0xFF8B7A5E),
    Color(0xFF15120D),
    Color(0xFF4A3C29),
    Color(0xFF7FB34A),
    false,
)
private val LightColors = VpnColors(
    Color(0xFFF2E8D5),
    Color(0xFF2A2118),
    Color(0xFF665440),
    Color(0xFF756149),
    Color(0xFFFFF8EA),
    Color(0xFFB7A17D),
    Color(0xFF27723B),
    true,
)
private val NightColors = VpnColors(
    Color.Black, Color.White, Color(0xFF777777), Color(0xFF777777),
    Color(0xFF0A0A0A), Color(0xFF242424), Color.White, false, monochrome = true,
)
internal val LocalVpnFontStyle = staticCompositionLocalOf { VpnFontStyle.PIXEL }
internal val LocalVpnSystemPalette = androidx.compose.runtime.staticCompositionLocalOf { false }
internal val LocalHideHints = androidx.compose.runtime.compositionLocalOf { false }
internal val LocalVpnPalette = staticCompositionLocalOf<VpnPalette?> { null }
internal val LocalVpnColors = staticCompositionLocalOf { DarkColors }
private val Mono = FontFamily(Font(R.font.jetbrains_mono_bold, FontWeight.Bold))
private val Pixel = FontFamily(Font(R.font.tiny5_regular))
private val AppTypography = Typography(
    bodyLarge = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 15.18.sp, lineHeight = 19.228.sp),
    bodyMedium = TextStyle(
        fontFamily = Mono,
        fontWeight = FontWeight.Bold,
        fontSize = 13.156.sp,
        lineHeight = 16.192.sp
    ),
    bodySmall = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 16.sp),
    titleLarge = TextStyle(fontFamily = Pixel, fontSize = 23.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = Pixel, fontSize = 18.912.sp, lineHeight = 23.276.sp),
    titleSmall = TextStyle(fontFamily = Pixel, fontSize = 16.55.sp, lineHeight = 23.276.sp),
    labelLarge = TextStyle(fontFamily = Pixel, fontSize = 17.73.sp, lineHeight = 20.24.sp),
)

@Composable
internal fun VpnUiTheme(
    theme: VpnTheme,
    fontStyle: VpnFontStyle = VpnFontStyle.PIXEL,
    hideHints: Boolean = false,
    content: @Composable () -> Unit
) {
    val selection by VpnPaletteStore.get(LocalContext.current).selection.collectAsStateWithLifecycle()
    val palette = selection.palette
    val base = palette?.colors ?: vpnColorsFor(theme, isSystemInDarkTheme())
    val light = base.light
    val baseScheme = palette?.scheme(selection.accentIdFor(selection.paletteId)) ?: if (theme == VpnTheme.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (light) dynamicLightColorScheme(LocalContext.current) else dynamicDarkColorScheme(LocalContext.current)
    } else {
        vpnMaterialSchemeFor(base)
    }
    val resolvedAccent = originalVpnAccent(selection.accentIdFor(selection.paletteId), base, baseScheme.primary)
    val scheme = if (palette == null && theme != VpnTheme.SYSTEM && resolvedAccent != baseScheme.primary) {
        baseScheme.copy(
            primary = resolvedAccent,
            onPrimary = if (resolvedAccent.luminance() > .18f) Color.Black else Color.White,
            surfaceTint = resolvedAccent,
        )
    } else {
        baseScheme
    }
    val colors = palette?.colors ?: base.withMaterialSurfaces(scheme, theme)
    CompositionLocalProvider(
        LocalVpnPalette provides palette,
        LocalVpnFontStyle provides fontStyle,
        LocalVpnSystemPalette provides isSystemPalette(theme, palette),
        LocalVpnColors provides colors,
        LocalHideHints provides hideHints
    ) {
        val arabic = LocalConfiguration.current.locales[0].language == "ar"
        val typography = remember(fontStyle, arabic) { vpnTypographyFor(fontStyle, arabic) }
        com.foxhole.vpn.ui.launcher.FoxCoatTheme(
            selection.paletteId,
            selection.accentIdFor(selection.paletteId),
            scheme.primary,
            colors.monochrome,
            colors.light
        ) {
            MaterialTheme(
                colorScheme = scheme,
                typography = typography,
                content = content
            )
        }
    }
}

private fun isSystemPalette(theme: VpnTheme, palette: com.foxhole.vpn.ui.palette.VpnPalette?): Boolean =
    palette == null && theme == VpnTheme.SYSTEM

@Composable
internal fun vpnBrandTitleStyle(): TextStyle = vpnToolbarTitleStyle(capHeight = 16.dp)

@Composable
internal fun vpnFoxArtwork(fullBody: Boolean = false): Int {
    val style = com.foxhole.vpn.ui.launcher.LocalFoxCoat.current
    val pair = when {
        style.night && style.monoFur -> R.drawable.fox_mark_night to R.drawable.fox_body_night
        style.night -> R.drawable.fox_mark_night_natural to R.drawable.fox_body_night_natural
        else -> com.foxhole.vpn.ui.launcher.foxCoatArtwork[style.tone.toArgb() and 0xffffff]
            ?: foxPaletteArtwork[LocalVpnPalette.current?.id]
            ?: (R.drawable.fox_brand to R.drawable.fox_foxhole_existing)
    }
    return if (fullBody) pair.second else pair.first
}

private val foxPaletteArtwork = mapOf(
    "foxhole.mint-arcade-night" to (R.drawable.fox_mark_foxhole_mint_arcade_night to R.drawable.fox_foxhole_mint_arcade_night),
    "foxhole.mint-arcade-day" to (R.drawable.fox_mark_foxhole_mint_arcade_day to R.drawable.fox_foxhole_mint_arcade_day),
    "omarchy.catppuccin-mocha" to (R.drawable.fox_mark_omarchy_catppuccin_mocha to R.drawable.fox_omarchy_catppuccin_mocha),
    "omarchy.everforest" to (R.drawable.fox_mark_omarchy_everforest to R.drawable.fox_omarchy_everforest),
    "omarchy.white" to (R.drawable.fox_mark_omarchy_white to R.drawable.fox_omarchy_white),
    "omarchy.flexoki-light" to (R.drawable.fox_mark_omarchy_flexoki_light to R.drawable.fox_omarchy_flexoki_light),
    "omarchy.catppuccin-latte" to (R.drawable.fox_mark_omarchy_catppuccin_latte to R.drawable.fox_omarchy_catppuccin_latte),
    "omarchy.rose-pine-dawn" to (R.drawable.fox_mark_omarchy_rose_pine_dawn to R.drawable.fox_omarchy_rose_pine_dawn),
    "omarchy.tokyo-night" to (R.drawable.fox_mark_omarchy_tokyo_night to R.drawable.fox_omarchy_tokyo_night),
    "omarchy.nord" to (R.drawable.fox_mark_omarchy_nord to R.drawable.fox_omarchy_nord),
    "omarchy.gruvbox" to (R.drawable.fox_mark_omarchy_gruvbox to R.drawable.fox_omarchy_gruvbox),
)

internal fun vpnTypographyFor(style: VpnFontStyle, arabic: Boolean = false): Typography {
    val typography = if (style == VpnFontStyle.PIXEL) {
        AppTypography
    } else {
        AppTypography.copy(
            titleLarge = AppTypography.titleLarge.copy(fontFamily = Mono, fontWeight = FontWeight.Bold),
            titleMedium = AppTypography.titleMedium.copy(fontFamily = Mono, fontWeight = FontWeight.Bold),
            titleSmall = AppTypography.titleSmall.copy(fontFamily = Mono, fontWeight = FontWeight.Bold),
            labelLarge = AppTypography.labelLarge.copy(fontFamily = Mono, fontWeight = FontWeight.Bold),
        )
    }
    if (!arabic) return typography
    fun TextStyle.arabic() = copy(fontFamily = FontFamily.SansSerif, letterSpacing = 0.sp)
    return typography.copy(
        bodyLarge = typography.bodyLarge.arabic(),
        bodyMedium = typography.bodyMedium.arabic(),
        bodySmall = typography.bodySmall.arabic(),
        titleLarge = typography.titleLarge.arabic(),
        titleMedium = typography.titleMedium.arabic(),
        titleSmall = typography.titleSmall.arabic(),
        labelLarge = typography.labelLarge.arabic(),
    )
}

@Composable
internal fun vpnFontPreviewStyle(style: VpnFontStyle): TextStyle = MaterialTheme.typography.bodyMedium.copy(
    fontFamily = if (LocalConfiguration.current.locales[0].language == "ar") {
        FontFamily.SansSerif
    } else if (style == VpnFontStyle.PIXEL) Pixel else Mono,
    fontWeight = if (style == VpnFontStyle.PIXEL) FontWeight.Normal else FontWeight.Bold,
)

internal fun vpnGlobeDeviceTint(theme: VpnTheme): Color? = when (theme) {
    VpnTheme.DARK -> Color(0xFFF1D6A5)
    VpnTheme.LIGHT -> Color(0xFFE8EEF5)
    VpnTheme.SYSTEM -> Color(0xFFD0D0D0)
    else -> null
}

internal fun vpnGlobeServerTint(theme: VpnTheme): Color? = when (theme) {
    VpnTheme.DARK -> Color(0xFFE9BC83)
    VpnTheme.LIGHT -> Color.White
    else -> null
}

internal fun vpnColorsFor(theme: VpnTheme, systemDark: Boolean): VpnColors = when (theme) {
    VpnTheme.SYSTEM -> if (systemDark) DarkColors else LightColors
    VpnTheme.DARK -> DarkColors
    VpnTheme.LIGHT -> LightColors
    VpnTheme.NIGHT -> NightColors
}

internal fun vpnMaterialSchemeFor(base: VpnColors): ColorScheme = when {
    base.monochrome -> darkColorScheme(
        primary = Color.White, onPrimary = Color.Black,
        primaryContainer = Color(0xFF1C1C1C), onPrimaryContainer = Color.White,
        inversePrimary = Color.Black,
        secondary = Color(0xFFB5B5B5), onSecondary = Color.Black,
        secondaryContainer = Color(0xFF1C1C1C), onSecondaryContainer = Color.White,
        tertiary = Color(0xFFB5B5B5), onTertiary = Color.Black,
        tertiaryContainer = Color(0xFF1C1C1C), onTertiaryContainer = Color.White,
        background = base.background, onBackground = base.foreground,
        surface = base.panel, onSurface = base.foreground,
        surfaceVariant = Color(0xFF1C1C1C), onSurfaceVariant = base.muted,
        surfaceTint = Color.White,
        inverseSurface = Color.White, inverseOnSurface = Color.Black,
        error = Color.White, onError = Color.Black,
        errorContainer = Color(0xFF1C1C1C), onErrorContainer = Color.White,
        outline = base.border, outlineVariant = base.border, scrim = Color.Black,
        surfaceBright = Color(0xFF1C1C1C), surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black, surfaceContainerLow = base.panel,
        surfaceContainer = base.panel, surfaceContainerHigh = Color(0xFF1C1C1C),
        surfaceContainerHighest = Color(0xFF242424),
    )
    base.light -> lightColorScheme(
        primary = base.connected, background = base.background, onBackground = base.foreground,
        surface = base.panel, onSurface = base.foreground, onSurfaceVariant = base.muted,
        outline = base.border, outlineVariant = base.border, error = Color(0xFFB83224),
    )
    else -> darkColorScheme(
        primary = base.connected, background = base.background, onBackground = base.foreground,
        surface = base.panel, onSurface = base.foreground, onSurfaceVariant = base.muted,
        outline = base.border, outlineVariant = base.border, error = Color(0xFFE0562A),
    )
}

private fun VpnColors.withMaterialSurfaces(scheme: ColorScheme, theme: VpnTheme): VpnColors =
    copy(
        background = scheme.background,
        foreground = scheme.onBackground,
        panel = if (theme == VpnTheme.SYSTEM) scheme.surfaceContainerHigh else scheme.surface,
        muted = scheme.onSurfaceVariant,
        border = scheme.outline,
        globeLandTint = if (theme == VpnTheme.DARK || theme == VpnTheme.SYSTEM) {
            lerp(scheme.onSurfaceVariant, scheme.onBackground, if (light) .8f else .42f)
        } else {
            null
        },
        globeDeviceTint = vpnGlobeDeviceTint(theme),
        globeServerTint = vpnGlobeServerTint(theme),
    )
