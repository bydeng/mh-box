package io.singbox.compose.data

import org.json.JSONArray
import org.json.JSONObject

enum class ProxyType(val label: String) {
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    SHADOWSOCKS("Shadowsocks"),
    SOCKS("SOCKS"),
    HTTP("HTTP"),
    HYSTERIA2("Hysteria2"),
    TUIC("TUIC"),
    WIREGUARD("WireGuard"),
    CUSTOM("自定义"),
}

data class ProxyProfile(
    val id: String,
    val name: String,
    val type: ProxyType,
    val host: String,
    val port: Int,
    val outbound: String,
    val sourceUri: String? = null,
    val latencyMs: Int? = null,
    val subscriptionId: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("type", type.name)
        .put("host", host)
        .put("port", port)
        .put("outbound", outbound)
        .put("sourceUri", sourceUri)
        .put("latencyMs", latencyMs)
        .put("subscriptionId", subscriptionId)
        .put("addedAt", addedAt)

    companion object {
        fun fromJson(value: JSONObject): ProxyProfile = ProxyProfile(
            id = value.getString("id"),
            name = value.optString("name", "未命名节点"),
            type = runCatching {
                ProxyType.valueOf(value.optString("type", ProxyType.CUSTOM.name))
            }.getOrDefault(ProxyType.CUSTOM),
            host = value.optString("host"),
            port = value.optInt("port"),
            outbound = value.getString("outbound"),
            sourceUri = value.optString("sourceUri").takeIf { it.isNotBlank() },
            latencyMs = value.optInt("latencyMs", 0).takeIf { it > 0 },
            subscriptionId = value.optString("subscriptionId").takeIf { it.isNotBlank() },
            addedAt = value.optLong("addedAt", System.currentTimeMillis()),
        )
    }
}

data class SubscriptionGroup(
    val id: String,
    val name: String,
    val url: String,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = addedAt,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("url", url)
        .put("addedAt", addedAt)
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(value: JSONObject): SubscriptionGroup = SubscriptionGroup(
            id = value.getString("id"),
            name = value.optString("name", "订阅"),
            url = value.getString("url"),
            addedAt = value.optLong("addedAt", System.currentTimeMillis()),
            updatedAt = value.optLong("updatedAt", System.currentTimeMillis()),
        )
    }
}

data class SubscriptionDraft(
    val name: String,
    val url: String,
)

data class MihomoProfileSummary(
    val id: String,
    val name: String,
    val url: String,
    val sha256: String,
    val addedAt: Long,
    val updatedAt: Long = addedAt,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("url", url)
        .put("sha256", sha256)
        .put("addedAt", addedAt)
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(value: JSONObject): MihomoProfileSummary = MihomoProfileSummary(
            id = value.getString("id"),
            name = value.optString("name", "mihomo 配置"),
            url = value.getString("url"),
            sha256 = value.optString("sha256"),
            addedAt = value.optLong("addedAt"),
            updatedAt = value.optLong("updatedAt", value.optLong("addedAt")),
        )
    }
}

data class MihomoProfileDraft(
    val name: String,
    val url: String,
)

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

/** 界面主题风格。CLASSIC 为原有 Morandi；SIGNAL_DESK 为「信号台」；OBSIDIAN_GLASS 为「极夜琉璃」；SKY_LAVENDER 为「晴空」。 */
enum class AppThemeStyle(val label: String) {
    CLASSIC("原版"),
    SIGNAL_DESK("信号台"),
    OBSIDIAN_GLASS("极夜琉璃"),
    SKY_LAVENDER("晴空"),
}

enum class NodeSortOrder(val label: String) {
    LATENCY("延迟"),
    REGION("地区"),
    NAME("名字"),
}

enum class RoutingMode {
    RULES,
    GLOBAL,
    DIRECT,
}

enum class AppProxyMode {
    ALL,
    INCLUDE,
    EXCLUDE,
}

