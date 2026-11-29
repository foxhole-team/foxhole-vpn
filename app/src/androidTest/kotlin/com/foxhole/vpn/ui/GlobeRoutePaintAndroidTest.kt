package com.foxhole.vpn.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.foxhole.vpn.VpnTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GlobeRoutePaintAndroidTest {
    private fun paint(route: GlobeRouteGeometry, theme: VpnTheme, phase: Float?, connected: Boolean = true): Bitmap {
        val light = theme == VpnTheme.LIGHT
        val bitmap = Bitmap.createBitmap(400, 410, Bitmap.Config.ARGB_8888)
        val sphere = PlanetGeometry().sphere
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap.asImageBitmap()), Size(400f, 410f)) {
            drawRect(if (light) Color(0xFF262626) else Color(0xFFA1A1A1))
            drawGlobeRoute(route, sphere, GlobeAppearance(light, theme == VpnTheme.NIGHT,
                deviceTint = vpnGlobeDeviceTint(theme), serverTint = vpnGlobeServerTint(theme)), connected, 1f, phase)
        }
        return bitmap
    }

    @Test fun dashesRemainVisibleHaveClearGapsAndTravelTowardTheExitInEveryTheme() {
        val route = GlobeRouteGeometry(GlobeRoute(GlobeCoordinates.from(0.0, -35.0), GlobeCoordinates.from(0.0, 35.0)))
        route.update(GlobeOrientation(0f, 0f))
        for (theme in VpnTheme.entries) {
            val first = paint(route, theme, null)
            val next = paint(route, theme, .5f)
            val background = first.getPixel(25, 25)
            val row = (150..250).map { first.getPixel(it, 193) }
            assertTrue(theme.name, row.count { it == background } >= 10)
            fun brightness(pixel: Int) = ((pixel shr 16 and 255) + (pixel shr 8 and 255) + (pixel and 255)) / 3
            assertTrue(theme.name, row.count { kotlin.math.abs(brightness(it) - brightness(background)) >= 40 } >= 30)
            assertTrue(theme.name, (150..250).count { first.getPixel(it, 193) != next.getPixel(it, 193) } >= 35)
            // Positive X points from the device to the exit in this orientation.
            val early = paint(route, theme, 0f)
            val quarter = paint(route, theme, .25f)
            val expected = (170..230).count { (early.getPixel(it, 193) == background) == (quarter.getPixel(it + 2, 193) == background) }
            val opposite = (170..230).count { (early.getPixel(it, 193) == background) == (quarter.getPixel(it - 2, 193) == background) }
            assertTrue(theme.name, expected > opposite)
            listOf(first, next, early, quarter).forEach { it.recycle() }
        }
    }

    @Test fun deviceRingPausesWhileServerBreathesAndStaticModePaintsOnlyFlatPoints() {
        val route = GlobeRouteGeometry(GlobeRoute(GlobeCoordinates.from(-12.0, -30.0), GlobeCoordinates.from(16.0, 31.0)))
        route.update(GlobeOrientation(0f, 0f), revealFraction = 0f)
        val static = paint(route, VpnTheme.DARK, null)
        val active = paint(route, VpnTheme.DARK, .3f)
        val quiet = paint(route, VpnTheme.DARK, .85f)
        val peak = paint(route, VpnTheme.DARK, .5f)
        fun difference(a: Bitmap, b: Bitmap, marker: GlobeSurfaceMarker) =
            (-18..18).sumOf { dx -> (-18..18).count { dy ->
                val x = marker.center.x.toInt() + dx
                val y = marker.center.y.toInt() + dy
                a.getPixel(x, y) != b.getPixel(x, y)
            } }
        val device = requireNotNull(route.deviceMarker)
        val exit = requireNotNull(route.exitMarker)
        assertEquals(0, difference(static, quiet, device))
        assertTrue(difference(static, active, device) > 15)
        assertTrue(difference(static, peak, exit) > difference(static, quiet, exit))
        for (marker in listOf(device, exit)) {
            val x = marker.center.x.toInt()
            val y = marker.center.y.toInt()
            assertEquals(static.getPixel(x, y), static.getPixel(x + 1, y))
            assertEquals(static.getPixel(10, 10), static.getPixel(x + 6, y))
        }
        listOf(static, active, quiet, peak).forEach { it.recycle() }
    }
}
