package com.foxhole.vpn.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun inlineNoticeMessage(message: String) = AnnotatedString(message)

@Composable
internal fun InlineNoticeText(
    message: String,
    @DrawableRes icon: Int,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    iconColor: Color = color,
    onTextLayout: (TextLayoutResult) -> Unit = {}
) {
    val fullMessage = remember(message) { inlineNoticeMessage(message) }
    val resolved = LocalTextStyle.current.merge(style).copy(fontWeight = FontWeight.Medium)
    val sizing = remember(resolved.fontSize) {
        val maximum = resolved.fontSize.value.takeIf { it.isFinite() && it > 0f } ?: 14f
        TextAutoSize.StepBased(minOf(12f, maximum).sp, maximum.sp, .5.sp)
    }
    Row(
        modifier.heightIn(min = 36.dp).clearAndSetSemantics { text = fullMessage },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(34.dp).background(iconColor.copy(alpha = .14f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(painterResource(icon), null, Modifier.size(20.dp), tint = iconColor)
        }
        Text(
            fullMessage,
            Modifier.weight(1f),
            color = color,
            style = resolved,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
            autoSize = sizing,
            onTextLayout = onTextLayout,
        )
    }
}
