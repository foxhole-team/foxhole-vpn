package com.foxhole.vpn.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnPhase
import com.foxhole.vpn.VpnRoutingMode
import com.foxhole.vpn.VpnUiState
import com.foxhole.vpn.appupdates.VpnAppUpdatePhase
import com.foxhole.vpn.appupdates.VpnAppUpdateState
import com.foxhole.vpn.disconnectionComplete
import com.foxhole.vpn.showsRuntimeStatus
import com.foxhole.vpn.storage.reserveStartupExpiry
import com.foxhole.vpn.updates.VpnDataUpdatePhase
import com.foxhole.vpn.updates.VpnDataUpdateState
import com.foxhole.vpn.vpnScenarioStatusLabel
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun VpnHome(
    state: VpnUiState,
    onPrimary: ((Long) -> Unit) -> Unit,
    onProfiles: () -> Unit,
    modifier: Modifier = Modifier,
    dataUpdate: VpnDataUpdateState = VpnDataUpdateState(),
    onDataUpdate: () -> Unit = {},
    claimConnectionCue: (Long) -> Boolean = { true },
    appUpdate: VpnAppUpdateState = VpnAppUpdateState(),
    onAppUpdate: () -> Unit = {},
    routingMode: VpnRoutingMode = VpnRoutingMode.WHOLE_DEVICE,
    homeVisible: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var disconnectHapticConnection by remember { mutableStateOf<Long?>(null) }
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { disconnectHapticConnection = null }
    }
    LaunchedEffect(
        state.phase,
        state.hasOwnedTunnel,
        state.hasPendingStart,
        state.connectionId,
        disconnectHapticConnection
    ) {
        val pending = disconnectHapticConnection
        if (pending != null) {
            val stopped = state.disconnectionComplete
            val superseded = homeRequestSuperseded(state, pending)
            if (stopped || superseded) {
                disconnectHapticConnection = null
                if (stopped && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                }
            }
        }
    }
    val onPrimaryWithHaptic: () -> Unit = {
        disconnectHapticConnection = null
        onPrimary { connectionId -> disconnectHapticConnection = connectionId }
    }
    val device = state.deviceLocation.location
    val exit = validatedExitLocation(state)
    val route = remember(device?.latitude, device?.longitude, exit?.latitude, exit?.longitude) {
        GlobeRoute(
            GlobeCoordinates.from(device?.latitude, device?.longitude),
            GlobeCoordinates.from(exit?.latitude, exit?.longitude),
        )
    }
    val arrivalScale = rememberGlobeEntranceScale()
    val planet: @Composable (Modifier) -> Unit = { size ->
        VpnPlanet(
            route, state.isConnected, device, exit, size, connectionId = state.connectionId,
            claimConnectionCue = claimConnectionCue, phase = state.phase,
            homeVisible = homeVisible, scale = arrivalScale
        )
    }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportHeight = (constraints.maxHeight - with(density) { 6.dp.roundToPx() }).coerceAtLeast(0)
        val scroll = maxHeight < 460.dp || density.fontScale > 1.35f ||
            (maxHeight < 590.dp && (appUpdate.showsHomeCard || dataUpdate.showsHomeCard))
        Column(
            Modifier.fillMaxSize().then(if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(horizontal = 16.dp).padding(bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            VpnHomeGlobe(
                state, routingMode, planet, onProfiles, onPrimaryWithHaptic,
                viewportHeight, arrivalScale,
                if (scroll) Modifier else Modifier.weight(1f),
                stars = { viewport -> VpnStarfield(viewport, homeVisible) }
            ) {
                VpnHomeUpdates(dataUpdate, onDataUpdate, appUpdate, onAppUpdate)
            }
        }
    }
}

private fun homeRequestSuperseded(state: VpnUiState, pending: Long?): Boolean =
    state.phase == VpnPhase.ERROR || state.hasPendingStart ||
        state.phase == VpnPhase.CONNECTING || state.phase == VpnPhase.VALIDATING ||
        (state.phase == VpnPhase.CONNECTED && state.connectionId != pending)

private val HomeStatusSpacing = 4.dp

