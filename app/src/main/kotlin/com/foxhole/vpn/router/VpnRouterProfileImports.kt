package com.foxhole.vpn.router

import com.foxhole.vpn.DefaultVpnController
import com.foxhole.vpn.VpnImportResult
import com.foxhole.vpn.profile.VpnProfileImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class VpnRouterProfileImports(
    private val controller: DefaultVpnController,
    private val pairings: EncryptedRouterPairingStore
) {
    suspend fun authenticated(value: RouterAuthenticatedProfileImport): Boolean {
        val saved = pairings.read() ?: conflictingRouterState()
        try {
            if (saved.id != value.marker.pairingId || saved.identity != value.identity) conflictingRouterState()
            if (!saved.active || !value.marker.matches(value.sourceUri, saved.id)) conflictingRouterState()
        } finally { saved.clear() }
        val digest = withContext(Dispatchers.IO) {
            val profile = VpnProfileImporter().import(value.content, allowInsecureTls = false).profiles.singleOrNull()
                ?: invalidRouterResponse()
            routerProfileDigest(profile.normalizedConfigJson)
        }
        val result = controller.importProfiles(value.content, allowInsecureTls = false)
        if (result !is VpnImportResult.Success || result.rejected != 0 || result.added + result.updated == 0) return false
        val reference = controller.routerPhone.importedProfileReference(digest) ?: conflictingRouterState()
        pairings.trustProfile(
            value.identity,
            RouterTrustedProfile(
                reference.first,
                reference.second,
                value.identity.certificateSha256,
                value.marker
            )
        )
        return controller.routerPhone.importedProfileReference(digest) == reference
    }
}
