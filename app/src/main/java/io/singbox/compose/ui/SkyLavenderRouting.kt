package io.singbox.compose.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.ProxyDelayStatus
import io.singbox.compose.core.ProxyGroupState
import io.singbox.compose.core.ProxyGroupsBus
import io.singbox.compose.core.ProxyOptionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UiSnapshot

private sealed interface SkyProxyEntry {
    val key: String

    data class GroupHeader(
        val group: ProxyGroupState,
        val expanded: Boolean,
    ) : SkyProxyEntry {
        override val key: String = "sky-group:${group.name}"
    }

    data class OptionItem(
        val group: ProxyGroupState,
        val option: ProxyOptionState,
        val last: Boolean,
    ) : SkyProxyEntry {
        override val key: String = "sky-opt:${group.name}:${option.name}"
    }
}

@Composable
internal fun SkyLavenderRoutingScreen(
    snapshot: UiSnapshot,
    onSelectProxy: (group: String, proxy: String) -> Unit,
    onTestGroup: (group: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = skyPalette()
    val groupsState by ProxyGroupsBus.state.collectAsStateWithLifecycle()
    val connection by ConnectionStateBus.state.collectAsStateWithLifecycle()
    var expandedGroupName by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = groupsState.groups
    val subscriptionName = snapshot.selectedMihomoProfile?.name.orEmpty()

    LaunchedEffect(groups.map { it.name }) {
        if (expandedGroupName != null && groups.none { it.name == expandedGroupName }) {
            expandedGroupName = null
        }
    }

    val entries = buildList {
        groups.forEach { group ->
            val expanded = group.name == expandedGroupName
            add(SkyProxyEntry.GroupHeader(group, expanded))
            if (expanded) {
                group.options.forEachIndexed { idx, option ->
                    add(
                        SkyProxyEntry.OptionItem(
                            group = group,
                            option = option,
                            last = idx == group.options.lastIndex,
                        ),
                    )
                }
            }
        }
    }

    val subtitle = buildString {
        if (groups.isEmpty()) {
            append("策略组与节点")
        } else {
            append("${groups.size} 个策略组")
            if (subscriptionName.isNotBlank()) append(" · 订阅 $subscriptionName")
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "sky-proxy-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SkyTabHeader(
                    title = "代理",
                    subtitle = subtitle,
                    actions = {
                        SkyPillButton(
                            text = "测速",
                            onClick = { expandedGroupName?.let(onTestGroup) },
                            enabled = connection.status == VpnStatus.CONNECTED &&
                                expandedGroupName != null &&
                                !groupsState.loading,
                            accent = expandedGroupName != null && connection.status == VpnStatus.CONNECTED,
                            iconRes = R.drawable.ic_speed,
                        )
                    },
                )
                if (groupsState.loading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(99.dp)),
                        color = p.indigo,
                        trackColor = p.trackBg,
                    )
                }
                if (groupsState.error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    SkyGlassCard(
                        shape = RoundedCornerShape(20.dp),
                        borderColor = p.rose.copy(alpha = 0.40f),
                        backgroundColor = p.roseSoft,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text(
                            groupsState.error,
                            style = skyBodyStyle(13.sp, FontWeight.Medium),
                            color = p.rose,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (groups.isEmpty()) {
            item(key = "sky-proxy-empty") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SkyGlassCard(
                        shape = RoundedCornerShape(24.dp),
                        contentPadding = PaddingValues(18.dp),
                    ) {
                        Text(
                            if (connection.status == VpnStatus.CONNECTED) {
                                "正在读取导入配置的代理组…"
                            } else {
                                "连接后显示导入配置中的策略组和节点。可在首页「当前配置」管理完整 mihomo 配置。"
                            },
                            style = skyBodyStyle(13.sp, FontWeight.Medium),
                            color = p.muted,
                        )
                    }
                }
            }
        } else {
            items(
                items = entries,
                key = { it.key },
            ) { entry ->
                when (entry) {
                    is SkyProxyEntry.GroupHeader -> {
                        val group = entry.group
                        val currentOpt = group.options.firstOrNull { it.name == group.selected }
                        val currentDelay = currentOpt?.delayMs
                        SkyGlassCard(
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(top = 9.dp),
                            shape = if (entry.expanded) {
                                RoundedCornerShape(
                                    topStart = 24.dp,
                                    topEnd = 24.dp,
                                    bottomStart = 6.dp,
                                    bottomEnd = 6.dp,
                                )
                            } else {
                                RoundedCornerShape(22.dp)
                            },
                            borderColor = if (entry.expanded) p.indigo.copy(alpha = 0.35f) else p.border,
                            onClick = {
                                expandedGroupName = if (entry.expanded) null else group.name
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProxyGroupIcon(
                                    icon = group.icon,
                                    modifier = Modifier.size(36.dp),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 11.dp),
                                ) {
                                    Text(
                                        group.name,
                                        style = skyBodyStyle(15.sp, FontWeight.Bold),
                                        color = p.ink,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val meta = buildString {
                                        if (group.selected.isNotBlank()) {
                                            append(group.selected.withoutNodeFlagEmoji())
                                            append(" · ")
                                        }
                                        append("${group.options.size} 项")
                                    }
                                    Text(
                                        meta,
                                        modifier = Modifier.padding(top = 2.dp),
                                        style = skyBodyStyle(11.5.sp, FontWeight.Medium),
                                        color = p.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (currentDelay != null && currentDelay > 0) {
                                    SkyTag(
                                        text = "$currentDelay ms",
                                        color = skyLatencyColor(p, currentDelay),
                                        background = skyLatencySoft(p, currentDelay),
                                        modifier = Modifier.padding(end = 6.dp),
                                    )
                                }
                                Text(
                                    if (entry.expanded) "收起" else "展开",
                                    style = skyBodyStyle(11.5.sp, FontWeight.Bold),
                                    color = if (entry.expanded) p.indigo else p.subtle,
                                )
                            }
                        }
                    }

                    is SkyProxyEntry.OptionItem -> {
                        SkyProxyOptionCard(
                            group = entry.group,
                            option = entry.option,
                            last = entry.last,
                            onSelect = {
                                if (entry.group.selectable) {
                                    onSelectProxy(entry.group.name, entry.option.name)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SkyProxyOptionCard(
    group: ProxyGroupState,
    option: ProxyOptionState,
    last: Boolean,
    onSelect: () -> Unit,
) {
    val p = skyPalette()
    val selected = option.selected || option.name == group.selected
    val delayText = when (option.delayStatus) {
        ProxyDelayStatus.TIMEOUT -> "超时"
        ProxyDelayStatus.ERROR -> "异常"
        ProxyDelayStatus.MEASURED -> option.delayMs?.let { "$it ms" } ?: "—"
        ProxyDelayStatus.UNTESTED -> option.delayMs?.let { "$it ms" } ?: "—"
    }
    val delayColor = when (option.delayStatus) {
        ProxyDelayStatus.TIMEOUT, ProxyDelayStatus.ERROR -> if (selected) Color(0xFFFFD6DF) else p.rose
        ProxyDelayStatus.MEASURED -> if (selected) Color.White else skyLatencyColor(p, option.delayMs ?: 0)
        ProxyDelayStatus.UNTESTED -> if (selected) Color.White.copy(alpha = 0.85f) else {
            option.delayMs?.let { skyLatencyColor(p, it) } ?: p.subtle
        }
    }
    val delayBg = when {
        selected -> Color.White.copy(alpha = 0.20f)
        option.delayStatus == ProxyDelayStatus.TIMEOUT ||
            option.delayStatus == ProxyDelayStatus.ERROR -> p.roseSoft
        option.delayMs != null && option.delayMs > 0 -> skyLatencySoft(p, option.delayMs)
        else -> p.trackBg.copy(alpha = 0.5f)
    }

    val containerBg = if (selected) p.indigo else p.iconTile
    val titleColor = if (selected) p.onIndigo else p.ink
    val metaColor = if (selected) p.onIndigo.copy(alpha = 0.78f) else p.muted
    val flagCode = RegionCatalog.resolve(option.name)?.code

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(
                color = p.glass,
                shape = if (last) {
                    RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp)
                } else {
                    RoundedCornerShape(0.dp)
                },
            )
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = 5.dp,
                bottom = if (last) 12.dp else 3.dp,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(containerBg)
                .border(
                    width = 1.dp,
                    color = if (selected) p.indigo else p.border,
                    shape = RoundedCornerShape(16.dp),
                )
                .clickable(enabled = group.selectable, onClick = onSelect)
                .padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                if (flagCode != null) {
                    SignalFlag(flagCode, size = 17.dp)
                } else if (selected) {
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_check)),
                        contentDescription = null,
                        tint = titleColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    option.name.withoutNodeFlagEmoji(),
                    style = skyBodyStyle(13.5.sp, if (selected) FontWeight.Bold else FontWeight.SemiBold),
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (option.type.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (selected) Color.White.copy(alpha = 0.18f) else p.glassElevated,
                        tonalElevation = 0.dp,
                    ) {
                        Text(
                            option.type,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = skyMonoStyle(9.5.sp, FontWeight.Medium),
                            color = metaColor,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            SkyTag(
                text = delayText,
                color = delayColor,
                background = delayBg,
            )
        }
    }
}

private fun skyLatencyColor(p: SkyPalette, ms: Int): Color = when {
    ms <= 0 -> p.subtle
    ms < 120 -> p.mint
    ms < 250 -> p.indigo
    ms < 450 -> p.amber
    else -> p.rose
}

private fun skyLatencySoft(p: SkyPalette, ms: Int): Color = when {
    ms <= 0 -> p.trackBg.copy(alpha = 0.5f)
    ms < 120 -> p.mintSoft
    ms < 250 -> p.indigoSoft
    ms < 450 -> p.amberSoft
    else -> p.roseSoft
}
