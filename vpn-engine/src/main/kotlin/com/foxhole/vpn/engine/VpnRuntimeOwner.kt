package com.foxhole.vpn.engine

import com.foxhole.vpn.profile.VpnProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

enum class EnginePhase { IDLE, CONNECTING, VALIDATING, CONNECTED, STOPPING, ERROR }
enum class EngineFailure { START, VALIDATION, NATIVE_UNAVAILABLE, PROFILE, STOP, GEO, APPLICATION_POLICY, WIREGUARD_DOMAIN_PLATFORM }
class EngineException(val reason: EngineFailure, val processPoisoned: Boolean = false) : IllegalStateException(
    reason.name
)
data class EngineLocation(
    val countryCode: String,
    val city: String,
    val country: String,
    val ip: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
)
data class EngineSnapshot(
    val phase: EnginePhase = EnginePhase.IDLE,
    val profileId: String? = null,
    val location: EngineLocation? = null,
    val failure: EngineFailure? = null,
    val hasOwnedTunnel: Boolean = false,
    val validationFailureCode: String? = null,
    val commandTicket: Long? = null,
    val validatedNetworkHandle: Long? = null,
    val hasDefaultDnsFallback: Boolean = false,
)
data class EngineStopResult(val released: Boolean, val poisoned: Boolean = false)

interface EngineDriver {
    suspend fun open(profile: VpnProfile): EngineSession
    suspend fun open(profile: VpnProfile, commandTicket: Long?): EngineSession = open(profile)
    fun abortPendingTun()
}

interface EngineSession {
    val hasDefaultDnsFallback: Boolean get() = false
    val ownedNetworkHandle: Long? get() = null
    suspend fun validate(): EngineLocation?
    suspend fun refreshLocation(): EngineLocation
    suspend fun networkChanged()
    suspend fun checkHealth(): Boolean
    suspend fun stop(): EngineStopResult
    suspend fun applyApplicationPolicy(
        scope: VpnApplicationScope,
        isCurrent: () -> Boolean,
        persist: suspend () -> Unit
    ): EngineLocation? {
        throw EngineException(EngineFailure.PROFILE)
    }
    suspend fun applyRoutingPolicy(
        policy: VpnRoutingPolicy,
        isCurrent: () -> Boolean,
        persist: suspend () -> Unit
    ): EngineLocation? {
        if (policy.webRules.isNotEmpty() || policy.blockedApplications.isNotEmpty()) {
            throw EngineException(
                EngineFailure.PROFILE
            )
        }
        return applyApplicationPolicy(policy.applicationScope, isCurrent, persist)
    }
}

class VpnRuntimeOwner(
    scope: CoroutineScope,
    onIdle: (EngineDriver) -> Unit,
    onPoisoned: (EngineDriver) -> Unit,
) {
    private val events = Channel<RuntimeEvent>(Channel.UNLIMITED)
    private val loop = VpnRuntimeEventLoop(scope, onIdle, onPoisoned, events)
    val state: StateFlow<EngineSnapshot> = loop.state

    fun connect(profile: VpnProfile, driver: EngineDriver, commandTicket: Long? = null) {
        events.trySend(RuntimeEvent.Connect(profile, driver, commandTicket))
    }
    fun stop(driver: EngineDriver? = null) { events.trySend(RuntimeEvent.Stop(driver)) }
    fun refreshLocation() { events.trySend(RuntimeEvent.Refresh) }
    fun networkChanged() { events.trySend(RuntimeEvent.NetworkChanged) }

    suspend fun applyApplicationPolicy(ticket: Long, target: VpnApplicationScope, isCurrent: () -> Boolean, persist: suspend () -> Unit) {
        applyRoutingPolicy(ticket, VpnRoutingPolicy(target), isCurrent, persist)
    }

    suspend fun applyRoutingPolicy(ticket: Long, target: VpnRoutingPolicy, isCurrent: () -> Boolean, persist: suspend () -> Unit) {
        val reply = CompletableDeferred<Unit>()
        events.send(RuntimeEvent.ApplyPolicy(ticket, target, isCurrent, persist, reply))
        reply.await()
    }
}

