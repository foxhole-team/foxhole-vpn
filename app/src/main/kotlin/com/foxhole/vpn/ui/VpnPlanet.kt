package com.foxhole.vpn.ui

import android.animation.ValueAnimator
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnLocation
import com.foxhole.vpn.VpnPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

private val processGlobeEntrance = GlobeEntranceGate()
private const val GLOBE_DISTANT_SCALE = .08f
private val GlobeEntranceSpec = tween<Float>(1_250, easing = CubicBezierEasing(.22f, .30f, .24f, 1f))

@Composable
internal fun rememberGlobeEntranceScale(entrance: GlobeEntranceGate = processGlobeEntrance) =
    remember(entrance) { mutableFloatStateOf(if (entrance.isPending()) GLOBE_DISTANT_SCALE else 1f) }

internal fun homeArrivalAlpha(scale: Float): Float {
    val fraction = ((scale - GLOBE_DISTANT_SCALE) / (.85f - GLOBE_DISTANT_SCALE)).coerceIn(0f, 1f)
    return .36f + .64f * fraction * (2f - fraction)
}

@Composable
internal fun VpnPlanet(
    route: GlobeRoute,
    connected: Boolean,
    deviceLocation: VpnLocation?,
    exitLocation: VpnLocation?,
    modifier: Modifier = Modifier,
    connectionId: Long? = null,
    claimConnectionCue: (Long) -> Boolean = { true },
    phase: VpnPhase = if (connected) VpnPhase.CONNECTED else VpnPhase.IDLE,
    entrance: GlobeEntranceGate = processGlobeEntrance,
    homeVisible: Boolean = true,
    scale: androidx.compose.runtime.MutableFloatState = rememberGlobeEntranceScale(entrance),
) {
    val geometryState = produceState<PreparedGlobe?>(null) {
        value = withContext(Dispatchers.Default) { PreparedGlobe(Build.VERSION.SDK_INT < 29) }
    }
    val orientation = rememberSaveable(saver = GlobeOrientationSaver) { mutableStateOf(GlobeOrientation()) }
    val movement = remember { GlobeMotionState(orientation) }
    val settledOrientation = movement.settledOrientation
    val moving = movement.moving
    val fullReady = movement.fullReady
    val motion = movement.motion
    val hapticFeedback = LocalHapticFeedback.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val resumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)
    val coldPendingState = remember(entrance) { mutableStateOf(entrance.isPending()) }
    var coldPending by coldPendingState
    val canvasWidthState = remember { mutableIntStateOf(0) }
    var canvasWidth by canvasWidthState
    val visibleBoundsState = remember { mutableStateOf(false) }
    val visible = globeViewportVisible(homeVisible, resumed, visibleBoundsState)
    val entranceInterruptedBinding = remember { mutableStateOf(false) }
    var entranceInterrupted by entranceInterruptedBinding
    val resolver = LocalContext.current.contentResolver
    val confirmation = validatedGlobeExit(connected, exitLocation) && route.exit != null
    val currentConfirmation = rememberUpdatedState(confirmation)
    val currentTarget = rememberUpdatedState(route.center)
    val currentDevice = rememberUpdatedState(route.device != null)
    val currentClaim = rememberUpdatedState(claimConnectionCue)
    val currentConnectionId = rememberUpdatedState(connectionId)
    val connectionCue = rememberSaveable(saver = GlobeConnectionCueSaver) { GlobeConnectionCue() }
    val arcReveal = movement.arcReveal
    val touchActive = movement.touchActive
    val scope = rememberCoroutineScope()
    val centerRequestState = movement.centerRequestState
    val calloutCueState = rememberSaveable(saver = GlobeCalloutCueSaver) { mutableStateOf(GlobeCalloutCue()) }
    var calloutCue by calloutCueState
    val previousPhaseState = rememberSaveable { mutableStateOf(phase.name) }
    val cues =
        remember(
            currentConfirmation,
            currentTarget,
            currentDevice,
            currentClaim,
            currentConnectionId,
            connectionCue,
            calloutCueState,
            previousPhaseState
        ) {
            GlobeCueBindings(
                currentConfirmation,
                currentTarget,
                currentDevice,
                currentClaim,
                currentConnectionId,
                connectionCue,
                calloutCueState,
                previousPhaseState
            )
        }
    val callout = if (phase == VpnPhase.IDLE || phase == VpnPhase.CONNECTED) {
        calloutCue.visible(
            confirmation
        )
    } else {
        GlobeCallout.NONE
    }

    fun cancelMotion(): Int { return cancelGlobeMotion(motion, currentConfirmation, arcReveal) }

    fun motionAllowed() = globeAnimationAllowed(scope, resolver, lifecycle)

    fun interruptEntrance() {
        if (scale.floatValue < 1f) {
            entranceInterrupted = true
            coldPending = false
            entrance.claim()
            scale.floatValue = 1f
        }
    }

    GlobeEntranceEffect(entrance, scale, movement, hapticFeedback, lifecycle, coldPendingState, visible, entranceInterruptedBinding, cues, ::cancelMotion, ::motionAllowed)

    fun requestCenter(): Boolean {
        return requestGlobeCenter(route, orientation, settledOrientation, moving, hapticFeedback, lifecycle, currentConfirmation, centerRequestState, calloutCueState, ::cancelMotion, ::interruptEntrance)
    }

    ObserveGlobeLifecycle(orientation, settledOrientation, moving, lifecycle, ::cancelMotion)
    GlobeConnectionEffect(route, connectionId, claimConnectionCue, phase, movement, hapticFeedback, lifecycle, coldPendingState, confirmation, cues, scope, centerRequestState, ::cancelMotion, ::motionAllowed)
    val settled = settledOrientation.value
    PrepareSettledGlobe(geometryState, fullReady, settled)
    UpdateGlobeCallout(route, deviceLocation, phase, geometryState, orientation, settledOrientation, coldPendingState, visible, confirmation, touchActive, centerRequestState, calloutCueState, ::motionAllowed)
    CenterGlobeOnRoute(route, orientation, settledOrientation, moving, motion, lifecycle, scope, centerRequestState, ::cancelMotion, ::motionAllowed)

    fun turn(horizontal: Float, vertical: Float): Boolean {
        interruptEntrance()
        cancelMotion()
        moving.value = false
        orientation.value = orientation.value.turn(horizontal, vertical)
        settledOrientation.value = orientation.value
        return true
    }
    val routeGeometry = remember(route) { GlobeRouteGeometry(route) }
    val effectPhase = movement.effectPhase
    val hasEffect by rememberGlobeRouteEffect(routeGeometry, confirmation, geometryState, movement)
    val powerSaving = rememberSkyPowerSaving()
    val animateEffects = allowGlobeHighlights(visible, hasEffect, powerSaving, ::motionAllowed)
    AnimateGlobeHighlights(effectPhase, animateEffects)
    val colors = LocalVpnColors.current
    val brushes = rememberGlobeAppearance(colors)
    val labels = globeActionLabels()
    Box(
        modifier.globeViewport(canvasWidthState, visibleBoundsState, scale, movement, colors)
    ) {
        Canvas(
            modifier = Modifier.fillMaxSize()
                .graphicsLayer()
                .pointerInput(route, hapticFeedback) {
                    trackGlobeGestures(movement, hapticFeedback, cues, scope, ::cancelMotion, ::motionAllowed, ::interruptEntrance, ::requestCenter, routeGeometry)
                }
                .semantics {
                    globeAccessibility(route, geometryState, movement, confirmation, cues, ::cancelMotion, ::requestCenter, ::turn, labels)
                },
        ) {
            drawGlobeSurface(geometryState, movement, brushes)
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            if (size.width <= 0f) return@Canvas
            withTransform({ scale(size.width / 400f, size.width / 400f, Offset.Zero) }) {
                drawPlanetEdge(brushes)
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawGlobeHighlights(geometryState, movement, confirmation, routeGeometry, animateEffects, brushes)
        }
        GlobeLocationCallout(
            callout,
            deviceLocation,
            exitLocation,
            route,
            routeGeometry,
            movement,
            cues,
            canvasWidthState
        )
    }
}

