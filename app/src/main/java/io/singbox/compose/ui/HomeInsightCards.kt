package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.BuildConfig
import io.singbox.compose.R
import io.singbox.compose.core.ClashInfoBus
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.IpInfoCache
import io.singbox.compose.data.IpInfoService
import io.singbox.compose.data.PublicIpInfo
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.UiSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val IP_REFRESH_SECONDS = 300L

@Composable
internal fun HomeConfigurationCard(
    snapshot: UiSnapshot,
    onClick: () -> Unit,
) {
    val semantic = AppSemanticColors
    val selected = snapshot.selectedMihomoProfile
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
        border = if (LocalIsDarkTheme.current) {
            BorderStroke(1.dp, semantic.line.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_page_nodes),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = semantic.sand,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
            ) {
                Text(
                    "配置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (selected != null) {
                        "${selected.name} · 共 ${snapshot.mihomoProfiles.size} 个"
                    } else {
                        "尚未启用配置 · 点击导入"
                    },
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = semantic.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painterResource(R.drawable.ic_arrow_forward),
                contentDescription = "进入配置管理",
                modifier = Modifier.size(16.dp),
                tint = semantic.subtle,
            )
        }
    }
}

@Composable
internal fun HomeUnlockTestEntryCard(onClick: () -> Unit) {
    val semantic = AppSemanticColors
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
        border = if (LocalIsDarkTheme.current) {
            BorderStroke(1.dp, semantic.line.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_globe),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = semantic.blue,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 11.dp),
            ) {
                Text(
                    "解锁测试",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    "流媒体与 AI 服务可用性 · 当前出口检测",
                    modifier = Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = semantic.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painterResource(R.drawable.ic_arrow_forward),
                contentDescription = "进入解锁测试",
                modifier = Modifier.size(16.dp),
                tint = semantic.subtle,
            )
        }
    }
}

@Composable
internal fun HomeIpInfoCard() {
    val context = LocalContext.current
    val cache = remember(context) { IpInfoCache(context) }
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(cache.load()) }
    var loading by remember { mutableStateOf(info == null) }
    var refreshing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showIp by remember { mutableStateOf(false) }
    var autoRefresh by remember { mutableStateOf(cache.autoRefresh()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        loading = info == null
        error = ""
        scope.launch {
            runCatching { IpInfoService.fetch() }
                .onSuccess {
                    info = it
                    cache.save(it)
                    now = System.currentTimeMillis()
                }
                .onFailure {
                    error = it.message?.takeIf(String::isNotBlank) ?: "获取 IP 信息失败"
                }
            refreshing = false
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        if (info == null) refresh()
    }
    LaunchedEffect(autoRefresh, info?.fetchedAt) {
        if (!autoRefresh) return@LaunchedEffect
        while (true) {
            now = System.currentTimeMillis()
            val remaining = IP_REFRESH_SECONDS -
                (now - (info?.fetchedAt ?: now)) / 1000L
            if (remaining <= 0L) {
                refresh()
                break
            }
            delay(1_000L)
        }
    }

    InsightCard(
        title = "IP 信息",
        iconRes = R.drawable.ic_ip,
        iconTint = AppSemanticColors.blue,
        action = {
            IconButton(onClick = { refresh() }, enabled = !refreshing) {
                Icon(
                    painterResource(R.drawable.ic_restart),
                    contentDescription = "刷新 IP 信息",
                    tint = AppSemanticColors.muted,
                    modifier = Modifier.size(19.dp),
                )
            }
        },
    ) {
        when {
            loading && info == null -> IpInfoSkeleton()
            error.isNotBlank() && info == null -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "获取 IP 信息失败",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                HeaderCapsuleButton(
                    text = "重试",
                    onClick = { refresh() },
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            else -> {
                val current = info ?: PublicIpInfo()
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(0.4f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 7.dp),
                        ) {
                            Text(
                                countryFlag(current.countryCode).ifBlank { "🌐" },
                                fontSize = 22.sp,
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                current.country.ifBlank { "未知" },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 5.dp),
                        ) {
                            Text(
                                "IP:",
                                style = MaterialTheme.typography.bodySmall,
                                color = AppSemanticColors.muted,
                            )
                            Text(
                                if (showIp) current.ip.ifBlank { "-" } else "••••••••••",
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 5.dp),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { showIp = !showIp },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    painterResource(
                                        if (showIp) R.drawable.ic_eye_off else R.drawable.ic_eye,
                                    ),
                                    contentDescription = if (showIp) "隐藏 IP" else "显示 IP",
                                    modifier = Modifier.size(16.dp),
                                    tint = AppSemanticColors.muted,
                                )
                            }
                        }
                        IpInfoLine("自治域", if (current.asn > 0) "AS${current.asn}" else "N/A")
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(0.6f)) {
                        IpInfoLine("服务商", current.organization.ifBlank { "Unknown" })
                        IpInfoLine("组织", current.asnOrganization.ifBlank { "Unknown" })
                        IpInfoLine(
                            "位置",
                            listOf(current.city, current.region)
                                .filter(String::isNotBlank)
                                .joinToString(", ")
                                .ifBlank { "Unknown" },
                        )
                        IpInfoLine("时区", current.timezone.ifBlank { "Unknown" })
                    }
                }
                CompactDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Switch(
                            checked = autoRefresh,
                            onCheckedChange = {
                                autoRefresh = it
                                cache.setAutoRefresh(it)
                            },
                            modifier = Modifier.scale(0.72f),
                        )
                        val remaining = (
                            IP_REFRESH_SECONDS -
                                (now - (current.fetchedAt.takeIf { it > 0 } ?: now)) / 1000L
                            ).coerceAtLeast(0L)
                        Text(
                            "自动刷新" + if (autoRefresh) ": ${remaining}s" else "",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = AppSemanticColors.muted,
                        )
                    }
                    Text(
                        "${current.countryCode.ifBlank { "N/A" }}, " +
                            "${formatCoordinate(current.longitude)}, " +
                            formatCoordinate(current.latitude),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = AppSemanticColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun HomeClashInfoCard(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    onRestartConnection: () -> Unit,
    onOpenRules: () -> Unit,
) {
    val clashInfo by ClashInfoBus.state.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(connection.status, connection.startedAt) {
        while (connection.status == VpnStatus.CONNECTED) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val uptime = if (connection.status == VpnStatus.CONNECTED && connection.startedAt > 0) {
        ((now - connection.startedAt) / 1000L).coerceAtLeast(0L)
    } else {
        0L
    }
    val systemProxyAddress = if (snapshot.settings.runtimeMode == RuntimeMode.PROXY) {
        "127.0.0.1:${snapshot.settings.proxyPort}"
    } else {
        "VPN · 172.19.0.2"
    }

    InsightCard(
        title = "Clash 信息",
        iconRes = R.drawable.ic_page_routing,
        iconTint = AppSemanticColors.sand,
        action = {
            IconButton(
                onClick = onRestartConnection,
                enabled = connection.status == VpnStatus.CONNECTED ||
                    connection.status == VpnStatus.CONNECTING,
            ) {
                Icon(
                    painterResource(R.drawable.ic_restart),
                    contentDescription = "重启内核",
                    tint = AppSemanticColors.muted,
                    modifier = Modifier.size(19.dp),
                )
            }
        },
    ) {
        ClashInfoLine("内核版本", BuildConfig.CORE_VERSION.ifBlank { "-" })
        CompactDivider()
        ClashInfoLine("系统代理地址", systemProxyAddress)
        CompactDivider()
        ClashInfoLine("混合代理端口", snapshot.settings.proxyPort.toString())
        CompactDivider()
        ClashInfoLine("运行时间", formatUptime(uptime))
        CompactDivider()
        ClashInfoLine(
            label = "规则数量",
            value = clashInfo.rulesCount?.toString() ?: "-",
            onClick = onOpenRules,
        )
    }
}

@Composable
internal fun ConfigurationManagerScreen(
    snapshot: UiSnapshot,
    actions: AppUiActions,
    onBack: () -> Unit,
    openImportRequest: Int,
) {
    var importRequest by remember { mutableLongStateOf(openImportRequest.toLong()) }
    var showProviderOverride by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = 26.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeaderIconButton(
                onClick = onBack,
                iconRes = R.drawable.ic_arrow_back,
                contentDescription = "返回首页",
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
            ) {
                Text(
                    "配置",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    "导入、更新和启用完整 mihomo 配置",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppSemanticColors.muted,
                )
            }
            HeaderCapsuleButton(
                text = "订阅覆写",
                onClick = { showProviderOverride = true },
                iconRes = R.drawable.ic_page_link,
            )
            Spacer(Modifier.size(5.dp))
            HeaderIconButton(
                onClick = { importRequest++ },
                iconRes = R.drawable.ic_import_config,
                contentDescription = "导入完整配置",
            )
        }
        Spacer(Modifier.height(14.dp))
        ExternalMihomoProfilesList(
            snapshot = snapshot,
            actions = actions,
            openImportRequest = importRequest.toInt(),
        )
    }
    if (showProviderOverride) {
        ProxyProviderOverrideDialog(
            initialOverrides = snapshot.settings.proxyProviderOverrides,
            onDismiss = { showProviderOverride = false },
            onSave = actions.onSaveProxyProviderOverrides,
        )
    }
}

