package io.singbox.compose.data

import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.util.UUID

data class ConfigRuntimeValues(
    val clashApiPort: Int,
    val clashApiSecret: String,
) {
    companion object {
        fun create(excludedProxyPort: Int): ConfigRuntimeValues = ConfigRuntimeValues(
            clashApiPort = ConfigBuilder.findAvailablePort(excludedProxyPort),
            clashApiSecret = UUID.randomUUID().toString(),
        )
    }
}

/**
 * Stable entry point used by existing application code.
 *
 * The returned document is native mihomo YAML. Configuration fields and kernel
 * details stop at this adapter; Compose and ViewModels continue to use the
 * existing models and settings.
 */
object ConfigBuilder {
    fun build(
        profile: ProxyProfile,
        routing: RoutingSettings,
        appSettings: AppSettings = AppSettings(),
        profiles: List<ProxyProfile> = listOf(profile),
        customRules: List<CustomRouteRule> = emptyList(),
    ): String = buildWithRuntime(
        profile = profile,
        routing = routing,
        appSettings = appSettings,
        profiles = profiles,
        customRules = customRules,
        runtimeValues = ConfigRuntimeValues.create(appSettings.proxyPort),
    )

    fun buildWithRuntime(
        profile: ProxyProfile,
        routing: RoutingSettings,
        appSettings: AppSettings = AppSettings(),
        profiles: List<ProxyProfile> = listOf(profile),
        customRules: List<CustomRouteRule> = emptyList(),
        runtimeValues: ConfigRuntimeValues,
    ): String = MihomoConfigGenerator.generate(
        selected = profile,
        routing = routing,
        settings = appSettings,
        profiles = profiles,
        customRules = customRules,
        runtime = runtimeValues,
    )

    fun dnsValidationError(value: String): String? = try {
        normalizeDnsServer(value, throughProxy = false)
        null
    } catch (error: IllegalArgumentException) {
        error.message ?: "DNS 地址格式不正确"
    }

    fun profileNodeTag(profileId: String): String = "node-$profileId"

    internal fun normalizeDnsServer(value: String, throughProxy: Boolean): String {
        val normalized = value.trim().ifBlank { "local" }
        val base = if (normalized.equals("local", ignoreCase = true) ||
            normalized.equals("system", ignoreCase = true)
        ) {
            "system"
        } else {
            val withScheme = if ("://" in normalized) normalized else "udp://$normalized"
            val uri = runCatching { URI(withScheme) }.getOrElse {
                throw IllegalArgumentException("DNS 地址格式不正确：$value")
            }
            val host = uri.host ?: throw IllegalArgumentException("DNS 地址缺少主机：$value")
            val cleanHost = host.removeSurrounding("[", "]")
            val port = uri.port.takeIf { it > 0 }
            when (uri.scheme?.lowercase()) {
                "https" -> buildString {
                    append("https://").append(cleanHost)
                    if (port != null) append(':').append(port)
                    append(uri.rawPath?.ifBlank { "/dns-query" } ?: "/dns-query")
                    uri.rawQuery?.let { append('?').append(it) }
                }
                "tls" -> "tls://$cleanHost" + (port?.let { ":$it" } ?: "")
                "udp" -> "udp://$cleanHost" + (port?.let { ":$it" } ?: "")
                "tcp" -> "tcp://$cleanHost" + (port?.let { ":$it" } ?: "")
                else -> throw IllegalArgumentException("不支持的 DNS 协议：${uri.scheme}")
            }
        }
        return if (throughProxy) "$base#proxy" else base
    }

    internal fun findAvailablePort(excludedPort: Int): Int {
        repeat(16) {
            val candidate = ServerSocket(
                0,
                1,
                InetAddress.getByName("127.0.0.1"),
            ).use { it.localPort }
            if (candidate != excludedPort) return candidate
        }
        error("无法分配本地控制端口")
    }
}

internal object MihomoConfigGenerator {
    private const val RULE_UPDATE_INTERVAL_SECONDS = 7 * 24 * 60 * 60

