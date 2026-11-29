package com.foxhole.vpn

import android.content.Context
import android.net.VpnService
import com.foxhole.vpn.appupdates.VpnUpdateResumeStore
import com.foxhole.vpn.appupdates.VpnUpdateResumeTicket
import com.foxhole.vpn.appupdates.vpnUpdateConfigurationDigest
import com.foxhole.vpn.appupdates.vpnUpdateResumeAllowed
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

internal class VpnUpdateReconnect(
    private val context: Context,
    private val commands: ConnectionCommandFence,
    private val state: StateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val storeSnapshot: () -> ProfileStoreState,
    private val healthy: () -> Boolean,
    private val licenseAccepted: () -> Boolean,
    private val awaitReady: suspend () -> Unit,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
    private val showMessage: (Int) -> Unit,
    private val connectSelected: () -> Unit,
) {
    private val updateResume = VpnUpdateResumeStore(context)
    private var updateResumeStartTicket: Long? = null

    fun clearForManualAction() {
        updateResumeStartTicket = null
        updateResume.cancel()
    }

    fun failureResource(ticket: Long, defaultResource: Int): Int {
        if (updateResumeStartTicket != ticket) return defaultResource
        updateResumeStartTicket = null
        return R.string.vpn_app_update_reconnect_required
    }

    suspend fun arm(targetVersionCode: Long) = withContext(Dispatchers.IO) {
        val operationContext = currentCoroutineContext()
        synchronized(commands) {
            operationContext.ensureActive()
            val snapshot = engine.value
            val profile = storeSnapshot().profiles.firstOrNull { it.id == snapshot.profileId }
            val active = targetVersionCode > BuildConfig.VERSION_CODE && state.value.isConnected && snapshot.phase == EnginePhase.CONNECTED && snapshot.hasOwnedTunnel &&
                snapshot.commandTicket == commands.currentGeneration() && profile?.id == storeSnapshot().selectedProfileId &&
                healthy()
            val ticket = profile?.takeIf { active }?.let {
                VpnUpdateResumeTicket(it.id, updateResumeDigest(it), targetVersionCode, System.currentTimeMillis())
            }
            val saved = updateResume.arm(ticket)
            operationContext.ensureActive()
            saved
        }
    }

    fun cancel() = synchronized(commands) { updateResume.cancel() }

    suspend fun resume(): Unit = withContext(Dispatchers.IO) {
        val operationContext = currentCoroutineContext()
        awaitReady()
        synchronized(commands) {
            operationContext.ensureActive()
            val ticket = updateResume.read() ?: return@synchronized
            if (ticket.targetVersionCode != BuildConfig.VERSION_CODE.toLong()) return@synchronized
            val profile = storeSnapshot().profiles.firstOrNull { it.id == ticket.profileId }
            val idle = canResumeFromIdle()
            val allowed = idle && licenseAccepted() && healthy() &&
                profile?.id == storeSnapshot().selectedProfileId && VpnService.prepare(context) == null &&
                vpnUpdateResumeAllowed(
                    ticket,
                    BuildConfig.VERSION_CODE.toLong(),
                    profile?.id,
                    profile?.let(::updateResumeDigest),
                    System.currentTimeMillis()
                )
            if (!allowed) {
                updateResume.cancel()
                if (idle) showMessage(R.string.vpn_app_update_reconnect_required)
                return@synchronized
            }
            if (!updateResume.consume(ticket)) {
                showMessage(R.string.vpn_app_update_reconnect_required)
                return@synchronized
            }
            operationContext.ensureActive()
            connectSelected()
            if (commands.hasPendingStart()) updateResumeStartTicket = commands.currentGeneration()
        }
    }

    private fun updateResumeDigest(profile: VpnProfile): String = vpnUpdateConfigurationDigest(
        listOf(profile.protocol, profile.insecureTlsConsent.toString(), profile.normalizedConfigJson, profile.selectedProtocolOptionId.orEmpty()) +
            profile.protocolOptions.flatMap { listOf(it.id, it.normalizedConfigJson) }
    )

    private fun canResumeFromIdle(): Boolean =
        state.value.phase in setOf(VpnPhase.IDLE, VpnPhase.ERROR) && !state.value.canDisconnect &&
            !pendingRuntimeStart(engine.value) && !engine.value.hasOwnedTunnel
}
