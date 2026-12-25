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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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

private sealed interface SignalProxyEntry {
    val key: String

    data class Header(
        val group: ProxyGroupState,
        val expanded: Boolean,
        val first: Boolean,
    ) : SignalProxyEntry {
        override val key: String = "signal-group:${group.name}"
    }

    data class Option(
        val group: ProxyGroupState,
        val option: ProxyOptionState,
        val first: Boolean,
        val last: Boolean,
    ) : SignalProxyEntry {
        override val key: String = "signal-option:${group.name}:${option.name}"
    }
}

@Composable
internal fun SignalRoutingScreen(
    snapshot: UiSnapshot,
    onSelectProxy: (group: String, proxy: String) -> Unit,
    onTestGroup: (group: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    val groupsState by ProxyGroupsBus.state.collectAsStateWithLifecycle()
    val connection by ConnectionStateBus.state.collectAsStateWithLifecycle()
    var expandedGroupName by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = groupsState.groups
    LaunchedEffect(groups.map { it.name }) {
        if (expandedGroupName != null && groups.none { it.name == expandedGroupName }) {
            expandedGroupName = null
        }
    }

    val entries = buildList {
        groups.forEachIndexed { index, group ->
            val expanded = group.name == expandedGroupName
            add(SignalProxyEntry.Header(group, expanded, index == 0))
            if (expanded) {
                group.options.forEachIndexed { optionIndex, option ->
                    add(
                        SignalProxyEntry.Option(
                            group = group,
                            option = option,
                            first = optionIndex == 0,
                            last = optionIndex == group.options.lastIndex,
                        ),
                    )
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "signal-proxy-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SignalTabHeader(
                    title = "代理",
                    subtitle = if (groups.isEmpty()) {
                        "策略组与节点"
                    } else {
                        "${groups.size} 个策略组，测速与手动切换"
                    },
                    actions = {
                        SignalCapsuleButton(
                            text = "测速",
                            onClick = { expandedGroupName?.let(onTestGroup) },
                            enabled = connection.status == VpnStatus.CONNECTED &&
                                expandedGroupName != null &&
                                !groupsState.loading,
                            tone = SignalButtonTone.INK,
                            iconRes = R.drawable.ic_speed,
                        )
                    },
                )
                if (groupsState.loading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = p.surface2,
                    )
                }
                if (groupsState.error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    SignalProxyMessageCard(
                        message = groupsState.error,
                        isError = true,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (groups.isEmpty()) {
            item(key = "signal-proxy-empty") {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SignalProxyMessageCard(
                        message = if (connection.status == VpnStatus.CONNECTED) {
                            "正在读取导入配置的代理组…"
                        } else {
                            "连接后显示导入配置中的策略组和节点。可在首页配置列表管理完整 mihomo 配置。"
                        },
                        isError = false,
                    )
                }
            }
        } else {
            items(
                items = entries,
                key = { it.key },
            ) { entry ->
                when (entry) {
                    is SignalProxyEntry.Header -> SignalProxyGroupHeader(
                        group = entry.group,
                        expanded = entry.expanded,
                        onClick = {
                            expandedGroupName = if (entry.expanded) {
                                null
                            } else {
                                entry.group.name
                            }
                        },
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(top = 9.dp),
                    )

                    is SignalProxyEntry.Option -> SignalProxyOptionItem(
                        group = entry.group,
                        option = entry.option,
                        first = entry.first,
                        last = entry.last,
                        onSelectProxy = onSelectProxy,
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalProxyMessageCard(
    message: String,
    isError: Boolean,
) {
    val p = signalPalette()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isError) p.roseSoft else p.surface,
        border = BorderStroke(1.dp, if (isError) p.rose.copy(alpha = 0.35f) else p.lineSoft),
        tonalElevation = 0.dp,
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            style = signalBodyStyle(12.5.sp, FontWeight.Medium),
            color = if (isError) p.roseInk else p.muted,
        )
    }
}

private fun ProxyDelayStatus.isFailure(): Boolean =
    this == ProxyDelayStatus.ERROR || this == ProxyDelayStatus.TIMEOUT

@Composable
private fun SignalProxyGroupHeader(
    group: ProxyGroupState,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    val tone = when {
        group.type.equals("URLTest", ignoreCase = true) ||
            group.type.equals("Fallback", ignoreCase = true) -> SignalTone.OK
        group.name.contains("AI", ignoreCase = true) -> SignalTone.SAND
        group.name.contains("流媒体") ||
            group.name.contains("媒体") ||
            group.name.contains("YouTube", ignoreCase = true) -> SignalTone.ORANGE
        group.name.contains("Telegram", ignoreCase = true) -> SignalTone.SKY
        else -> SignalTone.SKY
    }
    val iconRes = when (tone) {
        SignalTone.OK -> R.drawable.ic_sync
        SignalTone.ORANGE -> R.drawable.ic_speed
        SignalTone.SAND -> R.drawable.ic_nav_routing
        else -> R.drawable.ic_page_routing
    }
    val selectedName = group.selected.withoutNodeFlagEmoji()

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(start = 11.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!group.icon.isNullOrBlank()) {
                ProxyGroupIcon(
                    icon = group.icon,
                    modifier = Modifier.size(40.dp),
                    fallback = {
                        SignalTile(
                            iconRes = iconRes,
                            tone = tone,
                            size = 40.dp,
                            corner = 14.dp,
                        )
                    },
                )
            } else {
                SignalTile(
                    iconRes = iconRes,
                    tone = tone,
                    size = 40.dp,
                    corner = 14.dp,
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp),
            ) {
                Text(
                    group.name,
                    style = signalBodyStyle(14.5.sp, FontWeight.ExtraBold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.line),
                        tonalElevation = 0.dp,
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 19.dp)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                group.type.ifBlank { "-" },
                                style = signalDisplayStyle(9.5.sp, FontWeight.SemiBold, 0.3.sp),
                                color = p.muted,
                                maxLines = 1,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (group.selected.isNotBlank()) {
                            SignalFlag(group.selected, size = 13.dp)
                        }
                        Text(
                            selectedName.ifBlank { "自动选择" },
                            style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                            color = p.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Surface(
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                color = p.skySoft,
                tonalElevation = 0.dp,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        group.options.size.toString(),
                        style = signalDisplayStyle(11.5.sp, FontWeight.Bold),
                        color = p.skyInk,
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            Surface(
                shape = RoundedCornerShape(9.dp),
                color = if (expanded) p.ink else p.surface,
                border = if (expanded) null else BorderStroke(1.dp, p.line),
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 28.dp)
                        .padding(horizontal = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        if (expanded) "收起" else "展开",
                        style = signalBodyStyle(10.5.sp, FontWeight.Bold),
                        color = if (expanded) p.paper else p.muted,
                        maxLines = 1,
                    )
                    Icon(
                        painterResource(appIconRes(
                            if (expanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
                        )),
                        contentDescription = if (expanded) "收起策略组" else "展开策略组",
                        tint = if (expanded) p.paper else p.muted,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SignalProxyOptionItem(
    group: ProxyGroupState,
    option: ProxyOptionState,
    first: Boolean,
    last: Boolean,
    onSelectProxy: (String, String) -> Unit,
) {
    val p = signalPalette()
    val shape = sheetItemShape(18.dp, first, last)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 32.dp, end = 16.dp)
            .padding(top = if (first) 6.dp else 0.dp, bottom = if (last) 6.dp else 0.dp)
            .clip(shape)
            .background(p.surface2)
            .border(1.dp, p.lineSoft, shape)
            .padding(horizontal = 5.dp)
            .padding(top = if (first) 5.dp else 2.dp, bottom = if (last) 5.dp else 2.dp),
    ) {
        SignalProxyOptionRow(
            option = option,
            selectable = group.selectable,
            onClick = { onSelectProxy(group.name, option.name) },
        )
    }
}

@Composable
private fun SignalProxyOptionRow(
    option: ProxyOptionState,
    selectable: Boolean,
    onClick: () -> Unit,
) {
    val p = signalPalette()
    val selected = option.selected
    val rowShape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 43.dp)
            .alpha(if (selectable || selected) 1f else 0.6f)
            .clip(rowShape)
            .background(if (selected) p.limeSoft else Color.Transparent)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) p.limeLine else Color.Transparent,
                shape = rowShape,
            )
            .clickable(enabled = selectable && !selected, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(p.ink),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(appIconRes(R.drawable.ic_check)),
                    contentDescription = "当前选择",
                    tint = p.paper,
                    modifier = Modifier.size(11.dp),
                )
            }
        } else {
            Spacer(Modifier.width(20.dp))
        }
        if (option.name.withoutNodeFlagEmoji().isNotBlank() &&
            RegionCatalog.resolve(option.name) != null
        ) {
            SignalFlag(option.name, size = 15.dp)
        }
        Text(
            option.name.withoutNodeFlagEmoji().ifBlank { option.name },
            modifier = Modifier.weight(1f),
            style = signalBodyStyle(13.sp, FontWeight.Bold),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = p.surface,
            border = BorderStroke(1.dp, p.line),
            tonalElevation = 0.dp,
        ) {
            Text(
                option.type.ifBlank { "-" },
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                style = signalDisplayStyle(9.5.sp, FontWeight.SemiBold, 0.3.sp),
                color = p.muted,
                maxLines = 1,
            )
        }
        SignalProxyDelayChip(option)
    }
}

@Composable
private fun SignalProxyDelayChip(option: ProxyOptionState) {
    val p = signalPalette()
    val failure = !option.alive ||
        option.delayStatus == ProxyDelayStatus.ERROR ||
        option.delayStatus == ProxyDelayStatus.TIMEOUT
    val untested = option.delayStatus == ProxyDelayStatus.UNTESTED
    val delay = option.delayMs
    val (label, foreground, background) = when {
        failure -> Triple(
            if (option.delayStatus == ProxyDelayStatus.TIMEOUT) "超时" else "错误",
            p.roseInk,
            p.roseSoft,
        )
        untested || delay == null -> Triple("未测速", p.muted, p.surface2)
        delay <= 150 -> Triple("$delay ms", p.ok, p.okSoft)
        delay <= 300 -> Triple("$delay ms", p.sandInk, p.sandSoft)
        else -> Triple("$delay ms", p.roseInk, p.roseSoft)
    }
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = background,
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .widthIn(min = 50.dp)
                .heightIn(min = 22.dp)
                .padding(horizontal = 7.dp, vertical = 3.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = signalMonoStyle(10.5.sp, FontWeight.Bold),
                color = foreground,
                maxLines = 1,
            )
        }
    }
}
