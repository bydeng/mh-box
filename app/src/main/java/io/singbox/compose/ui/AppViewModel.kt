package io.singbox.compose.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.singbox.compose.data.AppNetworking
import io.singbox.compose.data.AppPersistenceCommand
import io.singbox.compose.data.AppRepository
import io.singbox.compose.data.AppSettings
import io.singbox.compose.data.BuiltInRuleUpdater
import io.singbox.compose.data.ConfigBuildResult
import io.singbox.compose.data.ConfigBuilder
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.data.DnsDefaults
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.MihomoProfileImporter
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RoutingSettings
import io.singbox.compose.data.SerialActor
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.SubscriptionMerger
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.applyPersistence
import io.singbox.compose.data.identityKey
import io.singbox.compose.core.MihomoNative
import io.singbox.compose.core.MihomoAssets
import io.singbox.compose.data.ConfigRuntimeValues
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val stateLock = Any()
    private val mutableSnapshot = MutableStateFlow(repository.load())
    val snapshot = mutableSnapshot.asStateFlow()
    private val persistence = SerialActor<AppPersistenceCommand>(
        scope = viewModelScope,
        onError = { error -> Log.e(TAG, "Persist state failed", error) },
        handler = { command -> repository.applyPersistence(command) },
    )

    fun importProfiles(profiles: List<ProxyProfile>, subscription: SubscriptionDraft?) {
        if (profiles.isEmpty()) return
        mutate(
            transform = { current ->
                if (subscription == null) {
                    val existing = current.profiles.mapTo(mutableSetOf()) { it.identityKey() }
                    val additions = profiles
                        .filter { existing.add(it.identityKey()) }
                        .map { it.copy(subscriptionId = null) }
                    val combined = current.profiles + additions
                    val selected = current.selectedProfileId
                        ?: additions.firstOrNull()?.id
                        ?: combined.firstOrNull()?.id
                    current.copy(
                        profiles = combined,
                        selectedProfileId = selected,
                    )
                } else {
                    val merged = SubscriptionMerger.merge(
                        currentProfiles = current.profiles,
                        currentSubscriptions = current.subscriptions,
                        importedProfiles = profiles,
                        draft = subscription,
                        selectedProfileId = current.selectedProfileId,
                    )
                    current.copy(
                        profiles = merged.profiles,
                        selectedProfileId = merged.selectedProfileId,
                        subscriptionName = merged.subscription.name,
                        subscriptions = merged.subscriptions,
                    )
                }
            },
            commands = { _, after ->
                if (subscription == null) {
                    listOf(
                        AppPersistenceCommand.SaveProfilesAndSelected(
                            profiles = after.profiles,
                            selectedId = after.selectedProfileId,
                        ),
                    )
                } else {
                    listOf(
                        AppPersistenceCommand.SaveSubscriptionImport(
                            profiles = after.profiles,
                            selectedId = after.selectedProfileId,
                            subscriptionName = after.subscriptionName,
                            subscriptions = after.subscriptions,
                        ),
                    )
                }
            },
        )
    }

    fun selectProfile(id: String) {
        mutate(
            transform = { it.copy(selectedProfileId = id) },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveSelected(after.selectedProfileId))
            },
        )
    }

    fun deleteProfile(id: String) {
        mutate(
            transform = { current ->
                val profiles = current.profiles.filterNot { it.id == id }
                val selected = current.selectedProfileId
                    ?.takeIf { selectedId -> profiles.any { it.id == selectedId } }
                    ?: profiles.firstOrNull()?.id
                current.copy(profiles = profiles, selectedProfileId = selected)
            },
            commands = { _, after ->
                listOf(
                    AppPersistenceCommand.SaveProfilesAndSelected(
                        profiles = after.profiles,
                        selectedId = after.selectedProfileId,
                    ),
                )
            },
        )
    }

    suspend fun importMihomoProfile(draft: MihomoProfileDraft): MihomoProfileSummary {
        val url = draft.url.trim()
        require(url.startsWith("https://")) { "完整 mihomo 配置必须使用 HTTPS 链接" }
        val yaml = MihomoProfileImporter.download(url)
        val snapshot = mutableSnapshot.value
        validateImportedMihomo(yaml, snapshot.settings)
        val now = System.currentTimeMillis()
        val name = draft.name.trim().ifBlank {
            io.singbox.compose.data.SubscriptionImporter.nameFromUrl(url)
                .ifBlank { "mihomo 配置" }
        }
        val summary = MihomoProfileSummary(
            id = UUID.randomUUID().toString(),
            name = name,
            url = url,
            sha256 = MihomoProfileImporter.sha256(yaml),
            addedAt = now,
        )
        withContext(Dispatchers.IO) {
            repository.saveMihomoProfile(summary, yaml)
        }
        mutate(
            transform = { current ->
                current.copy(
                    mihomoProfiles = current.mihomoProfiles + summary,
                    selectedMihomoProfileId = summary.id,
                    selectedProfileId = null,
                )
            },
            commands = { _, after ->
                listOf(
                    AppPersistenceCommand.SaveMihomoProfiles(
                        profiles = after.mihomoProfiles,
                        selectedId = after.selectedMihomoProfileId,
                    ),
                )
            },
        )
        return summary
    }

    suspend fun updateMihomoProfile(id: String): MihomoProfileSummary {
        val existing = mutableSnapshot.value.mihomoProfiles.firstOrNull { it.id == id }
            ?: error("找不到要更新的 mihomo 配置")
        val yaml = MihomoProfileImporter.download(existing.url)
        validateImportedMihomo(yaml, mutableSnapshot.value.settings)
        val updated = existing.copy(
            sha256 = MihomoProfileImporter.sha256(yaml),
            updatedAt = System.currentTimeMillis(),
        )
        withContext(Dispatchers.IO) {
            repository.saveMihomoProfile(updated, yaml)
        }
        mutate(
            transform = { current ->
                current.copy(
                    mihomoProfiles = current.mihomoProfiles.map {
                        if (it.id == id) updated else it
                    },
                )
            },
            commands = { _, after ->
                listOf(
                    AppPersistenceCommand.SaveMihomoProfiles(
                        profiles = after.mihomoProfiles,
                        selectedId = after.selectedMihomoProfileId,
                    ),
                )
            },
        )
        return updated
    }

    fun selectMihomoProfile(id: String) {
        if (mutableSnapshot.value.mihomoProfiles.none { it.id == id }) return
        mutate(
            transform = {
                it.copy(
                    selectedMihomoProfileId = id,
                    selectedProfileId = null,
                )
            },
            commands = { _, after ->
                listOf(
                    AppPersistenceCommand.SaveMihomoProfiles(
                        profiles = after.mihomoProfiles,
                        selectedId = after.selectedMihomoProfileId,
                    ),
                )
            },
        )
    }

    fun deleteMihomoProfile(id: String) {
        mutate(
            transform = { current ->
                val remaining = current.mihomoProfiles.filterNot { it.id == id }
                current.copy(
                    mihomoProfiles = remaining,
                    selectedMihomoProfileId = current.selectedMihomoProfileId
                        ?.takeIf { it != id }
                        ?: remaining.firstOrNull()?.id,
                )
            },
            commands = { before, after ->
                buildList {
                    add(
                        AppPersistenceCommand.SaveMihomoProfiles(
                            profiles = after.mihomoProfiles,
                            selectedId = after.selectedMihomoProfileId,
                        ),
                    )
                    if (before.mihomoProfiles.any { it.id == id }) {
                        add(AppPersistenceCommand.DeleteMihomoProfileFile(id))
                    }
                }
            },
        )
    }

    private suspend fun validateImportedMihomo(
        yaml: String,
        settings: AppSettings,
    ) {
        val home = withContext(Dispatchers.IO) { MihomoAssets.ensure(getApplication()) }
        // Keep the blocking native call in the ViewModel's supervisor scope so
        // a timeout can release the import dialog even if a third-party
        // provider URL ignores cancellation. The orphaned native call is
        // bounded by mihomo's own download timeout and cannot replace app
        // state when it eventually returns.
        val validation = viewModelScope.async(Dispatchers.IO) {
            val runtime = ConfigRuntimeValues.create(settings.proxyPort)
            MihomoNative.prepareProfile(
                config = yaml,
                home = home.absolutePath,
                // Config parsing does not open the descriptor. A non-zero
                // placeholder validates the VPN-specific native structure; the
                // service replaces it with VpnService.Builder.establish().
                tunFd = 1,
                proxyPort = settings.proxyPort,
                controllerPort = runtime.clashApiPort,
                secret = runtime.clashApiSecret,
                vpnMode = settings.runtimeMode == io.singbox.compose.data.RuntimeMode.VPN,
                allowLan = settings.allowLan,
                ipv6 = settings.ipv6Enabled,
                overrideDns = settings.dnsOverrideEnabled,
                directDns = settings.directDns,
                remoteDns = settings.remoteDns,
                stack = when (settings.tunImplementation) {
                    io.singbox.compose.data.TunImplementation.GVISOR -> "gvisor"
                    io.singbox.compose.data.TunImplementation.SYSTEM -> "system"
                    io.singbox.compose.data.TunImplementation.MIXED -> "mixed"
                    io.singbox.compose.data.TunImplementation.MIPS -> "mips"
                },
            )
        }
        try {
            withTimeout(IMPORT_VALIDATION_TIMEOUT_MS) { validation.await() }
        } catch (timeout: TimeoutCancellationException) {
            validation.cancel()
            throw IllegalStateException(
                "配置校验超时（30 秒）。外部资源可能无法访问，请稍后重试",
                timeout,
            )
        }
    }

    fun updateLatencies(values: Map<String, Int>) {
        if (values.isEmpty()) return
        mutate(
            transform = { current ->
                current.copy(
                    profiles = current.profiles.map { profile ->
                        values[profile.id]?.let { profile.copy(latencyMs = it) } ?: profile
                    },
                )
            },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveProfiles(after.profiles))
            },
        )
    }

    fun setFavorite(id: String, favorite: Boolean) {
        mutate(
            transform = { current ->
                current.copy(
                    profiles = current.profiles.map {
                        if (it.id == id) it.copy(favorite = favorite) else it
                    },
                )
            },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveProfiles(after.profiles))
            },
        )
    }

    fun updateTheme(themeMode: io.singbox.compose.data.ThemeMode) {
        updateSettings { it.copy(themeMode = themeMode) }
    }

    fun markQuickTileRequested() {
        updateSettings { it.copy(quickTileRequested = true) }
    }

    fun setAppProxy(mode: io.singbox.compose.data.AppProxyMode, packages: Set<String>) {
        updateSettings { it.copy(appProxyMode = mode, appPackages = packages) }
    }

    fun confirmAppListAccess() {
        updateSettings { it.copy(appListAccessConfirmed = true) }
    }

    fun setBlockedWifi(networks: Set<String>) {
        updateSettings { it.copy(blockedWifiSsids = networks) }
    }

    fun setDnsSettings(directDns: String, remoteDns: String) {
        val normalizedDirect = directDns.trim().ifBlank { DnsDefaults.DIRECT_DNS }
        val normalizedRemote = remoteDns.trim().ifBlank { DnsDefaults.REMOTE_DNS }
        if (ConfigBuilder.dnsValidationError(normalizedDirect) != null ||
            ConfigBuilder.dnsValidationError(normalizedRemote) != null
        ) {
            return
        }
        updateSettings {
            it.copy(
                directDns = normalizedDirect,
                remoteDns = normalizedRemote,
            )
        }
    }

    fun setDnsOverrideEnabled(enabled: Boolean) {
        updateSettings { it.copy(dnsOverrideEnabled = enabled) }
    }

    fun setRuntimeMode(mode: io.singbox.compose.data.RuntimeMode) {
        updateSettings { it.copy(runtimeMode = mode) }
    }

    fun setTunImplementation(mode: io.singbox.compose.data.TunImplementation) {
        updateSettings { it.copy(tunImplementation = mode) }
    }

    fun setIpv6Enabled(enabled: Boolean) {
        updateSettings { it.copy(ipv6Enabled = enabled) }
    }

    fun setNodeSortOrder(order: NodeSortOrder) {
        updateSettings { it.copy(nodeSortOrder = order) }
    }

    fun setAllowLan(enabled: Boolean) {
        updateSettings { it.copy(allowLan = enabled) }
    }

    fun setProxyPort(port: Int) {
        updateSettings {
            it.copy(
                proxyPort = port.coerceIn(
                    AppNetworking.MIN_PROXY_PORT,
                    AppNetworking.MAX_PROXY_PORT,
                ),
            )
        }
    }

    fun requireConnectionRestart() {
        mutate(
            transform = { current ->
                if (current.restartRequired) current else current.copy(restartRequired = true)
            },
        )
    }

    fun clearConnectionRestart() {
        mutate(
            transform = { current ->
                if (!current.restartRequired) current else current.copy(restartRequired = false)
            },
        )
    }

    fun setRoutingMode(mode: io.singbox.compose.data.RoutingMode) {
        updateRouting { it.copy(mode = mode) }
    }

    fun setBlockQuic(enabled: Boolean) = updateRouting { it.copy(blockQuic = enabled) }

    fun setBypassLan(enabled: Boolean) = updateRouting { it.copy(bypassLan = enabled) }

    fun setBlockAds(enabled: Boolean) = updateRouting { it.copy(blockAds = enabled) }

    fun setGooglePlay(enabled: Boolean) = updateRouting { it.copy(googlePlay = enabled) }

    fun setChinaDomains(enabled: Boolean) = updateRouting { it.copy(chinaDomains = enabled) }

    fun setChinaIp(enabled: Boolean) = updateRouting { it.copy(chinaIp = enabled) }

    fun addCustomRule(rule: CustomRouteRule) {
        mutate(
            transform = { current ->
                current.copy(customRules = current.customRules + rule)
            },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveCustomRules(after.customRules))
            },
        )
    }

    fun deleteCustomRule(id: String) {
        mutate(
            transform = { current ->
                current.copy(customRules = current.customRules.filterNot { it.id == id })
            },
            commands = { before, after ->
                buildList {
                    add(AppPersistenceCommand.SaveCustomRules(after.customRules))
                    before.customRules.firstOrNull { it.id == id }
                        ?.localPath
                        ?.takeIf(String::isNotBlank)
                        ?.let { add(AppPersistenceCommand.DeleteRuleFile(it)) }
                }
            },
        )
    }

    fun setCustomRuleEnabled(id: String, enabled: Boolean) {
        mutate(
            transform = { current ->
                current.copy(
                    customRules = current.customRules.map {
                        if (it.id == id) it.copy(enabled = enabled) else it
                    },
                )
            },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveCustomRules(after.customRules))
            },
        )
    }

    fun replaceCustomRules(updatedRules: List<CustomRouteRule>) {
        if (updatedRules.isEmpty()) return
        mutate(
            transform = { current ->
                val replacements = updatedRules.associateBy { it.id }
                current.copy(
                    customRules = current.customRules.map {
                        replacements[it.id] ?: it
                    },
                )
            },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveCustomRules(after.customRules))
            },
        )
    }

    suspend fun refreshDueBuiltInRules(): Int {
        val updated = BuiltInRuleUpdater.updateDue(
            context = getApplication<Application>(),
            rules = mutableSnapshot.value.customRules,
        )
        if (updated.isEmpty()) return 0
        replaceCustomRules(updated)
        return updated.size
    }

    suspend fun buildConfig(): ConfigBuildResult? = withContext(Dispatchers.IO) {
        val snapshot = mutableSnapshot.value
        val imported = snapshot.selectedMihomoProfile ?: return@withContext null
        val yaml = repository.loadMihomoProfile(imported.id) ?: return@withContext null
        ConfigBuildResult(
            config = yaml,
            nodeName = imported.name,
            externalMihomo = true,
        )
    }

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        mutate(
            transform = { current -> current.copy(settings = transform(current.settings)) },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveSettings(after.settings))
            },
        )
    }

    private fun updateRouting(transform: (RoutingSettings) -> RoutingSettings) {
        mutate(
            transform = { current -> current.copy(routing = transform(current.routing)) },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveRouting(after.routing))
            },
        )
    }

    private fun mutate(
        transform: (UiSnapshot) -> UiSnapshot,
        commands: (before: UiSnapshot, after: UiSnapshot) -> List<AppPersistenceCommand> =
            { _, _ -> emptyList() },
    ) {
        synchronized(stateLock) {
            val before = mutableSnapshot.value
            val after = transform(before)
            if (after == before) return
            mutableSnapshot.value = after
            commands(before, after).forEach { command ->
                if (!persistence.enqueue(command)) {
                    Log.w(TAG, "State persistence queue is closed: ${command::class.simpleName}")
                }
            }
        }
    }

    override fun onCleared() {
        persistence.close()
        super.onCleared()
    }

    private companion object {
        const val TAG = "AppViewModel"
        const val IMPORT_VALIDATION_TIMEOUT_MS = 30_000L
    }
}
