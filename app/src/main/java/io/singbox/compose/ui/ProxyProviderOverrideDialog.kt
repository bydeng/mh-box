package io.singbox.compose.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.singbox.compose.data.ProxyProviderOverrideCodec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProxyProviderOverrideDialog(
    initialOverrides: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: suspend (Map<String, String>) -> Unit,
) {
    var overrides by remember(initialOverrides) { mutableStateOf(initialOverrides) }
    var name by remember { mutableStateOf("订阅") }
    var url by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val trimmedName = name.trim()
    val trimmedUrl = url.trim()
    val nameValid = ProxyProviderOverrideCodec.validName(trimmedName)
    val urlValid = ProxyProviderOverrideCodec.validUrl(trimmedUrl)
    val canAdd = nameValid && urlValid
    val canSave = !saving && canAdd

    UnifiedDialog(
        title = "订阅覆写",
        onDismissRequest = { if (!saving) onDismiss() },
        confirmText = if (saving) "保存中" else "保存",
        confirmEnabled = canSave,
        contentScrollable = true,
        onConfirm = {
            if (!canSave) return@UnifiedDialog
            val next = if (canAdd) overrides + (trimmedName to trimmedUrl) else overrides
            saving = true
            error = ""
            scope.launch {
                try {
                    onSave(next)
                    onDismiss()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.message?.takeIf(String::isNotBlank) ?: "保存订阅覆写失败"
                } finally {
                    saving = false
                }
            }
        },
    ) {
        Text(
            "手动输入要覆写的 proxy-provider 名称和 HTTPS 链接。固定使用 type: http、interval: 1800、gstatic 健康检查 300 秒与 proxy: DIRECT；只替换同名条目，其他提供者保持不变。保存后若 VPN 正在运行会自动重启。",
            style = MaterialTheme.typography.bodySmall,
            color = AppSemanticColors.muted,
        )
        if (saving) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
            )
        }
        if (error.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(
                    error,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                error = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            enabled = !saving,
            singleLine = true,
            label = { Text("订阅名称") },
            isError = name.isNotEmpty() && !nameValid,
            supportingText = {
                Text("名称不能为空、不能换行，最多 64 个字符")
            },
            shape = RoundedCornerShape(12.dp),
        )
        OutlinedTextField(
            value = url,
            onValueChange = {
                url = it
                error = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            enabled = !saving,
            singleLine = false,
            maxLines = 3,
            label = { Text("HTTPS 订阅链接") },
            isError = url.isNotBlank() && !urlValid,
            supportingText = {
                Text("请输入不含用户名和密码的有效 HTTPS 链接")
            },
            shape = RoundedCornerShape(12.dp),
        )
        Text(
            if (overrides.isEmpty()) "当前没有订阅覆写" else "已有覆写（${overrides.size}）",
            modifier = Modifier.padding(top = 12.dp, bottom = 5.dp),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        overrides.forEach { (providerName, providerUrl) ->
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                tonalElevation = 0.dp,
            ) {
                Row(
                    modifier = Modifier.padding(start = 11.dp, end = 3.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            providerName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            redactUrlForDisplay(providerUrl),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppSemanticColors.muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = {
                            if (saving) return@TextButton
                            val next = overrides - providerName
                            saving = true
                            error = ""
                            scope.launch {
                                try {
                                    onSave(next)
                                    overrides = next
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: Exception) {
                                    error = failure.message
                                        ?.takeIf(String::isNotBlank)
                                        ?: "移除订阅覆写失败"
                                } finally {
                                    saving = false
                                }
                            }
                        },
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("移除")
                    }
                }
            }
        }
    }
}
