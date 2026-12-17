package io.singbox.compose.update

import android.content.Context
import io.singbox.compose.data.AppPreferences
import java.net.URI
import org.json.JSONArray

const val MAX_CUSTOM_UPDATE_ACCELERATORS = 12

data class UpdateAccelerator(
    val id: String,
    val name: String,
    val prefix: String,
    val builtIn: Boolean,
)

data class UpdateEndpointResult(
    val accelerator: UpdateAccelerator,
    val latencyMs: Long? = null,
    val error: String? = null,
) {
    val available: Boolean get() = latencyMs != null
}

private const val VALIDATION_SAMPLE_URL =
    "https://github.com/bydeng/mh-box/releases/download/v1/SBC-BOX.apk"

private val OFFICIAL_ACCELERATOR = UpdateAccelerator(
    id = "official",
    name = "GitHub 官方",
    prefix = "",
    builtIn = true,
)

private val BUILT_IN_ACCELERATORS = listOf(
    builtInAccelerator("builtin_gh_proxy_org", "https://gh-proxy.org/"),
    builtInAccelerator("builtin_ghfast_top", "https://ghfast.top/"),
    builtInAccelerator("builtin_gh_proxy_com", "https://gh-proxy.com/"),
)

fun updateEndpointCandidates(
    customAccelerators: List<UpdateAccelerator>,
): List<UpdateAccelerator> = buildList {
    add(OFFICIAL_ACCELERATOR)
    addAll(BUILT_IN_ACCELERATORS)
    customAccelerators.forEach { accelerator ->
        val normalized = normalizeAcceleratorPrefix(accelerator.prefix).getOrNull()
            ?: return@forEach
        if (none { it.prefix == normalized }) {
            add(customAccelerator(normalized))
        }
    }
}

fun normalizeAcceleratorPrefix(raw: String): Result<String> = runCatching {
    val value = raw.trim()
    require(value.isNotEmpty()) { "请输入加速地址" }
    require(value.startsWith("https://", ignoreCase = true)) {
        "加速地址必须以 https:// 开头"
    }
    val httpsValue = "https://" + value.substringAfter("://")
    if (httpsValue.contains("{url}")) {
        val authority = httpsValue.substringAfter("://").substringBefore('/')
        require(!authority.contains("{url}")) { "{url} 不能放在域名位置" }
        val uri = try {
            URI(httpsValue.replace("{url}", VALIDATION_SAMPLE_URL))
        } catch (_: Exception) {
            error("加速地址格式不正确")
        }
        require(uri.host?.isNotBlank() == true) { "加速地址格式不正确" }
        require(uri.rawUserInfo == null) { "加速地址不能包含用户名或密码" }
        httpsValue
    } else {
        val base = httpsValue.trimEnd('/') + "/"
        val uri = try {
            URI(base)
        } catch (_: Exception) {
            error("加速地址格式不正确")
        }
        require(uri.host?.isNotBlank() == true) { "加速地址格式不正确" }
        require(uri.rawUserInfo == null) { "加速地址不能包含用户名或密码" }
        require(uri.rawQuery == null && uri.rawFragment == null) {
            "前缀地址不能包含查询参数，请使用 {url} 模板"
        }
        val authority = uri.rawAuthority.orEmpty()
        val path = uri.rawPath.orEmpty().trimEnd('/')
        "https://${authority.lowercase()}$path/"
    }
}

fun appendCustomUpdateAccelerator(
    current: List<UpdateAccelerator>,
    rawPrefix: String,
): Result<List<UpdateAccelerator>> = runCatching {
    val normalized = normalizeAcceleratorPrefix(rawPrefix).getOrThrow()
    require(updateEndpointCandidates(current).none { it.prefix == normalized }) {
        "该加速地址已在列表中"
    }
    require(current.size < MAX_CUSTOM_UPDATE_ACCELERATORS) {
        "最多添加 $MAX_CUSTOM_UPDATE_ACCELERATORS 个自定义加速地址"
    }
    current + customAccelerator(normalized)
}

