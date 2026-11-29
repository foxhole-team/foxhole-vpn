package com.foxhole.vpn

import com.foxhole.core.runtime.FoxCoreConfigTranslationException
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.profile.InsecureTlsConsentRequired
import com.foxhole.vpn.profile.exportVpnProfile
import com.foxhole.vpn.profile.exportWholeVpnProfile
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class VpnProfileLibrary(
    private val store: VpnProfileStorage,
    private val profileTransfers: VpnProfileTransfers,
    private val commands: ConnectionCommandFence,
    private val state: StateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val awaitReady: suspend () -> Unit,
    private val manualAction: () -> Unit,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
    private val persist: suspend ((ProfileStoreState) -> ProfileStoreState) -> Unit,
    private val recordProfileStoreFault: () -> Unit,
    private val publish: (ProfileStoreState) -> Unit,
    private val message: (Int) -> String,
    private val showMessage: (Int) -> Unit,
) {
    suspend fun exportProfile(profileId: String, optionIds: Set<String>?): String? {
        awaitReady()
        if (!store.healthy) return null
        val profile = store.snapshot.profiles.firstOrNull { it.id == profileId } ?: return null
        return withContext(Dispatchers.Default) {
            if (optionIds == null) exportWholeVpnProfile(profile) else exportVpnProfile(profile, optionIds)
        }
    }

    suspend fun importProfiles(text: String, allowInsecureTls: Boolean): VpnImportResult {
        awaitReady()
        synchronized(commands) { manualAction() }
        if (!store.healthy) {
            return VpnImportResult.Failure(
                message(R.string.vpn_error_secure_storage)
            )
        }
        return try {
            val incoming = profileTransfers.readInput(text, allowInsecureTls)
            profileTransfers.merge(incoming)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: InsecureTlsConsentRequired) {
            VpnImportResult.NeedsInsecureTlsConsent
        } catch (_: ActiveProfileImportException) {
            VpnImportResult.Failure(message(R.string.vpn_error_active_profile_import))
        } catch (_: FoxCoreConfigTranslationException) {
            VpnImportResult.Failure(message(R.string.vpn_error_profile_invalid))
        } catch (_: Exception) { VpnImportResult.Failure(message(R.string.vpn_error_import_failed)) }
    }

    suspend fun refreshSubscription(profileId: String): VpnImportResult {
        synchronized(commands) { manualAction() }
        awaitReady()
        if (!store.healthy) {
            return VpnImportResult.Failure(
                message(R.string.vpn_error_secure_storage)
            )
        }
        val profile = store.snapshot.profiles.firstOrNull { it.id == profileId }
            ?: return VpnImportResult.Failure(message(R.string.vpn_error_profile_unavailable))
        val url = profile.sourceUrl
            ?: return VpnImportResult.Failure(message(R.string.vpn_error_subscription_failed))
        return try {
            val incoming = profileTransfers.readSubscription(url, profile.insecureTlsConsent)
            profileTransfers.merge(incoming, replaceSource = url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { VpnImportResult.Failure(message(R.string.vpn_error_subscription_failed)) }
    }

    suspend fun removeProfile(id: String) {
        synchronized(commands) { manualAction() }
        awaitReady()
        if (state.value.canDisconnect || state.value.isConnected) {
            showMessage(R.string.vpn_error_active_profile_remove)
            return
        }
        try {
            persist { before ->
                val profiles = before.profiles.filterNot { it.id == id }
                before.copy(
                    profiles = profiles,
                    selectedProfileId = before.selectedProfileId?.takeIf {
                        it != id
                    } ?: profiles.firstOrNull()?.id
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { showMessage(R.string.vpn_error_secure_storage) }
    }

    suspend fun removeProfile(id: String, expectedProfileRevision: Long) {
        synchronized(commands) { manualAction() }
        awaitReady()
        val generation = commands.currentGeneration()
        fun stillCurrent(): Boolean = synchronized(commands) {
            store.healthy && commands.isCurrentWithoutPendingStart(generation) &&
                !pendingRuntimeStart(engine.value) && profileRemovalCurrent(state.value, id, expectedProfileRevision)
        }
        if (!stillCurrent()) return
        try {
            store.mutations.withLock {
                if (!stillCurrent()) return@withLock
                val before = store.snapshot
                val profiles = before.profiles.filterNot { it.id == id }
                val candidate = before.copy(
                    profiles = profiles,
                    selectedProfileId = before.selectedProfileId?.takeIf { it != id } ?: profiles.firstOrNull()?.id
                )
                commitFencedProfileChoice(
                    before,
                    candidate,
                    store.encrypted::update,
                    ::stillCurrent,
                    rollbackFailed = recordProfileStoreFault
                ) { next ->
                    synchronized(commands) {
                        if (!stillCurrent()) {
                            false
                        } else {
                            publish(next)
                            true
                        }
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { showMessage(R.string.vpn_error_secure_storage) }
    }
}

internal class ActiveProfileImportException : IllegalStateException("active_profile_import_requires_disconnect")