private class VpnRuntimeEventLoop(
    private val scope: CoroutineScope,
    private val onIdle: (EngineDriver) -> Unit,
    private val onPoisoned: (EngineDriver) -> Unit,
    private val events: Channel<RuntimeEvent>,
) {
    private val mutable = MutableStateFlow(EngineSnapshot())
    val state: StateFlow<EngineSnapshot> = mutable
    private var generation = 0L
    private var lastAcceptedTicket: Long? = null
    private var probeGeneration = 0L
    private var desired: RuntimeConnectRequest? = null
    private var pending: RuntimeConnectRequest? = null
    private var active: ActiveEngineSession? = null
    private var stopping = false
    private var poisoned = false
    private var finalFailure: EngineFailure? = null
    private var lastValidationFailure: ValidationFailure? = null
    private var probe: Job? = null
    private var health: Job? = null
    private var policyChange: RuntimePolicyChange? = null

    init {
        scope.launch {
            for (event in events) {
                when (event) {
                    is RuntimeEvent.Connect -> connectNow(event.profile, event.driver, event.commandTicket)
                    is RuntimeEvent.Stop -> stopNow(event.driver)
                    is RuntimeEvent.Opened -> opened(event)
                    is RuntimeEvent.Validated -> validated(event)
                    is RuntimeEvent.Stopped -> stopped(event)
                    is RuntimeEvent.Geo -> updateGeo(event)
                    is RuntimeEvent.PendingExpired -> expirePending(event.request)
                    is RuntimeEvent.Health -> healthChecked(event)
                    is RuntimeEvent.ApplyPolicy -> applyPolicy(event)
                    is RuntimeEvent.PolicyApplied -> policyApplied(event)
                    RuntimeEvent.Refresh -> refreshNow()
                    RuntimeEvent.NetworkChanged -> revalidateNow()
                }
            }
        }
    }

    private fun ownsProbe(owner: ActiveEngineSession, version: Long): Boolean =
        active === owner && desired === owner.request && version == probeGeneration && !stopping

    private fun handlesDriver(driver: EngineDriver): Boolean =
        active?.request?.driver === driver || pending?.driver === driver || desired?.driver === driver

    private fun knowsCommand(ticket: Long): Boolean =
        desired?.commandTicket == ticket || active?.request?.commandTicket == ticket || pending?.commandTicket == ticket ||
            (mutable.value.phase == EnginePhase.ERROR && lastAcceptedTicket == ticket)

    private fun applyPolicy(event: RuntimeEvent.ApplyPolicy) {
        val captured = active
        val canChangePolicy = captured != null && !stopping && policyChange == null && desired === captured.request
        if (captured == null || !canChangePolicy || !captured.acceptsPolicy(event)) {
            event.reply.completeExceptionally(EngineException(EngineFailure.START))
            return
        }
        probe?.cancel()
        health?.cancel()
        probeGeneration++
        val change = RuntimePolicyChange(captured, event.isCurrent).also { policyChange = it }
        publish(EngineSnapshot(EnginePhase.VALIDATING, captured.request.profile.id))
        scope.launch {
            val result = captureEngineResult {
                captured.session.applyRoutingPolicy(
                    event.target,
                    { change.current.get() && event.isCurrent() },
                    event.persist
                )
            }
            events.send(RuntimeEvent.PolicyApplied(change, result, event.reply))
        }
    }

    private fun ActiveEngineSession.acceptsPolicy(event: RuntimeEvent.ApplyPolicy): Boolean =
        request.commandTicket == event.ticket && mutable.value.phase == EnginePhase.CONNECTED && event.isCurrent()

    private fun policyApplied(event: RuntimeEvent.PolicyApplied) {
        val change = event.change
        val currentChange = policyChange === change && active === change.active && change.current.get()
        if (currentChange && change.ownerCurrent() && !stopping) {
            policyChange = null
            change.current.set(false)
            if (event.result.isSuccess) {
                change.active.policyBlocked = false
                change.active.validated = true
                publish(
                    EngineSnapshot(EnginePhase.CONNECTED, change.active.request.profile.id, event.result.getOrNull())
                )
                scheduleHealth(change.active)
            } else {
                change.active.policyBlocked = true
                // Retain owned protection and failed frames; only Stop releases them.
                publish(
                    EngineSnapshot(
                        EnginePhase.ERROR,
                        change.active.request.profile.id,
                        failure = EngineFailure.APPLICATION_POLICY
                    )
                )
            }
        }
        event.result.fold({ event.reply.complete(Unit) }, { event.reply.completeExceptionally(it) })
    }

    private fun connectNow(profile: VpnProfile, driver: EngineDriver, commandTicket: Long?) {
        if (poisoned) return
        if (commandTicket != null && knowsCommand(commandTicket)) return
        val sameRequest = desired?.profile == profile && desired?.driver === driver && desired?.commandTicket == commandTicket
        if (sameRequest && mutable.value.phase != EnginePhase.ERROR) {
            return
        }
        policyChange?.current?.set(false)
        policyChange = null
        desired = RuntimeConnectRequest(++generation, profile, driver, commandTicket)
        finalFailure = null
        lastValidationFailure = null
        probe?.cancel()
        health?.cancel()
        probeGeneration++
        if (active != null) {
            stopActive()
        } else if (pending == null) {
            startDesired()
        } else {
            publish(EngineSnapshot(EnginePhase.STOPPING, profile.id))
        }
    }

    private fun stopNow(driver: EngineDriver?) {
        if (poisoned) return
        if (driver != null && !handlesDriver(driver)) return
        policyChange?.current?.set(false)
        policyChange = null
        desired = null
        generation++
        finalFailure = null
        lastValidationFailure = null
        probe?.cancel()
        health?.cancel()
        probeGeneration++
        when {
            active != null -> stopActive()
            pending != null -> {
                val request = checkNotNull(pending)
                request.driver.abortPendingTun()
                publish(EngineSnapshot(EnginePhase.STOPPING, request.profile.id))
                scope.launch {
                    delay(5_000)
                    events.send(RuntimeEvent.PendingExpired(request))
                }
            }
            else -> {
                publish(EngineSnapshot())
                driver?.let(onIdle)
            }
        }
    }

    private fun startDesired() {
        val request = desired ?: return
        if (poisoned || stopping) return
        if (pending != null || active != null) return
        pending = request
        lastAcceptedTicket = request.commandTicket
        publish(EngineSnapshot(EnginePhase.CONNECTING, request.profile.id))
        scope.launch {
            val result = captureEngineResult { request.driver.open(request.profile, request.commandTicket) }
            events.send(RuntimeEvent.Opened(request, result))
        }
    }

    private fun opened(event: RuntimeEvent.Opened) {
        if (pending !== event.request) return
        pending = null
        val session = event.result.getOrNull()
        if (session == null) {
            event.request.driver.abortPendingTun()
            val error = event.result.exceptionOrNull() as? EngineException
            if (error?.processPoisoned == true) {
                poisoned = true
                desired = null
                if (error.reason == EngineFailure.VALIDATION) {
                    lastValidationFailure = classifyValidationFailure(error)
                }
                publish(EngineSnapshot(EnginePhase.ERROR, event.request.profile.id, failure = error.reason))
                onPoisoned(event.request.driver)
                return
            }
            if (desired === event.request) {
                desired = null
                if (error?.reason == EngineFailure.VALIDATION) {
                    lastValidationFailure = classifyValidationFailure(error)
                }
                publish(
                    EngineSnapshot(
                        EnginePhase.ERROR,
                        event.request.profile.id,
                        failure = (event.result.exceptionOrNull() as? EngineException)?.reason ?: EngineFailure.START,
                    )
                )
            } else if (desired != null) startDesired() else publish(EngineSnapshot())
            releaseDriver(event.request.driver)
            return
        }
        active = ActiveEngineSession(event.request, session)
        if (desired !== event.request || generation != event.request.generation) {
            stopActive()
        } else {
            validateActive(rebind = false)
        }
    }

    private fun validateActive(rebind: Boolean) {
        val captured = active ?: return
        if (captured.policyBlocked) return
        val version = ++probeGeneration
        probe?.cancel()
        health?.cancel()
        publish(EngineSnapshot(EnginePhase.VALIDATING, captured.request.profile.id))
        probe = scope.launch {
            val result = captureEngineResult {
                if (rebind) captured.session.networkChanged()
                captured.session.validate()
            }
            events.send(RuntimeEvent.Validated(captured, version, result))
        }
    }

    private fun validated(event: RuntimeEvent.Validated) {
        if (!ownsProbe(event.active, event.version)) return
        lastValidationFailure = event.result.exceptionOrNull()?.let(::classifyValidationFailure)
        if (event.result.isSuccess) {
            event.active.validated = true
            publish(
                EngineSnapshot(
                    EnginePhase.CONNECTED,
                    event.active.request.profile.id,
                    event.result.getOrNull(),
                    hasDefaultDnsFallback = event.active.session.hasDefaultDnsFallback,
                ),
            )
            scheduleHealth(event.active)
        } else if (event.active.validated) {
            publish(
                EngineSnapshot(EnginePhase.ERROR, event.active.request.profile.id, failure = EngineFailure.VALIDATION)
            )
            scheduleHealth(event.active)
        } else {
            desired = null
            finalFailure = EngineFailure.VALIDATION
            stopActive()
        }
    }

    private fun stopActive() {
        val captured = active ?: return
        if (stopping) return
        stopping = true
        probe?.cancel()
        health?.cancel()
        probeGeneration++
        publish(EngineSnapshot(EnginePhase.STOPPING, captured.request.profile.id))
        scope.launch {
            val result = captureEngineResult { captured.session.stop() }
                .getOrDefault(EngineStopResult(released = false, poisoned = true))
            events.send(RuntimeEvent.Stopped(captured, result))
        }
    }

    private fun stopped(event: RuntimeEvent.Stopped) {
        if (active !== event.active) return
        stopping = false
        if (!event.result.released) {
            desired = null
            publish(EngineSnapshot(EnginePhase.ERROR, event.active.request.profile.id, failure = EngineFailure.STOP))
            if (event.result.poisoned) {
                poisoned = true
                onPoisoned(event.active.request.driver)
            }
            return
        }
        active = null
        if (desired != null) {
            startDesired()
        } else {
            publish(
                when {
                    poisoned -> EngineSnapshot(EnginePhase.ERROR, failure = EngineFailure.STOP)
                    finalFailure != null -> EngineSnapshot(EnginePhase.ERROR, failure = finalFailure)
                    else -> EngineSnapshot()
                }
            )
        }
        releaseDriver(event.active.request.driver)
    }

    private fun expirePending(request: RuntimeConnectRequest) {
        if (pending !== request || desired === request) return
        poisoned = true
        publish(EngineSnapshot(EnginePhase.ERROR, request.profile.id, failure = EngineFailure.STOP))
        onPoisoned(request.driver)
    }

    private fun refreshNow() {
        val captured = active ?: return
        if (mutable.value.phase != EnginePhase.CONNECTED || stopping) return
        val version = ++probeGeneration
        probe?.cancel()
        health?.cancel()
        probe = scope.launch {
            events.send(RuntimeEvent.Geo(captured, version, captureEngineResult { captured.session.refreshLocation() }))
        }
    }

    private fun updateGeo(event: RuntimeEvent.Geo) {
        if (!ownsProbe(event.active, event.version)) return
        publish(
            mutable.value.copy(
                location = event.result.getOrNull(),
                failure = if (event.result.isFailure) EngineFailure.GEO else null
            )
        )
        scheduleHealth(event.active)
    }

    private fun revalidateNow() {
        if (policyChange != null) return
        if (active?.policyBlocked == true) return
        if (active != null && desired === active?.request && !stopping) validateActive(rebind = true)
    }

    private fun scheduleHealth(captured: ActiveEngineSession) {
        health?.cancel()
        val version = probeGeneration
        health = scope.launch {
            delay(10_000)
            events.send(RuntimeEvent.Health(captured, version, captureEngineResult { captured.session.checkHealth() }))
        }
    }

    private fun healthChecked(event: RuntimeEvent.Health) {
        if (!ownsProbe(event.active, event.version) || poisoned) return
        if (event.result.isFailure) {
            lastValidationFailure = classifyValidationFailure(event.result.exceptionOrNull())
            publish(
                EngineSnapshot(EnginePhase.ERROR, event.active.request.profile.id, failure = EngineFailure.VALIDATION)
            )
            scheduleHealth(event.active)
        } else if (event.result.getOrNull() == true || mutable.value.phase == EnginePhase.ERROR) {
            validateActive(rebind = false)
        } else {
            scheduleHealth(event.active)
        }
    }

    private fun publish(snapshot: EngineSnapshot) {
        val ticket = when (snapshot.phase) {
            EnginePhase.CONNECTED, EnginePhase.VALIDATING -> active?.request?.commandTicket
            EnginePhase.CONNECTING -> (pending ?: desired)?.commandTicket
            EnginePhase.STOPPING -> (active?.request ?: pending ?: desired)?.commandTicket
            EnginePhase.ERROR -> {
                val owner = active?.request ?: pending
                if (owner != null) owner.commandTicket else lastAcceptedTicket
            }
            EnginePhase.IDLE -> null
        }
        if (snapshot.phase == EnginePhase.IDLE) lastAcceptedTicket = null
        mutable.value = snapshot.copy(
            hasOwnedTunnel = active != null,
            location = snapshot.location.takeIf { snapshot.phase == EnginePhase.CONNECTED },
            validationFailureCode = if (snapshot.failure == EngineFailure.VALIDATION) lastValidationFailure?.name else null,
            commandTicket = ticket,
            validatedNetworkHandle = active?.takeIf {
                it.validated && snapshot.phase == EnginePhase.CONNECTED
            }?.session?.ownedNetworkHandle,
        )
    }

    private fun releaseDriver(driver: EngineDriver) {
        if (desired?.driver !== driver && pending?.driver !== driver && active?.request?.driver !== driver) {
            onIdle(
                driver
            )
        }
    }
}

