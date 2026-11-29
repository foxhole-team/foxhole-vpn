package com.foxhole.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.router.RouterAutomaticPause
import com.foxhole.vpn.router.RouterBoundDialPlan
import com.foxhole.vpn.router.RouterDialCandidate
import com.foxhole.vpn.router.RouterHomePhoneController
import com.foxhole.vpn.router.RouterHomePhoneSnapshot
import com.foxhole.vpn.router.RouterPausedPhone
import com.foxhole.vpn.router.RouterPhoneSession
import com.foxhole.vpn.router.prepareResolvedRouterDialCandidate
import com.foxhole.vpn.router.routerAutomaticProfilesProtected
import com.foxhole.vpn.router.routerConnectedPhone
import com.foxhole.vpn.router.routerDialPlanCurrent
import com.foxhole.vpn.router.routerResumeOwned
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

internal class VpnRouterPhoneController(
    private val context: Context,
    private val commands: ConnectionCommandFence,
    private val state: StateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val smartStarts: VpnRouterSmartStarts,
    private val storeSnapshot: () -> ProfileStoreState,
    private val healthy: () -> Boolean,
    private val awaitReady: suspend () -> Unit,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
    private val licenseAccepted: () -> Boolean,
    private val connectSelected: () -> Unit,
    private val disconnect: () -> Unit,
    private val requestStartNow: (String, Long) -> Unit,
    private val pauseTunnel: () -> Unit,
    private val publishPendingStart: () -> Unit,
) : RouterHomePhoneController {
    override val changes = state
    override val manualGeneration = smartStarts.manualGeneration

    override fun resume(receipt: RouterPausedPhone, plan: RouterBoundDialPlan?) = resumeWithAuthority(receipt, plan)
    override fun forget(receipt: RouterPausedPhone) = smartStarts.forgetPause(receipt)

    fun connectManually(receipt: RouterPausedPhone, stillAllowed: () -> Boolean): Boolean = synchronized(
        commands
    ) {
        val ui = state.value
        val runtimeState = engine.value
        val retryable = ui.phase == VpnPhase.ERROR && !runtimeState.hasOwnedTunnel && !pendingRuntimeStart(runtimeState)
        if (!smartStarts.ownsPause(receipt) || (!snapshot().idle && !retryable)) return@synchronized false
        if (!ui.isReady || !healthy()) return@synchronized false
        if (!stillAllowed() || !licenseAccepted()) return@synchronized false
        val before = commands.currentGeneration()
        connectSelected()
        commands.currentGeneration() != before
    }
    override fun snapshot(): RouterHomePhoneSnapshot = synchronized(commands) {
        val ui = state.value
        val snapshot = engine.value
        RouterHomePhoneSnapshot(
            ui.selectedProfileId,
            ui.profileRevision,
            routerConnectedPhone(
                ui,
                snapshot,
                commands.currentGeneration(),
                pendingRuntimeStart(snapshot),
                healthy()
            ),
            ui.phase == VpnPhase.IDLE && !ui.canDisconnect && !pendingRuntimeStart(snapshot) && !snapshot.hasOwnedTunnel,
            ui.selectedProfileId?.takeIf {
                ui.isReady && healthy() && ui.phase in setOf(VpnPhase.CONNECTING, VpnPhase.VALIDATING) &&
                    (pendingRuntimeStart(snapshot) || snapshot.phase in setOf(EnginePhase.CONNECTING, EnginePhase.VALIDATING) && snapshot.commandTicket == commands.currentGeneration() && snapshot.profileId == it)
            }
                ?.let { RouterPhoneSession(it, ui.profileRevision, commands.currentGeneration()) }
        )
    }

    override fun pause(owner: RouterAutomaticPause): RouterPausedPhone? = synchronized(commands) {
        val current = snapshot().connected ?: return@synchronized null
        if (current != owner.owner) return@synchronized null
        commands.stop { pauseTunnel() }
        RouterPausedPhone(
            owner,
            commands.currentGeneration(),
            smartStarts.manualGeneration.value
        ).also { smartStarts.pausedPhone = it }
    }

    fun resumeWithAuthority(
        receipt: RouterPausedPhone,
        plan: RouterBoundDialPlan? = null,
        smartAuthority: (() -> Boolean)? = null,
        smartNetworkHandle: Long? = null,
        smartReserved: ((RouterPhoneSession) -> Unit)? = null
    ): RouterPhoneSession? {
        val selected = receipt.ownership.owner.profileId
        val ticket = synchronized(commands) {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            val anotherVpn = manager?.allNetworks?.any { network ->
                manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            } != false
            if (!eligibleForResume(receipt, anotherVpn)) {
                return@synchronized null
            }
            val profile = storeSnapshot().profiles.singleOrNull { it.id == selected } ?: return@synchronized null
            if (plan != null) {
                if (!routerDialPlanCurrent(plan, profile, state.value.profileRevision, android.os.SystemClock.elapsedRealtime()) || plan.owner != receipt.ownership.owner) {
                    return@synchronized null
                }
            }
            val physical = if (smartAuthority != null) smartNetworkHandle?.let(smartStarts::underlay) ?: return@synchronized null else null
            if (smartAuthority?.invoke() == false) return@synchronized null
            val reserved = commands.reserveStartIfCurrent(receipt.stopGeneration) ?: return@synchronized null
            if (smartAuthority != null && physical != null) {
                smartStarts.reserve(
                    reserved,
                    selected,
                    receipt.ownership.owner.profileRevision,
                    receipt.manualGeneration,
                    physical.networkHandle,
                    smartAuthority
                )
            }
            smartStarts.pausedPhone = null
            smartStarts.prepareLease(reserved, plan)
            publishPendingStart()
            reserved
        } ?: return null
        val resumed = RouterPhoneSession(selected, receipt.ownership.owner.profileRevision, ticket)
        smartReserved?.invoke(resumed)
        requestStartNow(selected, ticket)
        return resumed
    }

    fun connectedProfile(): com.foxhole.vpn.router.RouterConnectedProfile? = synchronized(commands) {
        val ui = state.value
        val engine = engine.value
        val session = com.foxhole.vpn.router.routerConnectedPhone(
            ui,
            engine,
            commands.currentGeneration(),
            pendingRuntimeStart(engine),
            healthy()
        ) ?: return@synchronized null
        val network = engine.validatedNetworkHandle ?: return@synchronized null
        val profile = storeSnapshot().profiles.singleOrNull { it.id == session.profileId } ?: return@synchronized null
        com.foxhole.vpn.router.RouterConnectedProfile(
            profile.id,
            com.foxhole.vpn.router.routerProfileDigest(profile.normalizedConfigJson),
            session.connectionId.toString(),
            network
        )
    }

    fun disconnectIfCurrent(expected: com.foxhole.vpn.router.RouterConnectedProfile) = synchronized(
        commands
    ) {
        if (connectedProfile() == expected) disconnect()
    }

    fun importedProfileReference(configSha256: String): Pair<String, String>? = synchronized(commands) {
        storeSnapshot().profiles.singleOrNull {
            it.sourceUrl == null && com.foxhole.vpn.router.routerProfileDigest(it.normalizedConfigJson) == configSha256
        }
            ?.let { it.id to configSha256 }
    }

    override suspend fun dialCandidate(
        owner: RouterPhoneSession,
        resolver: suspend (String) -> List<java.net.InetAddress>
    ): RouterDialCandidate {
        awaitReady()
        fun owned(): Boolean = owner.connectionId == commands.currentGeneration() || smartStarts.pausedPhone?.let { receipt ->
            receipt.ownership.owner == owner && routerAutomaticProfilesProtected(
                receipt,
                commands.currentGeneration(),
                smartStarts.manualGeneration.value,
                state.value.selectedProfileId,
                state.value.profileRevision
            )
        } == true
        val (profile, manual) = synchronized(commands) {
            require(
                healthy() && state.value.profileRevision == owner.profileRevision && storeSnapshot().selectedProfileId == owner.profileId && owned()
            )
            requireNotNull(storeSnapshot().profiles.singleOrNull { it.id == owner.profileId }) to smartStarts.manualGeneration.value
        }
        fun checkOwner() = synchronized(commands) {
            require(
                owned() && smartStarts.manualGeneration.value == manual && state.value.profileRevision == owner.profileRevision &&
                    storeSnapshot().profiles.singleOrNull { it.id == owner.profileId } == profile
            )
        }
        return withContext(
            Dispatchers.IO
        ) { prepareResolvedRouterDialCandidate(profile, owner, resolver, ::checkOwner) }
    }

    private fun eligibleForResume(receipt: RouterPausedPhone, anotherVpn: Boolean): Boolean =
        routerResumeOwned(
            receipt,
            smartStarts.pausedPhone,
            state.value,
            engine.value,
            commands.currentGeneration(),
            smartStarts.manualGeneration.value,
            pendingRuntimeStart(engine.value),
            healthy(),
            anotherVpn
        ) && VpnService.prepare(context) == null
}
