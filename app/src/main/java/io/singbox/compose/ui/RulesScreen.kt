package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.singbox.compose.R
import io.singbox.compose.core.ClashInfoBus
import io.singbox.compose.core.ClashRuleState
import io.singbox.compose.core.ServiceController
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun RulesScreen(
    connection: VpnConnectionState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val info by ClashInfoBus.state.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val connected = connection.status == VpnStatus.CONNECTED
    val normalizedQuery = query.trim().lowercase(Locale.ROOT)
    val filtered = remember(info.rules, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            info.rules
        } else {
            info.rules.filter { rule ->
                rule.index.plus(1).toString().contains(normalizedQuery) ||
                    rule.payload.contains(normalizedQuery, ignoreCase = true) ||
                    rule.type.contains(normalizedQuery, ignoreCase = true) ||
                    rule.proxy.contains(normalizedQuery, ignoreCase = true)
            }
        }
    }

    LaunchedEffect(connection.status) {
        if (connection.status == VpnStatus.CONNECTED) {
            delay(80)
            ServiceController.refreshRules(context)
        }
    }

    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.SIGNAL_DESK) {
        SignalRulesBody(
            query = query,
            onQueryChange = { query = it },
            info = info,
            filtered = filtered,
            connected = connected,
            onBack = onBack,
            onRefresh = { ServiceController.refreshRules(context) },
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 26.dp),
    ) {
        item(key = "rules-header", contentType = "header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal),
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
                            .padding(horizontal = 9.dp),
                    ) {
                        Text(
                            "规则",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            if (info.rulesCount != null) {
                                "当前运行配置 · 共 ${info.rulesCount} 条"
                            } else {
                                "当前运行配置"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AppSemanticColors.muted,
                        )
                    }
                    HeaderIconButton(
                        onClick = { ServiceController.refreshRules(context) },
                        iconRes = R.drawable.ic_restart,
                        contentDescription = "刷新规则",
                        enabled = connected && !info.rulesLoading,
                    )
                }
                Spacer(Modifier.height(11.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("搜索规则、类型或策略") },
                    leadingIcon = {
                        Icon(
                            painterResource(appIconRes(R.drawable.ic_search)),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                )
                if (info.rulesLoading) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                if (info.rulesError.isNotBlank()) {
                    Spacer(Modifier.height(9.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            info.rulesError,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
                if (info.rules.isNotEmpty()) {
                    Text(
                        "显示 ${filtered.size} / ${info.rules.size} 条",
                        modifier = Modifier.padding(top = 9.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppSemanticColors.muted,
                    )
                } else {
                    Spacer(Modifier.height(10.dp))
                }
            }
        }

        if (!connected) {
            item(key = "rules-disconnected") {
                RulesMessageCard(
                    title = "VPN 尚未连接",
                    detail = "连接 VPN 后，这里会按实际匹配顺序显示当前配置的全部规则。",
                )
            }
        } else if (info.rules.isEmpty()) {
            item(key = "rules-empty") {
                if (info.rulesLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "正在读取规则…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppSemanticColors.muted,
                        )
                    }
                } else if (info.rulesError.isBlank()) {
                    RulesMessageCard(
                        title = "暂无规则",
                        detail = "当前配置没有可显示的运行规则。",
                    )
                }
            }
        } else if (filtered.isEmpty()) {
            item(key = "rules-no-match") {
                RulesMessageCard(
                    title = "没有匹配的规则",
                    detail = "换一个关键词，或清空搜索条件查看全部 ${info.rules.size} 条规则。",
                )
            }
        } else {
            items(
                items = filtered,
                key = { it.index },
                contentType = { "clash-rule" },
            ) { rule ->
                RuleRow(rule)
            }
        }
    }
}

@Composable
private fun RulesMessageCard(
    title: String,
    detail: String,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenHorizontal),
        shape = RoundedCornerShape(AppDimens.CardCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AppSemanticColors.cardBorder(LocalIsDarkTheme.current)),
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                detail,
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = AppSemanticColors.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleRow(rule: ClashRuleState) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val proxyTone = ruleProxyTone(rule.proxy)
    var expanded by remember(rule.index, rule.payload) { mutableStateOf(false) }
    var canExpand by remember(rule.index, rule.payload) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = 6.dp),
        shape = RoundedCornerShape(AppDimens.CardCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, AppSemanticColors.cardBorder(dark)),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                (rule.index + 1).toString(),
                modifier = Modifier
                    .widthIn(min = 32.dp)
                    .padding(top = 2.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    lineHeight = 13.sp,
                    fontFamily = FontFamily.Monospace,
                ),
                color = semantic.muted,
                textAlign = TextAlign.Center,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 7.dp),
            ) {
                Text(
                    rule.payload.ifBlank { "默认匹配" },
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.2.sp,
                        lineHeight = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = if (rule.disabled) semantic.muted else MaterialTheme.colorScheme.onSurface,
                    maxLines = if (expanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!expanded) canExpand = result.hasVisualOverflow
                    },
                )
                if (canExpand || expanded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier.heightIn(min = 32.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                if (expanded) "收起" else "展开",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RuleTag(
                        text = rule.type.ifBlank { "Unknown" },
                        foreground = semantic.blue,
                        background = semantic.blueSoft,
                    )
                    RuleTag(
                        text = rule.proxy.ifBlank { "-" },
                        foreground = proxyTone,
                        background = proxyTone.copy(alpha = 0.13f),
                    )
                    if (rule.disabled) {
                        RuleTag(
                            text = "已禁用",
                            foreground = semantic.rose,
                            background = semantic.roseSoft,
                        )
                    }
                    if (rule.size > 0) {
                        RuleTag(
                            text = "${rule.size} 条",
                            foreground = semantic.muted,
                            background = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                    if (rule.hitCount > 0) {
                        RuleTag(
                            text = "命中 ${rule.hitCount}",
                            foreground = semantic.sage,
                            background = semantic.sageSoft,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleTag(
    text: String,
    foreground: Color,
    background: Color,
) {
    Surface(
        modifier = Modifier.widthIn(max = 220.dp),
        shape = CircleShape,
        color = background,
        tonalElevation = 0.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = AppTextSizes.ItemMeta,
                lineHeight = AppTextSizes.ItemMetaLine,
                letterSpacing = 0.sp,
            ),
            color = foreground,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ruleProxyTone(proxy: String): Color {
    val semantic = AppSemanticColors
    if (proxy.equals("REJECT", true) || proxy.equals("REJECT-DROP", true)) {
        return semantic.rose
    }
    if (proxy.equals("DIRECT", true)) {
        return MaterialTheme.colorScheme.onSurface
    }
    val palette = listOf(semantic.blue, semantic.sand, semantic.sage, semantic.rose)
    val index = proxy.fold(0) { sum, char -> sum + char.code }.mod(palette.size)
    return palette[index]
}
