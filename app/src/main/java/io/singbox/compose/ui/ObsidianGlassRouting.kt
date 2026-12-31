package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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

private sealed interface ObsidianProxyEntry {
    val key: String

    data class GroupHeader(
        val group: ProxyGroupState,
        val expanded: Boolean,
    ) : ObsidianProxyEntry {
        override val key: String = "obs-group:${group.name}"
    }

    data class OptionItem(
        val group: ProxyGroupState,
        val option: ProxyOptionState,
        val last: Boolean,
    ) : ObsidianProxyEntry {
        override val key: String = "obs-opt:${group.name}:${option.name}"
    }
}

@Composable
internal fun ObsidianRoutingScreen(
    snapshot: UiSnapshot,
    onSelectProxy: (group: String, proxy: String) -> Unit,
    onTestGroup: (group: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = obsidianPalette()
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
            add(ObsidianProxyEntry.GroupHeader(group, expanded))
            if (expanded) {
                group.options.forEachIndexed { idx, option ->
                    add(
                        ObsidianProxyEntry.OptionItem(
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
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "obs-proxy-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                ObsidianTabHeader(
                    title = "代理",
                    subtitle = subtitle,
                    actions = {
                        ObsidianPillButton(
                            text = "测速",
                            onClick = { expandedGroupName?.let(onTestGroup) },
                            enabled = connection.status == VpnStatus.CONNECTED &&
                                expandedGroupName != null &&
                                !groupsState.loading,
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
                        color = p.cyan,
                        trackColor = p.trackBg,
                    )
                }
                if (groupsState.error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ObsidianGlassCard(
                        borderColor = p.rose.copy(alpha = 0.45f),
                        backgroundColor = p.roseSoft,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Text(
                            groupsState.error,
                            style = obsidianBodyStyle(13.sp, FontWeight.Medium),
                            color = p.rose,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (groups.isEmpty()) {
            item(key = "obs-proxy-empty") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    ObsidianGlassCard(contentPadding = PaddingValues(16.dp)) {
                        Text(
                            if (connection.status == VpnStatus.CONNECTED) {
                                "正在读取导入配置的代理组…"
                            } else {
                                "连接后显示导入配置中的策略组和节点。可在首页「当前配置」管理完整 mihomo 配置。"
                            },
                            style = obsidianBodyStyle(13.sp, FontWeight.Medium),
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
                    is ObsidianProxyEntry.GroupHeader -> {
                        val group = entry.group
                        val currentOpt = group.options.firstOrNull { it.name == group.selected }
                        val currentDelay = currentOpt?.delayMs
                        ObsidianGlassCard(
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .padding(top = 8.dp),
                            shape = if (entry.expanded) {
                                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
                            } else {
                                RoundedCornerShape(18.dp)
                            },
                            borderColor = if (entry.expanded) p.cyan.copy(alpha = 0.35f) else p.border,
                            onClick = {
                                expandedGroupName = if (entry.expanded) null else group.name
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ProxyGroupIcon(
                                    icon = group.icon,
                                    modifier = Modifier.size(34.dp),
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 10.dp),
                                ) {
                                    Text(
                                        group.name,
                                        style = obsidianBodyStyle(14.5.sp, FontWeight.Bold),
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
                                        style = obsidianBodyStyle(11.5.sp, FontWeight.Medium),
                                        color = p.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (currentDelay != null && currentDelay > 0) {
                                    Text(
                                        "$currentDelay ms",
                                        style = obsidianMonoStyle(12.sp, FontWeight.Bold),
                                        color = obsidianLatencyColor(p, currentDelay),
                                        modifier = Modifier.padding(end = 6.dp),
                                    )
                                }
                                Text(
                                    if (entry.expanded) "收起" else "展开",
                                    style = obsidianBodyStyle(11.5.sp, FontWeight.SemiBold),
                                    color = if (entry.expanded) p.cyan else p.subtle,
                                )
                            }
                        }
                    }

                    is ObsidianProxyEntry.OptionItem -> {
                        ObsidianProxyOptionCard(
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
private fun ObsidianProxyOptionCard(
    group: ProxyGroupState,
    option: ProxyOptionState,
    last: Boolean,
    onSelect: () -> Unit,
) {
    val p = obsidianPalette()
    val selected = option.selected || option.name == group.selected
    val delayText = when (option.delayStatus) {
        ProxyDelayStatus.TIMEOUT -> "超时"
        ProxyDelayStatus.ERROR -> "异常"
        ProxyDelayStatus.MEASURED -> option.delayMs?.let { "$it ms" } ?: "—"
        ProxyDelayStatus.UNTESTED -> option.delayMs?.let { "$it ms" } ?: "—"
    }
    val delayColor = when (option.delayStatus) {
        ProxyDelayStatus.TIMEOUT, ProxyDelayStatus.ERROR -> p.rose
        ProxyDelayStatus.MEASURED -> obsidianLatencyColor(p, option.delayMs ?: 0)
        ProxyDelayStatus.UNTESTED -> option.delayMs?.let { obsidianLatencyColor(p, it) } ?: p.subtle
    }
    val fillFraction = when {
        option.delayStatus == ProxyDelayStatus.TIMEOUT ||
            option.delayStatus == ProxyDelayStatus.ERROR -> 1f
        option.delayMs != null && option.delayMs > 0 -> (option.delayMs / 360f).coerceIn(0.14f, 0.96f)
        else -> 0f
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .background(
                color = p.glass,
                shape = if (last) {
                    RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)
                } else {
                    RoundedCornerShape(0.dp)
                },
            )
            .padding(
                start = 10.dp,
                end = 10.dp,
                top = 6.dp,
                bottom = if (last) 10.dp else 2.dp,
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(if (selected) p.cyanSoft else p.glassElevated)
                .border(
                    width = 1.dp,
                    color = if (selected) p.cyan else Color.Transparent,
                    shape = RoundedCornerShape(14.dp),
                )
                .clickable(enabled = group.selectable, onClick = onSelect)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selected) {
                        Icon(
                            painterResource(appIconRes(R.drawable.ic_check)),
                            contentDescription = null,
                            tint = p.cyan,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        option.name.withoutNodeFlagEmoji(),
                        style = obsidianBodyStyle(13.5.sp, if (selected) FontWeight.Bold else FontWeight.SemiBold),
                        color = p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (option.type.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = p.trackBg,
                            tonalElevation = 0.dp,
                        ) {
                            Text(
                                option.type,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = obsidianMonoStyle(9.5.sp, FontWeight.Medium),
                                color = p.muted,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    delayText,
                    style = obsidianMonoStyle(12.sp, FontWeight.Bold),
                    color = delayColor,
                )
            }
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(p.trackBg),
            ) {
                if (fillFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(99.dp))
                            .background(delayColor),
                    )
                }
            }
        }
    }
}

private fun obsidianLatencyColor(p: ObsidianPalette, ms: Int): Color = when {
    ms <= 0 -> p.subtle
    ms < 120 -> p.mint
    ms < 250 -> p.cyan
    ms < 450 -> p.amber
    else -> p.rose
}
