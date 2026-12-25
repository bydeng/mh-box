package io.singbox.compose.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.io.FileOutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

class AppRepository(private val context: Context) {
    private val preferences =
        context.getSharedPreferences("singbox_compose", Context.MODE_PRIVATE)

    fun load(): UiSnapshot = synchronized(STORAGE_LOCK) { loadLocked() }

    private fun loadLocked(): UiSnapshot {
        val recoveryIssues = mutableListOf<String>()
        val profilesLoaded = readJsonArray(KEY_PROFILES, ProxyProfile::fromJson)
        val profiles = profilesLoaded.items
        if (profilesLoaded.invalidCount > 0) {
            recoveryIssues += "已保留可用节点，跳过 ${profilesLoaded.invalidCount} 条损坏节点记录"
        }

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
                .commitDurably()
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
                .commitDurably()
        }
        val tunDefaultPolicyVersion = preferences.getInt(KEY_TUN_DEFAULT_POLICY_VERSION, 0)
        val storedTunImplementation = enumValue(
            preferences.getString(
                KEY_TUN_IMPLEMENTATION,
                AppSettings().tunImplementation.name,
            ),
            AppSettings().tunImplementation,
        )
        val tunImplementation = migrateDefaultTunStack(
            stored = storedTunImplementation,
            policyVersion = tunDefaultPolicyVersion,
        )
        if (tunDefaultPolicyVersion < TUN_DEFAULT_POLICY_VERSION) {
            preferences.edit()
                .putString(KEY_TUN_IMPLEMENTATION, tunImplementation.name)
                .putInt(KEY_TUN_DEFAULT_POLICY_VERSION, TUN_DEFAULT_POLICY_VERSION)
                .commitDurably()
        }
        val settings = AppSettings(
            themeMode = enumValue(
                preferences.getString(KEY_THEME, ThemeMode.SYSTEM.name),
                ThemeMode.SYSTEM,
            ),
            themeStyle = enumValue(
                preferences.getString(KEY_THEME_STYLE, AppThemeStyle.CLASSIC.name),
                AppThemeStyle.CLASSIC,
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
            proxyProviderOverrides = ProxyProviderOverrideCodec.decode(
                preferences.getString(KEY_PROXY_PROVIDER_OVERRIDES, null),
            ),
            runtimeMode = enumValue(
                preferences.getString(KEY_RUNTIME_MODE, RuntimeMode.VPN.name),
                RuntimeMode.VPN,
            ),
            tunImplementation = tunImplementation,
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
        val customRulesLoaded = readJsonArray(KEY_CUSTOM_RULES, CustomRouteRule::fromJson)
        val storedCustomRules = customRulesLoaded.items
        if (customRulesLoaded.invalidCount > 0) {
            recoveryIssues += "已保留可用规则，跳过 ${customRulesLoaded.invalidCount} 条损坏规则记录"
        }
        val customRules = if (customRulesLoaded.invalidCount == 0) {
            reconcileBuiltInRules(storedCustomRules)
        } else {
            recoveryIssues += "规则迁移因损坏记录已延后，原始数据未覆盖"
            storedCustomRules
        }
        val subscriptionsLoaded = readJsonArray(KEY_SUBSCRIPTIONS, SubscriptionGroup::fromJson)
        val subscriptions = subscriptionsLoaded.items
        if (subscriptionsLoaded.invalidCount > 0) {
            recoveryIssues += "已保留可用订阅，跳过 ${subscriptionsLoaded.invalidCount} 条损坏订阅记录"
        }
        val mihomoLoaded = loadMihomoProfileSet()
        val mihomoProfiles = mihomoLoaded.profiles
        recoveryIssues += mihomoLoaded.issues
        val savedMihomoSelection = preferences.getString(KEY_SELECTED_MIHOMO_PROFILE, null)
        val mihomoSelection = savedMihomoSelection
            ?.takeIf { id -> mihomoProfiles.any { it.id == id } }
            ?: mihomoProfiles.firstOrNull()?.id
        if (savedMihomoSelection != mihomoSelection) {
            preferences.edit().putString(KEY_SELECTED_MIHOMO_PROFILE, mihomoSelection).commitDurably()
        }
        val savedSelection = preferences.getString(KEY_SELECTED_PROFILE, null)
        val selection = savedSelection?.takeIf { id -> profiles.any { it.id == id } }
            ?: profiles.firstOrNull()?.id

        if (savedSelection != selection) {
            preferences.edit().putString(KEY_SELECTED_PROFILE, selection).commitDurably()
        }
        val subscriptionName = preferences.getString(KEY_SUBSCRIPTION_NAME, null)
            ?.trim()
            .orEmpty()
            .ifBlank { subscriptions.maxByOrNull { it.updatedAt }?.name.orEmpty() }
            .ifBlank { if (profiles.isNotEmpty()) "当前订阅" else "" }
        return UiSnapshot(
            initialized = true,
            profiles = profiles,
            selectedProfileId = selection,
            settings = settings,
            routing = routing,
            customRules = customRules,
            subscriptionName = subscriptionName,
            subscriptions = subscriptions,
            mihomoProfiles = mihomoProfiles,
            selectedMihomoProfileId = mihomoSelection,
            dataRecoveryMessage = recoveryIssues.distinct().joinToString("；").takeIf(String::isNotBlank),
        )
    }

    fun saveProfiles(profiles: List<ProxyProfile>) {
        val array = JSONArray()
        profiles.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_PROFILES, array.toString()).commitDurably()
    }

