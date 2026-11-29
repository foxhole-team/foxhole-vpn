package com.foxhole.vpn.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

internal class GlobeRouteGeometry(private val route: GlobeRoute) {
    val arc = Path()
    var device: Offset? = null
        private set
    var exit: Offset? = null
        private set
    var deviceMarker: GlobeSurfaceMarker? = null
        private set
    var exitMarker: GlobeSurfaceMarker? = null
        private set

    // Distances along the elevated great circle stay fixed while the observer turns the Earth.
    private val raised = route.arc.copyOf()
    private val distances = FloatArray(raised.size / 3)
    private val segments = GlobeDashSegments()
    init {
        val last = distances.lastIndex
        if (last > 0) {
            val chord =
                length3(
                    raised[last * 3] - raised[0],
                    raised[last * 3 + 1] - raised[1],
                    raised[last * 3 + 2] - raised[2]
                )
            for (i in 0..last) {
                val radius = 1f + .043f * chord.coerceAtMost(1f) * sin(PI * i / last).toFloat()
                for (axis in 0..2) raised[i * 3 + axis] *= radius
                if (i > 0) {
                    val k = i * 3
                    distances[i] = distances[i - 1] + 145f * length3(
                        raised[k] - raised[k - 3],
                        raised[k + 1] - raised[k - 2], raised[k + 2] - raised[k - 1]
                    )
                }
            }
        }
    }
    val frontDashes get() = segments.front
    val rearDashes get() = segments.rear
    fun updateDashes(phase: Float, scale: Float) = segments.dashes(phase, scale)
    private val rotatedArc = FloatArray(raised.size)
    private val point = FloatArray(3)
    private var orientation: GlobeOrientation? = null
    private var reveal = Float.NaN

    fun update(current: GlobeOrientation, revealFraction: Float = 1f) {
        val fraction = revealFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        if (orientation == current && reveal == fraction) return
        orientation = current
        reveal = fraction
        val projection = GlobeProjection(current)
        deviceMarker = projectPoint(route.device, projection)
        exitMarker = projectPoint(route.exit, projection)
        val home = deviceMarker
        val server = exitMarker
        // GeoIP can place both endpoints in one city; separation is presentation-only.
        val overlapping = if (home != null && server != null && (home.center - server.center).getDistance() < 12f) {
            exitMarker = separateExitMarker(home, server)
            true
        } else {
            false
        }
        device = deviceMarker?.center
        exit = exitMarker?.center
        projection.rotate(raised, rotatedArc)
        segments.reset()
        arc.reset()
        val homePoint = device
        val exitPoint = exit
        if (overlapping && homePoint != null && exitPoint != null) {
            drawShortArc(homePoint, exitPoint, fraction)
            return
        }
        projectVisibleSpans(fraction)
    }

    private fun projectVisibleSpans(fraction: Float) {
        val end = distances.lastIndex * fraction
        for (i in 0 until distances.lastIndex) {
            val until = (end - i).coerceIn(0f, 1f)
            if (until <= 0f) break
            val k = i * 3
            val z = rotatedArc[k + 2]
            val dz = rotatedArc[k + 5] - z
            val equator = if (dz != 0f) -z / dz else -1f
            if (equator > 0f && equator < until) {
                projectSpan(i, 0f, equator)
                projectSpan(i, equator, until)
            } else {
                projectSpan(i, 0f, until)
            }
        }
    }

    private fun separateExitMarker(home: GlobeSurfaceMarker, server: GlobeSurfaceMarker): GlobeSurfaceMarker? {
        val radial = home.center - Offset(200f, 193f)
        val length = radial.getDistance()
        val tangent = if (length > 1f) Offset(-radial.y / length, radial.x / length) else Offset(1f, 0f)
        val shifted = server.center + tangent * 12f
        val vector = shifted - Offset(200f, 193f)
        val radius = vector.getDistance()
        val offset = if (radius > 138f) vector * (138f / radius) else vector
        val x = offset.x / 145f
        val y = -offset.y / 145f
        return globeSurfaceMarker(floatArrayOf(x, y, sqrt((1f - x * x - y * y).coerceAtLeast(0f))))
    }

    private fun drawShortArc(homePoint: Offset, exitPoint: Offset, fraction: Float) {
        if (fraction == 0f) return
        val delta = exitPoint - homePoint
        val length = hypot(delta.x, delta.y).coerceAtLeast(.001f)
        val candidate = (homePoint + exitPoint) * .5f + Offset(-delta.y / length, delta.x / length) * 8f
        val controlOffset = candidate - Offset(200f, 193f)
        val controlRadius = controlOffset.getDistance()
        val control = if (controlRadius > 138f) Offset(200f, 193f) + controlOffset * (138f / controlRadius) else candidate
        var previous: Offset = homePoint
        var distance = 0f
        for (step in 1..16) {
            val start = (step - 1) / 16f
            if (start >= fraction) break
            val t = minOf(fraction, step / 16f)
            val p = homePoint * ((1f - t) * (1f - t)) + control * (2f * (1f - t) * t) + exitPoint * (t * t)
            val next = distance + (p - previous).getDistance()
            add(previous.x, previous.y, p.x, p.y, distance, next, rear = false)
            previous = p
            distance = next
        }
    }

