package io.singbox.compose.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.BuildConfig
import io.singbox.compose.R
import io.singbox.compose.core.ClashInfoBus
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.IpInfoCache
import io.singbox.compose.data.IpInfoService
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.UnlockService
import io.singbox.compose.data.UnlockState
import io.singbox.compose.data.UnlockTestStore
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun SkyLavenderHomeScreen(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onToggleConnection: () -> Unit,
    onImportConfig: () -> Unit,
    onOpenConfig: () -> Unit,
    onOpenUnlockTest: () -> Unit,
    onOpenRules: () -> Unit,
    onRestartConnection: () -> Unit,
) {
    val externalSelected = snapshot.selectedMihomoProfile
    val selectedName = externalSelected?.name
        ?: snapshot.selectedProfile?.compactDisplayName().orEmpty()
    val uptimeNow = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connection.status, connection.startedAt) {
        while (connection.status == VpnStatus.CONNECTED) {
            uptimeNow.longValue = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val latencyMs = rememberCurrentNodeLatency(connection.nodeName)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        SkyHomeHeader(
            kernelVersion = BuildConfig.CORE_VERSION,
            onImportConfig = onImportConfig,
        )
        Spacer(Modifier.height(14.dp))
        SkyHeroCard(
            connection = connection,
            selectedName = selectedName,
            latencyMs = latencyMs,
            uptimeNow = uptimeNow,
            runtimeMode = snapshot.settings.runtimeMode,
            proxyPort = snapshot.settings.proxyPort,
            onToggle = onToggleConnection,
        )
        Spacer(Modifier.height(12.dp))
        SkyHomeConfigCard(
            snapshot = snapshot,
            onClick = onOpenConfig,
        )
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SkyHomeIpCard(modifier = Modifier.weight(1f))
            SkyHomeUnlockCard(
                modifier = Modifier.weight(1f),
                onClick = onOpenUnlockTest,
            )
        }
        Spacer(Modifier.height(12.dp))
        SkyHomeKernelCard(
            snapshot = snapshot,
            connection = connection,
            onRestartConnection = onRestartConnection,
            onOpenRules = onOpenRules,
        )
    }
}

@Composable
private fun SkyHomeHeader(
    kernelVersion: String,
    onImportConfig: () -> Unit,
) {
    val p = skyPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkyBrandMark(size = 38.dp, corner = 13.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 11.dp),
        ) {
            Text(
                "MHX-BOX",
                style = skyBodyStyle(18.sp, FontWeight.ExtraBold, 0.1.sp),
                color = p.ink,
            )
            Text(
                "mihomo 内核 ${formatKernelVersion(kernelVersion)}",
                modifier = Modifier.padding(top = 2.dp),
                style = skyMonoStyle(10.5.sp, FontWeight.Medium),
                color = p.muted,
            )
        }
        SkySquareIconButton(
            iconRes = R.drawable.ic_import_config,
            contentDescription = "导入完整配置",
            onClick = onImportConfig,
        )
    }
}

