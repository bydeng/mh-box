package io.singbox.compose.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.singbox.compose.data.AppNetworking
import io.singbox.compose.data.AppPersistenceCommand
import io.singbox.compose.data.AppRepository
import io.singbox.compose.data.AppSettings
import io.singbox.compose.data.ConfigBuilder
import io.singbox.compose.data.DnsDefaults
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.MihomoProfileImporter
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.SerialActor
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.applyPersistence
import io.singbox.compose.core.MihomoNative
import io.singbox.compose.core.MihomoAssets
import io.singbox.compose.data.ConfigRuntimeValues
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val stateLock = Any()
    private val mutableSnapshot = MutableStateFlow(UiSnapshot())
    val snapshot = mutableSnapshot.asStateFlow()
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val persistence = SerialActor<AppPersistenceCommand>(
        scope = persistenceScope,
        onError = { error ->
            Log.e(TAG, "Persist state failed", error)
            synchronized(stateLock) {
                mutableSnapshot.value = mutableSnapshot.value.copy(
                    dataRecoveryMessage = "保存失败，原数据未确认写入：${error.message ?: "存储错误"}",
                )
            }
        },
        handler = { command -> repository.applyPersistence(command) },
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = repository.load()
            synchronized(stateLock) {
                mutableSnapshot.value = loaded
            }
        }
    }

    suspend fun importMihomoProfile(draft: MihomoProfileDraft): MihomoProfileSummary {
        val url = draft.url.trim()
        require(url.startsWith("https://")) { "完整 mihomo 配置必须使用 HTTPS 链接" }
        val yaml = MihomoProfileImporter.download(url)
        val snapshot = mutableSnapshot.value
        validateImportedMihomo(
            yaml,
            snapshot.settings.copy(dnsOverrideEnabled = false),
        )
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
        val committed = withContext(Dispatchers.IO) {
            repository.upsertMihomoProfile(summary, yaml, select = true)
        }
        mutate(
            transform = { current ->
                current.copy(
                    mihomoProfiles = if (current.mihomoProfiles.any { it.id == committed.id }) {
                        current.mihomoProfiles.map { if (it.id == committed.id) committed else it }
                    } else {
                        current.mihomoProfiles + committed
                    },
                    selectedMihomoProfileId = committed.id,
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
        return committed
    }

    suspend fun updateMihomoProfile(id: String): MihomoProfileSummary {
        val existing = mutableSnapshot.value.mihomoProfiles.firstOrNull { it.id == id }
            ?: error("找不到要更新的 mihomo 配置")
        val yaml = MihomoProfileImporter.download(existing.url)
        validateImportedMihomo(
            yaml,
            mutableSnapshot.value.settings.copy(dnsOverrideEnabled = false),
        )
        val updated = existing.copy(
            sha256 = MihomoProfileImporter.sha256(yaml),
            updatedAt = maxOf(System.currentTimeMillis(), existing.updatedAt + 1),
        )
        val committed = withContext(Dispatchers.IO) {
            repository.upsertMihomoProfile(updated, yaml, select = false)
        }
        mutate(
            transform = { current ->
                current.copy(
                    mihomoProfiles = current.mihomoProfiles.map {
                        if (it.id == id) committed else it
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
        return committed
    }

    suspend fun loadMihomoProfileYaml(id: String): String = withContext(Dispatchers.IO) {
        val existing = mutableSnapshot.value.mihomoProfiles.firstOrNull { it.id == id }
            ?: error("找不到要编辑的 mihomo 配置")
        repository.loadMihomoProfile(existing)
            ?: error("已保存的 mihomo 配置不存在，请重新导入或更新")
    }

    suspend fun saveMihomoProfileYaml(
        id: String,
        yaml: String,
    ): MihomoProfileSummary {
        require(yaml.isNotBlank()) { "mihomo 配置不能为空" }
        require(yaml.toByteArray(Charsets.UTF_8).size <= MAX_PROFILE_EDIT_BYTES) {
            "mihomo 配置超过 8 MB 上限"
        }
        val existing = mutableSnapshot.value.mihomoProfiles.firstOrNull { it.id == id }
            ?: error("找不到要保存的 mihomo 配置")
        validateImportedMihomo(
            yaml,
            mutableSnapshot.value.settings.copy(dnsOverrideEnabled = false),
        )
        val updated = existing.copy(
            sha256 = MihomoProfileImporter.sha256(yaml),
            updatedAt = maxOf(System.currentTimeMillis(), existing.updatedAt + 1),
        )
        val committed = withContext(Dispatchers.IO) {
            repository.upsertMihomoProfile(updated, yaml, select = false)
        }
        mutate(
            transform = { current ->
                current.copy(
                    mihomoProfiles = current.mihomoProfiles.map {
                        if (it.id == id) committed else it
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
        return committed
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
                    if (before.mihomoProfiles.any { it.id == id }) {
                        add(
                            AppPersistenceCommand.DeleteMihomoProfile(
                                id = id,
                                profiles = after.mihomoProfiles,
                                selectedId = after.selectedMihomoProfileId,
                            ),
                        )
                    } else {
                        add(
                            AppPersistenceCommand.SaveMihomoProfiles(
                                profiles = after.mihomoProfiles,
                                selectedId = after.selectedMihomoProfileId,
                            ),
                        )
                    }
                }
            },
        )
    }

    fun isActiveMihomoProfile(id: String): Boolean =
        repository.activeMihomoProfileId() == id

    suspend fun awaitPersistence() {
        persistence.awaitIdle()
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
                dnsOverrideJson = settings.dnsOverrideConfig.toKernelJson(),
                overrideProxyProviders = false,
                proxyProviderOverrideJson = "{}",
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

    fun updateTheme(themeMode: io.singbox.compose.data.ThemeMode) {
        updateSettings { it.copy(themeMode = themeMode) }
    }

    fun updateThemeStyle(themeStyle: io.singbox.compose.data.AppThemeStyle) {
        updateSettings { it.copy(themeStyle = themeStyle) }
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

    fun setDnsOverrideConfig(config: io.singbox.compose.data.DnsOverrideSettings) {
        updateSettings { it.copy(dnsOverrideConfig = config) }
    }

    fun setProxyProviderOverrides(overrides: Map<String, String>) {
        val normalized = io.singbox.compose.data.ProxyProviderOverrideCodec
            .normalizedOrThrow(overrides)
        updateSettings { it.copy(proxyProviderOverrides = normalized) }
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

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        mutate(
            transform = { current -> current.copy(settings = transform(current.settings)) },
            commands = { _, after ->
                listOf(AppPersistenceCommand.SaveSettings(after.settings))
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
            if (!before.initialized) return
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
        const val MAX_PROFILE_EDIT_BYTES = 8 * 1024 * 1024
    }
}
