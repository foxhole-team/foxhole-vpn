package com.foxhole.vpn

import com.foxhole.core.runtime.VpnEngineConfig
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.profile.withSelectedProtocol
import com.foxhole.vpn.storage.EncryptedProfileStore
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal class VpnProtocolChoices(
    private val storage: EncryptedProfileStore,
    private val rollbackFailed: () -> Unit,
    private val invalidProfile: () -> Unit,
) {
    suspend fun commit(
        before: ProfileStoreState,
        profile: VpnProfile,
        optionId: String,
        selectProfile: Boolean,
        current: () -> Boolean,
        publish: (ProfileStoreState) -> Boolean,
    ) {
        val selected = prepare(profile, optionId) ?: return
        val next = before.copy(
            profiles = before.profiles.map { if (it.id == profile.id) selected else it },
            selectedProfileId = if (selectProfile) profile.id else before.selectedProfileId,
        )
        commitFencedProfileChoice(before, next, storage::update, current, rollbackFailed, publish)
    }

    private suspend fun prepare(profile: VpnProfile, optionId: String): VpnProfile? = try {
        withContext(Dispatchers.Default) { profile.withSelectedProtocol(optionId).also(VpnEngineConfig::prepare) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: IllegalArgumentException) {
        invalidProfile()
        null
    } catch (_: IllegalStateException) {
        invalidProfile()
        null
    }
}
