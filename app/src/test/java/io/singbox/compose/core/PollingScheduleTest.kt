package io.singbox.compose.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PollingScheduleTest {
    @Test
    fun idleScheduleHasNoTimerWakeup() {
        assertNull(
            nextControllerPollDelayMs(
                consumers = emptySet(),
                nextConnectionPoll = 1_500,
                nextProxyPoll = 5_000,
                now = 1_000,
            ),
        )
    }

    @Test
    fun waitsUntilEarliestActiveConsumerDeadline() {
        assertEquals(
            500L,
            nextControllerPollDelayMs(
                consumers = setOf(ControllerConsumer.TRAFFIC, ControllerConsumer.PROXY_GROUPS),
                nextConnectionPoll = 1_500,
                nextProxyPoll = 3_000,
                now = 1_000,
            ),
        )
        assertEquals(
            2_000L,
            nextControllerPollDelayMs(
                consumers = setOf(ControllerConsumer.PROXY_GROUPS),
                nextConnectionPoll = 1_100,
                nextProxyPoll = 3_000,
                now = 1_000,
            ),
        )
    }

    @Test
    fun overdueOrInitialDeadlineIsDueImmediately() {
        assertEquals(
            0L,
            nextControllerPollDelayMs(
                consumers = setOf(ControllerConsumer.CONNECTIONS),
                nextConnectionPoll = 0,
                nextProxyPoll = 5_000,
                now = 1_000,
            ),
        )
        assertEquals(
            0L,
            nextControllerPollDelayMs(
                consumers = setOf(ControllerConsumer.PROXY_GROUPS),
                nextConnectionPoll = 0,
                nextProxyPoll = 250,
                now = 1_000,
            ),
        )
    }
}
