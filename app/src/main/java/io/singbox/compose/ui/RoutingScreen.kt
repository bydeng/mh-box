package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import io.singbox.compose.core.ProxyDelayStatus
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
        val option: ProxyOptionState,
        val isLast: Boolean,
    ) : ProxyListEntry {
        override val key: String = "row:${group.name}:${option.name}"
    }
}

/**
 * Collapsible proxy-policy browser modeled after the Clash Verge Rev proxy
 * page. Clicking a group header expands or collapses its compact option list.
 */
@Composable
fun RoutingScreen(
    snapshot: UiSnapshot,
    onSelectProxy: (group: String, proxy: String) -> Unit,
    onTestGroup: (group: String) -> Unit,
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
                group.options.forEachIndexed { index, option ->
                    add(
                        ProxyListEntry.OptionRow(
                            group = group,
                            option = option,
                            isLast = index == group.options.lastIndex,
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
                            text = "测速",
                            onClick = {
                                expandedGroupName?.let(onTestGroup)
                            },
                            enabled = connection.status == VpnStatus.CONNECTED &&
                                expandedGroupName != null &&
                                !groupsState.loading,
                            iconRes = R.drawable.ic_speed,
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
                            .padding(top = 4.dp),
                    )

                    is ProxyListEntry.OptionRow -> ProxyOptionRow(
                        group = entry.group,
                        option = entry.option,
                        isLast = entry.isLast,
                        onSelectProxy = onSelectProxy,
                        modifier = Modifier
                            .padding(horizontal = AppDimens.ScreenHorizontal),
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
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProxyGroupIcon(
                icon = group.icon,
                modifier = Modifier.size(34.dp),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    group.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.5.sp),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ProxyTypeBadge(group.type)
                    Text(
                        group.selected.ifBlank { "自动选择" },
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = semantic.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                modifier = Modifier.size(26.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        group.options.size.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.width(7.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (expanded) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                },
                border = BorderStroke(
                    1.dp,
                    if (expanded) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.46f)
                    } else {
                        semantic.line
                    },
                ),
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = if (expanded) "收起" else "展开",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = if (expanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            semantic.muted
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    Icon(
                        painterResource(
                            if (expanded) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down,
                        ),
                        contentDescription = if (expanded) "收起策略组" else "展开策略组",
                        modifier = Modifier.size(14.dp),
                        tint = if (expanded) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            semantic.muted
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProxyGroupIcon(
    icon: String?,
    modifier: Modifier = Modifier,
) {
    if (icon.isNullOrBlank()) {
        ProxyGroupFallbackIcon(modifier)
        return
    }
    SubcomposeAsyncImage(
        model = icon,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Fit,
        loading = { ProxyGroupFallbackIcon(Modifier.fillMaxSize()) },
        error = { ProxyGroupFallbackIcon(Modifier.fillMaxSize()) },
        success = { SubcomposeAsyncImageContent() },
    )
}

@Composable
private fun ProxyGroupFallbackIcon(modifier: Modifier = Modifier) {
    Icon(
        painterResource(R.drawable.ic_page_routing),
        contentDescription = null,
        modifier = modifier.padding(6.dp),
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
    option: ProxyOptionState,
    isLast: Boolean,
    onSelectProxy: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val connectorColor = MaterialTheme.colorScheme.primary.copy(
        alpha = if (option.selected) 0.62f else 0.34f,
    )
    Row(
        modifier = modifier
            .height(51.dp)
            .fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Canvas(
            modifier = Modifier
                .width(48.dp)
                .fillMaxHeight(),
        ) {
            // Match the YouTube reply-thread geometry: the rail sits under
            // the parent group icon's center and each child joins it through
            // a rounded quarter-turn rather than a square T-junction.
            val trunkX = 27.dp.toPx()
            val branchY = 27.dp.toPx()
            val curveRadius = 11.dp.toPx()
            val stroke = 1.5.dp.toPx()
            drawLine(
                color = connectorColor,
                start = Offset(trunkX, 0f),
                end = Offset(trunkX, if (isLast) branchY else size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Butt,
            )
            val branch = Path().apply {
                moveTo(trunkX, branchY - curveRadius)
                quadraticTo(trunkX, branchY, trunkX + curveRadius, branchY)
                lineTo(size.width, branchY)
            }
            drawPath(
                path = branch,
                color = connectorColor,
                style = Stroke(
                    width = stroke,
                    cap = StrokeCap.Butt,
                    join = StrokeJoin.Round,
                ),
            )
        }
        ProxyOptionCard(
            option = option,
            selectable = group.selectable,
            onClick = { onSelectProxy(group.name, option.name) },
            modifier = Modifier
                .weight(1f)
                .padding(top = 3.dp),
        )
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
        onClick = onClick,
        enabled = selectable && !option.selected,
        modifier = modifier.height(48.dp),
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    option.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp),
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
                        modifier = Modifier.size(18.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = "当前选择",
                                modifier = Modifier.size(11.dp),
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
        !option.alive ||
            option.delayStatus == ProxyDelayStatus.ERROR ||
            option.delayStatus == ProxyDelayStatus.TIMEOUT -> semantic.rose
        option.delayStatus == ProxyDelayStatus.UNTESTED -> MaterialTheme.colorScheme.primary
        option.delayMs == null -> semantic.subtle
        option.delayMs <= 150 -> semantic.sage
        option.delayMs <= 300 -> semantic.sand
        else -> semantic.rose
    }
    val label = when {
        option.delayStatus == ProxyDelayStatus.TIMEOUT -> "超时"
        !option.alive || option.delayStatus == ProxyDelayStatus.ERROR -> "错误"
        option.delayStatus == ProxyDelayStatus.UNTESTED -> "未测速"
        option.delayMs == null -> "未测速"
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
