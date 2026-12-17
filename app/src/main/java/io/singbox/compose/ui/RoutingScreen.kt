package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.ProxyGroupState
import io.singbox.compose.core.ProxyGroupsBus
import io.singbox.compose.core.ProxyOptionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UiSnapshot

/**
 * Controller-backed policy-group browser inspired by Clash Verge Rev's proxy
 * page. The groups and selections come from the running imported profile.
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
    var selectedGroupName by rememberSaveable { mutableStateOf<String?>(null) }
    val groups = groupsState.groups
    LaunchedEffect(groups.map { it.name }) {
        if (groups.isNotEmpty() && groups.none { it.name == selectedGroupName }) {
            selectedGroupName = groups.first().name
        }
    }
    val selectedGroup = groups.firstOrNull { it.name == selectedGroupName }
        ?: groups.firstOrNull()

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
            return@LazyColumn
        }

        item(key = "proxy-groups") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = AppDimens.ScreenHorizontal),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                groups.forEach { group ->
                    ProxyGroupTab(
                        group = group,
                        active = group.name == selectedGroup?.name,
                        onClick = { selectedGroupName = group.name },
                    )
                }
            }
        }

        if (selectedGroup != null) {
            item(key = "proxy-current-${selectedGroup.name}") {
                Column(
                    modifier = Modifier.padding(
                        start = AppDimens.ScreenHorizontal,
                        end = AppDimens.ScreenHorizontal,
                        top = 12.dp,
                        bottom = 7.dp,
                    ),
                ) {
                    ProxyGroupSummary(selectedGroup)
                    Spacer(Modifier.height(7.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${selectedGroup.options.size} 个节点",
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelLarge,
                            color = AppSemanticColors.muted,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (selectedGroup.selectable) "点击切换" else "自动选择",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppSemanticColors.subtle,
                        )
                    }
                }
            }

            items(
                items = selectedGroup.options,
                key = { option -> "${selectedGroup.name}:${option.name}" },
            ) { option ->
                ProxyOptionCard(
                    option = option,
                    enabled = selectedGroup.selectable && !option.selected,
                    onClick = { onSelectProxy(selectedGroup.name, option.name) },
                    modifier = Modifier
                        .padding(horizontal = AppDimens.ScreenHorizontal)
                        .padding(bottom = 7.dp),
                )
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
private fun ProxyGroupTab(
    group: ProxyGroupState,
    active: Boolean,
    onClick: () -> Unit,
) {
    val semantic = AppSemanticColors
    Surface(
        modifier = Modifier
            .width(168.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else semantic.line,
        ),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                group.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                group.type,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.74f)
                } else {
                    semantic.muted
                },
            )
            Text(
                group.selected.ifBlank { "自动" },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = if (active) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    semantic.sage
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProxyGroupSummary(group: ProxyGroupState) {
    val semantic = AppSemanticColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.line),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    group.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = semantic.blue.copy(alpha = 0.12f),
                ) {
                    Text(
                        group.type,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.blue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "当前选择",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.muted,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    group.selected.ifBlank { "自动选择" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.sage,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ProxyOptionCard(
    option: ProxyOptionState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = AppSemanticColors
    val delayColor = when {
        !option.alive || option.delayMs == null -> semantic.subtle
        option.delayMs <= 150 -> semantic.sage
        option.delayMs <= 300 -> semantic.sand
        else -> semantic.rose
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (option.selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            if (option.selected) 1.5.dp else 1.dp,
            if (option.selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                semantic.line
            },
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(35.dp),
                shape = CircleShape,
                color = if (option.selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    semantic.blue.copy(alpha = 0.10f)
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_nav_nodes),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (option.selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            semantic.blue
                        },
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    option.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (option.selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    option.type,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (option.selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f)
                    } else {
                        semantic.muted
                    },
                    maxLines = 1,
                )
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = delayColor.copy(alpha = 0.12f),
            ) {
                Text(
                    proxyDelayLabel(option),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = delayColor,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (option.selected) {
                Spacer(Modifier.width(8.dp))
                Surface(
                    modifier = Modifier.size(22.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = "当前选择",
                            modifier = Modifier.size(13.dp),
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            }
        }
    }
}

private fun proxyDelayLabel(option: ProxyOptionState): String {
    if (!option.alive) return "不可用"
    val delay = option.delayMs ?: return "未测速"
    return "${delay}ms"
}
