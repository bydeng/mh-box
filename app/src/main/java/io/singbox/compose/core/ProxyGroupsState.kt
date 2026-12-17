package io.singbox.compose.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

enum class ProxyDelayStatus {
    UNTESTED,
    MEASURED,
    TIMEOUT,
    ERROR,
}

data class ProxyOptionState(
    val name: String,
    val type: String,
    val delayMs: Int? = null,
    val alive: Boolean = true,
    val selected: Boolean = false,
    val delayStatus: ProxyDelayStatus = ProxyDelayStatus.UNTESTED,
)

data class ProxyGroupState(
    val name: String,
    val type: String,
    val selected: String,
    val options: List<ProxyOptionState>,
    val icon: String? = null,
) {
    val selectable: Boolean
        get() = type.equals("Selector", ignoreCase = true)
}

data class ProxyGroupsSnapshot(
    val groups: List<ProxyGroupState> = emptyList(),
    val loading: Boolean = false,
    val error: String = "",
)

object ProxyGroupsBus {
    private val mutableState = MutableStateFlow(ProxyGroupsSnapshot())
    val state = mutableState.asStateFlow()

    fun update(groups: List<ProxyGroupState>) {
        mutableState.value = ProxyGroupsSnapshot(groups = groups)
    }

    fun loading() {
        mutableState.value = mutableState.value.copy(loading = true, error = "")
    }

    fun failure(message: String) {
        mutableState.value = mutableState.value.copy(
            loading = false,
            error = message,
        )
    }

    fun clear() {
        mutableState.value = ProxyGroupsSnapshot()
    }
}

internal object ProxyGroupsParser {
    fun parse(
        root: JSONObject,
        preferredOrder: List<String> = emptyList(),
    ): List<ProxyGroupState> {
        val proxies = root.optJSONObject("proxies") ?: JSONObject()
        data class Status(
            val type: String,
            val delay: Int?,
            val alive: Boolean,
        )

        val statuses = linkedMapOf<String, Status>()
        val keys = proxies.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val value = proxies.optJSONObject(name) ?: continue
            val history = value.optJSONArray("history")
            val last = if (history != null && history.length() > 0) {
                history.optJSONObject(history.length() - 1)
            } else {
                null
            }
            statuses[name] = Status(
                type = value.optString("type", "Proxy"),
                delay = last?.optInt("delay", 0)?.takeIf { it > 0 },
                alive = value.optBoolean("alive", true),
            )
        }

        val groups = mutableListOf<ProxyGroupState>()
        val groupKeys = proxies.keys()
        while (groupKeys.hasNext()) {
            val name = groupKeys.next()
            if (name.equals("GLOBAL", ignoreCase = true)) continue
            val value = proxies.optJSONObject(name) ?: continue
            val all = value.optJSONArray("all") ?: continue
            if (all.length() == 0) continue
            val selected = value.optString("now")
            val options = buildList {
                for (index in 0 until all.length()) {
                    val optionName = all.optString(index).takeIf(String::isNotBlank)
                        ?: continue
                    val status = statuses[optionName]
                    val history = proxies.optJSONObject(optionName)?.optJSONArray("history")
                    val lastDelay = if (history != null && history.length() > 0) {
                        history.optJSONObject(history.length() - 1)?.optInt("delay", 0) ?: 0
                    } else {
                        null
                    }
                    val delayStatus = when {
                        lastDelay == null -> ProxyDelayStatus.UNTESTED
                        lastDelay > 100_000 -> ProxyDelayStatus.ERROR
                        lastDelay <= 0 || lastDelay >= 10_000 -> ProxyDelayStatus.TIMEOUT
                        else -> ProxyDelayStatus.MEASURED
                    }
                    add(
                        ProxyOptionState(
                            name = optionName,
                            type = status?.type ?: "Proxy",
                            delayMs = status?.delay,
                            alive = status?.alive ?: true,
                            selected = optionName == selected,
                            delayStatus = delayStatus,
                        ),
                    )
                }
            }
            if (options.isNotEmpty()) {
                groups += ProxyGroupState(
                    name = name,
                    type = value.optString("type", "Proxy"),
                    selected = selected,
                    options = options,
                    icon = value.optString("icon").takeIf(String::isNotBlank),
                )
            }
        }
        fun typePriority(type: String): Int = when (type.lowercase()) {
            "selector" -> 0
            "urltest" -> 1
            "fallback" -> 2
            "loadbalance" -> 3
            "relay" -> 4
            else -> 5
        }
        val orderIndexes = preferredOrder.withIndex().associate { it.value to it.index }
        return groups.sortedWith(
            compareBy<ProxyGroupState> {
                orderIndexes[it.name] ?: Int.MAX_VALUE
            }
                .thenBy { typePriority(it.type) }
                .thenBy { it.name.lowercase() },
        )
    }
}
