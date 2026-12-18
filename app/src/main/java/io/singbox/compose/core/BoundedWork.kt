package io.singbox.compose.core

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Executes indexed work with at most [concurrency] coroutines. This keeps
 * concurrency limits from turning a large node list into thousands of live
 * coroutine frames.
 */
internal suspend fun <T, R> boundedMapIndexed(
    items: List<T>,
    concurrency: Int,
    transform: suspend (index: Int, item: T) -> R,
): List<R> {
    require(concurrency > 0) { "concurrency must be positive" }
    if (items.isEmpty()) return emptyList()
    return coroutineScope {
        val nextIndex = AtomicInteger(0)
        val results = arrayOfNulls<Any?>(items.size)
        List(minOf(concurrency, items.size)) {
            async {
                while (true) {
                    val current = nextIndex.getAndIncrement()
                    if (current >= items.size) break
                    results[current] = transform(current, items[current])
                }
            }
        }.awaitAll()
        @Suppress("UNCHECKED_CAST")
        results.asList() as List<R>
    }
}
