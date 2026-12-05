package com.foxhole.vpn.router.scene

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val LocalRouterSceneExit = staticCompositionLocalOf<RouterSceneExit?> { null }

@androidx.compose.runtime.Composable
internal fun routerSceneBack(action: () -> Unit): () -> Unit {
    val owner = LocalRouterSceneExit.current
    val latest = androidx.compose.runtime.rememberUpdatedState(action)
    return androidx.compose.runtime.remember(owner) {
        {
            if (owner == null) latest.value() else owner.beforeBack { latest.value() }
        }
    }
}

internal class RouterSceneExit(private val scope: CoroutineScope) {
    private data class Binding(val screen: String?, val reduced: Boolean, val callback: suspend () -> Unit)
    private val animations = androidx.compose.runtime.mutableStateListOf<Binding>()
    private var pending: Job? = null
    private val motions = mutableMapOf<String, RouterMotion>()
    private val readings = mutableMapOf<String, RouterSceneReadings>()

    fun management(key: String, initial: RouterPose): RouterMotion = motions.getOrPut(key) { RouterMotion(initial) }

    fun readings(key: String): RouterSceneReadings = readings.getOrPut(key) { RouterSceneReadings() }

    private fun forget() {
        motions.clear()
        readings.clear()
    }

    val active: Boolean get() = animations.isNotEmpty()

    fun bind(screen: String? = null, reduced: Boolean = false, effect: suspend () -> Unit): () -> Unit {
        val binding = Binding(screen, reduced, effect)
        animations.add(binding)
        return { animations.remove(binding) }
    }

    suspend fun withSheetHide(hide: suspend () -> Unit) = kotlinx.coroutines.coroutineScope {
        if (pending?.isActive == true) return@coroutineScope
        pending = coroutineContext[Job]
        animations.lastOrNull()?.callback?.invoke()
        hide()
        forget()
    }

    fun beforeBack(action: () -> Unit) = leave(back = true, action = action)
    fun before(action: () -> Unit) = leave(back = false, action = action)

    private fun leave(back: Boolean, action: () -> Unit) {
        if (pending?.isActive == true) return
        val bound = animations.lastOrNull()
        if (bound == null) {
            if (!back) forget()
            action()
            return
        }
        pending = scope.launch {
            bound.callback()
            if (back && bound.screen == DISCOVERY_SCENE_KEY) motions.remove(DISCOVERY_SCENE_KEY) else forget()
            action()
        }
    }
}

internal const val DISCOVERY_SCENE_KEY = "discovery-add"
