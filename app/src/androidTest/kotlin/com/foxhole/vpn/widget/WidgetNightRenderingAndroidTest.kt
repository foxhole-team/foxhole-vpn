package com.foxhole.vpn.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import android.widget.ViewFlipper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.foxhole.vpn.DeviceLocationStatus
import com.foxhole.vpn.R
import com.foxhole.vpn.VpnDeviceLocation
import com.foxhole.vpn.VpnLanguage
import com.foxhole.vpn.VpnLocation
import com.foxhole.vpn.VpnPhase
import com.foxhole.vpn.VpnProfileSummary
import com.foxhole.vpn.VpnSettings
import com.foxhole.vpn.VpnTheme
import com.foxhole.vpn.VpnUiState
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetNightRenderingAndroidTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val location = VpnLocation("DE", "Berlin", "Germany", "192.0.2.1")
    private val idle = VpnUiState(isReady = true, selectedProfileId = "fixture",
        profiles = listOf(VpnProfileSummary("fixture", "QA", "hysteria2", false)),
        deviceLocation = VpnDeviceLocation(location, DeviceLocationStatus.CURRENT, 1L))
    private val connected = idle.copy(phase = VpnPhase.CONNECTED, hasOwnedTunnel = true, location = location)

    @Test fun manualMonochromeAlsoConvertsCountryFlags() = instrumentation.runOnMainSync {
        val id = -88164
        val store = WidgetAppearanceStore(context)
        val settings = VpnSettings(theme = VpnTheme.DARK, language = VpnLanguage.EN)
        try {
            store.save(id, WidgetAppearance(50, WidgetMonochrome.ON))
            val root = statusWidgetViews(context, idle, settings, id, compact = true).apply(context, FrameLayout(context))
            val flag = root.findViewById<ImageView>(R.id.widget_status_flag)
            val ink = pixels(flag.drawable).filter { Color.alpha(it) >= 160 }
            assertTrue("Monochrome retains visible flag details", ink.map { Color.red(it) }.distinct().size > 1)
            assertTrue("Manual monochrome removes flag color", ink.all(::gray))
            store.save(id, WidgetAppearance(50, WidgetMonochrome.OFF))
            statusWidgetViews(context, idle, settings, id, compact = true).reapply(context, root)
            assertTrue(pixels(flag.drawable).any { Color.alpha(it) >= 160 && !gray(it) })
        } finally {
            store.remove(intArrayOf(id))
        }
    }

    @Test fun normalCompactAndArabicLayoutsRestoreTheirColorsWhenNightEnds() = instrumentation.runOnMainSync {
        for (compact in listOf(false, true)) for (language in listOf(VpnLanguage.EN, VpnLanguage.AR)) {
            val night = VpnSettings(theme = VpnTheme.NIGHT, language = language)
            val view = statusWidgetViews(context, idle, night, 88_162, compact).apply(context, FrameLayout(context))
            view.measure(View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            assertEquals(if (language == VpnLanguage.AR) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR,
                view.findViewById<View>(R.id.widget_status_root).layoutDirection)
            val normal = statusWidgetViews(context, idle, night.copy(theme = VpnTheme.DARK), 88_163, compact)
                .apply(context, FrameLayout(context))
            val flag = pixels(normal.findViewById<ImageView>(R.id.widget_status_flag).drawable)
            assertTrue(flag.any { Color.alpha(it) >= 160 && !gray(it) })
            for (state in listOf(idle, connected)) {
                statusWidgetViews(context, state, night, 88_162, compact).reapply(context, view)
                assertArrayEquals("The automatic Night palette retains the country flag", flag,
                    pixels(view.findViewById<ImageView>(R.id.widget_status_flag).drawable))
                for (id in listOf(R.id.widget_status_label, R.id.widget_status_detail))
                    assertTrue(gray(view.findViewById<TextView>(id).currentTextColor))
                for (id in listOf(R.id.widget_status_logo, R.id.widget_status_power_icon,
                    R.id.widget_status_power_ring, R.id.widget_status_scenario_icon)) {
                    val ink = pixels(view.findViewById<ImageView>(id).drawable).filter { Color.alpha(it) >= 160 }
                    assertTrue("visible graphic $id", ink.isNotEmpty())
                    assertTrue("gray graphic $id", ink.all(::gray))
                }
                val caption = view.findViewById<TextView>(R.id.widget_status_label).text.toString()
                val enabled = view.findViewById<View>(R.id.widget_status_power_touch).isEnabled
                statusWidgetViews(context, state, night.copy(theme = VpnTheme.DARK), 88_162, compact).reapply(context, view)
                assertArrayEquals("Dark restores the original flag", flag, pixels(view.findViewById<ImageView>(R.id.widget_status_flag).drawable))
                for (id in listOf(R.id.widget_status_logo, R.id.widget_status_flag, R.id.widget_status_power_icon))
                    assertTrue(pixels(view.findViewById<ImageView>(id).drawable).any { Color.alpha(it) >= 160 && !gray(it) })
                assertFalse(gray(view.findViewById<TextView>(R.id.widget_status_label).currentTextColor))
                assertEquals(caption, view.findViewById<TextView>(R.id.widget_status_label).text.toString())
                assertEquals(enabled, view.findViewById<View>(R.id.widget_status_power_touch).isEnabled)
            }
        }
    }

    @Test fun staticAndAnimatedFoxKeepEachFramesShapeAndContrast() = instrumentation.runOnMainSync {
        for ((state, animations) in listOf(idle to true, connected to false, connected to true)) {
            fun hosted(theme: VpnTheme) = foxWidgetViews(context, state, VpnSettings(theme = theme), 88_163, animations)
                .apply(context, FrameLayout(context))
            val night = hosted(VpnTheme.NIGHT)
            val dark = hosted(VpnTheme.DARK)
            val nightFrames = frames(night)
            val darkFrames = frames(dark)
            assertEquals(if (state.isConnected && animations) 6 else 1, nightFrames.size)
            assertEquals(nightFrames.size, darkFrames.size)
            nightFrames.zip(darkFrames).forEach { (mono, color) ->
                val original = pixels(color)
                val changed = pixels(mono)
                assertTrue(original.any { Color.alpha(it) >= 160 && !gray(it) })
                assertTrue(changed.all(::gray))
                assertTrue(changed.filter { Color.alpha(it) >= 160 }.map(Color::red).distinct().size > 8)
                assertArrayEquals(original.map(Color::alpha).toIntArray(), changed.map(Color::alpha).toIntArray())
            }
            assertEquals(dark.contentDescription.toString(), night.contentDescription.toString())
            assertEquals(dark.isEnabled, night.isEnabled)
        }
    }

    private fun frames(view: View): List<Drawable> {
        val flipper = view.findViewById<ViewFlipper>(R.id.widget_fox_animation)
        if (flipper == null) return listOf(view.findViewById<ImageView>(R.id.widget_fox_image).drawable)
        return (0 until flipper.childCount).map { (flipper.getChildAt(it) as ImageView).drawable }
    }

    private fun pixels(drawable: Drawable): IntArray {
        val side = 64
        val bmp = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val saved = Rect(drawable.bounds)
        return try {
            drawable.setBounds(0, 0, side, side)
            drawable.draw(Canvas(bmp))
            IntArray(side * side).also { bmp.getPixels(it, 0, side, 0, 0, side, side) }
        } finally { drawable.bounds = saved; bmp.recycle() }
    }

    private fun gray(color: Int) = Color.red(color) == Color.green(color) && Color.green(color) == Color.blue(color)
}
