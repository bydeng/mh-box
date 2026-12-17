package io.singbox.compose.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.UiSnapshot
import kotlinx.coroutines.launch

/**
 * Remote-profile UX follows the useful part of Clash Verge: a full YAML URL
 * is imported, refreshed, activated or removed as one versioned document.
 */
@Composable
fun ExternalMihomoProfilesCard(
    snapshot: UiSnapshot,
    actions: AppUiActions,
    modifier: Modifier = Modifier,
    openImportRequest: Int = 0,
) {
    var showDialog by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(openImportRequest) {
        if (openImportRequest > 0) showDialog = true
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "mihomo 完整配置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "代理、策略组、分流和 DNS 全部来自远端配置",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { showDialog = true }) { Text("导入链接") }
            }
            if (snapshot.mihomoProfiles.isEmpty()) {
                Text(
                    "尚未导入。请添加 Clash / mihomo YAML 的 HTTPS 订阅链接。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            snapshot.mihomoProfiles.forEach { profile ->
                val selected = profile.id == snapshot.selectedMihomoProfile?.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { actions.onSelectMihomoProfile(profile.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            if (selected) "${profile.name} · 当前" else profile.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            redactUrlForDisplay(profile.url),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    busyId = profile.id
                                    message = ""
                                    scope.launch {
                                        runCatching { actions.onUpdateMihomoProfile(profile.id) }
                                            .onSuccess { message = "已更新 ${it.name}" }
                                            .onFailure { message = it.message ?: "更新失败" }
                                        busyId = null
                                    }
                                },
                                enabled = busyId == null,
                            ) { Text(if (busyId == profile.id) "更新中" else "更新") }
                            TextButton(
                                onClick = { actions.onDeleteMihomoProfile(profile.id) },
                                enabled = busyId == null,
                            ) { Text("删除") }
                        }
                        if (busyId == profile.id) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (message.isNotBlank()) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (showDialog) {
        ImportMihomoDialog(
            onDismiss = { showDialog = false },
            onImport = { draft ->
                val imported = actions.onImportMihomoProfile(draft)
                message = "已导入 ${imported.name}"
                showDialog = false
                imported
            },
        )
    }
}

/** Minimal configuration library used by the classic configuration tab. */
@Composable
fun ExternalMihomoProfilesList(
    snapshot: UiSnapshot,
    actions: AppUiActions,
    modifier: Modifier = Modifier,
    openImportRequest: Int = 0,
) {
    var showDialog by remember { mutableStateOf(false) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(openImportRequest) {
        if (openImportRequest > 0) showDialog = true
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (snapshot.mihomoProfiles.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
            ) {
                Text(
                    "暂无配置",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        snapshot.mihomoProfiles.forEach { profile ->
            val selected = profile.id == snapshot.selectedMihomoProfile?.id
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { actions.onSelectMihomoProfile(profile.id) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                    ) {
                        Text(
                            profile.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (selected) {
                            Text(
                                "当前",
                                modifier = Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Text(
                        redactUrlForDisplay(profile.url),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                busyId = profile.id
                                message = ""
                                scope.launch {
                                    runCatching { actions.onUpdateMihomoProfile(profile.id) }
                                        .onSuccess { message = "已更新 ${it.name}" }
                                        .onFailure { message = it.message ?: "更新失败" }
                                    busyId = null
                                }
                            },
                            enabled = busyId == null,
                        ) { Text(if (busyId == profile.id) "更新中" else "更新") }
                        TextButton(
                            onClick = { actions.onDeleteMihomoProfile(profile.id) },
                            enabled = busyId == null,
                        ) { Text("删除") }
                    }
                    if (busyId == profile.id) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        if (message.isNotBlank()) {
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showDialog) {
        ImportMihomoDialog(
            onDismiss = { showDialog = false },
            onImport = { draft ->
                val imported = actions.onImportMihomoProfile(draft)
                message = "已导入 ${imported.name}"
                showDialog = false
                imported
            },
        )
    }
}

internal fun redactUrlForDisplay(raw: String): String {
    val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull()
    val host = uri?.host?.takeIf(String::isNotBlank) ?: return "已隐藏配置地址"
    val port = uri.port.takeIf { it > 0 }?.let { ":$it" }.orEmpty()
    return "https://$host$port/••••"
}

@Composable
private fun ImportMihomoDialog(
    onDismiss: () -> Unit,
    onImport: suspend (MihomoProfileDraft) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!working) onDismiss() },
        title = { Text("导入 mihomo 配置") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("名称（可选）") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("HTTPS 配置链接") },
                    singleLine = true,
                )
                if (error.isNotBlank()) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    working = true
                    error = ""
                    scope.launch {
                        runCatching { onImport(MihomoProfileDraft(name, url)) }
                            .onFailure { error = it.message ?: "导入失败" }
                        working = false
                    }
                },
                enabled = !working && url.startsWith("https://"),
            ) { Text(if (working) "校验中" else "导入") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !working) { Text("取消") }
        },
    )
}