    fun generate(
        selected: ProxyProfile,
        routing: RoutingSettings,
        settings: AppSettings,
        profiles: List<ProxyProfile>,
        customRules: List<CustomRouteRule>,
        runtime: ConfigRuntimeValues,
    ): String {
        val selectedTag = ConfigBuilder.profileNodeTag(selected.id)
        val mapped = linkedMapOf<String, ProxyProfile>()
        profiles.forEach { profile ->
            if (profile.id in mapped) return@forEach
            if (profile.id == selected.id) {
                MihomoProxyMapper.map(profile, ConfigBuilder.profileNodeTag(profile.id))
                mapped[profile.id] = profile
            } else {
                runCatching {
                    MihomoProxyMapper.map(profile, ConfigBuilder.profileNodeTag(profile.id))
                }.onSuccess { mapped[profile.id] = profile }
            }
        }
        require(selected.id in mapped) { "当前节点不受 mihomo 适配层支持" }

        val proxyNames = buildList {
            add(selectedTag)
            mapped.keys.filterNot { it == selected.id }.forEach {
                add(ConfigBuilder.profileNodeTag(it))
            }
        }
        val proxies = mihomoList(
            *mapped.values.map { MihomoProxyMapper.map(it, ConfigBuilder.profileNodeTag(it.id)) }
                .toTypedArray(),
        )
        val proxyGroups = mihomoList(
            mihomoMap {
                "name" to "proxy"
                "type" to "select"
                "proxies" to mihomoStrings(proxyNames)
            },
        )

        val providers = linkedMapOf<String, MihomoRuleProvider>()
        val rulesMode = routing.mode == RoutingMode.RULES
        if (rulesMode) {
            providers[MihomoRuleCatalog.chinaDomains.name] = MihomoRuleCatalog.chinaDomains
            providers[MihomoRuleCatalog.bilibili.name] = MihomoRuleCatalog.bilibili
            providers[MihomoRuleCatalog.microsoftCn.name] = MihomoRuleCatalog.microsoftCn
            providers[MihomoRuleCatalog.geolocationNotCn.name] =
                MihomoRuleCatalog.geolocationNotCn
            providers[MihomoRuleCatalog.fakeIpCn.name] = MihomoRuleCatalog.fakeIpCn
            providers[MihomoRuleCatalog.fakeIpForeign.name] = MihomoRuleCatalog.fakeIpForeign
            if (routing.bypassLan) {
                providers[MihomoRuleCatalog.privateDomains.name] = MihomoRuleCatalog.privateDomains
            }
            if (routing.blockAds) {
                providers[MihomoRuleCatalog.ads.name] = MihomoRuleCatalog.ads
            }
            if (routing.blockQuic) {
                providers[MihomoRuleCatalog.youtube.name] = MihomoRuleCatalog.youtube
            }
            if (routing.chinaIp) {
                providers[MihomoRuleCatalog.chinaIp.name] = MihomoRuleCatalog.chinaIp
            }
        }

        val rules = mutableListOf<String>()
        if (!settings.ipv6Enabled) rules += "IP-CIDR,::/0,REJECT"
        if (rulesMode && routing.blockAds) {
            rules += "RULE-SET,${MihomoRuleCatalog.ads.name},REJECT"
        }
        if (routing.bypassLan) {
            privateIpv4Routes.forEach { rules += "IP-CIDR,$it,DIRECT,no-resolve" }
            privateIpv6Routes.forEach { rules += "IP-CIDR,$it,DIRECT,no-resolve" }
            localDomainSuffixes.forEach { rules += "DOMAIN-SUFFIX,$it,DIRECT" }
            if (rulesMode) {
                rules += "RULE-SET,${MihomoRuleCatalog.privateDomains.name},DIRECT"
            }
        }
        if (routing.mode != RoutingMode.DIRECT) {
            rules += "IP-CIDR,8.218.1.244/32,DIRECT,no-resolve"
        }
        // mihomo deliberately accepts only TCP/UDP in NETWORK rules. ICMP is
        // forwarded by the native TUN stack, not matched by a proxy policy.

        if (rulesMode) {
            // Explicit domestic exceptions stay ahead of broad custom
            // categories and the foreign fallback.
            if (routing.chinaDomains) {
                rules += "RULE-SET,${MihomoRuleCatalog.microsoftCn.name},DIRECT"
            }
            rules += "RULE-SET,${MihomoRuleCatalog.bilibili.name},DIRECT"
            bilibiliSupplementaryDomains.forEach { rules += "DOMAIN-SUFFIX,$it,DIRECT" }
            if (routing.blockQuic) {
                rules += "AND,((RULE-SET,${MihomoRuleCatalog.youtube.name}),(NETWORK,UDP)," +
                    "(DST-PORT,443)),REJECT"
            }
            customRules.filter { it.enabled }.forEach { rule ->
                val target = RouteTargetResolver.resolve(rule, profiles, selected) ?: selected
                val targetName = if (target.id == selected.id) {
                    "proxy"
                } else {
                    require(target.id in mapped) {
                        "自定义规则“${rule.name}”指向的节点“${target.name}”不受 mihomo 适配层支持"
                    }
                    ConfigBuilder.profileNodeTag(target.id)
                }
                val provider = MihomoRuleCatalog.custom(rule)
                providers[provider.name] = provider
                rules += "RULE-SET,${provider.name},$targetName"
            }
            if (routing.googlePlay) {
                googlePlayDomains.forEach { rules += "DOMAIN-SUFFIX,$it,proxy" }
            }
            rules += "RULE-SET,${MihomoRuleCatalog.geolocationNotCn.name},proxy"
            // Broad location fallbacks stay below explicit and user rules.
            if (routing.chinaDomains) {
                rules += "RULE-SET,${MihomoRuleCatalog.chinaDomains.name},DIRECT"
            }
            if (routing.chinaIp) {
                rules += "RULE-SET,${MihomoRuleCatalog.chinaIp.name},DIRECT"
            }
        }

        val finalTarget = if (routing.mode == RoutingMode.DIRECT) "DIRECT" else "proxy"
        val tunEnabled = settings.runtimeMode == RuntimeMode.VPN
        val root = mihomoMap {
            "mixed-port" to settings.proxyPort
            "allow-lan" to settings.allowLan
            "bind-address" to if (settings.allowLan) {
                AppNetworking.MIXED_PROXY_LAN_HOST
            } else {
                AppNetworking.MIXED_PROXY_HOST
            }
            "mode" to when (routing.mode) {
                RoutingMode.RULES -> "rule"
                RoutingMode.GLOBAL -> "global"
                RoutingMode.DIRECT -> "direct"
            }
            "log-level" to "warning"
            "ipv6" to settings.ipv6Enabled
            "external-controller" to "127.0.0.1:${runtime.clashApiPort}"
            "secret" to runtime.clashApiSecret
            "unified-delay" to true
            "tcp-concurrent" to true
            "geodata-mode" to false
            "geo-auto-update" to false
            "find-process-mode" to "off"
            "profile" to mihomoMap {
                "store-selected" to false
                "store-fake-ip" to tunEnabled
            }
            "sniffer" to buildSniffer()
            "proxies" to proxies
            "proxy-groups" to proxyGroups
            "rules" to mihomoStrings(rules)
            if (providers.isNotEmpty()) {
                "rule-providers" to mihomoMap {
                    providers.values.forEach { provider ->
                        provider.name to buildProvider(provider)
                    }
                }
            }
            "dns" to buildDns(routing, settings, tunEnabled)
            "tun" to mihomoMap {
                "enable" to tunEnabled
                if (tunEnabled) {
                    // The Android adapter replaces this placeholder with the
                    // descriptor returned by VpnService.Builder.establish().
                    "file-descriptor" to 0
                    "stack" to when (settings.tunImplementation) {
                        TunImplementation.GVISOR -> "gvisor"
                        TunImplementation.SYSTEM -> "system"
                        TunImplementation.MIXED -> "mixed"
                        TunImplementation.MIPS -> "mips"
                    }
                    "auto-route" to false
                    "auto-detect-interface" to false
                    "mtu" to 9000
                    "dns-mode" to "disabled"
                    "dns-hijack" to mihomoStrings(listOf("any:53"))
                }
            }
        }
        return root.render()
    }

