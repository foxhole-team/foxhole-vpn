package com.foxhole.vpn.ui

import com.foxhole.vpn.storage.expiryOwnerKey
import com.foxhole.vpn.storage.reserveStartupExpiry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnHomeStartupTest {
    @Test fun starPulseFadesSmoothlyAcrossTheClockBoundary() {
        assertTrue(skyTwinkle(0f, 0f) == 1f)
        assertTrue(skyTwinkle(.5f, 0f) in 0.4f..0.8f)
        assertTrue(kotlin.math.abs(skyTwinkle(29.5f, 0f) - skyTwinkle(.5f, 0f)) < .0001f)
        assertTrue(skyTwinkle(5f, 0f) == 0f)
        assertTrue(skyTwinkle(30f, -1f) == 0f)
    }

    @Test fun starDensityFallsSmoothlyAtBothSkyEdges() {
        val width = 300f
        val feather = 50f
        val ranks = (0..99).map { it / 100f }
        val center = skyEdgeOpacity(width / 2, width, feather)
        val nearEdge = skyEdgeOpacity(10f, width, feather)
        assertTrue(ranks.count { skyDensityOpacity(it, center) > 0f } in 55..70)
        assertTrue(ranks.count { skyDensityOpacity(it, nearEdge) > 0f } in 15..30)
        assertTrue(nearEdge == skyEdgeOpacity(width - 10f, width, feather))
        val samples = (0..50).map { distance ->
            val edge = skyEdgeOpacity(distance.toFloat(), width, feather)
            edge * skyDensityOpacity(.25f, edge)
        }
        assertTrue(samples.first() == 0f)
        assertTrue(samples.zipWithNext().all { (a, b) -> a <= b && b - a < .07f })
    }

    @Test fun homeControlsFadeWithTheExistingColdFlightAndStayVisibleAfterArrival() {
        val samples = listOf(.08f, .2f, .4f, .7f, .85f, 1f).map(::homeArrivalAlpha)
        assertTrue(samples.first() in .3f..0.5f)
        assertTrue(samples.zipWithNext().all { (a, b) -> a <= b })
        org.junit.Assert.assertEquals(1f, samples.last(), .0001f)
    }

    @Test fun expiryHintReservesGeometryOnlyForItsOwnerUntilTheVaultIsReady() {
        val key = expiryOwnerKey("selected")
        assertTrue(reserveStartupExpiry(key, null, false))
        assertTrue(reserveStartupExpiry(key, "selected", false))
        assertFalse(reserveStartupExpiry(key, "other", false))
        assertFalse(reserveStartupExpiry(key, null, true))
        assertFalse(reserveStartupExpiry(null, "selected", false))
    }

    @Test fun returningToTheHomeCannotClaimAnotherColdEntrance() {
        val gate = GlobeEntranceGate()
        assertTrue(gate.isPending())
        assertTrue(gate.claim())
        assertFalse(gate.isPending())
        assertFalse(gate.claim())
    }
}
