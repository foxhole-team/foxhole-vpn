package com.foxhole.vpn.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

internal data class StarViewport(val globeWidth: Int = 0, val globeCenterY: Float = 0f)
internal data class StellarDirection(
    val x: Double,
    val y: Double,
    val z: Double,
    val magnitude: Float,
    val catalogueId: Int = 0
)

/** An Earth-facing chart camera expressed in the J2000 ecliptic frame. */
internal class StarCamera(longitude: Double = Math.toRadians(79.0), depression: Double = Math.toRadians(21.0)) {
    private val c = cos(longitude)
    private val s = sin(longitude)
    private val cp = cos(depression)
    private val sp = sin(depression)

    fun project(star: StellarDirection): Offset? {
        val axis = star.x * c + star.y * s
        val depth = axis * cp - star.z * sp
        if (depth <= .2) return null
        val right = star.x * s - star.y * c
        val up = star.z * cp + axis * sp
        return Offset((.53 * right / depth).toFloat(), (-.49 * up / depth).toFloat())
    }
}
private const val HOME_STAR_COUNT = 1984
private val homeStarCamera = StarCamera()
private data class SkyDot(
    val center: Offset,
    val radius: Float,
    val opacity: Float,
    val twinkleAt: Float,
    val densityRank: Float
)

internal fun skyEdgeOpacity(y: Float, height: Float, feather: Float): Float {
    if (height <= 0f || feather <= 0f) return 0f
    val edge = (minOf(y, height - y) / feather).coerceIn(0f, 1f)
    return edge * edge * (3f - 2f * edge)
}

internal fun skyDensityOpacity(rank: Float, edgeOpacity: Float): Float {
    val cutoff = .22f + .40f * edgeOpacity
    val fraction = ((cutoff - rank) / .13f).coerceIn(0f, 1f)
    return fraction * fraction * (3f - 2f * fraction)
}

internal fun skyTwinkle(seconds: Float, peak: Float): Float {
    if (peak < 0f) return 0f
    val distance = kotlin.math.abs(seconds % 30f - peak)
    val t = (1f - minOf(distance, 30f - distance) / 1.1f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun starCatalogue(context: android.content.Context): List<StellarDirection> {
    val obliquity = Math.toRadians(23.43928)
    val c = cos(obliquity)
    val s = sin(obliquity)
    return DataInputStream(context.assets.open("sky/bsc5p.bin").buffered()).use { input ->
        if (input.readInt() != 0x534b5931 || input.readUnsignedShort() != HOME_STAR_COUNT) {
            throw IOException(
                "Invalid star catalog"
            )
        }
        List(HOME_STAR_COUNT) {
            val hr = input.readUnsignedShort() // Harvard Revised identifier.
            val ra = input.readFloat().toDouble()
            val dec = input.readFloat().toDouble()
            val mag = input.readFloat()
            val y = cos(dec) * sin(ra)
            val z = sin(dec)
            StellarDirection(cos(dec) * cos(ra), y * c + z * s, -y * s + z * c, mag, hr)
        }.also { if (input.read() != -1) throw IOException("Unexpected star catalog data") }
    }
}

@Composable
internal fun rememberSkyPowerSaving(): Boolean {
    val app = LocalContext.current.applicationContext
    val manager = remember(app) { app.getSystemService(PowerManager::class.java) }
    var saving by remember(manager) { mutableStateOf(manager?.isPowerSaveMode == true) }
    DisposableEffect(app, manager) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) { saving = manager?.isPowerSaveMode == true }
        }
        ContextCompat.registerReceiver(
            app,
            receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        saving = manager?.isPowerSaveMode == true
        onDispose { app.unregisterReceiver(receiver) }
    }
    return saving
}

@Composable
internal fun VpnStarfield(
    viewport: State<StarViewport>,
    homeVisible: Boolean,
    camera: StarCamera = homeStarCamera,
    opacity: () -> Float = { 1f }
) {
    val palette = LocalVpnColors.current
    if (palette.light) return
    val app = LocalContext.current.applicationContext
    val starsBinding = produceState<List<StellarDirection>>(emptyList(), app) {
        value = withContext(Dispatchers.IO) { try { starCatalogue(app) } catch (_: IOException) { emptyList() } }
    }
    val stars by starsBinding
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val onScreenBinding = remember { mutableStateOf(false) }
    var onScreen by onScreenBinding
    val visible = homeVisible && onScreen && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && LocalWindowInfo.current.isWindowFocused
    val motionScale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor
        ?: Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    val saving = rememberSkyPowerSaving()
    val animate = visible && motionScale.isFinite() && motionScale > 0f && !saving
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (animate) {
            var last = withFrameNanos { it }
            while (isActive) {
                delay(125)
                withFrameNanos { now ->
                    seconds.floatValue = (seconds.floatValue + (now - last).coerceIn(0L, 400_000_000L) / 1e9f) % 120f
                    last = now
                }
            }
        }
    }
    val density = LocalDensity.current.density
    val ink = lerp(palette.background, palette.foreground, .95f)
    VpnStarfieldLayer(viewport, camera, opacity, starsBinding, onScreenBinding, animate, seconds, density, ink)
}

