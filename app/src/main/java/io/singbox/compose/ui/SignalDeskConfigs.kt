package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.ClashInfoBus
import io.singbox.compose.core.ProxyGroupsBus
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.UiSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
internal fun SignalConfigurationManagerScreen(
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
            .padding(horizontal = 16.dp)
            .padding(bottom = 26.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        SignalSubHeader(
            title = "配置",
            subtitle = "导入、更新和启用完整 mihomo 配置",
            onBack = onBack,
            actions = {
                SignalCapsuleButton(
                    text = "订阅覆写",
                    onClick = { showProviderOverride = true },
                    height = 32.dp,
                    contentPadding = 10.dp,
                )
                SignalIconButton(
                    iconRes = R.drawable.ic_import_config,
                    contentDescription = "导入完整配置",
                    onClick = { importRequest++ },
                    size = 34.dp,
                    iconSize = 17.dp,
                )
            },
        )
        Spacer(Modifier.height(10.dp))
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
internal fun SignalMihomoProfilesList(
    snapshot: UiSnapshot,
    message: String,
    busyId: String?,
    onImport: () -> Unit,
    onEnable: (String) -> Unit,
    onEdit: (MihomoProfileSummary) -> Unit,
    onUpdate: (MihomoProfileSummary) -> Unit,
    onDelete: (MihomoProfileSummary) -> Unit,
) {
    val p = signalPalette()
    val groupsState by ProxyGroupsBus.state.collectAsStateWithLifecycle()
    val clashInfo by ClashInfoBus.state.collectAsStateWithLifecycle()
    val profiles = snapshot.mihomoProfiles
    val active = snapshot.selectedMihomoProfile
    val others = profiles.filter { it.id != active?.id }
    val groupCount = groupsState.groups.size.takeIf { it > 0 }
    val nodeCount = remember(groupsState.groups) {
        groupsState.groups
            .asSequence()
            .flatMap { it.options.asSequence() }
            .map { it.name }
            .distinct()
            .count()
            .takeIf { it > 0 }
    }
    val ruleCount = clashInfo.rulesCount?.takeIf { it > 0 }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        if (active != null) {
            SignalActiveProfileCard(
                profile = active,
                groupCount = groupCount,
                ruleCount = ruleCount,
                nodeCount = nodeCount,
                busy = busyId == active.id,
                anyBusy = busyId != null,
                onUpdate = { onUpdate(active) },
                onEdit = { onEdit(active) },
                onDelete = { onDelete(active) },
            )
        }
        others.forEach { profile ->
            SignalInactiveProfileCard(
                profile = profile,
                busy = busyId == profile.id,
                anyBusy = busyId != null,
                onEnable = { onEnable(profile.id) },
                onEdit = { onEdit(profile) },
                onUpdate = { onUpdate(profile) },
                onDelete = { onDelete(profile) },
            )
        }
        if (profiles.isEmpty()) {
            SignalCard(
                shape = RoundedCornerShape(22.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 14.dp,
                    vertical = 15.dp,
                ),
            ) {
                Text(
                    "暂无配置",
                    style = signalBodyStyle(13.5.sp, FontWeight.Bold),
                    color = p.ink,
                )
                Text(
                    "导入 HTTPS 订阅链接或完整 mihomo YAML 后即可启用。",
                    modifier = Modifier.padding(top = 3.dp),
                    style = signalBodyStyle(11.sp, FontWeight.Medium),
                    color = p.muted,
                )
            }
        }
        SignalImportConfigCard(onClick = onImport)
        if (message.isNotBlank()) {
            Text(
                message,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp),
                style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                color = p.muted,
            )
        }
    }
}

