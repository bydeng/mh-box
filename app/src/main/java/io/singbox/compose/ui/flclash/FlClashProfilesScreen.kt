package io.singbox.compose.ui.flclash

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RouteTargetResolver
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.RuleDownloader
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.ui.RegionBadge
import io.singbox.compose.ui.ExternalMihomoProfilesCard
import io.singbox.compose.ui.compactDisplayName
import io.singbox.compose.ui.sortNodeProfiles
import io.singbox.compose.ui.withoutNodeFlagEmoji
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class FlClashTargetGroup(
    val id: String,
    val name: String,
    val profiles: List<ProxyProfile>,
)

@Composable
internal fun FlClashProfilesScreen(
    snapshot: UiSnapshot,
    callbacks: FlClashCallbacks,
    onOpenRuleEditor: (String?) -> Unit,
    onOpenImport: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var updatingRules by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf("") }
    var updateFailed by remember { mutableStateOf(false) }

    fun updateAllRules() {
        if (updatingRules) return
        scope.launch {
            updatingRules = true
            updateFailed = false
            val rules = snapshot.customRules
            val updated = mutableListOf<CustomRouteRule>()
            var failures = 0
            var firstError = ""
            rules.forEachIndexed { index, rule ->
                updateMessage = "正在更新 ${index + 1}/${rules.size}"
                runCatching {
                    RuleDownloader.update(context, rule)
                }.onSuccess {
                    updated += it
                }.onFailure {
                    failures++
                    if (firstError.isBlank()) firstError = it.message.orEmpty()
                }
            }
            if (updated.isNotEmpty()) callbacks.onUpdateCustomRules(updated)
            updateFailed = failures > 0
            updateMessage = if (failures == 0) {
                "已更新 ${updated.size} 条规则"
            } else {
                "成功 ${updated.size} 条，失败 $failures 条" +
                    firstError.takeIf(String::isNotBlank)?.let { "：$it" }.orEmpty()
            }
            updatingRules = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(FlClashDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(FlClashDimens.GridSpacing),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "配置与规则",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        "${snapshot.subscriptions.size} 个订阅 · " +
                            "${snapshot.customRules.count { it.enabled }} 条启用规则",
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlClashPillButton(text = "导入", onClick = onOpenImport)
                Spacer(Modifier.width(8.dp))
                FlClashPillButton(
                    text = if (updatingRules) "更新中" else "更新规则",
                    onClick = ::updateAllRules,
                    enabled = !updatingRules && snapshot.customRules.isNotEmpty(),
                    filled = true,
                )
            }
        }

        item(key = "external-mihomo-profiles") {
            ExternalMihomoProfilesCard(snapshot, callbacks)
        }

        item(key = "routing-mode") {
            FlClashSectionCard(
                title = "分流模式",
                subtitle = "切换后复用原有路由配置",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        RoutingMode.RULES to "规则",
                        RoutingMode.GLOBAL to "全局",
                        RoutingMode.DIRECT to "直连",
                    ).forEach { (mode, label) ->
                        val active = snapshot.routing.mode == mode
                        Surface(
                            onClick = { callbacks.onRoutingMode(mode) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(FlClashDimens.PillCorner),
                            color = if (active) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (active) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ) {
                            Text(
                                label,
                                modifier = Modifier.padding(vertical = 9.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        item(key = "default-policy") {
            FlClashSectionCard(
                title = "默认策略",
                subtitle = if (snapshot.routing.mode == RoutingMode.RULES) {
                    "以下开关仅在规则分流模式生效"
                } else {
                    "当前不是规则分流模式"
                },
            ) {
                val enabled = snapshot.routing.mode == RoutingMode.RULES
                val rows = listOf(
                    Triple("局域网直连", snapshot.routing.bypassLan, callbacks.onBypassLan),
                    Triple("仅拦截 YouTube QUIC", snapshot.routing.blockQuic, callbacks.onBlockQuic),
                    Triple("广告与跟踪", snapshot.routing.blockAds, callbacks.onBlockAds),
                    Triple("Google Play", snapshot.routing.googlePlay, callbacks.onGooglePlay),
                    Triple("中国域名直连", snapshot.routing.chinaDomains, callbacks.onChinaDomains),
                    Triple("中国 IP 直连", snapshot.routing.chinaIp, callbacks.onChinaIp),
                )
                rows.forEach { (title, checked, onCheckedChange) ->
                    FlClashSettingRow(
                        title = title,
                        subtitle = if (checked) "已开启" else "已关闭",
                        showChevron = false,
                        trailing = {
                            Switch(
                                checked = checked,
                                onCheckedChange = onCheckedChange,
                                enabled = enabled,
                            )
                        },
                    )
                }
            }
        }

        item(key = "rule-title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "自定义规则",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "点按规则进入二级编辑页，目标节点按订阅分组",
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlClashPillButton(
                    text = "新建规则",
                    onClick = { onOpenRuleEditor(null) },
                    filled = true,
                )
            }
        }

        if (updateMessage.isNotBlank()) {
            item(key = "update-status") {
                FlClashCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        updateMessage,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (updateFailed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        if (snapshot.customRules.isEmpty()) {
            item(key = "rules-empty") {
                FlClashCard {
                    Text(
                        "暂无自定义规则，点击“新建规则”添加。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(
                items = snapshot.customRules,
                key = { rule -> "rule-${rule.id}" },
            ) { rule ->
                val target = RouteTargetResolver.targetLabel(
                    rule,
                    snapshot.profiles,
                    snapshot.selectedProfile,
                ).withoutNodeFlagEmoji()
                val effective = rule.enabled && snapshot.routing.mode == RoutingMode.RULES
                FlClashCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (effective) 1f else 0.58f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenRuleEditor(rule.id) }
                                .padding(vertical = 3.dp),
                        ) {
                            Text(
                                rule.name.ifBlank { "自定义规则" },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "目标节点 · $target",
                                modifier = Modifier.padding(top = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { checked ->
                                callbacks.onToggleCustomRule(rule.id, checked)
                            },
                        )
                        Box(
                            modifier = Modifier
                                .clickable { onOpenRuleEditor(rule.id) }
                                .padding(start = 4.dp),
                        ) {
                            FlClashChevron()
                        }
                    }
                }
            }
        }

        item(key = "subscriptions") {
            FlClashSectionCard(
                title = "订阅更新",
                subtitle = "${snapshot.subscriptions.size} 个订阅",
                actionText = "全部更新",
                onAction = callbacks.onUpdateAllSubscriptions,
            ) {
                if (snapshot.subscriptions.isEmpty()) {
                    Text(
                        "暂无订阅，可通过右上角“导入”添加。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    snapshot.subscriptions.forEach { subscription ->
                        val count = snapshot.profiles.count {
                            it.subscriptionId == subscription.id
                        }
                        FlClashSettingRow(
                            title = subscription.name,
                            subtitle = "$count 个节点 · ${formatRuleUpdateTime(subscription.updatedAt)}",
                            showChevron = false,
                            trailing = {
                                FlClashPillButton(
                                    text = "更新",
                                    onClick = {
                                        callbacks.onUpdateSubscription(subscription.id)
                                    },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlClashRuleEditorPage(
    snapshot: UiSnapshot,
    existing: CustomRouteRule?,
    onBack: () -> Unit,
    onSaved: (CustomRouteRule) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(existing?.id) {
        mutableStateOf(existing?.name.orEmpty())
    }
    var sourceUrl by remember(existing?.id) {
        mutableStateOf(existing?.sourceUrl.orEmpty())
    }
    var selectedNodeId by remember(existing?.id) {
        mutableStateOf(
            existing?.targetProfileId?.takeIf { targetId ->
                snapshot.profiles.any { it.id == targetId }
            },
        )
    }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    val normalizedName = name.trim()
    val normalizedUrl = sourceUrl.trim()
    val sourceChanged = existing != null && normalizedUrl != existing.sourceUrl.trim()
    val valid = normalizedName.isNotBlank() &&
        normalizedUrl.startsWith("https://", ignoreCase = true) &&
        !loading

    fun save() {
        if (!valid) return
        scope.launch {
            loading = true
            error = null
            try {
                val saved = if (existing == null) {
                    RuleDownloader.download(
                        context = context,
                        name = normalizedName,
                        sourceUrl = normalizedUrl,
                        targetProfileId = selectedNodeId,
                    )
                } else {
                    val updated = existing.copy(
                        name = normalizedName,
                        sourceUrl = normalizedUrl,
                        targetProfileId = selectedNodeId,
                    )
                    if (sourceChanged) RuleDownloader.update(context, updated) else updated
                }
                onSaved(saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "规则保存失败"
            } finally {
                loading = false
            }
        }
    }

    val sortedProfiles = remember(snapshot.profiles, snapshot.settings.nodeSortOrder) {
        sortNodeProfiles(snapshot.profiles, snapshot.settings.nodeSortOrder)
    }
    val groups = remember(snapshot.subscriptions, sortedProfiles) {
        buildList {
            if (sortedProfiles.isNotEmpty()) {
                add(FlClashTargetGroup("__all__", "全部节点", sortedProfiles))
            }
            snapshot.subscriptions.forEach { subscription ->
                val profiles = sortedProfiles.filter {
                    it.subscriptionId == subscription.id
                }
                if (profiles.isNotEmpty()) {
                    add(FlClashTargetGroup(subscription.id, subscription.name, profiles))
                }
            }
            val local = sortedProfiles.filter { it.subscriptionId == null }
            if (local.isNotEmpty()) {
                add(FlClashTargetGroup("__local__", "本地节点", local))
            }
        }
    }
    var selectedGroupId by remember { mutableStateOf("__all__") }
    LaunchedEffect(groups.map { it.id }) {
        if (groups.isNotEmpty() && groups.none { it.id == selectedGroupId }) {
            selectedGroupId = groups.first().id
        }
    }
    val activeGroup = groups.firstOrNull { it.id == selectedGroupId }
        ?: groups.firstOrNull()
    val activeProfiles = activeGroup?.profiles.orEmpty()

    BackHandler(enabled = !loading) {
        onBack()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(FlClashDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(FlClashDimens.GridSpacing),
    ) {
        item(key = "editor-header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlClashPillButton(
                        text = "返回",
                        onClick = { if (!loading) onBack() },
                    )
                    Text(
                        if (existing == null) "新建规则" else "编辑规则",
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlClashPillButton(
                        text = "说明",
                        onClick = { showHelp = true },
                    )
                    if (existing != null && onDelete != null) {
                        Spacer(Modifier.width(8.dp))
                        FlClashPillButton(
                            text = "删除",
                            onClick = onDelete,
                            enabled = !loading,
                            destructive = true,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FlClashPillButton(
                        text = when {
                            loading -> "正在保存"
                            existing == null -> "下载并添加"
                            sourceChanged -> "保存并更新"
                            else -> "保存修改"
                        },
                        onClick = ::save,
                        enabled = valid,
                        filled = true,
                    )
                }
            }
        }

        item(key = "rule-fields") {
            FlClashSectionCard(title = "规则信息", subtitle = "名称和远程规则地址") {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("规则名称") },
                    placeholder = { Text("例如 Netflix-US") },
                    singleLine = true,
                    shape = RoundedCornerShape(FlClashDimens.CardCorner),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = sourceUrl,
                    onValueChange = {
                        sourceUrl = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("规则地址") },
                    placeholder = { Text("https://…/rule.srs") },
                    singleLine = true,
                    shape = RoundedCornerShape(FlClashDimens.CardCorner),
                )
                error?.let { message ->
                    Text(
                        message,
                        modifier = Modifier.padding(top = 9.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        item(key = "target-header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "目标节点",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groups.forEach { group ->
                        val selected = group.id == activeGroup?.id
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
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            ),
                        ) {
                            Text(
                                "${group.name} ${group.profiles.size}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                ),
                            )
                        }
                    }
                }
            }
        }

        item(key = "target-auto") {
            FlClashCard(
                onClick = { selectedNodeId = null },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "跟随主节点",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 16.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "随软件当前默认节点自动切换",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlClashTargetCheck(selectedNodeId == null)
                }
            }
        }

        items(
            items = activeProfiles,
            key = { profile -> "target-${profile.id}" },
        ) { profile ->
            val selected = selectedNodeId == profile.id
            FlClashCard(
                onClick = { selectedNodeId = profile.id },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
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
                    ) {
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
                            profile.type.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlClashTargetCheck(selected)
                }
            }
        }

        if (activeProfiles.isEmpty()) {
            item(key = "target-empty") {
                FlClashCard {
                    Text(
                        "当前分组还没有可选择的目标节点。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showHelp) {
        FlClashDialog(
            title = "规则编辑说明",
            onDismissRequest = { showHelp = false },
            confirmText = "知道了",
            onConfirm = { showHelp = false },
            showDismiss = false,
        ) {
            Text(
                "保存时会下载并校验规则文件；修改规则地址后会重新下载并替换旧规则。" +
                    "目标节点可选择跟随主节点，也可以固定到具体节点。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FlClashTargetCheck(selected: Boolean) {
    Surface(
        shape = RoundedCornerShape(FlClashDimens.PillCorner),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
    ) {
        Text(
            if (selected) "已选" else "选择",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
            ),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

private fun formatRuleUpdateTime(timestamp: Long): String {
    if (timestamp <= 0L) return "尚未更新"
    return "更新于 " + SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        .format(Date(timestamp))
}