    // Orthographic line of sight: the near half-space is visible. On the far side
    // only the part of a raised segment outside the projected unit disk can show.
    private fun projectSpan(i: Int, from: Float, to: Float) {
        val k = i * 3
        val x = rotatedArc[k]
        val y = rotatedArc[k + 1]
        val dx = rotatedArc[k + 3] - x
        val dy = rotatedArc[k + 4] - y
        val rear = rotatedArc[k + 2] + (rotatedArc[k + 5] - rotatedArc[k + 2]) * ((from + to) * .5f) < 0f
        fun append(a: Float, b: Float) {
            if (b <= a) return
            val d = distances[i + 1] - distances[i]
            add(
                screenX(x + dx * a),
                screenY(y + dy * a),
                screenX(x + dx * b),
                screenY(y + dy * b),
                distances[i] + d * a,
                distances[i] + d * b,
                rear
            )
        }
        if (!rear) {
            append(from, to)
            return
        }
        val aa = dx * dx + dy * dy
        if (aa < 1e-12f) {
            if (x * x + y * y >= 1f) append(from, to)
            return
        }
        val bb = x * dx + y * dy
        val discriminant = bb * bb - aa * (x * x + y * y - 1f)
        if (discriminant <= 0f) {
            append(from, to)
            return
        }
        val root = sqrt(discriminant)
        append(from, minOf(to, (-bb - root) / aa))
        append(maxOf(from, (-bb + root) / aa), to)
    }

    private fun add(x: Float, y: Float, u: Float, v: Float, d0: Float, d1: Float, rear: Boolean) {
        arc.moveTo(x, y)
        arc.lineTo(u, v)
        segments.add(x, y, u, v, d0, d1, rear)
    }

    private fun projectPoint(source: FloatArray?, projection: GlobeProjection): GlobeSurfaceMarker? {
        if (source == null) return null
        projection.rotate(source, point)
        return globeSurfaceMarker(point)
    }

    private fun screenX(value: Float) = 200f + 145f * value
    private fun screenY(value: Float) = 193f - 145f * value
}

internal data class GlobeSurfaceMarker(val center: Offset, val radialScale: Float, val rotationDegrees: Float, val opacity: Float)

internal fun globeSurfaceMarker(point: FloatArray): GlobeSurfaceMarker? {
    if (point.size != 3 || point.any { !it.isFinite() } || point[2] <= 0f) return null
    val depth = point[2].coerceIn(0f, 1f)
    val visibility = (depth / .18f).coerceIn(0f, 1f)
    return GlobeSurfaceMarker(
        Offset(200f + 145f * point[0], 193f - 145f * point[1]),
        depth,
        Math.toDegrees(atan2(-point[1].toDouble(), point[0].toDouble())).toFloat(),
        visibility * visibility * (3f - 2f * visibility),
    )
}

private fun length3(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)

// A hidden span consumes its own dash distance. Rotation or clipping never restarts the pattern.
private class GlobeDashSegments {
    val front = Path()
    val rear = Path()
    private val values = FloatArray(6 * 256)
    private val behind = BooleanArray(256)
    private var count = 0
    private var lastPhase = Float.NaN
    private var lastScale = Float.NaN

    fun reset() {
        count = 0
        lastPhase = Float.NaN
    }
    fun add(x: Float, y: Float, u: Float, v: Float, start: Float, end: Float, back: Boolean) {
        val k = count * 6
        values[k] = x
        values[k + 1] = y
        values[k + 2] = u
        values[k + 3] = v
        values[k + 4] = start
        values[k + 5] = end
        behind[count++] = back
    }

    fun dashes(phase: Float, scale: Float) {
        if (phase == lastPhase && scale == lastScale) return
        lastPhase = phase
        lastScale = scale
        front.reset()
        rear.reset()
        val period = 9f * scale
        val on = 4.8f * scale
        for (i in 0 until count) {
            drawDashedSegment(i, phase, period, on)
        }
    }

    private fun drawDashedSegment(i: Int, phase: Float, period: Float, on: Float) {
        val k = i * 6
        val start = values[k + 4]
        val end = values[k + 5]
        val len = end - start
        if (len <= .00001f) return
        val path = if (behind[i]) rear else front
        var pos = start
        var offset = ((start - phase * period) % period + period) % period
        while (pos < end) {
            val ink = offset < on
            val next = minOf(end, pos + (if (ink) on - offset else period - offset))
            if (ink && next > pos) {
                val a = (pos - start) / len
                val b = (next - start) / len
                val dx = values[k + 2] - values[k]
                val dy = values[k + 3] - values[k + 1]
                path.moveTo(values[k] + a * dx, values[k + 1] + a * dy)
                path.lineTo(values[k] + b * dx, values[k + 1] + b * dy)
            }
            if (next <= pos && offset == 0f) break
            pos = next
            offset = if (ink) on else 0f
        }
    }
}
