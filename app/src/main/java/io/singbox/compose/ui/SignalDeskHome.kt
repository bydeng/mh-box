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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import io.singbox.compose.core.ProxyGroupState
import io.singbox.compose.core.ProxyGroupsBus
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.IpInfoCache
import io.singbox.compose.data.IpInfoService
import io.singbox.compose.data.PublicIpInfo
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.UnlockService
import io.singbox.compose.data.UnlockState
import io.singbox.compose.data.UnlockTestStore
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun findNodeLatency(groups: List<ProxyGroupState>, nodeName: String): Int? {
    if (nodeName.isBlank()) return null
    val target = nodeName.withoutNodeFlagEmoji()
    return groups
        .asSequence()
        .flatMap { it.options.asSequence() }
        .firstOrNull { it.name == nodeName || it.name.withoutNodeFlagEmoji() == target }
        ?.delayMs
}

@Composable
internal fun rememberCurrentNodeLatency(nodeName: String): Int? {
    val groupsState by ProxyGroupsBus.state.collectAsStateWithLifecycle()
    return remember(groupsState.groups, nodeName) {
        findNodeLatency(groupsState.groups, nodeName)
    }
}

@Composable
internal fun SignalHomeScreen(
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
        SignalHomeHead(
            kernelVersion = BuildConfig.CORE_VERSION,
            onImportConfig = onImportConfig,
        )
        Spacer(Modifier.height(11.dp))
        SignalHero(
            connection = connection,
            selectedName = selectedName,
            latencyMs = latencyMs,
            uptimeNow = uptimeNow,
            runtimeMode = snapshot.settings.runtimeMode,
            proxyPort = snapshot.settings.proxyPort,
            onToggle = onToggleConnection,
        )
        Spacer(Modifier.height(9.dp))
        SignalHomeConfigCard(
            snapshot = snapshot,
            onClick = onOpenConfig,
        )
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SignalHomeIpCard(modifier = Modifier.weight(1f))
            SignalHomeUnlockCard(
                modifier = Modifier.weight(1f),
                onClick = onOpenUnlockTest,
            )
        }
        Spacer(Modifier.height(9.dp))
        SignalHomeKernelCard(
            snapshot = snapshot,
            connection = connection,
            onRestartConnection = onRestartConnection,
            onOpenRules = onOpenRules,
        )
    }
}

@Composable
private fun SignalHomeHead(
    kernelVersion: String,
    onImportConfig: () -> Unit,
) {
    val p = signalPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SignalBrandMark(size = 36.dp, corner = 12.dp, iconSize = 21.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp),
        ) {
            Text(
                "MHX-BOX",
                style = signalDisplayStyle(19.sp, FontWeight.Bold, 0.3.sp, 19.sp),
                color = p.ink,
            )
            Text(
                "mihomo 内核 ${formatKernelVersion(kernelVersion)}",
                modifier = Modifier.padding(top = 4.dp),
                style = signalBodyStyle(10.5.sp, FontWeight.Medium),
                color = p.muted,
            )
        }
        SignalIconButton(
            iconRes = R.drawable.ic_import_config,
            contentDescription = "导入完整配置",
            onClick = onImportConfig,
        )
    }
}

private data class SignalHeroColors(
    val brush: Brush,
    val border: Color,
    val signal: Color,
    val signalInk: Color,
    val text: Color,
    val muted: Color,
    val line: Color,
    val up: Color,
    val down: Color,
    val colored: Boolean,
)

@Composable
private fun signalHeroColors(connection: VpnConnectionState): SignalHeroColors {
    val p = signalPalette()
    val dark = p.dark
    return when (connection.status) {
        VpnStatus.CONNECTED -> SignalHeroColors(
            brush = Brush.linearGradient(listOf(Color(0xFF0E3A2F), Color(0xFF08271F))),
            border = Color.White.copy(alpha = 0.07f),
            signal = Color(0xFFD9F36A),
            signalInk = Color(0xFF16290D),
            text = p.heroText,
            muted = p.heroMuted,
            line = p.heroLine,
            up = Color(0xFFB7D8F0),
            down = Color(0xFFD9F36A),
            colored = true,
        )
        VpnStatus.CONNECTING -> SignalHeroColors(
            brush = Brush.linearGradient(listOf(Color(0xFF1C609B), Color(0xFF0B3152))),
            border = Color.White.copy(alpha = 0.07f),
            signal = Color(0xFFB7D8F0),
            signalInk = Color(0xFF0E2E47),
            text = p.heroText,
            muted = p.heroMuted,
            line = p.heroLine,
            up = Color(0xFFDCEEFB),
            down = Color(0xFFD9F36A),
            colored = true,
        )
        VpnStatus.ERROR -> SignalHeroColors(
            brush = Brush.linearGradient(listOf(Color(0xFF552A24), Color(0xFF2B1513))),
            border = Color.White.copy(alpha = 0.07f),
            signal = Color(0xFFFF8A66),
            signalInk = Color(0xFF3A140D),
            text = p.heroText,
            muted = p.heroMuted,
            line = p.heroLine,
            up = Color(0xFFFFD2C2),
            down = Color(0xFFFFD166),
            colored = true,
        )
        VpnStatus.DISCONNECTED -> SignalHeroColors(
            brush = Brush.linearGradient(listOf(p.surface, p.surface)),
            border = p.line,
            signal = if (dark) p.lime else p.forest,
            signalInk = if (dark) Color(0xFF13260F) else p.lime,
            text = p.ink,
            muted = p.muted,
            line = p.lineSoft,
            up = p.skyInk,
            down = p.ok,
            colored = false,
        )
    }
}

