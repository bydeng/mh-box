package io.singbox.compose.data

import android.annotation.SuppressLint
import android.content.Context
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class AppRepository(private val context: Context) {
    private val preferences =
        context.getSharedPreferences("singbox_compose", Context.MODE_PRIVATE)

    fun load(): UiSnapshot {
        val profiles = runCatching {
            val array = JSONArray(preferences.getString(KEY_PROFILES, "[]"))
            buildList {
                for (index in 0 until array.length()) {
                    add(ProxyProfile.fromJson(array.getJSONObject(index)))
                }
            }
        }.getOrDefault(emptyList())

        var storedDirectDns = preferences.getString(KEY_DIRECT_DNS, null)
        var storedRemoteDns = preferences.getString(KEY_REMOTE_DNS, null)
        val dnsPolicyVersion = preferences.getInt(KEY_DNS_POLICY_VERSION, 0)
        if (dnsPolicyVersion < DnsDefaults.POLICY_VERSION) {
            // The DNS and FakeIP policy changed together. Drop stale DNS/FakeIP
            // mappings so the old 198.18.0.0/15 range cannot be reused.
            CacheManager.clear(context)
        }
        if (dnsPolicyVersion < DnsDefaults.POLICY_VERSION &&
            storedDirectDns == DnsDefaults.LEGACY_DIRECT_DNS &&
            storedRemoteDns == DnsDefaults.LEGACY_REMOTE_DNS
        ) {
            storedDirectDns = DnsDefaults.DIRECT_DNS
            storedRemoteDns = DnsDefaults.REMOTE_DNS
        }
        if (dnsPolicyVersion < DnsDefaults.POLICY_VERSION) {
            preferences.edit()
                .putString(KEY_DIRECT_DNS, storedDirectDns ?: DnsDefaults.DIRECT_DNS)
                .putString(KEY_REMOTE_DNS, storedRemoteDns ?: DnsDefaults.REMOTE_DNS)
                .putInt(KEY_DNS_POLICY_VERSION, DnsDefaults.POLICY_VERSION)
                .apply()
        }
        var appProxyMode = enumValue(
            preferences.getString(KEY_APP_PROXY_MODE, AppProxyMode.INCLUDE.name),
            AppProxyMode.INCLUDE,
        )
        var appPackages = readStringSet(KEY_APP_PACKAGES)
        val appProxyPolicyVersion = preferences.getInt(KEY_APP_PROXY_POLICY_VERSION, 0)
        if (appProxyPolicyVersion < ProxyAppDefaults.POLICY_VERSION) {
            if (
                appPackages.isEmpty() &&
                (appProxyMode == AppProxyMode.ALL || appProxyMode == AppProxyMode.INCLUDE)
            ) {
                appProxyMode = AppProxyMode.INCLUDE
                appPackages = ProxyAppDefaults.resolveInstalledDefaults(context)
            }
            preferences.edit()
                .putString(KEY_APP_PROXY_MODE, appProxyMode.name)
                .putString(KEY_APP_PACKAGES, JSONArray(appPackages.toList()).toString())
                .putInt(KEY_APP_PROXY_POLICY_VERSION, ProxyAppDefaults.POLICY_VERSION)
                .apply()
        }
        val settings = AppSettings(
            themeMode = enumValue(
                preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name),
                ThemeMode.SYSTEM,
            ),
            quickTileRequested = preferences.getBoolean(KEY_QUICK_TILE_REQUESTED, false),
            allowLan = preferences.getBoolean(KEY_ALLOW_LAN, false),
            proxyPort = preferences.getInt(KEY_PROXY_PORT, AppNetworking.DEFAULT_MIXED_PROXY_PORT)
                .takeIf { it in AppNetworking.MIN_PROXY_PORT..AppNetworking.MAX_PROXY_PORT }
                ?: AppNetworking.DEFAULT_MIXED_PROXY_PORT,
            appProxyMode = appProxyMode,
            appPackages = appPackages,
            appListAccessConfirmed = preferences.getBoolean(KEY_APP_LIST_ACCESS_CONFIRMED, false),
            blockedWifiSsids = readStringSet(KEY_BLOCKED_WIFI),
            directDns = storedDirectDns ?: DnsDefaults.DIRECT_DNS,
            remoteDns = storedRemoteDns ?: DnsDefaults.REMOTE_DNS,
            dnsOverrideEnabled = preferences.getBoolean(KEY_DNS_OVERRIDE_ENABLED, false),
            dnsOverrideConfig = DnsOverrideSettings.fromJson(
                runCatching {
                    preferences.getString(KEY_DNS_OVERRIDE_CONFIG, null)
                        ?.let(::JSONObject)
                }.getOrNull(),
            ),
            runtimeMode = enumValue(
                preferences.getString(KEY_RUNTIME_MODE, RuntimeMode.VPN.name),
                RuntimeMode.VPN,
            ),
            tunImplementation = enumValue(
                preferences.getString(
                    KEY_TUN_IMPLEMENTATION,
                    TunImplementation.GVISOR.name,
                ),
                TunImplementation.GVISOR,
            ),
            ipv6Enabled = preferences.getBoolean(KEY_IPV6_ENABLED, false),
            nodeSortOrder = enumValue(
                preferences.getString(KEY_NODE_SORT_ORDER, NodeSortOrder.LATENCY.name),
                NodeSortOrder.LATENCY,
            ),
        )
        val routing = RoutingSettings(
            mode = enumValue(
                preferences.getString(KEY_ROUTING_MODE, RoutingMode.RULES.name),
                RoutingMode.RULES,
            ),
            bypassLan = preferences.getBoolean(KEY_BYPASS_LAN, true),
            blockQuic = preferences.getBoolean(KEY_BLOCK_QUIC, true),
            blockAds = preferences.getBoolean(KEY_BLOCK_ADS, true),
            googlePlay = preferences.getBoolean(KEY_GOOGLE_PLAY, true),
            chinaDomains = preferences.getBoolean(KEY_CHINA_DOMAINS, true),
            chinaIp = preferences.getBoolean(KEY_CHINA_IP, true),
        )
        val storedCustomRules = runCatching {
            val array = JSONArray(preferences.getString(KEY_CUSTOM_RULES, "[]"))
            buildList {
                for (index in 0 until array.length()) {
                    add(CustomRouteRule.fromJson(array.getJSONObject(index)))
                }
            }
        }.getOrDefault(emptyList())
        val customRules = reconcileBuiltInRules(storedCustomRules)
        val subscriptions = runCatching {
            val array = JSONArray(preferences.getString(KEY_SUBSCRIPTIONS, "[]"))
            buildList {
                for (index in 0 until array.length()) {
                    add(SubscriptionGroup.fromJson(array.getJSONObject(index)))
                }
            }
        }.getOrDefault(emptyList())
        val mihomoProfiles = runCatching {
            val array = JSONArray(preferences.getString(KEY_MIHOMO_PROFILES, "[]"))
            buildList {
                for (index in 0 until array.length()) {
                    val summary = MihomoProfileSummary.fromJson(array.getJSONObject(index))
                    if (mihomoProfileFile(summary.id).isFile) add(summary)
                }
            }
        }.getOrDefault(emptyList())
        val savedMihomoSelection = preferences.getString(KEY_SELECTED_MIHOMO_PROFILE, null)
        val mihomoSelection = savedMihomoSelection
            ?.takeIf { id -> mihomoProfiles.any { it.id == id } }
            ?: mihomoProfiles.firstOrNull()?.id
        if (savedMihomoSelection != mihomoSelection) {
            preferences.edit().putString(KEY_SELECTED_MIHOMO_PROFILE, mihomoSelection).apply()
        }
        val savedSelection = preferences.getString(KEY_SELECTED_PROFILE, null)
        val selection = savedSelection?.takeIf { id -> profiles.any { it.id == id } }
            ?: profiles.firstOrNull()?.id

        if (savedSelection != selection) {
            preferences.edit().putString(KEY_SELECTED_PROFILE, selection).apply()
        }
        val subscriptionName = preferences.getString(KEY_SUBSCRIPTION_NAME, null)
            ?.trim()
            .orEmpty()
            .ifBlank { subscriptions.maxByOrNull { it.updatedAt }?.name.orEmpty() }
            .ifBlank { if (profiles.isNotEmpty()) "当前订阅" else "" }
        return UiSnapshot(
            profiles = profiles,
            selectedProfileId = selection,
            settings = settings,
            routing = routing,
            customRules = customRules,
            subscriptionName = subscriptionName,
            subscriptions = subscriptions,
            mihomoProfiles = mihomoProfiles,
            selectedMihomoProfileId = mihomoSelection,
        )
    }

    fun saveProfiles(profiles: List<ProxyProfile>) {
        val array = JSONArray()
        profiles.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_PROFILES, array.toString()).apply()
    }

    fun saveSelected(id: String?) {
        preferences.edit().putString(KEY_SELECTED_PROFILE, id).apply()
    }

    fun saveSubscriptionName(name: String) {
        preferences.edit().putString(KEY_SUBSCRIPTION_NAME, name).apply()
    }

    fun saveSubscriptions(subscriptions: List<SubscriptionGroup>) {
        val array = JSONArray()
        subscriptions.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_SUBSCRIPTIONS, array.toString()).apply()
    }

    fun saveMihomoProfile(
        summary: MihomoProfileSummary,
        yaml: String,
    ) {
        val folder = File(context.filesDir, "mihomo-profiles").apply { mkdirs() }
        val safeId = summary.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val target = File(folder, "$safeId.yaml")
        val temporary = File(folder, "$safeId.yaml.part")
        temporary.writeText(yaml, Charsets.UTF_8)
        try {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    fun loadMihomoProfile(id: String): String? = runCatching {
        mihomoProfileFile(id).readText(Charsets.UTF_8).takeIf(String::isNotBlank)
    }.getOrNull()

    fun deleteMihomoProfileFile(id: String) {
        val safe = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        File(context.filesDir, "mihomo-profiles/$safe.yaml").delete()
    }

    fun saveMihomoProfiles(
        profiles: List<MihomoProfileSummary>,
        selectedId: String?,
    ) {
        val array = JSONArray()
        profiles.forEach { array.put(it.toJson()) }
        preferences.edit()
            .putString(KEY_MIHOMO_PROFILES, array.toString())
            .putString(KEY_SELECTED_MIHOMO_PROFILE, selectedId)
            .apply()
    }

    fun saveSettings(settings: AppSettings) {
        preferences.edit()
            .putString(KEY_THEME, settings.themeMode.name)
            .putBoolean(KEY_QUICK_TILE_REQUESTED, settings.quickTileRequested)
            .putBoolean(KEY_ALLOW_LAN, settings.allowLan)
            .putInt(KEY_PROXY_PORT, settings.proxyPort)
            .putString(KEY_APP_PROXY_MODE, settings.appProxyMode.name)
            .putString(KEY_APP_PACKAGES, JSONArray(settings.appPackages.toList()).toString())
            .putBoolean(KEY_APP_LIST_ACCESS_CONFIRMED, settings.appListAccessConfirmed)
            .putString(KEY_BLOCKED_WIFI, JSONArray(settings.blockedWifiSsids.toList()).toString())
            .putString(KEY_DIRECT_DNS, settings.directDns)
            .putString(KEY_REMOTE_DNS, settings.remoteDns)
            .putBoolean(KEY_DNS_OVERRIDE_ENABLED, settings.dnsOverrideEnabled)
            .putString(KEY_DNS_OVERRIDE_CONFIG, settings.dnsOverrideConfig.toJson().toString())
            .putString(KEY_RUNTIME_MODE, settings.runtimeMode.name)
            .putString(KEY_TUN_IMPLEMENTATION, settings.tunImplementation.name)
            .putBoolean(KEY_IPV6_ENABLED, settings.ipv6Enabled)
            .putString(KEY_NODE_SORT_ORDER, settings.nodeSortOrder.name)
            .apply()
    }

    fun saveRouting(routing: RoutingSettings) {
        preferences.edit()
            .putString(KEY_ROUTING_MODE, routing.mode.name)
            .putBoolean(KEY_BYPASS_LAN, routing.bypassLan)
            .putBoolean(KEY_BLOCK_QUIC, routing.blockQuic)
            .putBoolean(KEY_BLOCK_ADS, routing.blockAds)
            .putBoolean(KEY_GOOGLE_PLAY, routing.googlePlay)
            .putBoolean(KEY_CHINA_DOMAINS, routing.chinaDomains)
            .putBoolean(KEY_CHINA_IP, routing.chinaIp)
            .apply()
    }

    fun saveCustomRules(rules: List<CustomRouteRule>) {
        val array = JSONArray()
        rules.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_CUSTOM_RULES, array.toString()).apply()
    }

    fun loadBlockedWifiSsids(): Set<String> = readStringSet(KEY_BLOCKED_WIFI)

    @SuppressLint("ApplySharedPref")
    fun issueInternalStartToken(): String {
        val token = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_INTERNAL_START_TOKEN, token).commit()
        return token
    }

    @SuppressLint("ApplySharedPref")
    fun consumeInternalStartToken(token: String): Boolean {
        val valid = token.isNotBlank() &&
            preferences.getString(KEY_INTERNAL_START_TOKEN, null) == token
        if (valid) {
            preferences.edit().remove(KEY_INTERNAL_START_TOKEN).commit()
        }
        return valid
    }

    fun saveActiveService(
        config: String,
        nodeName: String,
        externalMihomo: Boolean = false,
    ) {
        preferences.edit()
            .putString(KEY_ACTIVE_SERVICE_CONFIG, config)
            .putString(KEY_ACTIVE_SERVICE_NODE, nodeName)
            .putBoolean(KEY_ACTIVE_SERVICE_EXTERNAL, externalMihomo)
            .apply()
    }

    fun loadActiveService(): ActiveServiceRecord? {
        val config = preferences.getString(KEY_ACTIVE_SERVICE_CONFIG, null)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val nodeName = preferences.getString(KEY_ACTIVE_SERVICE_NODE, "").orEmpty()
        return ActiveServiceRecord(
            config = config,
            nodeName = nodeName,
            externalMihomo = preferences.getBoolean(KEY_ACTIVE_SERVICE_EXTERNAL, false),
        )
    }

    fun clearActiveService() {
        preferences.edit()
            .remove(KEY_ACTIVE_SERVICE_CONFIG)
            .remove(KEY_ACTIVE_SERVICE_NODE)
            .remove(KEY_ACTIVE_SERVICE_EXTERNAL)
            .apply()
    }

    private fun reconcileBuiltInRules(
        stored: List<CustomRouteRule>,
    ): List<CustomRouteRule> {
        val installedVersion = preferences.getInt(KEY_BUILTIN_RULES_VERSION, 0)
        if (installedVersion >= BuiltInRuleCatalog.VERSION) return stored
        stored.filter(BuiltInRuleCatalog::isRetired).forEach { rule ->
            runCatching { File(rule.localPath).delete() }
        }
        val folder = File(context.filesDir, "rules/custom").apply { mkdirs() }
        val localPaths = BuiltInRuleCatalog.definitions.associate { definition ->
            val target = File(folder, "${definition.id}.mrs")
            context.assets.open("rules/mrs/${definition.assetName}").use { input ->
                target.outputStream().use(input::copyTo)
            }
            definition.id to target.absolutePath
        }
        val migrated = BuiltInRuleCatalog.migrate(stored, localPaths)
        val array = JSONArray()
        migrated.forEach { array.put(it.toJson()) }
        preferences.edit()
            .putString(KEY_CUSTOM_RULES, array.toString())
            .putInt(KEY_BUILTIN_RULES_VERSION, BuiltInRuleCatalog.VERSION)
            .remove(KEY_BUILTIN_RULES_INITIALIZED)
            .apply()
        return migrated
    }

    private inline fun <reified T : Enum<T>> enumValue(name: String?, fallback: T): T =
        runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(fallback)

    private fun readStringSet(key: String): Set<String> = runCatching {
        val array = JSONArray(preferences.getString(key, "[]"))
        buildSet {
            for (index in 0 until array.length()) {
                add(array.getString(index))
            }
        }
    }.getOrDefault(emptySet())

    private fun mihomoProfileFile(id: String): File {
        val safe = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "mihomo-profiles/$safe.yaml")
    }

    private companion object {
        const val KEY_PROFILES = "profiles"
        const val KEY_SELECTED_PROFILE = "selected_profile"
        const val KEY_SUBSCRIPTION_NAME = "subscription_name"
        const val KEY_SUBSCRIPTIONS = "subscriptions"
        const val KEY_MIHOMO_PROFILES = "mihomo_profiles"
        const val KEY_SELECTED_MIHOMO_PROFILE = "selected_mihomo_profile"
        const val KEY_THEME = "theme"
        const val KEY_QUICK_TILE_REQUESTED = "quick_tile_requested"
        const val KEY_ALLOW_LAN = "allow_lan"
        const val KEY_PROXY_PORT = "proxy_port"
        const val KEY_APP_PROXY_MODE = "app_proxy_mode"
        const val KEY_APP_PACKAGES = "app_packages"
        const val KEY_APP_PROXY_POLICY_VERSION = "app_proxy_policy_version"
        const val KEY_APP_LIST_ACCESS_CONFIRMED = "app_list_access_confirmed"
        const val KEY_BLOCKED_WIFI = "blocked_wifi"
        const val KEY_DIRECT_DNS = "direct_dns"
        const val KEY_REMOTE_DNS = "remote_dns"
        const val KEY_DNS_POLICY_VERSION = "dns_policy_version"
        const val KEY_DNS_OVERRIDE_ENABLED = "dns_override_enabled"
        const val KEY_DNS_OVERRIDE_CONFIG = "dns_override_config"
        const val KEY_RUNTIME_MODE = "runtime_mode"
        const val KEY_TUN_IMPLEMENTATION = "tun_implementation"
        const val KEY_IPV6_ENABLED = "ipv6_enabled"
        const val KEY_NODE_SORT_ORDER = "node_sort_order"
        const val KEY_ROUTING_MODE = "routing_mode"
        const val KEY_BYPASS_LAN = "bypass_lan"
        const val KEY_BLOCK_QUIC = "block_quic"
        const val KEY_BLOCK_ADS = "block_ads"
        const val KEY_GOOGLE_PLAY = "google_play"
        const val KEY_CHINA_DOMAINS = "china_domains"
        const val KEY_CHINA_IP = "china_ip"
        const val KEY_CUSTOM_RULES = "custom_rules"
        const val KEY_BUILTIN_RULES_INITIALIZED = "builtin_rules_initialized"
        const val KEY_BUILTIN_RULES_VERSION = "builtin_rules_version"
        const val KEY_INTERNAL_START_TOKEN = "internal_start_token"
        const val KEY_ACTIVE_SERVICE_CONFIG = "active_service_config"
        const val KEY_ACTIVE_SERVICE_NODE = "active_service_node"
        const val KEY_ACTIVE_SERVICE_EXTERNAL = "active_service_external"
    }
}