@Composable
private fun InsightCard(
    title: String,
    iconRes: Int,
    iconTint: androidx.compose.ui.graphics.Color,
    action: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
        tonalElevation = 0.dp,
        border = if (LocalIsDarkTheme.current) {
            BorderStroke(1.dp, AppSemanticColors.line.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(iconRes),
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = iconTint,
                )
                Text(
                    title,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 7.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                action()
            }
            Spacer(Modifier.height(8.dp))
            CompactDivider()
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun IpInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            "$label:",
            modifier = Modifier.width(43.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = AppSemanticColors.muted,
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ClashInfoLine(label: String, value: String) {
    ClashInfoLine(label = label, value = value, onClick = null)
}

@Composable
private fun ClashInfoLine(
    label: String,
    value: String,
    onClick: (() -> Unit)?,
) {
    val semantic = AppSemanticColors
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(
            if (onClick != null) {
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(horizontal = if (onClick != null) 2.dp else 0.dp, vertical = 8.dp)
    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = AppSemanticColors.muted,
        )
        Row(
            modifier = Modifier.padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onClick != null) {
                Icon(
                    painterResource(R.drawable.ic_arrow_right),
                    contentDescription = "查看规则",
                    modifier = Modifier.size(13.dp),
                    tint = semantic.subtle,
                )
            }
        }
    }
}

@Composable
private fun IpInfoSkeleton() {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        listOf(0.58f, 0.8f, 0.68f, 0.48f).forEach { fraction ->
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(20.dp)
                    .clip(RoundedCornerShape(6.dp)),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth().height(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                ) {}
            }
        }
    }
}

private fun countryFlag(countryCode: String): String {
    val normalized = countryCode.trim().uppercase()
    if (normalized.length != 2 || normalized.any { it !in 'A'..'Z' }) return ""
    return normalized.map { Character.toChars(0x1F1E6 + (it - 'A')) }
        .joinToString("") { String(it) }
}

private fun formatCoordinate(value: Double): String =
    if (value == 0.0) "N/A" else "%.2f".format(value)

private fun formatUptime(totalSeconds: Long): String {
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d:%02d".format(hours, minutes, seconds)
}
