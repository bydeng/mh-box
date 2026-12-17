package io.singbox.compose

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.QuickToggleTileService
import io.singbox.compose.core.ServiceController
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.AppRepository
import io.singbox.compose.data.ConfigBuildResult
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.StartRequest
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.SubscriptionGroup
import io.singbox.compose.data.SubscriptionImporter
import io.singbox.compose.ui.AppViewModel
import io.singbox.compose.ui.AppUiActions
import io.singbox.compose.ui.MorandiTheme
import io.singbox.compose.ui.SingBoxApp
import io.singbox.compose.ui.flclash.FlClashMainScreen
import io.singbox.compose.ui.flclash.FlClashTheme
import io.singbox.compose.ui.flclash.UiStyleMode
import io.singbox.compose.ui.flclash.UiStyleModeStore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AppViewModel>()
    private var pendingStart: StartRequest? = null
    private var configBuildInFlight = false
    private var openNodesRequested by mutableStateOf(false)
    private var subscriptionUpdateInFlight by mutableStateOf(false)

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val request = pendingStart
        pendingStart = null
        if (result.resultCode == Activity.RESULT_OK && request != null) {
            ServiceController.start(this, request.config, request.nodeName, request.externalMihomo)
            viewModel.clearConnectionRestart()
        } else {
            ConnectionStateBus.setError("需要允许 VPN 权限才能开始连接")
        }
    }

    private val runtimePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermission()
        openNodesRequested =
            intent?.getBooleanExtra(ServiceController.EXTRA_OPEN_NODES, false) == true

        setContent {
            val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
            val connection by ConnectionStateBus.state.collectAsStateWithLifecycle()
            val styleStore = remember { UiStyleModeStore(applicationContext) }
            var uiStyleMode by remember { mutableStateOf(styleStore.load()) }

            val actions = AppUiActions(
                onStartConnection = {
                                if (snapshot.settings.appProxyMode == AppProxyMode.INCLUDE &&
                                    snapshot.settings.appPackages.isEmpty()
                                ) {
                                    ConnectionStateBus.setError("白名单模式下请先勾选至少一个应用")
                                } else {
                                    ensureVpnForAppProxy()
                                    requestConfiguredTunnelStart()
                                }
                },
                            onSelectProfile = { id ->
                                val changed = viewModel.snapshot.value.selectedProfileId != id
                                viewModel.selectProfile(id)
                                if (changed) restartVpnNow()
                            },
                            onDeleteProfile = {
                                viewModel.deleteProfile(it)
                                markRestartRequiredIfActive()
                            },
                            onLatencies = viewModel::updateLatencies,
                            onFavorite = viewModel::setFavorite,
                            onNodeSort = viewModel::setNodeSortOrder,
                            onImport = viewModel::importProfiles,
                            onImportMihomoProfile = { draft ->
                                viewModel.importMihomoProfile(draft).also {
                                    markRestartRequiredIfActive()
                                }
                            },
                            onUpdateMihomoProfile = { id ->
                                viewModel.updateMihomoProfile(id).also {
                                    markRestartRequiredIfActive()
                                }
                            },
                            onSelectMihomoProfile = { id ->
                                val changed =
                                    viewModel.snapshot.value.selectedMihomoProfileId != id
                                viewModel.selectMihomoProfile(id)
                                if (changed) restartVpnNow()
                            },
                            onDeleteMihomoProfile = {
                                viewModel.deleteMihomoProfile(it)
                                markRestartRequiredIfActive()
                            },
                            onRoutingMode = {
                                viewModel.setRoutingMode(it)
                            },
                            onRequestLatencyTest = {
                                if (connection.status == io.singbox.compose.core.VpnStatus.CONNECTED) {
                                    io.singbox.compose.core.LatencyTestBus.start(
                                        snapshot.profiles.map { it.id },
                                    )
                                    ServiceController.testLatency(this@MainActivity)
                                } else {
                                    Toast.makeText(
                                        this@MainActivity,
                                        "请先连接一个节点，再测试真实延迟",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            onUpdateAllSubscriptions = ::updateAllSubscriptions,
                            onUpdateSubscription = ::updateSubscription,
                            onAddCustomRule = {
                                viewModel.addCustomRule(it)
                            },
                            onUpdateCustomRules = {
                                viewModel.replaceCustomRules(it)
                            },
                            onDeleteCustomRule = {
                                viewModel.deleteCustomRule(it)
                            },
                            onToggleCustomRule = { id, enabled ->
                                viewModel.setCustomRuleEnabled(id, enabled)
                            },
                            onAppProxy = { mode, packages ->
                                viewModel.setAppProxy(mode, packages)
                                ensureVpnForAppProxy()
                                markRestartRequiredIfActive()
                            },
                            onConfirmAppListAccess = viewModel::confirmAppListAccess,
                            onBlockedWifi = {
                                viewModel.setBlockedWifi(it)
                                markRestartRequiredIfActive()
                            },
                            onDnsSettings = { direct, remote ->
                                viewModel.setDnsSettings(direct, remote)
                                markRestartRequiredIfActive()
                            },
                            onDnsOverrideEnabled = {
                                viewModel.setDnsOverrideEnabled(it)
                                markRestartRequiredIfActive()
                            },
                            onRuntimeMode = {
                                viewModel.setRuntimeMode(it)
                                markRestartRequiredIfActive()
                            },
                            onTunMode = {
                                viewModel.setTunImplementation(it)
                                markRestartRequiredIfActive()
                            },
                            onIpv6 = {
                                viewModel.setIpv6Enabled(it)
                                markRestartRequiredIfActive()
                            },
                            onAllowLan = {
                                viewModel.setAllowLan(it)
                                markRestartRequiredIfActive()
                            },
                            onProxyPort = {
                                viewModel.setProxyPort(it)
                                markRestartRequiredIfActive()
                            },
                            onClearCache = ::clearCache,
                            onCloseAllConnections = {
                                ServiceController.closeConnections(this@MainActivity)
                            },
                            onTheme = viewModel::updateTheme,
                            onStyleMode = { mode ->
                                styleStore.save(mode)
                                uiStyleMode = mode
                            },
                            onBypassLan = {
                                viewModel.setBypassLan(it)
                            },
                            onBlockQuic = {
                                viewModel.setBlockQuic(it)
                            },
                            onBlockAds = {
                                viewModel.setBlockAds(it)
                            },
                            onGooglePlay = {
                                viewModel.setGooglePlay(it)
                            },
                            onChinaDomains = {
                                viewModel.setChinaDomains(it)
                            },
                            onChinaIp = {
                                viewModel.setChinaIp(it)
                            },
                onRestartConnection = ::restartVpnNow,
            )
            if (uiStyleMode == UiStyleMode.FLCLASH) {
                FlClashTheme(snapshot.settings.themeMode) {
                    FlClashMainScreen(
                        snapshot = snapshot,
                        connection = connection,
                        actions = actions,
                    )
                }
            } else {
                MorandiTheme(snapshot.settings.themeMode) {
                    SingBoxApp(
                        snapshot = snapshot,
                        connection = connection,
                        actions = actions,
                        openNodesRequested = openNodesRequested,
                        onOpenNodesHandled = { openNodesRequested = false },
                    )
                }
            }
        }
        window.decorView.post { requestQuickTileIfNeeded() }
        handleExternalStart(intent)
        lifecycleScope.launch {
            val updated = runCatching {
                viewModel.refreshDueBuiltInRules()
            }.getOrDefault(0)
            // Legacy rule data is kept readable but never injected into the
            // active external mihomo profile, so refreshing it needs no VPN
            // restart.
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(ServiceController.EXTRA_OPEN_NODES, false)) {
            openNodesRequested = true
        }
        handleExternalStart(intent)
    }

    override fun onStart() {
        super.onStart()
        ServiceController.setTrafficForeground(this, true)
    }

    override fun onStop() {
        ServiceController.setTrafficForeground(this, false)
        super.onStop()
    }

    private fun requestConfiguredTunnelStart() {
        if (configBuildInFlight) return
        configBuildInFlight = true
        lifecycleScope.launch {
            try {
                buildConfigOrReportError()
                    ?.toStartRequest()
                    ?.let(::requestTunnelStart)
            } finally {
                configBuildInFlight = false
            }
        }
    }

    private fun requestTunnelStart(request: StartRequest) {
        if (viewModel.snapshot.value.settings.runtimeMode == RuntimeMode.PROXY) {
            ServiceController.start(this, request.config, request.nodeName, request.externalMihomo)
            viewModel.clearConnectionRestart()
            return
        }
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent == null) {
            ServiceController.start(this, request.config, request.nodeName, request.externalMihomo)
            viewModel.clearConnectionRestart()
        } else {
            pendingStart = request
            vpnPermissionLauncher.launch(prepareIntent)
        }
    }

    private fun markRestartRequiredIfActive() {
        val status = ConnectionStateBus.state.value.status
        if (status == io.singbox.compose.core.VpnStatus.CONNECTED ||
            status == io.singbox.compose.core.VpnStatus.CONNECTING
        ) {
            viewModel.requireConnectionRestart()
        }
    }

    private fun restartVpnNow() {
        if (configBuildInFlight) return
        val status = ConnectionStateBus.state.value.status
        configBuildInFlight = true
        lifecycleScope.launch {
            try {
                buildConfigOrReportError()?.toStartRequest()?.let { request ->
                    if (
                        status == io.singbox.compose.core.VpnStatus.CONNECTED ||
                        status == io.singbox.compose.core.VpnStatus.CONNECTING
                    ) {
                        ServiceController.restart(
                            this@MainActivity,
                            request.config,
                            request.nodeName,
                            request.externalMihomo,
                        )
                    }
                    viewModel.clearConnectionRestart()
                }
            } finally {
                configBuildInFlight = false
            }
        }
    }

    private fun ensureVpnForAppProxy() {
        val settings = viewModel.snapshot.value.settings
        if (settings.appProxyMode != AppProxyMode.ALL &&
            settings.appPackages.isNotEmpty() &&
            settings.runtimeMode == RuntimeMode.PROXY
        ) {
            viewModel.setRuntimeMode(RuntimeMode.VPN)
            Toast.makeText(
                this,
                "应用代理需要 VPN 模式，已自动切换",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    private fun updateSubscription(id: String) {
        if (subscriptionUpdateInFlight) {
            Toast.makeText(this, "订阅正在更新", Toast.LENGTH_SHORT).show()
            return
        }
        val subscription = viewModel.snapshot.value.subscriptions.firstOrNull { it.id == id }
        if (subscription == null) {
            Toast.makeText(this, "没有找到可更新的订阅", Toast.LENGTH_SHORT).show()
            return
        }
        subscriptionUpdateInFlight = true
        Toast.makeText(this, "正在更新 ${subscription.name}", Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            runCatching {
                fetchAndMergeSubscription(subscription)
            }.onSuccess { nodeCount ->
                markRestartRequiredIfActive()
                Toast.makeText(
                    this@MainActivity,
                    "订阅已更新：$nodeCount 个节点",
                    Toast.LENGTH_SHORT,
                ).show()
            }.onFailure {
                Toast.makeText(
                    this@MainActivity,
                    "订阅更新失败：${it.message ?: "网络错误"}",
                    Toast.LENGTH_LONG,
                ).show()
            }
            subscriptionUpdateInFlight = false
        }
    }

    private fun updateAllSubscriptions() {
        if (subscriptionUpdateInFlight) {
            Toast.makeText(this, "订阅正在更新", Toast.LENGTH_SHORT).show()
            return
        }
        val subscriptions = viewModel.snapshot.value.subscriptions
        if (subscriptions.isEmpty()) {
            Toast.makeText(this, "还没有可更新的订阅", Toast.LENGTH_SHORT).show()
            return
        }
        subscriptionUpdateInFlight = true
        lifecycleScope.launch {
            var succeeded = 0
            var failed = 0
            var totalNodes = 0
            var firstError = ""
            subscriptions.forEachIndexed { index, subscription ->
                Toast.makeText(
                    this@MainActivity,
                    "正在更新订阅 ${index + 1}/${subscriptions.size}：${subscription.name}",
                    Toast.LENGTH_SHORT,
                ).show()
                runCatching {
                    fetchAndMergeSubscription(subscription)
                }.onSuccess { nodeCount ->
                    succeeded++
                    totalNodes += nodeCount
                }.onFailure { error ->
                    failed++
                    if (firstError.isBlank()) {
                        firstError = error.message ?: "网络错误"
                    }
                }
            }
            if (succeeded > 0) markRestartRequiredIfActive()
            subscriptionUpdateInFlight = false
            val message = when {
                failed == 0 -> "已更新 $succeeded 个订阅，共 $totalNodes 个节点"
                succeeded == 0 -> "全部订阅更新失败：$firstError"
                else -> "已更新 $succeeded 个订阅，$failed 个失败"
            }
            Toast.makeText(
                this@MainActivity,
                message,
                if (failed == 0) Toast.LENGTH_SHORT else Toast.LENGTH_LONG,
            ).show()
        }
    }

    private suspend fun fetchAndMergeSubscription(subscription: SubscriptionGroup): Int {
        val profiles = SubscriptionImporter.fetch(subscription.url)
        viewModel.importProfiles(
            profiles,
            SubscriptionDraft(subscription.name, subscription.url),
        )
        return profiles.size
    }

    private fun clearCache() {
        val receiver = object : ResultReceiver(Handler(Looper.getMainLooper())) {
            override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
                val error = resultData
                    ?.getString(ServiceController.EXTRA_CACHE_ERROR)
                    .orEmpty()
                if (error.isNotBlank()) {
                    Toast.makeText(
                        this@MainActivity,
                        "缓存清理失败：$error",
                        Toast.LENGTH_LONG,
                    ).show()
                    return
                }
                Toast.makeText(
                    this@MainActivity,
                    "缓存已清理，共删除 ${
                        resultData?.getInt(ServiceController.EXTRA_CACHE_FILES_REMOVED) ?: 0
                    } 个文件",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
        Toast.makeText(this, "正在清理缓存…", Toast.LENGTH_SHORT).show()
        ServiceController.clearCache(this, receiver)
    }

    private fun handleExternalStart(intent: Intent?) {
        val token = intent?.getStringExtra(ServiceController.EXTRA_INTERNAL_START_TOKEN) ?: return
        intent.removeExtra(ServiceController.EXTRA_INTERNAL_START_TOKEN)
        if (!AppRepository(this).consumeInternalStartToken(token)) return
        if (viewModel.snapshot.value.selectedProfile == null) {
            ConnectionStateBus.setError("没有可用的节点")
            return
        }
        requestConfiguredTunnelStart()
    }

    private suspend fun buildConfigOrReportError(): ConfigBuildResult? = try {
        viewModel.buildConfig()
    } catch (error: Exception) {
        val message = error.message ?: error.javaClass.simpleName
        Toast.makeText(this, "连接配置无效：$message", Toast.LENGTH_LONG).show()
        val status = ConnectionStateBus.state.value.status
        if (status != io.singbox.compose.core.VpnStatus.CONNECTED &&
            status != io.singbox.compose.core.VpnStatus.CONNECTING
        ) {
            ConnectionStateBus.setError("连接配置无效：$message")
        }
        null
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            runtimePermissionLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        }
    }

    private fun requestQuickTileIfNeeded() {
        if (viewModel.snapshot.value.settings.quickTileRequested) return
        QuickToggleTileService.requestAdd(this) {
            viewModel.markQuickTileRequested()
        }
    }

}
