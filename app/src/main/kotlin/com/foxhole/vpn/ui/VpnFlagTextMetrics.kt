package com.foxhole.vpn.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import com.foxhole.vpn.flags.capitalLetterHeightPx
import com.foxhole.vpn.flags.countryFlagSizePx

@Composable
internal fun vpnFlagIconSize(style: TextStyle, imageWidth: Int = 4, imageHeight: Int = 3): DpSize {
    val typeface = LocalFontFamilyResolver.current.resolve(
        style.fontFamily,
        style.fontWeight ?: FontWeight.Normal,
        style.fontStyle ?: FontStyle.Normal,
        style.fontSynthesis ?: FontSynthesis.All
    ).value as Typeface
    val density = LocalDensity.current
    val textSizePx = with(density) { style.fontSize.toPx() }
    val capHeight = remember(typeface, textSizePx, style.fontFeatureSettings) {
        capitalLetterHeightPx(
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = textSizePx
                fontFeatureSettings = style.fontFeatureSettings
            }
        )
    }
    val size = countryFlagSizePx(capHeight, imageWidth, imageHeight) ?: return DpSize.Zero
    return with(density) { DpSize(size.width.toDp(), size.height.toDp()) }
}
