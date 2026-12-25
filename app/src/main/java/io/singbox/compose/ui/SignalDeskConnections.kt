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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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

private enum class SignalConnectionTab {
    ACTIVE,
    CLOSED,
}

@Composable
internal fun SignalConnectionsScreen(
    connection: VpnConnectionState,
    modifier: Modifier = Modifier,
    customRules: List<CustomRouteRule> = emptyList(),
    onDisconnectAll: () -> Unit,
) {
    val p = signalPalette()
    val snapshot by ConnectionsBus.state.collectAsStateWithLifecycle()
    val active = snapshot.activeConnections
    val closed = snapshot.closedConnections
    val customRuleNames = remember(customRules) {
        customRules.associate { rule ->
            "custom-${rule.id.replace("-", "")}" to rule.name
        }
    }
    var selectedTab by rememberSaveable { mutableStateOf(SignalConnectionTab.ACTIVE) }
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
    val nodeName = connection.nodeName.withoutNodeFlagEmoji()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "signal-connections-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SignalTabHeader(
                    title = "连接",
                    subtitle = "实时流量与活动连接",
                    actions = {
                        SignalCapsuleButton(
                            text = "全部断开",
                            onClick = { showDisconnectAllConfirm = true },
                            enabled = active.isNotEmpty(),
                            tone = SignalButtonTone.DANGER,
                            iconRes = R.drawable.ic_unlink,
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                SignalCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 11.dp, bottom = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.surface2)
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            SignalTabSegment(
                                label = "活动",
                                count = active.size,
                                active = selectedTab == SignalConnectionTab.ACTIVE,
                                onClick = { selectedTab = SignalConnectionTab.ACTIVE },
                            )
                            SignalTabSegment(
                                label = "已断开",
                                count = closed.size,
                                active = selectedTab == SignalConnectionTab.CLOSED,
                                onClick = { selectedTab = SignalConnectionTab.CLOSED },
                            )
                        }
                        if (nodeName.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                SignalFlag(connection.nodeName, size = 16.dp)
                                Text(
                                    nodeName,
                                    style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                                    color = p.muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(p.lineSoft),
                    )
                    Spacer(Modifier.height(9.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(15.dp),
                    ) {
                        SignalSummaryMetric(
                            label = "上传",
                            dotColor = p.skyInk,
                            value = formatTraffic(snapshot.activeUploadBytes),
                        )
                        SignalSummaryMetric(
                            label = "下载",
                            dotColor = p.ok,
                            value = formatTraffic(snapshot.activeDownloadBytes),
                        )
                        Spacer(Modifier.weight(1f))
                        Row(
                            modifier = Modifier.height(22.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                        ) {
                            val heights = listOf(7, 13, 9, 18, 11, 22, 14, 19, 10, 16)
                            heights.forEachIndexed { index, h ->
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .height(h.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(
                                            if (index % 2 == 0) p.sky else p.ok.copy(alpha = 0.75f),
                                        ),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 36.dp)
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        when (selectedTab) {
                            SignalConnectionTab.ACTIVE -> "${visibleActive.size} 条活动连接"
                            SignalConnectionTab.CLOSED -> "${closed.size} 条已断开连接"
                        },
                        style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                        color = p.muted,
                    )
                    if (selectedTab == SignalConnectionTab.ACTIVE) {
                        Surface(
                            onClick = { hideDirect = !hideDirect },
                            shape = RoundedCornerShape(9.dp),
                            color = p.skySoft,
                            border = BorderStroke(1.dp, p.skyLine),
                            tonalElevation = 0.dp,
                        ) {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 26.dp)
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    painterResource(appIconRes(
                                        if (hideDirect) R.drawable.ic_eye else R.drawable.ic_eye_off,
                                    )),
                                    contentDescription = null,
                                    tint = p.skyInk,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    if (hideDirect) "显示直连" else "隐藏直连",
                                    style = signalBodyStyle(10.5.sp, FontWeight.Bold),
                                    color = p.skyInk,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        when (selectedTab) {
            SignalConnectionTab.ACTIVE -> {
                if (active.isEmpty()) {
                    item(key = "signal-active-empty") {
                        SignalConnectionEmpty(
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
                } else if (visibleActive.isEmpty()) {
                    item(key = "signal-filter-empty") {
                        SignalConnectionEmpty(
                            title = "已隐藏全部直连连接",
                            detail = "点击上方“显示直连”即可恢复查看。",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = visibleActive,
                        key = { _, item -> "signal-active-${item.id}" },
                        contentType = { _, _ -> "signal-connection-row" },
                    ) { index, item ->
                        SignalConnectionSheetRow(
                            connection = item,
                            customRuleNames = customRuleNames,
                            first = index == 0,
                            last = index == visibleActive.lastIndex,
                            onClick = { selectedConnectionId = item.id },
                        )
                    }
                }
            }
            SignalConnectionTab.CLOSED -> {
                if (closed.isEmpty()) {
                    item(key = "signal-closed-empty") {
                        SignalConnectionEmpty(
                            title = "暂无已断开记录",
                            detail = "本次 VPN 会话中关闭的连接会保留在这里，最多显示最近 50 条。",
                        )
                    }
                } else {
                    itemsIndexed(
                        items = closed,
                        key = { _, item -> "signal-closed-${item.id}" },
                        contentType = { _, _ -> "signal-connection-row" },
                    ) { index, item ->
                        SignalConnectionSheetRow(
                            connection = item,
                            customRuleNames = customRuleNames,
                            first = index == 0,
                            last = index == closed.lastIndex,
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
                color = p.muted,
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

@Composable
private fun SignalTabSegment(
    label: String,
    count: Int,
    active: Boolean,
    onClick: () -> Unit,
) {
    val p = signalPalette()
    Row(
        modifier = Modifier
            .heightIn(min = 28.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) p.ink else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val color = if (active) p.paper else p.muted
        Text(
            label,
            style = signalBodyStyle(11.5.sp, FontWeight.Bold),
            color = color,
            maxLines = 1,
        )
        Text(
            count.toString(),
            style = signalDisplayStyle(12.sp, FontWeight.Bold, 0.sp, 12.sp),
            color = color,
        )
    }
}

@Composable
private fun SignalSummaryMetric(
    label: String,
    dotColor: Color,
    value: String,
) {
    val p = signalPalette()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                label,
                style = signalBodyStyle(10.5.sp, FontWeight.SemiBold),
                color = p.muted,
                maxLines = 1,
            )
        }
        Text(
            value,
            style = signalDisplayStyle(15.5.sp, FontWeight.Bold, (-0.1).sp, 15.5.sp),
            color = p.ink,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalConnectionSheetRow(
    connection: ConnectionInfo,
    customRuleNames: Map<String, String>,
    first: Boolean,
    last: Boolean,
    onClick: () -> Unit,
) {
    val p = signalPalette()
    val ruleName = ConnectionLabels.ruleName(connection.rule, customRuleNames)
    val networkLabel = connection.network.trim().uppercase()
        .takeIf { it == "TCP" || it == "UDP" }
    val ruleTone = if (connection.connected) connectionRuleTone(ruleName) else RuleTone.GRAY
    val (ruleBg, ruleFg) = when (ruleTone) {
        RuleTone.BLUE -> p.skySoft to p.skyInk
        RuleTone.SAND -> p.sandSoft to p.sandInk
        RuleTone.SAGE -> p.okSoft to p.ok
        RuleTone.GRAY -> p.surface2 to p.muted
    }
    val nodeText = connection.nodeName.withoutNodeFlagEmoji()
    val isDirect = connection.direct || nodeText.isBlank() || nodeText == "直连"
    val nodeBg = if (isDirect || !connection.connected) p.surface2 else p.okSoft
    val nodeFg = if (isDirect || !connection.connected) p.muted else p.ok
    val shape = sheetItemShape(24.dp, first, last)

    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = shape,
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 13.dp, end = 13.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        connection.host.ifBlank { "未知目标" },
                        style = signalBodyStyle(13.sp, FontWeight.Bold),
                        color = if (connection.direct) p.ink2 else p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_arrow_right)),
                        contentDescription = null,
                        tint = p.subtle,
                        modifier = Modifier.size(11.dp),
                    )
                }
                FlowRow(
                    modifier = Modifier.padding(top = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SignalPill(
                        text = ruleName.ifBlank { "-" },
                        foreground = ruleFg,
                        background = ruleBg,
                        fontSize = 10.sp,
                    )
                    SignalPill(
                        text = if (isDirect) "直连" else nodeText.ifBlank { "未知节点" },
                        foreground = nodeFg,
                        background = nodeBg,
                        fontSize = 10.sp,
                    )
                }
            }
            Column(
                modifier = Modifier.padding(start = 8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (networkLabel != null) {
                    val (protoBg, protoFg) = when (networkLabel) {
                        "TCP" -> p.skySoft to p.skyInk
                        "UDP" -> p.sandSoft to p.sandInk
                        else -> p.surface2 to p.muted
                    }
                    SignalPill(
                        text = networkLabel,
                        foreground = protoFg,
                        background = protoBg,
                        fontSize = 9.5.sp,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        corner = 6.dp,
                        minHeight = 18.dp,
                    )
                }
                Row(
                    modifier = Modifier.padding(top = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        "↑ ${ConnectionLabels.formatBytes(connection.uploadBytes)}",
                        style = signalMonoStyle(9.8.sp, FontWeight.SemiBold),
                        color = if (connection.connected) p.skyInk else p.subtle,
                        maxLines = 1,
                    )
                    Text(
                        "↓ ${ConnectionLabels.formatBytes(connection.downloadBytes)}",
                        style = signalMonoStyle(9.8.sp, FontWeight.SemiBold),
                        color = if (connection.connected) p.ok else p.subtle,
                        maxLines = 1,
                    )
                }
            }
        }
        if (!last) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(p.lineSoft),
            )
        }
        }
    }
}

@Composable
private fun SignalConnectionEmpty(
    title: String,
    detail: String,
) {
    val p = signalPalette()
    SignalCard(
        modifier = Modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalTile(
                iconRes = R.drawable.ic_nav_connections,
                tone = SignalTone.SKY,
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
                    style = signalBodyStyle(13.5.sp, FontWeight.Bold),
                    color = p.ink,
                )
                Text(
                    detail,
                    modifier = Modifier.padding(top = 3.dp),
                    style = signalBodyStyle(10.5.sp, FontWeight.Medium),
                    color = p.muted,
                )
            }
        }
    }
}