@Composable
private fun SkyHeroCard(
    connection: VpnConnectionState,
    selectedName: String,
    latencyMs: Int?,
    uptimeNow: State<Long>,
    runtimeMode: RuntimeMode,
    proxyPort: Int,
    onToggle: () -> Unit,
) {
    val p = skyPalette()
    val connected = connection.status == VpnStatus.CONNECTED
    val connecting = connection.status == VpnStatus.CONNECTING
    val error = connection.status == VpnStatus.ERROR
    val elapsed = if (connected && connection.startedAt > 0) {
        ((uptimeNow.value - connection.startedAt) / 1_000).coerceAtLeast(0)
    } else {
        0L
    }
    val statusDotColor = when (connection.status) {
        VpnStatus.CONNECTED -> Color(0xFF4ADE80)
        VpnStatus.CONNECTING -> Color(0xFFFDE047)
        VpnStatus.ERROR -> Color(0xFFFDA4AF)
        VpnStatus.DISCONNECTED -> Color.White.copy(alpha = 0.55f)
    }
    val statusText = when (connection.status) {
        VpnStatus.CONNECTED -> "已连接"
        VpnStatus.CONNECTING -> "正在连接"
        VpnStatus.ERROR -> "连接失败"
        VpnStatus.DISCONNECTED -> "未连接"
    }
    val headline = if (connected) formatSkyElapsed(elapsed) else when (connection.status) {
        VpnStatus.CONNECTING -> "正在建立隧道"
        VpnStatus.ERROR -> "连接异常"
        else -> "等待连接"
    }
    val channelCode = if (runtimeMode == RuntimeMode.VPN) {
        "TUN 01 / 172.19.0.2"
    } else {
        "PROXY / 127.0.0.1:$proxyPort"
    }
    val nodeName = connection.nodeName.ifBlank {
        if (connected || connecting) selectedName else ""
    }
    val nodeDisplay = nodeName.withoutNodeFlagEmoji()
    val traffic by ConnectionStateBus.traffic.collectAsStateWithLifecycle()
    val activeTraffic = connected || connecting
    val downSeries = rememberSignalTrafficSeries(traffic.downlink, activeTraffic)
    val upSeries = rememberSignalTrafficSeries(traffic.uplink, activeTraffic)
    val (downNum, downUnit) = splitRate(traffic.downlink)
    val (upNum, upUnit) = splitRate(traffic.uplink)

    val pulse = rememberLoop(
        active = connected || connecting,
        initial = 1f,
        target = if (connecting) 1.06f else 1.03f,
        durationMs = if (connecting) 540 else 1_250,
        easing = FastOutSlowInEasing,
        reverse = true,
        label = "skyOrbPulse",
    )
    val ripple = rememberLoop(
        active = connected || connecting,
        initial = 0f,
        target = 1f,
        durationMs = if (connecting) 1_350 else 2_600,
        easing = LinearEasing,
        reverse = false,
        label = "skyOrbRipple",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(160),
        label = "skyOrbPressed",
    )
    val orbIconTint = when (connection.status) {
        VpnStatus.ERROR -> p.rose
        VpnStatus.DISCONNECTED -> p.indigoEnd.copy(alpha = 0.72f)
        else -> p.indigoEnd
    }

    SkyIndigoHeroCard(
        shape = RoundedCornerShape(28.dp),
        contentPadding = PaddingValues(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(96.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (connected || connecting) {
                    Canvas(modifier = Modifier.size(96.dp)) {
                        val radius = size.minDimension * (0.34f + 0.16f * ripple.value)
                        drawCircle(
                            color = Color.White.copy(alpha = (1f - ripple.value) * 0.42f),
                            radius = radius,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(78.dp)
                        .graphicsLayer {
                            val scale = pulse.value * pressedScale
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = onToggle,
                        ),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(3.dp, Color.White.copy(alpha = 0.42f)),
                    shadowElevation = 8.dp,
                    tonalElevation = 0.dp,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(
                                appIconRes(
                                    if (connecting) R.drawable.ic_power_connecting
                                    else R.drawable.ic_power,
                                ),
                            ),
                            contentDescription = if (connected || connecting) "断开连接" else "开始连接",
                            tint = orbIconTint,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor),
                        )
                        Text(
                            statusText,
                            style = skyBodyStyle(11.sp, FontWeight.Bold),
                            color = Color.White,
                        )
                    }
                    Text(
                        when {
                            connected -> "轻触断开"
                            connecting -> "轻触取消"
                            error -> "轻触重试"
                            else -> "轻触连接"
                        },
                        style = skyBodyStyle(10.5.sp, FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                    )
                }

                Text(
                    headline,
                    style = if (connected) {
                        skyMonoStyle(26.sp, FontWeight.ExtraBold, (-0.5).sp)
                    } else {
                        skyBodyStyle(22.sp, FontWeight.ExtraBold, (-0.3).sp)
                    },
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (error && connection.message.isNotBlank()) {
                    Text(
                        connection.message,
                        style = skyBodyStyle(11.5.sp, FontWeight.Medium),
                        color = Color(0xFFFFD6DF),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else if (nodeDisplay.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val flag = RegionCatalog.resolve(nodeName)?.code
                        if (flag != null) {
                            SignalFlag(flag, size = 15.dp)
                        }
                        Text(
                            nodeDisplay,
                            modifier = Modifier.weight(1f, fill = false),
                            style = skyBodyStyle(12.5.sp, FontWeight.SemiBold),
                            color = Color.White.copy(alpha = 0.94f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (latencyMs != null && latencyMs > 0) {
                            Text(
                                "$latencyMs ms",
                                style = skyMonoStyle(11.sp, FontWeight.Bold),
                                color = Color(0xFF86EFAC),
                            )
                        }
                    }
                } else {
                    Text(
                        channelCode,
                        style = skyMonoStyle(10.5.sp, FontWeight.Medium),
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("↓ 下载", style = skyBodyStyle(10.5.sp, FontWeight.SemiBold), color = Color.White.copy(alpha = 0.80f))
                Text(
                    "$downNum $downUnit",
                    style = skyMonoStyle(12.5.sp, FontWeight.ExtraBold),
                    color = Color.White,
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("↑ 上传", style = skyBodyStyle(10.5.sp, FontWeight.SemiBold), color = Color.White.copy(alpha = 0.80f))
                Text(
                    "$upNum $upUnit",
                    style = skyMonoStyle(12.5.sp, FontWeight.ExtraBold),
                    color = Color(0xFF86EFAC),
                    maxLines = 1,
                )
            }
        }

        SkyDualSparkline(
            downSeries = downSeries,
            upSeries = upSeries,
            downColor = Color.White.copy(alpha = 0.92f),
            upColor = Color(0xFF86EFAC),
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .padding(top = 8.dp),
        )
    }
}

@Composable
private fun SkyHomeConfigCard(
    snapshot: UiSnapshot,
    onClick: () -> Unit,
) {
    val p = skyPalette()
    val selected = snapshot.selectedMihomoProfile
    val title = if (selected != null) selected.name else "尚未启用配置"
    val subtitle = if (selected != null) {
        "共 ${snapshot.mihomoProfiles.size} 个配置 · 支持订阅覆写"
    } else {
        "点击导入或管理完整 mihomo 配置"
    }
    SkyGlassCard(
        shape = RoundedCornerShape(26.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = RoundedCornerShape(14.dp),
                color = p.indigoSoft,
                border = BorderStroke(1.dp, p.borderStrong),
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_page_nodes)),
                        contentDescription = null,
                        tint = p.indigo,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            ) {
                Text(
                    "当前配置",
                    style = skyBodyStyle(11.sp, FontWeight.SemiBold),
                    color = p.muted,
                )
                Text(
                    title,
                    modifier = Modifier.padding(top = 2.dp),
                    style = skyBodyStyle(15.sp, FontWeight.Bold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = skyBodyStyle(11.5.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SkyCircleArrowBadge(contentDescription = "进入配置管理")
        }
    }
}

@Composable
private fun SkyHomeIpCard(modifier: Modifier = Modifier) {
    val p = skyPalette()
    val context = LocalContext.current
    val cache = remember(context) { IpInfoCache(context) }
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(cache.load()) }
    var loading by remember { mutableStateOf(info == null) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showIp by remember { mutableStateOf(false) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        loading = info == null
        error = ""
        scope.launch {
            runCatching { IpInfoService.fetch() }
                .onSuccess {
                    info = it
                    cache.save(it)
                }
                .onFailure {
                    error = it.message?.takeIf(String::isNotBlank) ?: "获取 IP 信息失败"
                }
            refreshing = false
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (info == null) refresh()
    }

    val current = info
    val ipDisplay = when {
        current == null && loading -> "获取中…"
        current == null -> "点击重试"
        current.ip.isBlank() -> "—"
        showIp -> current.ip
        else -> maskSkyIp(current.ip)
    }
    val sub = when {
        current != null -> buildString {
            if (current.asn > 0) append("AS${current.asn}")
            val org = current.organization.ifBlank { current.asnOrganization }
            if (org.isNotBlank()) {
                if (isNotEmpty()) append(' ')
                append(org)
            }
        }.ifBlank { "点击刷新出口信息" }
        error.isNotBlank() -> "获取失败 · 点击重试"
        else -> "正在获取出口信息"
    }

    SkyGlassCard(
        modifier = modifier.height(126.dp),
        shape = RoundedCornerShape(24.dp),
        onClick = { refresh() },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "出口 IP",
                style = skyBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(p.indigoSoft)
                    .clickable { showIp = !showIp },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(
                        appIconRes(if (showIp) R.drawable.ic_eye_off else R.drawable.ic_eye),
                    ),
                    contentDescription = if (showIp) "隐藏 IP" else "显示 IP",
                    tint = p.indigo,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (current != null && current.countryCode.isNotBlank()) {
                SignalFlag(current.countryCode, size = 17.dp)
            }
            Text(
                current?.country?.takeIf(String::isNotBlank) ?: "未知地区",
                style = skyBodyStyle(14.sp, FontWeight.Bold),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            ipDisplay,
            modifier = Modifier.padding(top = 4.dp),
            style = skyMonoStyle(13.sp, FontWeight.SemiBold),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            sub,
            modifier = Modifier.padding(top = 4.dp),
            style = skyMonoStyle(10.sp, FontWeight.Medium),
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SkyHomeUnlockCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = skyPalette()
    val context = LocalContext.current
    val store = remember(context) { UnlockTestStore(context) }
    val results = remember { store.load() }
    val services = remember { UnlockService.entries }
    val okCount = services.count { results[it]?.state == UnlockState.YES }

    SkyGlassCard(
        modifier = modifier.height(126.dp),
        shape = RoundedCornerShape(24.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "解锁测试",
                style = skyBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = "进入解锁测试",
                tint = p.indigo,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                okCount.toString(),
                style = skyMonoStyle(27.sp, FontWeight.ExtraBold, (-0.5).sp),
                color = p.ink,
            )
            Text(
                "/ ${services.size} 项支持",
                modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                style = skyBodyStyle(11.sp, FontWeight.SemiBold),
                color = p.muted,
                maxLines = 1,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            services.chunked(7).forEach { rowServices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    rowServices.forEach { service ->
                        val state = results[service]?.state ?: UnlockState.PENDING
                        val color = when (state) {
                            UnlockState.YES -> p.mint
                            UnlockState.RISKY, UnlockState.SOON -> p.amber
                            UnlockState.NO, UnlockState.FAILED -> p.rose
                            else -> p.trackBg
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(color),
                        )
                    }
                    repeat(7 - rowServices.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyHomeKernelCard(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onRestartConnection: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val p = skyPalette()
    val clashInfo by ClashInfoBus.state.collectAsStateWithLifecycle()
    val rulesText = clashInfo.rulesCount?.let { "${formatNumber(it)} 条 ›" } ?: "查看规则 ›"
    val canRestart = connection.status == VpnStatus.CONNECTED ||
        connection.status == VpnStatus.CONNECTING

    SkyGlassCard(
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("混合端口", style = skyBodyStyle(10.5.sp, FontWeight.Medium), color = p.muted)
                    Text(
                        snapshot.settings.proxyPort.toString(),
                        modifier = Modifier.padding(top = 2.dp),
                        style = skyMonoStyle(14.sp, FontWeight.Bold),
                        color = p.ink,
                    )
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenRules)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text("路由规则", style = skyBodyStyle(10.5.sp, FontWeight.Medium), color = p.muted)
                    Text(
                        rulesText,
                        modifier = Modifier.padding(top = 2.dp),
                        style = skyBodyStyle(14.sp, FontWeight.Bold),
                        color = p.indigo,
                    )
                }
            }
            SkyPillButton(
                text = "重启内核",
                onClick = onRestartConnection,
                enabled = canRestart,
                iconRes = R.drawable.ic_restart,
            )
        }
    }
}

private fun formatSkyElapsed(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun maskSkyIp(ip: String): String {
    if (ip.contains(':')) {
        val head = ip.substringBefore(':').takeIf(String::isNotBlank) ?: return "••••"
        return "$head:••••"
    }
    val parts = ip.split('.')
    return if (parts.size == 4) "${parts[0]}.${parts[1]}.••.••" else "••••••••"
}