private fun locationForCallout(
    callout: GlobeCallout,
    deviceLocation: VpnLocation?,
    exitLocation: VpnLocation?,
): VpnLocation? =
    when (callout) {
        GlobeCallout.DEVICE -> deviceLocation
        GlobeCallout.SERVER -> exitLocation
        GlobeCallout.NONE -> null
    }

private fun pointForCallout(callout: GlobeCallout, route: GlobeRoute): FloatArray? =
    when (callout) {
        GlobeCallout.DEVICE -> route.device
        GlobeCallout.SERVER -> route.exit
        GlobeCallout.NONE -> null
    }

private val GlobeOrientationSaver = listSaver<MutableState<GlobeOrientation>, Float>(
    save = { listOf(it.value.yaw, it.value.pitch) },
    restore = { mutableStateOf(GlobeOrientation(it[0], it[1])) },
)

// A new process must not inherit the old process's consumed connection ticket.
private val GlobeProcessId = UUID.randomUUID().toString()
private val GlobeCalloutCueSaver = Saver<MutableState<GlobeCalloutCue>, Any>(
    save = { it.value.save(GlobeProcessId) },
    restore = {
        mutableStateOf(GlobeCalloutCue.restore(it, GlobeProcessId))
    },
)

private val GlobeConnectionCueSaver = Saver<GlobeConnectionCue, Any>(
    save = { listOf(GlobeProcessId, it.consumedConnectionId) },
    restore = { GlobeConnectionCue.restore(it, GlobeProcessId) },
)

private class GlobeMotionJob {
    var job: Job? = null
    var generation: Int = 0
        private set
    var connectionActive: Boolean = false
        private set

    fun cancel(): Int {
        generation++
        job?.cancel()
        job = null
        connectionActive = false
        return generation
    }

    fun startConnection(): Int = cancel().also { connectionActive = true }

    fun finishConnection() { connectionActive = false }
}
private val GlobeRecenterSpec = tween<Float>(600, easing = CubicBezierEasing(.05f, .7f, .1f, 1f))
private val GlobeConnectionSpec = tween<Float>(750, easing = CubicBezierEasing(.4f, 0f, .2f, 1f))

private class PreparedGlobe(legacyPaths: Boolean) {
    val full = PlanetGeometry(legacyPaths, fastUpdates = true, landOnly = true)
    val drag = PlanetGeometry(legacyPaths, fastUpdates = true, landOnly = true)
    val updateLock = Mutex()
}

