package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.ConnectionInfo
import io.singbox.compose.core.ConnectionLabels
import io.singbox.compose.core.ConnectionsBus
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.ui.design.AppSpacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// Keeps the traffic column from outgrowing the host/rule column on wide glyphs,
// large flow values, or a larger system font. Includes the 8dp start gap.
private val ConnectionTrafficColumnMaxWidth = 116.dp

private enum class ConnectionGroupTab {
    CONNECTED,
    DISCONNECTED,
}

@Composable
fun ConnectionsScreen(
    connection: VpnConnectionState,
    modifier: Modifier = Modifier,
    customRules: List<CustomRouteRule> = emptyList(),
    onDisconnectAll: () -> Unit,
) {
    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.SIGNAL_DESK) {
        SignalConnectionsScreen(
            connection = connection,
            modifier = modifier,
            customRules = customRules,
            onDisconnectAll = onDisconnectAll,
        )
        return
    }
    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.OBSIDIAN_GLASS) {
        ObsidianConnectionsScreen(
            connection = connection,
            modifier = modifier,
            customRules = customRules,
            onDisconnectAll = onDisconnectAll,
        )
        return
    }
    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.SKY_LAVENDER) {
        SkyLavenderConnectionsScreen(
            connection = connection,
            modifier = modifier,
            customRules = customRules,
            onDisconnectAll = onDisconnectAll,
        )
        return
    }
    val snapshot by ConnectionsBus.state.collectAsStateWithLifecycle()
    val active = snapshot.activeConnections
    val closed = snapshot.closedConnections
    val customRuleNames = remember(customRules) {
        customRules.associate { rule ->
            "custom-${rule.id.replace("-", "")}" to rule.name
        }
    }
    var selectedGroup by rememberSaveable {
        mutableStateOf(ConnectionGroupTab.CONNECTED)
    }
    var hideDirect by rememberSaveable { mutableStateOf(false) }
    var showDisconnectAllConfirm by rememberSaveable { mutableStateOf(false) }
    var selectedConnectionId by rememberSaveable { mutableStateOf<String?>(null) }
    val visibleActive = remember(active, hideDirect) {
        if (hideDirect) active.filterNot { it.direct } else active
    }
    val selectedConnection = remember(snapshot.connections, selectedConnectionId) {
        selectedConnectionId?.let { id ->
            snapshot.connections.firstOrNull { it.id == id }
        }
    }
    LaunchedEffect(selectedConnectionId, selectedConnection) {
        if (selectedConnectionId != null && selectedConnection == null) {
            selectedConnectionId = null
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal),
            ) {
                Spacer(Modifier.height(AppSpacing.Sm))
                ScreenHeader(
                    title = "连接",
                    iconRes = R.drawable.ic_page_link,
                    subtitle = "实时连接与流量",
                    actions = {
                        HeaderCapsuleButton(
                            text = "全部断开",
                            onClick = { showDisconnectAllConfirm = true },
                            enabled = active.isNotEmpty(),
                            destructive = true,
                            iconRes = R.drawable.ic_unlink,
                        )
                    },
                )
                Text(
                    connection.nodeName.withoutNodeFlagEmoji().ifBlank {
                        when (connection.status) {
                            VpnStatus.CONNECTED -> "实时连接监视"
                            VpnStatus.CONNECTING -> "正在建立连接"
                            VpnStatus.ERROR -> "连接失败"
                            VpnStatus.DISCONNECTED -> "实时连接监视"
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = AppTextSizes.ItemMeta,
                    ),
                    color = AppSemanticColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(AppSpacing.Sm))
                ConnectionCapsuleBar(
                    activeCount = active.size,
                    closedCount = closed.size,
                    selectedGroup = selectedGroup,
                    onSelectGroup = { selectedGroup = it },
                    uploadBytes = snapshot.activeUploadBytes,
                    downloadBytes = snapshot.activeDownloadBytes,
                )
                Spacer(Modifier.height(AppSpacing.Sm))
            }
        }
        when (selectedGroup) {
            ConnectionGroupTab.CONNECTED -> {
                if (active.isEmpty()) {
                    item(key = "active-empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.ScreenHorizontal),
                        ) {
                            ConnectionEmptyCard(
                                title = when (connection.status) {
                                    VpnStatus.CONNECTED -> "暂无活动连接"
                                    VpnStatus.CONNECTING -> "正在等待连接建立"
                                    else -> "VPN 尚未连接"
                                },
                                detail = when (connection.status) {
                                    VpnStatus.CONNECTED -> "打开应用或刷新网页后，连接会实时出现在这里。"
                                    VpnStatus.CONNECTING -> "连接建立后会自动显示域名、节点和流量。"
                                    else -> "连接 VPN 后，这里会显示当前访问的域名和流量。"
                                },
                            )
                        }
                    }
                } else {
                    item(key = "connected-toolbar", contentType = "toolbar") {
                        ConnectionToolbar(
                            visibleCount = visibleActive.size,
                            hideDirect = hideDirect,
                            onToggleDirect = { hideDirect = !hideDirect },
                        )
                    }
                    if (visibleActive.isEmpty()) {
                        item(key = "active-filter-empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppDimens.ScreenHorizontal),
                            ) {
                                ConnectionEmptyCard(
                                    title = "已隐藏全部直连连接",
                                    detail = "点击上方“显示直连”即可恢复查看。",
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = visibleActive,
                            key = { _, item -> "active-${item.id}" },
                            contentType = { _, _ -> "connection-row" },
                        ) { _, item ->
                            VirtualizedConnectionRow(
                                connection = item,
                                customRuleNames = customRuleNames,
                                onClick = { selectedConnectionId = item.id },
                            )
                        }
                    }
                }
            }
            ConnectionGroupTab.DISCONNECTED -> {
                if (closed.isEmpty()) {
                    item(key = "closed-empty") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppDimens.ScreenHorizontal),
                        ) {
                            ConnectionEmptyCard(
                                title = "暂无已断开记录",
                                detail = "本次 VPN 会话中关闭的连接会保留在这里，最多显示最近 50 条。",
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = closed,
                        key = { _, item -> "closed-${item.id}" },
                        contentType = { _, _ -> "connection-row" },
                    ) { _, item ->
                        VirtualizedConnectionRow(
                            connection = item,
                            customRuleNames = customRuleNames,
                            onClick = { selectedConnectionId = item.id },
                        )
                    }
                }
            }
        }
    }

    if (showDisconnectAllConfirm) {
        UnifiedDialog(
            title = "断开所有连接？",
            onDismissRequest = { showDisconnectAllConfirm = false },
            confirmText = "全部断开",
            onConfirm = {
                onDisconnectAll()
                showDisconnectAllConfirm = false
            },
        ) {
            Text(
                "将关闭当前 ${active.size} 条活动连接，VPN 本身保持连接。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
        }
    }
    if (selectedConnection != null) {
        ConnectionDetailDialog(
            connection = selectedConnection,
            customRuleNames = customRuleNames,
            onDismiss = { selectedConnectionId = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionCapsuleBar(
    activeCount: Int,
    closedCount: Int,
    selectedGroup: ConnectionGroupTab,
    onSelectGroup: (ConnectionGroupTab) -> Unit,
    uploadBytes: Long,
    downloadBytes: Long,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        ) {
            ConnectionGroupChip(
                iconRes = R.drawable.ic_nav_connections,
                text = "已连接 $activeCount",
                selected = selectedGroup == ConnectionGroupTab.CONNECTED,
                onClick = { onSelectGroup(ConnectionGroupTab.CONNECTED) },
            )
            ConnectionGroupChip(
                iconRes = R.drawable.ic_close,
                text = "已断开 $closedCount",
                selected = selectedGroup == ConnectionGroupTab.DISCONNECTED,
                onClick = { onSelectGroup(ConnectionGroupTab.DISCONNECTED) },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.Sm),
        ) {
            TrafficCapsule(
                iconRes = R.drawable.ic_arrow_up,
                value = ConnectionLabels.formatBytes(uploadBytes),
                contentDescription = "当前上传",
                tint = AppSemanticColors.blue,
            )
            TrafficCapsule(
                iconRes = R.drawable.ic_arrow_down,
                value = ConnectionLabels.formatBytes(downloadBytes),
                contentDescription = "当前下载",
                tint = AppSemanticColors.sage,
            )
        }
    }
}

@Composable
private fun ConnectionGroupChip(
    iconRes: Int,
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val deep = AppSemanticColors.accentStrong
    val contentColor = if (selected) {
        AppSemanticColors.onAccentStrong
    } else {
        AppSemanticColors.muted
    }
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(AppDimens.ChipCorner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(AppDimens.ChipCorner),
        color = if (selected) deep else MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
        border = if (selected) {
            null
        } else {
            BorderStroke(1.dp, AppSemanticColors.line.copy(alpha = 0.9f))
        },
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ConnectionToolbar(
    visibleCount: Int,
    hideDirect: Boolean,
    onToggleDirect: () -> Unit,
) {
    val semantic = AppSemanticColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = AppSpacing.Xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$visibleCount 条活动连接",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 11.sp,
                lineHeight = 14.sp,
            ),
            color = semantic.muted,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ConnectionActionChip(
            iconRes = if (hideDirect) R.drawable.ic_eye else R.drawable.ic_eye_off,
            text = if (hideDirect) "显示直连" else "隐藏直连",
            tint = semantic.blue,
            background = semantic.blueSoft,
            border = semantic.blue.copy(alpha = 0.24f),
            onClick = onToggleDirect,
        )
    }
}

@Composable
private fun ConnectionActionChip(
    iconRes: Int,
    text: String,
    tint: Color,
    background: Color,
    border: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.45f
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = background.copy(alpha = if (enabled) 1f else 0.55f),
        border = BorderStroke(1.dp, border.copy(alpha = border.alpha * alpha)),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = null,
                tint = tint.copy(alpha = alpha),
                modifier = Modifier.size(12.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = AppTextSizes.ItemMeta,
                    lineHeight = AppTextSizes.ItemMetaLine,
                    letterSpacing = 0.sp,
                ),
                color = tint.copy(alpha = alpha),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VirtualizedConnectionRow(
    connection: ConnectionInfo,
    customRuleNames: Map<String, String>,
    onClick: () -> Unit,
) {
    val dark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(AppDimens.CardCorner)
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = AppDimens.ListSpacing),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = AppDimens.CardElevation,
        border = BorderStroke(
            AppDimens.BorderWidth,
            AppSemanticColors.cardBorder(dark),
        ),
        tonalElevation = 0.dp,
    ) {
        ConnectionRow(connection, customRuleNames)
    }
}

@Composable
internal fun ConnectionDetailDialog(
    connection: ConnectionInfo,
    customRuleNames: Map<String, String>,
    onDismiss: () -> Unit,
) {
    val semantic = AppSemanticColors
    val statusText = if (connection.connected) "已连接" else "已断开"
    val statusTone = if (connection.connected) semantic.sage else semantic.subtle
    val statusBackground = if (connection.connected) {
        semantic.sageSoft
    } else {
        semantic.line.copy(alpha = 0.20f)
    }
    val ruleName = ConnectionLabels.ruleName(connection.rule, customRuleNames)
    val nodeName = connection.nodeName.withoutNodeFlagEmoji().ifBlank {
        if (connection.direct) "直连" else "当前节点"
    }
    val outboundMode = when {
        connection.direct -> "直连"
        nodeName == "拦截" -> "阻断"
        else -> "代理"
    }

    UnifiedDialog(
        title = "连接详情",
        onDismissRequest = onDismiss,
        confirmText = "关闭",
        onConfirm = onDismiss,
        contentScrollable = true,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(
                shape = CircleShape,
                color = statusBackground,
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusTone),
                    )
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusTone,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                ConnectionLabels.formatBytes(
                    connection.uploadBytes + connection.downloadBytes,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = semantic.muted,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            connection.host.ifBlank { "未知目标" },
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                lineHeight = 21.sp,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Text(
            connection.destination.ifBlank { "-" },
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
            ),
            color = semantic.muted,
        )
        Spacer(Modifier.height(10.dp))
        CompactDivider()
        ConnectionDetailRow("状态", statusText)
        CompactDivider()
        ConnectionDetailRow(
            "网络",
            connection.network.trim().uppercase().ifBlank { "-" },
        )
        CompactDivider()
        ConnectionDetailRow("协议", connection.protocol.ifBlank { "-" })
        CompactDivider()
        ConnectionDetailRow("节点", nodeName)
        CompactDivider()
        ConnectionDetailRow("出站方式", outboundMode)
        CompactDivider()
        ConnectionDetailRow("匹配规则", ruleName)
        CompactDivider()
        ConnectionDetailRow(
            "规则内容",
            connection.rule.trim().ifBlank { "-" },
            monospace = true,
        )
        CompactDivider()
        ConnectionDetailRow("上传", ConnectionLabels.formatBytes(connection.uploadBytes))
        CompactDivider()
        ConnectionDetailRow("下载", ConnectionLabels.formatBytes(connection.downloadBytes))
        CompactDivider()
        ConnectionDetailRow("建立时间", formatConnectionTime(connection.createdAt))
        if (!connection.connected) {
            CompactDivider()
            ConnectionDetailRow("断开时间", formatConnectionTime(connection.closedAt))
        }
        CompactDivider()
        ConnectionDetailRow("连接 ID", connection.id.ifBlank { "-" }, monospace = true)
    }
}

