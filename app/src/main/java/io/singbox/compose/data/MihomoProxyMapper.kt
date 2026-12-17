package io.singbox.compose.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Translates the persisted, allow-listed sing-box-shaped application outbound
 * model into one native mihomo proxy object.
 *
 * The persisted model is retained so existing installations do not lose their
 * nodes. mihomo never receives this JSON directly; every output field below is
 * a field from the pinned mihomo v1.19.35 proxy option definitions.
 */
internal object MihomoProxyMapper {
    fun map(profile: ProxyProfile, proxyName: String): MihomoYaml.MapValue {
        val source = runCatching { JSONObject(profile.outbound) }.getOrElse {
            throw IllegalArgumentException("节点“${profile.name}”的保存数据已损坏")
        }
        val type = source.optString("type").trim().lowercase()
        val server = source.optString("server").trim()
        val port = source.optInt("server_port")
        require(server.isNotBlank()) { "节点“${profile.name}”缺少服务器地址" }
        require(port in 1..65535) { "节点“${profile.name}”端口无效" }
        rejectUnsupportedOptions(source, profile)

        return mihomoMap {
            "name" to proxyName
            "type" to when (type) {
                "shadowsocks" -> "ss"
                "socks" -> "socks5"
                else -> type
            }
            "server" to server
            "port" to port
            if (type != "http") "udp" to true
            applyDomainPreference(this, source)
            source.optBoolean("tcp_fast_open", false).let {
                if (it) "tfo" to true
            }
            source.optBoolean("tcp_multi_path", false).let {
                if (it) "mptcp" to true
            }
            when (type) {
                "vless" -> applyVless(this, source, profile)
                "vmess" -> applyVmess(this, source, profile)
                "trojan" -> applyTrojan(this, source, profile)
                "shadowsocks" -> applyShadowsocks(this, source, profile)
                "socks" -> applySocks(this, source, profile)
                "http" -> applyHttp(this, source, profile)
                "hysteria2" -> applyHysteria2(this, source, profile)
                "tuic" -> applyTuic(this, source, profile)
                else -> unsupported(profile, "代理类型 $type")
            }
        }
    }

    private fun rejectUnsupportedOptions(source: JSONObject, profile: ProxyProfile) {
        if (source.has("connect_timeout")) {
            unsupported(profile, "connect_timeout（mihomo 没有等价的单节点连接超时字段）")
        }
        if (source.optBoolean("udp_fragment", false)) {
            unsupported(profile, "udp_fragment")
        }
        val multiplex = source.optJSONObject("multiplex")
        if (multiplex?.optBoolean("enabled", false) == true) {
            unsupported(profile, "节点级 multiplex")
        }
    }

    private fun applyDomainPreference(builder: MihomoMapBuilder, source: JSONObject) {
        val strategy = source.optString("domain_strategy").ifBlank {
            source.optJSONObject("domain_resolver")?.optString("strategy").orEmpty()
        }.trim()
        when (strategy) {
            "", "prefer_ipv4" -> if (strategy == "prefer_ipv4") builder["ip-version"] = "ipv4-prefer"
            "prefer_ipv6" -> builder["ip-version"] = "ipv6-prefer"
            "ipv4_only" -> builder["ip-version"] = "ipv4"
            "ipv6_only" -> builder["ip-version"] = "ipv6"
        }
    }

    private fun applyVless(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        builder["uuid"] = source.requiredString("uuid", profile)
        source.optString("flow").takeIf(String::isNotBlank)?.let { builder["flow"] = it }
        source.optString("packet_encoding").takeIf(String::isNotBlank)?.let {
            builder["packet-encoding"] = it
        }
        applyTls(builder, source.optJSONObject("tls"), profile, "servername")
        applyTransport(builder, source.optJSONObject("transport"), profile)
    }

    private fun applyVmess(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        builder["uuid"] = source.requiredString("uuid", profile)
        builder["alterId"] = source.optInt("alter_id", source.optInt("alterId", 0))
        builder["cipher"] = source.optString("security").ifBlank { "auto" }
        source.optBoolean("global_padding", false).let { if (it) builder["global-padding"] = true }
        source.optBoolean("authenticated_length", false).let {
            if (it) builder["authenticated-length"] = true
        }
        source.optString("packet_encoding").takeIf(String::isNotBlank)?.let {
            builder["packet-encoding"] = it
        }
        applyTls(builder, source.optJSONObject("tls"), profile, "servername")
        applyTransport(builder, source.optJSONObject("transport"), profile)
    }

