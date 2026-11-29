package com.foxhole.vpn.widget

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetAppearanceAndroidTest {
    @Test fun savesAndRestoresEachWidgetsOwnAppearance() {
        val store = WidgetAppearanceStore(InstrumentationRegistry.getInstrumentation().context)
        val first = WidgetAppearance(20, WidgetMonochrome.ON)
        val second = WidgetAppearance(75, WidgetMonochrome.OFF)
        val legacy = WidgetAppearance(39, WidgetMonochrome.AUTO)
        val ids = intArrayOf(11, 12, 13)
        try {
            assertEquals(legacy, store.read(11, 39))
            store.save(11, first)
            assertEquals(legacy, store.read(12, 39))
            store.save(12, second)
            store.restore(intArrayOf(11, 12), intArrayOf(12, 13))
            assertEquals(legacy, store.read(11, 39))
            assertEquals(first, store.read(12, 39))
            store.remove(intArrayOf(12))
            assertEquals(legacy, store.read(12, 39))
            assertEquals(second, store.read(13, 39))
        } finally {
            store.remove(ids)
        }
    }
}
