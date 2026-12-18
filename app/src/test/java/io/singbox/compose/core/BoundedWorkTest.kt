package io.singbox.compose.core

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoundedWorkTest {
    @Test
    fun keepsResultsOrderedWhileLimitingLiveWorkers() = runBlocking {
        val active = AtomicInteger(0)
        val peak = AtomicInteger(0)
        val input = (0 until 250).toList()

        val result = boundedMapIndexed(input, concurrency = 8) { _, value ->
            val current = active.incrementAndGet()
            peak.updateAndGet { previous -> maxOf(previous, current) }
            try {
                delay(1)
                value * 3
            } finally {
                active.decrementAndGet()
            }
        }

        assertEquals(input.map { it * 3 }, result)
        assertTrue("peak=${peak.get()}", peak.get() in 1..8)
    }

    @Test
    fun handlesEmptyInputAndSingleWorker() = runBlocking {
        assertEquals(emptyList<Int>(), boundedMapIndexed(emptyList<Int>(), 4) { _, value ->
            value
        })
        assertEquals(
            listOf("A", "B", "C"),
            boundedMapIndexed(listOf("a", "b", "c"), 1) { _, value -> value.uppercase() },
        )
    }
}
