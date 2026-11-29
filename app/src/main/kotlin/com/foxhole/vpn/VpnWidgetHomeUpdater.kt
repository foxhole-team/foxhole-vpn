package com.foxhole.vpn

import android.content.Context
import com.foxhole.vpn.DeviceNetworkLocationTracker.NetworkSnapshot
import com.foxhole.vpn.engine.EngineSnapshot
import com.foxhole.vpn.storage.StoredDevicePlace
import com.foxhole.vpn.storage.storedDevicePlace
import com.foxhole.vpn.widget.statusWidgetsPresent
import com.foxhole.vpn.widget.widgetHomeRefreshAllowed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.CoroutineContext
import com.foxhole.vpn.widget.refreshWidgetHomeLocation as refreshWidgetHome

internal class VpnWidgetHomeUpdater(
    private val context: Context,
    private val state: StateFlow<VpnUiState>,
    private val engine: StateFlow<EngineSnapshot>,
    private val commands: ConnectionCommandFence,
    private val mutations: Mutex,
    private val deviceLocation: DeviceNetworkLocationTracker,
    private val awaitReady: suspend () -> Unit,
    private val pendingRuntimeStart: (EngineSnapshot) -> Boolean,
    private val healthy: () -> Boolean,
    private val foreground: () -> Boolean,
    private val latestPlace: () -> StoredDevicePlace?,
    private val writePlace: suspend ((StoredDevicePlace?) -> StoredDevicePlace?) -> StoredDevicePlace?,
) {
    private val widgetLocationOperations = Mutex()

    suspend fun refresh(): Boolean {
        awaitReady()
        return widgetLocationOperations.withLock {
            val generation = commands.currentGeneration()
            fun admitted() = eligible(generation)
            if (!admitted()) return@withLock false
            supervisorScope {
                val lookup = async {
                    val lookupContext = currentCoroutineContext()
                    refreshWidgetHome(
                        ::admitted,
                        deviceLocation::widgetHomeNetwork,
                        deviceLocation::lookupWidgetHome
                    ) { network, location ->
                        recordLocation(network, location, ::admitted, lookupContext)
                    }
                }
                val monitor = launch(start = CoroutineStart.UNDISPATCHED) {
                    state.collect { if (!admitted()) lookup.cancel() }
                }
                try { lookup.await() } catch (cancelled: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    if (!lookup.isCancelled) throw cancelled
                    false
                } finally { monitor.cancel() }
            }
        }
    }

    private fun eligible(generation: Long): Boolean {
        if (!healthy()) return false
        if (foreground() || !statusWidgetsPresent(context)) return false
        return synchronized(commands) {
            val current = state.value
            val snapshot = engine.value
            commands.isCurrentWithoutPendingStart(generation) && !snapshot.hasOwnedTunnel &&
                widgetHomeRefreshAllowed(current, hasWidgets = true, hasPendingStart = pendingRuntimeStart(snapshot))
        }
    }

    private suspend fun recordLocation(network: NetworkSnapshot, location: VpnLocation, admitted: () -> Boolean, lookupContext: CoroutineContext): Boolean =
        mutations.withLock cacheMutation@{
            val expectedLocation = deviceLocation.state.value
            fun publicationCurrent(): Boolean = admitted() && deviceLocation.widgetHomeNetwork() == network &&
                deviceLocation.state.value == expectedLocation
            fun current(): Boolean = lookupContext.isActive && publicationCurrent()
            val place = storedDevicePlace(location) ?: return@cacheMutation false
            val before = latestPlace()
            fun accept(): Boolean = synchronized(commands) {
                if (!current()) {
                    false
                } else {
                    deviceLocation.confirmWidgetHome(location, expectedLocation, ::publicationCurrent)
                    true
                }
            }
            if (place == before) return@cacheMutation accept()
            commitProfileMutation(
                before,
                place,
                writePlace,
                ::current,
                publishIfCurrent = { accept() },
            ) == ProfileMutationResult.APPLIED
        }
}
