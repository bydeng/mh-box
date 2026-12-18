package io.singbox.compose.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class ClashInfoState(
    val rulesCount: Int? = null,
    val rules: List<ClashRuleState> = emptyList(),
    val rulesLoading: Boolean = false,
    val rulesError: String = "",
)

data class ClashRuleState(
    val index: Int,
    val type: String,
    val payload: String,
    val proxy: String,
    val size: Int = -1,
    val disabled: Boolean = false,
    val hitCount: Long = 0L,
)

object ClashInfoBus {
    private val mutableState = MutableStateFlow(ClashInfoState())
    val state = mutableState.asStateFlow()

    fun setRules(rules: List<ClashRuleState>) {
        mutableState.value = ClashInfoState(
            rulesCount = rules.size,
            rules = rules,
            rulesLoading = false,
            rulesError = "",
        )
    }

    fun loadingRules() {
        mutableState.value = mutableState.value.copy(
            rulesLoading = true,
            rulesError = "",
        )
    }

    fun rulesFailure(message: String) {
        mutableState.value = mutableState.value.copy(
            rulesLoading = false,
            rulesError = message,
        )
    }

    fun clear() {
        mutableState.value = ClashInfoState()
    }
}

internal fun parseClashRules(root: JSONObject): List<ClashRuleState> {
    val array = root.optJSONArray("rules") ?: return emptyList()
    return buildList {
        for (position in 0 until array.length()) {
            val item = array.optJSONObject(position) ?: continue
            val extra = item.optJSONObject("extra")
            add(
                ClashRuleState(
                    index = item.optInt("index", position).coerceAtLeast(0),
                    type = item.optString("type").trim(),
                    payload = item.optString("payload").trim(),
                    proxy = item.optString("proxy").trim(),
                    size = item.optInt("size", -1),
                    disabled = extra?.optBoolean("disabled", false) ?: false,
                    hitCount = extra?.optLong("hitCount", 0L)?.coerceAtLeast(0L) ?: 0L,
                ),
            )
        }
    }.sortedWith(compareBy<ClashRuleState> { it.index })
}