@Composable
private fun ObserveGlobeLifecycle(
    orientation: MutableState<GlobeOrientation>,
    settledOrientation: MutableState<GlobeOrientation>,
    moving: MutableState<Boolean>,
    lifecycle: Lifecycle,
    cancelMotion: () -> Int,
) {
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                cancelMotion()
                settledOrientation.value = orientation.value
                moving.value = false
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            cancelMotion()
        }
    }
}

@Composable
private fun PrepareSettledGlobe(
    geometryState: State<PreparedGlobe?>,
    fullReady: MutableState<GlobeOrientation?>,
    settled: GlobeOrientation,
) {
    val geometry by geometryState
    LaunchedEffect(geometry, settled) {
        val prepared = geometry ?: return@LaunchedEffect
        fullReady.value = null
        withContext(Dispatchers.Default) {
            prepared.updateLock.withLock { prepared.full.update(settled) }
        }
        fullReady.value = settled
    }
}

@Composable
private fun UpdateGlobeCallout(
    route: GlobeRoute,
    deviceLocation: VpnLocation?,
    phase: VpnPhase,
    geometryState: State<PreparedGlobe?>,
    orientation: MutableState<GlobeOrientation>,
    settledOrientation: MutableState<GlobeOrientation>,
    coldPendingState: MutableState<Boolean>,
    visible: Boolean,
    confirmation: Boolean,
    touchActive: MutableState<Boolean>,
    centerRequestState: MutableIntState,
    calloutCueState: MutableState<GlobeCalloutCue>,
    motionAllowed: () -> Boolean,
) {
    val geometry by geometryState
    val coldPending by coldPendingState
    var centerRequest by centerRequestState
    var calloutCue by calloutCueState
    LaunchedEffect(route.device?.contentHashCode(), confirmation, phase, geometry != null, visible, coldPending) {
        if (coldPending || geometry == null || !visible) return@LaunchedEffect
        val coordinates = deviceLocation?.takeIf {
            phase == VpnPhase.IDLE
        }?.let { GlobeCoordinates.from(it.latitude, it.longitude) }
        val openIntro = calloutCue.introPending && coordinates != null && !confirmation
        calloutCue = calloutCue.locationReady(confirmation, coordinates != null)
        if (openIntro && coordinates != null && !touchActive.value) {
            if (motionAllowed()) {
                centerRequest++
            } else {
                orientation.value = GlobeOrientation.centeredOn(coordinates)
                settledOrientation.value = orientation.value
            }
        }
    }
}

