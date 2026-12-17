package io.singbox.compose.ui

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.core.LatencyTestBus
import io.singbox.compose.core.LatencyTestState
import io.singbox.compose.R
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.ShareLinkParser
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.SubscriptionImporter
import io.singbox.compose.data.UiSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private const val UNGROUPED_ID = "__ungrouped__"
private const val ALL_NODES_ID = "__all_nodes__"
private val nodeRegionOrder = RegionCatalog.regions.withIndex()
    .associate { (index, region) -> region.code to index }

private data class SubscriptionSection(
    val id: String,
    val name: String,
    val updatedAt: Long?,
    val profiles: List<ProxyProfile>,
)

@Composable
fun NodesScreen(
    snapshot: UiSnapshot,
    externalProfiles: @Composable () -> Unit = {},
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    onLatencies: (Map<String, Int>) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onSort: (NodeSortOrder) -> Unit,
    onImport: (List<ProxyProfile>, SubscriptionDraft?) -> Unit,
    onUpdateSubscription: (String) -> Unit,
    onRequestLatencyTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showImport by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var detailProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    val latencyState by LatencyTestBus.state.collectAsStateWithLifecycle()
    LaunchedEffect(latencyState.results) {
        if (latencyState.results.isNotEmpty()) {
            kotlinx.coroutines.delay(350)
            onLatencies(latencyState.results)
        }
    }

    val sortOrder = snapshot.settings.nodeSortOrder
    val sortedProfiles = remember(snapshot.profiles, sortOrder) {
        sortNodeProfiles(snapshot.profiles, sortOrder)
    }
    val sections = remember(snapshot.subscriptions, sortedProfiles) {
        buildList {
            add(
                SubscriptionSection(
                    id = ALL_NODES_ID,
                    name = "全部节点",
                    updatedAt = null,
                    profiles = sortedProfiles,
                ),
            )
            snapshot.subscriptions
                .sortedByDescending { it.updatedAt }
                .forEach { subscription ->
                    add(
                        SubscriptionSection(
                            id = subscription.id,
                            name = subscription.name,
                            updatedAt = subscription.updatedAt,
                            profiles = sortedProfiles.filter {
                                it.subscriptionId == subscription.id
                            },
                        ),
                    )
                }
            val ungrouped = sortedProfiles.filter { it.subscriptionId == null }
            if (ungrouped.isNotEmpty()) {
                add(
                    SubscriptionSection(
                        id = UNGROUPED_ID,
                        name = "本地节点",
                        updatedAt = null,
                        profiles = ungrouped,
                    ),
                )
            }
        }
    }
    var selectedGroupId by remember { mutableStateOf(ALL_NODES_ID) }
    LaunchedEffect(sections.map { it.id }) {
        if (sections.isNotEmpty() && sections.none { it.id == selectedGroupId }) {
            selectedGroupId = sections.first().id
        }
    }
    val activeSection = sections.firstOrNull { it.id == selectedGroupId }
        ?: sections.firstOrNull()
    val activeProfiles = activeSection?.profiles.orEmpty()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        item(key = "header") {
            Column(modifier = Modifier.padding(horizontal = AppDimens.ScreenHorizontal)) {
                Spacer(Modifier.height(9.dp))
                ScreenHeader(
                    title = "节点",
                    iconRes = R.drawable.ic_page_nodes,
                    subtitle = "订阅与分组",
                    actions = {
                        HeaderIconButton(
                            onClick = { showSearch = true },
                            iconRes = R.drawable.ic_search,
                            contentDescription = "搜索节点",
                        )
                        HeaderIconButton(
                            onClick = onRequestLatencyTest,
                            iconRes = R.drawable.ic_speed,
                            contentDescription = if (latencyState.running) {
                                "正在测速 ${latencyState.completedCount}/${latencyState.totalCount}"
                            } else {
                                "全部节点测速"
                            },
                            enabled = !latencyState.running,
                        )
                        HeaderIconButton(
                            onClick = { showImport = true },
                            iconRes = R.drawable.ic_add,
                            contentDescription = "导入订阅或节点",
                            primary = true,
                        )
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sections.forEach { section ->
                        SubscriptionChip(
                            iconRes = if (
                                section.id == ALL_NODES_ID ||
                                section.id == UNGROUPED_ID
                            ) {
                                R.drawable.ic_nav_nodes
                            } else {
                                R.drawable.ic_airport
                            },
                            text = "${section.name} ${section.profiles.size}",
                            selected = section.id == (activeSection?.id),
                            onClick = {
                                selectedGroupId = section.id
                            },
                        )
                    }
                }
                Spacer(Modifier.height(13.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${activeProfiles.size} 个节点",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelLarge,
                        color = AppSemanticColors.muted,
                        fontWeight = FontWeight.SemiBold,
                    )
                    NodeSortMenu(
                        current = sortOrder,
                        onSelect = onSort,
                    )
                    if (
                        activeSection != null &&
                        activeSection.id != UNGROUPED_ID &&
                        activeSection.id != ALL_NODES_ID
                    ) {
                        Spacer(Modifier.size(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                                .clickable { onUpdateSubscription(activeSection.id) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                relativeUpdateTime(activeSection.updatedAt),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = AppSemanticColors.subtle,
                            )
                            Icon(
                                painterResource(R.drawable.ic_sync),
                                contentDescription = "更新当前订阅",
                                tint = AppSemanticColors.subtle,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
                if (
                    latencyState.running ||
                    latencyState.error.isNotBlank()
                ) {
                    Spacer(Modifier.height(8.dp))
                    LatencyTestProgressCard(latencyState)
                }
                Spacer(Modifier.height(4.dp))
            }
        }

        item(key = "external-mihomo-profiles") {
            Box(
                modifier = Modifier.padding(
                    horizontal = AppDimens.ScreenHorizontal,
                    vertical = 10.dp,
                ),
            ) {
                externalProfiles()
            }
        }

        if (activeProfiles.isEmpty()) {
            item(key = "empty") {
                Text(
                    when {
                        snapshot.profiles.isEmpty() -> "还没有订阅或节点，点击右上角开始导入。"
                        activeSection?.id == ALL_NODES_ID -> "还没有可用节点。"
                        else -> "当前分组还没有节点。"
                    },
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 22.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
            }
        } else {
            itemsIndexed(
                items = activeProfiles,
                key = { _, profile -> profile.id },
            ) { _, profile ->
                NodeCard(
                    profile = profile,
                    selected = profile.id == snapshot.selectedProfileId,
                    onClick = { onSelect(profile.id) },
                    onFavorite = { onFavorite(profile.id, !profile.favorite) },
                    onMore = { detailProfile = profile },
                    modifier = Modifier
                        .padding(horizontal = AppDimens.ScreenHorizontal)
                        .padding(bottom = 4.dp),
                    latencyError = latencyState.errors[profile.id],
                )
            }
        }
    }

    if (showImport) {
        ImportNodesDialog(
            onDismiss = { showImport = false },
            onImport = { nodes, subscription ->
                onImport(nodes, subscription)
                showImport = false
            },
        )
    }

    detailProfile?.let { profile ->
        SecondaryDialog(
            title = profile.compactDisplayName().ifBlank { "节点详情" },
            onDismissRequest = { detailProfile = null },
            confirmText = "选择",
            onConfirm = {
                onSelect(profile.id)
                detailProfile = null
            },
        ) {
            Text(
                "${profile.type.label} · ${profile.host}:${profile.port}",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
            Spacer(Modifier.height(14.dp))
            HeaderCapsuleButton(
                text = "删除节点",
                onClick = {
                    onDelete(profile.id)
                    detailProfile = null
                },
                destructive = true,
                iconRes = R.drawable.ic_delete,
            )
        }
    }

    if (showSearch) {
        NodeSearchDialog(
            profiles = sortedProfiles,
            selectedProfileId = snapshot.selectedProfileId,
            onSelect = { profileId ->
                onSelect(profileId)
                showSearch = false
            },
            onDismiss = { showSearch = false },
        )
    }
}

@Composable
private fun NodeSortMenu(
    current: NodeSortOrder,
    onSelect: (NodeSortOrder) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier
                .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                .clickable { expanded = true },
            shape = RoundedCornerShape(AppDimens.BadgeCorner),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                AppSemanticColors.line.copy(alpha = 0.9f),
            ),
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(start = 9.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    current.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = AppSemanticColors.muted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                Icon(
                    painterResource(R.drawable.ic_arrow_down),
                    contentDescription = null,
                    tint = AppSemanticColors.subtle,
                    modifier = Modifier.size(11.dp),
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            NodeSortOrder.entries.forEach { option ->
                val selected = option == current
                DropdownMenuItem(
                    text = {
                        Text(
                            option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    trailingIcon = if (selected) {
                        {
                            Icon(
                                painterResource(R.drawable.ic_check),
                                contentDescription = "当前排序",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    } else {
                        null
                    },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                )
            }
        }
    }
}

@Composable
private fun NodeSearchDialog(
    profiles: List<ProxyProfile>,
    selectedProfileId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val results = remember(profiles, query) {
        filterNodeSearchResults(profiles, query)
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        runCatching { focusRequester.requestFocus() }
    }

    SecondaryDialog(
        title = "搜索节点",
        onDismissRequest = onDismiss,
        infoText = "支持中文、英文、地区缩写和拼音，输入时实时匹配节点名与地区。\n\n" +
            "例如：香港、Hong Kong、HK、HKG、xianggang，其他地区同样支持。",
        confirmText = null,
        onConfirm = null,
    ) {
        NodeSearchField(
            value = query,
            onValueChange = { query = it },
            focusRequester = focusRequester,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (query.isBlank()) {
                    "实时搜索全部节点"
                } else {
                    "找到 ${results.size} 个节点"
                },
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "全部节点 · 实时更新",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    letterSpacing = 0.sp,
                ),
                color = AppSemanticColors.muted,
            )
        }
        Spacer(Modifier.height(7.dp))
        when {
            query.isBlank() -> {
                Unit
            }
            results.isEmpty() -> {
                Text(
                    "没有匹配的节点，试试地区缩写或英文名称。",
                    modifier = Modifier.padding(vertical = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(AppDimens.ListSpacing),
                ) {
                    items(
                        items = results,
                        key = { it.id },
                    ) { profile ->
                        NodeSearchResultRow(
                            profile = profile,
                            selected = profile.id == selectedProfileId,
                            onClick = { onSelect(profile.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeSearchResultRow(
    profile: ProxyProfile,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(AppDimens.CardCorner)
    val selectedBorder = semantic.sage
    val checkBackground = semantic.accentStrong
    val checkForeground = semantic.onAccentStrong
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (selected) selectedBorder else semantic.cardBorder(dark),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionBadge(
                name = profile.name,
                size = 29.dp,
                corner = 9.dp,
                fontSize = 11.sp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    profile.compactDisplayName(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(profile.type.label)
                        regionLabel(profile.name)?.let { append(" · $it") }
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.3.sp,
                        lineHeight = 10.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = semantic.muted,
                    maxLines = 1,
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(checkBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = "当前节点",
                        tint = checkForeground,
                        modifier = Modifier.size(10.dp),
                    )
                }
                Spacer(Modifier.size(4.dp))
            }
            profile.latencyMs?.let { latency ->
                Text(
                    "$latency ms",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.3.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = latencyColor(latency),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

internal fun filterNodeSearchResults(
    profiles: List<ProxyProfile>,
    query: String,
): List<ProxyProfile> {
    val raw = query.trim()
    if (raw.isBlank()) return emptyList()
    val compactQuery = normalizeNodeSearch(raw)
    if (compactQuery.isBlank()) return emptyList()

    val region = RegionCatalog.resolve(raw)
    val regionAliases = region
        ?.let { info ->
            (info.aliases + info.code)
                .map(::normalizeNodeSearch)
                .filter { it.isNotBlank() }
                .distinct()
                .sortedByDescending { it.length }
        }
        .orEmpty()
    val regionOnly = compactQuery in regionAliases
    val remainder = if (region == null) {
        compactQuery
    } else {
        var value = compactQuery
        regionAliases.forEach { alias -> value = value.replace(alias, "") }
        value
    }
    val extraNeedles = Regex("[a-z]+|\\d+|[\\u4e00-\\u9fff]+")
        .findAll(remainder)
        .map { it.value }
        .filter { it.isNotBlank() }
        .toList()

    return profiles.filter { profile ->
        val searchable = buildString {
            append(profile.name)
            append(' ')
            append(profile.host)
            append(' ')
            append(profile.type.label)
        }
        val compactText = normalizeNodeSearch(searchable)
        if (
            compactText.contains(compactQuery) ||
            searchable.contains(raw, ignoreCase = true)
        ) {
            return@filter true
        }
        if (region == null) return@filter false
        val profileRegion = RegionCatalog.resolve(profile.name)?.code ?: return@filter false
        if (profileRegion != region.code) return@filter false
        regionOnly || extraNeedles.all { needle -> compactText.contains(needle) }
    }
}

internal fun sortNodeProfiles(
    profiles: List<ProxyProfile>,
    order: NodeSortOrder,
): List<ProxyProfile> = when (order) {
    NodeSortOrder.LATENCY -> profiles.sortedWith(
        compareBy<ProxyProfile> { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { nodeRegionRank(it) }
            .thenBy { nodeSortName(it) }
            .thenBy { it.id },
    )
    NodeSortOrder.REGION -> profiles.sortedWith(
        compareBy<ProxyProfile> { nodeRegionRank(it) }
            .thenBy { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { nodeSortName(it) }
            .thenBy { it.id },
    )
    NodeSortOrder.NAME -> profiles.sortedWith(
        compareBy<ProxyProfile> { nodeSortName(it) }
            .thenBy { nodeRegionRank(it) }
            .thenBy { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { it.id },
    )
}

private fun nodeRegionRank(profile: ProxyProfile): Int =
    RegionCatalog.resolve(profile.name)?.let { nodeRegionOrder[it.code] } ?: Int.MAX_VALUE

private fun nodeSortName(profile: ProxyProfile): String =
    profile.compactDisplayName().trim().lowercase(Locale.ROOT)

private fun normalizeNodeSearch(value: String): String = buildString {
    value.lowercase().forEach { char ->
        if (char.isLetterOrDigit()) append(char)
    }
}

@Composable
private fun LatencyTestProgressCard(state: LatencyTestState) {
    val semantic = AppSemanticColors
    val statusColor = when {
        state.error.isNotBlank() && !state.running -> semantic.rose
        state.running -> semantic.blue
        state.failedCount > 0 -> semantic.sand
        else -> semantic.sage
    }
    val title = when {
        state.running -> "正在测速"
        state.error.isNotBlank() -> "测速未完成"
        state.failedCount > 0 -> "测速完成"
        else -> "全部完成"
    }
    val detail = when {
        state.error.isNotBlank() && !state.running -> state.error
        state.running -> buildString {
            append("成功 ${state.successCount}")
            append(" · 失败 ${state.failedCount}")
            append(" · 剩余 ${(state.totalCount - state.completedCount).coerceAtLeast(0)}")
        }
        state.failedCount > 0 -> "成功 ${state.successCount} · 失败 ${state.failedCount}"
        else -> "成功 ${state.successCount} 个节点"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            semantic.line.copy(alpha = 0.72f),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MiniBadge(
                tint = statusColor,
                background = statusColor.copy(alpha = 0.14f),
                iconRes = R.drawable.ic_speed,
                size = 32.dp,
                corner = 11.dp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "${state.completedCount} / ${state.totalCount}",
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = statusColor,
                    trackColor = semantic.line.copy(alpha = 0.42f),
                )
                Text(
                    detail,
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                    color = if (state.error.isNotBlank() && !state.running) {
                        semantic.rose
                    } else {
                        semantic.muted
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun NodeSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    focusRequester: FocusRequester,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.82f),
        border = androidx.compose.foundation.BorderStroke(
            1.5.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.68f),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .padding(start = 12.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = AppSemanticColors.subtle,
                modifier = Modifier.size(17.dp),
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp)
                    .focusRequester(focusRequester),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                decorationBox = { innerTextField ->
                    Box {
                        if (value.isBlank()) {
                            Text(
                                "搜索节点名、地区、缩写或拼音",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppSemanticColors.subtle,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            if (value.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .size(21.dp)
                        .clip(CircleShape)
                        .background(AppSemanticColors.line.copy(alpha = 0.22f))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_close),
                        contentDescription = "清空搜索",
                        tint = AppSemanticColors.muted,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SubscriptionChip(
    @androidx.annotation.DrawableRes iconRes: Int,
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val semantic = AppSemanticColors
    val deep = semantic.accentStrong
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(AppDimens.ChipCorner))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(AppDimens.ChipCorner),
        color = if (selected) deep else MaterialTheme.colorScheme.surface.copy(alpha = 0.76f),
        border = if (selected) null else androidx.compose.foundation.BorderStroke(
            1.dp,
            AppSemanticColors.line.copy(alpha = 0.9f),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val tint = if (selected) semantic.onAccentStrong else semantic.muted
            Icon(
                painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                color = tint,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NodeCard(
    profile: ProxyProfile,
    selected: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    latencyError: String? = null,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(AppDimens.CardCorner)
    val selectedBorder = semantic.sage
    val checkBackground = semantic.accentStrong
    val checkForeground = semantic.onAccentStrong
    Surface(
        modifier = modifier
            .fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            if (selected) {
                selectedBorder
            } else {
                semantic.cardBorder(dark)
            },
        ),
        shadowElevation = AppDimens.CardElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onMore)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionBadge(
                name = profile.name,
                size = 31.dp,
                corner = 10.dp,
                fontSize = 12.sp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    profile.compactDisplayName(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = AppTextSizes.ItemTitle,
                        lineHeight = AppTextSizes.ItemTitleLine,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(profile.type.label)
                        regionLabel(profile.name)?.let { append(" · $it") }
                    },
                    modifier = Modifier.padding(top = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = AppTextSizes.ItemMeta,
                        lineHeight = AppTextSizes.ItemMetaLine,
                    ),
                    color = semantic.muted,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(checkBackground),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = "当前节点",
                        tint = checkForeground,
                        modifier = Modifier.size(10.dp),
                    )
                }
                Spacer(Modifier.size(4.dp))
            }
            when {
                latencyError != null -> Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "失败",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = semantic.rose,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        latencyError,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = semantic.rose,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                profile.latencyMs != null -> Text(
                    "${profile.latencyMs} ms",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                    ),
                    color = latencyColor(profile.latencyMs),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(
                        if (profile.favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                    ),
                    contentDescription = if (profile.favorite) "取消收藏" else "收藏",
                    tint = if (profile.favorite) semantic.sand else semantic.subtle,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private enum class ImportMode {
    SUBSCRIPTION,
    LOCAL_NODES,
}

@Composable
private fun ImportNodesDialog(
    onDismiss: () -> Unit,
    onImport: (List<ProxyProfile>, SubscriptionDraft?) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var mode by remember { mutableStateOf(ImportMode.SUBSCRIPTION) }
    var content by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val source = content.trim()
    val isSubscription = mode == ImportMode.SUBSCRIPTION
    val sourceValid = if (isSubscription) {
        source.startsWith("https://", ignoreCase = true) &&
            !ShareLinkParser.isHttpsProxyLink(source)
    } else {
        content.isNotBlank()
    }

    SecondaryDialog(
        title = "导入订阅或节点",
        onDismissRequest = onDismiss,
        infoText = if (isSubscription) {
            "输入 HTTPS 订阅地址，导入后会创建独立的订阅分组。"
        } else {
            "粘贴节点分享链接或 Base64 节点列表，导入后统一归入“本地节点”分组。"
        },
        confirmText = when {
            loading -> "正在导入"
            isSubscription -> "导入订阅"
            else -> "导入到本地节点"
        },
        confirmEnabled = sourceValid && !loading,
        contentScrollable = true,
        onConfirm = {
            scope.launch {
                loading = true
                error = null
                runCatching {
                    if (isSubscription) {
                        val subscription = SubscriptionDraft(
                            SubscriptionImporter.nameFromUrl(source),
                            source,
                        )
                        val nodes = SubscriptionImporter.fetch(subscription.url)
                        onImport(nodes, subscription)
                    } else {
                        val nodes = withContext(Dispatchers.Default) {
                            ShareLinkParser.parseMany(content)
                        }
                        onImport(nodes, null)
                    }
                }.onFailure {
                    error = it.message ?: "导入失败"
                }
                loading = false
            }
        },
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(17.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 0.dp,
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    ImportMode.SUBSCRIPTION to "导入订阅",
                    ImportMode.LOCAL_NODES to "导入节点",
                ).forEach { (value, label) ->
                    val active = mode == value
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(RoundedCornerShape(AppDimens.ChipCorner))
                            .background(
                                if (active) {
                                    AppSemanticColors.accentStrong
                                } else {
                                    androidx.compose.ui.graphics.Color.Transparent
                                },
                            )
                            .clickable {
                                mode = value
                                content = ""
                                error = null
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (active) {
                                AppSemanticColors.onAccentStrong
                            } else {
                                AppSemanticColors.muted
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(11.dp))
        OutlinedTextField(
            value = content,
            onValueChange = {
                content = it
                error = null
            },
            modifier = if (isSubscription) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp)
            },
            placeholder = {
                Text(
                    if (isSubscription) {
                        "https://…/subscription"
                    } else {
                        "vless://…、trojan://… 或粘贴多行节点"
                    },
                )
            },
            singleLine = isSubscription,
            minLines = if (isSubscription) 1 else 5,
            maxLines = if (isSubscription) 1 else 8,
            shape = RoundedCornerShape(17.dp),
        )
        error?.let {
            Text(
                it,
                modifier = Modifier.padding(top = 9.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.rose,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderCapsuleButton(
                text = "从剪贴板粘贴",
                onClick = {
                    clipboard.getText()?.text?.let { content = it }
                    error = null
                },
                iconRes = R.drawable.ic_paste,
            )
            Spacer(Modifier.weight(1f))
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(21.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
internal fun latencyColor(latency: Int?): androidx.compose.ui.graphics.Color = when {
    latency == null -> AppSemanticColors.subtle
    latency < 120 -> AppSemanticColors.sage
    latency < 260 -> AppSemanticColors.sand
    else -> AppSemanticColors.rose
}

internal fun ProxyProfile.compactDisplayName(): String {
    return name.withoutNodeFlagEmoji().ifBlank { "未命名节点" }
}

private fun regionLabel(name: String): String? =
    RegionCatalog.resolve(name)?.displayName

private fun relativeUpdateTime(updatedAt: Long?): String {
    if (updatedAt == null || updatedAt <= 0) return ""
    val elapsed = (System.currentTimeMillis() - updatedAt).coerceAtLeast(0) / 1000
    return when {
        elapsed < 60 -> "刚刚更新"
        elapsed < 3600 -> "${elapsed / 60} 分钟前更新"
        elapsed < 86_400 -> "${elapsed / 3600} 小时前更新"
        else -> "${elapsed / 86_400} 天前更新"
    }
}