@Composable
private fun ConnectionDetailRow(
    label: String,
    value: String,
    monospace: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            modifier = Modifier.width(70.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
            ),
            color = AppSemanticColors.muted,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default,
            ),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (monospace) FontWeight.Normal else FontWeight.Medium,
        )
    }
}

private val CONNECTION_TIME_FORMATTER =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
        .withZone(ZoneId.systemDefault())

private fun formatConnectionTime(timestamp: Long): String {
    if (timestamp <= 0L) return "-"
    return CONNECTION_TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp))
}

@Composable
private fun TrafficCapsule(
    iconRes: Int,
    value: String,
    contentDescription: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(12.dp),
            )
            Text(
                value,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = tint,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ConnectionEmptyCard(
    title: String,
    detail: String,
) {
    val semantic = AppSemanticColors
    GroupedCard {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniBadge(
                tint = semantic.subtle,
                background = semantic.line.copy(alpha = 0.22f),
                iconRes = R.drawable.ic_nav_connections,
                size = 38.dp,
                corner = 13.dp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 11.dp),
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    detail,
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = semantic.muted,
                    letterSpacing = 0.sp,
                )
            }
        }
    }
}

internal enum class RuleTone {
    BLUE,
    SAND,
    SAGE,
    GRAY,
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionRow(
    connection: ConnectionInfo,
    customRuleNames: Map<String, String>,
) {
    val semantic = AppSemanticColors
    val ruleName = ConnectionLabels.ruleName(connection.rule, customRuleNames)
    val networkLabel = connection.network.trim().uppercase()
        .takeIf { it == "TCP" || it == "UDP" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // Host keeps its natural width when it fits. A rule pill that no
            // longer fits beside it wraps below instead of shrinking the host;
            // a very long host is ellipsized on its own full-width line.
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    connection.host,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 12.5.sp,
                        lineHeight = 16.sp,
                    ),
                    color = if (connection.connected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        semantic.muted
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_arrow_right)),
                        contentDescription = null,
                        tint = semantic.muted,
                        modifier = Modifier.size(12.dp),
                    )
                    ConnectionRulePill(
                        name = ruleName,
                        connected = connection.connected,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ConnectionNodePill(
                    nodeName = connection.nodeName,
                    connected = connection.connected,
                )
            }
        }
        Column(
            modifier = Modifier
                .widthIn(max = ConnectionTrafficColumnMaxWidth)
                .padding(start = 8.dp),
            horizontalAlignment = Alignment.End,
        ) {
            if (networkLabel != null) {
                ConnectionProtocolPill(
                    label = networkLabel,
                    connected = connection.connected,
                )
            }
            // Upload/download stay inline when they fit the bounded traffic
            // column and stack right-aligned when a value grows too wide.
            FlowRow(
                modifier = Modifier.padding(
                    top = if (networkLabel != null) 3.dp else 0.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                InlineTraffic(
                    iconRes = R.drawable.ic_arrow_up,
                    label = "上传",
                    value = ConnectionLabels.formatBytes(connection.uploadBytes),
                    tint = if (connection.connected) semantic.blue else semantic.subtle,
                )
                InlineTraffic(
                    iconRes = R.drawable.ic_arrow_down,
                    label = "下载",
                    value = ConnectionLabels.formatBytes(connection.downloadBytes),
                    tint = if (connection.connected) semantic.sage else semantic.subtle,
                )
            }
        }
    }
}

