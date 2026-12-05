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

internal val VpnActionMinHeight = 56.dp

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
    titleMaxLines: Int = Int.MAX_VALUE,
    scrollableBody: Boolean = false,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        com.foxhole.vpn.ui.motion.SheetHeaderActions {
            Row(
                Modifier.fillMaxWidth().padding(
                    start = 20.dp,
                    end = 20.dp - VpnToolbarFaceInset,
                    bottom = 6.dp
                ).heightIn(min = VpnToolbarTouchSize),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(
                    if (icon == R.drawable.lin_help) 6.dp else if (compactHeader) 8.dp else 12.dp
                ),
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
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
                        Modifier.size(22.dp),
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
                VpnSheetHeaderActions(title, actions, titleHelp)
            }
        }
        if (scrollableBody) {
            Column(
                Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = 20.dp).vpnSheetVerticalScroll()
            ) {
                content()
            }
        } else {
            val body = if (footer == null) Modifier else Modifier.weight(1f, fill = false)
            Column(body.fillMaxWidth().padding(horizontal = 20.dp), content = content)
        }
        VpnSheetFooter(footer)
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
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.then(if (naturalHeight) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
            .padding(bottom = 12.dp)
    ) {
        com.foxhole.vpn.ui.motion.SheetHeaderActions {
            Row(
                Modifier.fillMaxWidth().padding(
                    start = 20.dp,
                    end = 20.dp - VpnToolbarFaceInset,
                    bottom = 6.dp
                ).heightIn(min = VpnToolbarTouchSize),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = if (icon == R.drawable.lin_trash) vpnDeleteColor() else LocalContentColor.current
                )
                VpnSheetTitle(title, null, false, titleMaxLines)
                if (busy) {
                    val working = stringResource(R.string.vpn_working)
                    RouterPixelLoader(Modifier.size(20.dp), label = working)
                }
                Row(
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
        }
        val body = Modifier.weight(1f, fill = !naturalHeight).fillMaxWidth().padding(horizontal = 20.dp)
        Column(
            if (scrollable) body.vpnSheetVerticalScroll() else body,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
        VpnSheetFooter(footer)
    }
}

@Composable
private fun VpnSheetFooter(footer: (@Composable ColumnScope.() -> Unit)?) {
    if (footer != null) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = footer
        )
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
        VpnToolbarTitle(
            stringResource(title).uppercase(java.util.Locale.ROOT),
            Modifier.weight(1f, fill = titleBadge == null),
            maxLines = if (titleBadge != null || compactHeader) 1 else titleMaxLines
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
) {
    com.foxhole.vpn.ui.motion.SheetHeaderActions {
        Row(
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
}
