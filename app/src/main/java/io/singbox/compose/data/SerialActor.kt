package io.singbox.compose.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch

/**
 * Small single-consumer queue used for ordered side effects such as
 * SharedPreferences and file writes. Enqueue never blocks the caller.
 */
internal class SerialActor<T : Any>(
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val onError: (Throwable) -> Unit = {},
    private val handler: (T) -> Unit,
) {
    private sealed interface Message<out T> {
        data class Item<T>(val value: T) : Message<T>
        data class Barrier(val done: CompletableDeferred<Unit>) : Message<Nothing>
    }

    private val channel = Channel<Message<T>>(capacity = Channel.UNLIMITED)

    init {
        scope.launch(dispatcher) {
            for (message in channel) {
                when (message) {
                    is Message.Item -> {
                        try {
                            handler(message.value)
                        } catch (error: Throwable) {
                            onError(error)
                        }
                    }
                    is Message.Barrier -> message.done.complete(Unit)
                }
            }
        }
    }

    fun enqueue(item: T): Boolean = channel.trySend(Message.Item(item)).isSuccess

    suspend fun awaitIdle() {
        val done = CompletableDeferred<Unit>()
        channel.send(Message.Barrier(done))
        done.await()
    }

    fun close() {
        channel.close()
    }
}
