package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.core.ClashInfoState
import io.singbox.compose.core.ClashRuleState

@Composable
internal fun SignalRulesBody(
    query: String,
    onQueryChange: (String) -> Unit,
    info: ClashInfoState,
    filtered: List<ClashRuleState>,
    connected: Boolean,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
) {
    val p = signalPalette()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "signal-rules-header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SignalSubHeader(
                    title = "规则",
                    subtitle = if (info.rulesCount != null) {
                        "当前运行配置，共 ${formatNumber(info.rulesCount)} 条"
                    } else {
                        "当前运行配置"
                    },
                    onBack = onBack,
                    actions = {
                        SignalIconButton(
                            iconRes = R.drawable.ic_restart,
                            contentDescription = "刷新规则",
                            onClick = onRefresh,
                            enabled = connected && !info.rulesLoading,
                            size = 36.dp,
                            iconSize = 16.dp,
                        )
                    },
                )
                Spacer(Modifier.height(10.dp))
                SignalRuleSearchBar(
                    query = query,
                    onQueryChange = onQueryChange,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        if (info.rules.isNotEmpty()) {
                            "显示 ${filtered.size} / ${info.rules.size} 条"
                        } else {
                            "当前没有可显示的规则"
                        },
                        style = signalBodyStyle(11.5.sp, FontWeight.SemiBold),
                        color = p.muted,
                    )
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = p.surface,
                        border = BorderStroke(1.dp, p.lineSoft),
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 26.dp)
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                "匹配顺序",
                                style = signalBodyStyle(10.5.sp, FontWeight.SemiBold),
                                color = p.muted,
                                maxLines = 1,
                            )
                            Icon(
                                painterResource(appIconRes(R.drawable.ic_arrow_down)),
                                contentDescription = null,
                                tint = p.muted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
                if (info.rulesLoading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = p.ok,
                        trackColor = p.surface2,
                    )
                }
                if (info.rulesError.isNotBlank()) {
                    Spacer(Modifier.height(9.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = p.roseSoft,
                        border = BorderStroke(1.dp, p.rose.copy(alpha = 0.35f)),
                        tonalElevation = 0.dp,
                    ) {
                        Text(
                            info.rulesError,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            style = signalBodyStyle(11.5.sp, FontWeight.Medium),
                            color = p.roseInk,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }

        if (!connected) {
            item(key = "signal-rules-disconnected") {
                SignalRulesMessage(
                    title = "VPN 尚未连接",
                    detail = "连接 VPN 后，这里会按实际匹配顺序显示当前配置的全部规则。",
                )
            }
        } else if (info.rules.isEmpty()) {
            item(key = "signal-rules-empty") {
                if (info.rulesLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "正在读取规则…",
                            style = signalBodyStyle(12.5.sp, FontWeight.Medium),
                            color = p.muted,
                        )
                    }
                } else if (info.rulesError.isBlank()) {
                    SignalRulesMessage(
                        title = "暂无规则",
                        detail = "当前配置没有可显示的运行规则。",
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "signal-rules-no-match") {
                SignalRulesMessage(
                    title = "没有匹配的规则",
                    detail = "换一个关键词，或清空搜索条件查看全部 ${info.rules.size} 条规则。",
                )
            }
        } else {
            itemsIndexed(
                items = filtered,
                key = { _, rule -> "signal-rule-${rule.index}" },
                contentType = { _, _ -> "signal-clash-rule" },
            ) { index, rule ->
                SignalRuleSheetRow(
                    rule = rule,
                    first = index == 0,
                    last = index == filtered.lastIndex,
                )
            }
        }
    }
}

@Composable
private fun SignalRuleSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val p = signalPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(p.surface)
            .border(1.dp, p.lineSoft, RoundedCornerShape(16.dp))
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painterResource(appIconRes(R.drawable.ic_search)),
            contentDescription = null,
            tint = p.subtle,
            modifier = Modifier.size(17.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    "搜索规则、类型或策略",
                    style = signalBodyStyle(12.5.sp, FontWeight.Medium),
                    color = p.subtle,
                    maxLines = 1,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = signalBodyStyle(12.5.sp, FontWeight.Medium).copy(color = p.ink),
                cursorBrush = SolidColor(p.ink),
            )
        }
        if (query.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .clickable { onQueryChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(appIconRes(R.drawable.ic_close)),
                    contentDescription = "清空搜索",
                    tint = p.subtle,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalRuleSheetRow(
    rule: ClashRuleState,
    first: Boolean,
    last: Boolean,
) {
    val p = signalPalette()
    var expanded by remember(rule.index, rule.payload) { mutableStateOf(false) }
    val shape = sheetItemShape(24.dp, first, last)
    val proxyColors = signalRuleProxyColors(rule.proxy, p)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = shape,
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        if (rule.hitCount > 0 && !rule.disabled) {
                            drawRoundRect(
                                color = p.limeLine,
                                topLeft = Offset(0f, 11.dp.toPx()),
                                size = Size(
                                    3.dp.toPx(),
                                    (size.height - 22.dp.toPx()).coerceAtLeast(0f),
                                ),
                                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                            )
                        }
                    }
                    .padding(start = 10.dp, end = 12.dp, top = 9.dp, bottom = 9.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    (rule.index + 1).toString(),
                    modifier = Modifier
                        .width(24.dp)
                        .padding(top = 3.dp),
                    style = signalMonoStyle(10.sp, FontWeight.Medium),
                    color = p.subtle,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                ) {
                    Text(
                        rule.payload.ifBlank { "默认匹配" },
                        modifier = Modifier.clickable { expanded = !expanded },
                        style = signalMonoStyle(12.sp, FontWeight.SemiBold).copy(lineHeight = 16.sp),
                        color = if (rule.disabled) p.muted else p.ink,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        modifier = Modifier.padding(top = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SignalPill(
                            text = rule.type.ifBlank { "Unknown" },
                            foreground = p.muted,
                            background = p.surface2,
                            fontSize = 9.5.sp,
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.SemiBold,
                        )
                        SignalPill(
                            text = rule.proxy.ifBlank { "-" },
                            foreground = proxyColors.first,
                            background = proxyColors.second,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        if (rule.disabled) {
                            SignalPill(
                                text = "已禁用",
                                foreground = p.roseInk,
                                background = p.roseSoft,
                                fontSize = 10.sp,
                            )
                        }
                        if (rule.hitCount > 0) {
                            SignalPill(
                                text = "命中 ${formatNumber(rule.hitCount)}",
                                foreground = p.limeInk,
                                background = p.limeSoft,
                                fontSize = 10.sp,
                            )
                        }
                        if (rule.size > 0) {
                            SignalPill(
                                text = "${rule.size} 条",
                                foreground = p.muted,
                                background = p.surface2,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
            if (!last) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(p.lineSoft),
                )
            }
        }
    }
}

private fun signalRuleProxyColors(proxy: String, p: SignalPalette): Pair<Color, Color> {
    val name = proxy.trim()
    if (name.equals("REJECT", true) || name.equals("REJECT-DROP", true)) {
        return p.roseInk to p.roseSoft
    }
    if (name.equals("DIRECT", true)) {
        return p.muted to p.surface2
    }
    if (name.contains("AI", ignoreCase = true)) {
        return p.skyInk to p.skySoft
    }
    if (name.contains("流媒体") ||
        name.contains("YouTube", ignoreCase = true) ||
        name.contains("Netflix", ignoreCase = true) ||
        name.contains("Disney", ignoreCase = true)
    ) {
        return p.orangeInk to p.orangeSoft
    }
    if (name.contains("Telegram", ignoreCase = true)) {
        return p.skyInk to p.skySoft
    }
    if (name.contains("节点选择") ||
        name.contains("国外") ||
        name.contains("代理") ||
        name.contains("Proxy", ignoreCase = true)
    ) {
        return p.ok to p.okSoft
    }
    val palette = listOf(
        p.skyInk to p.skySoft,
        p.orangeInk to p.orangeSoft,
        p.ok to p.okSoft,
        p.sandInk to p.sandSoft,
        p.roseInk to p.roseSoft,
    )
    val index = name.fold(0) { sum, char -> sum + char.code }.mod(palette.size)
    return palette[index]
}

@Composable
private fun SignalRulesMessage(
    title: String,
    detail: String,
) {
    val p = signalPalette()
    SignalCard(
        modifier = Modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = signalBodyStyle(13.sp, FontWeight.Bold),
                color = p.ink,
                textAlign = TextAlign.Center,
            )
            Text(
                detail,
                modifier = Modifier.padding(top = 4.dp),
                style = signalBodyStyle(11.5.sp, FontWeight.Medium),
                color = p.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