fun buildAcceleratedUrl(
    originalUrl: String,
    accelerator: UpdateAccelerator,
): String {
    if (accelerator.prefix.isBlank()) return originalUrl
    return if (accelerator.prefix.contains("{url}")) {
        accelerator.prefix.replace("{url}", originalUrl)
    } else {
        accelerator.prefix + originalUrl
    }
}

fun sortUpdateEndpointResults(
    results: List<UpdateEndpointResult>,
): List<UpdateEndpointResult> = results.sortedWith(
    compareBy<UpdateEndpointResult> { it.latencyMs == null }
        .thenBy { it.latencyMs ?: Long.MAX_VALUE }
        .thenBy { it.accelerator.name.lowercase() },
)

fun updateEndpointFetchOrder(
    results: List<UpdateEndpointResult>,
    selectedEndpointId: String?,
): List<UpdateAccelerator> {
    val available = sortUpdateEndpointResults(results).filter { it.available }
    return if (selectedEndpointId == null) {
        available.map { it.accelerator }
    } else {
        available
            .filter { it.accelerator.id == selectedEndpointId }
            .map { it.accelerator }
    }
}

fun parseCustomAccelerators(raw: String): List<UpdateAccelerator> {
    return runCatching {
        val array = JSONArray(raw)
        val result = mutableListOf<UpdateAccelerator>()
        for (index in 0 until array.length()) {
            val normalized = normalizeAcceleratorPrefix(array.optString(index)).getOrNull()
                ?: continue
            val exists = updateEndpointCandidates(result).any { it.prefix == normalized }
            if (!exists) {
                result += customAccelerator(normalized)
            }
            if (result.size >= MAX_CUSTOM_UPDATE_ACCELERATORS) break
        }
        result
    }.getOrDefault(emptyList())
}

fun serializeCustomAccelerators(accelerators: List<UpdateAccelerator>): String {
    val array = JSONArray()
    accelerators.asSequence()
        .filterNot { it.builtIn }
        .mapNotNull { normalizeAcceleratorPrefix(it.prefix).getOrNull() }
        .distinct()
        .take(MAX_CUSTOM_UPDATE_ACCELERATORS)
        .forEach { array.put(it) }
    return array.toString()
}

class UpdateAcceleratorStore(context: Context) {
    private val preferences = AppPreferences(context, PREFERENCES_NAME)

    fun loadCustom(): List<UpdateAccelerator> =
        parseCustomAccelerators(preferences.getString(KEY_CUSTOM, "[]").orEmpty())

    fun saveCustom(accelerators: List<UpdateAccelerator>) {
        preferences.putString(KEY_CUSTOM, serializeCustomAccelerators(accelerators))
    }

    fun loadSelectedId(): String? =
        preferences.getString(KEY_SELECTED, null)?.takeIf { it.isNotBlank() }

    fun saveSelectedId(acceleratorId: String?) {
        if (acceleratorId.isNullOrBlank()) {
            preferences.remove(KEY_SELECTED)
        } else {
            preferences.putString(KEY_SELECTED, acceleratorId)
        }
    }

    private companion object {
        const val PREFERENCES_NAME = "update_accelerators"
        const val KEY_CUSTOM = "custom"
        const val KEY_SELECTED = "selected"
    }
}

private fun builtInAccelerator(id: String, prefix: String): UpdateAccelerator =
    UpdateAccelerator(
        id = id,
        name = acceleratorDisplayName(prefix),
        prefix = prefix,
        builtIn = true,
    )

private fun customAccelerator(normalizedPrefix: String): UpdateAccelerator =
    UpdateAccelerator(
        id = "custom:$normalizedPrefix",
        name = acceleratorDisplayName(normalizedPrefix),
        prefix = normalizedPrefix,
        builtIn = false,
    )

private fun acceleratorDisplayName(prefix: String): String {
    if (prefix.isBlank()) return OFFICIAL_ACCELERATOR.name
    val sample = prefix.replace("{url}", "github-release")
    return runCatching { URI(sample).host }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?.lowercase()
        ?: prefix
}