@Composable
private fun SignalActiveProfileCard(
    profile: MihomoProfileSummary,
    groupCount: Int?,
    ruleCount: Int?,
    nodeCount: Int?,
    busy: Boolean,
    anyBusy: Boolean,
    onUpdate: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = signalPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(p.forest, p.forest2)))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(26.dp)),
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val center = Offset(size.width - 36.dp.toPx(), 26.dp.toPx())
            val lime = Color(0xFFD9F36A)
            drawCircle(
                color = lime.copy(alpha = 0.15f),
                radius = 58.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = lime.copy(alpha = 0.15f),
                radius = 88.dp.toPx(),
                center = center,
                style = Stroke(
                    width = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(3.dp.toPx(), 6.dp.toPx()),
                    ),
                ),
            )
            drawCircle(
                color = lime.copy(alpha = 0.55f),
                radius = 118.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 15.dp, end = 15.dp, top = 15.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = Color(0xFFD9F36A),
                    tonalElevation = 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .heightIn(min = 24.dp)
                            .padding(horizontal = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF182D0B)),
                        )
                        Text(
                            "当前启用",
                            style = signalBodyStyle(10.5.sp, FontWeight.ExtraBold),
                            color = Color(0xFF182D0B),
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    relativeUpdateTime(profile.updatedAt),
                    style = signalBodyStyle(10.5.sp, FontWeight.Medium),
                    color = p.heroMuted,
                    maxLines = 1,
                )
            }
            Text(
                profile.name,
                modifier = Modifier.padding(top = 11.dp),
                style = signalDisplayStyle(20.sp, FontWeight.ExtraBold, (-0.2).sp, 24.sp),
                color = p.heroText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                redactUrlForDisplay(profile.url),
                modifier = Modifier.padding(top = 5.dp),
                style = signalMonoStyle(10.5.sp, FontWeight.Medium),
                color = p.heroMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                SignalProfileStat(
                    value = groupCount?.toString() ?: "-",
                    label = "策略组",
                    modifier = Modifier.weight(1f),
                )
                SignalProfileStat(
                    value = ruleCount?.let(::formatNumber) ?: "-",
                    label = "规则",
                    modifier = Modifier.weight(1f),
                )
                SignalProfileStat(
                    value = nodeCount?.toString() ?: "-",
                    label = "节点",
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SignalCapsuleButton(
                    text = if (busy) "更新中" else "更新",
                    onClick = onUpdate,
                    enabled = !anyBusy,
                    tone = SignalButtonTone.LIME,
                    iconRes = R.drawable.ic_sync,
                    height = 32.dp,
                    corner = 11.dp,
                )
                SignalCapsuleButton(
                    text = "编辑",
                    onClick = onEdit,
                    enabled = !anyBusy,
                    tone = SignalButtonTone.GHOST,
                    height = 32.dp,
                    corner = 11.dp,
                )
                Spacer(Modifier.weight(1f))
                SignalIconOnlyButton(
                    iconRes = R.drawable.ic_delete,
                    contentDescription = "删除 ${profile.name}",
                    onClick = onDelete,
                    enabled = !anyBusy,
                    tint = Color(0xFFFFB8A2),
                    background = Color(0x21FF6A3D),
                    borderColor = Color(0x40FF825A),
                )
            }
            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    color = Color(0xFFD9F36A),
                    trackColor = Color.White.copy(alpha = 0.12f),
                )
            }
        }
    }
}

