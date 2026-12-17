package io.singbox.compose.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerPollingTest {
    @After
    fun cleanup() {
        ControllerConsumer.entries.forEach { ControllerPolling.setActive(it, false) }
    }

    @Test
    fun settingsPageWithNoConsumerProducesNoPollingWork() {
        assertTrue(ControllerPolling.state.value.isEmpty())

        ControllerPolling.setActive(ControllerConsumer.TRAFFIC, true)
        ControllerPolling.setActive(ControllerConsumer.CONNECTIONS, true)
        assertEquals(
            setOf(ControllerConsumer.TRAFFIC, ControllerConsumer.CONNECTIONS),
            ControllerPolling.state.value,
        )

        ControllerPolling.setActive(ControllerConsumer.TRAFFIC, false)
        ControllerPolling.setActive(ControllerConsumer.CONNECTIONS, false)
        assertTrue(ControllerPolling.state.value.isEmpty())
    }
}
