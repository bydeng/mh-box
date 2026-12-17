package io.singbox.compose.ui.flclash

import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyColumnItems
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.LatencyTestBus
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.ui.RegionBadge
import io.singbox.compose.ui.compactDisplayName
import io.singbox.compose.ui.filterNodeSearchResults
import io.singbox.compose.ui.sortNodeProfiles
import kotlinx.coroutines.delay

private data class FlClashProxyGroup(
    val id: String,
    val name: String,
    val profiles: List<ProxyProfile>,
)

@Composable
internal fun FlClashProxiesScreen(
    snapshot: UiSnapshot,
    callbacks: FlClashCallbacks,
    onImport: () -> Unit,
) {
    val context = LocalContext.current
    val layoutStore = remember(context.applicationContext) {
        FlClashProxyLayoutStore(context.applicationContext)
    }
    val latencyState by LatencyTestBus.state.collectAsStateWithLifecycle()
    var showSearch by remember { mutableStateOf(false) }
    var sortExpanded by remember { mutableStateOf(false) }
    var detailProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    var proxyLayout by remember { mutableStateOf(layoutStore.load()) }
    LaunchedEffect(latencyState.results) {
        if (latencyState.results.isNotEmpty()) {
            delay(350)
            callbacks.onLatencies(latencyState.results)
        }
    }
    val sortedProfiles = remember(snapshot.profiles, snapshot.settings.nodeSortOrder) {
        sortNodeProfiles(snapshot.profiles, snapshot.settings.nodeSortOrder)
    }
    val groups = remember(snapshot.subscriptions, sortedProfiles) {
        buildList {
            add(FlClashProxyGroup("__all__", "全部节点", sortedProfiles))
            snapshot.subscriptions.sortedByDescending { it.updatedAt }.forEach { subscription ->
                val profiles = sortedProfiles.filter { it.subscriptionId == subscription.id }
                if (profiles.isNotEmpty()) {
                    add(FlClashProxyGroup(subscription.id, subscription.name, profiles))
                }
            }
            val subscriptionIds = snapshot.subscriptions.mapTo(mutableSetOf()) { it.id }
            val local = sortedProfiles.filter {
                it.subscriptionId == null || it.subscriptionId !in subscriptionIds
            }
            if (local.isNotEmpty()) {
                add(FlClashProxyGroup("__local__", "本地节点", local))
            }
        }
    }
    var selectedGroupId by remember { mutableStateOf("__all__") }
    val active = groups.firstOrNull { it.id == selectedGroupId } ?: groups.first()

    LazyVerticalGrid(
        columns = GridCells.Fixed(
            if (proxyLayout == FlClashProxyLayout.CARD) 2 else 1,
        ),
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(FlClashDimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "代理",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        "${snapshot.profiles.size} 个节点 · " +
                            snapshot.selectedProfile
                                ?.compactDisplayName()
                                .orEmpty()
                                .ifBlank { "未选择" },
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row {
                    IconButton(onClick = { showSearch = true }) {
                        Icon(
                            painterResource(R.drawable.ic_search),
                            contentDescription = "搜索节点",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = callbacks.onRequestLatencyTest,
                        enabled = !latencyState.running,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_speed),
                            contentDescription = if (latencyState.running) {
                                "测速中 ${latencyState.completedCount}/${latencyState.totalCount}"
                            } else {
                                "全部测速"
                            },
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onImport) {
                        Icon(
                            painterResource(R.drawable.ic_add),
                            contentDescription = "导入订阅或节点",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${active.profiles.size} 个节点",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlClashProxyLayout.entries.forEach { layout ->
                        FlClashPillButton(
                            text = layout.label,
                            onClick = {
                                proxyLayout = layout
                                layoutStore.save(layout)
                            },
                            filled = proxyLayout == layout,
                        )
                    }
                    Box {
                        FlClashPillButton(
                            text = "排序 · ${snapshot.settings.nodeSortOrder.label}",
                            onClick = { sortExpanded = true },
                        )
                        DropdownMenu(
                            expanded = sortExpanded,
                            onDismissRequest = { sortExpanded = false },
                        ) {
                            NodeSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        sortExpanded = false
                                        callbacks.onNodeSort(order)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        if (latencyState.running || latencyState.error.isNotBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                FlClashCard {
                    Text(
                        when {
                            latencyState.running -> "正在测速"
                            latencyState.failedCount > 0 -> "测速完成"
                            else -> "测速未完成"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (latencyState.running) {
                            "${latencyState.completedCount}/${latencyState.totalCount} · " +
                                "成功 ${latencyState.successCount} · 失败 ${latencyState.failedCount}"
                        } else {
                            latencyState.error
                        },
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (latencyState.running) {
                        LinearProgressIndicator(
                            progress = {
                                if (latencyState.totalCount == 0) {
                                    0f
                                } else {
                                    latencyState.completedCount.toFloat() /
                                        latencyState.totalCount
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                        )
                    }
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groups.forEach { group ->
                    val selected = group.id == active.id
                    Surface(
                        onClick = { selectedGroupId = group.id },
                        shape = RoundedCornerShape(FlClashDimens.PillCorner),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ) {
                        Text(
                            "${group.name} ${group.profiles.size}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        items(
            items = active.profiles,
            key = { it.id },
            span = { GridItemSpan(1) },
        ) { profile ->
            if (proxyLayout == FlClashProxyLayout.CARD) {
                FlClashProxyCard(
                    profile = profile,
                    selected = profile.id == snapshot.selectedProfileId,
                    onClick = { callbacks.onSelectProfile(profile.id) },
                    onMore = { detailProfile = profile },
                )
            } else {
                FlClashProxyListCard(
                    profile = profile,
                    selected = profile.id == snapshot.selectedProfileId,
                    onClick = { callbacks.onSelectProfile(profile.id) },
                    onMore = { detailProfile = profile },
                )
            }
        }
    }

    if (showSearch) {
        FlClashNodeSearchDialog(
            profiles = sortedProfiles,
            selectedProfileId = snapshot.selectedProfileId,
            onSelect = { profileId ->
                callbacks.onSelectProfile(profileId)
                showSearch = false
            },
            onDismiss = { showSearch = false },
        )
    }

    detailProfile?.let { profile ->
        FlClashDialog(
            title = profile.compactDisplayName().ifBlank { "节点详情" },
            onDismissRequest = { detailProfile = null },
            confirmText = "选择",
            onConfirm = {
                callbacks.onSelectProfile(profile.id)
                detailProfile = null
            },
            dismissText = "关闭",
        ) {
            FlClashCard {
                Text(
                    "${profile.type.label} · ${profile.host}:${profile.port}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                FlClashPillButton(
                    text = "删除节点",
                    onClick = {
                        callbacks.onDeleteProfile(profile.id)
                        detailProfile = null
                    },
                    destructive = true,
                )
            }
        }
    }
}

@Composable
private fun FlClashNodeSearchDialog(
    profiles: List<ProxyProfile>,
    selectedProfileId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val results = remember(profiles, query) {
        filterNodeSearchResults(profiles, query).take(60)
    }
    FlClashDialog(
        title = "搜索节点",
        onDismissRequest = onDismiss,
        confirmText = "关闭",
        onConfirm = onDismiss,
        showDismiss = false,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("香港、HK、Hong Kong 或其他地区/名称") },
            singleLine = true,
            shape = RoundedCornerShape(FlClashDimens.CardCorner),
        )
        Spacer(Modifier.size(9.dp))
        if (query.isBlank()) {
            Text(
                "输入关键词后会实时列出匹配节点。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (results.isEmpty()) {
            Text(
                "没有匹配的节点。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(top = 1.dp, bottom = 3.dp),
            ) {
                lazyColumnItems(results, key = { "search-${it.id}" }) { profile ->
                    FlClashCard(
                        onClick = { onSelect(profile.id) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    profile.compactDisplayName(),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 12.5.sp,
                                        lineHeight = 16.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${profile.type.label} · ${profile.host}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (profile.id == selectedProfileId) {
                                Text(
                                    "当前",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlClashProxyCard(
    profile: ProxyProfile,
    selected: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = FlClashColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlClashDimens.CardCorner)),
        shape = RoundedCornerShape(FlClashDimens.CardCorner),
        color = if (selected) {
            colors.selectedBackground
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = androidx.compose.foundation.BorderStroke(
            FlClashDimens.CardBorderWidth,
            if (selected) {
                colors.selectedBorder
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            },
        ),
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .combinedClickable(onClick = onClick, onLongClick = onMore),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RegionBadge(
                    name = profile.name,
                    size = 28.dp,
                    corner = 8.dp,
                    fontSize = 10.sp,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            profile.compactDisplayName(),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.size(4.dp))
                        Text(
                            profile.latencyMs?.let { "$it ms" } ?: "未测速",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = flClashLatencyColor(profile.latencyMs),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(top = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(FlClashDimens.PillCorner),
                            color = if (selected) {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        ) {
                            Text(
                                profile.type.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Spacer(Modifier.size(5.dp))
                        Text(
                            if (selected) "当前节点" else "点按切换",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.5.sp,
                                lineHeight = 12.sp,
                            ),
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FlClashProxyListCard(
    profile: ProxyProfile,
    selected: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = FlClashColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(FlClashDimens.CardCorner)),
        shape = RoundedCornerShape(FlClashDimens.CardCorner),
        color = if (selected) {
            colors.selectedBackground
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = androidx.compose.foundation.BorderStroke(
            FlClashDimens.CardBorderWidth,
            if (selected) {
                colors.selectedBorder
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            },
        ),
        shadowElevation = if (selected) 0.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .combinedClickable(onClick = onClick, onLongClick = onMore)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RegionBadge(
                    name = profile.name,
                    size = 30.dp,
                    corner = 9.dp,
                    fontSize = 10.sp,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        profile.compactDisplayName(),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                        ),
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(FlClashDimens.PillCorner),
                            color = if (selected) {
                                MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                        ) {
                            Text(
                                profile.type.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        Text(
                            profile.latencyMs?.let { "$it ms" } ?: "未测速",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                            ),
                            color = flClashLatencyColor(profile.latencyMs),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        if (selected) {
                            Text(
                                "当前节点",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 12.sp,
                                ),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
