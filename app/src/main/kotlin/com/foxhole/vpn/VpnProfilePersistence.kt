package com.foxhole.vpn

import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class VpnProfilePersistence(
    private val store: VpnProfileStorage,
    private val commands: ConnectionCommandFence,
    private val captureProfileMutationOwner: () -> ProfileMutationOwner,
    private val recordProfileStoreFault: () -> Unit,
    private val publishProfileMutation:
    (ProfileStoreState, ProfileMutationOwner, Boolean, ProfileMutationAction, Long?) -> Boolean,
) {
    suspend fun persist(
        preservingCommand: Long? = null,
        protectRunningProfile: Boolean = false,
        expectedAppLanguage: VpnLanguage? = null,
        transform: (ProfileStoreState) -> ProfileStoreState
    ) {
        store.requireHealthy()
        store.mutations.withLock {
            if (store.mutationFailed) throw ProfileMutationStorageFaultException()
            val before = store.snapshot
            if (expectedAppLanguage != null && before.settings.language != expectedAppLanguage) return@withLock
            val owner = captureProfileMutationOwner()
            val candidate = withContext(Dispatchers.Default) { transform(before) }
            val selectedIdChanged = before.selectedProfileId != candidate.selectedProfileId
            val selectedConfigChanged = before.selectedConfigurationDiffers(candidate)
            val changesSelection = selectedIdChanged || selectedConfigChanged
            if (protectRunningProfile && importRequiresDisconnect(before, candidate, owner)) throw ActiveProfileImportException()
            val action = profileMutationAction(owner, selectedIdChanged, selectedConfigChanged, preservingCommand)
            val result = commitProfileMutation(
                before,
                candidate,
                store.encrypted::update,
                {
                    val current = captureProfileMutationOwner()
                    (!protectRunningProfile || !importRequiresDisconnect(before, candidate, current)) &&
                        profileMutationAdmitted(owner, current, changesSelection, preservingCommand)
                },
                onRollbackFailure = recordProfileStoreFault
            ) { next ->
                synchronized(commands) {
                    if (protectRunningProfile && importRequiresDisconnect(before, next, captureProfileMutationOwner())) {
                        false
                    } else {
                        publishProfileMutation(next, owner, changesSelection, action, preservingCommand)
                    }
                }
            }
            if (result == ProfileMutationResult.SUPERSEDED) rejectStaleChange(protectRunningProfile, before, candidate)
        }
    }

    private fun rejectStaleChange(protectRunningProfile: Boolean, before: ProfileStoreState, candidate: ProfileStoreState): Nothing {
        if (protectRunningProfile && importRequiresDisconnect(before, candidate, captureProfileMutationOwner())) throw ActiveProfileImportException()
        throw ProfileMutationSupersededException()
    }
}

internal fun importRequiresDisconnect(before: ProfileStoreState, candidate: ProfileStoreState, owner: ProfileMutationOwner): Boolean {
    val selectionChanged = before.selectedProfileId != candidate.selectedProfileId ||
        before.selectedConfigurationDiffers(candidate)
    return selectionChanged && (
        owner.hasOwnedTunnel || owner.hasPendingStart || owner.phase in setOf(
            VpnPhase.CONNECTING,
            VpnPhase.VALIDATING,
            VpnPhase.CONNECTED,
            VpnPhase.STOPPING,
        )
        )
}

private fun ProfileStoreState.selectedConfigurationDiffers(candidate: ProfileStoreState): Boolean =
    profiles.firstOrNull { it.id == selectedProfileId }?.normalizedConfigJson !=
        candidate.profiles.firstOrNull { it.id == candidate.selectedProfileId }?.normalizedConfigJson
