package com.foxhole.vpn.ui

import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint

internal class GlobeAppearance(
    val light: Boolean = false,
    val monochrome: Boolean = false,
    landTint: Color? = null,
    deviceTint: Color? = null,
    serverTint: Color? = null
) {
    val devicePoint = deviceTint ?: if (light) Color(0xFF7A7A7A) else Color(0xFFB5B5B5)
    val serverPoint = serverTint ?: if (light) Color(0xFF262626) else Color.White
    val cap = Path()
    val serverGlow = Brush.radialGradient(
        0f to serverPoint,
        .23f to serverPoint.copy(alpha = .68f),
        .6f to serverPoint.copy(alpha = .20f),
        1f to serverPoint.copy(alpha = 0f),
        center = Offset.Zero,
        radius = 1f,
    )
    private val foreground = when { monochrome -> Color(
        0xFF6A6A6A
    )
        landTint != null -> landTint
        light -> Color(0xFF262626)
        else -> Color(0xFFBDBDBD) }
    val land = foreground.copy(alpha = .84f)
    val landPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply { color = land.toArgb() }
    val rim = foreground.copy(alpha = .2f)
    val routeCore = androidx.compose.ui.graphics.lerp(serverPoint, devicePoint, .4f).copy(alpha = .94f)
    val routeEdge = if (light && serverTint == null) Color.White else Color.Black
    val edgeGlow = Brush.radialGradient(
        0f to foreground.copy(alpha = 0f),
        .81f to foreground.copy(alpha = 0f),
        .86f to foreground.copy(alpha = .015f),
        .91f to foreground.copy(alpha = .045f),
        .95f to foreground.copy(alpha = .025f),
        1f to foreground.copy(alpha = 0f),
        center = PlanetCenter,
        radius = 160f,
    )
    private val shade = if (light) .14f else .24f
    val edgeShade = Brush.radialGradient(
        0f to Color.Black.copy(alpha = 0f),
        .66f to Color.Black.copy(alpha = 0f),
        .76f to Color.Black.copy(alpha = .01f),
        .84f to Color.Black.copy(alpha = shade * .25f),
        .90f to Color.Black.copy(alpha = shade * .75f),
        .925f to Color.Black.copy(alpha = shade),
        .955f to Color.Black.copy(alpha = shade * .4f),
        1f to Color.Black.copy(alpha = 0f),
        center = PlanetCenter,
        radius = 160f,
    )
}

internal fun DrawScope.drawGlobeRoute(
    route: GlobeRouteGeometry,
    sphere: Path,
    appearance: GlobeAppearance,
    confirmed: Boolean,
    markerScale: Float,
    phase: Float? = null,
) {
    if (confirmed && !route.arc.isEmpty) {
        route.updateDashes(phase ?: 0f, markerScale)
        fun stroke(path: Path) {
            drawPath(
                path,
                appearance.routeEdge.copy(alpha = .58f),
                style = Stroke(2.6f * markerScale, cap = StrokeCap.Round)
            )
            drawPath(path, appearance.routeCore, style = Stroke(1.65f * markerScale, cap = StrokeCap.Round))
        }
        stroke(route.frontDashes)
        clipPath(sphere, ClipOp.Difference) { stroke(route.rearDashes) }
    }
    clipPath(sphere) {
        route.deviceMarker?.let { drawGlobeMarker(it, appearance, server = false, markerScale, phase) }
        if (confirmed) route.exitMarker?.let { drawGlobeMarker(it, appearance, server = true, markerScale, phase) }
    }
}

// Project a small circle on the sphere. Where it crosses the limb, join the
// visible arc to the exact silhouette; drawing an entire ellipse would paint its far side.
private fun Path.surfaceCap(depth: Float, radial: Float, radius: Float) {
    val angle = radius / PLANET_RADIUS
    val sn = sin(angle)
    val cs = cos(angle)
    val x = PLANET_RADIUS * radial * cs
    val ry = PLANET_RADIUS * sn
    val rx = ry * depth
    val oval = Rect(x - rx, -ry, x + rx, ry)
    if (depth >= sn) {
        addOval(oval)
        return
    }
    val cut = acos((depth * cs / (radial * sn)).coerceIn(-1f, 1f))
    val cutDegrees = cut * (180f / PI.toFloat())
    val y = ry * sin(cut)
    val limb = asin((y / PLANET_RADIUS).coerceIn(0f, 1f)) * (180f / PI.toFloat())
    arcTo(oval, cutDegrees, 360f - 2f * cutDegrees, true)
    arcTo(GlobeLimb, -limb, 2f * limb, false)
    close()
}

