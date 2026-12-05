package com.foxhole.vpn.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnApplication
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.ui.VpnChoiceDropdown
import com.foxhole.vpn.ui.VpnSwitch
import com.foxhole.vpn.ui.VpnUiTheme

class WidgetConfigActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val manager = AppWidgetManager.getInstance(this)
        val provider = manager.getAppWidgetInfo(id)?.provider
        if (provider?.packageName != packageName ||
            provider.className !in setOf(StatusWidgetReceiver::class.java.name, QuickConnectWidgetReceiver::class.java.name)
        ) {
            finish()
            return
        }
        val controller = (application as VpnApplication).controller
        val store = WidgetAppearanceStore(this)
        setContent {
            val settings by controller.settings.collectAsStateWithLifecycle()
            val state by controller.state.collectAsStateWithLifecycle()
            VpnUiTheme(settings.theme, settings.fontStyle) {
                Surface(Modifier.fillMaxSize()) {
                    if (state.isReady) {
                        WidgetAppearanceForm(
                            store.read(id, settings.widgetOpacityPercent),
                            settings.theme,
                            ::finish
                        ) { value ->
                            if (manager.getAppWidgetInfo(id)?.provider == provider) {
                                store.save(id, value)
                                if (provider.className == StatusWidgetReceiver::class.java.name) {
                                    renderStatusWidgets(this, state, settings, intArrayOf(id))
                                } else {
                                    renderQuickWidgets(this, state, settings, intArrayOf(id))
                                }
                                setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                            }
                            finish()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetAppearanceForm(
    initial: WidgetAppearance,
    theme: VpnTheme,
    cancel: () -> Unit,
    save: (WidgetAppearance) -> Unit,
) {
    var opacity by rememberSaveable { mutableIntStateOf(initial.opacity) }
    var mode by rememberSaveable { mutableStateOf(initial.monochrome) }
    val label = stringResource(R.string.widget_monochrome)
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(R.string.widget_config_title).uppercase(java.util.Locale.ROOT),
                style = MaterialTheme.typography.titleLarge
            )
            WidgetBackgroundSlider(opacity) { opacity = it }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                VpnSwitch(
                    mode.enabled(theme),
                    { mode = if (it) WidgetMonochrome.ON else WidgetMonochrome.OFF },
                    modifier = Modifier.semantics { contentDescription = label }
                )
            }
            VpnChoiceDropdown(stringResource(mode.label), enabled = true, fullWidth = true) { dismiss ->
                WidgetMonochrome.entries.forEach { choice ->
                    DropdownMenuItem(text = { Text(stringResource(choice.label)) }, onClick = {
                        mode = choice
                        dismiss()
                    })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = cancel) { Text(stringResource(R.string.vpn_cancel)) }
            Button(
                onClick = { save(WidgetAppearance(opacity, mode)) }
            ) { Text(stringResource(R.string.router_table_save)) }
        }
    }
}
