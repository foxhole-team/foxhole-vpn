package com.foxhole.vpn.widget

import android.appwidget.AppWidgetProvider
import android.content.Context
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnTheme

internal enum class WidgetMonochrome(val label: Int) {
    AUTO(R.string.widget_mode_auto),
    ON(R.string.widget_mode_on),
    OFF(R.string.widget_mode_off);

    fun enabled(theme: VpnTheme): Boolean = when (this) {
        AUTO -> theme == VpnTheme.NIGHT
        ON -> true
        OFF -> false
    }
}

internal data class WidgetAppearance(val opacity: Int, val monochrome: WidgetMonochrome)

internal class WidgetAppearanceStore(context: Context) {
    private val preferences = context.getSharedPreferences("connection_widget_appearance", Context.MODE_PRIVATE)

    fun read(id: Int, legacyOpacity: Int): WidgetAppearance {
        val mode = preferences.getString("mode_$id", null)
        return WidgetAppearance(
            preferences.getInt("opacity_$id", legacyOpacity).coerceIn(0, 100),
            WidgetMonochrome.entries.firstOrNull { it.name == mode } ?: WidgetMonochrome.AUTO,
        )
    }

    fun save(id: Int, appearance: WidgetAppearance) {
        preferences.edit().putInt("opacity_$id", appearance.opacity.coerceIn(0, 100))
            .putString("mode_$id", appearance.monochrome.name).apply()
    }

    fun remove(ids: IntArray) {
        val editor = preferences.edit()
        ids.forEach { editor.remove("opacity_$it").remove("mode_$it") }
        editor.apply()
    }

    fun restore(oldIds: IntArray, newIds: IntArray) {
        val entries = preferences.all
        val editor = preferences.edit()
        val pairs = oldIds.zip(newIds)
        pairs.forEach { (old, _) -> editor.remove("opacity_$old").remove("mode_$old") }
        for ((old, new) in pairs) {
            (entries["opacity_$old"] as? Int)?.let { editor.putInt("opacity_$new", it) }
            (entries["mode_$old"] as? String)?.let { editor.putString("mode_$new", it) }
        }
        editor.apply()
    }
}

abstract class ConfigurableWidgetReceiver : AppWidgetProvider() {
    override fun onDeleted(context: Context, appWidgetIds: IntArray) =
        WidgetAppearanceStore(context).remove(appWidgetIds)

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) =
        WidgetAppearanceStore(context).restore(oldWidgetIds, newWidgetIds)
}
