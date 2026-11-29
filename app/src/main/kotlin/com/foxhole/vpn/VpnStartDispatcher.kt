package com.foxhole.vpn

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import androidx.core.content.ContextCompat
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.router.RouterBoundDialPlan
import com.foxhole.vpn.router.RouterPhoneSession
import com.foxhole.vpn.runtime.VpnTunnelService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.Socket

internal class VpnStartDispatcher(
    private val context: Context,
    private val scope: CoroutineScope,
    private val commands: ConnectionCommandFence,
    private val store: VpnProfileStorage,
    private val state: StateFlow<VpnUiState>,
    private val services: VpnServiceOwnership,
    private val smartStarts: VpnRouterSmartStarts,
    private val licenseAccepted: () -> Boolean,
    private val reportFailure: (Long, Int, Boolean) -> Unit,
) {
    @Volatile var routerPreparation: (suspend (RouterPhoneSession) -> RouterBoundDialPlan?)? = null
    private val routerPersonalVpnGuard by lazy {
        val manager = requireNotNull(context.getSystemService(android.net.ConnectivityManager::class.java))
        val protection = object : com.foxhole.vpn.router.RouterSocketProtection {
            override fun protect(socket: Socket) = services.protectRouterSocket(socket)
            override fun isCurrent(socket: Socket) = services.isRouterSocketCurrent(socket)
        }
        com.foxhole.vpn.router.RouterPersonalVpnStartGuard(
            com.foxhole.vpn.router.EncryptedRouterPairingStore(context),
            com.foxhole.vpn.router.WifiRouterWizardTransport(
                manager,
                socketProtection = protection,
                accessCheck = { com.foxhole.vpn.router.requireRouterLocalNetworkAccess(context) },
                nsd = context.getSystemService(android.net.nsd.NsdManager::class.java)
            )
        )
    }
    fun prepareAndStart(id: String, ticket: Long) {
        if (!licenseAccepted()) {
            failPendingStart(ticket, R.string.vpn_license_required, stopExisting = false)
            return
        }
        val preparation = routerPreparation
        val owner = synchronized(commands) {
            if (!commands.isCurrent(ticket)) null else RouterPhoneSession(id, state.value.profileRevision, ticket)
        } ?: return
        scope.launch {
            try {
                val profile = selectedProfileForStart(id, ticket) ?: return@launch
                routerPersonalVpnGuard.requireAway(
                    id,
                    com.foxhole.vpn.router.routerProfileDigest(profile.normalizedConfigJson)
                ) {
                    synchronized(commands) {
                        commands.isCurrent(ticket) && state.value.profileRevision == owner.profileRevision &&
                            store.snapshot.selectedProfileId == id && store.snapshot.profiles.singleOrNull { it.id == id } == profile
                    }
                }
                val plan = preparation?.invoke(owner)
                val current = adoptPlan(ticket, id, owner, plan)
                if (current) {
                    startNow(id, ticket)
                } else {
                    failPendingStart(ticket, R.string.vpn_error_profile_unavailable, stopExisting = false)
                }
            } catch (cancelled: CancellationException) {
                if (currentCoroutineContext().isActive) {
                    failPendingStart(
                        ticket,
                        R.string.vpn_error_profile_unavailable,
                        stopExisting = false
                    )
                }
                throw cancelled
            } catch (_: com.foxhole.vpn.router.RouterPersonalVpnAtHome) {
                failPendingStart(ticket, R.string.router_personal_vpn_at_home, stopExisting = false)
            } catch (_: Exception) {
                failPendingStart(
                    ticket,
                    R.string.vpn_error_connection_failed,
                    stopExisting = false
                )
            }
        }
    }

    fun startNow(id: String, ticket: Long) {
        commands.applyCurrent(ticket) {
            if (!licenseAccepted()) {
                failPendingStart(ticket, R.string.vpn_license_required, stopExisting = false)
            } else if (store.mutationFailed) {
                failPendingStart(ticket, R.string.vpn_error_secure_storage, stopExisting = false)
            } else if (VpnService.prepare(context) != null) {
                failPendingStart(ticket, R.string.vpn_error_permission_required)
            } else if (store.loadFailed || store.snapshot.selectedProfileId != id || store.snapshot.profiles.none { it.id == id }) {
                failPendingStart(ticket, R.string.vpn_error_profile_unavailable)
            } else {
                try {
                    ContextCompat.startForegroundService(
                        context,
                        Intent(context, VpnTunnelService::class.java)
                            .setAction(VpnTunnelService.ACTION_CONNECT)
                            .putExtra(VpnTunnelService.EXTRA_PROFILE, id)
                            .putExtra(VpnTunnelService.EXTRA_COMMAND, ticket)
                    )
                } catch (_: RuntimeException) {
                    failPendingStart(ticket, R.string.vpn_error_connection_failed)
                }
            }
        }
    }

    private fun selectedProfileForStart(id: String, ticket: Long): VpnProfile? {
        val profile = synchronized(commands) {
            store.snapshot.profiles.singleOrNull { it.id == id && store.snapshot.selectedProfileId == id }
        }
        if (profile == null) {
            failPendingStart(ticket, R.string.vpn_error_profile_unavailable, stopExisting = false)
        }
        return profile
    }

    private fun adoptPlan(ticket: Long, id: String, owner: RouterPhoneSession, plan: RouterBoundDialPlan?): Boolean =
        synchronized(commands) {
            if (!commands.isCurrent(ticket) || state.value.profileRevision != owner.profileRevision || store.snapshot.selectedProfileId != id) {
                false
            } else {
                smartStarts.prepareLease(ticket, plan)
                true
            }
        }

    private fun failPendingStart(ticket: Long, resource: Int, stopExisting: Boolean = true) {
        reportFailure(ticket, resource, stopExisting)
    }
}
