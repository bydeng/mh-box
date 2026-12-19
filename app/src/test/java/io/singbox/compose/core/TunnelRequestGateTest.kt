package io.singbox.compose.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TunnelRequestGateTest {
    @Test
    fun restartSupersedesQueuedStartsAndIsNeverDowngraded() {
        val gate = TunnelRequestGate()
        gate.enqueue(TunnelRequest.START)
        gate.enqueue(TunnelRequest.RESTART)
        gate.enqueue(TunnelRequest.START)
        assertEquals(TunnelRequest.RESTART, gate.take())
        assertNull(gate.take())
    }

    @Test
    fun repeatedStartsCollapseAndClearCancelsThem() {
        val gate = TunnelRequestGate()
        gate.enqueue(TunnelRequest.START)
        gate.enqueue(TunnelRequest.START)
        assertEquals(TunnelRequest.START, gate.take())
        gate.enqueue(TunnelRequest.RESTART)
        gate.clear()
        assertNull(gate.take())
    }
}