    fun saveSelected(id: String?) {
        preferences.edit().putString(KEY_SELECTED_PROFILE, id).commitDurably()
    }

    fun saveSubscriptionName(name: String) {
        preferences.edit().putString(KEY_SUBSCRIPTION_NAME, name).commitDurably()
    }

    fun saveSubscriptions(subscriptions: List<SubscriptionGroup>) {
        val array = JSONArray()
        subscriptions.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_SUBSCRIPTIONS, array.toString()).commitDurably()
    }

    fun saveMihomoProfile(
        summary: MihomoProfileSummary,
        yaml: String,
    ) = synchronized(STORAGE_LOCK) {
        require(validProfileId(summary.id)) { "配置 ID 格式无效" }
        val target = mihomoProfileFile(summary)
        writeTextDurably(target, yaml)
        writeTextDurably(mihomoProfileSidecar(target), summary.toJson().toString())
    }

    /**
     * Writes a profile version, its index entry and the cleanup of superseded
     * versions as one storage-lock transaction.  The index is committed before
     * old versions are pruned, and a slow older download can never replace a
     * version that has already been committed.
     */
    fun upsertMihomoProfile(
        summary: MihomoProfileSummary,
        yaml: String,
        select: Boolean,
    ): MihomoProfileSummary = synchronized(STORAGE_LOCK) {
        require(validProfileId(summary.id)) { "配置 ID 格式无效" }
        val persisted = loadMihomoProfileSet().profiles
        val previous = persisted.firstOrNull { it.id == summary.id }
        val committed = if (
            previous != null &&
            (previous.updatedAt > summary.updatedAt ||
                previous.updatedAt == summary.updatedAt && previous.sha256 != summary.sha256)
        ) {
            previous
        } else {
            saveMihomoProfile(summary, yaml)
            summary
        }
        val profiles = if (previous == null) {
            persisted + committed
        } else {
            persisted.map { if (it.id == committed.id) committed else it }
        }
        val persistedSelection = preferences.getString(KEY_SELECTED_MIHOMO_PROFILE, null)
            ?.takeIf { id -> profiles.any { it.id == id } }
        val selectedId = if (select) {
            committed.id
        } else {
            persistedSelection ?: profiles.firstOrNull()?.id
        }
        commitMihomoProfiles(profiles, selectedId)
        pruneMihomoProfileFiles(profiles)
        committed
    }

    fun loadMihomoProfile(id: String): String? {
        val summary = loadMihomoProfileSet().profiles.firstOrNull { it.id == id }
            ?: return null
        return loadMihomoProfile(summary)
    }

    fun loadMihomoProfile(summary: MihomoProfileSummary): String? = runCatching {
        val target = versionedMihomoProfileFile(summary)
            ?.takeIf(File::isFile)
            ?: legacyMihomoProfileFile(summary.id).takeIf(File::isFile)
            ?: return@runCatching null
        target.readText(Charsets.UTF_8).takeIf(String::isNotBlank)
    }.getOrNull()

    fun deleteMihomoProfileAtomically(
        id: String,
        profiles: List<MihomoProfileSummary>,
        selectedId: String?,
    ) = synchronized(STORAGE_LOCK) {
        removeNodeSelections(id)
        if (validProfileId(id)) {
            mihomoProfilesFolder()
                .listFiles()
                .orEmpty()
                .filter {
                    it.name.startsWith("${safeProfileId(id)}-") &&
                        it.name.endsWith(".meta.json")
                }
                .forEach(File::delete)
        }
        // This is an explicit command to delete only `id`. Any other profile
        // metadata must still be merged with the latest committed set so that
        // a slow update or import cannot be rolled back by the delete's
        // snapshot. A selection of a different profile is likewise preserved.
        val persisted = loadMihomoProfileSet().profiles.filterNot { it.id == id }
        val remaining = mergeMihomoProfileSnapshots(
            persisted = persisted,
            incoming = profiles.filterNot { it.id == id },
        )
        val persistedSelection = preferences.getString(KEY_SELECTED_MIHOMO_PROFILE, null)
            ?.takeIf { selected -> selected != id && remaining.any { it.id == selected } }
        val requestedSelection = selectedId?.takeIf { selected ->
            selected != id && remaining.any { it.id == selected }
        }
        commitMihomoProfiles(
            remaining,
            persistedSelection ?: requestedSelection ?: remaining.firstOrNull()?.id,
        )
        deleteMihomoProfileFiles(id)
        pruneMihomoProfileFiles(remaining)
    }

    fun deleteMihomoProfileFile(id: String) {
        deleteMihomoProfileFiles(id)
    }

    fun saveMihomoProfiles(
        profiles: List<MihomoProfileSummary>,
        selectedId: String?,
    ) = synchronized(STORAGE_LOCK) {
        // Persistence commands are queued from UI snapshots.  A snapshot may
        // have been captured while an import/update or another selection was
        // being committed, so never let an older snapshot remove a newer
        // profile or roll its metadata back.  Only an explicit delete command
        // may remove a profile.
        val persisted = loadMihomoProfileSet().profiles
        val merged = mergeMihomoProfileSnapshots(
            persisted = persisted,
            incoming = profiles,
        )
        val incomingIds = profiles.mapTo(mutableSetOf()) { it.id }
        val requestedSelection = selectedId?.takeIf { id -> merged.any { it.id == id } }
        val persistedSelection = preferences.getString(KEY_SELECTED_MIHOMO_PROFILE, null)
            ?.takeIf { id -> merged.any { it.id == id } }
        // An upsert (import) commits the new profile and its selection before
        // the UI coroutine posts its snapshot command. If that new selection
        // is absent from the queued snapshot, it is newer than the snapshot;
        // do not let the older selection roll it back.
        val selection = if (
            persistedSelection != null &&
            persistedSelection !in incomingIds &&
            requestedSelection != persistedSelection
        ) {
            persistedSelection
        } else {
            requestedSelection ?: persistedSelection
        }
        commitMihomoProfiles(
            merged,
            selection ?: merged.firstOrNull()?.id,
        )
        pruneMihomoProfileFiles(merged)
    }

    private fun commitMihomoProfiles(
        profiles: List<MihomoProfileSummary>,
        selectedId: String?,
    ) {
        val array = JSONArray()
        profiles.forEach { array.put(it.toJson()) }
        preferences.edit()
            .putString(KEY_MIHOMO_PROFILES, array.toString())
            .putString(KEY_SELECTED_MIHOMO_PROFILE, selectedId)
            .commitDurably()
    }

    fun saveSettings(settings: AppSettings) {
        preferences.edit()
            .putString(KEY_THEME, settings.themeMode.name)
            .putString(KEY_THEME_STYLE, settings.themeStyle.name)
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
            .putString(
                KEY_PROXY_PROVIDER_OVERRIDES,
                ProxyProviderOverrideCodec.encode(settings.proxyProviderOverrides),
            )
            .putString(KEY_RUNTIME_MODE, settings.runtimeMode.name)
            .putString(KEY_TUN_IMPLEMENTATION, settings.tunImplementation.name)
            .putBoolean(KEY_IPV6_ENABLED, settings.ipv6Enabled)
            .putString(KEY_NODE_SORT_ORDER, settings.nodeSortOrder.name)
            .commitDurably()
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
            .commitDurably()
    }

    fun saveCustomRules(rules: List<CustomRouteRule>) {
        val array = JSONArray()
        rules.forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_CUSTOM_RULES, array.toString()).commitDurably()
    }

    fun loadBlockedWifiSsids(): Set<String> = readStringSet(KEY_BLOCKED_WIFI)

    @SuppressLint("ApplySharedPref")
    fun issueInternalStartToken(): String = synchronized(STORAGE_LOCK) {
        val token = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_INTERNAL_START_TOKEN, token).commitDurably()
        return@synchronized token
    }

    @SuppressLint("ApplySharedPref")
    fun consumeInternalStartToken(token: String): Boolean = synchronized(STORAGE_LOCK) {
        val valid = token.isNotBlank() &&
            preferences.getString(KEY_INTERNAL_START_TOKEN, null) == token
        if (valid) {
            preferences.edit().remove(KEY_INTERNAL_START_TOKEN).commitDurably()
        }
        return@synchronized valid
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
            .commitDurably()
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

    fun activeMihomoProfileId(): String? {
        val active = loadActiveService() ?: return null
        if (!active.externalMihomo) return null
        return active.config
            .takeIf { it.startsWith("@mihomo-profile:") }
            ?.removePrefix("@mihomo-profile:")
            ?.takeIf { it.isNotBlank() }
    }

    fun loadNodeSelections(profileId: String): Map<String, String> {
        if (!validProfileId(profileId)) return emptyMap()
        return NodeSelectionCodec.decode(preferences.getString(KEY_NODE_SELECTIONS, "{}"))
            .get(profileId)
            .orEmpty()
    }

    fun saveNodeSelection(profileId: String, group: String, proxy: String) {
        if (!validProfileId(profileId) || group.isBlank() || proxy.isBlank()) return
        synchronized(STORAGE_LOCK) {
            val all = NodeSelectionCodec.decode(
                preferences.getString(KEY_NODE_SELECTIONS, "{}"),
            ).toMutableMap()
            all[profileId] = all[profileId].orEmpty().toMutableMap().apply {
                put(group, proxy)
            }
            preferences.edit()
                .putString(KEY_NODE_SELECTIONS, NodeSelectionCodec.encode(all))
                .commitDurably()
        }
    }

    private fun removeNodeSelections(profileId: String) {
        val all = NodeSelectionCodec.decode(
            preferences.getString(KEY_NODE_SELECTIONS, "{}"),
        ).toMutableMap()
        if (all.remove(profileId) != null) {
            preferences.edit()
                .putString(KEY_NODE_SELECTIONS, NodeSelectionCodec.encode(all))
                .commitDurably()
        }
    }

    fun clearActiveService() {
        preferences.edit()
            .remove(KEY_ACTIVE_SERVICE_CONFIG)
            .remove(KEY_ACTIVE_SERVICE_NODE)
            .remove(KEY_ACTIVE_SERVICE_EXTERNAL)
            .commitDurably()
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
            writeAssetDurably("rules/mrs/${definition.assetName}", target)
            definition.id to target.absolutePath
        }
        val migrated = BuiltInRuleCatalog.migrate(stored, localPaths)
        val array = JSONArray()
        migrated.forEach { array.put(it.toJson()) }
        preferences.edit()
            .putString(KEY_CUSTOM_RULES, array.toString())
            .putInt(KEY_BUILTIN_RULES_VERSION, BuiltInRuleCatalog.VERSION)
            .remove(KEY_BUILTIN_RULES_INITIALIZED)
            .commitDurably()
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

    private data class MihomoProfileLoad(
        val profiles: List<MihomoProfileSummary>,
        val issues: List<String>,
    )

    private fun <T> readJsonArray(
        key: String,
        parse: (JSONObject) -> T,
    ): DecodedJsonArray<T> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        return ResilientJsonArray.decode(raw, parse)
    }

    private fun loadMihomoProfileSet(): MihomoProfileLoad {
        val issues = mutableListOf<String>()
        val indexed = readJsonArray(KEY_MIHOMO_PROFILES, MihomoProfileSummary::fromJson)
        if (indexed.invalidCount > 0) {
            issues += "已从独立配置文件恢复，跳过 ${indexed.invalidCount} 条损坏配置索引"
        }
        val byId = linkedMapOf<String, MihomoProfileSummary>()
        indexed.items.forEach { summary ->
            if (!validProfileId(summary.id)) {
                issues += "发现 ID 非法的配置索引，已保留原数据并跳过"
                return@forEach
            }
            if (byId.putIfAbsent(summary.id, summary) != null) {
                issues += "发现重复配置索引 ${summary.id.take(12)}，已保留第一条"
            }
        }

        val unavailable = byId.values.filter { summary ->
            versionedMihomoProfileFile(summary)?.isFile != true &&
                !legacyMihomoProfileFile(summary.id).isFile
        }
        unavailable.forEach { byId.remove(it.id) }
        if (unavailable.isNotEmpty()) {
            issues += "${unavailable.size} 条配置正文缺失，原索引已保留"
        }

        val folder = mihomoProfilesFolder()
        var recovered = 0
        val sidecarFiles = folder.listFiles().orEmpty()
            .filter { it.isFile && it.name.endsWith(".meta.json") }
        val damagedSidecars = sidecarFiles.count { sidecar ->
            runCatching {
                MihomoProfileSummary.fromJson(JSONObject(sidecar.readText(Charsets.UTF_8)))
            }.isFailure
        }
        if (damagedSidecars > 0) {
            issues += "发现 $damagedSidecars 个损坏的配置恢复元数据，原文件已保留"
        }
        sidecarFiles
            .mapNotNull { sidecar ->
                runCatching {
                    MihomoProfileSummary.fromJson(JSONObject(sidecar.readText(Charsets.UTF_8)))
                }.getOrNull()?.let { summary -> summary to sidecar }
            }
            .sortedByDescending { (summary, _) ->
                maxOf(summary.updatedAt, summary.addedAt)
            }
            .forEach { (summary, sidecar) ->
                if (!validProfileId(summary.id)) {
                    issues += "发现损坏的配置恢复元数据 ${sidecar.name}"
                    return@forEach
                }
                if (versionedMihomoProfileFile(summary)?.isFile == true) {
                    val indexed = byId[summary.id]
                    // A newer sidecar is written before the index commit.  If
                    // the process dies in that window, recover the new version
                    // rather than silently keeping the older indexed one.
                    if (indexed == null || summary.updatedAt > indexed.updatedAt) {
                        byId[summary.id] = summary
                        recovered++
                    }
                } else {
                    if (summary.id !in byId) {
                        issues += "配置 ${summary.id.take(12)} 的恢复元数据缺少正文"
                    }
                }
            }
        if (recovered > 0) {
            issues += "已从 sidecar 恢复 $recovered 条“正文已写、索引未写”的配置"
        }
        val unindexedYaml = folder.listFiles().orEmpty().count { file ->
            file.isFile && file.name.endsWith(".yaml") &&
                !file.name.endsWith(".part") &&
                byId.values.none { summary ->
                    file == versionedMihomoProfileFile(summary) ||
                        file == legacyMihomoProfileFile(summary.id)
                }
        }
        if (unindexedYaml > 0) {
            issues += "发现 $unindexedYaml 个无索引 YAML 文件，已原样保留未删除"
        }
        return MihomoProfileLoad(
            profiles = byId.values.toList(),
            issues = issues,
        )
    }

    private fun mihomoProfilesFolder(): File =
        File(context.filesDir, "mihomo-profiles").apply { mkdirs() }

    private fun safeProfileId(id: String): String =
        MihomoProfileStorage.safeId(id)

    private fun validProfileId(id: String): Boolean =
        MihomoProfileStorage.isValidId(id)

    private fun mihomoProfileFile(summary: MihomoProfileSummary): File {
        return File(
            mihomoProfilesFolder(),
            MihomoProfileStorage.versionedFileName(summary),
        )
    }

    private fun versionedMihomoProfileFile(summary: MihomoProfileSummary): File? =
        runCatching { mihomoProfileFile(summary) }.getOrNull()

    private fun legacyMihomoProfileFile(id: String): File {
        return File(mihomoProfilesFolder(), MihomoProfileStorage.legacyFileName(id))
    }

    private fun mihomoProfileSidecar(yaml: File): File =
        File(yaml.parentFile, MihomoProfileStorage.sidecarName(yaml.name))

    private fun deleteMihomoProfileFiles(id: String) {
        if (!validProfileId(id)) return
        val safe = safeProfileId(id)
        mihomoProfilesFolder().listFiles().orEmpty()
            .filter { file ->
                file.name == "$safe.yaml" ||
                    file.name.startsWith("$safe-") &&
                    (file.name.endsWith(".yaml") || file.name.endsWith(".meta.json"))
            }
            .forEach { runCatching { it.delete() } }
    }

    private fun pruneMihomoProfileFiles(profiles: List<MihomoProfileSummary>) {
        val keep = profiles.mapNotNull { summary ->
            runCatching { mihomoProfileFile(summary).name }.getOrNull()
        }.toSet()
        val referencedIds = profiles.mapTo(mutableSetOf()) { safeProfileId(it.id) }
        mihomoProfilesFolder().listFiles().orEmpty()
            .filter { file ->
                file.isFile &&
                    file.name.endsWith(".yaml") &&
                    file.name.contains('-') &&
                    referencedIds.any { file.name.startsWith("$it-") } &&
                    file.name !in keep
            }
            .forEach { old ->
                runCatching { old.delete() }
                runCatching { mihomoProfileSidecar(old).delete() }
            }
    }

    private fun writeTextDurably(target: File, text: String) {
        val parent = target.parentFile ?: error("目标目录无效")
        parent.mkdirs()
        val temporary = File(parent, "${target.name}.${System.nanoTime()}.part")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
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
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun writeAssetDurably(assetPath: String, target: File) {
        val parent = target.parentFile ?: error("目标目录无效")
        parent.mkdirs()
        val temporary = File(parent, "${target.name}.${System.nanoTime()}.part")
        try {
            context.assets.open(assetPath).use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.flush()
                    output.fd.sync()
                }
            }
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
            }
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun SharedPreferences.Editor.commitDurably() {
        check(commit()) { "SharedPreferences 持久化失败" }
    }

    private companion object {
        val STORAGE_LOCK = Any()
        const val KEY_PROFILES = "profiles"
        const val KEY_SELECTED_PROFILE = "selected_profile"
        const val KEY_SUBSCRIPTION_NAME = "subscription_name"
        const val KEY_SUBSCRIPTIONS = "subscriptions"
        const val KEY_MIHOMO_PROFILES = "mihomo_profiles"
        const val KEY_SELECTED_MIHOMO_PROFILE = "selected_mihomo_profile"
        const val KEY_THEME = "theme"
        const val KEY_THEME_STYLE = "theme_style"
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
        const val KEY_PROXY_PROVIDER_OVERRIDES = "proxy_provider_overrides"
        const val KEY_RUNTIME_MODE = "runtime_mode"
        const val KEY_TUN_IMPLEMENTATION = "tun_implementation"
        const val KEY_TUN_DEFAULT_POLICY_VERSION = "tun_default_policy_version"
        const val TUN_DEFAULT_POLICY_VERSION = 1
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
        const val KEY_NODE_SELECTIONS = "node_selections"
    }
}

