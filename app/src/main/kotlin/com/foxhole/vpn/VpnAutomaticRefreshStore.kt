package com.foxhole.vpn

import com.foxhole.core.runtime.VpnEngineConfig
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.profile.ImportedVpnProfiles
import com.foxhole.vpn.refresh.RefreshAttempt
import com.foxhole.vpn.refresh.RefreshOutcome
import com.foxhole.vpn.refresh.SubscriptionRefreshTarget
import com.foxhole.vpn.refresh.attempted
import com.foxhole.vpn.refresh.proposeSubscriptionRefresh
import com.foxhole.vpn.refresh.subscriptionRefreshTargets
import com.foxhole.vpn.storage.EncryptedProfileStore
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class VpnAutomaticRefreshStore(
    private val mutations: Mutex,
    private val commands: ConnectionCommandFence,
    private val storage: EncryptedProfileStore,
    private val engine: StateFlow<EngineSnapshot>,
    private val snapshot: () -> ProfileStoreState,
    private val healthy: () -> Boolean,
    private val captureProfileMutationOwner: () -> ProfileMutationOwner,
    private val automaticProfilesProtected: () -> Boolean,
    private val recordProfileStoreFault: () -> Unit,
    private val publish: (ProfileStoreState) -> Unit,
) {
    suspend fun recordConnectionDataAttempt(outcome: RefreshOutcome) = mutations.withLock {
        if (!healthy()) return@withLock
        val before = snapshot()
        val next = before.copy(
            automaticRefresh = before.automaticRefresh.copy(
                connectionData = before.automaticRefresh.connectionData.attempted(System.currentTimeMillis(), outcome),
            )
        )
        commitProfileMutation(
            before,
            next,
            storage::update,
            {
                healthy()
            },
            recordProfileStoreFault
        ) { written ->
            synchronized(commands) {
                publish(written)
                true
            }
        }
    }

    private fun automaticTargetCurrent(target: SubscriptionRefreshTarget, generation: Long): Boolean =
        healthy() && snapshot().settings.autoRefreshSubscriptions &&
            commands.currentGeneration() == generation && snapshot().profiles.filter {
                it.sourceUrl == target.source
            } == target.profiles

    suspend fun recordSubscriptionAttempt(target: SubscriptionRefreshTarget, generation: Long, outcome: RefreshOutcome): Boolean = mutations.withLock {
        if (!automaticTargetCurrent(target, generation)) return@withLock false
        val before = snapshot()
        val next = stampSubscription(before, before, target, outcome)
        val result = commitProfileMutation(
            before,
            next,
            storage::update,
            {
                automaticTargetCurrent(target, generation)
            },
            recordProfileStoreFault
        ) { written ->
            synchronized(commands) {
                if (!automaticTargetCurrent(target, generation)) {
                    false
                } else {
                    publish(written)
                    true
                }
            }
        }
        result == ProfileMutationResult.APPLIED
    }

    suspend fun commitAutomaticSubscription(target: SubscriptionRefreshTarget, incoming: ImportedVpnProfiles, generation: Long): RefreshOutcome = mutations.withLock {
        if (!automaticTargetCurrent(target, generation)) return@withLock RefreshOutcome.STALE
        if (automaticProfilesProtected()) return@withLock RefreshOutcome.DEFERRED
        val before = snapshot()
        val owner = captureProfileMutationOwner()
        val ownedProfileId = engine.value.takeIf { it.hasOwnedTunnel }?.profileId
        val proposal = proposeSubscriptionRefresh(before, target, incoming, owner, generation, ownedProfileId)
        val proposed = proposal.candidate ?: return@withLock proposal.outcome
        withContext(Dispatchers.Default) {
            proposed.profiles.filter { it.sourceUrl == target.source }.forEach(VpnEngineConfig::prepare)
        }
        val candidate = stampSubscription(before, proposed, target, proposal.outcome)
        fun admitted(): Boolean = automaticTargetCurrent(target, generation) && automaticCandidateSafe(before, candidate)
        val result = commitProfileMutation(
            before,
            candidate,
            storage::update,
            ::admitted,
            recordProfileStoreFault
        ) { next ->
            synchronized(commands) {
                if (!admitted()) {
                    false
                } else {
                    publish(next)
                    true
                }
            }
        }
        if (result == ProfileMutationResult.APPLIED) {
            proposal.outcome
        } else {
            RefreshOutcome.STALE
        }
    }

    private fun automaticCandidateSafe(before: ProfileStoreState, candidate: ProfileStoreState): Boolean = synchronized(
        commands
    ) {
        if (automaticProfilesProtected() && (before.profiles != candidate.profiles || before.selectedProfileId != candidate.selectedProfileId)) return@synchronized false
        if (importRequiresDisconnect(before, candidate, captureProfileMutationOwner())) return@synchronized false
        val owned = engine.value.takeIf { it.hasOwnedTunnel }?.profileId ?: return@synchronized true
        before.profiles.firstOrNull { it.id == owned }?.normalizedConfigJson ==
            candidate.profiles.firstOrNull { it.id == owned }?.normalizedConfigJson
    }

    private fun stampSubscription(before: ProfileStoreState, candidate: ProfileStoreState, target: SubscriptionRefreshTarget, outcome: RefreshOutcome): ProfileStoreState {
        val known = subscriptionRefreshTargets(candidate).map { it.key }.toSet()
        val stamps = before.automaticRefresh.subscriptions.filterKeys(known::contains).toMutableMap()
        stamps[target.key] = (stamps[target.key] ?: RefreshAttempt()).attempted(System.currentTimeMillis(), outcome)
        return candidate.copy(automaticRefresh = candidate.automaticRefresh.copy(subscriptions = stamps))
    }
}