private val GlobeLimb = Rect(-145f, -145f, 145f, 145f)
private fun DrawScope.drawGlobeMarker(
    marker: GlobeSurfaceMarker,
    appearance: GlobeAppearance,
    server: Boolean,
    markerScale: Float,
    phase: Float?
) {
    val color = if (server) appearance.serverPoint else appearance.devicePoint
    val depth = marker.radialScale
    val radial = (marker.center - PlanetCenter).getDistance() / PLANET_RADIUS
    val radius = 3.6f * markerScale
    val path = appearance.cap
    withTransform({
        translate(PlanetCenter.x, PlanetCenter.y)
        rotate(marker.rotationDegrees, Offset.Zero)
    }) {
        fun cap(r: Float, opacity: Float, hole: Float = 0f) {
            path.reset()
            path.fillType = PathFillType.EvenOdd
            path.surfaceCap(depth, radial, r)
            if (hole > 0f) path.surfaceCap(depth, radial, hole)
            drawPath(path, color, alpha = opacity * marker.opacity)
        }

        if (phase != null && server) {
            val breath = .5f - .5f * cos(phase * 2f * PI.toFloat())
            val glow = radius + markerScale * (3.5f + 10f * breath)
            val alpha = .49f + .28f * breath
            val angle = glow / PLANET_RADIUS
            val ry = PLANET_RADIUS * sin(angle)
            if (depth >= sin(angle)) {
                withTransform({
                    translate(PLANET_RADIUS * radial * cos(angle), 0f)
                    scale(ry * depth, ry, Offset.Zero)
                }) { drawCircle(appearance.serverGlow, 1f, Offset.Zero, alpha = alpha * marker.opacity) }
            } else {
                // Near the horizon, clip each translucent contour in 3D.
                var accumulated = 0f
                for (band in 10 downTo 1) {
                    val outer = band / 10f
                    val inner = 1f - (band - .5f) / 10f
                    val target = alpha * inner * inner
                    cap(glow * outer, (target - accumulated) / (1f - accumulated))
                    accumulated = target
                }
            }
        } else if (phase != null && phase < .7f) {
            val t = 1f - phase / .7f
            val spread = 1f - t * t
            val ring = radius + 10.5f * markerScale * spread
            cap(ring + .6f * markerScale, .60f * t * t, (ring - .6f * markerScale).coerceAtLeast(0f))
        }
        cap(radius, 1f)
    }
}

internal fun DrawScope.drawPlanetGeography(geometry: PlanetGeometry, appearance: GlobeAppearance) {
    clipPath(geometry.sphere) {
        if (Build.VERSION.SDK_INT >= 29) {
            if (geometry.landFloatCount > 0) {
                drawIntoCanvas {
                    it.nativeCanvas.drawVertices(
                        AndroidCanvas.VertexMode.TRIANGLES, geometry.landFloatCount, geometry.landVertices, 0,
                        null, 0, null, 0, null, 0, 0, appearance.landPaint
                    )
                }
            }
        } else {
            drawPath(geometry.land, appearance.land)
        }
    }
    drawCircle(appearance.rim, PLANET_RADIUS, PlanetCenter, style = Stroke(.65f))
}

private const val PLANET_RADIUS = 145f
private val PlanetCenter = Offset(200f, 193f)
internal const val GLOBE_RADIUS_FRACTION = PLANET_RADIUS / 400f
internal val GlobeCenterYFraction = PlanetCenter.y / 400f
internal val GlobeTopRimFraction = (PlanetCenter.y - PLANET_RADIUS) / 400f

internal fun DrawScope.drawPlanetEdge(appearance: GlobeAppearance) {
    drawCircle(appearance.edgeShade, 160f, PlanetCenter)
    drawCircle(appearance.edgeGlow, 160f, PlanetCenter)
}
