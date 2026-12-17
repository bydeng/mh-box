package io.singbox.compose.core

import org.json.JSONObject

internal data class TunRoute(
    val address: String,
    val prefixLength: Int,
)

internal data class TunRouteTable(
    val ipv4: List<TunRoute>,
    val ipv6: List<TunRoute>,
) {
    companion object {
        fun parse(raw: String): TunRouteTable {
            val root = JSONObject(raw)
            val ipv4 = parseFamily(root, "inet4", 32)
            val ipv6 = parseFamily(root, "inet6", 128)
            require(ipv4.isNotEmpty()) { "Android IPv4 路由表为空" }
            require(ipv6.isNotEmpty()) { "Android IPv6 路由表为空" }
            return TunRouteTable(ipv4 = ipv4, ipv6 = ipv6)
        }

        private fun parseFamily(
            root: JSONObject,
            key: String,
            maxBits: Int,
        ): List<TunRoute> {
            val values = root.optJSONArray(key) ?: return emptyList()
            return buildList {
                for (index in 0 until values.length()) {
                    val parts = values.optString(index).trim().split('/', limit = 2)
                    require(parts.size == 2 && parts[0].isNotBlank()) {
                        "无效的 Android TUN 路由：$key[$index]"
                    }
                    val bits = parts[1].toIntOrNull()
                    require(bits != null && bits in 0..maxBits) {
                        "无效的 Android TUN 前缀长度：$key[$index]"
                    }
                    add(TunRoute(address = parts[0], prefixLength = bits))
                }
            }
        }
    }
}
