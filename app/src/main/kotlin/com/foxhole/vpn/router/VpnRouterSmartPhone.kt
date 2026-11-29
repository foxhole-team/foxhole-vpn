package com.foxhole.vpn.router

import com.foxhole.vpn.DefaultVpnController
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal class VpnRouterSmartPhone(private val controller: DefaultVpnController) : RouterSmartPhone {
    private class Owned(val pause: RouterSmartPause, @Volatile var receipt: RouterPausedPhone) {
        @Volatile var startTicket: Long? = null
    }

    @Volatile private var owned: Owned? = null
    override val changes = combine(
        controller.state.map { Triple(it.selectedProfileId, it.profileRevision, it.phase) }.distinctUntilChanged(),
        controller.smartStarts.manualGeneration
    ) { _, _ -> Unit }
    override fun manualGeneration(): Long = controller.smartStarts.manualGeneration.value
    override fun isIdle(): Boolean = controller.routerPhone.snapshot().idle
    override fun isCurrent(paused: RouterSmartPause): Boolean {
        val value = owned?.takeIf { it.pause == paused } ?: return false
        return value.startTicket?.let { controller.smartStarts.startPending(it) }
            ?: controller.smartStarts.ownsPause(value.receipt)
    }
    override fun pause(
        profile: RouterConnectedProfile,
        local: RouterWifiConnection,
        verifiedAt: Long,
        authorityRevision: Long,
        pairingId: String
    ): RouterSmartPause? {
        if (controller.routerPhone.connectedProfile() != profile) return null
        val owner = controller.routerPhone.snapshot().connected ?: return null
        val receipt = controller.routerPhone.pause(RouterAutomaticPause(owner, pairingId)) ?: return null
        return RouterSmartPause(
            profile,
            pairingId,
            java.util.UUID.randomUUID().toString()
        ).also { owned = Owned(it, receipt) }
    }
    override suspend fun resume(
        paused: RouterSmartPause,
        authorityRevision: Long,
        awayHandle: Long,
        stillAllowed: () -> Boolean
    ): Boolean {
        val value = owned?.takeIf { it.pause == paused } ?: return false
        if (!stillAllowed()) return false
        return controller.routerPhone.resumeWithAuthority(
            value.receipt, smartAuthority = stillAllowed, smartNetworkHandle = awayHandle,
            smartReserved = { value.startTicket = it.connectionId }
        ) != null
    }
    override fun trackingStart(paused: RouterSmartPause): Boolean {
        val value = owned?.takeIf { it.pause == paused } ?: return false
        return value.startTicket?.let { controller.smartStarts.trackingStart(value.receipt, it) } == true
    }
    override fun recoverFailedStart(paused: RouterSmartPause): Boolean {
        val value = owned?.takeIf { it.pause == paused } ?: return false
        val ticket = value.startTicket ?: return false
        val recovered = controller.smartStarts.recover(value.receipt, ticket) ?: return false
        value.receipt = recovered
        value.startTicket = null
        return true
    }
    override suspend fun manualConnect(
        paused: RouterSmartPause,
        authorityRevision: Long,
        stillAllowed: () -> Boolean
    ): Boolean {
        val value = owned?.takeIf { it.pause == paused } ?: return false
        val accepted = controller.routerPhone.connectManually(value.receipt, stillAllowed)
        if (accepted && owned === value) owned = null
        return accepted
    }
    override fun forget(paused: RouterSmartPause) {
        val value = owned?.takeIf { it.pause == paused } ?: return
        value.startTicket?.let(controller.smartStarts::cancel)
        controller.smartStarts.forgetPause(value.receipt)
        if (owned === value) owned = null
    }
}