// Keep the globe in place as an optional subscription row appears or disappears.
private val StatusHeightWithExpiry = HorizontalAlignmentLine { a, b -> maxOf(a, b) }
private val ProfileOutlineBottom = HorizontalAlignmentLine { a, b -> maxOf(a, b) }

@Composable
private fun VpnHomeGlobe(
    state: VpnUiState,
    routingMode: VpnRoutingMode,
    planet: @Composable (Modifier) -> Unit,
    onProfiles: () -> Unit,
    onPrimary: () -> Unit,
    viewportHeight: Int,
    arrivalScale: androidx.compose.runtime.FloatState,
    modifier: Modifier,
    stars: @Composable (androidx.compose.runtime.State<StarViewport>) -> Unit,
    updates: @Composable () -> Unit,
) {
    val skyViewport = remember { mutableStateOf(StarViewport()) }
    Layout(modifier = modifier.fillMaxWidth().testTag("vpn-home-globe-area"), content = {
        Column { updates() }
        VpnConnectionStatus(state, routingMode)
        planet(Modifier.testTag("vpn-home-globe"))
        VpnHomeProfile(state, onProfiles)
        VpnHomePrimary(state, onPrimary)
        Box { stars(skyViewport) }
    }) { children, bounds ->
        val loose = bounds.copy(minWidth = 0, minHeight = 0)
        val notices = children[0].measure(loose)
        val status = children[1].measure(loose)
        val profile = children[3].measure(loose)
        val gap = 6.dp.roundToPx()
        val top = notices.height + if (notices.height > 0) gap else 0
        val minimumButton = 48.dp.roundToPx()
        val maximumButton = 88.dp.roundToPx()
        val maxGlobe = minOf(bounds.maxWidth, (if (bounds.hasBoundedHeight) 380.dp else 260.dp).roundToPx())
        val bottomHalo = GlobeCenterYFraction + .4f
        val reserved = top + status[StatusHeightWithExpiry] + profile.height + 2 * gap + HomeStatusSpacing.roundToPx()
        val height = if (bounds.hasBoundedHeight) {
            bounds.maxHeight
        } else {
            maxOf(
                viewportHeight,
                reserved + minimumButton + (minOf(maxGlobe, 80.dp.roundToPx()) * bottomHalo).roundToInt()
            )
        }
        val space = (height - reserved).coerceAtLeast(0)
        val width = minOf(
            maxGlobe,
            ((space - minimumButton).coerceAtLeast(0) / bottomHalo).toInt(),
            (space / (bottomHalo + .22f)).toInt()
        )
        val globe = children[2].measure(Constraints.fixed(width, (width * 410f / 400f).roundToInt()))
        val diameter = (width * .22f).roundToInt().coerceIn(minimumButton, maximumButton).coerceAtMost(bounds.maxWidth)
        val primary = children[4].measure(Constraints.fixed(diameter, diameter))
        val contentHeight = reserved + (width * bottomHalo).roundToInt() + primary.height
        val spare = (height - contentHeight).coerceAtLeast(0)
        val globeY = top + (spare * .34f).roundToInt()
        val statusY = globeY + (width * bottomHalo).roundToInt() + gap
        val profileY = statusY + status.height + HomeStatusSpacing.roundToPx()
        val outlineBottom = profileY + profile[ProfileOutlineBottom]
        val primaryY = maxOf(profileY + profile.height, (outlineBottom + height - primary.height) / 2)
        // Give the sky its own paint area. The notices, status and controls keep their measured positions.
        val skyWidth = minOf(bounds.maxWidth + 16.dp.roundToPx(), (width * 1.34f).roundToInt())
        // Let the faded edge reach behind the toolbar when there is no update card.
        val skyTop = if (notices.height == 0) -24.dp.roundToPx() else top
        val skyBottom = minOf(height, statusY - 2.dp.roundToPx()).coerceAtLeast(skyTop)
        skyViewport.value = StarViewport(width, globeY - skyTop + width * GlobeCenterYFraction)
        val sky = children[5].measure(Constraints.fixed(skyWidth, skyBottom - skyTop))
        layout(bounds.maxWidth, height) {
            sky.placeRelative((bounds.maxWidth - skyWidth) / 2, skyTop, zIndex = -1f)
            notices.placeRelative(0, 0)
            globe.placeRelative((bounds.maxWidth - globe.width) / 2, globeY)
            status.placeRelativeWithLayer((bounds.maxWidth - status.width) / 2, statusY) {
                alpha = homeArrivalAlpha(arrivalScale.floatValue)
            }
            profile.placeRelativeWithLayer((bounds.maxWidth - profile.width) / 2, profileY) {
                alpha = homeArrivalAlpha(arrivalScale.floatValue)
            }
            primary.placeRelativeWithLayer((bounds.maxWidth - primary.width) / 2, primaryY) {
                alpha = homeArrivalAlpha(arrivalScale.floatValue)
            }
        }
    }
}

