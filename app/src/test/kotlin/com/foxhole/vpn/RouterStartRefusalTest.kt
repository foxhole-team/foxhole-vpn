package com.foxhole.vpn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterStartRefusalTest {
    @Test fun refusedDispatchTransfersOnlyItsOwnGenerationToManualRetry() {
        val commands = ConnectionCommandFence()
        val start = RouterOwnedStartTicket(commands.reserveStart())
        assertTrue(start.reject(commands))
        val retry = requireNotNull(start.current(commands))
        assertTrue(retry > start.ticket)
        assertFalse(commands.dispatch(start.ticket) { error("late service was accepted") })
        assertFalse(start.reject(commands))
        assertEquals(retry, start.current(commands))
        assertEquals(retry + 1, commands.reserveStartIfCurrent(retry))
    }

    @Test fun completingARejectedServiceDispatchDoesNotEraseANewerPendingStart() {
        val commands = ConnectionCommandFence()
        val start = RouterOwnedStartTicket(commands.reserveStart())
        var replacement = -1L
        assertTrue(
            commands.dispatch(start.ticket) {
                assertTrue(start.reject(commands))
                replacement = commands.reserveStart()
            }
        )
        assertNull(start.current(commands))
        assertTrue(commands.dispatch(replacement) {})
    }

    @Test fun rejectionInAnAcceptedServiceCannotResurrectALaterStopOrStart() {
        val commands = ConnectionCommandFence()
        val start = RouterOwnedStartTicket(commands.reserveStart())
        assertTrue(commands.dispatch(start.ticket) { assertTrue(start.reject(commands)) })
        val retry = requireNotNull(start.current(commands))
        commands.stop {}
        assertNull(start.current(commands))
        assertNull(commands.reserveStartIfCurrent(retry))
        val replacement = commands.reserveStart()
        assertFalse(start.reject(commands))
        assertTrue(commands.isCurrent(replacement))
    }
}
