package com.foxhole.vpn.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.net.VpnService
import android.widget.RemoteViews
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnApplication
import com.foxhole.vpn.VpnPhase
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnUiState

class QuickConnectWidgetReceiver : ConfigurableWidgetReceiver() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val controller = (context.applicationContext as VpnApplication).controller
        renderQuickWidgets(context, controller.state.value, controller.settings.value, ids)
        requestWidgetRefresh()
    }
}

internal fun renderQuickWidgets(context: Context, state: VpnUiState, settings: VpnSettings, ids: IntArray? = null) {
    val manager = AppWidgetManager.getInstance(context)
    val targets = ids ?: manager.getAppWidgetIds(ComponentName(context, QuickConnectWidgetReceiver::class.java))
    if (targets.isEmpty()) return
    val localized = widgetLocalizedContext(context, settings.language)
    val store = WidgetAppearanceStore(context)
    val dark = widgetUsesDarkTheme(
        settings.theme,
        (
            context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK
            ) == Configuration.UI_MODE_NIGHT_YES
    )
    val action = widgetAction(state)
    val label = quickWidgetLabel(state)
    val pending = state.isBusy
    val connected = label == R.string.widget_vpn_on
    val permission = action == WidgetAction.START && VpnService.prepare(context) != null
    targets.forEach { id ->
        val appearance = store.read(id, settings.widgetOpacityPercent)
        val night = appearance.monochrome.enabled(settings.theme)
        val fill = if (night) R.drawable.widget_quick_night else if (dark) R.drawable.widget_quick_dark else R.drawable.widget_quick_light
        val ink = quickWidgetInk(night, dark, connected, pending)
        val views = RemoteViews(context.packageName, R.layout.widget_quick_connection).apply {
            setImageViewResource(R.id.quick_connection_background, fill)
            setInt(R.id.quick_connection_background, "setImageAlpha", appearance.opacity * 255 / 100)
            setViewVisibility(
                R.id.quick_connection_progress,
                if (pending) android.view.View.VISIBLE else android.view.View.GONE
            )
            setImageViewResource(
                R.id.quick_connection_icon,
                if (action == WidgetAction.STOP) R.drawable.lin_player_stop else R.drawable.lin_power
            )
            setInt(R.id.quick_connection_icon, "setColorFilter", ink)
            setTextViewText(R.id.quick_connection_state, localized.getString(label))
            setTextColor(R.id.quick_connection_state, ink)
            setContentDescription(
                R.id.quick_connection_action,
                localized.getString(widgetStatusLabel(state)) + ". " + localized.getString(widgetActionLabel(state))
            )
            setOnClickPendingIntent(
                R.id.quick_connection_action,
                action?.let { widgetCommandPendingIntent(context, id, it, state.selectedProfileId, permission) }
            )
            setBoolean(R.id.quick_connection_action, "setEnabled", action != null)
        }
        manager.updateAppWidget(id, views)
    }
}

private fun quickWidgetLabel(state: VpnUiState): Int =
    when {
        !state.isReady -> R.string.widget_vpn_pending
        state.isConnected -> R.string.widget_vpn_on
        state.phase == VpnPhase.IDLE || state.phase == VpnPhase.ERROR -> R.string.widget_vpn_off
        else -> R.string.widget_vpn_pending
    }

private fun quickWidgetInk(night: Boolean, dark: Boolean, connected: Boolean, pending: Boolean): Int =
    when {
        night -> if (connected) android.graphics.Color.WHITE else 0xFFAAAAAA.toInt()
        pending -> if (dark) 0xFFF0E6D6.toInt() else 0xFF2A2118.toInt()
        connected -> if (dark) 0xFF7FB34A.toInt() else 0xFF27723B.toInt()
        else -> if (dark) 0xFFE0562A.toInt() else 0xFFB83224.toInt()
    }
