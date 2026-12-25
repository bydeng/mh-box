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
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.QuickToggleTileService
import io.singbox.compose.core.ServiceController
import io.singbox.compose.core.TunnelRequest
import io.singbox.compose.core.TunnelRequestGate
import io.singbox.compose.core.TunnelStartCoordinator
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.StartRequest
import io.singbox.compose.ui.AppViewModel
import io.singbox.compose.ui.AppUiActions
import io.singbox.compose.ui.MhxAppTheme
import io.singbox.compose.ui.SingBoxApp
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first

class MainActivity : ComponentActivity() {
    private val viewModel by viewModels<AppViewModel>()
    private val startCoordinator by lazy { TunnelStartCoordinator(this) }
    private var pendingStart: StartRequest? = null
    private var configBuildInFlight = false
    private var pendingExternalStartToken: String? = null
    private var queuedUiStart = false
    private val queuedTunnelRequest = TunnelRequestGate()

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
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        requestNotificationPermission()

        setContent {
            val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
            val connection by ConnectionStateBus.state.collectAsStateWithLifecycle()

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
                            onImportMihomoProfile = { draft ->
                                viewModel.importMihomoProfile(draft).also {
                                    viewModel.awaitPersistence()
                                    markRestartRequiredIfActive()
                                }
                            },
                            onUpdateMihomoProfile = { id ->
                                viewModel.updateMihomoProfile(id).also {
                                    viewModel.awaitPersistence()
                                    if (viewModel.isActiveMihomoProfile(id)) {
                                        markRestartRequiredIfActive()
                                    }
                                }
                            },
                            onLoadMihomoProfile = viewModel::loadMihomoProfileYaml,
                            onSaveMihomoProfileYaml = { id, yaml ->
                                viewModel.saveMihomoProfileYaml(id, yaml).also {
                                    viewModel.awaitPersistence()
                                    if (viewModel.isActiveMihomoProfile(id)) {
                                        restartVpnNow()
                                    }
                                }
                            },
                            onSelectMihomoProfile = { id ->
                                val changed =
                                    viewModel.snapshot.value.selectedMihomoProfileId != id
                                viewModel.selectMihomoProfile(id)
                                if (changed) {
                                    lifecycleScope.launch {
                                        viewModel.awaitPersistence()
                                        restartVpnNow()
                                    }
                                }
                            },
                            onDeleteMihomoProfile = {
                                val wasActive = viewModel.isActiveMihomoProfile(it)
                                viewModel.deleteMihomoProfile(it)
                                if (wasActive) {
                                    lifecycleScope.launch {
                                        viewModel.awaitPersistence()
                                        val status = ConnectionStateBus.state.value.status
                                        if (status == io.singbox.compose.core.VpnStatus.CONNECTED ||
                                            status == io.singbox.compose.core.VpnStatus.CONNECTING
                                        ) {
                                            if (viewModel.snapshot.value.selectedMihomoProfile != null) {
                                                restartVpnNow()
                                            } else {
                                                ServiceController.stop(this@MainActivity)
                                            }
                                        }
                                    }
                                }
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
                                lifecycleScope.launch {
                                    viewModel.awaitPersistence()
                                    restartVpnNow()
                                }
                            },
                            onDnsOverride = { config, enabled ->
                                viewModel.setDnsOverrideConfig(config)
                                viewModel.setDnsOverrideEnabled(enabled)
                                lifecycleScope.launch {
                                    viewModel.awaitPersistence()
                                    restartVpnNow()
                                }
                            },
                            onSaveProxyProviderOverrides = { overrides ->
                                viewModel.setProxyProviderOverrides(overrides)
                                viewModel.awaitPersistence()
                                restartVpnNow()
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
                            onThemeStyle = viewModel::updateThemeStyle,
                onRestartConnection = ::restartVpnNow,
                onStopConnection = ::stopTunnel,
            )
            MhxAppTheme(snapshot.settings.themeMode, snapshot.settings.themeStyle) {
                SingBoxApp(
                    snapshot = snapshot,
                    connection = connection,
                    actions = actions,
                )
            }
        }
        window.decorView.post {
            lifecycleScope.launch { requestQuickTileIfNeeded() }
        }
        handleExternalStart(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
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

    private fun requestConfiguredTunnelStart(externalToken: String? = null) {
        if (configBuildInFlight) {
            if (externalToken != null) {
                pendingExternalStartToken = externalToken
            } else {
                queuedUiStart = true
            }
            queuedTunnelRequest.enqueue(TunnelRequest.START)
            return
        }
        if (externalToken != null && !startCoordinator.consumeExternalStartToken(externalToken)) {
            return
        }
        configBuildInFlight = true
        lifecycleScope.launch {
            try {
                prepareStartOrReportError()?.let(::requestTunnelStart)
            } finally {
                configBuildInFlight = false
                drainQueuedTunnelRequest()
            }
        }
    }

    private fun requestTunnelStart(request: StartRequest) {
        if (request.runtimeMode == RuntimeMode.PROXY) {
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
        if (configBuildInFlight) {
            discardQueuedStart()
            queuedTunnelRequest.enqueue(TunnelRequest.RESTART)
            return
        }
        val status = ConnectionStateBus.state.value.status
        if (status != io.singbox.compose.core.VpnStatus.CONNECTED &&
            status != io.singbox.compose.core.VpnStatus.CONNECTING
        ) {
            discardQueuedStart()
            queuedTunnelRequest.clear()
            viewModel.clearConnectionRestart()
            return
        }
        configBuildInFlight = true
        lifecycleScope.launch {
            try {
                prepareStartOrReportError()?.let { request ->
                    val current = ConnectionStateBus.state.value.status
                    if (current == io.singbox.compose.core.VpnStatus.CONNECTED ||
                        current == io.singbox.compose.core.VpnStatus.CONNECTING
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
                drainQueuedTunnelRequest()
            }
        }
    }

    private fun drainQueuedTunnelRequest() {
        when (queuedTunnelRequest.take()) {
            null -> Unit
            TunnelRequest.RESTART -> {
                discardQueuedStart()
                restartVpnNow()
            }
            TunnelRequest.START -> {
                val token = pendingExternalStartToken
                pendingExternalStartToken = null
                val uiStart = queuedUiStart
                queuedUiStart = false
                val authorized = token == null ||
                    startCoordinator.consumeExternalStartToken(token)
                if (authorized || uiStart) requestConfiguredTunnelStart()
            }
        }
    }

    private fun discardQueuedStart() {
        pendingExternalStartToken?.let(startCoordinator::consumeExternalStartToken)
        pendingExternalStartToken = null
        queuedUiStart = false
    }

    private fun stopTunnel() {
        queuedTunnelRequest.clear()
        discardQueuedStart()
        ServiceController.stop(this)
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
        val token = startCoordinator.takeExternalStartToken(intent) ?: return
        requestConfiguredTunnelStart(token)
    }

    private suspend fun prepareStartOrReportError(): StartRequest? = try {
        startCoordinator.prepareSelected()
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

    private suspend fun requestQuickTileIfNeeded() {
        val current = viewModel.snapshot.filter { it.initialized }.first()
        if (current.settings.quickTileRequested) return
        QuickToggleTileService.requestAdd(this) {
            viewModel.markQuickTileRequested()
        }
    }

}