enum class RuntimeMode {
    VPN,
    PROXY,
}

enum class TunImplementation {
    GVISOR,
    SYSTEM,
    MIXED,
    MIPS,
}

object DnsDefaults {
    const val DIRECT_DNS = "https://223.5.5.5/dns-query"
    const val REMOTE_DNS = "https://8.8.8.8/dns-query"
    const val LEGACY_DIRECT_DNS = "local"
    const val LEGACY_REMOTE_DNS = "https://1.1.1.1/dns-query"
    const val POLICY_VERSION = 2
}

private const val LEGACY_FAKE_IP_FILTER =
    "*.lan, *.local, *.arpa, time.*.com, ntp.*.com, +.market.xiaomi.com, localhost.ptlogin2.qq.com, *.msftncsi.com, www.msftconnecttest.com"
private const val DEFAULT_FAKE_IP_FILTER = "geosite:cn, $LEGACY_FAKE_IP_FILTER"
private const val LEGACY_DEFAULT_NAMESERVER =
    "system, 223.6.6.6, 8.8.8.8, 2400:3200::1, 2001:4860:4860::8888"
private const val DEFAULT_BOOTSTRAP_NAMESERVER =
    "223.6.6.6, 8.8.8.8, 2400:3200::1, 2001:4860:4860::8888"
private const val LEGACY_DEFAULT_REMOTE_DNS =
    "8.8.8.8, https://doh.pub/dns-query, https://dns.alidns.com/dns-query"
private const val DEFAULT_REMOTE_DNS =
    "https://dns.google/dns-query, https://cloudflare-dns.com/dns-query"

/**
 * Clash Verge Rev DNS override form. String fields intentionally retain the
 * same comma/semicolon input format used by Verge, then convert to native
 * mihomo YAML values in [toKernelJson].
 */
