package com.foxhole.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.foxhole.core.runtime.PreparedVpnConfig
import com.foxhole.core.runtime.VpnEngineConfig
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.router.RouterBoundDialPlan
import com.foxhole.vpn.router.RouterPausedPhone
import com.foxhole.vpn.router.routerAutomaticProfilesProtected
import com.foxhole.vpn.router.routerDialPlanCurrent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

internal class VpnRouterSmartStarts(
    private val context: Context,
    private val commands: ConnectionCommandFence,
    private val state: StateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val storedSelection: () -> String?,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
) {
    private val routerManualMutable = MutableStateFlow(0L)
    val manualGeneration: StateFlow<Long> = routerManualMutable
    var pausedPhone: RouterPausedPhone? = null

    private var routerPreparedStart: Pair<Long, RouterBoundDialPlan>? = null
    var launchingLease: Pair<Long, RouterBoundDialPlan>? = null
        private set

    val ticket: Long? get() = routerSmartStart?.ticket
    fun reservation(
        ticket: Long
    ): RouterOwnedStartTicket? = routerSmartStart?.takeIf { it.ticket == ticket }?.reservation
    fun reserve(ticket: Long, profile: String, revision: Long, manual: Long, underlay: Long, authority: () -> Boolean) {
        routerSmartStart = RouterSmartStart(ticket, profile, revision, manual, underlay, authority)
    }

    fun prepareLease(ticket: Long, plan: RouterBoundDialPlan?) {
        routerPreparedStart = plan?.let { ticket to it }
        launchingLease = routerPreparedStart
    }

    fun manualAction() {
        routerSmartStart = null
        pausedPhone = null
        routerPreparedStart = null
        launchingLease = null
        routerManualMutable.value += 1
    }

    private class RouterSmartStart(
        val ticket: Long,
        val profile: String,
        val revision: Long,
        val manual: Long,
        val underlay: Long,
        val authority: () -> Boolean
    ) {
        val reservation = RouterOwnedStartTicket(ticket)
    }

    @Volatile private var routerSmartStart: RouterSmartStart? = null
    fun ownsPause(value: RouterPausedPhone): Boolean = synchronized(commands) {
        pausedPhone == value && routerAutomaticProfilesProtected(
            value,
            commands.currentGeneration(),
            routerManualMutable.value,
            state.value.selectedProfileId,
            state.value.profileRevision
        )
    }
    fun startPending(ticket: Long): Boolean = synchronized(commands) {
        val owner = routerSmartStart ?: return@synchronized false
        owner.ticket == ticket && engine.value.phase != EnginePhase.ERROR && commands.isCurrent(ticket) && owner.manual == routerManualMutable.value &&
            owner.profile == storedSelection() && owner.revision == state.value.profileRevision
    }
    fun underlay(handle: Long): android.net.Network? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val active = manager.activeNetwork ?: return null
        if (active.networkHandle != handle || !smartInternetCapabilities(manager.getNetworkCapabilities(active))) return null
        if (manager.allNetworks.any {
                manager.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == true
            }
        ) {
            return null
        }
        return active
    }
    private fun smartInternetCapabilities(caps: android.net.NetworkCapabilities?): Boolean {
        if (caps == null || !caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)
        ) {
            return false
        }
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) !=
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
    }
    fun frameCurrent(
        ticket: Long?,
        network: android.net.Network?,
        established: Boolean
    ): Boolean = synchronized(
        commands
    ) {
        if (ticket == null) return@synchronized true
        if (!commands.isCurrent(ticket)) return@synchronized false
        val owner = routerSmartStart?.takeIf { it.ticket == ticket } ?: return@synchronized true
        if (!startPending(ticket) || !owner.authority()) return@synchronized false
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return@synchronized false
        val physical = manager.allNetworks.singleOrNull { it.networkHandle == owner.underlay } ?: return@synchronized false
        if (!smartInternetCapabilities(manager.getNetworkCapabilities(physical)) ||
            network != null && network != physical
        ) {
            return@synchronized false
        }
        established || underlay(owner.underlay) == physical
    }
    fun trackingStart(receipt: RouterPausedPhone, ticket: Long): Boolean = synchronized(commands) {
        val reservation = routerSmartStart?.takeIf { it.ticket == ticket }?.reservation
        (if (reservation == null) commands.isCurrent(ticket) else reservation.current(commands) != null) && routerManualMutable.value == receipt.manualGeneration &&
            state.value.selectedProfileId == receipt.ownership.owner.profileId &&
            state.value.profileRevision == receipt.ownership.owner.profileRevision && state.value.phase != VpnPhase.CONNECTED
    }
    fun recover(receipt: RouterPausedPhone, ticket: Long): RouterPausedPhone? = synchronized(
        commands
    ) {
        val ui = state.value
        val runtimeState = engine.value
        val reservation = routerSmartStart?.takeIf { it.ticket == ticket }?.reservation
        val rejected = reservation?.rejectedAt
        val retry = if (reservation == null) ticket else reservation.current(commands) ?: return@synchronized null
        if (rejected == null && ui.phase != VpnPhase.ERROR && runtimeState.phase != EnginePhase.ERROR) return@synchronized null
        if (runtimeState.hasOwnedTunnel || pendingRuntimeStart(runtimeState)) return@synchronized null
        if (routerManualMutable.value != receipt.manualGeneration || !commands.isCurrent(retry)) return@synchronized null
        if (ui.selectedProfileId != receipt.ownership.owner.profileId || ui.profileRevision != receipt.ownership.owner.profileRevision) {
            return@synchronized null
        }
        routerSmartStart = null
        receipt.copy(stopGeneration = retry).also { pausedPhone = it }
    }
    fun frameEstablished(ticket: Long?) = synchronized(commands) {
        if (routerSmartStart?.ticket == ticket) routerSmartStart = null
    }
    fun cancel(ticket: Long) = synchronized(commands) {
        if (routerSmartStart?.ticket == ticket) {
            commands.abandon(ticket)
            routerSmartStart = null
        }
    }

    fun forgetPause(receipt: RouterPausedPhone) = synchronized(commands) {
        if (pausedPhone == receipt) pausedPhone = null
    }

    fun configuration(profile: VpnProfile, ticket: Long): PreparedVpnConfig {
        val prepared = synchronized(commands) {
            val start = routerPreparedStart ?: return@synchronized null
            require(
                start.first == ticket && commands.isCurrent(ticket) && engine.value.commandTicket == ticket &&
                    routerDialPlanCurrent(start.second, profile, state.value.profileRevision, android.os.SystemClock.elapsedRealtime())
            )
            routerPreparedStart = null
            start.second.prepared
        }
        return prepared ?: VpnEngineConfig.prepare(profile)
    }
}