@Composable
private fun SignalHero(
    connection: VpnConnectionState,
    selectedName: String,
    latencyMs: Int?,
    uptimeNow: State<Long>,
    runtimeMode: RuntimeMode,
    proxyPort: Int,
    onToggle: () -> Unit,
) {
    val p = signalPalette()
    val colors = signalHeroColors(connection)
    val connected = connection.status == VpnStatus.CONNECTED
    val connecting = connection.status == VpnStatus.CONNECTING
    val error = connection.status == VpnStatus.ERROR
    val statusText = when (connection.status) {
        VpnStatus.CONNECTED -> "已连接"
        VpnStatus.CONNECTING -> "正在连接"
        VpnStatus.ERROR -> "连接失败"
        VpnStatus.DISCONNECTED -> "未连接"
    }
    val elapsed = if (connected && connection.startedAt > 0) {
        ((uptimeNow.value - connection.startedAt) / 1_000).coerceAtLeast(0)
    } else {
        0L
    }
    val headline = if (connected) formatSignalElapsed(elapsed) else statusText
    val label = when {
        connected -> "已连接时长"
        connecting -> "正在建立隧道"
        error -> "连接异常"
        else -> "等待连接"
    }
    val nodeName = connection.nodeName.ifBlank {
        if (connected || connecting) selectedName else ""
    }
    val nodeDisplay = nodeName.withoutNodeFlagEmoji()
    val code = if (runtimeMode == RuntimeMode.VPN) {
        "TUN 01 / 172.19.0.2"
    } else {
        "PROXY / 127.0.0.1:$proxyPort"
    }
    val traffic by ConnectionStateBus.traffic.collectAsStateWithLifecycle()
    val activeTraffic = connected || connecting
    val uploadSeries = rememberSignalTrafficSeries(traffic.uplink, activeTraffic)
    val downloadSeries = rememberSignalTrafficSeries(traffic.downlink, activeTraffic)
    val (upNumber, upUnit) = splitRate(traffic.uplink)
    val (downNumber, downUnit) = splitRate(traffic.downlink)

    val pulse = rememberLoop(
        active = connected || connecting,
        initial = 1f,
        target = if (connecting) 1.06f else 1.035f,
        durationMs = if (connecting) 520 else 1_150,
        easing = FastOutSlowInEasing,
        reverse = true,
        label = "signalPowerPulse",
    )
    val ripple = rememberLoop(
        active = connected || connecting,
        initial = 0f,
        target = 1f,
        durationMs = if (connecting) 1_400 else 2_800,
        easing = LinearEasing,
        reverse = false,
        label = "signalPowerRipple",
    )
    val spin = rememberLoop(
        active = colors.colored,
        initial = 0f,
        target = 360f,
        durationMs = if (connecting) 8_000 else 28_000,
        easing = LinearEasing,
        reverse = false,
        label = "signalRingSpin",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedScale = animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(180),
        label = "signalPowerPressed",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(30.dp))
            .background(colors.brush)
            .border(1.dp, colors.border, RoundedCornerShape(30.dp)),
    ) {
        if (colors.colored) {
            SignalHeroArt(
                signal = colors.signal,
                sky = Color(0xFFB7D8F0),
                modifier = Modifier.matchParentSize(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = colors.signal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, colors.signal.copy(alpha = 0.28f)),
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 26.dp)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(colors.signal),
                        )
                        Text(
                            statusText,
                            style = signalBodyStyle(11.sp, FontWeight.Bold),
                            color = colors.signal,
                        )
                    }
                }
                Text(
                    code,
                    style = signalMonoStyle(10.sp, FontWeight.Medium, 0.2.sp),
                    color = colors.muted,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 122.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        label,
                        style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                        color = colors.muted,
                    )
                    Text(
                        headline,
                        modifier = Modifier.padding(top = 5.dp),
                        style = if (connected) {
                            signalDisplayStyle(52.sp, FontWeight.Bold, (-1).sp, 52.sp)
                        } else {
                            signalDisplayStyle(24.sp, FontWeight.ExtraBold, (-0.3).sp, 29.sp)
                        },
                        color = colors.text,
                        maxLines = 1,
                    )
                    Row(
                        modifier = Modifier
                            .padding(top = if (connected) 8.dp else 7.dp)
                            .heightIn(min = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (nodeDisplay.isNotBlank()) {
                            SignalFlag(nodeName, size = 18.dp)
                            Text(
                                nodeDisplay,
                                style = signalBodyStyle(13.sp, FontWeight.SemiBold),
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (latencyMs != null) {
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = colors.signal.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, colors.signal.copy(alpha = 0.26f)),
                                    tonalElevation = 0.dp,
                                ) {
                                    Text(
                                        "$latencyMs ms",
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        style = signalMonoStyle(10.5.sp, FontWeight.SemiBold),
                                        color = colors.signal,
                                        maxLines = 1,
                                    )
                                }
                            }
                        } else {
                            Text(
                                when {
                                    connecting -> "正在准备节点"
                                    error -> connection.message.ifBlank { "当前节点不可用" }
                                    else -> "轻触电源键，建立加密隧道"
                                },
                                style = signalBodyStyle(12.sp, FontWeight.Medium),
                                color = colors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(start = 6.dp),
                ) {
                    Box(
                        modifier = Modifier.size(108.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (colors.colored) {
                            Canvas(
                                modifier = Modifier
                                    .size(108.dp)
                                    .graphicsLayer { rotationZ = spin.value },
                            ) {
                                drawCircle(
                                    color = colors.signal.copy(alpha = 0.38f),
                                    radius = size.minDimension / 2f - 1.dp.toPx(),
                                    style = Stroke(
                                        width = 1.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(
                                            floatArrayOf(5.dp.toPx(), 5.dp.toPx()),
                                        ),
                                    ),
                                )
                            }
                            Canvas(modifier = Modifier.size(108.dp)) {
                                val progress = ripple.value
                                val radius = (42.dp + (progress * 10f).dp).toPx()
                                drawCircle(
                                    color = colors.signal.copy(alpha = 0.46f * (1f - progress)),
                                    radius = radius,
                                    style = Stroke(width = 1.dp.toPx()),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .graphicsLayer {
                                    val scale = pulse.value * pressedScale.value
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(CircleShape)
                                .background(colors.signal)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current,
                                    onClick = onToggle,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painterResource(appIconRes(
                                    if (connecting) R.drawable.ic_power_connecting else R.drawable.ic_power,
                                )),
                                contentDescription = when {
                                    connected -> "断开连接"
                                    connecting -> "正在连接，点击断开"
                                    else -> "连接"
                                },
                                tint = colors.signalInk,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                    Text(
                        when {
                            connected -> "轻触断开"
                            connecting -> "轻触取消"
                            error -> "轻触重试"
                            else -> "轻触连接"
                        },
                        modifier = Modifier.padding(top = 2.dp),
                        style = signalBodyStyle(10.sp, FontWeight.Medium),
                        color = colors.muted,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (colors.colored) Color(0xFF051813).copy(alpha = 0.42f) else p.surface2)
                    .border(1.dp, colors.line, RoundedCornerShape(18.dp)),
            ) {
                SignalHeroTrafficMetric(
                    label = "上传",
                    iconRes = R.drawable.ic_arrow_up,
                    number = upNumber,
                    unit = upUnit,
                    accent = colors.up,
                    unitColor = colors.muted,
                    valueColor = colors.text,
                    series = uploadSeries,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(colors.line),
                )
                SignalHeroTrafficMetric(
                    label = "下载",
                    iconRes = R.drawable.ic_arrow_down,
                    number = downNumber,
                    unit = downUnit,
                    accent = colors.down,
                    unitColor = colors.muted,
                    valueColor = colors.text,
                    series = downloadSeries,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SignalHeroTrafficMetric(
    label: String,
    iconRes: Int,
    number: String,
    unit: String,
    accent: Color,
    unitColor: Color,
    valueColor: Color,
    series: List<Float>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 11.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    painterResource(appIconRes(iconRes)),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(11.dp),
                )
                Text(
                    label,
                    style = signalBodyStyle(10.5.sp, FontWeight.SemiBold),
                    color = accent,
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    number,
                    style = signalDisplayStyle(19.sp, FontWeight.Bold, (-0.2).sp, 19.sp),
                    color = valueColor,
                    maxLines = 1,
                )
                Text(
                    unit,
                    modifier = Modifier.padding(start = 2.dp, bottom = 1.dp),
                    style = signalBodyStyle(9.5.sp, FontWeight.Medium),
                    color = unitColor,
                    maxLines = 1,
                )
            }
        }
        SignalSparkline(
            points = series,
            color = accent,
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .padding(top = 2.dp),
        )
    }
}

@Composable
private fun SignalHeroArt(
    signal: Color,
    sky: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val cx = w - 70.dp.toPx()
        val cy = 108.dp.toPx()
        drawCircle(
            color = signal.copy(alpha = 0.20f),
            radius = 54.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawCircle(
            color = signal.copy(alpha = 0.20f),
            radius = 78.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(
                width = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(3.dp.toPx(), 6.dp.toPx()),
                ),
            ),
        )
        drawCircle(
            color = signal.copy(alpha = 0.42f),
            radius = 96.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx()),
        )
        val flow = Path().apply {
            moveTo(-10.dp.toPx(), 204.dp.toPx())
            cubicTo(
                58.dp.toPx(), 176.dp.toPx(),
                104.dp.toPx(), 228.dp.toPx(),
                172.dp.toPx(), 202.dp.toPx(),
            )
            cubicTo(
                240.dp.toPx(), 168.dp.toPx(),
                272.dp.toPx(), 168.dp.toPx(),
                (w + 12.dp.toPx()), 196.dp.toPx(),
            )
        }
        drawPath(
            path = flow,
            color = signal.copy(alpha = 0.42f),
            style = Stroke(
                width = 1.5.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(2.dp.toPx(), 7.dp.toPx()),
                ),
            ),
        )
        val flow2 = Path().apply {
            moveTo(-10.dp.toPx(), 220.dp.toPx())
            cubicTo(
                70.dp.toPx(), 198.dp.toPx(),
                130.dp.toPx(), 242.dp.toPx(),
                212.dp.toPx(), 220.dp.toPx(),
            )
            cubicTo(
                280.dp.toPx(), 204.dp.toPx(),
                310.dp.toPx(), 200.dp.toPx(),
                (w + 12.dp.toPx()), 214.dp.toPx(),
            )
        }
        drawPath(
            path = flow2,
            color = sky.copy(alpha = 0.18f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }
}

@Composable
private fun SignalHomeConfigCard(
    snapshot: UiSnapshot,
    onClick: () -> Unit,
) {
    val p = signalPalette()
    val selected = snapshot.selectedMihomoProfile
    val subtitle = if (selected != null) {
        "${selected.name} · 共 ${snapshot.mihomoProfiles.size} 个配置"
    } else {
        "尚未启用配置 · 点击导入"
    }
    SignalCard(
        shape = RoundedCornerShape(22.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalTile(
                iconRes = R.drawable.ic_page_nodes,
                tone = SignalTone.SAND,
                size = 38.dp,
                corner = 13.dp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp),
            ) {
                Text(
                    "当前配置",
                    style = signalBodyStyle(14.5.sp, FontWeight.Bold),
                    color = p.ink,
                )
                Text(
                    subtitle,
                    modifier = Modifier.padding(top = 3.dp),
                    style = signalBodyStyle(11.sp, FontWeight.Medium),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = "进入配置管理",
                tint = p.subtle,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun SignalHomeIpCard(modifier: Modifier = Modifier) {
    val p = signalPalette()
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
        else -> maskIpForSignal(current.ip)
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

    SignalCard(
        modifier = modifier.height(118.dp),
        shape = RoundedCornerShape(22.dp),
        onClick = { refresh() },
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "出口 IP",
                style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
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
                    painterResource(appIconRes(
                        if (showIp) R.drawable.ic_eye_off else R.drawable.ic_eye,
                    )),
                    contentDescription = if (showIp) "隐藏 IP" else "显示 IP",
                    tint = p.subtle,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (current != null && current.countryCode.isNotBlank()) {
                    SignalFlag(current.countryCode, size = 18.dp)
                }
                Text(
                    current?.country?.takeIf(String::isNotBlank) ?: "未知地区",
                    style = signalBodyStyle(14.5.sp, FontWeight.Bold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                ipDisplay,
                modifier = Modifier.padding(top = 5.dp),
                style = signalMonoStyle(13.5.sp, FontWeight.SemiBold, 0.1.sp),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            sub,
            modifier = Modifier.padding(top = 6.dp),
            style = signalMonoStyle(10.sp, FontWeight.Medium),
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun maskIpForSignal(ip: String): String {
    if (ip.contains(':')) {
        val head = ip.substringBefore(':').takeIf(String::isNotBlank) ?: return "••••"
        return "$head:••••"
    }
    val parts = ip.split('.')
    return if (parts.size == 4) {
        "${parts[0]}.${parts[1]}.••.••"
    } else {
        "••••••••"
    }
}

@Composable
private fun SignalHomeUnlockCard(
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val p = signalPalette()
    val context = LocalContext.current
    val store = remember(context) { UnlockTestStore(context) }
    val results = remember { store.load() }
    val services = remember { UnlockService.entries }
    val okCount = services.count { results[it]?.state == UnlockState.YES }

    SignalCard(
        modifier = modifier.height(118.dp),
        shape = RoundedCornerShape(22.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                "解锁测试",
                style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = "进入解锁测试",
                tint = p.subtle,
                modifier = Modifier.size(15.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    okCount.toString(),
                    style = signalDisplayStyle(30.sp, FontWeight.Bold, (-0.5).sp, 27.sp),
                    color = p.ink,
                )
                Text(
                    "/ ${services.size} 项支持",
                    modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                    style = signalBodyStyle(11.sp, FontWeight.SemiBold),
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
                                UnlockState.YES -> p.ok
                                UnlockState.RISKY, UnlockState.SOON -> p.sand
                                UnlockState.NO, UnlockState.FAILED -> p.rose
                                else -> p.line
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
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
}

@Composable
private fun SignalHomeKernelCard(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onRestartConnection: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val p = signalPalette()
    val clashInfo by ClashInfoBus.state.collectAsStateWithLifecycle()
    val running = connection.status == VpnStatus.CONNECTED ||
        connection.status == VpnStatus.CONNECTING
    val systemProxyAddress = if (snapshot.settings.runtimeMode == RuntimeMode.PROXY) {
        "127.0.0.1:${snapshot.settings.proxyPort}"
    } else {
        "172.19.0.2"
    }
    val rulesValue = clashInfo.rulesCount?.let { formatNumber(it) } ?: "-"

    SignalCard(
        shape = RoundedCornerShape(22.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalTile(
                iconRes = R.drawable.ic_sync,
                tone = SignalTone.OK,
                size = 30.dp,
                corner = 10.dp,
            )
            Text(
                "mihomo 内核",
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
                style = signalBodyStyle(13.5.sp, FontWeight.Bold),
                color = p.ink,
                maxLines = 1,
            )
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (running) p.okSoft else p.surface2,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 23.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (running) p.ok else p.subtle),
                    )
                    Text(
                        if (running) "运行中" else "未运行",
                        style = signalBodyStyle(10.sp, FontWeight.Bold),
                        color = if (running) p.ok else p.muted,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            SignalIconButton(
                iconRes = R.drawable.ic_restart,
                contentDescription = "重启内核",
                onClick = onRestartConnection,
                enabled = running,
                size = 30.dp,
                iconSize = 14.dp,
            )
        }
        Spacer(Modifier.height(9.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SignalSpecTile(
                    label = "内核版本",
                    value = formatKernelVersion(BuildConfig.CORE_VERSION),
                    modifier = Modifier.weight(1f),
                )
                SignalSpecTile(
                    label = "混合代理端口",
                    value = snapshot.settings.proxyPort.toString(),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SignalSpecTile(
                    label = "系统代理地址",
                    value = systemProxyAddress,
                    mono = true,
                    modifier = Modifier.weight(1f),
                )
                SignalSpecTile(
                    label = "规则数量",
                    value = rulesValue,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenRules),
                )
            }
        }
    }
}

@Composable
private fun SignalSpecTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    mono: Boolean = false,
) {
    val p = signalPalette()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(p.surface2)
            .padding(start = 9.dp, end = 9.dp, top = 6.dp, bottom = 7.dp),
    ) {
        Text(
            label,
            style = signalBodyStyle(9.5.sp, FontWeight.SemiBold),
            color = p.muted,
            maxLines = 1,
        )
        Text(
            value,
            modifier = Modifier.padding(top = 2.dp),
            style = if (mono) {
                signalMonoStyle(12.sp, FontWeight.Bold, (-0.1).sp)
            } else {
                signalDisplayStyle(14.sp, FontWeight.Bold, 0.sp, 16.sp)
            },
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun formatSignalElapsed(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val remaining = seconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(Locale.US, hours, minutes, remaining)
    } else {
        "%02d:%02d".format(Locale.US, minutes, remaining)
    }
}