@Composable
private fun ConnectionNodePill(
    nodeName: String,
    connected: Boolean,
) {
    val semantic = AppSemanticColors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (connected) {
            semantic.sageSoft
        } else {
            semantic.line.copy(alpha = 0.22f)
        },
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(appIconRes(R.drawable.ic_nav_nodes)),
                contentDescription = null,
                tint = if (connected) semantic.sage else semantic.subtle,
                modifier = Modifier.size(10.dp),
            )
            Text(
                nodeName.withoutNodeFlagEmoji().ifBlank { "未知节点" },
                modifier = Modifier.padding(start = 3.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = AppTextSizes.ItemMeta,
                    lineHeight = AppTextSizes.ItemMetaLine,
                    letterSpacing = 0.sp,
                ),
                color = if (connected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    semantic.muted
                },
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ConnectionRulePill(
    name: String,
    connected: Boolean,
) {
    val semantic = AppSemanticColors
    val tone = if (connected) connectionRuleTone(name) else RuleTone.GRAY
    val background: Color
    val foreground: Color
    when (tone) {
        RuleTone.BLUE -> {
            background = semantic.blueSoft
            foreground = semantic.blue
        }
        RuleTone.SAND -> {
            background = semantic.sandSoft
            foreground = semantic.sand
        }
        RuleTone.SAGE -> {
            background = semantic.sageSoft
            foreground = semantic.sage
        }
        RuleTone.GRAY -> {
            background = semantic.line.copy(alpha = 0.24f)
            foreground = semantic.muted
        }
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background,
        tonalElevation = 0.dp,
    ) {
        Text(
            name,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = AppTextSizes.ItemMeta,
                lineHeight = AppTextSizes.ItemMetaLine,
                letterSpacing = 0.sp,
            ),
            color = foreground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ConnectionProtocolPill(
    label: String,
    connected: Boolean,
) {
    val semantic = AppSemanticColors
    val background = when {
        !connected -> semantic.line.copy(alpha = 0.22f)
        label == "UDP" -> semantic.sandSoft
        else -> semantic.blueSoft
    }
    val foreground = when {
        !connected -> semantic.muted
        label == "UDP" -> semantic.sand
        else -> semantic.blue
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = background,
        tonalElevation = 0.dp,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = AppTextSizes.ItemMeta,
                lineHeight = AppTextSizes.ItemMetaLine,
                letterSpacing = 0.25.sp,
            ),
            color = foreground,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun connectionRuleTone(name: String): RuleTone = when {
    name.contains("YouTube", ignoreCase = true) ||
        name.contains("Microsoft", ignoreCase = true) ||
        name.contains("OneDrive", ignoreCase = true) ||
        name.equals("AI", ignoreCase = true) -> RuleTone.BLUE
    name.contains("Google", ignoreCase = true) -> RuleTone.SAND
    name.contains("GitHub", ignoreCase = true) ||
        name.contains("Telegram", ignoreCase = true) ||
        name.contains("Steam", ignoreCase = true) ||
        name.contains("Apple", ignoreCase = true) -> RuleTone.SAGE
    name.contains("直连") ||
        name.contains("默认") ||
        name.contains("国外") ||
        name.contains("局域网") -> RuleTone.GRAY
    else -> RuleTone.BLUE
}

@Composable
private fun InlineTraffic(
    iconRes: Int,
    label: String,
    value: String,
    tint: androidx.compose.ui.graphics.Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            painterResource(appIconRes(iconRes)),
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(10.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = AppTextSizes.ItemMeta,
                lineHeight = AppTextSizes.ItemMetaLine,
            ),
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
