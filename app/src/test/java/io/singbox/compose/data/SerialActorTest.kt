package io.singbox.compose.data

import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialActorTest {
    @Test
    fun persistsCommandsInEnqueueOrderOnSingleWorker() {
        val done = CountDownLatch(6)
        val order = Collections.synchronizedList(mutableListOf<Int>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val actor = SerialActor<Int>(
            scope = scope,
            dispatcher = Dispatchers.Default,
            handler = { value ->
                order += value
                done.countDown()
            },
        )
        try {
            (1..6).forEach { value ->
                assertTrue(actor.enqueue(value))
            }
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertEquals(listOf(1, 2, 3, 4, 5, 6), order.toList())
        } finally {
            actor.close()
            scope.cancel()
        }
    }

    @Test
    fun reportsFailureAndContinuesWithFollowingCommands() {
        val errors = AtomicInteger(0)
        val done = CountDownLatch(1)
        val messages = Collections.synchronizedList(mutableListOf<String>())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val actor = SerialActor<String>(
            scope = scope,
            dispatcher = Dispatchers.Default,
            onError = { errors.incrementAndGet() },
            handler = { value ->
                if (value == "bad") error("expected")
                messages += value
                done.countDown()
            },
        )
        try {
            assertTrue(actor.enqueue("bad"))
            assertTrue(actor.enqueue("after"))
            assertTrue(done.await(5, TimeUnit.SECONDS))
            assertEquals(1, errors.get())
            assertEquals(listOf("after"), messages.toList())
        } finally {
            actor.close()
            scope.cancel()
        }
    }

    @Test
    fun awaitIdleCompletesAfterAllEarlierCommands() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val values = Collections.synchronizedList(mutableListOf<Int>())
        val actor = SerialActor<Int>(
            scope = scope,
            dispatcher = Dispatchers.Default,
            handler = values::add,
        )
        try {
            assertTrue(actor.enqueue(1))
            assertTrue(actor.enqueue(2))
            actor.awaitIdle()
            assertEquals(listOf(1, 2), values.toList())
        } finally {
            actor.close()
            scope.cancel()
        }
    }
}
