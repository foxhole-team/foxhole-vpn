package com.foxhole.vpn.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.foxhole.vpn.R

@Composable
internal fun VpnSheetContent(
    title: Int,
    icon: Int,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    titleHelp: Int? = null,
    titleBadge: Int? = null,
    compactHeader: Boolean = false,
    actionsEndInset: androidx.compose.ui.unit.Dp? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
    scrollableBody: Boolean = false,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(
                if (icon == R.drawable.lin_help) 6.dp else if (compactHeader) 8.dp else 12.dp
            ),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (icon == R.drawable.lin_trash) vpnDeleteColor() else LocalContentColor.current
            )
            VpnSheetTitle(title, titleBadge, compactHeader, titleMaxLines)
            val showHeaderAction = !compactHeader && when {
                busy -> true
                titleBadge != null -> false
                else -> !LocalHideHints.current
            }
            if (showHeaderAction) {
                Box(
                    Modifier.size(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (busy) {
                        val working = stringResource(R.string.vpn_working)
                        CircularProgressIndicator(
                            Modifier.size(20.dp).semantics { contentDescription = working },
                            strokeWidth = 2.dp
                        )
                    }
                }
            }
            if (LocalHideHints.current && actionsEndInset == null) {
                actions()
            } else {
                VpnSheetHeaderActions(title, actions, titleHelp, compactHeader, actionsEndInset)
            }
        }
        if (scrollableBody) {
            Column(Modifier.weight(1f, fill = false).fillMaxWidth().vpnSheetVerticalScroll()) { content() }
        } else {
            content()
        }
        footer?.invoke(this)
    }
}

@Composable
internal fun VpnRouterSheetContent(
    title: Int,
    icon: Int,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    scrollable: Boolean = true,
    titleHelp: Int? = null,
    naturalHeight: Boolean = true,
    titleMaxLines: Int = 1,
    titleHelpContent: (@Composable () -> Unit)? = null,
    actionsBeforeHelp: Boolean = false,
    actionsEndInset: androidx.compose.ui.unit.Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.then(if (naturalHeight) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            .padding(horizontal = 20.dp).padding(bottom = 8.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp).heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = if (icon == R.drawable.lin_trash) vpnDeleteColor() else LocalContentColor.current
            )
            Text(
                stringResource(title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                maxLines = titleMaxLines,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
            )
            if (busy) {
                val working = stringResource(R.string.vpn_working)
                RouterPixelLoader(Modifier.size(20.dp), label = working)
            }
            Row(
                Modifier.offset(x = (actionsEndInset - 3.dp).coerceAtLeast(0.dp)),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                if (actionsBeforeHelp) actions()
                if (titleHelp != null && !LocalHideHints.current) {
                    VpnRouterHelpButton(
                        title,
                        titleHelp,
                        actionStyle = true,
                        helpContent = titleHelpContent
                    )
                }
                if (!actionsBeforeHelp) actions()
            }
        }
        val body = Modifier.weight(1f, fill = !naturalHeight).fillMaxWidth()
        Column(
            if (scrollable) body.vpnSheetVerticalScroll() else body,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        if (footer != null) {
            Column(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = footer
            )
        }
    }
}

@Composable
private fun RowScope.VpnSheetTitle(
    title: Int,
    titleBadge: Int?,
    compactHeader: Boolean,
    titleMaxLines: Int,
) {
    Row(
        Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            stringResource(title),
            Modifier.weight(1f, fill = titleBadge == null),
            style = MaterialTheme.typography.titleMedium,
            maxLines = if (titleBadge != null || compactHeader) 1 else titleMaxLines,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        titleBadge?.let { badge ->
            Surface(
                modifier = Modifier.offset(y = (-6).dp),
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    stringResource(badge),
                    Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
                )
            }
        }
    }
}

@Composable
private fun VpnSheetHeaderActions(
    title: Int,
    actions: @Composable RowScope.() -> Unit,
    titleHelp: Int?,
    compactHeader: Boolean,
    actionsEndInset: androidx.compose.ui.unit.Dp?,
) {
    Row(
        Modifier.offset(
            x = ((actionsEndInset ?: if (compactHeader) 16.dp else 12.dp) - 3.dp).coerceAtLeast(0.dp)
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (titleHelp != null && !LocalHideHints.current) {
            VpnRouterHelpButton(
                title,
                titleHelp,
                actionStyle = true
            )
        }
        actions()
    }
}
