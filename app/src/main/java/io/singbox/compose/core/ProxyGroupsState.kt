package io.singbox.compose.core

import java.net.URI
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
    val providerName: String? = null,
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
        providersRoot: JSONObject? = null,
    ): List<ProxyGroupState> {
        val proxies = root.optJSONObject("proxies") ?: JSONObject()
        data class Status(
            val type: String,
            val delay: Int?,
            val alive: Boolean,
            val lastDelay: Int?,
            val providerName: String?,
        )

        fun statusOf(value: JSONObject, providerName: String? = null): Status {
            val history = value.optJSONArray("history")
            val last = if (history != null && history.length() > 0) {
                history.optJSONObject(history.length() - 1)
            } else {
                null
            }
            val rawDelay = last?.optInt("delay", 0)
            return Status(
                type = value.optString("type", "Proxy"),
                delay = rawDelay?.takeIf { it > 0 },
                alive = value.optBoolean("alive", true),
                lastDelay = rawDelay,
                providerName = providerName,
            )
        }

        val statuses = linkedMapOf<String, Status>()
        val keys = proxies.keys()
        while (keys.hasNext()) {
            val name = keys.next()
            val value = proxies.optJSONObject(name) ?: continue
            statuses[name] = statusOf(value)
        }

        // Proxy-provider nodes are group members in /proxies but aren't keys
        // in that top-level map. Their real type/history and provider name are
        // exposed separately by /providers/proxies. Without this merge the UI
        // can only guess "Proxy", and /proxies/{name}/delay returns 404.
        val providerStatuses = linkedMapOf<String, Status>()
        val providerNames = linkedMapOf<String, String>()
        val providers = providersRoot?.optJSONObject("providers")
        if (providers != null) {
            val providerKeys = providers.keys()
            while (providerKeys.hasNext()) {
                val providerName = providerKeys.next()
                val provider = providers.optJSONObject(providerName) ?: continue
                val members = provider.optJSONArray("proxies") ?: continue
                for (index in 0 until members.length()) {
                    val member = members.optJSONObject(index) ?: continue
                    val memberName = member.optString("name")
                    if (memberName.isBlank() ||
                        statuses.containsKey(memberName) ||
                        providerStatuses.containsKey(memberName)
                    ) {
                        continue
                    }
                    providerStatuses[memberName] = statusOf(member, providerName)
                    providerNames[memberName] = providerName
                }
            }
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
                    val status = statuses[optionName] ?: providerStatuses[optionName]
                    val lastDelay = status?.lastDelay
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
                            providerName = status?.providerName ?: providerNames[optionName],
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
                    icon = value.optString("icon").takeIf(::isAllowedProxyGroupIconUrl),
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

private val BUILTIN_PROXY_NAMES = setOf("DIRECT", "REJECT", "REJECT-DROP", "PASS", "COMPATIBLE")
private val LOGICAL_PROXY_TYPES = setOf("direct", "reject", "rejectdrop", "pass", "compatible")

internal fun countProxyNodes(groups: List<ProxyGroupState>): Int {
    if (groups.isEmpty()) return 0
    val groupNames = groups.mapTo(HashSet()) { it.name }
    return groups.asSequence()
        .flatMap { it.options.asSequence() }
        .filter { option ->
            option.name !in groupNames &&
                option.type.lowercase() !in LOGICAL_PROXY_TYPES &&
                option.name.uppercase() !in BUILTIN_PROXY_NAMES
        }
        .map { it.name }
        .distinct()
        .count()
}

private val IPV4_LITERAL = Regex("""^(\d{1,3})(\.\d{1,3}){3}$""")

/**
 * Profile-controlled icon URLs may only point at public HTTPS hosts. Rejecting
 * loopback/private literals and non-HTTPS schemes prevents subscriptions from
 * probing local services or downgrading the request.
 */
internal fun isAllowedProxyGroupIconUrl(raw: String?): Boolean {
    val value = raw?.trim().orEmpty()
    if (value.isEmpty()) return false
    val uri = runCatching { URI(value) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    if (uri.rawUserInfo != null) return false
    val host = uri.host?.lowercase()?.trimEnd('.')?.takeIf(String::isNotEmpty) ?: return false
    if (host == "localhost" || host.endsWith(".localhost")) return false
    if (host.contains(':') || host.contains('%')) return false
    if (IPV4_LITERAL.matches(host)) {
        val octets = host.split('.').map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return isPublicIpv4(octets[0], octets[1], octets[2])
    }
    // Non-canonical numeric hosts (decimal/octal/hex IP encodings) are refused.
    if (host.all { it.isDigit() || it == '.' }) return false
    return host.contains('.')
}

private fun isPublicIpv4(a: Int, b: Int, c: Int): Boolean = when {
    a == 0 || a == 10 || a == 127 || a >= 224 -> false
    a == 100 && b in 64..127 -> false
    a == 169 && b == 254 -> false
    a == 172 && b in 16..31 -> false
    a == 192 && b == 168 -> false
    a == 192 && b == 0 && (c == 0 || c == 2) -> false
    a == 192 && b == 88 && c == 99 -> false
    a == 198 && (b == 18 || b == 19) -> false
    a == 198 && b == 51 && c == 100 -> false
    a == 203 && b == 0 && c == 113 -> false
    else -> true
}
