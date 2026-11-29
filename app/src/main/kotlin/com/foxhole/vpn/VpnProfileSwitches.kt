package com.foxhole.vpn

import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal class VpnProfileSwitches(
    private val scope: CoroutineScope,
    private val store: VpnProfileStorage,
    private val commands: ConnectionCommandFence,
    private val ui: MutableStateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val smartStarts: VpnRouterSmartStarts,
    private val startDispatcher: VpnStartDispatcher,
    private val protocolChoices: VpnProtocolChoices,
    private val persistence: VpnProfilePersistence,
    private val awaitReady: suspend () -> Unit,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
    private val publish: (ProfileStoreState) -> Unit,
    private val clearFailure: () -> Unit,
    private val rejectStart: (Long) -> Unit,
    private val storageError: () -> Unit,
) {
    fun selectProfile(id: String) {
        val current = ui.value
        if (!store.healthy || !current.canSelect(id)) return
        synchronized(commands) { smartStarts.manualAction() }
        val ticket = if (current.isConnected) commands.reserveStart() else null
        if (ticket != null) {
            commands.applyCurrent(ticket) {
                ui.update { it.copy(phase = VpnPhase.STOPPING, location = null) }
            }
        }
        scope.launch {
            awaitReady()
            if (ticket != null && !commands.isCurrent(ticket)) return@launch
            try {
                persistence.persist(ticket) {
                    require(it.profiles.any { profile -> profile.id == id })
                    it.copy(selectedProfileId = id)
                }
                if (ticket != null) startDispatcher.prepareAndStart(id, ticket)
            } catch (cancelled: CancellationException) { throw cancelled } catch (_: Exception) {
                if (ticket != null) {
                    rejectStart(ticket)
                } else {
                    storageError()
                }
            }
        }
    }

    suspend fun selectProtocol(profileId: String, optionId: String) {
        awaitReady()
        if (protocolChoiceAction(ui.value, profileId, optionId) != ProtocolChoiceAction.IMMEDIATE) return
        synchronized(commands) { smartStarts.manualAction() }
        val generation = commands.currentGeneration()
        fun idleAndCurrent() = idleGeneration(generation)
        if (!idleAndCurrent()) return
        try {
            store.mutations.withLock {
                val before = store.snapshot
                val profile = before.profiles.firstOrNull { it.id == profileId } ?: return@withLock
                if (!idleAndCurrent() || profile.protocolOptions.none { it.id == optionId } ||
                    ui.value.profiles.firstOrNull { it.id == profileId }?.selectedProtocolOptionId == optionId
                ) {
                    return@withLock
                }
                protocolChoices.commit(
                    before,
                    profile,
                    optionId,
                    selectProfile = true,
                    current = ::idleAndCurrent
                ) { candidate ->
                    synchronized(commands) {
                        if (!idleAndCurrent()) {
                            false
                        } else {
                            publish(candidate)
                            true
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { storageError() }
    }

    suspend fun confirmProtocolChange(request: VpnProtocolChangeRequest) {
        awaitReady()
        fun stillCurrent(): Boolean = synchronized(commands) {
            val snapshot = engine.value
            store.healthy && protocolChangeOwnerCurrent(
                request,
                ui.value,
                snapshot,
                commands.currentGeneration(),
                pendingRuntimeStart(snapshot)
            )
        }
        if (!stillCurrent()) return
        synchronized(commands) { smartStarts.manualAction() }
        try {
            store.mutations.withLock {
                if (!stillCurrent()) return@withLock
                val before = store.snapshot
                val profile = before.profiles.firstOrNull { it.id == request.profileId } ?: return@withLock
                if (profile.protocolOptions.none { it.id == request.optionId }) return@withLock
                protocolChoices.commit(
                    before,
                    profile,
                    request.optionId,
                    selectProfile = false,
                    current = ::stillCurrent
                ) { next ->
                    synchronized(commands) {
                        if (!stillCurrent()) {
                            false
                        } else {
                            val ticket = commands.reserveStartIfCurrent(request.connectionId) ?: return@synchronized false
                            clearFailure()
                            ui.update { it.copy(phase = VpnPhase.STOPPING, location = null, message = null) }
                            publish(next)
                            startDispatcher.prepareAndStart(request.profileId, ticket)
                            true
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { storageError() }
    }

    private fun idleGeneration(generation: Long): Boolean =
        store.healthy && commands.isCurrentWithoutPendingStart(generation) &&
            !ui.value.canDisconnect && !ui.value.isConnected
}

private fun VpnUiState.canSelect(id: String): Boolean =
    !isBusy && (!hasOwnedTunnel || isConnected) && selectedProfileId != id && profiles.any { it.id == id }