internal fun migrateDefaultTunStack(
    stored: TunImplementation,
    policyVersion: Int,
): TunImplementation = if (
    policyVersion < 1 &&
    stored == TunImplementation.GVISOR
) {
    TunImplementation.MIPS
} else {
    stored
}

/**
 * Merges a UI persistence snapshot into the already committed profile list.
 * Profiles are never removed here (deletes use their own command), and an
 * incoming older version of an existing id cannot replace a newer one.
 */
internal fun mergeMihomoProfileSnapshots(
    persisted: List<MihomoProfileSummary>,
    incoming: List<MihomoProfileSummary>,
): List<MihomoProfileSummary> {
    val currentById = persisted.associateBy { it.id }
    val incomingIds = incoming.mapTo(mutableSetOf()) { it.id }
    val merged = LinkedHashMap<String, MihomoProfileSummary>(incoming.size + persisted.size)
    incoming.forEach { candidate ->
        val current = currentById[candidate.id]
        merged[candidate.id] = if (
            current != null &&
            (current.updatedAt > candidate.updatedAt ||
                current.updatedAt == candidate.updatedAt && current.sha256 != candidate.sha256)
        ) {
            current
        } else {
            candidate
        }
    }
    persisted.forEach { current ->
        if (current.id !in incomingIds) merged[current.id] = current
    }
    return merged.values.toList()
}
