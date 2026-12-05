package com.foxhole.vpn

import com.foxhole.vpn.engine.EngineFailure
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.EngineSnapshot

internal data class PendingRuntimeUiFailure(val generation: Long, val resource: Int)

internal fun projectVpnRuntime(
    current: VpnUiState,
    snapshot: EngineSnapshot,
    generation: Long,
    pendingStart: Boolean,
    pendingFailure: PendingRuntimeUiFailure?,
    profileStoreFault: String?,
    runtimeMessage: (EngineFailure) -> String,
    resourceMessage: (Int) -> String,
): VpnUiState {
    val terminal = pendingFailure?.takeIf { it.generation == generation }?.let { resourceMessage(it.resource) }
    val matchingOwner = snapshot.commandTicket != null && snapshot.commandTicket == generation
    val ownedError = snapshot.phase == EnginePhase.ERROR && snapshot.hasOwnedTunnel
    val phase = snapshot.projectPhase(matchingOwner, ownedError, profileStoreFault, terminal, pendingStart)
    val message = snapshot.projectMessage(profileStoreFault, terminal, matchingOwner, ownedError, runtimeMessage)
    return current.copy(
        isReady = current.isReady && profileStoreFault == null,
        phase = phase,
        hasOwnedTunnel = snapshot.hasOwnedTunnel,
        hasPendingStart = pendingStart,
        canRestartDuringStop = snapshot.phase == EnginePhase.STOPPING && !pendingStart && terminal == null && profileStoreFault == null,
        hasDefaultDnsFallback = phase == VpnPhase.CONNECTED && matchingOwner && snapshot.hasDefaultDnsFallback,
        connectionId = snapshot.commandTicket.takeIf { snapshot.hasOwnedTunnel },
        location = snapshot.location?.takeIf { matchingOwner && phase == VpnPhase.CONNECTED && !pendingStart }?.asVpnLocation(),
        message = message,
    )
}

private fun EngineSnapshot.projectPhase(
    matchingOwner: Boolean,
    ownedError: Boolean,
    profileStoreFault: String?,
    terminal: String?,
    pendingStart: Boolean,
): VpnPhase =
    when {
        ownedError -> VpnPhase.ERROR
        profileStoreFault != null -> if (pendingStart || phase in setOf(EnginePhase.CONNECTING, EnginePhase.VALIDATING, EnginePhase.STOPPING)) {
            VpnPhase.STOPPING
        } else {
            VpnPhase.ERROR
        }
        terminal != null -> if (hasOwnedTunnel || phase in setOf(EnginePhase.CONNECTING, EnginePhase.VALIDATING, EnginePhase.CONNECTED, EnginePhase.STOPPING)) {
            VpnPhase.STOPPING
        } else {
            VpnPhase.ERROR
        }
        pendingStart -> if (hasOwnedTunnel) VpnPhase.STOPPING else VpnPhase.CONNECTING
        !matchingOwner && phase in setOf(EnginePhase.CONNECTING, EnginePhase.VALIDATING, EnginePhase.CONNECTED) -> VpnPhase.STOPPING
        else -> VpnPhase.valueOf(phase.name)
    }

private fun EngineSnapshot.projectMessage(profileStoreFault: String?, terminal: String?, matchingOwner: Boolean, ownedError: Boolean, runtimeMessage: (EngineFailure) -> String): String? =
    when {
        failure == EngineFailure.STOP -> runtimeMessage(EngineFailure.STOP)
        profileStoreFault != null -> profileStoreFault
        terminal != null -> terminal
        matchingOwner || ownedError -> failure?.let(runtimeMessage)
        else -> null
    }
