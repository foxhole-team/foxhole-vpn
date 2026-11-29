package com.foxhole.vpn

import android.content.Context
import android.os.Build
import com.foxhole.core.runtime.VpnEngineConfig
import com.foxhole.vpn.engine.EnginePhase
import com.foxhole.vpn.engine.VpnRoutingPolicy
import com.foxhole.vpn.engine.VpnRuntimeOwner
import com.foxhole.vpn.engine.validateVpnRoutingPlatform
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class VpnAppRoutingUpdates(
    private val context: Context,
    private val store: VpnProfileStorage,
    private val commands: ConnectionCommandFence,
    private val runtime: VpnRuntimeOwner,
    private val awaitReady: suspend () -> Unit,
    private val captureProfileMutationOwner: () -> ProfileMutationOwner,
    private val recordProfileStoreFault: () -> Unit,
    private val publish: (ProfileStoreState) -> Unit,
) {
    suspend fun update(transform: (VpnAppRouting) -> VpnAppRouting) {
        awaitReady()
        store.requireHealthy()
        store.mutations.withLock {
            val before = store.snapshot
            val routing = withContext(
                Dispatchers.Default
            ) { transform(before.settings.appRouting).validated(context.packageName) }
            val candidate = before.copy(settings = before.settings.copy(appRouting = routing))
            if (candidate == before) return@withLock
            val owner = captureProfileMutationOwner()
            val target = routing.enginePolicy(context.packageName)
            validatePlatform(before, target)
            val effectiveChange = before.settings.appRouting.enginePolicy(context.packageName) != target
            val liveChange = effectiveChange && owner.hasOwnedTunnel
            if (liveChange && (owner.phase != VpnPhase.CONNECTED || owner.hasPendingStart)) throw ProfileMutationSupersededException()
            fun current(): Boolean = if (liveChange) {
                liveOwnerCurrent(before, owner)
            } else {
                profileMutationAdmitted(owner, captureProfileMutationOwner(), effectiveChange, null)
            }
            suspend fun commit() {
                val result = commitProfileMutation(
                    before,
                    candidate,
                    store.encrypted::update,
                    ::current,
                    onRollbackFailure = recordProfileStoreFault
                ) { next ->
                    synchronized(commands) {
                        if (!current()) {
                            false
                        } else {
                            publish(next)
                            true
                        }
                    }
                }
                if (result == ProfileMutationResult.SUPERSEDED) throw ProfileMutationSupersededException()
            }
            // Closing a sheet cannot abandon a native hold halfway through a secure-store write. Stop has its own generation fence.
            withContext(NonCancellable) {
                if (liveChange) {
                    runtime.applyRoutingPolicy(owner.generation, target, ::current, ::commit)
                } else {
                    commit()
                }
            }
        }
    }

    private suspend fun validatePlatform(before: ProfileStoreState, target: VpnRoutingPolicy) {
        if (Build.VERSION.SDK_INT < 30 && target.webRules.any {
                !it.mask.startsWith("cidr:") && !it.mask.startsWith("range:")
            }
        ) {
            before.profiles.singleOrNull { it.id == before.selectedProfileId }?.let { profile ->
                withContext(Dispatchers.Default) {
                    validateVpnRoutingPlatform(
                        Build.VERSION.SDK_INT,
                        VpnEngineConfig.prepare(profile).protocols,
                        target
                    )
                }
            }
        }
    }

    private fun liveOwnerCurrent(before: ProfileStoreState, owner: ProfileMutationOwner): Boolean =
        synchronized(commands) {
            val snapshot = runtime.state.value
            commands.isCurrentWithoutPendingStart(owner.generation) &&
                store.snapshot.selectedProfileId == before.selectedProfileId && snapshot.hasOwnedTunnel &&
                snapshot.commandTicket == owner.generation && snapshot.phase in setOf(EnginePhase.CONNECTED, EnginePhase.VALIDATING)
        }
}
