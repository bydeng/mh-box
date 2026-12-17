package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.UiSnapshot
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onToggleConnection: () -> Unit,
    onOpenNodes: () -> Unit,
    onOpenRouting: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onUpdateAllSubscriptions: () -> Unit,
) {
    val selected = snapshot.selectedProfile ?: snapshot.selectedMihomoProfile?.let { profile ->
        ProxyProfile(
            id = "external:${profile.id}",
            name = profile.name,
            type = io.singbox.compose.data.ProxyType.CUSTOM,
            host = "",
            port = 0,
            outbound = "{}",
        )
    }
    val favorites = snapshot.profiles.filter { it.favorite && it.id != selected?.id }
    val semantic = AppSemanticColors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = 24.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        ScreenHeader(
            title = "首页",
            iconRes = R.drawable.ic_page_home,
            subtitle = "安全连接中心",
            actions = {
                HeaderIconButton(
                    onClick = onUpdateAllSubscriptions,
                    iconRes = R.drawable.ic_sync,
                    contentDescription = "更新全部订阅",
                    enabled = snapshot.subscriptions.isNotEmpty(),
                )
            },
        )
        Spacer(Modifier.height(10.dp))

        ConnectionHero(
            connection = connection,
            selected = selected,
            onToggle = onToggleConnection,
        )

        Spacer(Modifier.height(11.dp))
        TrafficStats(connectionStatus = connection.status)
        Spacer(Modifier.height(13.dp))
        CurrentLineCard(
            profile = selected,
            routingMode = snapshot.routing.mode,
            onOpenNodes = onOpenNodes,
            onOpenRouting = onOpenRouting,
        )

        Spacer(Modifier.height(16.dp))
        SectionLabel(
            text = "常用节点",
            modifier = Modifier.padding(horizontal = 4.dp),
            trailing = {
                HeaderCapsuleButton(
                    text = "管理",
                    onClick = onOpenNodes,
                )
            },
        )
        Spacer(Modifier.height(3.dp))
        if (favorites.isEmpty()) {
            GroupedCard {
                Text(
                    "暂无常用节点",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.subtle,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                favorites.forEach { profile ->
                    NodeCard(
                        profile = profile,
                        selected = false,
                        onClick = { onSelectProfile(profile.id) },
                        onFavorite = { onFavorite(profile.id, !profile.favorite) },
                        onMore = onOpenNodes,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectionHero(
    connection: VpnConnectionState,
    selected: ProxyProfile?,
    onToggle: () -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val connected = connection.status == VpnStatus.CONNECTED
    val connecting = connection.status == VpnStatus.CONNECTING
    val statusText = when (connection.status) {
        VpnStatus.CONNECTED -> "已连接"
        VpnStatus.CONNECTING -> "正在连接"
        VpnStatus.ERROR -> "连接失败"
        VpnStatus.DISCONNECTED -> "未连接"
    }
    val statusTargetColor = when (connection.status) {
        VpnStatus.CONNECTED -> semantic.statusConnected
        VpnStatus.CONNECTING -> semantic.blue
        VpnStatus.ERROR -> semantic.rose
        VpnStatus.DISCONNECTED -> semantic.muted
    }
    val statusColor by animateColorAsState(
        targetValue = statusTargetColor,
        animationSpec = tween(220),
        label = "connectionStatusColor",
    )
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connection.status, connection.startedAt) {
        while (connection.status == VpnStatus.CONNECTED) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val elapsed = if (connected && connection.startedAt > 0) {
        ((now - connection.startedAt) / 1_000).coerceAtLeast(0)
    } else {
        0L
    }
    val detail = when {
        connected -> formatElapsed(elapsed)
        connection.message.isNotBlank() -> connection.message
        connection.status == VpnStatus.CONNECTING -> selected?.compactDisplayName().orEmpty()
        else -> "轻触电源按钮开始连接"
    }

    val (powerDuration, powerTargetScale) = when {
        connecting -> 520 to 1.05f
        connected -> 1_150 to 1.035f
        else -> 1_600 to 1.025f
    }
    val motion = rememberInfiniteTransition(label = "connectionMotion")
    val powerPulse = motion.animateFloat(
        initialValue = 1f,
        targetValue = powerTargetScale,
        animationSpec = infiniteRepeatable(
            animation = tween(powerDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "powerPulseScale",
    )
    val ringScale = motion.animateFloat(
        initialValue = 0.975f,
        targetValue = 1.018f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ringScale",
    )

    val (orbitDuration, orbitTargetAlpha) = when {
        connecting -> 1_050 to 0.96f
        connected -> 5_800 to 0.68f
        else -> 8_000 to 0.18f
    }
    val orbitRotation = motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(orbitDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbitRotation",
    )
    val orbitAlpha = animateFloatAsState(
        targetValue = orbitTargetAlpha,
        animationSpec = tween(280),
        label = "orbitAlpha",
    )

    val rippleProgress = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2_100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rippleProgress",
    )
    val connectingRotation = motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "connectingRotation",
    )

    val sheenDuration = if (connected) 4_600 else 6_000
    val sheenProgress = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(sheenDuration, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "heroSheenProgress",
    )
    val highlightRotation = motion.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "powerHighlightRotation",
    )
    val highlightAlpha = animateFloatAsState(
        targetValue = if (connected) 1f else 0f,
        animationSpec = tween(280),
        label = "powerHighlightAlpha",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressedScale = animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = tween(180),
        label = "powerPressedScale",
    )
    val powerColors = when {
        connecting -> if (dark) {
            listOf(semantic.powerConnectingStart, semantic.powerConnectingEnd)
        } else {
            listOf(semantic.powerConnectingStart, semantic.powerConnectingEnd)
        }
        connected -> if (dark) {
            listOf(semantic.powerConnectedStart, semantic.powerConnectedEnd)
        } else {
            listOf(semantic.powerConnectedStart, semantic.powerConnectedEnd)
        }
        else -> if (dark) {
            listOf(semantic.powerIdleStart, semantic.powerIdleEnd)
        } else {
            listOf(semantic.powerIdleStart, semantic.powerIdleEnd)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(31.dp))
            .background(
                Brush.linearGradient(listOf(semantic.heroStart, semantic.heroEnd)),
            )
            .border(
                1.dp,
                if (dark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.72f),
                RoundedCornerShape(31.dp),
            ),
    ) {
        HeroSheen(
            progress = sheenProgress,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(172.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(162.dp)
                        .graphicsLayer {
                            val scale = ringScale.value
                            scaleX = scale
                            scaleY = scale
                            alpha = 0.72f +
                                ((scale - 0.975f) / (1.018f - 0.975f)).coerceIn(0f, 1f) * 0.28f
                        }
                        .clip(CircleShape)
                        .background(
                            if (dark) semantic.sage.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.20f),
                        )
                        .border(
                            1.dp,
                            semantic.sage.copy(alpha = if (dark) 0.24f else 0.15f),
                            CircleShape,
                        ),
                )
                Box(
                    Modifier
                        .size(132.dp)
                        .clip(CircleShape)
                        .background(
                            if (dark) semantic.sage.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.28f),
                        )
                        .border(1.dp, semantic.sage.copy(alpha = 0.13f), CircleShape),
                )
                OrbitArc(
                    modifier = Modifier.size(162.dp),
                    rotation = orbitRotation,
                    opacity = orbitAlpha,
                    blue = semantic.blue,
                    sage = semantic.sage,
                )
                if (connecting) {
                    ConnectingRipples(
                        progress = rippleProgress,
                        color = semantic.sage,
                        modifier = Modifier.size(172.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .graphicsLayer {
                            val scale = powerPulse.value * pressedScale.value
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(CircleShape)
                        .background(Brush.linearGradient(powerColors))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = onToggle,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    PowerHighlight(
                        rotation = highlightRotation,
                        opacity = highlightAlpha,
                        modifier = Modifier.matchParentSize(),
                    )
                    Icon(
                        painterResource(
                            if (connecting) R.drawable.ic_power_connecting else R.drawable.ic_power,
                        ),
                        contentDescription = when {
                            connected -> "断开连接"
                            connecting -> "正在连接，点击断开"
                            else -> "连接"
                        },
                        tint = Color.White,
                        modifier = Modifier
                            .size(34.dp)
                            .graphicsLayer {
                                rotationZ = if (connecting) connectingRotation.value else 0f
                            },
                    )
                }
            }
            Text(
                statusText,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = statusColor,
            )
            Text(
                detail,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (connected) 12.sp else 11.sp,
                    letterSpacing = 0.sp,
                ),
                color = if (connection.status == VpnStatus.ERROR) semantic.rose else semantic.muted,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HeroSheen(
    progress: State<Float>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val value = progress.value
        val opacity = when {
            value < 0.38f -> 0f
            value < 0.50f -> (value - 0.38f) / 0.12f * 0.7f
            value < 0.72f -> 0.7f * (1f - (value - 0.50f) / 0.22f)
            else -> 0f
        }
        if (opacity > 0f) {
            val bandWidth = size.width * 0.48f
            val left = -0.942f * size.width + value * 2.21f * size.width
            val band = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    Color.White.copy(alpha = 0.16f * opacity),
                    Color.Transparent,
                ),
                startX = left,
                endX = left + bandWidth,
            )
            rotate(
                degrees = 17f,
                pivot = Offset(size.width / 2f, size.height / 2f),
            ) {
                drawRect(
                    brush = band,
                    topLeft = Offset(left, -size.height * 0.42f),
                    size = Size(bandWidth, size.height * 1.9f),
                )
            }
        }
    }
}

@Composable
private fun OrbitArc(
    rotation: State<Float>,
    opacity: State<Float>,
    blue: Color,
    sage: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier.graphicsLayer {
            rotationZ = rotation.value
            alpha = opacity.value
        },
    ) {
        val strokeWidth = 2.dp.toPx()
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
        val style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        drawArc(
            color = blue.copy(alpha = 0.12f),
            startAngle = 205f,
            sweepAngle = 66f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style,
        )
        drawArc(
            color = blue.copy(alpha = 0.42f),
            startAngle = 268f,
            sweepAngle = 38f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style,
        )
        drawArc(
            color = sage.copy(alpha = 0.92f),
            startAngle = 304f,
            sweepAngle = 42f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = style,
        )
    }
}

@Composable
private fun ConnectingRipples(
    progress: State<Float>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val baseRadius = 66.dp.toPx()
        val style = Stroke(width = 1.dp.toPx())
        repeat(3) { index ->
            val phase = (progress.value - index * 0.343f + 1f) % 1f
            val scale = 0.72f + phase * (1.36f - 0.72f)
            val opacity = 0.68f * (1f - phase)
            drawCircle(
                color = color.copy(alpha = 0.42f * opacity),
                radius = baseRadius * scale,
                style = style,
            )
        }
    }
}

@Composable
private fun PowerHighlight(
    rotation: State<Float>,
    opacity: State<Float>,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier.graphicsLayer { alpha = opacity.value },
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val colors = listOf(
            Color.Transparent,
            Color.Transparent,
            Color.White.copy(alpha = 0.24f),
            Color.Transparent,
        )
        rotate(degrees = rotation.value, pivot = center) {
            drawCircle(
                brush = Brush.sweepGradient(colors = colors, center = center),
                radius = size.minDimension / 2f,
                center = center,
            )
        }
    }
}

@Composable
private fun TrafficStats(connectionStatus: VpnStatus) {
    val traffic by io.singbox.compose.core.ConnectionStateBus.traffic.collectAsStateWithLifecycle()
    val semantic = AppSemanticColors
    val connecting = connectionStatus == VpnStatus.CONNECTING
    val connected = connectionStatus == VpnStatus.CONNECTED
    val flowDuration = when {
        connecting -> 850
        connected -> 625
        else -> 1_600
    }
    val motion = rememberInfiniteTransition(label = "trafficMotion")
    val flow = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(flowDuration, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "trafficFlowProgress",
    )
    val valuePulse = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "trafficValuePulse",
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TrafficValueCard(
            iconRes = R.drawable.ic_arrow_up,
            value = formatRate(traffic.uplink),
            label = "上传",
            tint = semantic.blue,
            background = semantic.blueSoft,
            connecting = connecting,
            connected = connected,
            flow = flow,
            valuePulse = valuePulse,
            modifier = Modifier.weight(1f),
        )
        TrafficValueCard(
            iconRes = R.drawable.ic_arrow_down,
            value = formatRate(traffic.downlink),
            label = "下载",
            tint = semantic.sage,
            background = semantic.sageSoft,
            connecting = connecting,
            connected = connected,
            flow = flow,
            valuePulse = valuePulse,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TrafficValueCard(
    @DrawableRes iconRes: Int,
    value: String,
    label: String,
    tint: Color,
    background: Color,
    connecting: Boolean,
    connected: Boolean,
    flow: State<Float>,
    valuePulse: State<Float>,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(AppDimens.CardCorner),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(
            AppDimens.BorderWidth,
            AppSemanticColors.cardBorder(LocalIsDarkTheme.current),
        ),
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(29.dp)
                    .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                    .background(background),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer {
                            val phase = flow.value
                            translationY = when {
                                connecting -> (-1f + phase * 2f).dp.toPx()
                                connected -> (phase * 1.5f).dp.toPx()
                                else -> 0f
                            }
                            alpha = when {
                                connecting -> 0.55f + phase * 0.45f
                                connected -> 0.72f + phase * 0.28f
                                else -> 1f
                            }
                        },
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        lineHeight = 11.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = AppSemanticColors.subtle,
                    maxLines = 1,
                )
                Text(
                    value,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .graphicsLayer {
                            alpha = if (connected) {
                                0.88f + valuePulse.value * 0.12f
                            } else {
                                1f
                            }
                        },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CurrentLineCard(
    profile: ProxyProfile?,
    routingMode: RoutingMode,
    onOpenNodes: () -> Unit,
    onOpenRouting: () -> Unit,
) {
    val semantic = AppSemanticColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppDimens.LargeCardCorner))
            .clickable(onClick = onOpenNodes),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
        border = if (LocalIsDarkTheme.current) {
            BorderStroke(1.dp, semantic.line.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionBadge(profile?.name.orEmpty(), 42.dp, 15.dp, 21.sp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp),
            ) {
                Text(
                    profile?.listDisplayName().orEmpty().ifBlank { "尚未选择节点" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (profile != null) {
                    Text(
                        buildString {
                            append(profile.type.label)
                            profile.latencyMs?.let { append(" · $it ms") }
                        },
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = semantic.muted,
                        letterSpacing = 0.sp,
                    )
                }
            }
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                    .clickable(onClick = onOpenRouting),
                shape = RoundedCornerShape(AppDimens.BadgeCorner),
                color = semantic.blueSoft,
                tonalElevation = 0.dp,
            ) {
                Text(
                    when (routingMode) {
                        RoutingMode.RULES -> "规则分流"
                        RoutingMode.GLOBAL -> "全局代理"
                        RoutingMode.DIRECT -> "直接连接"
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = semantic.blue,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Icon(
                painterResource(R.drawable.ic_arrow_forward),
                contentDescription = null,
                modifier = Modifier
                    .padding(start = 5.dp)
                    .size(15.dp),
                tint = semantic.subtle,
            )
        }
    }
}

@Composable
internal fun CompactDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(AppSemanticColors.line.copy(alpha = 0.55f)),
    )
}

@Composable
internal fun RegionBadge(name: String, size: androidx.compose.ui.unit.Dp = 38.dp, corner: androidx.compose.ui.unit.Dp = 13.dp, fontSize: androidx.compose.ui.unit.TextUnit = 14.sp) {
    val region = RegionCatalog.resolve(name)
    val flagRes = regionFlagResource(region?.code)
    val flag = regionFlag(name)
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            flagRes != null -> Image(
                painterResource(flagRes),
                contentDescription = null,
                modifier = Modifier.size(size),
                contentScale = ContentScale.Crop,
            )
            region != null -> RegionFlag(
                code = region.code,
                modifier = Modifier.size(size),
            )
            else -> Text(
                flag ?: regionCode(name),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = if (flag != null) (size.value * 0.46f).sp else fontSize,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.sp,
                ),
                color = if (flag != null) Color.Unspecified else AppSemanticColors.muted,
            )
        }
    }
}

private fun regionCode(value: String): String {
    return recognizedRegionCode(value)
        ?: value.trim().take(2).uppercase().ifBlank { "—" }
}

private fun regionFlag(value: String): String? {
    val trimmed = value.trimStart()
    if (trimmed.isNotEmpty()) {
        val first = trimmed.codePointAt(0)
        val secondIndex = Character.charCount(first)
        if (first in 0x1F1E6..0x1F1FF && secondIndex < trimmed.length) {
            val second = trimmed.codePointAt(secondIndex)
            if (second in 0x1F1E6..0x1F1FF) {
                return String(Character.toChars(first)) + String(Character.toChars(second))
            }
        }
    }
    val code = recognizedRegionCode(value) ?: return null
    return flagOf(code[0], code[1])
}

private fun regionFlagResource(code: String?): Int? = when (code) {
    "HK" -> R.drawable.ic_flag_hk
    "JP" -> R.drawable.ic_flag_jp
    "SG" -> R.drawable.ic_flag_sg
    "US" -> R.drawable.ic_flag_us
    "KR" -> R.drawable.ic_flag_kr
    "TW" -> R.drawable.ic_flag_tw
    "GB" -> R.drawable.ic_flag_gb
    "DE" -> R.drawable.ic_flag_de
    "AU" -> R.drawable.ic_flag_au
    "CA" -> R.drawable.ic_flag_ca
    "FR" -> R.drawable.ic_flag_fr
    "IN" -> R.drawable.ic_flag_in
    "MY" -> R.drawable.ic_flag_my
    "NL" -> R.drawable.ic_flag_nl
    "RU" -> R.drawable.ic_flag_ru
    "TR" -> R.drawable.ic_flag_tr
    "BR" -> R.drawable.ic_flag_br
    "CN" -> R.drawable.ic_flag_cn
    "MO" -> R.drawable.ic_flag_mo
    "TH" -> R.drawable.ic_flag_th
    "PH" -> R.drawable.ic_flag_ph
    "ES" -> R.drawable.ic_flag_es
    "PL" -> R.drawable.ic_flag_pl
    "VN" -> R.drawable.ic_flag_vn
    else -> null
}

private fun recognizedRegionCode(value: String): String? =
    RegionCatalog.resolve(value)?.code

private fun flagOf(first: Char, second: Char): String {
    fun indicator(letter: Char): String =
        String(Character.toChars(0x1F1E6 + (letter.uppercaseChar() - 'A')))
    return indicator(first) + indicator(second)
}

private fun ProxyProfile.listDisplayName(): String {
    return compactDisplayName()
}

private fun formatElapsed(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val remaining = seconds % 60
    return "%02d:%02d:%02d".format(hours, minutes, remaining)
}
