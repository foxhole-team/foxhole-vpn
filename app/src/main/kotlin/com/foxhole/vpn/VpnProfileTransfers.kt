package com.foxhole.vpn

import com.foxhole.core.runtime.VpnEngineConfig
import com.foxhole.vpn.profile.ImportedVpnProfiles
import com.foxhole.vpn.profile.SubscriptionFetcher
import com.foxhole.vpn.profile.VpnProfileImporter
import com.foxhole.vpn.profile.withSelectedProtocol
import com.foxhole.vpn.refresh.RefreshAttempt
import com.foxhole.vpn.refresh.RefreshOutcome
import com.foxhole.vpn.refresh.SubscriptionRefreshTarget
import com.foxhole.vpn.refresh.attempted
import com.foxhole.vpn.refresh.subscriptionSourceKey
import com.foxhole.vpn.storage.ProfileStoreState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal class VpnProfileTransfers(
    private val persist: suspend (Boolean, (ProfileStoreState) -> ProfileStoreState) -> Unit,
) {
    private val importer = VpnProfileImporter()
    private val fetcher by lazy { SubscriptionFetcher("FoxHole/${BuildConfig.VERSION_NAME}") }

    suspend fun readInput(input: String, allowInsecureTls: Boolean): ImportedVpnProfiles = withContext(Dispatchers.IO) {
        val source = importer.subscriptionUrlOrNull(input)
        val parsed = if (source == null) {
            importer.import(
                input,
                allowInsecureTls
            )
        } else {
            fetchSubscription(source, allowInsecureTls)
        }
        parsed.verifyEngineProfiles()
    }

    suspend fun loadAutomatic(target: SubscriptionRefreshTarget): ImportedVpnProfiles =
        readSubscription(target.source, target.allowInsecureTls)

    suspend fun readSubscription(source: String, allowInsecureTls: Boolean): ImportedVpnProfiles = withContext(
        Dispatchers.IO
    ) {
        fetchSubscription(source, allowInsecureTls).verifyEngineProfiles()
    }

    private suspend fun fetchSubscription(source: String, allowInsecureTls: Boolean): ImportedVpnProfiles {
        val fetched = fetcher.fetchWithMetadata(source)
        return importer.importSubscription(
            fetched.body,
            source,
            allowInsecureTls,
            fetched.displayName,
            fetched.subscriptionExpiresAt
        )
    }

    private fun ImportedVpnProfiles.verifyEngineProfiles(): ImportedVpnProfiles = also {
        it.profiles.forEach(VpnEngineConfig::prepare)
    }

    suspend fun merge(incoming: ImportedVpnProfiles, replaceSource: String? = null): VpnImportResult {
        var added = 0
        var updated = 0
        persist(replaceSource == null) { before ->
            val next = before.profiles.filterNot { replaceSource != null && it.sourceUrl == replaceSource }.toMutableList()
            incoming.profiles.forEach { profile ->
                val existing = before.profiles.firstOrNull {
                    it.id == profile.id || (profile.sourceUrl == null && it.normalizedConfigJson == profile.normalizedConfigJson)
                }
                if (existing == null) added++ else updated++
                val retainedOption = existing?.selectedProtocolOptionId?.takeIf { option ->
                    profile.protocolOptions.any {
                        it.id == option
                    }
                }
                val selected = (if (retainedOption != null) profile.withSelectedProtocol(retainedOption) else profile)
                    .copy(id = existing?.id ?: profile.id)
                next.removeAll { it.id == selected.id }
                next += selected
            }
            require(next.size <= 256)
            val selection = before.selectedProfileId?.takeIf { id -> next.any { it.id == id } } ?: next.firstOrNull()?.id
            val checkedSources = incoming.profiles.mapNotNull { it.sourceUrl }.distinct()
            val known = next.mapNotNull { it.sourceUrl }.map(::subscriptionSourceKey).toSet()
            val stamps = before.automaticRefresh.subscriptions.filterKeys(known::contains).toMutableMap()
            checkedSources.forEach { source ->
                val key = subscriptionSourceKey(source)
                stamps[key] = (stamps[key] ?: RefreshAttempt()).attempted(System.currentTimeMillis(), RefreshOutcome.UPDATED)
            }
            before.copy(
                profiles = next,
                selectedProfileId = selection,
                automaticRefresh = before.automaticRefresh.copy(subscriptions = stamps)
            )
        }
        return VpnImportResult.Success(added, updated, incoming.rejected)
    }
}
