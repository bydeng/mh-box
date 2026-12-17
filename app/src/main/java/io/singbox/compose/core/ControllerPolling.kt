package io.singbox.compose.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ControllerConsumer {
    TRAFFIC,
    CONNECTIONS,
    PROXY_GROUPS,
}

/** Visibility-driven controller work; no screen means no polling. */
object ControllerPolling {
    private val lock = Any()
    private val active = mutableSetOf<ControllerConsumer>()
    private val mutableState = MutableStateFlow<Set<ControllerConsumer>>(emptySet())
    val state = mutableState.asStateFlow()

    fun setActive(consumer: ControllerConsumer, enabled: Boolean) {
        synchronized(lock) {
            val changed = if (enabled) active.add(consumer) else active.remove(consumer)
            if (changed) mutableState.value = active.toSet()
        }
    }
}
