package io.singbox.compose.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

object AppForegroundState {
    private val mutableState = MutableStateFlow(false)
    val state = mutableState.asStateFlow()

    var isForeground: Boolean
        get() = mutableState.value
        set(value) {
            mutableState.value = value
        }
}