@Composable
private fun CenterGlobeOnRoute(
    route: GlobeRoute,
    orientation: MutableState<GlobeOrientation>,
    settledOrientation: MutableState<GlobeOrientation>,
    moving: MutableState<Boolean>,
    motion: GlobeMotionJob,
    lifecycle: Lifecycle,
    scope: CoroutineScope,
    centerRequestState: MutableIntState,
    cancelMotion: () -> Int,
    motionAllowed: () -> Boolean,
) {
    val centerRequest by centerRequestState
    LaunchedEffect(centerRequest) {
        val target = route.center
        if (centerRequest == 0 || target == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        val ticket = cancelMotion()
        val from = orientation.value
        if (!motionAllowed()) {
            orientation.value = target
            settledOrientation.value = target
            moving.value = false
            return@LaunchedEffect
        }
        moving.value = true
        motion.job = scope.launch {
            try {
                animate(0f, 1f, animationSpec = GlobeRecenterSpec) { fraction, _ ->
                    if (motion.generation == ticket) orientation.value = from.toward(target, fraction)
                }
            } finally {
                if (motion.generation == ticket) {
                    settledOrientation.value = orientation.value
                    moving.value = false
                }
            }
        }
    }
}

@Composable
private fun AnimateGlobeHighlights(
    effectPhase: MutableFloatState,
    animateEffects: Boolean,
) {
    LaunchedEffect(animateEffects) {
        if (!animateEffects) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (isActive) {
            delay(24)
            withFrameNanos { now ->
                val elapsed = (now - previous).coerceIn(0L, 160_000_000L)
                effectPhase.floatValue = (effectPhase.floatValue + elapsed / 2_000_000_000f) % 1f
                previous = now
            }
        }
    }
}

private fun cancelGlobeMotion(
    motion: GlobeMotionJob,
    currentConfirmation: State<Boolean>,
    arcReveal: MutableFloatState,
): Int {
    val connectionActive = motion.connectionActive
    val ticket = motion.cancel()
    if (connectionActive) arcReveal.floatValue = if (currentConfirmation.value) 1f else 0f
    return ticket
}

private fun requestGlobeCenter(
    route: GlobeRoute,
    orientation: MutableState<GlobeOrientation>,
    settledOrientation: MutableState<GlobeOrientation>,
    moving: MutableState<Boolean>,
    hapticFeedback: HapticFeedback,
    lifecycle: Lifecycle,
    currentConfirmation: State<Boolean>,
    centerRequestState: MutableIntState,
    calloutCueState: MutableState<GlobeCalloutCue>,
    cancelMotion: () -> Int,
    interruptEntrance: () -> Unit,
): Boolean {
    var centerRequest by centerRequestState
    var calloutCue by calloutCueState
    if (route.center == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return false
    interruptEntrance()
    cancelMotion()
    moving.value = false
    settledOrientation.value = orientation.value
    calloutCue = calloutCue.recenter(currentConfirmation.value)
    centerRequest++
    hapticFeedback.performHapticFeedback(HapticFeedbackType.GestureEnd)
    return true
}

private class GlobeMotionState(val orientation: MutableState<GlobeOrientation>) {
    val settledOrientation = mutableStateOf(orientation.value)
    val moving = mutableStateOf(false)
    val fullReady = mutableStateOf<GlobeOrientation?>(null)
    val motion = GlobeMotionJob()
    val dragHaptics = GlobeDragHaptics()
    val arcReveal = mutableFloatStateOf(0f)
    val touchActive = mutableStateOf(false)
    val centerRequestState = mutableIntStateOf(0)
    val effectPhase = mutableFloatStateOf(0f)
}

private class GlobeCueBindings(
    val currentConfirmation: State<Boolean>,
    val currentTarget: State<GlobeOrientation?>,
    val currentDevice: State<Boolean>,
    val currentClaim: State<Function1<Long, Boolean>>,
    val currentConnectionId: State<Long?>,
    val connectionCue: GlobeConnectionCue,
    val calloutCueState: MutableState<GlobeCalloutCue>,
    val previousPhaseState: MutableState<String>,
)

private class GlobeActionLabels(
    val description: String,
    val loading: String,
    val left: String,
    val right: String,
    val up: String,
    val down: String,
    val reset: String,
    val centerAction: String,
    val deviceAction: String,
    val exitAction: String,
)

@Composable
private fun globeActionLabels() = GlobeActionLabels(
    description = stringResource(R.string.vpn_globe),
    loading = stringResource(R.string.vpn_globe_loading),
    left = stringResource(R.string.vpn_globe_left),
    right = stringResource(R.string.vpn_globe_right),
    up = stringResource(R.string.vpn_globe_up),
    down = stringResource(R.string.vpn_globe_down),
    reset = stringResource(R.string.vpn_globe_reset),
    centerAction = stringResource(R.string.vpn_globe_center),
    deviceAction = stringResource(R.string.vpn_globe_device),
    exitAction = stringResource(R.string.vpn_globe_server),
)

private suspend fun PointerInputScope.trackGlobeGestures(
    movement: GlobeMotionState,
    hapticFeedback: HapticFeedback,
    cues: GlobeCueBindings,
    scope: CoroutineScope,
    cancelMotion: () -> Int,
    motionAllowed: () -> Boolean,
    interruptEntrance: () -> Unit,
    requestCenter: () -> Boolean,
    routeGeometry: GlobeRouteGeometry,
) {
    val orientation = movement.orientation
    val settledOrientation = movement.settledOrientation
    val moving = movement.moving
    val motion = movement.motion
    val dragHaptics = movement.dragHaptics
    val touchActive = movement.touchActive
    var calloutCue by cues.calloutCueState
    fun rotate(amount: Offset, eventMillis: Long) = movement.rotateGesture(
        amount,
        eventMillis,
        size.width,
        hapticFeedback
    )
    awaitEachGesture {
        val first = awaitFirstDown(requireUnconsumed = false)
        val center = Offset(size.width * .5f, size.width * 193f / 400f)
        if ((first.position - center).getDistance() > size.width * 145f / 400f) return@awaitEachGesture
        interruptEntrance()
        val gestureTicket = cancelMotion()
        touchActive.value = true
        moving.value = false
        settledOrientation.value = orientation.value
        first.consume()
        calloutCue = calloutCue.touchStarted()
        val velocity = GlobePointerVelocity(first)
        velocity.track(first)
        var moved = false
        var released = false
        var completed = false
        try {
            val start = awaitTouchSlopOrCancellation(first.id) { change, amount ->
                if (motion.generation == gestureTicket) {
                    moved = true
                    calloutCue = calloutCue.dismissDevice()
                    moving.value = true
                    dragHaptics.beginDrag()
                    velocity.track(change)
                    rotate(amount, change.uptimeMillis)
                }
                change.consume()
            }
            if (start != null) released = trackGlobeDrag(start, gestureTicket, movement, velocity, ::rotate)
            completed = true
        } finally {
            touchActive.value = false
            dragHaptics.endDrag()
            if (!completed && motion.generation == gestureTicket) {
                settledOrientation.value = orientation.value
                moving.value = false
            }
            val completedTap = completed && !moved && motion.generation == gestureTicket
            if (completedTap) completeGlobeTap(first, routeGeometry, movement, cues, requestCenter)
            if (completed && moved && motion.generation == gestureTicket) {
                finishGlobeDrag(released, velocity.tracker, movement, scope, cancelMotion, motionAllowed)
            }
        }
    }
}

private fun SemanticsPropertyReceiver.globeAccessibility(
    route: GlobeRoute,
    geometryBinding: State<PreparedGlobe?>,
    movement: GlobeMotionState,
    confirmation: Boolean,
    cues: GlobeCueBindings,
    cancelMotion: () -> Int,
    requestCenter: () -> Boolean,
    turn: (Float, Float) -> Boolean,
    labels: GlobeActionLabels,
) {
    val geometry by geometryBinding
    val orientation = movement.orientation
    val settledOrientation = movement.settledOrientation
    val moving = movement.moving
    val fullReady = movement.fullReady
    var calloutCue by cues.calloutCueState
    val description = labels.description
    val loading = labels.loading
    val left = labels.left
    val right = labels.right
    val up = labels.up
    val down = labels.down
    val reset = labels.reset
    val centerAction = labels.centerAction
    val deviceAction = labels.deviceAction
    val exitAction = labels.exitAction
    contentDescription = description
    role = Role.Image
    onClick(centerAction) { requestCenter() }
    if (geometry == null || moving.value || fullReady.value != settledOrientation.value) stateDescription = loading
    customActions = listOf(
        CustomAccessibilityAction(left) { turn(-20f, 0f) },
        CustomAccessibilityAction(right) { turn(20f, 0f) },
        CustomAccessibilityAction(up) { turn(0f, -20f) },
        CustomAccessibilityAction(down) { turn(0f, 20f) },
        CustomAccessibilityAction(deviceAction) {
            if (route.device == null) {
                false
            } else {
                calloutCue = calloutCue.showDevice(confirmation)
                true
            }
        },
        CustomAccessibilityAction(exitAction) {
            if (!confirmation || route.exit == null) {
                false
            } else {
                calloutCue = calloutCue.showServer(true)
                true
            }
        },
        CustomAccessibilityAction(reset) {
            cancelMotion()
            moving.value = false
            calloutCue = calloutCue.dismissDevice()
            orientation.value = GlobeOrientation()
            settledOrientation.value = orientation.value
            true
        },
    )
}

private fun DrawScope.drawGlobeSurface(
    geometryBinding: State<PreparedGlobe?>,
    movement: GlobeMotionState,
    brushes: GlobeAppearance,
) {
    val geometry by geometryBinding
    val orientation = movement.orientation
    val moving = movement.moving
    val fullReady = movement.fullReady
    val prepared = geometry ?: return
    if (size.width <= 0f) return
    val fullDetail = !moving.value && fullReady.value == orientation.value
    val mesh = if (fullDetail) prepared.full else prepared.drag.apply { update(orientation.value) }
    withTransform({ scale(size.width / 400f, size.width / 400f, Offset.Zero) }) {
        drawPlanetGeography(mesh, brushes)
    }
}

private fun DrawScope.drawGlobeHighlights(
    geometryBinding: State<PreparedGlobe?>,
    movement: GlobeMotionState,
    confirmation: Boolean,
    routeGeometry: GlobeRouteGeometry,
    animateEffects: Boolean,
    brushes: GlobeAppearance,
) {
    val geometry by geometryBinding
    val orientation = movement.orientation
    val arcReveal = movement.arcReveal
    val effectPhase = movement.effectPhase
    val prepared = geometry ?: return
    if (size.width <= 0f) return
    routeGeometry.update(orientation.value, if (confirmation) arcReveal.floatValue else 0f)
    withTransform({ scale(size.width / 400f, size.width / 400f, Offset.Zero) }) {
        drawGlobeRoute(
            routeGeometry,
            prepared.full.sphere,
            brushes,
            confirmation,
            1.dp.toPx() * 400f / size.width,
            if (animateEffects) effectPhase.floatValue else null
        )
    }
}

@Composable
private fun GlobeEntranceEffect(
    entrance: GlobeEntranceGate,
    scale: androidx.compose.runtime.MutableFloatState,
    movement: GlobeMotionState,
    hapticFeedback: HapticFeedback,
    lifecycle: Lifecycle,
    coldPendingBinding: MutableState<Boolean>,
    visible: Boolean,
    entranceInterruptedBinding: MutableState<Boolean>,
    cues: GlobeCueBindings,
    cancelMotion: () -> Int,
    motionAllowed: () -> Boolean,
) {
    val orientation = movement.orientation
    val moving = movement.moving
    val motion = movement.motion
    var coldPending by coldPendingBinding
    val entranceInterrupted by entranceInterruptedBinding
    val currentConfirmation = cues.currentConfirmation
    val currentTarget = cues.currentTarget
    val currentConnectionId = cues.currentConnectionId
    val arcReveal = movement.arcReveal
    LaunchedEffect(visible, entranceInterrupted) {
        if (!canDisplayGlobeEntrance(coldPending, visible, entranceInterrupted)) return@LaunchedEffect
        if (!entrance.claim()) {
            scale.floatValue = 1f
            coldPending = false
            return@LaunchedEffect
        }
        var destination = currentTarget.value ?: orientation.value
        var arrivalConnectionId = currentConnectionId.value.takeIf { currentConfirmation.value }
        var source = destination.turn(if (currentTarget.value != null) -85f else -35f, -10f)
        val ticket = cancelMotion()
        var completed = false
        try {
            if (motionAllowed()) {
                moving.value = true
                orientation.value = source
                var segmentStart = 0f
                animate(0f, 1f, animationSpec = GlobeEntranceSpec) { fraction, _ ->
                    if (motion.generation == ticket) {
                        scale.floatValue = GLOBE_DISTANT_SCALE + (1f - GLOBE_DISTANT_SCALE) * fraction
                        // Keep angular motion continuous if the location arrives during the approach.
                        val latest = currentTarget.value
                        if (latest != null && latest != destination && fraction < .75f) {
                            source = orientation.value
                            destination = latest
                            segmentStart = fraction
                            arrivalConnectionId = currentConnectionId.value.takeIf { currentConfirmation.value }
                        }
                        orientation.value = source.toward(destination, (fraction - segmentStart) / (1f - segmentStart))
                        if (currentConfirmation.value) arcReveal.floatValue = fraction
                    }
                }
                completed = true
            }
        } finally {
            scale.floatValue = 1f
            if (!entranceInterrupted && motion.generation == ticket) {
                settleGlobeEntrance(
                    movement,
                    cues,
                    destination,
                    arrivalConnectionId,
                    completed,
                    lifecycle,
                    hapticFeedback
                )
            }
            coldPending = false
        }
    }
}

@Composable
private fun GlobeConnectionEffect(
    route: GlobeRoute,
    connectionId: Long?,
    claimConnectionCue: (Long) -> Boolean,
    phase: VpnPhase,
    movement: GlobeMotionState,
    hapticFeedback: HapticFeedback,
    lifecycle: Lifecycle,
    coldPendingBinding: MutableState<Boolean>,
    confirmation: Boolean,
    cues: GlobeCueBindings,
    scope: CoroutineScope,
    centerRequestBinding: MutableIntState,
    cancelMotion: () -> Int,
    motionAllowed: () -> Boolean,
) {
    val orientation = movement.orientation
    val settledOrientation = movement.settledOrientation
    val moving = movement.moving
    val motion = movement.motion
    val coldPending by coldPendingBinding
    val connectionCue = cues.connectionCue
    val arcReveal = movement.arcReveal
    val touchActive = movement.touchActive
    var centerRequest by centerRequestBinding
    var calloutCue by cues.calloutCueState
    var previousPhase by cues.previousPhaseState
    LaunchedEffect(phase, connectionId, confirmation, coldPending) {
        if (coldPending) return@LaunchedEffect
        val returnedHome = phase == VpnPhase.IDLE && previousPhase != VpnPhase.IDLE.name
        previousPhase = phase.name
        calloutCue = calloutCue.phaseChanged(phase, returnedHome, route.device != null)
        if (returnedHome && route.center != null) centerRequest++
        calloutCue = calloutCue.connectionChanged(confirmation, connectionId)
        val start = connectionCue.beginIfNew(connectionId, confirmation)
        val claimed = start && connectionId != null && claimConnectionCue(connectionId)
        if (!confirmation) {
            if (motion.connectionActive) {
                cancelMotion()
                settledOrientation.value = orientation.value
                moving.value = false
            }
            arcReveal.floatValue = 0f
            return@LaunchedEffect
        }
        calloutCue = calloutCue.locationReady(confirmed = true, hasDevice = route.device != null)
        if (!claimed || touchActive.value || !motionAllowed()) {
            arcReveal.floatValue = 1f
            return@LaunchedEffect
        }
        val target = route.center ?: return@LaunchedEffect
        val ticket = motion.startConnection()
        val from = orientation.value
        arcReveal.floatValue = 0f
        moving.value = true
        animateGlobeConnection(movement, cues, scope, ticket, from, target, connectionId, lifecycle, hapticFeedback)
    }
}

private fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.completeGlobeTap(
    first: PointerInputChange,
    routeGeometry: GlobeRouteGeometry,
    movement: GlobeMotionState,
    cues: GlobeCueBindings,
    requestCenter: () -> Boolean,
) {
    var calloutCue by cues.calloutCueState
    if (currentEvent.changes.any {
            it.id == first.id && !it.pressed
        }
    ) {
        routeGeometry.update(
            movement.orientation.value,
            if (cues.currentConfirmation.value) movement.arcReveal.floatValue else 0f
        )
        val position = first.position * (400f / size.width)
        val hitRadius = 24.dp.toPx() * 400f / size.width
        val hit = globeMarkerHit(
            routeGeometry.device,
            routeGeometry.exit.takeIf { cues.currentConfirmation.value },
            position,
            hitRadius,
            2.dp.toPx() * 400f / size.width,
            calloutCue.visible(cues.currentConfirmation.value)
        )
        when (hit) {
            GlobeCallout.SERVER -> calloutCue = calloutCue.showServer(cues.currentConfirmation.value)
            GlobeCallout.DEVICE -> calloutCue = calloutCue.toggleDevice(cues.currentConfirmation.value)
            GlobeCallout.NONE -> requestCenter()
        }
    }
}

private fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.finishGlobeDrag(
    released: Boolean,
    tracker: VelocityTracker,
    movement: GlobeMotionState,
    scope: CoroutineScope,
    cancelMotion: () -> Int,
    motionAllowed: () -> Boolean,
) {
    val ticket = cancelMotion()
    val velocity = if (released) tracker.calculateVelocity() else androidx.compose.ui.unit.Velocity.Zero
    val from = movement.orientation.value
    val fling = if (motionAllowed()) {
        globeFlingMotion(
            velocity.x,
            velocity.y,
            size.width
        )
    } else {
        null
    }
    if (fling == null) {
        movement.settledOrientation.value = from
        movement.moving.value = false
    } else {
        movement.motion.job = scope.launch {
            try {
                animateDecay(0f, fling.initialSpeed, fling.decay) { distance, _ ->
                    if (movement.motion.generation == ticket) {
                        if (motionAllowed()) {
                            movement.orientation.value = fling.orientationAt(from, distance)
                        } else {
                            cancelMotion()
                            movement.settledOrientation.value = movement.orientation.value
                            movement.moving.value = false
                        }
                    }
                }
            } finally {
                if (movement.motion.generation == ticket) {
                    movement.settledOrientation.value = movement.orientation.value
                    movement.moving.value = false
                }
            }
        }
    }
}

private fun settleGlobeEntrance(
    movement: GlobeMotionState,
    cues: GlobeCueBindings,
    destination: GlobeOrientation,
    arrivalConnectionId: Long?,
    completed: Boolean,
    lifecycle: Lifecycle,
    hapticFeedback: HapticFeedback,
) {
    var calloutCue by cues.calloutCueState
    movement.orientation.value = destination
    movement.settledOrientation.value = destination
    movement.moving.value = false
    val arrivedId = arrivalConnectionId
    val sameExit = cues.currentConfirmation.value && cues.currentTarget.value == destination &&
        cues.currentConnectionId.value == arrivedId
    val confirmedArrival = sameExit && arrivedId != null &&
        cues.connectionCue.beginIfNew(arrivedId, true) && cues.currentClaim.value(arrivedId)
    if (sameExit) movement.arcReveal.floatValue = 1f
    val canConfirmArrival = completed && !movement.touchActive.value && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
    if (canConfirmArrival &&
        (!cues.currentConfirmation.value || sameExit)
    ) {
        hapticFeedback.performHapticFeedback(
            if (confirmedArrival) HapticFeedbackType.Confirm else HapticFeedbackType.VirtualKey
        )
    }
    if (cues.currentTarget.value == destination) {
        calloutCue = calloutCue.connectionChanged(cues.currentConfirmation.value, cues.currentConnectionId.value)
            .locationReady(cues.currentConfirmation.value, cues.currentDevice.value)
    }
}

private fun animateGlobeConnection(
    movement: GlobeMotionState,
    cues: GlobeCueBindings,
    scope: CoroutineScope,
    ticket: Int,
    from: GlobeOrientation,
    target: GlobeOrientation,
    connectionId: Long?,
    lifecycle: Lifecycle,
    hapticFeedback: HapticFeedback,
) {
    movement.motion.job = scope.launch {
        try {
            animate(0f, 1f, animationSpec = GlobeConnectionSpec) { fraction, _ ->
                if (movement.motion.generation == ticket) {
                    movement.orientation.value = from.toward(target, fraction)
                    movement.arcReveal.floatValue = fraction
                }
            }
            withFrameNanos { }
            val sameConnectionCue = movement.motion.generation == ticket && cues.currentConfirmation.value && cues.currentConnectionId.value == connectionId
            if (sameConnectionCue &&
                lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            ) {
                hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
            }
        } finally {
            if (movement.motion.generation == ticket) {
                movement.motion.finishConnection()
                movement.settledOrientation.value = movement.orientation.value
                movement.moving.value = false
            }
        }
    }
}

@Composable
private fun GlobeLocationCallout(
    callout: GlobeCallout,
    deviceLocation: VpnLocation?,
    exitLocation: VpnLocation?,
    route: GlobeRoute,
    routeGeometry: GlobeRouteGeometry,
    movement: GlobeMotionState,
    cues: GlobeCueBindings,
    canvasWidthState: MutableIntState,
) {
    val orientation = movement.orientation
    val persistentServer = callout == GlobeCallout.SERVER
    val calloutLocation = locationForCallout(callout, deviceLocation, exitLocation)
    val calloutPoint = pointForCallout(callout, route)
    val calloutVisible by remember(calloutPoint, persistentServer) {
        derivedStateOf {
            calloutPoint != null && (persistentServer || GlobeProjection(orientation.value).rotate(calloutPoint)[2] > .02f)
        }
    }
    if (calloutVisible && calloutLocation != null && calloutPoint != null) {
        PositionedGlobeCallout(
            calloutPoint,
            calloutLocation,
            persistentServer,
            routeGeometry,
            movement,
            cues,
            canvasWidthState
        )
    }
}

@Composable
private fun PositionedGlobeCallout(
    calloutPoint: FloatArray,
    calloutLocation: VpnLocation,
    persistentServer: Boolean,
    routeGeometry: GlobeRouteGeometry,
    movement: GlobeMotionState,
    cues: GlobeCueBindings,
    canvasWidthState: MutableIntState,
) {
    val canvasWidth by canvasWidthState
    val orientation = movement.orientation
    val arcReveal = movement.arcReveal
    val currentConfirmation = cues.currentConfirmation
    var calloutCue by cues.calloutCueState
    val point = remember(calloutPoint) { FloatArray(3) }
    val anchor = remember(calloutPoint) { FloatArray(2) }
    var calloutHeight by remember(calloutPoint) { mutableIntStateOf(0) }
    val calloutGap = with(LocalDensity.current) { 8.dp.toPx() }
    val calloutBelow by remember(routeGeometry, persistentServer, canvasWidth, calloutGap) {
        derivedStateOf {
            if (!persistentServer) {
                false
            } else {
                routeGeometry.update(orientation.value, arcReveal.floatValue)
                val scale = canvasWidth / 400f
                globeCalloutBelow(
                    routeGeometry.device?.times(scale),
                    routeGeometry.exit?.times(scale),
                    calloutHeight.toFloat(),
                    canvasWidth * 410f / 400f,
                    calloutGap
                )
            }
        }
    }
    VpnGlobeCallout(
        calloutLocation,
        Modifier.widthIn(max = 200.dp).onSizeChanged { calloutHeight = it.height }.graphicsLayer {
            GlobeProjection(orientation.value).rotate(calloutPoint, point)
            val scale = canvasWidth / 400f
            placeGlobeCallout(point, persistentServer, anchor)
            if (persistentServer && point[2] > 0f) {
                routeGeometry.update(orientation.value, arcReveal.floatValue)
                routeGeometry.exit?.let { projected ->
                    anchor[0] += (projected.x - (200f + 145f * point[0])) / 145f
                    anchor[1] -= (projected.y - (193f - 145f * point[1])) / 145f
                }
            }
            alpha = if (persistentServer || point[2] > .02f) 1f else 0f
            translationX = ((200f + 145f * anchor[0]) * scale - size.width / 2f)
                .coerceIn(0f, (canvasWidth - size.width).coerceAtLeast(0f))
            translationY = globeCalloutVerticalOffset(
                (193f - 145f * anchor[1]) * scale,
                size.height,
                canvasWidth * 410f / 400f,
                calloutGap,
                calloutBelow
            )
        }.then(
            if (persistentServer) {
                Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.vpn_close)) {
                    if (currentConfirmation.value) calloutCue = calloutCue.dismissServer()
                }
            } else {
                Modifier
            }
        ),
        below = calloutBelow,
    )
}

