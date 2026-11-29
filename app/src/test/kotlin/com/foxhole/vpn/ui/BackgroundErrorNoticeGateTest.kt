package com.foxhole.vpn.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundErrorNoticeGateTest {
    @Test fun coldFailureAppearsOnceAndWarmResumeDoesNotReplayBackgroundWork() {
        val gate = BackgroundErrorNoticeGate()
        gate.entered(1)
        assertTrue(gate.claim(1, 1000, 600))
        assertFalse(gate.claim(1, 1700, 600))
        gate.entered(2)
        assertFalse(gate.claim(2, 1900, 600))
        assertTrue(gate.claim(3, 1900, 600))
        assertFalse(gate.claim(4, 1901, 600))
        assertFalse(gate.claim(4, 2900, 600))
        assertTrue(gate.claim(5, 2900, 600))
    }
}
