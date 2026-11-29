package com.foxhole.vpn

import android.content.Context
import com.foxhole.vpn.storage.EncryptedProfileStore
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.sync.Mutex

internal class VpnProfileStorage(context: Context) {
    val encrypted = EncryptedProfileStore(context)
    val mutations = Mutex()

    @Volatile var snapshot = ProfileStoreState()
        private set

    @Volatile var loadFailed = false
        private set

    @Volatile var mutationFailed = false
        private set

    val healthy: Boolean get() = !loadFailed && !mutationFailed

    fun requireHealthy() {
        if (!healthy) throw ProfileMutationStorageFaultException()
    }

    fun remember(value: ProfileStoreState) { snapshot = value }
    fun markLoadFailed() { loadFailed = true }
    fun markMutationFailed() { mutationFailed = true }
}