@Composable
private fun rememberGlobeAppearance(colors: VpnColors): GlobeAppearance =
    remember(
        colors.light,
        colors.monochrome,
        colors.globeLandTint,
        colors.globeDeviceTint,
        colors.globeServerTint
    ) {
        GlobeAppearance(
            colors.light,
            colors.monochrome,
            colors.globeLandTint,
            colors.globeDeviceTint,
            colors.globeServerTint
        )
    }

@Composable
private fun rememberGlobeRouteEffect(
    routeGeometry: GlobeRouteGeometry,
    confirmation: Boolean,
    geometryState: State<PreparedGlobe?>,
    movement: GlobeMotionState
): State<Boolean> {
    val geometry by geometryState
    val orientation = movement.orientation
    val arcReveal = movement.arcReveal
    return remember(routeGeometry, confirmation, geometry) {
        derivedStateOf {
            if (geometry == null) {
                false
            } else {
                routeGeometry.update(orientation.value, if (confirmation) arcReveal.floatValue else 0f)
                routeGeometry.device != null || confirmation && (routeGeometry.exit != null || !routeGeometry.arc.isEmpty)
            }
        }
    }
}

private fun globeAnimationAllowed(scope: CoroutineScope, resolver: android.content.ContentResolver, lifecycle: Lifecycle): Boolean =
    globeMotionAllowed(
        scope.coroutineContext[MotionDurationScale]?.scaleFactor ?: globeAnimatorDurationScale(
            legacyScale = { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) },
            animatorsEnabled = { ValueAnimator.areAnimatorsEnabled() },
        ),
        lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
    )