    private fun buildSniffer(): MihomoYaml.MapValue = mihomoMap {
        "enable" to true
        "force-dns-mapping" to true
        "parse-pure-ip" to true
        "override-destination" to false
        "sniff" to mihomoMap {
            "HTTP" to mihomoMap {
                "ports" to mihomoStrings(listOf("80", "8080-8880"))
                "override-destination" to true
            }
            "TLS" to mihomoMap { "ports" to mihomoStrings(listOf("443", "8443")) }
            "QUIC" to mihomoMap { "ports" to mihomoStrings(listOf("443", "8443")) }
        }
    }

    private fun buildProvider(provider: MihomoRuleProvider): MihomoYaml.MapValue = mihomoMap {
        val isRemote = provider.autoUpdate && provider.sourceUrl != null && provider.format == "mrs"
        "type" to if (isRemote) "http" else "file"
        "behavior" to provider.behavior.value
        "format" to provider.format
        if (isRemote) {
            "url" to requireNotNull(provider.sourceUrl)
            "path" to (provider.localPath ?: "rules/mrs/${provider.assetFileName}")
            "interval" to RULE_UPDATE_INTERVAL_SECONDS
            "proxy" to "proxy"
        } else {
            "path" to (provider.localPath ?: "rules/${provider.assetFileName}")
        }
    }