    private fun applyTrojan(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        builder["password"] = source.requiredString("password", profile)
        applyTls(builder, source.optJSONObject("tls"), profile, "sni")
        applyTransport(builder, source.optJSONObject("transport"), profile)
    }

    private fun applyShadowsocks(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        builder["cipher"] = source.requiredString("method", profile)
        builder["password"] = source.requiredString("password", profile)
        when (val value = source.opt("udp_over_tcp")) {
            is JSONObject -> if (value.optBoolean("enabled", false)) {
                builder["udp-over-tcp"] = true
                val version = value.optInt("version", 0)
                if (version > 0) builder["udp-over-tcp-version"] = version
            }
            is Boolean -> if (value) builder["udp-over-tcp"] = true
        }
    }

    private fun applySocks(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        val version = source.optString("version", "5").ifBlank { "5" }
        if (version != "5") unsupported(profile, "SOCKS 版本 $version")
        source.optString("username").takeIf(String::isNotBlank)?.let { builder["username"] = it }
        source.optString("password").takeIf(String::isNotBlank)?.let { builder["password"] = it }
        applyTls(builder, source.optJSONObject("tls"), profile, "sni")
    }

    private fun applyHttp(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        source.optString("username").takeIf(String::isNotBlank)?.let { builder["username"] = it }
        source.optString("password").takeIf(String::isNotBlank)?.let { builder["password"] = it }
        source.optJSONObject("headers")?.let { headers ->
            val safe = linkedMapOf<String, String>()
            val keys = headers.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                when (val value = headers.opt(key)) {
                    is String, is Number, is Boolean -> safe[key] = value.toString()
                    else -> unsupported(profile, "HTTP 请求头 $key 的非标量值")
                }
            }
            if (safe.isNotEmpty()) {
                builder["headers"] = mihomoMap { safe.forEach { (key, value) -> key to value } }
            }
        }
        applyTls(builder, source.optJSONObject("tls"), profile, "sni")
    }

    private fun applyHysteria2(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        source.optString("password").takeIf(String::isNotBlank)?.let { builder["password"] = it }
        val obfs = source.optJSONObject("obfs")
        obfs?.optString("type")?.takeIf(String::isNotBlank)?.let { builder["obfs"] = it }
        obfs?.optString("password")?.takeIf(String::isNotBlank)?.let {
            builder["obfs-password"] = it
        }
        if (source.has("server_ports")) unsupported(profile, "server_ports 端口跳跃")
        if (source.has("up_mbps") || source.has("down_mbps")) {
            unsupported(profile, "Hysteria2 固定带宽参数")
        }
        applyTls(builder, source.optJSONObject("tls"), profile, "sni")
    }

    private fun applyTuic(
        builder: MihomoMapBuilder,
        source: JSONObject,
        profile: ProxyProfile,
    ) {
        builder["uuid"] = source.requiredString("uuid", profile)
        source.optString("password").takeIf(String::isNotBlank)?.let { builder["password"] = it }
        builder["congestion-controller"] =
            source.optString("congestion_control").ifBlank { "bbr" }
        builder["udp-relay-mode"] = source.optString("udp_relay_mode").ifBlank { "native" }
        if (source.optBoolean("udp_over_stream", false)) builder["udp-over-stream"] = true
        if (source.optBoolean("zero_rtt_handshake", false)) builder["reduce-rtt"] = true
        applyTls(builder, source.optJSONObject("tls"), profile, "sni")
    }

    private fun applyTls(
        builder: MihomoMapBuilder,
        tls: JSONObject?,
        profile: ProxyProfile,
        serverNameField: String,
    ) {
        if (tls == null) return
        val enabled = tls.optBoolean("enabled", false)
        if (enabled) builder["tls"] = true
        if (tls.optBoolean("disable_sni", false)) unsupported(profile, "disable_sni")
        if (tls.optBoolean("insecure", false)) builder["skip-cert-verify"] = true
        tls.optString("server_name").takeIf(String::isNotBlank)?.let {
            builder[serverNameField] = it
        }
        tls.optJSONArray("alpn")?.strings()?.takeIf { it.isNotEmpty() }?.let {
            builder.putStrings("alpn", it)
        }
        tls.optJSONObject("utls")?.takeIf { it.optBoolean("enabled", false) }?.optString("fingerprint")
            ?.takeIf(String::isNotBlank)?.let { builder["client-fingerprint"] = it }
        tls.optJSONObject("reality")?.takeIf { it.optBoolean("enabled", false) }?.let { reality ->
            val publicKey = reality.optString("public_key")
            if (publicKey.isBlank()) unsupported(profile, "REALITY 缺少 public_key")
            builder["reality-opts"] = mihomoMap {
                "public-key" to publicKey
                reality.optString("short_id").takeIf(String::isNotBlank)?.let {
                    "short-id" to it
                }
            }
        }
        listOf(
            "min_version",
            "max_version",
            "certificate",
            "certificate_public_key_sha256",
            "client_certificate",
            "client_key",
            "fragment",
            "record_fragment",
        ).forEach { field ->
            if (tls.optString(field).isNotBlank()) unsupported(profile, "TLS 参数 $field")
        }
    }

    private fun applyTransport(
        builder: MihomoMapBuilder,
        transport: JSONObject?,
        profile: ProxyProfile,
    ) {
        if (transport == null) return
        val type = transport.optString("type").trim().lowercase()
        when (type) {
            "", "tcp", "none" -> Unit
            "ws" -> {
                builder["network"] = "ws"
                builder["ws-opts"] = mihomoMap {
                    transport.optString("path").takeIf(String::isNotBlank)?.let { "path" to it }
                    transport.optJSONObject("headers")?.let { headers ->
                        val safe = linkedMapOf<String, String>()
                        val keys = headers.keys()
                        while (keys.hasNext()) {
                            val key = keys.next()
                            val value = headers.opt(key)
                            if (value is String || value is Number || value is Boolean) {
                                safe[key] = value.toString()
                            } else {
                                unsupported(profile, "WebSocket 请求头 $key 的非标量值")
                            }
                        }
                        if (safe.isNotEmpty()) {
                            "headers" to mihomoMap {
                                safe.forEach { (key, value) -> key to value }
                            }
                        }
                    }
                    transport.optInt("max_early_data", 0).takeIf { it > 0 }?.let {
                        "max-early-data" to it
                    }
                    transport.optString("early_data_header_name")
                        .takeIf(String::isNotBlank)?.let { "early-data-header-name" to it }
                }
            }
            "httpupgrade" -> {
                builder["network"] = "ws"
                builder["ws-opts"] = mihomoMap {
                    transport.optString("path").takeIf(String::isNotBlank)?.let { "path" to it }
                    transport.optJSONObject("headers")?.let { headers ->
                        val host = headers.optString("Host").ifBlank { headers.optString("host") }
                        if (host.isNotBlank()) {
                            "headers" to mihomoMap { "Host" to host }
                        }
                    }
                    "v2ray-http-upgrade" to true
                }
            }
            "grpc" -> {
                builder["network"] = "grpc"
                builder["grpc-opts"] = mihomoMap {
                    "grpc-service-name" to transport.optString("service_name")
                }
            }
            "http" -> {
                builder["network"] = "h2"
                builder["h2-opts"] = mihomoMap {
                    transport.optJSONArray("host")?.strings()?.takeIf { it.isNotEmpty() }
                        ?.let { putStrings("host", it) }
                    transport.optString("path").takeIf(String::isNotBlank)?.let { "path" to it }
                }
            }
            else -> unsupported(profile, "传输方式 $type")
        }
    }

    private fun JSONObject.requiredString(name: String, profile: ProxyProfile): String =
        optString(name).takeIf(String::isNotBlank)
            ?: throw IllegalArgumentException("节点“${profile.name}”缺少 $name")

    private fun unsupported(profile: ProxyProfile, feature: String): Nothing =
        throw IllegalArgumentException(
            "节点“${profile.name}”使用了 mihomo 适配层不能无损映射的 $feature；" +
                "请重新导入该节点或改用受支持的参数",
        )
}

private fun JSONArray.strings(): List<String> =
    (0 until length()).mapNotNull { index ->
        opt(index)?.toString()?.takeIf { it.isNotBlank() }
    }
