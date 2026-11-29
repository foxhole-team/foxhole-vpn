package com.foxhole.vpn

// Merge only this action's changed fields so queued saves preserve newer preferences.
internal fun mergeVpnAppearanceSettings(
    current: VpnSettings,
    previous: VpnSettings,
    updated: VpnSettings,
): VpnSettings = current.copy(
    theme = if (updated.theme != previous.theme) updated.theme else current.theme,
    widgetOpacityPercent = if (updated.widgetOpacityPercent != previous.widgetOpacityPercent) {
        updated.widgetOpacityPercent.coerceIn(0, 100)
    } else {
        current.widgetOpacityPercent
    },
    language = if (updated.language != previous.language) updated.language else current.language,
    fontStyle = if (updated.fontStyle != previous.fontStyle) updated.fontStyle else current.fontStyle,
    hideHints = if (updated.hideHints != previous.hideHints) updated.hideHints else current.hideHints,
    hideRouterManagement = if (updated.hideRouterManagement != previous.hideRouterManagement) {
        updated.hideRouterManagement
    } else {
        current.hideRouterManagement
    },
)