private data class RuntimeConnectRequest(val generation: Long, val profile: VpnProfile, val driver: EngineDriver, val commandTicket: Long?)
private data class ActiveEngineSession(
    val request: RuntimeConnectRequest,
    val session: EngineSession,
    var validated: Boolean = false,
    var policyBlocked: Boolean = false
)
private class RuntimePolicyChange(val active: ActiveEngineSession, val ownerCurrent: () -> Boolean) {
    val current = AtomicBoolean(true)
}
private sealed interface RuntimeEvent {
    data class Connect(val profile: VpnProfile, val driver: EngineDriver, val commandTicket: Long?) : RuntimeEvent
    data class Stop(val driver: EngineDriver?) : RuntimeEvent
    data class Opened(val request: RuntimeConnectRequest, val result: Result<EngineSession>) : RuntimeEvent
    data class Validated(
        val active: ActiveEngineSession,
        val version: Long,
        val result: Result<EngineLocation?>
    ) : RuntimeEvent
    data class Stopped(val active: ActiveEngineSession, val result: EngineStopResult) : RuntimeEvent
    data class Geo(
        val active: ActiveEngineSession,
        val version: Long,
        val result: Result<EngineLocation>
    ) : RuntimeEvent
    data class PendingExpired(val request: RuntimeConnectRequest) : RuntimeEvent
    data class Health(val active: ActiveEngineSession, val version: Long, val result: Result<Boolean>) : RuntimeEvent
    data class ApplyPolicy(
        val ticket: Long,
        val target: VpnRoutingPolicy,
        val isCurrent: () -> Boolean,
        val persist: suspend () -> Unit,
        val reply: CompletableDeferred<Unit>
    ) : RuntimeEvent
    data class PolicyApplied(
        val change: RuntimePolicyChange,
        val result: Result<EngineLocation?>,
        val reply: CompletableDeferred<Unit>
    ) : RuntimeEvent
    data object Refresh : RuntimeEvent
    data object NetworkChanged : RuntimeEvent
}

private suspend inline fun <T> captureEngineResult(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    // A nested native deadline must settle this request; owner cancellation still propagates.
    currentCoroutineContext().ensureActive()
    Result.failure(cancelled)
} catch (failure: Exception) {
    Result.failure(failure)
}
