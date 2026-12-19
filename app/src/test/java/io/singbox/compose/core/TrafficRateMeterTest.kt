package io.singbox.compose.core

import io.singbox.compose.data.TrafficSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrafficRateMeterTest {
    @Test
    fun convertsCounterDeltaUsingActualElapsedTime() {
        val meter = TrafficRateMeter()
        assertNull(meter.sample(1_000, 2_000, 10_000_000_000))

        assertEquals(
            TrafficSnapshot(uplink = 500, downlink = 1_000),
            meter.sample(2_500, 5_000, 13_000_000_000),
        )
        // A delayed poll with the same amount of traffic must show a far
        // smaller rate rather than treating the delta as a one-second sample.
        assertEquals(
            TrafficSnapshot(uplink = 100, downlink = 200),
            meter.sample(3_500, 7_000, 23_000_000_000),
        )
    }

    @Test
    fun counterResetOrClockRollbackReestablishesBaseline() {
        val meter = TrafficRateMeter()
        assertNull(meter.sample(1_000, 2_000, 100))
        assertEquals(TrafficSnapshot(), meter.sample(500, 3_000, 200))
        assertEquals(
            TrafficSnapshot(uplink = 1_000, downlink = 1_000),
            meter.sample(1_500, 4_000, 1_000_000_200),
        )
        assertEquals(TrafficSnapshot(), meter.sample(1_500, 4_000, 500))
        assertNull(meter.sample(2_500, 5_000, 500))
    }

    @Test
    fun zeroElapsedTimeDoesNotDivideByZeroOrConsumeDelta() {
        val meter = TrafficRateMeter()
        assertNull(meter.sample(100, 200, 1_000_000_000))
        assertNull(meter.sample(200, 300, 1_000_000_000))
        assertEquals(
            TrafficSnapshot(uplink = 1_000, downlink = 1_000),
            meter.sample(1_100, 1_200, 2_000_000_000),
        )
    }

    @Test
    fun resetStartsAgainWithANewBaseline() {
        val meter = TrafficRateMeter()
        assertNull(meter.sample(100, 200, 1_000))
        meter.reset()
        assertNull(meter.sample(10, 20, 2_000))
        assertEquals(
            TrafficSnapshot(uplink = 10, downlink = 20),
            meter.sample(20, 40, 1_000_002_000),
        )
    }
}
