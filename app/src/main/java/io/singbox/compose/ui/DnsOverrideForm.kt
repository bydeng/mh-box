package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.singbox.compose.data.DnsOverrideSettings

@Composable
internal fun DnsOverrideForm(
    config: DnsOverrideSettings,
    enabled: Boolean,
    onChange: (DnsOverrideSettings) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "恢复 DNS 默认设置",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            TextButton(
                onClick = { onChange(DnsOverrideSettings()) },
                modifier = Modifier.alpha(if (enabled) 1f else 0.42f),
            ) {
                Text("恢复默认")
            }
        }
        DnsSection("基础设置")
        DnsTextField(
            label = "监听地址",
            value = config.listen,
            enabled = false,
            onChange = { onChange(config.copy(listen = it)) },
            supporting = "Android 由 VpnService/TUN 接管",
        )
        DnsChoiceRow(
            label = "增强模式",
            values = listOf("fake-ip" to "FakeIP", "redir-host" to "Redir Host"),
            selected = config.enhancedMode,
            enabled = enabled,
            onSelect = { onChange(config.copy(enhancedMode = it)) },
        )
        DnsTextField("IPv4 FakeIP 范围", config.fakeIpRange, enabled, { onChange(config.copy(fakeIpRange = it)) })
        DnsTextField("IPv6 FakeIP 范围", config.fakeIpRange6, enabled, { onChange(config.copy(fakeIpRange6 = it)) })
        DnsChoiceRow(
            label = "FakeIP 过滤模式",
            values = listOf("blacklist" to "黑名单", "whitelist" to "白名单"),
            selected = config.fakeIpFilterMode,
            enabled = enabled,
            onSelect = { onChange(config.copy(fakeIpFilterMode = it)) },
        )
        DnsToggleRow("Prefer H3", config.preferH3, enabled) { onChange(config.copy(preferH3 = it)) }
        DnsToggleRow("遵循分流规则（respect-rules）", config.respectRules, enabled) {
            onChange(config.copy(respectRules = it))
        }
        DnsToggleRow("使用 hosts", config.useHosts, enabled) { onChange(config.copy(useHosts = it)) }
        DnsToggleRow("使用系统 hosts", config.useSystemHosts, enabled) {
            onChange(config.copy(useSystemHosts = it))
        }

        DnsSection("解析服务器")
        DnsTextField(
            "默认 DNS",
            config.defaultNameserver,
            enabled,
            { onChange(config.copy(defaultNameserver = it)) },
            supporting = "default-nameserver · 逗号分隔",
        )
        DnsTextField(
            "DNS 服务器",
            config.nameserver,
            enabled,
            { onChange(config.copy(nameserver = it)) },
            supporting = "nameserver · 逗号分隔",
        )
        DnsTextField(
            "备用 DNS",
            config.fallback,
            enabled,
            { onChange(config.copy(fallback = it)) },
            supporting = "fallback · 逗号分隔",
        )
        DnsTextField(
            "代理节点 DNS",
            config.proxyServerNameserver,
            enabled,
            { onChange(config.copy(proxyServerNameserver = it)) },
            supporting = "proxy-server-nameserver · 逗号分隔",
        )
        DnsTextField(
            "直连 DNS",
            config.directNameserver,
            enabled,
            { onChange(config.copy(directNameserver = it)) },
            supporting = "direct-nameserver · 逗号分隔",
        )
        DnsToggleRow("直连 DNS 遵循 nameserver-policy", config.directNameserverFollowPolicy, enabled) {
            onChange(config.copy(directNameserverFollowPolicy = it))
        }

        DnsSection("FakeIP 与域名策略")
        DnsTextField(
            "FakeIP 过滤列表",
            config.fakeIpFilter,
            enabled,
            { onChange(config.copy(fakeIpFilter = it)) },
            supporting = "逗号分隔",
        )
        DnsTextField(
            label = "域名 DNS 策略",
            value = config.nameserverPolicy,
            enabled = enabled,
            onChange = { onChange(config.copy(nameserverPolicy = it)) },
            supporting = "nameserver-policy · 域名=DNS;备用DNS，多条用逗号",
        )

        DnsSection("Fallback Filter")
        DnsToggleRow("GeoIP 过滤", config.fallbackGeoip, enabled) {
            onChange(config.copy(fallbackGeoip = it))
        }
        DnsTextField("GeoIP 国家代码", config.fallbackGeoipCode, enabled && config.fallbackGeoip, {
            onChange(config.copy(fallbackGeoipCode = it))
        })
        DnsTextField(
            "IP CIDR",
            config.fallbackIpCidr,
            enabled,
            { onChange(config.copy(fallbackIpCidr = it)) },
            supporting = "逗号分隔",
        )
        DnsTextField(
            "域名",
            config.fallbackDomain,
            enabled,
            { onChange(config.copy(fallbackDomain = it)) },
            supporting = "逗号分隔",
        )

        DnsSection("Hosts")
        DnsTextField(
            label = "Hosts 映射",
            value = config.hosts,
            enabled = enabled,
            onChange = { onChange(config.copy(hosts = it)) },
            supporting = "hosts · 域名=IP;备用 IP，多条用逗号",
        )
    }
}

@Composable
private fun DnsSection(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 5.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun DnsToggleRow(
    label: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun DnsTextField(
    label: String,
    value: String,
    enabled: Boolean,
    onChange: (String) -> Unit,
    supporting: String? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        supportingText = if (supporting != null) {
            { Text(supporting) }
        } else {
            null
        },
        enabled = enabled,
        singleLine = false,
        maxLines = 3,
        shape = RoundedCornerShape(12.dp),
    )
}

@Composable
private fun DnsChoiceRow(
    label: String,
    values: List<Pair<String, String>>,
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val semantic = AppSemanticColors
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
            },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { (value, title) ->
                val isSelected = value == selected
                val contentColor = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f)
                    isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                androidx.compose.material3.Surface(
                    onClick = { onSelect(value) },
                    enabled = enabled,
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        !enabled && isSelected ->
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                        !enabled ->
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.42f)
                        isSelected -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    contentColor = contentColor,
                    border = BorderStroke(
                        1.dp,
                        when {
                            !enabled -> semantic.line.copy(alpha = 0.35f)
                            isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else -> semantic.line.copy(alpha = 0.7f)
                        },
                    ),
                ) {
                    Text(
                        title,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = contentColor,
                    )
                }
            }
        }
    }
}
