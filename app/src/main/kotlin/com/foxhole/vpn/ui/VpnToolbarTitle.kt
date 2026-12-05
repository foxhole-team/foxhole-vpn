package com.foxhole.vpn.ui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
private fun rememberInkBounds(style: TextStyle, text: String): Rect {
    val density = LocalDensity.current
    val pixels = with(density) { style.fontSize.toPx() }
    val typeface = LocalFontFamilyResolver.current.resolve(
        style.fontFamily,
        style.fontWeight ?: FontWeight.Normal
    ).value as Typeface
    return remember(typeface, pixels, text) {
        Rect().also {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = pixels
            }.getTextBounds(text, 0, text.length, it)
        }
    }
}

@Composable
internal fun vpnToolbarTitleStyle(capHeight: androidx.compose.ui.unit.Dp = 15.dp): TextStyle {
    val base = MaterialTheme.typography.titleMedium
    val bounds = rememberInkBounds(base, "H")
    val ratio = with(LocalDensity.current) { capHeight.toPx() * fontScale / bounds.height().coerceAtLeast(1) }
    val size = base.fontSize * ratio
    return base.copy(
        fontSize = size,
        lineHeight = size * 1.4f,
        platformStyle = PlatformTextStyle(includeFontPadding = true),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
    )
}

@Composable
internal fun VpnToolbarTitle(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, centered: Boolean = false) {
    val style = vpnToolbarTitleStyle()
    Text(
        text,
        modifier.vpnCapitalCentered(style, text),
        style = style,
        textAlign = if (centered) androidx.compose.ui.text.style.TextAlign.Center else androidx.compose.ui.text.style.TextAlign.Start,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
internal fun Modifier.vpnCapitalCentered(style: TextStyle, text: String): Modifier {
    if (text.none { it in 'A'..'Z' || it in 'А'..'Я' || it == 'Ё' }) return this
    val inkCenter = rememberInkBounds(style, "H").exactCenterY()
    val ink = rememberInkBounds(style, text)
    return layout { measurable, constraints ->
        val child = measurable.measure(constraints.copy(minHeight = 0))
        val first = child[FirstBaseline]
        val last = child[LastBaseline]
        if (first == AlignmentLine.Unspecified || last == AlignmentLine.Unspecified) {
            val height = constraints.constrainHeight(child.height)
            layout(child.width, height) { child.placeRelative(0, (height - child.height) / 2) }
        } else {
            // Center the cap body. Only the ink of this title needs space around its first and last baselines.
            val center = ((first + last) * .5f + inkCenter).roundToInt()
            val half = maxOf(center - (first + ink.top), last + ink.bottom - center, 1)
            val height = constraints.constrainHeight(2 * half + 2)
            val y = height / 2 - center
            layout(child.width, height) { child.placeRelative(0, y) }
        }
    }
}