private class GlobePointerVelocity(first: PointerInputChange) {
    val tracker = VelocityTracker()
    var pointer = first.id
        private set
    fun track(change: PointerInputChange) {
        if (change.id != pointer) {
            tracker.resetTracking()
            pointer = change.id
        }
        tracker.addPointerInputChange(change)
    }
}

private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.trackGlobeDrag(
    start: PointerInputChange,
    gestureTicket: Int,
    movement: GlobeMotionState,
    velocity: GlobePointerVelocity,
    rotate: (Offset, Long) -> Unit,
): Boolean {
    val released = drag(start.id) { change ->
        if (movement.motion.generation == gestureTicket) {
            velocity.track(change)
            rotate(change.positionChange(), change.uptimeMillis)
        }
        change.consume()
    }
    if (released) {
        currentEvent.changes.firstOrNull { it.id == velocity.pointer && !it.pressed }?.let {
            velocity.track(
                it
            )
        }
    }
    return released
}

private fun canDisplayGlobeEntrance(pending: Boolean, visible: Boolean, interrupted: Boolean): Boolean = pending && visible && !interrupted

private fun Modifier.globeViewport(canvasWidthState: MutableIntState, visibleBoundsState: MutableState<Boolean>, scale: MutableFloatState, movement: GlobeMotionState, colors: VpnColors): Modifier =
    aspectRatio(400f / 410f).onGloballyPositioned {
        canvasWidthState.intValue = it.size.width
        val bounds = it.boundsInWindow()
        visibleBoundsState.value = bounds.width > 0f && bounds.height > 0f
    }.graphicsLayer {
        scaleX = scale.floatValue
        scaleY = scale.floatValue
        // Cache the settled globe while unrelated UI animations request frames.
        compositingStrategy = if (movement.moving.value) CompositingStrategy.Auto else CompositingStrategy.Offscreen
    }.drawBehind {
        // Occlude the sky in the transparent ocean mesh, including during the arrival animation.
        drawCircle(
            colors.background,
            size.width * GLOBE_RADIUS_FRACTION,
            Offset(size.width * .5f, size.width * GlobeCenterYFraction)
        )
    }

private fun GlobeMotionState.rotateGesture(amount: Offset, eventMillis: Long, width: Int, hapticFeedback: HapticFeedback) {
    if (width <= 0) return
    val previous = orientation.value
    val current = globeDragOrientation(previous, amount.x, amount.y, width)
    orientation.value = current
    if (dragHaptics.onDrag(previous, current, eventMillis)) {
        hapticFeedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
}

private fun allowGlobeHighlights(visible: Boolean, hasEffect: Boolean, powerSaving: Boolean, motionAllowed: () -> Boolean): Boolean =
    visible && hasEffect && !powerSaving && motionAllowed()

@Composable
private fun globeViewportVisible(homeVisible: Boolean, resumed: Boolean, bounds: State<Boolean>): Boolean =
    homeVisible && resumed && LocalWindowInfo.current.isWindowFocused && bounds.value
