package io.singbox.compose.ui.flclash

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.LatencyTestBus
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.ui.compactDisplayName
import io.singbox.compose.ui.withoutNodeFlagEmoji
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
internal fun FlClashDashboard(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    callbacks: FlClashCallbacks,
    onOpenProxies: () -> Unit,
) {
    val traffic by ConnectionStateBus.traffic.collectAsStateWithLifecycle()
    val latency by LatencyTestBus.state.collectAsStateWithLifecycle()
    val colors = FlClashColors
    val selected = snapshot.selectedProfile ?: snapshot.selectedMihomoProfile?.let { profile ->
        io.singbox.compose.data.ProxyProfile(
            id = "external:${profile.id}",
            name = profile.name,
            type = io.singbox.compose.data.ProxyType.CUSTOM,
            host = "",
            port = 0,
            outbound = "{}",
        )
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connection.status, connection.startedAt) {
        while (connection.status == VpnStatus.CONNECTED) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val elapsed = if (connection.status == VpnStatus.CONNECTED && connection.startedAt > 0) {
        ((now - connection.startedAt) / 1_000).coerceAtLeast(0)
    } else {
        0
    }
    val runningNodeLatencies = snapshot.profiles.mapNotNull { it.latencyMs }
    val bestLatency = runningNodeLatencies.minOrNull()
    val averageLatency = runningNodeLatencies.takeIf { it.isNotEmpty() }?.average()?.toInt()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
        horizontalArrangement = Arrangement.spacedBy(FlClashDimens.GridSpacing),
        verticalArrangement = Arrangement.spacedBy(FlClashDimens.GridSpacing),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text(
                    "仪表盘",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    selected?.compactDisplayName().orEmpty().ifBlank { "尚未选择节点" },
                    modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FlClashStatusCard(
                connection = connection,
                elapsedSeconds = elapsed,
                onRestart = callbacks.onRestartConnection,
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FlClashModeCard(
                selected = snapshot.routing.mode,
                onSelect = callbacks.onRoutingMode,
            )
        }

        item {
            FlClashTrafficCard(
                up = traffic.uplink,
                down = traffic.downlink,
            )
        }

        item {
            FlClashLatencyCard(
                running = latency.running,
                completed = latency.completedCount,
                total = latency.totalCount,
                progress = latency.progress,
                best = bestLatency,
                average = averageLatency,
                connected = connection.status == VpnStatus.CONNECTED,
                onTest = callbacks.onRequestLatencyTest,
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            FlClashCurrentNodeCard(
                name = selected?.compactDisplayName().orEmpty().ifBlank { "未选择节点" },
                protocol = selected?.type?.label.orEmpty().ifBlank { "—" },
                latency = selected?.latencyMs,
                onClick = onOpenProxies,
            )
        }

    }
}

@Composable
private fun FlClashStatusCard(
    connection: VpnConnectionState,
    elapsedSeconds: Long,
    onRestart: () -> Unit,
) {
    val colors = FlClashColors
    val connected = connection.status == VpnStatus.CONNECTED
    val statusText = when (connection.status) {
        VpnStatus.CONNECTED -> "已连接"
        VpnStatus.CONNECTING -> "正在连接"
        VpnStatus.ERROR -> "连接失败"
        VpnStatus.DISCONNECTED -> "未连接"
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FlClashDimens.LargeCorner),
        color = if (connected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            FlClashDimens.CardBorderWidth,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(FlClashDimens.CardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(
                        if (connected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_power),
                    contentDescription = null,
                    tint = if (connected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (connected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (connected) {
                        "${connection.nodeName.withoutNodeFlagEmoji().ifBlank { "当前节点" }} · " +
                            formatElapsed(elapsedSeconds)
                    } else {
                        connection.message.ifBlank { "轻触右下角按钮开始连接" }
                    },
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (connected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (connected) {
                Text(
                    "重启",
                    modifier = Modifier
                        .clip(RoundedCornerShape(FlClashDimens.PillCorner))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .clickable(onClick = onRestart)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun FlClashModeCard(
    selected: RoutingMode,
    onSelect: (RoutingMode) -> Unit,
) {
    val modes = listOf(
        RoutingMode.RULES to "规则",
        RoutingMode.GLOBAL to "全局",
        RoutingMode.DIRECT to "直连",
    )
    FlClashPanel(
        title = "出站模式",
        subtitle = when (selected) {
            RoutingMode.RULES -> "按规则自动选择线路"
            RoutingMode.GLOBAL -> "全部流量通过当前节点"
            RoutingMode.DIRECT -> "全部流量直接连接"
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            modes.forEach { (mode, label) ->
                val active = mode == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(FlClashDimens.PillCorner))
                        .background(
                            if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        )
                        .clickable { onSelect(mode) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (active) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FlClashTrafficCard(up: Long, down: Long) {
    FlClashPanel(
        title = "实时流量",
        subtitle = "当前速率",
        modifier = Modifier.height(FlClashDimens.DashboardMetricCardHeight),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(FlClashDimens.DashboardMetricContentHeight),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlClashTrafficMetric(
                label = "上传",
                value = formatRate(up),
                color = MaterialTheme.colorScheme.secondary,
                symbol = "↑",
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(44.dp)
                    .background(
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    ),
            )
            FlClashTrafficMetric(
                label = "下载",
                value = formatRate(down),
                color = MaterialTheme.colorScheme.primary,
                symbol = "↓",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun FlClashLatencyCard(
    running: Boolean,
    completed: Int,
    total: Int,
    progress: Float,
    best: Int?,
    average: Int?,
    connected: Boolean,
    onTest: () -> Unit,
) {
    FlClashPanel(
        title = "延迟概览",
        subtitle = if (running) "$completed/$total" else "全部节点",
        modifier = Modifier.height(FlClashDimens.DashboardMetricCardHeight),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(FlClashDimens.DashboardMetricContentHeight),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        best?.let { "$it ms" } ?: "—",
                        style = MaterialTheme.typography.titleLarge,
                        color = flClashLatencyColor(best),
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        average?.let { "平均 $it ms" } ?: "暂无数据",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (running) "测速中" else "测速",
                    modifier = Modifier
                        .clip(RoundedCornerShape(FlClashDimens.PillCorner))
                        .background(
                            if (connected && !running) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        )
                        .clickable(enabled = connected && !running, onClick = onTest)
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (connected && !running) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (running) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(4.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                )
            }
        }
    }
}

@Composable
private fun FlClashCurrentNodeCard(
    name: String,
    protocol: String,
    latency: Int?,
    onClick: () -> Unit,
) {
    FlClashPanel(title = "当前节点", subtitle = "已选线路 · 点击管理", onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    protocol,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                latency?.let { "$it ms" } ?: "未测速",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                ),
                color = flClashLatencyColor(latency),
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun FlClashPanel(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    FlClashCard(modifier = modifier, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            if (onClick != null) FlClashChevron()
        }
        Text(
            subtitle,
            modifier = Modifier.padding(top = 1.dp, bottom = 10.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

@Composable
private fun FlClashTrafficMetric(
    label: String,
    value: String,
    color: Color,
    symbol: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(symbol, color = color, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun flClashLatencyColor(latency: Int?): Color {
    val colors = FlClashColors
    return when {
        latency == null -> colors.latencyUnavailable
        latency < 120 -> colors.latencyLow
        latency < 260 -> colors.latencyMedium
        else -> colors.latencyHigh
    }
}

private fun formatRate(value: Long): String {
    if (value < 1024) return "$value B/s"
    val kb = value / 1024.0
    if (kb < 1024) return String.format(Locale.getDefault(), "%.1f KB/s", kb)
    return String.format(Locale.getDefault(), "%.1f MB/s", kb / 1024.0)
}

private fun formatElapsed(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = seconds % 3600 / 60
    val remaining = seconds % 60
    return "%02d:%02d:%02d".format(hours, minutes, remaining)
}
