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
import androidx.compose.ui.graphics.Brush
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
internal fun ObsidianHomeScreen(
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
            .padding(bottom = 26.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        ObsidianHomeHeader(
            kernelVersion = BuildConfig.CORE_VERSION,
            onImportConfig = onImportConfig,
        )
        Spacer(Modifier.height(12.dp))
        ObsidianHeroCard(
            connection = connection,
            selectedName = selectedName,
            latencyMs = latencyMs,
            uptimeNow = uptimeNow,
            runtimeMode = snapshot.settings.runtimeMode,
            proxyPort = snapshot.settings.proxyPort,
            onToggle = onToggleConnection,
        )
        Spacer(Modifier.height(10.dp))
        ObsidianHomeConfigCard(
            snapshot = snapshot,
            onClick = onOpenConfig,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ObsidianHomeIpCard(modifier = Modifier.weight(1f))
            ObsidianHomeUnlockCard(
                modifier = Modifier.weight(1f),
                onClick = onOpenUnlockTest,
            )
        }
        Spacer(Modifier.height(10.dp))
        ObsidianHomeKernelCard(
            snapshot = snapshot,
            connection = connection,
            onRestartConnection = onRestartConnection,
            onOpenRules = onOpenRules,
        )
    }
}

@Composable
private fun ObsidianHomeHeader(
    kernelVersion: String,
    onImportConfig: () -> Unit,
) {
    val p = obsidianPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ObsidianBrandMark(size = 36.dp, corner = 12.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
        ) {
            Text(
                "MHX-BOX",
                style = obsidianBodyStyle(18.sp, FontWeight.ExtraBold, 0.2.sp),
                color = p.ink,
            )
            Text(
                "mihomo 内核 ${formatKernelVersion(kernelVersion)}",
                modifier = Modifier.padding(top = 2.dp),
                style = obsidianMonoStyle(10.5.sp, FontWeight.Medium),
                color = p.muted,
            )
        }
        ObsidianIconButton(
            iconRes = R.drawable.ic_import_config,
            contentDescription = "导入完整配置",
            onClick = onImportConfig,
        )
    }
}

