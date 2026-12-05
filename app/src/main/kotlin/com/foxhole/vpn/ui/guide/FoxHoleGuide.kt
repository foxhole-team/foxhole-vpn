package com.foxhole.vpn.ui.guide

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.foxhole.vpn.R
import com.foxhole.vpn.ui.VpnSoftSecondaryAction as OutlinedButton
import com.foxhole.vpn.ui.motion.SheetIconButton as IconButton

@Composable
internal fun GuideButton() {
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("FOXHOLE GUIDE") }
    if (open) GuideSheet { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuideSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0].language
    val theme = if (com.foxhole.vpn.ui.LocalVpnColors.current.monochrome) "night" else if (MaterialTheme.colorScheme.background.luminance() > .5f) "light" else "dark"
    val selection by com.foxhole.vpn.ui.palette.VpnPaletteStore.get(context).selection.collectAsStateWithLifecycle()
    val url = Uri.parse("https://foxhole-team.github.io/foxhole-guide/").buildUpon()
        .appendQueryParameter(
            "screenFont",
            if (com.foxhole.vpn.ui.LocalVpnFontStyle.current == com.foxhole.vpn.VpnFontStyle.PIXEL) "tiny5" else "mono"
        )
        .appendQueryParameter("screenStyle", "material")
        .appendQueryParameter("lang", if (locale == "zh") "zh-CN" else locale)
        .appendQueryParameter("theme", theme).appendQueryParameter("palette", selection.paletteId)
        .appendQueryParameter("accent", selection.accentIdFor(selection.paletteId)).build()
    var currentUrl by remember(url) { mutableStateOf(url) }
    var failed by remember(url) { mutableStateOf(false) }
    val background = MaterialTheme.colorScheme.background
    val embeddedPage = url.buildUpon()
        .appendQueryParameter("embed", "native")
        .appendQueryParameter("nativePreloaded", "1")
        .appendQueryParameter(
            "foxFur",
            if (com.foxhole.vpn.ui.launcher.LocalFoxCoat.current.monoFur) "mono" else "natural"
        )
        .appendQueryParameter("loaderBg", background.guideHex())
        .appendQueryParameter("loaderInk", MaterialTheme.colorScheme.onBackground.guideHex())
        .appendQueryParameter("loaderAccent", MaterialTheme.colorScheme.primary.guideHex())
        .build()
    val browser: () -> Unit = {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, currentUrl))
        } catch (_: android.content.ActivityNotFoundException) {
            failed = true
        }
    }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val browserAction: @Composable () -> Unit = {
        IconButton(onClick = browser) {
            Icon(
                androidx.compose.ui.res.painterResource(R.drawable.guide_browser),
                stringResource(R.string.guide_open_browser)
            )
        }
    }
    val body: @Composable () -> Unit = {
        if (failed) Text(stringResource(R.string.guide_load_error), style = MaterialTheme.typography.bodyMedium)
        RemoteGuide(embeddedPage, background, Modifier.fillMaxSize()) { target ->
            currentUrl = url.buildUpon().encodedFragment(target.encodedFragment).build()
        }
    }
    com.foxhole.vpn.ui.VpnBottomSheet(
        onDismiss = onDismiss,
        onBack = {},
        heightFraction = if (fullscreen) 1f else .82f,
        swipeEnabled = false
    ) {
        val close = com.foxhole.vpn.ui.LocalVpnSheetClose.current
        com.foxhole.vpn.ui.VpnSheetContent(
            R.string.guide_title,
            R.drawable.guide_browser,
            compactHeader = true,
            actions = {
                IconButton(onClick = { fullscreen = !fullscreen }) {
                    Icon(
                        androidx.compose.ui.res.painterResource(
                            if (fullscreen) R.drawable.guide_restore else R.drawable.guide_fullscreen
                        ),
                        stringResource(if (fullscreen) R.string.guide_restore else R.string.guide_fullscreen)
                    )
                }
                browserAction()
                IconButton(onClick = close) {
                    Icon(
                        androidx.compose.ui.res.painterResource(R.drawable.guide_close),
                        stringResource(R.string.vpn_close)
                    )
                }
            }
        ) {
            body()
        }
    }
}

private fun Color.guideHex(): String = "#%06x".format(java.util.Locale.ROOT, toArgb() and 0xffffff)
