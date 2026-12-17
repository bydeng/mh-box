package io.singbox.compose.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ClashInfoState(
    val rulesCount: Int? = null,
)

object ClashInfoBus {
    private val mutableState = MutableStateFlow(ClashInfoState())
    val state = mutableState.asStateFlow()

    fun setRulesCount(count: Int) {
        mutableState.value = ClashInfoState(rulesCount = count.coerceAtLeast(0))
    }

    fun clear() {
        mutableState.value = ClashInfoState()
    }
}