@Composable
private fun ObsidianHeroCard(
    connection: VpnConnectionState,
    selectedName: String,
    latencyMs: Int?,
    uptimeNow: State<Long>,
    runtimeMode: RuntimeMode,
    proxyPort: Int,
    onToggle: () -> Unit,
) {
    val p = obsidianPalette()
    val connected = connection.status == VpnStatus.CONNECTED
    val connecting = connection.status == VpnStatus.CONNECTING
    val error = connection.status == VpnStatus.ERROR
    val elapsed = if (connected && connection.startedAt > 0) {
        ((uptimeNow.value - connection.startedAt) / 1_000).coerceAtLeast(0)
    } else {
        0L
    }
    val statusColor = when (connection.status) {
        VpnStatus.CONNECTED -> p.mint
        VpnStatus.CONNECTING -> p.cyan
        VpnStatus.ERROR -> p.rose
        VpnStatus.DISCONNECTED -> p.muted
    }
    val statusText = when (connection.status) {
        VpnStatus.CONNECTED -> "● 已连接"
        VpnStatus.CONNECTING -> "● 正在连接"
        VpnStatus.ERROR -> "● 连接失败"
        VpnStatus.DISCONNECTED -> "○ 未连接"
    }
    val headline = if (connected) formatObsidianElapsed(elapsed) else when (connection.status) {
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
        label = "obsOrbPulse",
    )
    val ripple = rememberLoop(
        active = connected || connecting,
        initial = 0f,
        target = 1f,
        durationMs = if (connecting) 1_350 else 2_600,
        easing = LinearEasing,
        reverse = false,
        label = "obsOrbRipple",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedScale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = tween(160),
        label = "obsOrbPressed",
    )
    val orbBrush = when (connection.status) {
        VpnStatus.CONNECTED -> Brush.linearGradient(listOf(p.cyan, p.mint))
        VpnStatus.CONNECTING -> Brush.linearGradient(listOf(p.cyan, Color(0xFF0284C7)))
        VpnStatus.ERROR -> Brush.linearGradient(listOf(p.rose, Color(0xFFBE123C)))
        VpnStatus.DISCONNECTED -> Brush.linearGradient(
            if (p.dark) listOf(Color(0xFF334155), Color(0xFF1E293B))
            else listOf(Color(0xFF475569), Color(0xFF334155)),
        )
    }
    val orbIconTint = when (connection.status) {
        VpnStatus.DISCONNECTED -> Color.White
        VpnStatus.ERROR -> Color.White
        else -> p.onCyan
    }

    ObsidianGlassCard(
        shape = RoundedCornerShape(24.dp),
        borderColor = if (connected) p.cyan.copy(alpha = 0.34f) else p.border,
        contentPadding = PaddingValues(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        statusText,
                        style = obsidianBodyStyle(11.5.sp, FontWeight.Bold),
                        color = statusColor,
                    )
                    Text(
                        channelCode,
                        style = obsidianMonoStyle(10.5.sp, FontWeight.Medium),
                        color = p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    headline,
                    modifier = Modifier.padding(top = 6.dp),
                    style = if (connected) {
                        obsidianMonoStyle(27.sp, FontWeight.ExtraBold, (-0.5).sp)
                    } else {
                        obsidianBodyStyle(23.sp, FontWeight.ExtraBold, (-0.3).sp)
                    },
                    color = p.ink,
                    maxLines = 1,
                )
                Row(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .heightIn(min = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (nodeDisplay.isNotBlank()) {
                        SignalFlag(nodeName, size = 18.dp)
                        Text(
                            nodeDisplay,
                            style = obsidianBodyStyle(13.sp, FontWeight.SemiBold),
                            color = p.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (latencyMs != null) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = p.mintSoft,
                                tonalElevation = 0.dp,
                            ) {
                                Text(
                                    "$latencyMs ms",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = obsidianMonoStyle(10.5.sp, FontWeight.Bold),
                                    color = p.mint,
                                )
                            }
                        }
                    } else {
                        Text(
                            when {
                                connecting -> "正在准备节点…"
                                error -> connection.message.ifBlank { "当前节点不可用" }
                                else -> "轻触右侧电源键开始连接"
                            },
                            style = obsidianBodyStyle(12.sp, FontWeight.Medium),
                            color = if (error) p.rose else p.muted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier.size(90.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (connected || connecting) {
                        Canvas(modifier = Modifier.size(90.dp)) {
                            val r = (34.dp + (ripple.value * 10f).dp).toPx()
                            drawCircle(
                                color = statusColor.copy(alpha = 0.42f * (1f - ripple.value)),
                                radius = r,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = if (connected || connecting) 0.16f else 0.08f))
                            .border(
                                1.dp,
                                statusColor.copy(alpha = if (connected || connecting) 0.40f else 0.18f),
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .graphicsLayer {
                                    val s = pulse.value * pressedScale
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(CircleShape)
                                .background(orbBrush)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current,
                                    onClick = onToggle,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(
                                    appIconRes(
                                        if (connecting) R.drawable.ic_power_connecting else R.drawable.ic_power,
                                    ),
                                ),
                                contentDescription = when {
                                    connected -> "断开连接"
                                    connecting -> "取消连接"
                                    else -> "开始连接"
                                },
                                tint = orbIconTint,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
                Text(
                    when {
                        connected -> "轻触断开"
                        connecting -> "轻触取消"
                        error -> "轻触重试"
                        else -> "轻触连接"
                    },
                    style = obsidianBodyStyle(10.5.sp, FontWeight.SemiBold),
                    color = p.muted,
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(p.border),
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("↓ 下载", style = obsidianBodyStyle(11.sp, FontWeight.SemiBold), color = p.muted)
                Text(
                    "$downNum $downUnit",
                    style = obsidianMonoStyle(14.5.sp, FontWeight.ExtraBold),
                    color = p.cyan,
                )
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("↑ 上传", style = obsidianBodyStyle(11.sp, FontWeight.SemiBold), color = p.muted)
                Text(
                    "$upNum $upUnit",
                    style = obsidianMonoStyle(14.5.sp, FontWeight.ExtraBold),
                    color = p.mint,
                )
            }
        }
        ObsidianDualSparkline(
            downSeries = downSeries,
            upSeries = upSeries,
            downColor = p.cyan,
            upColor = p.mint,
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .padding(top = 6.dp),
        )
    }
}

@Composable
private fun ObsidianHomeConfigCard(
    snapshot: UiSnapshot,
    onClick: () -> Unit,
) {
    val p = obsidianPalette()
    val selected = snapshot.selectedMihomoProfile
    val title = if (selected != null) "当前配置 · ${selected.name}" else "当前配置 · 尚未启用"
    val subtitle = if (selected != null) {
        "共 ${snapshot.mihomoProfiles.size} 个配置 · 支持订阅覆写"
    } else {
        "点击导入或管理完整 mihomo 配置"
    }
    ObsidianGlassCard(
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.cyanSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(appIconRes(R.drawable.ic_page_nodes)),
                    contentDescription = null,
                    tint = p.cyan,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
            ) {
                Text(
                    title,
                    style = obsidianBodyStyle(14.sp, FontWeight.Bold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 2.dp),
                    style = obsidianBodyStyle(11.5.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = "进入配置管理",
                tint = p.subtle,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun ObsidianHomeIpCard(modifier: Modifier = Modifier) {
    val p = obsidianPalette()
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
        else -> maskObsidianIp(current.ip)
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

    ObsidianGlassCard(
        modifier = modifier.height(120.dp),
        shape = RoundedCornerShape(20.dp),
        onClick = { refresh() },
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "出口 IP",
                style = obsidianBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable { showIp = !showIp },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(
                        appIconRes(if (showIp) R.drawable.ic_eye_off else R.drawable.ic_eye),
                    ),
                    contentDescription = if (showIp) "隐藏 IP" else "显示 IP",
                    tint = p.subtle,
                    modifier = Modifier.size(15.dp),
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
                style = obsidianBodyStyle(14.sp, FontWeight.Bold),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            ipDisplay,
            modifier = Modifier.padding(top = 4.dp),
            style = obsidianMonoStyle(13.sp, FontWeight.SemiBold),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            sub,
            modifier = Modifier.padding(top = 5.dp),
            style = obsidianMonoStyle(10.sp, FontWeight.Medium),
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ObsidianHomeUnlockCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = obsidianPalette()
    val context = LocalContext.current
    val store = remember(context) { UnlockTestStore(context) }
    val results = remember { store.load() }
    val services = remember { UnlockService.entries }
    val okCount = services.count { results[it]?.state == UnlockState.YES }

    ObsidianGlassCard(
        modifier = modifier.height(120.dp),
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "解锁测试",
                style = obsidianBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = "进入解锁测试",
                tint = p.subtle,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                okCount.toString(),
                style = obsidianMonoStyle(27.sp, FontWeight.ExtraBold, (-0.5).sp),
                color = p.ink,
            )
            Text(
                "/ ${services.size} 项支持",
                modifier = Modifier.padding(start = 4.dp, bottom = 3.dp),
                style = obsidianBodyStyle(11.sp, FontWeight.SemiBold),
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
private fun ObsidianHomeKernelCard(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onRestartConnection: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val p = obsidianPalette()
    val clashInfo by ClashInfoBus.state.collectAsStateWithLifecycle()
    val rulesText = clashInfo.rulesCount?.let { "${formatNumber(it)} 条 ›" } ?: "查看规则 ›"
    val canRestart = connection.status == VpnStatus.CONNECTED ||
        connection.status == VpnStatus.CONNECTING

    ObsidianGlassCard(
        shape = RoundedCornerShape(20.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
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
                    Text("混合端口", style = obsidianBodyStyle(10.5.sp, FontWeight.Medium), color = p.muted)
                    Text(
                        snapshot.settings.proxyPort.toString(),
                        modifier = Modifier.padding(top = 2.dp),
                        style = obsidianMonoStyle(13.5.sp, FontWeight.Bold),
                        color = p.ink,
                    )
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenRules)
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    Text("路由规则", style = obsidianBodyStyle(10.5.sp, FontWeight.Medium), color = p.muted)
                    Text(
                        rulesText,
                        modifier = Modifier.padding(top = 2.dp),
                        style = obsidianBodyStyle(13.5.sp, FontWeight.Bold),
                        color = p.cyan,
                    )
                }
            }
            ObsidianPillButton(
                text = "重启内核",
                onClick = onRestartConnection,
                enabled = canRestart,
                iconRes = R.drawable.ic_restart,
            )
        }
    }
}

private fun formatObsidianElapsed(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

private fun maskObsidianIp(ip: String): String {
    if (ip.contains(':')) {
        val head = ip.substringBefore(':').takeIf(String::isNotBlank) ?: return "••••"
        return "$head:••••"
    }
    val parts = ip.split('.')
    return if (parts.size == 4) "${parts[0]}.${parts[1]}.••.••" else "••••••••"
}
