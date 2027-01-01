package io.singbox.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

private enum class SkyConnTab {
    ACTIVE,
    CLOSED,
}

@Composable
internal fun SkyLavenderConnectionsScreen(
    connection: VpnConnectionState,
    modifier: Modifier = Modifier,
    customRules: List<CustomRouteRule> = emptyList(),
    onDisconnectAll: () -> Unit,
) {
    val p = skyPalette()
    val snapshot by ConnectionsBus.state.collectAsStateWithLifecycle()
    val active = snapshot.activeConnections
    val closed = snapshot.closedConnections
    val customRuleNames = remember(customRules) {
        customRules.associate { rule ->
            "custom-${rule.id.replace("-", "")}" to rule.name
        }
    }
    var selectedTab by rememberSaveable { mutableStateOf(SkyConnTab.ACTIVE) }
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

    val nodeSubtitle = connection.nodeName.withoutNodeFlagEmoji().takeIf(String::isNotBlank)
        ?.let { "当前节点 · $it" }
        ?: when (connection.status) {
            VpnStatus.CONNECTED -> "实时连接监视"
            VpnStatus.CONNECTING -> "正在建立连接"
            VpnStatus.ERROR -> "连接失败"
            VpnStatus.DISCONNECTED -> "实时连接监视"
        }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "sky-conn-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SkyTabHeader(
                    title = "连接",
                    subtitle = nodeSubtitle,
                    actions = {
                        SkyPillButton(
                            text = "全部断开",
                            onClick = { showDisconnectAllConfirm = true },
                            enabled = active.isNotEmpty(),
                            destructive = true,
                            iconRes = R.drawable.ic_unlink,
                        )
                    },
                )
                Spacer(Modifier.height(12.dp))
                SkyIndigoHeroCard(
                    shape = RoundedCornerShape(24.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                "活动连接",
                                style = skyBodyStyle(11.sp, FontWeight.SemiBold),
                                color = Color.White.copy(alpha = 0.80f),
                            )
                            Text(
                                active.size.toString(),
                                style = skyMonoStyle(26.sp, FontWeight.ExtraBold),
                                color = Color.White,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "↓ 下行",
                                    style = skyBodyStyle(10.5.sp, FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                                Text(
                                    ConnectionLabels.formatBytes(snapshot.activeDownloadBytes),
                                    style = skyMonoStyle(13.sp, FontWeight.Bold),
                                    color = Color.White,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "↑ 上行",
                                    style = skyBodyStyle(10.5.sp, FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.78f),
                                )
                                Text(
                                    ConnectionLabels.formatBytes(snapshot.activeUploadBytes),
                                    style = skyMonoStyle(13.sp, FontWeight.Bold),
                                    color = Color(0xFF86EFAC),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SkyGlassCard(
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.glassElevated)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SkyConnSegItem(
                            text = "已连接 ${active.size}",
                            selected = selectedTab == SkyConnTab.ACTIVE,
                            onClick = { selectedTab = SkyConnTab.ACTIVE },
                            modifier = Modifier.weight(1f),
                        )
                        SkyConnSegItem(
                            text = "已断开 ${closed.size}",
                            selected = selectedTab == SkyConnTab.CLOSED,
                            onClick = { selectedTab = SkyConnTab.CLOSED },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (selectedTab == SkyConnTab.ACTIVE) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, start = 6.dp, end = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "显示 ${visibleActive.size} / ${active.size} 条活动连接",
                                style = skyBodyStyle(11.sp, FontWeight.Medium),
                                color = p.muted,
                            )
                            Text(
                                if (hideDirect) "显示直连" else "隐藏直连",
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(p.indigoSoft)
                                    .clickable { hideDirect = !hideDirect }
                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                style = skyBodyStyle(11.5.sp, FontWeight.Bold),
                                color = p.indigo,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        when (selectedTab) {
            SkyConnTab.ACTIVE -> {
                if (active.isEmpty()) {
                    item(key = "sky-active-empty") {
                        SkyConnEmptyCard(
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
                    item(key = "sky-filter-empty") {
                        SkyConnEmptyCard(
                            title = "已隐藏全部直连连接",
                            detail = "点击上方「显示直连」即可恢复查看。",
                        )
                    }
                } else {
                    items(
                        items = visibleActive,
                        key = { "sky-active-${it.id}" },
                    ) { item ->
                        SkyConnectionRow(
                            item = item,
                            customRuleNames = customRuleNames,
                            onClick = { selectedConnectionId = item.id },
                        )
                    }
                }
            }

            SkyConnTab.CLOSED -> {
                if (closed.isEmpty()) {
                    item(key = "sky-closed-empty") {
                        SkyConnEmptyCard(
                            title = "暂无已断开记录",
                            detail = "本次 VPN 会话中关闭的连接会保留在这里，最多显示最近 50 条。",
                        )
                    }
                } else {
                    items(
                        items = closed,
                        key = { "sky-closed-${it.id}" },
                    ) { item ->
                        SkyConnectionRow(
                            item = item,
                            customRuleNames = customRuleNames,
                            onClick = { selectedConnectionId = item.id },
                        )
                    }
                }
            }
        }
    }

    if (showDisconnectAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDisconnectAllConfirm = false },
            title = { Text("全部断开") },
            text = { Text("将断开当前所有活动连接，正在进行的下载或请求可能会中断。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDisconnectAllConfirm = false
                        onDisconnectAll()
                    },
                ) {
                    Text("确认断开", color = p.rose)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDisconnectAllConfirm = false }) {
                    Text("取消")
                }
            },
        )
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
private fun SkyConnSegItem(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) p.indigo else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = skyBodyStyle(12.5.sp, if (selected) FontWeight.Bold else FontWeight.SemiBold),
            color = if (selected) p.onIndigo else p.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun SkyConnEmptyCard(
    title: String,
    detail: String,
) {
    val p = skyPalette()
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        SkyGlassCard(
            shape = RoundedCornerShape(24.dp),
            contentPadding = PaddingValues(18.dp),
        ) {
            Text(title, style = skyBodyStyle(14.5.sp, FontWeight.Bold), color = p.ink)
            Spacer(Modifier.height(5.dp))
            Text(detail, style = skyBodyStyle(12.5.sp, FontWeight.Medium), color = p.muted)
        }
    }
}

@Composable
private fun SkyConnectionRow(
    item: ConnectionInfo,
    customRuleNames: Map<String, String>,
    onClick: () -> Unit,
) {
    val p = skyPalette()
    val host = item.host.ifBlank { item.destination }.ifBlank { "未知目标" }
    val ruleLabel = ConnectionLabels.ruleName(item.rule, customRuleNames)
    val chainLabel = item.nodeName.withoutNodeFlagEmoji()
    val meta = buildString {
        if (ruleLabel.isNotBlank()) append(ruleLabel)
        if (chainLabel.isNotBlank() && chainLabel != ruleLabel) {
            if (isNotEmpty()) append(" · ")
            append(chainLabel)
        }
    }.ifBlank { if (item.direct) "直连" else "代理" }
    val dotColor = when {
        item.direct -> p.subtle
        !item.connected -> p.muted
        else -> p.indigo
    }

    SkyGlassCard(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp),
        shape = RoundedCornerShape(20.dp),
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    host,
                    style = skyBodyStyle(13.5.sp, FontWeight.SemiBold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        meta,
                        style = skyBodyStyle(11.5.sp, FontWeight.Medium),
                        color = p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "↓ ${ConnectionLabels.formatBytes(item.downloadBytes)}",
                    style = skyMonoStyle(11.5.sp, FontWeight.Bold),
                    color = p.ink,
                )
                Text(
                    "↑ ${ConnectionLabels.formatBytes(item.uploadBytes)}",
                    modifier = Modifier.padding(top = 2.dp),
                    style = skyMonoStyle(11.sp, FontWeight.Medium),
                    color = p.muted,
                )
            }
        }
    }
}
