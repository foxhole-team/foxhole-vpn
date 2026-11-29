package com.foxhole.vpn.router

import com.foxhole.core.network.ensurePublicSubscriptionUrl
import com.foxhole.vpn.VpnController
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnProtocolSummary

internal class RouterProfileSelection(
    val phoneProfileId: String,
    val displayName: String,
    val selectedProtocol: String,
    val selectedNodeName: String,
    val selectedOptionId: String?,
    val sourceUrl: String?,
    val selectedConfiguration: String,
) {
    init {
        require(phoneProfileId.isNotBlank() && phoneProfileId.length <= 160 && phoneProfileId.none(Char::isISOControl))
        require(displayName.isNotBlank() && displayName.length <= 160 && displayName.none(Char::isISOControl))
        require(
            selectedNodeName.isNotBlank() && selectedNodeName.length <= 160 && selectedNodeName.none(Char::isISOControl)
        )
        require(
            selectedOptionId == null || selectedOptionId.isNotBlank() && selectedOptionId.length <= 160 && selectedOptionId.none(Char::isISOControl)
        )
        require(selectedProtocol.matches(Regex("[a-z0-9]{1,32}")))
        require(sourceUrl == null || sourceUrl.length in 1..16384 && sourceUrl.none(Char::isISOControl))
        require(selectedConfiguration.toByteArray(Charsets.UTF_8).size in 1..262144)
    }
    override fun toString(): String = "RouterProfileSelection(protocol=$selectedProtocol, subscription=${sourceUrl != null})"
}

internal class RouterPhoneProfileExport(private val controller: VpnController) {
    suspend fun selected(profileId: String): RouterProfileSelection = export(profileId, null, false)

    suspend fun requested(request: RouterPhoneTransferRequest): RouterProfileSelection =
        export(request.profileId, request.optionId, true)

    private suspend fun export(profileId: String, requestedOptionId: String?, specific: Boolean): RouterProfileSelection {
        controller.awaitReady()
        val before = controller.state.value
        val profile = before.profiles.singleOrNull { it.id == profileId } ?: unsupportedRouterAction()
        val option = requestedProtocolOption(profile, specific, requestedOptionId)
        val selected = controller.exportProfile(profileId, option?.let { setOf(it.id) } ?: emptySet())
            ?: unsupportedRouterAction()
        val whole = controller.exportProfile(profileId) ?: unsupportedRouterAction()
        val after = controller.state.value
        if (after.profileRevision != before.profileRevision || after.profiles.singleOrNull { it.id == profileId } != profile) {
            conflictingRouterState()
        }
        val source = whole.trim().takeIf { it.startsWith("https://", true) || it.startsWith("ssconf://", true) }
            ?.also { it.ensurePublicSubscriptionUrl(resolveHost = false) }
        val protocol = exportedProtocolName(option, profile)
        return RouterProfileSelection(
            profileId,
            profile.name,
            protocol,
            option?.name ?: profile.name,
            option?.id,
            source,
            selected
        )
    }

    private fun requestedProtocolOption(
        profile: VpnProfileSummary,
        specific: Boolean,
        requestedOptionId: String?,
    ): VpnProtocolSummary? =
        if (profile.protocolOptions.isEmpty()) {
            if (specific && requestedOptionId != null) unsupportedRouterAction()
            null
        } else {
            val optionId = (if (specific) requestedOptionId else profile.selectedProtocolOptionId)
                ?: profile.protocolOptions.singleOrNull()?.id
            profile.protocolOptions.singleOrNull { it.id == optionId }
                ?: unsupportedRouterAction()
        }

    private fun exportedProtocolName(option: VpnProtocolSummary?, profile: VpnProfileSummary): String =
        (option?.protocol ?: profile.protocol).let { if (it == "OUTLINE") "shadowsocks" else it.lowercase() }
}