private val VpnAppUpdateState.showsHomeCard get() = phase in setOf(
    VpnAppUpdatePhase.AVAILABLE, VpnAppUpdatePhase.DOWNLOADING,
    VpnAppUpdatePhase.VERIFYING, VpnAppUpdatePhase.READY, VpnAppUpdatePhase.ERROR
)

private val VpnDataUpdateState.showsHomeCard get() = phase in setOf(
    VpnDataUpdatePhase.AVAILABLE, VpnDataUpdatePhase.DOWNLOADING, VpnDataUpdatePhase.VERIFYING,
    VpnDataUpdatePhase.UPDATED,
)

@Composable
private fun VpnHomeUpdates(
    dataUpdate: VpnDataUpdateState,
    onDataUpdate: () -> Unit,
    appUpdate: VpnAppUpdateState,
    onAppUpdate: () -> Unit
) {
    if (appUpdate.showsHomeCard) {
        Spacer(Modifier.height(4.dp))
        VpnAppUpdateCard(appUpdate, onAppUpdate)
    }
    if (dataUpdate.showsHomeCard) {
        Spacer(Modifier.height(4.dp))
        VpnDataUpdateStatus(dataUpdate, onDataUpdate)
    }
}

@Composable
private fun VpnHomeProfile(state: VpnUiState, onProfiles: () -> Unit) {
    val colors = LocalVpnColors.current
    val nameStyle = MaterialTheme.typography.titleMedium
    val presses = remember { MutableInteractionSource() }
    val openProfile = vpnConnectionButtonClick(state.isReady, onProfiles)
    Box(
        Modifier.heightIn(min = 48.dp).testTag("vpn-home-profile")
            .clickable(
                enabled = state.isReady,
                role = Role.Button,
                interactionSource = presses,
                indication = null,
                onClick = openProfile
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            Modifier.testTag("vpn-home-profile-outline")
                .layout { measurable, constraints ->
                    val outline = measurable.measure(constraints)
                    layout(outline.width, outline.height, mapOf(ProfileOutlineBottom to outline.height)) {
                        outline.placeRelative(0, 0)
                    }
                }.clip(CircleShape).background(colors.background)
                .border(
                    1.dp,
                    if (colors.monochrome) colors.foreground else colors.border,
                    CircleShape
                ).indication(presses, ripple())
                .padding(horizontal = 10.dp, vertical = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                state.selectedProfile?.name ?: stringResource(if (state.profiles.isEmpty()) R.string.vpn_profile_none else R.string.vpn_profile_select),
                style = nameStyle.copy(
                    lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                        alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                        trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                    )
                ),
                color = colors.foreground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun VpnHomePrimary(state: VpnUiState, onPrimary: () -> Unit) {
    val status = stringResource(statusLabel(state.phase))
    val action = stringResource(primaryLabel(state))
    val stoppingAction = primaryAction(state) == VpnPrimaryAction.DISCONNECT
    val enabled = primaryActionEnabled(state)
    Button(
        onClick = vpnConnectionButtonClick(enabled, onPrimary),
        enabled = enabled,
        modifier = Modifier.fillMaxSize().testTag("vpn-home-primary").semantics {
            contentDescription = action
            stateDescription = status
        },
        shape = CircleShape,
        contentPadding = PaddingValues(0.dp),
        colors = vpnPrimaryButtonColors(stoppingAction),
    ) {
        Icon(
            painterResource(if (stoppingAction) R.drawable.lin_player_stop else R.drawable.lin_player_play),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(.55f)
        )
    }
    /* Previous labeled control kept for design comparison.
    Spacer(Modifier.height(6.dp))
    val status = stringResource(statusLabel(state.phase))
    val stoppingAction = primaryAction(state) == VpnPrimaryAction.DISCONNECT
    Button(
        onClick = onPrimary,
        enabled = primaryActionEnabled(state),
        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).semantics { stateDescription = status },
        colors = vpnPrimaryButtonColors(stoppingAction),
    ) {
        Icon(painterResource(if (stoppingAction) R.drawable.lin_player_stop else R.drawable.lin_player_play),
            contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(5.dp))
        Text(stringResource(primaryLabel(state)), style = MaterialTheme.typography.labelLarge)
    }
     */
}

@Composable
private fun VpnConnectionStatus(state: VpnUiState, routingMode: VpnRoutingMode) {
    val colors = LocalVpnColors.current
    val locales = LocalConfiguration.current.locales
    val locale = if (locales.isEmpty) Locale.ROOT else locales[0]
    val zone = ZoneId.systemDefault()
    val expiresAt = state.selectedProfile?.subscriptionExpiresAt
    val expiry = remember(expiresAt, locale, zone) { formatSubscriptionExpiry(expiresAt, locale, zone) }
    val showStatus = state.showsRuntimeStatus
    val status = stringResource(if (showStatus) statusLabel(state.phase) else R.string.vpn_loading)
    val displayStatus = status.uppercase(locale)
    val scenario = stringResource(vpnScenarioStatusLabel(routingMode))
    val density = LocalDensity.current
    val statusStyle = MaterialTheme.typography.bodyLarge
    val infoStyle = MaterialTheme.typography.bodySmall
    // Stable slots include room for single-line font metrics and the badge's vertical insets.
    val statusHeight = with(density) { statusStyle.lineHeight.toDp() + 4.sp.toDp() }
    val infoHeight = with(density) { maxOf(infoStyle.lineHeight.toDp(), 12.sp.toDp() + 4.dp) + 4.sp.toDp() }
    val expiryHeight = with(density) { infoStyle.lineHeight.toDp() + 4.sp.toDp() }
    val pendingExpiry = reserveStartupExpiry(
        state.startupExpiryOwnerKey,
        state.selectedProfileId,
        state.isReady || state.selectedProfile != null
    )
    val hasExpiryLine = expiry != null || pendingExpiry
    val statusColor = connectionStatusColor(state, colors, showStatus)
    Column(
        Modifier.fillMaxWidth().testTag("vpn-home-status").layout { measurable, constraints ->
            val rows = measurable.measure(constraints)
            val fullHeight = rows.height + if (hasExpiryLine) 0 else expiryHeight.roundToPx() + HomeStatusSpacing.roundToPx()
            layout(rows.width, rows.height, mapOf(StatusHeightWithExpiry to fullHeight)) { rows.placeRelative(0, 0) }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(HomeStatusSpacing)
    ) {
        ConnectionStatusDetails(
            statusHeight,
            displayStatus,
            statusColor,
            scenario,
            status,
            routingMode,
            showStatus,
            state
        )
        if (state.selectedProfile != null || !state.isReady) {
            Box(Modifier.height(infoHeight), contentAlignment = Alignment.Center) {
                state.selectedProfile?.let { VpnProtocolBadge(it.protocol) }
            }
        }
        if (hasExpiryLine) {
            Box(Modifier.height(expiryHeight).testTag("vpn-home-expiry-line"), contentAlignment = Alignment.Center) {
                if (expiry != null) {
                    Text(
                        stringResource(R.string.vpn_subscription_until, expiry),
                        style = infoStyle,
                        color = colors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Box(
                        Modifier.size(width = 72.dp, height = 5.dp).testTag("vpn-home-expiry-placeholder")
                            .background(colors.border.copy(alpha = .6f), CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun ScenarioStatusText(
    label: String,
    color: Color,
    routingMode: VpnRoutingMode,
    displayStatus: String,
    showStatus: Boolean,
    state: VpnUiState,
) {
    VpnScenarioConnectionText(
        label,
        color,
        routingMode,
        modifier = Modifier.fillMaxWidth(),
        pending = label == displayStatus && (
            !showStatus || state.phase == VpnPhase.CONNECTING ||
                state.phase == VpnPhase.VALIDATING || state.phase == VpnPhase.STOPPING
            )
    )
}

@Composable
private fun ConnectionStatusDetails(
    statusHeight: Dp,
    displayStatus: String,
    statusColor: Color,
    scenario: String,
    status: String,
    routingMode: VpnRoutingMode,
    showStatus: Boolean,
    state: VpnUiState,
) {
    Box(Modifier.fillMaxWidth().height(statusHeight), contentAlignment = Alignment.Center) {
        Crossfade(
            targetState = displayStatus to statusColor,
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString("$scenario. $status") },
            animationSpec = tween(durationMillis = 120),
            label = "vpn-connection-status",
        ) { (label, color) ->
            ScenarioStatusText(label, color, routingMode, displayStatus, showStatus, state)
        }
    }
}

@Composable
private fun connectionStatusColor(state: VpnUiState, colors: VpnColors, showStatus: Boolean): Color =
    when {
        state.isConnected -> colors.connected
        state.phase == VpnPhase.ERROR -> vpnDeleteColor()
        showStatus && state.phase == VpnPhase.IDLE && !state.hasOwnedTunnel && !state.hasPendingStart -> vpnDeleteColor()
        else -> colors.foreground
    }

@Composable
private fun VpnDataUpdateStatus(state: VpnDataUpdateState, onClick: () -> Unit) {
    val title = when (state.phase) {
        VpnDataUpdatePhase.DOWNLOADING -> R.string.vpn_data_update_downloading
        VpnDataUpdatePhase.VERIFYING -> R.string.vpn_data_update_verifying
        VpnDataUpdatePhase.UPDATED -> R.string.vpn_data_update_done
        else -> R.string.vpn_data_update_available
    }
    val progress = if (state.phase == VpnDataUpdatePhase.DOWNLOADING && state.totalBytes > 0) {
        (state.downloadedBytes.toDouble() / state.totalBytes).toFloat().coerceIn(0f, 1f)
    } else {
        null
    }
    val detail = when (state.phase) {
        VpnDataUpdatePhase.DOWNLOADING -> if (progress != null) {
            stringResource(R.string.vpn_data_update_percent, (progress * 100).toInt())
        } else {
            stringResource(R.string.vpn_data_update_downloading)
        }
        VpnDataUpdatePhase.VERIFYING -> stringResource(R.string.vpn_data_update_verifying_detail)
        VpnDataUpdatePhase.UPDATED -> stringResource(R.string.vpn_data_update_done_detail)
        else -> stringResource(R.string.vpn_data_update_available_detail)
    }
    VpnDataUpdateCard(
        title = stringResource(title),
        subtitle = detail,
        progress = progress,
        busy = state.isBusy,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        enabled = !state.isBusy && state.phase != VpnDataUpdatePhase.UPDATED,
    )
}

@Composable
internal fun VpnBrand() {
    val first = "FOXHOLE"
    val second = "VPN"
    val gap = 6.dp
    val colors = LocalVpnColors.current
    val secondary = when {
        colors.monochrome -> MaterialTheme.colorScheme.secondary
        !colors.light -> Color(0xFFF07A14)
        else -> colors.muted
    }
    val base = MaterialTheme.typography.titleLarge
    val measurer = rememberTextMeasurer()
    val words = remember(base, measurer) {
        listOf(first, second).sumOf { measurer.measure(it, base, maxLines = 1, softWrap = false).size.width }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(vpnFoxArtwork()),
            contentDescription = null,
            modifier = Modifier.size(24.dp).testTag("vpn-home-brand-logo"),
        )
        BoxWithConstraints(Modifier.weight(1f).clearAndSetSemantics { text = AnnotatedString("FOXHOLE VPN") }) {
            val room = with(LocalDensity.current) { (constraints.maxWidth - gap.roundToPx() - 2).coerceAtLeast(1) }
            val factor = (room.toFloat() / words.coerceAtLeast(1)).coerceIn(.1f, 1f)
            val style = base.copy(fontSize = base.fontSize * factor, lineHeight = base.lineHeight * factor)
            Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    first,
                    Modifier.alignByBaseline(),
                    style = style,
                    color = colors.foreground,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    second,
                    Modifier.alignByBaseline(),
                    style = style,
                    color = secondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
