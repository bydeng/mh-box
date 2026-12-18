package io.singbox.compose.data

import java.net.URI
import org.json.JSONObject

internal object ProxyProviderOverrideCodec {
    private const val PREFERENCES_KEY_LIMIT = 64
    private const val URL_LIMIT = 2048

    fun decode(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        return buildMap {
            val keys = root.keys()
            while (keys.hasNext()) {
                val rawName = keys.next()
                val name = rawName.trim()
                val url = root.optString(rawName).trim()
                if (validName(name) && validUrl(url)) {
                    put(name, url)
                }
            }
        }
    }

    fun encode(overrides: Map<String, String>): String {
        val root = JSONObject()
        normalizedOrThrow(overrides).forEach { (name, url) -> root.put(name, url) }
        return root.toString()
    }

    fun normalizedOrThrow(overrides: Map<String, String>): Map<String, String> {
        require(overrides.size <= 20) { "最多保存 20 个订阅覆写" }
        return buildMap {
            overrides.forEach { (rawName, rawUrl) ->
                val name = rawName.trim()
                val url = rawUrl.trim()
                require(validName(name)) { "请输入有效的订阅名称（最多 64 个字符）" }
                require(validUrl(url)) { "请输入有效的 HTTPS 订阅链接" }
                put(name, url)
            }
        }
    }

    fun validName(value: String): Boolean {
        val name = value.trim()
        return name.isNotEmpty() &&
            name.length <= PREFERENCES_KEY_LIMIT &&
            name.none { it == '\n' || it == '\r' || it == '\u0000' }
    }

    fun validUrl(value: String): Boolean {
        val raw = value.trim()
        if (raw.isEmpty() || raw.length > URL_LIMIT) return false
        val uri = runCatching { URI(raw) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.rawUserInfo == null
    }

    fun toKernelJson(overrides: Map<String, String>): String =
        JSONObject(normalizedOrThrow(overrides)).toString()
}
