package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import io.singbox.compose.R
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.ProxyGroupState
import io.singbox.compose.core.ProxyGroupsBus
import io.singbox.compose.core.ProxyOptionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UiSnapshot

private sealed interface ProxyListEntry {
    val key: String

    data class GroupHeader(
        val group: ProxyGroupState,
        val expanded: Boolean,
    ) : ProxyListEntry {
        override val key: String = "group:${group.name}"
    }

    data class OptionRow(
        val group: ProxyGroupState,
        val left: ProxyOptionState,
        val right: ProxyOptionState?,
    ) : ProxyListEntry {
        override val key: String = "row:${group.name}:${left.name}"
    }
}

/**
 * Collapsible proxy-policy browser modeled after the Clash Verge Rev proxy
 * page. Clicking a group header expands its options in a compact two-column
 * grid; only one group is expanded at a time.
 */
@Composable
fun RoutingScreen(
    snapshot: UiSnapshot,
    onSelectProxy: (group: String, proxy: String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val groupsState by ProxyGroupsBus.state.collectAsStateWithLifecycle()
    val connection by ConnectionStateBus.state.collectAsStateWithLifecycle()
    var expandedGroupName by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = groupsState.groups
    LaunchedEffect(groups.map { it.name }) {
        if (expandedGroupName == null || groups.none { it.name == expandedGroupName }) {
            expandedGroupName = groups.firstOrNull()?.name
        }
    }

    val entries = buildList {
        groups.forEach { group ->
            val expanded = group.name == expandedGroupName
            add(ProxyListEntry.GroupHeader(group, expanded))
            if (expanded) {
                group.options.chunked(2).forEach { pair ->
                    add(
                        ProxyListEntry.OptionRow(
                            group = group,
                            left = pair[0],
                            right = pair.getOrNull(1),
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
        item(key = "proxy-header") {
            Column(
                modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal),
            ) {
                Spacer(Modifier.height(9.dp))
                ScreenHeader(
                    title = "代理",
                    iconRes = R.drawable.ic_page_routing,
                    subtitle = if (groups.isEmpty()) {
                        "策略组与节点"
                    } else {
                        "${groups.size} 个策略组 · ${snapshot.selectedMihomoProfile?.name.orEmpty()}"
                    },
                    actions = {
                        HeaderCapsuleButton(
                            text = "刷新",
                            onClick = onRefresh,
                            enabled = connection.status == VpnStatus.CONNECTED &&
                                !groupsState.loading,
                            iconRes = R.drawable.ic_sync,
                        )
                    },
                )
                if (groupsState.loading) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (groupsState.error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    ProxyMessageCard(
                        message = groupsState.error,
                        isError = true,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        if (groups.isEmpty()) {
            item(key = "proxy-empty") {
                Box(
                    modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal),
                ) {
                    ProxyMessageCard(
                        message = if (connection.status == VpnStatus.CONNECTED) {
                            "正在读取导入配置的代理组…"
                        } else {
                            "连接后显示导入配置中的策略组和节点。可在“配置”页管理完整 mihomo 配置。"
                        },
                        isError = false,
                    )
                }
            }
        } else {
            items(
                items = entries,
                key = ProxyListEntry::key,
            ) { entry ->
                when (entry) {
                    is ProxyListEntry.GroupHeader -> ProxyGroupHeader(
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
                            .padding(horizontal = AppDimens.ScreenHorizontal)
                            .padding(top = 8.dp),
                    )

                    is ProxyListEntry.OptionRow -> ProxyOptionRow(
                        group = entry.group,
                        left = entry.left,
                        right = entry.right,
                        onSelectProxy = onSelectProxy,
                        modifier = Modifier
                            .padding(horizontal = AppDimens.ScreenHorizontal)
                            .padding(top = 7.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProxyMessageCard(
    message: String,
    isError: Boolean,
) {
    val semantic = AppSemanticColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = if (isError) {
            semantic.rose.copy(alpha = 0.09f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (isError) semantic.rose.copy(alpha = 0.35f) else semantic.line,
        ),
    ) {
        Text(
            message,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isError) semantic.rose else semantic.muted,
        )
    }
}

@Composable
private fun ProxyGroupHeader(
    group: ProxyGroupState,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = AppSemanticColors
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.84f),
        border = BorderStroke(
            1.dp,
            if (expanded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.38f)
            } else {
                semantic.line
            },
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(42.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    ProxyGroupIcon(group.icon)
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    ProxyTypeBadge(group.type)
                    Text(
                        group.selected.ifBlank { "自动选择" },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = semantic.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                modifier = Modifier.size(30.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        group.options.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(9.dp))
            Icon(
                painterResource(
                    if (expanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
                ),
                contentDescription = if (expanded) "收起策略组" else "展开策略组",
                modifier = Modifier.size(19.dp),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ProxyGroupIcon(icon: String?) {
    if (icon.isNullOrBlank()) {
        ProxyGroupFallbackIcon()
        return
    }
    SubcomposeAsyncImage(
        model = icon,
        contentDescription = null,
        modifier = Modifier.size(25.dp),
        contentScale = ContentScale.Fit,
        loading = { ProxyGroupFallbackIcon() },
        error = { ProxyGroupFallbackIcon() },
        success = { SubcomposeAsyncImageContent() },
    )
}

@Composable
private fun ProxyGroupFallbackIcon() {
    Icon(
        painterResource(R.drawable.ic_page_routing),
        contentDescription = null,
        modifier = Modifier.size(22.dp),
        tint = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun ProxyTypeBadge(type: String) {
    val color = MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f)),
        tonalElevation = 0.dp,
    ) {
        Text(
            type,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProxyOptionRow(
    group: ProxyGroupState,
    left: ProxyOptionState,
    right: ProxyOptionState?,
    onSelectProxy: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ProxyOptionCard(
            option = left,
            selectable = group.selectable,
            onClick = { onSelectProxy(group.name, left.name) },
            modifier = Modifier.weight(1f),
        )
        if (right != null) {
            ProxyOptionCard(
                option = right,
                selectable = group.selectable,
                onClick = { onSelectProxy(group.name, right.name) },
                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun ProxyOptionCard(
    option: ProxyOptionState,
    selectable: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = AppSemanticColors
    Surface(
        modifier = modifier
            .height(78.dp)
            .clickable(
                enabled = selectable && !option.selected,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(12.dp),
        color = if (option.selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.84f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f)
        },
        border = BorderStroke(
            if (option.selected) 1.4.dp else 1.dp,
            if (option.selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                semantic.line.copy(alpha = 0.72f)
            },
        ),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    option.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                    color = if (option.selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (option.selected) {
                    Spacer(Modifier.width(5.dp))
                    Surface(
                        modifier = Modifier.size(20.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = "当前选择",
                                modifier = Modifier.size(13.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ProxyTypeBadge(option.type)
                Spacer(Modifier.width(6.dp))
                ProxyDelayBadge(option)
            }
        }
    }
}

@Composable
private fun ProxyDelayBadge(option: ProxyOptionState) {
    val semantic = AppSemanticColors
    val color = when {
        !option.alive -> semantic.rose
        option.delayMs == null -> MaterialTheme.colorScheme.primary
        option.delayMs <= 150 -> semantic.sage
        option.delayMs <= 300 -> semantic.sand
        else -> semantic.rose
    }
    val label = when {
        !option.alive -> "不可用"
        option.delayMs == null -> "检测"
        else -> "${option.delayMs} ms"
    }
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = color.copy(alpha = 0.11f),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = color,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}