    private fun buildDns(
        routing: RoutingSettings,
        settings: AppSettings,
        fakeIpEnabled: Boolean,
    ): MihomoYaml.MapValue {
        val direct = ConfigBuilder.normalizeDnsServer(settings.directDns, throughProxy = false)
        val remote = ConfigBuilder.normalizeDnsServer(
            settings.remoteDns,
            throughProxy = routing.mode != RoutingMode.DIRECT,
        )
        val rulesMode = routing.mode == RoutingMode.RULES
        val useFakeIp = fakeIpEnabled && routing.mode != RoutingMode.DIRECT
        return mihomoMap {
            "enable" to true
            "ipv6" to settings.ipv6Enabled
            "enhanced-mode" to if (useFakeIp) "fake-ip" else "redir-host"
            if (useFakeIp) {
                "fake-ip-range" to "198.19.0.0/16"
                if (settings.ipv6Enabled) "fake-ip-range6" to "fc00::/18"
                "fake-ip-filter-mode" to "rule"
                "fake-ip-filter" to mihomoStrings(
                    buildList {
                        if (rulesMode) {
                            add("RULE-SET,${MihomoRuleCatalog.fakeIpCn.name},real-ip")
                            add("RULE-SET,${MihomoRuleCatalog.fakeIpForeign.name},real-ip")
                        }
                    },
                )
            }
            "default-nameserver" to mihomoStrings(listOf("223.5.5.5"))
            "proxy-server-nameserver" to mihomoStrings(listOf("223.5.5.5"))
            "nameserver" to mihomoStrings(
                listOf(if (routing.mode == RoutingMode.DIRECT) direct else remote),
            )
            if (rulesMode || routing.mode == RoutingMode.DIRECT) {
                "nameserver-policy" to mihomoMap {
                    if (routing.mode == RoutingMode.DIRECT || routing.bypassLan) {
                        localDomainSuffixes.forEach { "+.$it" to "system" }
                    }
                    if (rulesMode) {
                        "rule-set:${MihomoRuleCatalog.bilibili.name}" to direct
                        "rule-set:${MihomoRuleCatalog.microsoftCn.name}" to direct
                        "rule-set:${MihomoRuleCatalog.chinaDomains.name}" to direct
                        if (routing.bypassLan) {
                            "rule-set:${MihomoRuleCatalog.privateDomains.name}" to direct
                        }
                        "rule-set:${MihomoRuleCatalog.fakeIpCn.name}" to direct
                        "rule-set:${MihomoRuleCatalog.fakeIpForeign.name}" to remote
                        "rule-set:${MihomoRuleCatalog.geolocationNotCn.name}" to remote
                        val forcedRemote = buildList {
                            addAll(forcedRemoteDnsDomains)
                            if (routing.googlePlay) addAll(googlePlayDomains)
                        }.distinct()
                        forcedRemote.forEach { "+.$it" to remote }
                        "+.${bilibiliSupplementaryDomains.single()}" to direct
                    }
                }
            }
            "cache-max-size" to 8192
            "cache-algorithm" to "arc"
        }
    }

    private val privateIpv4Routes = listOf(
        "0.0.0.0/8",
        "10.0.0.0/8",
        "100.64.0.0/10",
        "127.0.0.0/8",
        "169.254.0.0/16",
        "172.16.0.0/12",
        "192.168.0.0/16",
        "224.0.0.0/4",
    )

    private val privateIpv6Routes = listOf(
        "::1/128",
        "fc00::/7",
        "fe80::/10",
        "ff00::/8",
    )

    private val localDomainSuffixes = listOf(
        "local",
        "localhost",
        "lan",
        "home",
        "home.arpa",
        "corp",
        "internal",
        "intranet",
        "localdomain",
        "mshome.net",
        "private",
        "workgroup",
    )

    private val forcedRemoteDnsDomains = listOf(
        "browserleaks.com",
        "browserleaks.org",
        "api.github.com",
        "github.com",
        "githubusercontent.com",
    )

    private val googlePlayDomains = listOf(
        "googleapis.com",
        "googleapis.cn",
        "android.clients.google.com",
        "play.google.com",
        "dl.google.com",
        "gvt1.com",
        "gvt2.com",
        "ggpht.com",
        "gstatic.com",
        "googleusercontent.com",
    )

    private val bilibiliSupplementaryDomains = listOf("szbdyd.com")
}
