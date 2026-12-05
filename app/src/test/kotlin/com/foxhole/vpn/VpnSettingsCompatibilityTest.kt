package com.foxhole.vpn

import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class VpnSettingsCompatibilityTest {
    private val json = Json {
        ignoreUnknownKeys = false
        encodeDefaults = true
    }

    @Test
    fun vaultPayloadWithoutGlobePreferencePreservesItsProfilesAndSettings() {
        val previous = """{
            "schema":1,
            "profiles":[{"id":"fixture","name":"Example","protocol":"VLESS","normalizedConfigJson":"synthetic-profile"}],
            "selectedProfileId":"fixture",
            "settings":{"theme":"DARK","language":"RU"}
        }"""
        val state = json.decodeFromString<ProfileStoreState>(previous)
        assertEquals("fixture", state.selectedProfileId)
        assertEquals("synthetic-profile", state.profiles.single().normalizedConfigJson)
        assertEquals(VpnTheme.DARK, state.settings.theme)
        assertEquals(VpnLanguage.RU, state.settings.language)
        assertEquals(VpnGlobeStyle.VOLUME, state.settings.globeStyle)
        assertEquals(VpnFontStyle.PIXEL, state.settings.fontStyle)
        assertEquals(false, state.settings.hideRouterManagement)
        assertEquals(true, state.settings.autoRefreshSubscriptions)
        assertEquals(12, state.settings.subscriptionRefreshIntervalHours)
        assertEquals(true, state.settings.autoCheckConnectionData)
        assertEquals(24, state.settings.connectionDataCheckIntervalHours)
        assertEquals(0, state.automaticRefresh.subscriptions.size)
    }

    @Test
    fun hiddenRouterPreferenceSurvivesStorePayloadRoundTrip() {
        val previous = json.decodeFromString<ProfileStoreState>(
            """{"schema":1,"profiles":[{"id":"fixture","name":"Example","protocol":"VLESS","normalizedConfigJson":"synthetic-profile"}],"selectedProfileId":"fixture","settings":{"language":"RU"}}"""
        )
        val updated = previous.copy(settings = previous.settings.copy(hideRouterManagement = true))
        val restored = json.decodeFromString<ProfileStoreState>(json.encodeToString(updated))
        assertEquals(true, restored.settings.hideRouterManagement)
        assertEquals(previous.profiles, restored.profiles)
        assertEquals(previous.selectedProfileId, restored.selectedProfileId)
        assertEquals(previous.settings.language, restored.settings.language)
    }

    @Test
    fun queuedFontChangeKeepsTheAlreadySavedRouterVisibility() {
        val previous = VpnSettings()
        val current = previous.copy(hideRouterManagement = true)
        val updated = previous.copy(fontStyle = VpnFontStyle.STANDARD)
        val merged = mergeVpnAppearanceSettings(current, previous, updated)
        assertEquals(true, merged.hideRouterManagement)
        assertEquals(VpnFontStyle.STANDARD, merged.fontStyle)
    }

    @Test
    fun appearanceSaveKeepsConcurrentBackgroundPreferences() {
        val previous = VpnSettings()
        val current = previous.copy(autoRefreshSubscriptions = false, autoCheckConnectionData = false)
        val merged = mergeVpnAppearanceSettings(current, previous, previous.copy(theme = VpnTheme.NIGHT))
        assertEquals(VpnTheme.NIGHT, merged.theme)
        assertEquals(false, merged.autoRefreshSubscriptions)
        assertEquals(false, merged.autoCheckConnectionData)
    }

    @Test
    fun unrelatedPreferenceChangesKeepThePersistedGlobeSelection() {
        val saved = VpnSettings(globeStyle = VpnGlobeStyle.VECTOR)
        val changed = saved.copy(language = VpnLanguage.RU)
        val reloaded = json.decodeFromString<VpnSettings>(json.encodeToString(changed))
        assertEquals(VpnGlobeStyle.VECTOR, reloaded.globeStyle)
        assertEquals(VpnLanguage.RU, reloaded.language)
    }

    @Test
    fun freshAndMissingThemePreferencesUseFoxHoleOriginalDark() {
        assertEquals(VpnTheme.DARK, VpnSettings().theme)
        assertEquals(VpnTheme.DARK, json.decodeFromString<VpnSettings>("{}").theme)
    }

    @Test
    fun existingThemeTokensAreNotMigratedToNight() {
        for (theme in listOf(VpnTheme.SYSTEM, VpnTheme.DARK, VpnTheme.LIGHT)) {
            val reloaded = json.decodeFromString<VpnSettings>("""{"theme":"${theme.name}"}""")
            assertEquals(theme, reloaded.theme)
            assertEquals(theme, json.decodeFromString<VpnSettings>(json.encodeToString(reloaded)).theme)
        }
    }

    @Test
    fun explicitNightSelectionSurvivesAnUnrelatedPreferenceChange() {
        val saved = VpnSettings(theme = VpnTheme.NIGHT, language = VpnLanguage.EN)
        val reloaded = json.decodeFromString<VpnSettings>(json.encodeToString(saved.copy(language = VpnLanguage.RU)))
        assertEquals(VpnTheme.NIGHT, reloaded.theme)
        assertEquals(VpnLanguage.RU, reloaded.language)
    }

    @Test
    fun standardHeadingsPersistWithoutChangingThemeOrRefreshPreferences() {
        val saved = VpnSettings(theme = VpnTheme.NIGHT, fontStyle = VpnFontStyle.STANDARD)
        val reloaded = json.decodeFromString<VpnSettings>(json.encodeToString(saved.copy(language = VpnLanguage.RU)))
        assertEquals(VpnFontStyle.STANDARD, reloaded.fontStyle)
        assertEquals(VpnTheme.NIGHT, reloaded.theme)
        assertEquals(12, reloaded.subscriptionRefreshIntervalHours)
        assertEquals(VpnFontStyle.PIXEL, json.decodeFromString<VpnSettings>("{}").fontStyle)
    }

    @Test fun widgetOpacityMergesWithoutOverwritingNewerPreferences() {
        val original = VpnSettings()
        val current = original.copy(hideHints = !original.hideHints)
        val merged = mergeVpnAppearanceSettings(current, original, original.copy(widgetOpacityPercent = 27))
        assertEquals(27, merged.widgetOpacityPercent)
        assertEquals(current.hideHints, merged.hideHints)
        assertEquals(
            27,
            mergeVpnAppearanceSettings(merged, current, current.copy(theme = VpnTheme.NIGHT)).widgetOpacityPercent
        )
    }
}
