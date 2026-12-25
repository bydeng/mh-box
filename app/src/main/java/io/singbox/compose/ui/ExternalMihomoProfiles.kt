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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.UiSnapshot
import kotlinx.coroutines.launch

/** Configuration library opened from the home-page configuration card. */
@Composable
fun ExternalMihomoProfilesList(
    snapshot: UiSnapshot,
    actions: AppUiActions,
    modifier: Modifier = Modifier,
    openImportRequest: Int = 0,
) {
    var showDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<MihomoProfileSummary?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(openImportRequest) {
        if (openImportRequest > 0) showDialog = true
    }

    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.SIGNAL_DESK) {
        SignalMihomoProfilesList(
            snapshot = snapshot,
            message = message,
            busyId = busyId,
            onImport = { showDialog = true },
            onEnable = { id -> actions.onSelectMihomoProfile(id) },
            onEdit = { profile -> editingProfile = profile },
            onUpdate = { profile ->
                busyId = profile.id
                message = ""
                scope.launch {
                    runCatching { actions.onUpdateMihomoProfile(profile.id) }
                        .onSuccess { message = "已更新 ${it.name}" }
                        .onFailure { message = it.message ?: "更新失败" }
                    busyId = null
                }
            },
            onDelete = { profile -> actions.onDeleteMihomoProfile(profile.id) },
        )
    } else {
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
                contentColor = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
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
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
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
                        if (!selected) {
                            OutlinedButton(
                                onClick = { actions.onSelectMihomoProfile(profile.id) },
                                enabled = busyId == null,
                            ) { Text("启用") }
                        }
                        OutlinedButton(
                            onClick = { editingProfile = profile },
                            enabled = busyId == null,
                        ) { Text("编辑") }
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
    editingProfile?.let { profile ->
        EditMihomoDialog(
            profile = profile,
            onDismiss = { editingProfile = null },
            onLoad = { actions.onLoadMihomoProfile(profile.id) },
            onSave = { yaml -> actions.onSaveMihomoProfileYaml(profile.id, yaml) },
            onSaved = { saved ->
                message = "已保存 ${saved.name}"
                editingProfile = null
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

@Composable
private fun EditMihomoDialog(
    profile: MihomoProfileSummary,
    onDismiss: () -> Unit,
    onLoad: suspend () -> String,
    onSave: suspend (String) -> MihomoProfileSummary,
    onSaved: (MihomoProfileSummary) -> Unit,
) {
    var yaml by remember(profile.id) { mutableStateOf("") }
    var originalYaml by remember(profile.id) { mutableStateOf("") }
    var loading by remember(profile.id) { mutableStateOf(true) }
    var saving by remember(profile.id) { mutableStateOf(false) }
    var error by remember(profile.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val yamlColors = rememberYamlHighlightColors()
    val yamlTransformation = remember(yamlColors) { YamlHighlightVisualTransformation(yamlColors) }

    LaunchedEffect(profile.id) {
        loading = true
        error = ""
        runCatching { onLoad() }
            .onSuccess {
                yaml = it
                originalYaml = it
            }
            .onFailure {
                error = it.message?.takeIf(String::isNotBlank) ?: "读取配置失败"
            }
        loading = false
    }

    val dirty = !loading && yaml != originalYaml
    SecondaryDialog(
        title = "编辑配置",
        onDismissRequest = onDismiss,
        infoText = "直接编辑完整 mihomo YAML。保存前由锁定版本的 mihomo 严格校验，再原子写入本地配置；原远端链接保留，之后点击“更新”会用远端内容覆盖本地编辑。当前配置正在运行时，保存后会自动重启内核。",
        confirmText = if (saving) "保存中" else "保存",
        confirmEnabled = !loading && !saving && yaml.isNotBlank() && dirty,
        backEnabled = !saving,
        onConfirm = {
            if (!saving) {
                saving = true
                error = ""
                scope.launch {
                    runCatching { onSave(yaml) }
                        .onSuccess(onSaved)
                        .onFailure {
                            error = it.message?.takeIf(String::isNotBlank) ?: "保存配置失败"
                        }
                    saving = false
                }
            }
        },
    ) {
        Text(
            profile.name,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            redactUrlForDisplay(profile.url),
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                "正在读取配置…",
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (error.isNotBlank()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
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
            value = yaml,
            onValueChange = {
                yaml = it
                error = ""
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            enabled = !loading && !saving,
            label = { Text("完整 mihomo YAML") },
            visualTransformation = yamlTransformation,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurface,
            ),
            shape = RoundedCornerShape(12.dp),
        )
    }
}
