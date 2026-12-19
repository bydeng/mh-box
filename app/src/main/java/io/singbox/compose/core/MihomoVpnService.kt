package io.singbox.compose.core

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.ResultReceiver
import android.util.Log
import androidx.core.content.IntentCompat
import io.singbox.compose.data.ActiveServiceRecord
import io.singbox.compose.data.AppNetworking
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.AppRepository
import io.singbox.compose.data.AppSettings
import io.singbox.compose.data.CacheManager
import io.singbox.compose.data.ConfigBuilder
import io.singbox.compose.data.ConfigRuntimeValues
import io.singbox.compose.data.ProxyProviderOverrideCodec
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.TrafficSnapshot
import io.singbox.compose.data.TunImplementation
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * Android lifecycle and status adapter for the single mihomo engine.
 *
 * Complete routing/DNS configuration comes from the imported profile. This
 * service owns only Android concerns: VpnService routes and package selection,
 * the TUN descriptor, foreground lifecycle, Wi-Fi stop policy, core cleanup,
 * and conversion of controller snapshots into existing UI state.
 */
class MihomoVpnService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { AppRepository(applicationContext) }
    private val stopping = AtomicBoolean(false)
    private val desiredRunning = AtomicBoolean(false)
    private val lifecycleRequest = AtomicLong(0)
    private val lifecycleMutex = Mutex()

    private var tunInterface: ParcelFileDescriptor? = null
    private var coreStarted = false
    private var activeRawConfig = ""
    private var activeNodeName = ""
    private var activeExternalMihomo = false
    private var activeProfileId: String? = null
    private var controllerPort = 0
    private var controllerSecret = ""
    private var proxyGroupOrder: List<String> = emptyList()
    private var pollJob: Job? = null
    private var latencyJob: Job? = null
    private var proxyGroupTestJob: Job? = null
    private var lifecycleJob: Job? = null
    private val trafficRateMeter = TrafficRateMeter()
    private val previousConnections = linkedMapOf<String, ConnectionInfo>()
    private val connectionEvents = ConnectionEventTracker()
    @Volatile
    private var blockedWifiSsids: Set<String> = emptySet()
    private var wifiNetworkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onCreate() {
        super.onCreate()
        VpnNotification.createChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ServiceController.ACTION_STOP -> {
                requestStop("")
                return START_NOT_STICKY
            }
            ServiceController.ACTION_RESTART,
            ServiceController.ACTION_START,
            -> {
                val action = intent.action
                val config = intent.getStringExtra(ServiceController.EXTRA_CONFIG)
                if (config.isNullOrBlank()) {
                    failAndStop("没有可用的 mihomo 配置")
                    return START_NOT_STICKY
                }
                val nodeName = intent.getStringExtra(ServiceController.EXTRA_NODE_NAME).orEmpty()
                val external = intent.getBooleanExtra(
                    ServiceController.EXTRA_EXTERNAL_MIHOMO,
                    false,
                )
                if (shouldSkipTunnelStart(
                        action = action,
                        coreStarted = coreStarted,
                        sameConfig = config == activeRawConfig,
                        sameExternalMode = external == activeExternalMihomo,
                        desiredRunning = desiredRunning.get(),
                        stopping = stopping.get(),
                    )
                ) {
                    return START_STICKY
                }
                queueStart(config, nodeName, external)
            }
            ServiceController.ACTION_TEST_LATENCY -> startLatencyTest()
            ServiceController.ACTION_CLOSE_CONNECTIONS -> closeAllConnections()
            ServiceController.ACTION_CLEAR_CACHE -> handleClearCache(intent)
            ServiceController.ACTION_REFRESH_PROXY_GROUPS -> {
                if (!coreStarted || stopping.get()) {
                    ProxyGroupsBus.clear()
                } else {
                    scope.launch { refreshProxyGroupsWithFeedback() }
                }
            }
            ServiceController.ACTION_SELECT_PROXY -> {
                val group = intent.getStringExtra(ServiceController.EXTRA_PROXY_GROUP).orEmpty()
                val proxy = intent.getStringExtra(ServiceController.EXTRA_PROXY_NAME).orEmpty()
                if (coreStarted && group.isNotBlank() && proxy.isNotBlank()) {
                    scope.launch { selectProxy(group, proxy) }
                }
            }
            ServiceController.ACTION_TEST_PROXY_GROUP -> {
                val group = intent.getStringExtra(ServiceController.EXTRA_PROXY_GROUP).orEmpty()
                if (coreStarted && group.isNotBlank()) {
                    proxyGroupTestJob?.cancel()
                    proxyGroupTestJob = scope.launch { testProxyGroup(group) }
                }
            }
            ServiceController.ACTION_REFRESH_RULES -> {
                if (!coreStarted || stopping.get()) {
                    ClashInfoBus.rulesFailure("请先连接 VPN 再查看规则")
                } else {
                    scope.launch { refreshClashRules(withFeedback = true) }
                }
            }
            null -> repository.loadActiveService()?.let { active ->
                val restored = if (active.externalMihomo &&
                    active.config.startsWith(ACTIVE_PROFILE_PREFIX)
                ) {
                    repository.loadMihomoProfile(active.config.removePrefix(ACTIVE_PROFILE_PREFIX))
                } else {
                    active.config
                }
                if (restored.isNullOrBlank()) {
                    repository.clearActiveService()
                    stopSelf()
                } else {
                    queueStart(restored, active.nodeName, active.externalMihomo)
                }
            } ?: stopSelf()
        }
        return START_STICKY
    }

    override fun onRevoke() {
        requestStop("")
        super.onRevoke()
    }

    override fun onDestroy() {
        desiredRunning.set(false)
        lifecycleRequest.incrementAndGet()
        scope.cancel()
        // Never block the main thread behind a native start/parse that may be
        // waiting on a profile-controlled network resource. The cancelled
        // lifecycle coroutine releases this mutex first; the background
        // cleanup then performs the final native/TUN shutdown.
        Thread({
            runBlocking {
                lifecycleMutex.withLock { shutdownCore() }
            }
        }, "mihomo-service-shutdown").apply {
            isDaemon = true
            start()
        }
        val status = ConnectionStateBus.state.value.status
        if (status == VpnStatus.CONNECTING || status == VpnStatus.CONNECTED) {
            ConnectionStateBus.setDisconnected("VPN 服务已停止")
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = super.onBind(intent)

    private fun queueStart(rawConfig: String, nodeName: String, externalMihomo: Boolean) {
        desiredRunning.set(true)
        stopping.set(false)
        ConnectionsBus.clear()
        ClashInfoBus.clear()
        connectionEvents.clear()
        previousConnections.clear()
        trafficRateMeter.reset()
        val persistedConfig = if (externalMihomo) {
            repository.load().selectedMihomoProfileId?.let { "$ACTIVE_PROFILE_PREFIX$it" }
                ?: rawConfig
        } else {
            rawConfig
        }
        val requestedProfileId = if (externalMihomo &&
            persistedConfig.startsWith(ACTIVE_PROFILE_PREFIX)
        ) {
            persistedConfig.removePrefix(ACTIVE_PROFILE_PREFIX).takeIf(String::isNotBlank)
        } else {
            null
        }
        repository.saveActiveService(persistedConfig, nodeName, externalMihomo)
        ConnectionStateBus.setConnecting(nodeName)
        startInForeground()
        val request = lifecycleRequest.incrementAndGet()
        lifecycleJob?.cancel()
        lifecycleJob = scope.launch {
            lifecycleMutex.withLock {
                if (!isCurrentRequest(request)) return@withLock
                shutdownCore()
                if (!isCurrentRequest(request)) return@withLock
                startCore(
                    rawConfig = rawConfig,
                    nodeName = nodeName,
                    externalMihomo = externalMihomo,
                    request = request,
                    profileId = requestedProfileId,
                )
            }
        }
    }

    private fun isCurrentRequest(request: Long): Boolean =
        request == lifecycleRequest.get() && desiredRunning.get() && !stopping.get()

    private suspend fun startCore(
        rawConfig: String,
        nodeName: String,
        externalMihomo: Boolean,
        request: Long,
        profileId: String?,
    ) {
        // shutdownCore() clears the previous active profile ID before this
        // start. Keep the ID carried by the start request so saved node
        // selections can be replayed as soon as the controller is ready.
        activeProfileId = profileId
        try {
            val snapshot = repository.load()
            val settings = snapshot.settings
            val home = MihomoAssets.ensure(this)
            val runtime = ConfigRuntimeValues.create(settings.proxyPort)
            val stack = when (settings.tunImplementation) {
                TunImplementation.GVISOR -> "gvisor"
                TunImplementation.SYSTEM -> "system"
                TunImplementation.MIXED -> "mixed"
                TunImplementation.MIPS -> "mips"
            }
            val vpnMode = settings.runtimeMode == RuntimeMode.VPN
            val overrideProxyProviders = settings.proxyProviderOverrides.isNotEmpty()
            val proxyProviderOverrideJson =
                ProxyProviderOverrideCodec.toKernelJson(settings.proxyProviderOverrides)
            require(externalMihomo) {
                "旧版内部节点配置已停用，请在节点/配置页导入完整 mihomo 链接"
            }
            // Validate and normalize before opening a TUN. Parsing does not
            // consume the descriptor, so a placeholder proves the profile is
            // valid without leaking an interface on failure.
            var normalized = MihomoNative.prepareProfile(
                config = rawConfig,
                home = home.absolutePath,
                tunFd = if (vpnMode) 1 else 0,
                proxyPort = settings.proxyPort,
                controllerPort = runtime.clashApiPort,
                secret = runtime.clashApiSecret,
                vpnMode = vpnMode,
                allowLan = settings.allowLan,
                ipv6 = settings.ipv6Enabled,
                overrideDns = settings.dnsOverrideEnabled,
                dnsOverrideJson = settings.dnsOverrideConfig.toKernelJson(),
                overrideProxyProviders = overrideProxyProviders,
                proxyProviderOverrideJson = proxyProviderOverrideJson,
                stack = stack,
            )
            checkProxyPortAvailable(settings)
            val tunRoutes = if (vpnMode) {
                TunRouteTable.parse(MihomoNative.tunRouteAddresses(normalized))
            } else {
                null
            }
            if (vpnMode) {
                tunInterface = establishTun(
                    settings = settings,
                    nodeName = nodeName,
                    routes = checkNotNull(tunRoutes),
                )
            }
            var pendingEngineFd = 0
            try {
                if (vpnMode) {
                    // sing-tun owns and closes the descriptor it receives.
                    // Hand it a duplicate so closing the VpnService owner after
                    // native shutdown cannot close the same number twice.
                    val duplicate = tunInterface?.dup()
                        ?: error("无法复制 TUN 文件描述符")
                    pendingEngineFd = duplicate.detachFd()
                }
                normalized = MihomoNative.prepareProfile(
                    config = rawConfig,
                    home = home.absolutePath,
                    tunFd = pendingEngineFd,
                    proxyPort = settings.proxyPort,
                    controllerPort = runtime.clashApiPort,
                    secret = runtime.clashApiSecret,
                    vpnMode = vpnMode,
                    allowLan = settings.allowLan,
                    ipv6 = settings.ipv6Enabled,
                    overrideDns = settings.dnsOverrideEnabled,
                    dnsOverrideJson = settings.dnsOverrideConfig.toKernelJson(),
                    overrideProxyProviders = overrideProxyProviders,
                    proxyProviderOverrideJson = proxyProviderOverrideJson,
                    stack = stack,
                )
                // From here on the native engine owns the duplicate. In
                // particular, sing-tun closes it on some failed start paths;
                // closing the same fd number again from Kotlin could hit an
                // unrelated descriptor that has since reused that number.
                // Keep Kotlin cleanup only for failures before this handoff.
                pendingEngineFd = 0
                MihomoNative.start(normalized, home.absolutePath)
                proxyGroupOrder = runCatching {
                    JSONArray(MihomoNative.proxyGroupOrder()).stringsOrEmpty()
                }.getOrDefault(emptyList())
            } finally {
                if (pendingEngineFd > 0) {
                    runCatching {
                        ParcelFileDescriptor.adoptFd(pendingEngineFd).close()
                    }
                }
            }
            if (!isCurrentRequest(request)) {
                shutdownCore()
                return
            }
            activeRawConfig = rawConfig
            activeNodeName = nodeName
            activeExternalMihomo = externalMihomo
            controllerPort = runtime.clashApiPort
            controllerSecret = runtime.clashApiSecret
            AppNetworking.setMixedProxyPort(settings.proxyPort)
            restoreProxySelections(profileId)
            coreStarted = true
            ConnectionStateBus.setConnected(nodeName)
            VpnNotification.update(this)
            startWifiGuard()
            startControllerPolling()
            scope.launch { refreshClashRules(withFeedback = false) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            if (!isCurrentRequest(request)) return
            failAndStop(error.message ?: error.javaClass.simpleName)
        }
    }

    private fun establishTun(
        settings: AppSettings,
        nodeName: String,
        routes: TunRouteTable,
    ): ParcelFileDescriptor {
        require(
            settings.appProxyMode != AppProxyMode.INCLUDE || settings.appPackages.isNotEmpty(),
        ) { "白名单模式下请至少选择一个应用" }
        val builder = Builder()
            .setSession("MHX-BOX · ${nodeName.ifBlank { "mihomo" }}")
            .setMtu(9000)
            .setBlocking(false)
            .addAddress("172.19.0.1", 30)
            // Keep IPv6 captured even when disabled. mihomo rejects it before
            // routing, preventing Android from sending it around the VPN.
            .addAddress("fdfe:dcba:9876::1", 126)
            .addDnsServer("172.19.0.2")
            .apply {
                // Install the complement of private/reserved ranges instead
                // of a blind default route. This works on Android 8+ and
                // keeps LAN, loopback and carrier-private traffic outside
                // the VPN while retaining configured FakeIP ranges.
                routes.ipv4.forEach { addRoute(it.address, it.prefixLength) }
                routes.ipv6.forEach { addRoute(it.address, it.prefixLength) }
            }

        when (settings.appProxyMode) {
            AppProxyMode.INCLUDE -> {
                var count = 0
                settings.appPackages.forEach { packageName ->
                    runCatching { builder.addAllowedApplication(packageName) }
                        .onSuccess { count++ }
                        .onFailure { error ->
                            if (error !is android.content.pm.PackageManager.NameNotFoundException) {
                                throw IllegalStateException("无法加入白名单应用 $packageName", error)
                            }
                        }
                }
                check(count > 0) { "白名单应用均已卸载，请重新选择" }
                runCatching { builder.addDisallowedApplication(packageName) }
            }
            AppProxyMode.EXCLUDE -> {
                (settings.appPackages + packageName).distinct().forEach {
                    runCatching { builder.addDisallowedApplication(it) }
                }
            }
            AppProxyMode.ALL -> runCatching { builder.addDisallowedApplication(packageName) }
        }
        // Do not pin the tunnel to the network that happened to be active at
        // start time. With no explicit underlying network, VpnService tracks
        // Android's default network as Wi-Fi/cellular handovers occur.
        return builder.establish()
            ?: throw IllegalStateException("VPN 建立失败，请检查是否已有其他 VPN 运行")
    }

    private fun checkProxyPortAvailable(settings: AppSettings) {
        try {
            if (settings.allowLan) {
                ServerSocket().use { socket ->
                    // Match Go listener semantics. A just-closed mixed listener
                    // can leave TIME_WAIT sockets that otherwise look occupied.
                    socket.reuseAddress = true
                    socket.bind(InetSocketAddress(settings.proxyPort))
                }
            } else {
                ServerSocket().use { socket ->
                    socket.reuseAddress = true
                    socket.bind(
                        InetSocketAddress(
                            InetAddress.getByName(AppNetworking.MIXED_PROXY_HOST),
                            settings.proxyPort,
                        ),
                    )
                }
            }
        } catch (error: Exception) {
            throw IllegalStateException(
                "Mixed 代理端口 ${settings.proxyPort} 不可用：${error.message ?: "端口被占用"}",
                error,
            )
        }
    }

    private fun startControllerPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            val scheduleChanges = Channel<Unit>(Channel.CONFLATED)
            val consumerObserver = launch {
                combine(AppForegroundState.state, ControllerPolling.state) { foreground, active ->
                    if (foreground) active else emptySet()
                }
                    .distinctUntilChanged()
                    .collect { scheduleChanges.trySend(Unit) }
            }
            var consecutiveFailures = 0
            var nextConnectionPoll = 0L
            var nextProxyPoll = 0L
            try {
                while (isActive && coreStarted && !stopping.get()) {
                    val consumers = if (AppForegroundState.isForeground) {
                        ControllerPolling.state.value
                    } else {
                        emptySet()
                    }
                    if (consumers.isEmpty()) {
                        scheduleChanges.receive()
                        continue
                    }
                    val now = System.currentTimeMillis()
                    var failed = false
                    val needsConnections =
                        ControllerConsumer.CONNECTIONS in consumers ||
                            ControllerConsumer.TRAFFIC in consumers
                    if (needsConnections && now >= nextConnectionPoll) {
                        runCatching {
                            pollConnections(
                                trackConnections = ControllerConsumer.CONNECTIONS in consumers,
                            )
                        }.onSuccess {
                            nextConnectionPoll =
                                now + if (ControllerConsumer.CONNECTIONS in consumers) {
                                    CONNECTION_POLL_INTERVAL_MS
                                } else {
                                    TRAFFIC_POLL_INTERVAL_MS
                                }
                        }.onFailure {
                            failed = true
                            Log.w(TAG, "mihomo connections poll failed: ${it.message}")
                        }
                    }
                    if (ControllerConsumer.PROXY_GROUPS in consumers && now >= nextProxyPoll) {
                        runCatching { refreshProxyGroups() }
                            .onSuccess { nextProxyPoll = now + PROXY_GROUP_POLL_INTERVAL_MS }
                            .onFailure {
                                failed = true
                                Log.w(TAG, "mihomo proxy group poll failed: ${it.message}")
                            }
                    }
                    if (failed) {
                        consecutiveFailures++
                        val backoff = (1L shl (consecutiveFailures - 1).coerceAtMost(5))
                            .times(1_000L)
                            .coerceAtMost(MAX_POLL_BACKOFF_MS)
                        delay(backoff)
                    } else {
                        consecutiveFailures = 0
                        val waitMs = nextControllerPollDelayMs(
                            consumers = consumers,
                            nextConnectionPoll = nextConnectionPoll,
                            nextProxyPoll = nextProxyPoll,
                            now = System.currentTimeMillis(),
                        ) ?: continue
                        val pacedWaitMs = maxOf(waitMs, POLL_LOOP_DELAY_MS)
                        if (pacedWaitMs > 0) {
                            withTimeoutOrNull(pacedWaitMs) { scheduleChanges.receive() }
                        }
                    }
                }
            } finally {
                consumerObserver.cancel()
                scheduleChanges.close()
            }
        }
    }

    private fun pollConnections(trackConnections: Boolean) {
        val body = controllerRequest("GET", "/connections")
        if (!trackConnections) {
            val totals = ConnectionTotalsParser.parse(body)
            publishTraffic(totals.uploadBytes, totals.downlinkBytes)
            return
        }
        val root = JSONObject(body)
        val upload = root.optLong("uploadTotal", 0).coerceAtLeast(0)
        val download = root.optLong("downloadTotal", 0).coerceAtLeast(0)
        publishTraffic(upload, download)

        val current = linkedMapOf<String, ConnectionInfo>()
        val connections = root.optJSONArray("connections") ?: JSONArray()
        for (index in 0 until connections.length()) {
            val item = connections.optJSONObject(index) ?: continue
            val id = item.optString("id").takeIf(String::isNotBlank) ?: continue
            val info = connectionInfo(item, id)
            current[id] = info
            connectionEvents.upsert(info)
        }
        previousConnections.forEach { (id, previous) ->
            if (id !in current) {
                connectionEvents.close(id, previous, System.currentTimeMillis())
            }
        }
        previousConnections.clear()
        previousConnections.putAll(current)
        ConnectionsBus.update(connectionEvents.snapshot())
    }

    private fun publishTraffic(upload: Long, download: Long) {
        trafficRateMeter.sample(upload, download, System.nanoTime())?.let(
            ConnectionStateBus::updateTraffic,
        )
    }

    private fun refreshProxyGroupsWithFeedback() {
        ProxyGroupsBus.loading()
        runCatching { refreshProxyGroups() }
            .onFailure {
                ProxyGroupsBus.failure(
                    it.message?.takeIf(String::isNotBlank) ?: "代理组刷新失败",
                )
            }
    }

    private fun refreshProxyGroups() {
        val root = JSONObject(controllerRequest("GET", "/proxies"))
        val providers = JSONObject(controllerRequest("GET", "/providers/proxies"))
        ProxyGroupsBus.update(ProxyGroupsParser.parse(root, proxyGroupOrder, providers))
    }

    private suspend fun selectProxy(group: String, proxy: String) {
        ProxyGroupsBus.loading()
        runCatching {
            val encodedGroup = URLEncoder.encode(group, StandardCharsets.UTF_8.name())
                .replace("+", "%20")
            controllerRequest(
                method = "PUT",
                path = "/proxies/$encodedGroup",
                body = JSONObject().put("name", proxy).toString(),
            )
            activeProfileId?.let { profileId ->
                repository.saveNodeSelection(profileId, group, proxy)
            }
            refreshProxyGroups()
        }.onFailure {
            ProxyGroupsBus.failure(it.message?.takeIf(String::isNotBlank) ?: "切换节点失败")
        }
    }

    private suspend fun restoreProxySelections(profileId: String?) {
        val selections = profileId?.let(repository::loadNodeSelections).orEmpty()
        if (selections.isEmpty()) return
        var pending = selections.entries.toList()
        repeat(3) { attempt ->
            if (pending.isEmpty()) return
            pending = pending.filter { (group, proxy) ->
                try {
                    val encodedGroup = URLEncoder.encode(group, StandardCharsets.UTF_8.name())
                        .replace("+", "%20")
                    controllerRequest(
                        method = "PUT",
                        path = "/proxies/$encodedGroup",
                        body = JSONObject().put("name", proxy).toString(),
                    )
                    false
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    if (attempt == 2) {
                        Log.w(TAG, "Restore proxy selection failed for group ${group.take(24)}")
                    }
                    true
                }
            }
            if (pending.isNotEmpty()) delay(150L * (attempt + 1))
        }
        runCatching { refreshProxyGroups() }
    }

    private suspend fun testProxyGroup(group: String) {
        ProxyGroupsBus.loading()
        runCatching {
            val members = ProxyGroupsBus.state.value.groups
                .firstOrNull { it.name == group }
                ?.options
                ?.distinctBy { it.name }
                ?.map { it.name to it.providerName }
                ?.distinct()
                .orEmpty()
            require(members.isNotEmpty()) { "策略组没有可测速节点" }
            boundedMapIndexed(
                items = members,
                concurrency = MAX_PROXY_DELAY_CONCURRENCY,
            ) { index, member ->
                // Stagger only the first request like Clash Verge Rev.
                if (index > 0) delay(Random.nextLong(MAX_DELAY_STAGGER_MS))
                measureProxyDelay(
                    proxy = member.first,
                    providerName = member.second,
                )
            }
            refreshProxyGroups()
        }.onFailure {
            ProxyGroupsBus.failure(it.message?.takeIf(String::isNotBlank) ?: "策略组测速失败")
        }
    }

    private suspend fun measureProxyDelay(
        proxy: String,
        providerName: String? = null,
    ) {
        val startedAt = System.nanoTime()
        var measured = false
        repeat(2) { attempt ->
            try {
                val body = controllerRequest(
                    method = "GET",
                    path = proxyDelayPath(
                        proxy = proxy,
                        providerName = providerName,
                        testUrl = LATENCY_TEST_URL,
                        timeoutMs = DEFAULT_DELAY_TIMEOUT_MS,
                    ),
                    readTimeoutMs = CONTROLLER_DELAY_READ_TIMEOUT_MS,
                )
                val delay = JSONObject(body).optInt("delay", 0)
                if (delay in 1 until DEFAULT_DELAY_TIMEOUT_MS) {
                    measured = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                measured = false
            }
            if (measured || attempt == 1) {
                val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L
                if (elapsedMs < MIN_DELAY_DISPLAY_MS) delay(MIN_DELAY_DISPLAY_MS - elapsedMs)
                return
            }
        }
    }

    private fun connectionInfo(item: JSONObject, id: String): ConnectionInfo {
        val metadata = item.optJSONObject("metadata") ?: JSONObject()
        val chains = (item.optJSONArray("chains") ?: JSONArray()).stringsOrEmpty()
        val destinationIp = metadata.optString("destinationIP")
        val destinationPort = metadata.optInt("destinationPort")
        val destination = if (destinationIp.isNotBlank() && destinationPort > 0) {
            if (':' in destinationIp) "[$destinationIp]:$destinationPort" else "$destinationIp:$destinationPort"
        } else {
            destinationIp
        }
        val host = listOf(
            metadata.optString("host"),
            metadata.optString("sniffHost"),
            destinationIp,
        ).firstOrNull(String::isNotBlank).orEmpty().ifBlank { "未知目标" }
        val node = chains.lastOrNull().orEmpty().ifBlank {
            chains.firstOrNull().orEmpty().ifBlank { "当前节点" }
        }
        val ruleType = item.optString("rule")
        val rulePayload = item.optString("rulePayload")
        return ConnectionInfo(
            id = id,
            host = host,
            destination = destination,
            network = metadata.optString("network"),
            protocol = metadata.optString("type"),
            nodeName = when {
                node.equals("DIRECT", true) -> "直连"
                node.equals("REJECT", true) -> "拦截"
                else -> node.ifBlank { activeNodeName }
            },
            uploadBytes = item.optLong("upload", 0).coerceAtLeast(0),
            downloadBytes = item.optLong("download", 0).coerceAtLeast(0),
            createdAt = runCatching { Instant.parse(item.optString("start")).toEpochMilli() }
                .getOrDefault(System.currentTimeMillis()),
            connected = true,
            rule = listOf(ruleType, rulePayload).filter(String::isNotBlank).joinToString(","),
            direct = node.equals("DIRECT", true),
        )
    }

    private fun controllerRequest(
        method: String,
        path: String,
        body: String? = null,
        readTimeoutMs: Int = 5_000,
    ): String {
        val connection = URL("http://127.0.0.1:$controllerPort$path")
            .openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 3_000
        connection.readTimeout = readTimeoutMs
        connection.setRequestProperty("Authorization", "Bearer $controllerSecret")
        connection.setRequestProperty("Accept", "application/json")
        try {
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { output ->
                    output.write(body.toByteArray(StandardCharsets.UTF_8))
                }
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    check(output.size() <= MAX_CONTROLLER_RESPONSE_BYTES) {
                        "mihomo 控制器响应过大"
                    }
                }
                output.toString(StandardCharsets.UTF_8.name())
            }.orEmpty()
            if (code !in 200..299) error(body.ifBlank { "控制器 HTTP $code" })
            return body
        } finally {
            connection.disconnect()
        }
    }

    private fun closeAllConnections() {
        if (!coreStarted || stopping.get()) return
        scope.launch {
            runCatching { controllerRequest("DELETE", "/connections") }
                .onFailure { Log.w(TAG, "Close all connections failed: ${it.message}") }
        }
    }

    private suspend fun refreshClashRules(withFeedback: Boolean) {
        if (withFeedback) ClashInfoBus.loadingRules()
        runCatching {
            val root = JSONObject(controllerRequest("GET", "/rules"))
            if (!root.has("rules")) error("mihomo 控制器未返回规则列表")
            parseClashRules(root)
        }.onSuccess(ClashInfoBus::setRules)
            .onFailure { error ->
                val message = error.message?.takeIf(String::isNotBlank) ?: "读取规则失败"
                if (withFeedback) {
                    ClashInfoBus.rulesFailure(message)
                } else {
                    Log.w(TAG, "Clash rules refresh failed: $message")
                }
        }
    }

    private fun startLatencyTest() {
        val state = LatencyTestBus.state.value
        val ids = state.expectedProfileIds.toList()
        if (!coreStarted || ids.isEmpty()) {
            LatencyTestBus.fail("请先连接并选择要测速的节点")
            return
        }
        latencyJob?.cancel()
        latencyJob = scope.launch {
            ids.forEach { profileId ->
                val tag = ConfigBuilder.profileNodeTag(profileId)
                val encodedTag = URLEncoder.encode(tag, StandardCharsets.UTF_8.name())
                val encodedUrl = URLEncoder.encode(LATENCY_TEST_URL, StandardCharsets.UTF_8.name())
                runCatching {
                    controllerRequest(
                        "GET",
                        "/proxies/$encodedTag/delay?url=$encodedUrl&timeout=$DEFAULT_DELAY_TIMEOUT_MS",
                        readTimeoutMs = CONTROLLER_DELAY_READ_TIMEOUT_MS,
                    )
                }.onSuccess { body ->
                    val delay = JSONObject(body).optInt("delay")
                    LatencyTestBus.update(state.runId, profileId, delay)
                }.onFailure {
                    LatencyTestBus.failNode(
                        state.runId,
                        profileId,
                        it.message ?: "连接失败",
                    )
                }
            }
            LatencyTestBus.finish(state.runId)
        }
    }

    private fun handleClearCache(intent: Intent) {
        val receiver = IntentCompat.getParcelableExtra(
            intent,
            ServiceController.EXTRA_RESULT_RECEIVER,
            ResultReceiver::class.java,
        )
        scope.launch {
            var filesRemoved = 0
            var bytesFreed = 0L
            var errorMessage: String? = null
            lifecycleMutex.withLock {
                val request = lifecycleRequest.get()
                val resume = coreStarted && desiredRunning.get() && !stopping.get()
                val raw = activeRawConfig
                val name = activeNodeName
                val external = activeExternalMihomo
                val profileId = activeProfileId
                shutdownCore()
                val result = runCatching { CacheManager.clear(applicationContext) }
                    .onFailure { errorMessage = it.message ?: it.javaClass.simpleName }
                    .getOrNull()
                if (result != null) {
                    filesRemoved = result.filesRemoved
                    bytesFreed = result.bytesFreed
                }
                if (resume && request == lifecycleRequest.get() && desiredRunning.get()) {
                    startCore(raw, name, external, request, profileId)
                }
            }
            receiver?.send(
                0,
                Bundle().apply {
                    putInt(ServiceController.EXTRA_CACHE_FILES_REMOVED, filesRemoved)
                    putLong(ServiceController.EXTRA_CACHE_BYTES_FREED, bytesFreed)
                    putString(ServiceController.EXTRA_CACHE_ERROR, errorMessage)
                },
            )
        }
    }

    private fun requestStop(message: String) {
        if (stopping.getAndSet(true)) return
        desiredRunning.set(false)
        lifecycleJob?.cancel()
        repository.clearActiveService()
        val request = lifecycleRequest.incrementAndGet()
        ConnectionStateBus.setDisconnected(message)
        scope.launch {
            lifecycleMutex.withLock {
                if (request != lifecycleRequest.get()) return@withLock
                shutdownCore()
                if (request != lifecycleRequest.get() || desiredRunning.get()) return@withLock
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun failAndStop(message: String) {
        Log.e(TAG, "VPN stopped with error: $message")
        if (stopping.getAndSet(true)) return
        desiredRunning.set(false)
        repository.clearActiveService()
        ConnectionStateBus.setError(message)
        runCatching { VpnNotification.update(this) }
        val request = lifecycleRequest.incrementAndGet()
        scope.launch {
            lifecycleMutex.withLock {
                if (request != lifecycleRequest.get()) return@withLock
                shutdownCore()
                if (request != lifecycleRequest.get() || desiredRunning.get()) return@withLock
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun shutdownCore() {
        stopWifiGuard()
        pollJob?.cancel()
        pollJob = null
        latencyJob?.cancel()
        latencyJob = null
        if (coreStarted || MihomoNative.runCatchingIsRunning()) {
            runCatching { MihomoNative.stop() }
                .onFailure { Log.e(TAG, "mihomo stop failed", it) }
        }
        runCatching { tunInterface?.close() }
        tunInterface = null
        coreStarted = false
        controllerPort = 0
        controllerSecret = ""
        proxyGroupOrder = emptyList()
        AppNetworking.setMixedProxyPort(AppNetworking.DEFAULT_MIXED_PROXY_PORT)
        activeRawConfig = ""
        activeNodeName = ""
        activeExternalMihomo = false
        activeProfileId = null
        previousConnections.clear()
        connectionEvents.clear()
        ConnectionsBus.clear()
        ProxyGroupsBus.clear()
        ClashInfoBus.clear()
        ConnectionStateBus.updateTraffic(TrafficSnapshot())
        trafficRateMeter.reset()
    }

    private fun MihomoNative.runCatchingIsRunning(): Boolean =
        runCatching { isRunning() }.getOrDefault(false)

    private fun startWifiGuard() {
        stopWifiGuard()
        blockedWifiSsids = repository.loadBlockedWifiSsids()
        if (blockedWifiSsids.isEmpty()) return
        val connectivity = getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = checkWifiRule()
            override fun onLost(network: Network) = checkWifiRule()
            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities,
            ) {
                val connectivity = getSystemService(ConnectivityManager::class.java)
                if (network == connectivity.activeNetwork &&
                    networkCapabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                ) {
                    checkWifiRule(WifiSsidReader.fromCapabilities(networkCapabilities)?.ssid)
                }
            }
        }
        runCatching {
            // Follow the system default network only. A different saved Wi-Fi
            // network in range must not stop a tunnel that is currently using
            // cellular or another Wi-Fi network.
            connectivity.registerDefaultNetworkCallback(callback)
            wifiNetworkCallback = callback
            checkWifiRule()
        }
    }

    private fun checkWifiRule(ssid: String? = null) {
        if (stopping.get() || !coreStarted || blockedWifiSsids.isEmpty()) return
        val current = ssid ?: WifiSsidReader.currentSsid(this) ?: return
        if (current in blockedWifiSsids) {
            requestStop("已连接 $current，VPN 已按 Wi-Fi 规则停止")
        }
    }

    private fun stopWifiGuard() {
        blockedWifiSsids = emptySet()
        wifiNetworkCallback?.let { callback ->
            runCatching {
                getSystemService(ConnectivityManager::class.java)
                    .unregisterNetworkCallback(callback)
            }
        }
        wifiNetworkCallback = null
    }

    private fun startInForeground() {
        val notification = VpnNotification.build(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                VpnNotification.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(VpnNotification.NOTIFICATION_ID, notification)
        }
    }

    private fun JSONArray.stringsOrEmpty(): List<String> =
        (0 until length()).mapNotNull { optString(it).takeIf(String::isNotBlank) }

    private companion object {
        const val TAG = "MihomoVpnService"
        const val MAX_CONTROLLER_RESPONSE_BYTES = 8 * 1024 * 1024
        const val LATENCY_TEST_URL = "http://cp.cloudflare.com/generate_204"
        const val DEFAULT_DELAY_TIMEOUT_MS = 10_000
        const val MAX_PROXY_DELAY_CONCURRENCY = 36
        const val MAX_DELAY_STAGGER_MS = 200L
        const val MIN_DELAY_DISPLAY_MS = 500L
        const val CONTROLLER_DELAY_READ_TIMEOUT_MS = 12_000
        const val POLL_LOOP_DELAY_MS = 250L
        const val CONNECTION_POLL_INTERVAL_MS = 1_500L
        const val TRAFFIC_POLL_INTERVAL_MS = 3_000L
        const val PROXY_GROUP_POLL_INTERVAL_MS = 5_000L
        const val MAX_POLL_BACKOFF_MS = 30_000L
    }
}

internal const val ACTIVE_PROFILE_PREFIX = "@mihomo-profile:"

internal fun nextControllerPollDelayMs(
    consumers: Set<ControllerConsumer>,
    nextConnectionPoll: Long,
    nextProxyPoll: Long,
    now: Long,
): Long? {
    if (consumers.isEmpty()) return null
    var nextDeadline = Long.MAX_VALUE
    if (ControllerConsumer.CONNECTIONS in consumers ||
        ControllerConsumer.TRAFFIC in consumers
    ) {
        nextDeadline = minOf(nextDeadline, nextConnectionPoll)
    }
    if (ControllerConsumer.PROXY_GROUPS in consumers) {
        nextDeadline = minOf(nextDeadline, nextProxyPoll)
    }
    return if (nextDeadline == Long.MAX_VALUE) {
        null
    } else {
        (nextDeadline - now).coerceAtLeast(0L)
    }
}

internal fun shouldSkipTunnelStart(
    action: String?,
    coreStarted: Boolean,
    sameConfig: Boolean,
    sameExternalMode: Boolean,
    desiredRunning: Boolean = true,
    stopping: Boolean = false,
): Boolean = action == ServiceController.ACTION_START &&
    coreStarted &&
    sameConfig &&
    sameExternalMode &&
    desiredRunning &&
    !stopping

internal fun proxyDelayPath(
    proxy: String,
    providerName: String?,
    testUrl: String,
    timeoutMs: Int,
): String {
    fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    val query = "url=${encode(testUrl)}&timeout=$timeoutMs"
    return if (providerName.isNullOrBlank()) {
        "/proxies/${encode(proxy)}/delay?$query"
    } else {
        "/providers/proxies/${encode(providerName)}/${encode(proxy)}/healthcheck?$query"
    }
}