private fun DrawScope.drawSkyStars(
    opacity: () -> Float,
    animate: Boolean,
    seconds: MutableFloatState,
    ink: Color,
    origin: Offset,
    dots: List<SkyDot>,
    verticalFeather: Float,
    horizontalFeather: Float,
) {
    val alpha = opacity()
    if (alpha > 0f) {
        clipRect {
            val time = seconds.floatValue
            val angle = Math.toRadians(.85 * sin(time * PI / 60))
            val cosine = cos(angle).toFloat()
            val sine = sin(angle).toFloat()
            for (dot in dots) {
                val x = dot.center.x - origin.x
                val y = dot.center.y - origin.y
                val point = Offset(origin.x + x * cosine - y * sine, origin.y + x * sine + y * cosine)
                val fade = skyEdgeOpacity(point.y, size.height, verticalFeather) *
                    skyEdgeOpacity(point.x, size.width, horizontalFeather)
                val visibility = fade * skyDensityOpacity(dot.densityRank, fade)
                if (visibility <= 0f) continue
                val glow = if (animate) skyTwinkle(time, dot.twinkleAt) else 0f
                val brightness = (dot.opacity + .45f * glow).coerceAtMost(1f)
                if (glow > .05f) {
                    drawCircle(
                        ink,
                        dot.radius * (1.7f + 1.4f * glow),
                        point,
                        alpha = alpha * visibility * .16f * glow
                    )
                    drawCircle(
                        ink,
                        dot.radius * (1.3f + .7f * glow),
                        point,
                        alpha = alpha * visibility * .24f * glow
                    )
                }
                drawCircle(
                    ink,
                    dot.radius * (.64f + .36f * fade + .28f * glow),
                    point,
                    alpha = alpha * visibility * brightness
                )
            }
        }
    }
}

@Composable
private fun VpnStarfieldLayer(
    viewport: State<StarViewport>,
    camera: StarCamera,
    opacity: () -> Float,
    starsBinding: State<List<StellarDirection>>,
    onScreenBinding: MutableState<Boolean>,
    animate: Boolean,
    seconds: MutableFloatState,
    density: Float,
    ink: Color,
) {
    val stars by starsBinding
    var onScreen by onScreenBinding
    Spacer(
        Modifier.fillMaxSize().onGloballyPositioned {
            val r = it.boundsInWindow()
            onScreen = r.width > 0f && r.height > 0f
        }.graphicsLayer().drawWithCache {
            val frame = viewport.value
            val origin = Offset(size.width / 2, frame.globeCenterY)
            val dots = if (frame.globeWidth == 0) {
                emptyList()
            } else {
                stars.mapNotNull { star ->
                    val p = camera.project(star) ?: return@mapNotNull null
                    val center = origin + p * frame.globeWidth.toFloat()
                    val bleed = 5f * density
                    if (center.x !in -bleed..size.width + bleed || center.y !in -bleed..size.height + bleed) return@mapNotNull null
                    val strength = ((4.5f - star.magnitude) / 5.95f).coerceIn(0f, 1f)
                    val hash = (star.catalogueId * -1640531527).let { it xor (it ushr 16) }
                    val peak = if ((hash ushr 27) < 8) (hash and 0xffff) * (30f / 65536f) else -1f
                    val densityRank = ((hash ushr 8) and 0xffff) / 65536f
                    SkyDot(center, (.57f + .92f * strength) * density, .36f + .47f * strength, peak, densityRank)
                }
            }
            val verticalFeather = minOf(size.height * .29f, 88f * density)
            val horizontalFeather = minOf(size.width * .22f, 48f * density)
            onDrawBehind {
                drawSkyStars(opacity, animate, seconds, ink, origin, dots, verticalFeather, horizontalFeather)
            }
        }
    )
}