@Composable
private fun SignalProfileStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, p.heroLine, RoundedCornerShape(12.dp))
            .padding(start = 9.dp, end = 9.dp, top = 7.dp, bottom = 8.dp),
    ) {
        Text(
            value,
            style = signalDisplayStyle(16.sp, FontWeight.Bold, 0.sp, 16.sp),
            color = p.heroText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            label,
            modifier = Modifier.padding(top = 4.dp),
            style = signalBodyStyle(10.sp, FontWeight.SemiBold),
            color = p.heroMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun SignalInactiveProfileCard(
    profile: MihomoProfileSummary,
    busy: Boolean,
    anyBusy: Boolean,
    onEnable: () -> Unit,
    onEdit: () -> Unit,
    onUpdate: () -> Unit,
    onDelete: () -> Unit,
) {
    val p = signalPalette()
    val isRemote = profile.url.trim().startsWith("http", ignoreCase = true)
    SignalCard(
        shape = RoundedCornerShape(22.dp),
        onClick = { if (!anyBusy) onEnable() },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 13.dp,
            end = 13.dp,
            top = 12.dp,
            bottom = 11.dp,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                profile.name,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                style = signalBodyStyle(14.5.sp, FontWeight.ExtraBold),
                color = p.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            SignalPill(
                text = "备用",
                foreground = p.muted,
                background = p.surface2,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                minHeight = 20.dp,
                paddingHorizontal = 7.dp,
            )
        }
        Text(
            redactUrlForDisplay(profile.url),
            modifier = Modifier.padding(top = 4.dp),
            style = signalMonoStyle(10.5.sp, FontWeight.Medium),
            color = p.muted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SignalPill(
                text = if (isRemote) "远程订阅" else "本地配置",
                foreground = p.muted,
                background = p.surface2,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                minHeight = 20.dp,
                paddingHorizontal = 7.dp,
            )
            SignalPill(
                text = profileUpdateChip(profile),
                foreground = p.muted,
                background = p.surface2,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                minHeight = 20.dp,
                paddingHorizontal = 7.dp,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            SignalConfigButton(
                text = "启用",
                onClick = onEnable,
                primary = true,
                enabled = !anyBusy,
            )
            SignalConfigButton(
                text = "编辑",
                onClick = onEdit,
                enabled = !anyBusy,
            )
            SignalConfigButton(
                text = if (busy) "更新中" else "更新",
                onClick = onUpdate,
                enabled = !anyBusy,
            )
            Spacer(Modifier.weight(1f))
            SignalIconOnlyButton(
                iconRes = R.drawable.ic_delete,
                contentDescription = "删除 ${profile.name}",
                onClick = onDelete,
                enabled = !anyBusy,
                tint = p.roseInk,
                background = Color.Transparent,
                borderColor = Color.Transparent,
                size = 29.dp,
                corner = 10.dp,
            )
        }
        if (busy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                color = p.ok,
                trackColor = p.surface2,
            )
        }
    }
}

@Composable
private fun SignalConfigButton(
    text: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
) {
    val p = signalPalette()
    val background = if (primary) p.ink else Color.Transparent
    val foreground = if (primary) p.paper else p.ink
    val border = if (primary) p.ink else p.line
    val alpha = if (enabled) 1f else 0.42f
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = background.copy(alpha = background.alpha * alpha),
        border = BorderStroke(1.dp, border.copy(alpha = border.alpha * alpha)),
        tonalElevation = 0.dp,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = 29.dp)
                .padding(horizontal = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text,
                style = signalBodyStyle(11.5.sp, FontWeight.Bold),
                color = foreground.copy(alpha = alpha),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SignalIconOnlyButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color,
    background: Color,
    borderColor: Color,
    size: androidx.compose.ui.unit.Dp = 32.dp,
    corner: androidx.compose.ui.unit.Dp = 11.dp,
) {
    val alpha = if (enabled) 1f else 0.42f
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .width(size)
            .height(size),
        shape = RoundedCornerShape(corner),
        color = background.copy(alpha = background.alpha * alpha),
        border = if (borderColor == Color.Transparent) {
            null
        } else {
            BorderStroke(1.dp, borderColor.copy(alpha = borderColor.alpha * alpha))
        },
        tonalElevation = 0.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = contentDescription,
                tint = tint.copy(alpha = alpha),
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun SignalImportConfigCard(onClick: () -> Unit) {
    val p = signalPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(p.surface.copy(alpha = 0.72f))
            .signalDashedBorder(color = p.line, width = 1.5.dp, radius = 22.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(p.limeSoft)
                .border(1.dp, p.limeLine, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(appIconRes(R.drawable.ic_add)),
                contentDescription = null,
                tint = p.limeInk,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "导入 mihomo 配置",
                style = signalBodyStyle(13.5.sp, FontWeight.ExtraBold),
                color = p.ink,
            )
            Text(
                "支持 HTTPS 订阅链接与完整 YAML",
                modifier = Modifier.padding(top = 3.dp),
                style = signalBodyStyle(11.sp, FontWeight.Medium),
                color = p.muted,
            )
        }
        Icon(
            painterResource(appIconRes(R.drawable.ic_arrow_right)),
            contentDescription = null,
            tint = p.subtle,
            modifier = Modifier.size(13.dp),
        )
    }
}

private val SIGNAL_PROFILE_DATE_FORMATTER =
    DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US).withZone(ZoneId.systemDefault())

private fun profileUpdateChip(profile: MihomoProfileSummary): String {
    val stamp = profile.updatedAt.takeIf { it > 0L } ?: profile.addedAt
    if (stamp <= 0L) return "尚未更新"
    return "更新于 " + SIGNAL_PROFILE_DATE_FORMATTER.format(Instant.ofEpochMilli(stamp))
}

private fun relativeUpdateTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val seconds = ((System.currentTimeMillis() - timestamp) / 1000L).coerceAtLeast(0L)
    return when {
        seconds < 60 -> "刚刚更新"
        seconds < 3600 -> "${seconds / 60} 分钟前更新"
        seconds < 86400 -> "${seconds / 3600} 小时前更新"
        else -> "${seconds / 86400} 天前更新"
    }
}
