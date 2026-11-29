package com.foxhole.vpn

import android.content.Context
import android.os.Build
import com.foxhole.vpn.engine.AndroidEngineDriver
import com.foxhole.vpn.engine.EngineDriver
import com.foxhole.vpn.engine.VpnRuntimeOwner
import com.foxhole.vpn.profile.VpnProfile
import com.foxhole.vpn.router.RouterSocketOwnerRegistry
import com.foxhole.vpn.router.RouterSocketOwnerSnapshot
import com.foxhole.vpn.runtime.VpnTunnelService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

internal class VpnServiceOwnership(
    private val context: Context,
    private val scope: CoroutineScope,
    private val commands: ConnectionCommandFence,
    private val awaitReady: suspend () -> Unit,
    private val disconnect: () -> Unit,
    private val admittedProfile: (String?, Long) -> VpnProfile?,
    private val createDriver: (VpnTunnelService) -> AndroidEngineDriver,
    private val onAccepted: (Long) -> Unit,
    private val rejectForeground: (Long) -> Unit,
    private val onPermissionRevoked: () -> Unit,
    private val smartTicket: () -> Long?,
    private val onManualAction: () -> Unit,
    private val stopRuntime: () -> Unit,
) {
    private val drivers = ConcurrentHashMap<VpnTunnelService, AndroidEngineDriver>()
    val runtime = VpnRuntimeOwner(scope, ::finishService, ::terminatePoisonedProcess)
    private val routerSocketOwners = RouterSocketOwnerRegistry(commands, ::captureRouterSocketOwner) { owner, socket ->
        owner.service.protect(socket)
    }

    fun refreshNotifications() {
        drivers.keys.forEach { it.refreshOwnedNotification() }
    }

    fun serviceForegroundRejected(ticket: Long) =
        rejectForeground(ticket)

    fun serviceCommand(service: VpnTunnelService, profileId: String?, ticket: Long, startId: Int) {
        commands.applyCurrent(ticket) {
            if (commands.hasPendingStart()) service.recordPendingCommand(ticket)
        }
        scope.launch {
            awaitReady()
            val accepted = commands.dispatch(ticket) {
                val profile = admittedProfile(profileId, ticket)
                if (profile != null) {
                    service.recordAcceptedCommand(ticket)
                    val driver = drivers.getOrPut(service) { createDriver(service) }
                    onAccepted(ticket)
                    runtime.connect(profile, driver, commandTicket = ticket)
                }
            }
            if (!accepted || !drivers.containsKey(service)) finishUnownedService(service, startId)
        }
    }

    fun serviceStop(service: VpnTunnelService, startId: Int) {
        disconnect()
        finishUnownedService(service, startId)
    }

    private fun finishUnownedService(service: VpnTunnelService, startId: Int) {
        scope.launch(Dispatchers.Main.immediate) {
            if (!drivers.containsKey(service)) service.finishOwnedService(startId)
        }
    }

    fun serviceRevoked(service: VpnTunnelService, permissionRevoked: Boolean = false) = synchronized(
        commands
    ) {
        if (permissionRevoked) {
            onPermissionRevoked()
        }
        val driver = drivers[service]
        if (!permissionRevoked) {
            val smartTicket = smartTicket()
            if (smartTicket != null && service.ownsStartTicket(smartTicket) &&
                !runtime.state.value.hasOwnedTunnel
            ) {
                if (commands.isCurrent(smartTicket)) serviceForegroundRejected(smartTicket)
                if (driver != null) runtime.stop(driver)
                return@synchronized
            }
            // An already retired service has no right to invalidate the new pause or a newer manual start.
            if (driver == null && !commands.isCurrent(service.pendingCommandTicket)) return@synchronized
            if (driver != null && !commands.isCurrent(service.latestCommandTicket)) {
                runtime.stop(driver)
                return@synchronized
            }
        }
        onManualAction()
        if (driver != null) {
            commands.stop { runtime.stop(driver) }
        } else {
            commands.cancelPending(service.pendingCommandTicket) { stopRuntime() }
        }
        Unit
    }

    fun underlyingChanged() { runtime.networkChanged() }

    fun protectRouterSocket(socket: Socket): Boolean = routerSocketOwners.protect(socket)

    fun isRouterSocketCurrent(socket: Socket): Boolean = routerSocketOwners.isCurrent(socket)

    private fun captureRouterSocketOwner(): RouterSocketOwnerSnapshot<VpnTunnelService, AndroidEngineDriver>? = synchronized(
        commands
    ) {
        val snapshot = runtime.state.value
        drivers.entries.singleOrNull()?.takeIf {
            commands.isCurrent(it.key.latestCommandTicket) || snapshot.hasOwnedTunnel && snapshot.commandTicket == it.key.latestCommandTicket
        }?.let { RouterSocketOwnerSnapshot(it.key, it.value, it.key.latestCommandTicket, commands.currentGeneration()) }
    }

    private fun finishService(driver: EngineDriver) {
        val service = drivers.entries.firstOrNull { it.value === driver }?.key ?: return
        val startId = service.latestStartId
        drivers.remove(service, driver)
        scope.launch(Dispatchers.Main.immediate) {
            if (!drivers.containsKey(service)) service.finishOwnedService(startId)
        }
    }

    private fun terminatePoisonedProcess(driver: EngineDriver) {
        driver.abortPendingTun()
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            runCatching {
                context.getSystemService(android.app.ActivityManager::class.java)
                    ?.setProcessStateSummary("foxhole_vpn_fail_closed".toByteArray())
            }
        }
        android.util.Log.e("FoxHoleVpn", "Native cleanup did not settle; terminating the owning process")
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}

private fun VpnTunnelService.ownsStartTicket(ticket: Long): Boolean =
    pendingCommandTicket == ticket || latestCommandTicket == ticket