data class DnsOverrideSettings(
    val listen: String = ":53",
    val enhancedMode: String = "fake-ip",
    val fakeIpRange: String = "198.18.0.1/16",
    val fakeIpRange6: String = "fdfe:dcba:9876::1/64",
    val fakeIpFilterMode: String = "blacklist",
    val preferH3: Boolean = false,
    val respectRules: Boolean = false,
    val useHosts: Boolean = false,
    val useSystemHosts: Boolean = false,
    val fakeIpFilter: String = DEFAULT_FAKE_IP_FILTER,
    val defaultNameserver: String = DEFAULT_BOOTSTRAP_NAMESERVER,
    val nameserver: String = DEFAULT_REMOTE_DNS,
    val fallback: String = "",
    val proxyServerNameserver: String = "",
    val directNameserver: String = "",
    val directNameserverFollowPolicy: Boolean = false,
    val fallbackGeoip: Boolean = true,
    val fallbackGeoipCode: String = "CN",
    val fallbackIpCidr: String = "240.0.0.0/4, 0.0.0.0/32",
    val fallbackDomain: String = "+.google.com, +.facebook.com, +.youtube.com",
    val nameserverPolicy: String = "",
    val hosts: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("listen", listen)
        .put("enhancedMode", enhancedMode)
        .put("fakeIpRange", fakeIpRange)
        .put("fakeIpRange6", fakeIpRange6)
        .put("fakeIpFilterMode", fakeIpFilterMode)
        .put("preferH3", preferH3)
        .put("respectRules", respectRules)
        .put("useHosts", useHosts)
        .put("useSystemHosts", useSystemHosts)
        .put("fakeIpFilter", fakeIpFilter)
        .put("defaultNameserver", defaultNameserver)
        .put("nameserver", nameserver)
        .put("fallback", fallback)
        .put("proxyServerNameserver", proxyServerNameserver)
        .put("directNameserver", directNameserver)
        .put("directNameserverFollowPolicy", directNameserverFollowPolicy)
        .put("fallbackGeoip", fallbackGeoip)
        .put("fallbackGeoipCode", fallbackGeoipCode)
        .put("fallbackIpCidr", fallbackIpCidr)
        .put("fallbackDomain", fallbackDomain)
        .put("nameserverPolicy", nameserverPolicy)
        .put("hosts", hosts)

    fun toKernelJson(): String {
        fun list(value: String): JSONArray = JSONArray(
            value.split(',').map(String::trim).filter(String::isNotBlank),
        )
        fun mappings(value: String, semicolonLists: Boolean): JSONObject {
            val result = JSONObject()
            value.split(',').map(String::trim).filter(String::isNotBlank).forEach { item ->
                val parts = item.split('=', limit = 2)
                if (parts.size == 2) {
                    val key = parts[0].trim()
                    val raw = parts[1].trim()
                    if (key.isNotBlank() && raw.isNotBlank()) {
                        val values = raw.split(';').map(String::trim).filter(String::isNotBlank)
                        result.put(
                            key,
                            if (semicolonLists && values.size > 1) JSONArray(values) else raw,
                        )
                    }
                }
            }
            return result
        }
        fun stringValues(value: String): List<String> =
            value.split(',').map(String::trim).filter(String::isNotBlank)
        val defaultDnsList = stringValues(defaultNameserver)
        val proxyDnsList = stringValues(proxyServerNameserver).ifEmpty {
            if (respectRules) defaultDnsList else emptyList()
        }
        return JSONObject()
            .put(
                "dns",
                JSONObject()
                    .put("enable", true)
                    .put("listen", listen.trim())
                    .put("enhanced-mode", enhancedMode)
                    .put("fake-ip-range", fakeIpRange.trim())
                    .put("fake-ip-range6", fakeIpRange6.trim())
                    .put("fake-ip-filter-mode", fakeIpFilterMode)
                    .put("prefer-h3", preferH3)
                    .put("respect-rules", respectRules)
                    .put("use-hosts", useHosts)
                    .put("use-system-hosts", useSystemHosts)
                    .put("fake-ip-filter", list(fakeIpFilter))
                    .put("default-nameserver", JSONArray(defaultDnsList))
                    .put("nameserver", list(nameserver))
                    .put("fallback", list(fallback))
                    .put("proxy-server-nameserver", JSONArray(proxyDnsList))
                    .put("direct-nameserver", list(directNameserver))
                    .put("direct-nameserver-follow-policy", directNameserverFollowPolicy)
                    .put("nameserver-policy", mappings(nameserverPolicy, true))
                    .put(
                        "fallback-filter",
                        JSONObject()
                            .put("geoip", fallbackGeoip)
                            .put("geoip-code", fallbackGeoipCode.trim())
                            .put("ipcidr", list(fallbackIpCidr))
                            .put("domain", list(fallbackDomain)),
                    ),
            )
            .put("hosts", mappings(hosts, true))
            .toString()
    }

    fun validationError(): String? {
        if (enhancedMode !in setOf("fake-ip", "redir-host")) return "增强模式无效"
        if (fakeIpFilterMode !in setOf("blacklist", "whitelist")) return "FakeIP 过滤模式无效"
        if (nameserver.isBlank()) return "至少填写一个默认 nameserver"
        if (defaultNameserver.isBlank()) return "至少填写一个 default-nameserver"
        if (dnsItems(nameserver).any { it.equals("system", true) || it.equals("local", true) } ||
            dnsItems(fallback).any { it.equals("system", true) || it.equals("local", true) }
        ) {
            return "主 DNS 和 fallback 不能使用 system/local，否则会绕过代理产生 DNS 泄露"
        }
        if (enhancedMode == "fake-ip" && fakeIpRange.isBlank()) return "FakeIP 模式需要 IPv4 范围"
        return null
    }

    private fun dnsItems(value: String): List<String> =
        value.split(',').map(String::trim).filter(String::isNotBlank)

    companion object {
        fun fromJson(value: JSONObject?): DnsOverrideSettings {
            val defaults = DnsOverrideSettings()
            if (value == null) return defaults
            val storedFakeIpFilter = value.optString("fakeIpFilter", defaults.fakeIpFilter)
            val storedDefaultNameserver = value.optString("defaultNameserver", defaults.defaultNameserver)
            val storedNameserver = value.optString("nameserver", defaults.nameserver)
            return DnsOverrideSettings(
                listen = value.optString("listen", defaults.listen),
                enhancedMode = value.optString("enhancedMode", defaults.enhancedMode),
                fakeIpRange = value.optString("fakeIpRange", defaults.fakeIpRange),
                fakeIpRange6 = value.optString("fakeIpRange6", defaults.fakeIpRange6),
                fakeIpFilterMode = value.optString("fakeIpFilterMode", defaults.fakeIpFilterMode),
                preferH3 = value.optBoolean("preferH3", defaults.preferH3),
                respectRules = value.optBoolean("respectRules", defaults.respectRules),
                useHosts = value.optBoolean("useHosts", defaults.useHosts),
                useSystemHosts = value.optBoolean("useSystemHosts", defaults.useSystemHosts),
                // Existing installs persisted the previous default verbatim.
                // Upgrade only that canonical value; custom user lists remain
                // authoritative and are never rewritten.
                fakeIpFilter = if (storedFakeIpFilter.trim() == LEGACY_FAKE_IP_FILTER) {
                    defaults.fakeIpFilter
                } else {
                    storedFakeIpFilter
                },
                defaultNameserver = if (storedDefaultNameserver.trim() == LEGACY_DEFAULT_NAMESERVER) {
                    defaults.defaultNameserver
                } else {
                    storedDefaultNameserver
                },
                nameserver = if (storedNameserver.trim() == LEGACY_DEFAULT_REMOTE_DNS) {
                    defaults.nameserver
                } else {
                    storedNameserver
                },
                fallback = value.optString("fallback", defaults.fallback),
                proxyServerNameserver = value.optString("proxyServerNameserver", defaults.proxyServerNameserver),
                directNameserver = value.optString("directNameserver", defaults.directNameserver),
                directNameserverFollowPolicy = value.optBoolean(
                    "directNameserverFollowPolicy",
                    defaults.directNameserverFollowPolicy,
                ),
                fallbackGeoip = value.optBoolean("fallbackGeoip", defaults.fallbackGeoip),
                fallbackGeoipCode = value.optString("fallbackGeoipCode", defaults.fallbackGeoipCode),
                fallbackIpCidr = value.optString("fallbackIpCidr", defaults.fallbackIpCidr),
                fallbackDomain = value.optString("fallbackDomain", defaults.fallbackDomain),
                nameserverPolicy = value.optString("nameserverPolicy", defaults.nameserverPolicy),
                hosts = value.optString("hosts", defaults.hosts),
            )
        }
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themeStyle: AppThemeStyle = AppThemeStyle.CLASSIC,
    val quickTileRequested: Boolean = false,
    val allowLan: Boolean = false,
    val proxyPort: Int = AppNetworking.DEFAULT_MIXED_PROXY_PORT,
    val appProxyMode: AppProxyMode = AppProxyMode.INCLUDE,
    val appPackages: Set<String> = ProxyAppDefaults.fallbackPackages,
    val appListAccessConfirmed: Boolean = false,
    val blockedWifiSsids: Set<String> = emptySet(),
    val directDns: String = DnsDefaults.DIRECT_DNS,
    val remoteDns: String = DnsDefaults.REMOTE_DNS,
    val dnsOverrideEnabled: Boolean = false,
    val dnsOverrideConfig: DnsOverrideSettings = DnsOverrideSettings(),
    val proxyProviderOverrides: Map<String, String> = emptyMap(),
    val runtimeMode: RuntimeMode = RuntimeMode.VPN,
    val tunImplementation: TunImplementation = TunImplementation.MIPS,
    val ipv6Enabled: Boolean = false,
    val nodeSortOrder: NodeSortOrder = NodeSortOrder.LATENCY,
)

data class RoutingSettings(
    val mode: RoutingMode = RoutingMode.RULES,
    val bypassLan: Boolean = true,
    val blockQuic: Boolean = true,
    val blockAds: Boolean = true,
    val googlePlay: Boolean = true,
    val chinaDomains: Boolean = true,
    val chinaIp: Boolean = true,
)

enum class RuleSetFormat {
    /** Retained only to read data saved by the former sing-box implementation. */
    BINARY,
    /** Retained only to read former sing-box JSON source rule sets. */
    SOURCE,
    /** Native mihomo binary rule provider. */
    MRS,
    /** Native mihomo text/YAML classical rule provider. */
    TEXT,
}

data class CustomRouteRule(
    val id: String,
    val name: String,
    val sourceUrl: String,
    val localPath: String,
    val format: RuleSetFormat,
    val targetProfileId: String? = null,
    val enabled: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = addedAt,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("sourceUrl", sourceUrl)
        .put("localPath", localPath)
        .put("format", format.name)
        .put("targetProfileId", targetProfileId)
        .put("enabled", enabled)
        .put("addedAt", addedAt)
        .put("updatedAt", updatedAt)

    companion object {
        fun fromJson(value: JSONObject): CustomRouteRule {
            val addedAt = value.optLong("addedAt", System.currentTimeMillis())
            return CustomRouteRule(
                id = value.getString("id"),
                name = value.optString("name", "自定义规则"),
                sourceUrl = value.optString("sourceUrl"),
                localPath = value.optString("localPath"),
                format = runCatching {
                    RuleSetFormat.valueOf(value.optString("format", RuleSetFormat.BINARY.name))
                }.getOrDefault(RuleSetFormat.BINARY),
                targetProfileId = value.optString("targetProfileId").takeIf { it.isNotBlank() },
                enabled = value.optBoolean("enabled", true),
                addedAt = addedAt,
                updatedAt = value.optLong("updatedAt", addedAt),
            )
        }
    }
}

data class UiSnapshot(
    val initialized: Boolean = false,
    val profiles: List<ProxyProfile> = emptyList(),
    val selectedProfileId: String? = null,
    val settings: AppSettings = AppSettings(),
    val routing: RoutingSettings = RoutingSettings(),
    val customRules: List<CustomRouteRule> = emptyList(),
    val subscriptionName: String = "",
    val subscriptions: List<SubscriptionGroup> = emptyList(),
    val mihomoProfiles: List<MihomoProfileSummary> = emptyList(),
    val selectedMihomoProfileId: String? = null,
    val restartRequired: Boolean = false,
    val dataRecoveryMessage: String? = null,
) {
    val selectedProfile: ProxyProfile?
        get() = selectedProfileId?.let { id -> profiles.firstOrNull { it.id == id } }

    val selectedMihomoProfile: MihomoProfileSummary?
        get() = selectedMihomoProfileId
            ?.let { selected -> mihomoProfiles.firstOrNull { it.id == selected } }
}

data class TrafficSnapshot(
    val uplink: Long = 0,
    val downlink: Long = 0,
)

data class ConfigBuildResult(
    val config: String,
    val nodeName: String,
    val externalMihomo: Boolean = false,
) {
    fun toStartRequest(): StartRequest = StartRequest(
        config = config,
        nodeName = nodeName,
        externalMihomo = externalMihomo,
    )
}

data class StartRequest(
    val config: String,
    val nodeName: String,
    val externalMihomo: Boolean = false,
    val runtimeMode: RuntimeMode = RuntimeMode.VPN,
)

data class ActiveServiceRecord(
    val config: String,
    val nodeName: String,
    val externalMihomo: Boolean,
)
