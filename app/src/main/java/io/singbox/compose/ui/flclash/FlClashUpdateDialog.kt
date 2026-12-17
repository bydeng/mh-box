package io.singbox.compose.ui.flclash

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.singbox.compose.core.ConnectionLabels
import io.singbox.compose.update.AppUpdate
import io.singbox.compose.update.AppUpdater
import io.singbox.compose.update.UpdateAccelerator
import io.singbox.compose.update.UpdateAcceleratorStore
import io.singbox.compose.update.UpdateEndpointResult
import io.singbox.compose.update.appendCustomUpdateAccelerator
import io.singbox.compose.update.sortUpdateEndpointResults
import io.singbox.compose.update.updateEndpointCandidates
import io.singbox.compose.update.updateEndpointFetchOrder
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FlClashUpdateDialog(
    currentVersion: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val updater = remember(appContext) { AppUpdater(appContext) }
    val acceleratorStore = remember(appContext) {
        UpdateAcceleratorStore(appContext)
    }
    val initialCustom = remember(acceleratorStore) {
        acceleratorStore.loadCustom()
    }
    val initialCandidates = remember(initialCustom) {
        updateEndpointCandidates(initialCustom)
    }
    val initialSelected = remember(acceleratorStore, initialCandidates) {
        acceleratorStore.loadSelectedId()?.takeIf { id ->
            initialCandidates.any { it.id == id }
        }
    }
    val scope = rememberCoroutineScope()
    var customAccelerators by remember { mutableStateOf(initialCustom) }
    var selectedEndpointId by remember { mutableStateOf(initialSelected) }
    var checkRequest by remember { mutableIntStateOf(0) }
    var probeRequest by remember { mutableStateOf<Int?>(null) }
    var checking by remember { mutableStateOf(true) }
    var probing by remember { mutableStateOf(true) }
    var downloading by remember { mutableStateOf(false) }
    var update by remember { mutableStateOf<AppUpdate?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var activeEndpointName by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var pendingInstall by remember { mutableStateOf<File?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var probeTargetUrl by remember {
        mutableStateOf(AppUpdater.LATEST_RELEASE_URL)
    }
    var endpointResults by remember {
        mutableStateOf(sortUpdateEndpointResults(
            initialCandidates.map { UpdateEndpointResult(it) },
        ))
    }
    var customInput by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val apk = pendingInstall
        pendingInstall = null
        if (apk != null && updater.canInstallPackages()) {
            context.startActivity(updater.installIntent(apk))
        } else {
            error = "请允许 mh-box 安装未知应用后再试"
        }
    }

    fun install(apk: File) {
        error = null
        if (updater.canInstallPackages()) {
            context.startActivity(updater.installIntent(apk))
        } else {
            pendingInstall = apk
            installPermissionLauncher.launch(updater.installPermissionIntent())
        }
    }

    fun refreshAfterAcceleratorChange() {
        error = null
        if (update != null) {
            probing = true
            probeRequest = (probeRequest ?: 0) + 1
        } else {
            checking = true
            probing = true
            checkRequest += 1
        }
    }

    LaunchedEffect(checkRequest) {
        checking = true
        probing = true
        error = null
        update = null
        downloadedApk = null
        progress = null
        activeEndpointName = null
        val candidates = updateEndpointCandidates(customAccelerators)
        endpointResults = sortUpdateEndpointResults(
            candidates.map { UpdateEndpointResult(it) },
        )
        try {
            val outcome = updater.findLatestUpdate(candidates, selectedEndpointId)
            update = outcome.update
            probeTargetUrl = outcome.update?.apkUrl ?: AppUpdater.LATEST_RELEASE_URL
            endpointResults = sortUpdateEndpointResults(outcome.endpoints)
            error = outcome.error
            checking = false
            if (outcome.update != null) {
                val apkEndpoints = updater.probeEndpoints(outcome.update.apkUrl, candidates)
                endpointResults = sortUpdateEndpointResults(apkEndpoints)
                if (apkEndpoints.none { it.available }) {
                    error = "没有可用的下载线路，请重新检测或添加其他加速地址"
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "检查更新失败"
        } finally {
            checking = false
            probing = false
        }
    }

    LaunchedEffect(probeRequest) {
        if (probeRequest == null) return@LaunchedEffect
        probing = true
        error = null
        val candidates = updateEndpointCandidates(customAccelerators)
        endpointResults = sortUpdateEndpointResults(
            candidates.map { UpdateEndpointResult(it) },
        )
        try {
            val probed = updater.probeEndpoints(probeTargetUrl, candidates)
            endpointResults = sortUpdateEndpointResults(probed)
            if (update != null && probed.none { it.available }) {
                error = "没有可用的下载线路，请重新检测或添加其他加速地址"
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "延迟检测失败"
        } finally {
            probing = false
        }
    }

    fun selectEndpoint(acceleratorId: String?) {
        if (selectedEndpointId == acceleratorId) return
        selectedEndpointId = acceleratorId
        acceleratorStore.saveSelectedId(acceleratorId)
        error = null
        if (update == null && !checking) {
            checking = true
            probing = true
            checkRequest += 1
        }
    }

    val availableCount = endpointResults.count { it.available }
    val selectedResult = selectedEndpointId?.let { id ->
        endpointResults.firstOrNull { it.accelerator.id == id }
    }
    val selectedAvailable = selectedEndpointId == null || selectedResult?.available == true
    val selectedName = selectedResult?.accelerator?.name ?: "所选线路"
    val confirmText = when {
        checking -> "检查中"
        downloading -> "下载中"
        downloadedApk != null -> "安装更新"
        update != null && probing -> "检测中"
        update != null && selectedEndpointId != null && !selectedAvailable -> "所选线路不可用"
        update != null && availableCount > 0 -> "下载并安装"
        update != null -> "暂无可用线路"
        else -> "重新检查"
    }
    val confirmEnabled = when {
        checking || downloading -> false
        downloadedApk != null -> true
        update != null -> !probing && availableCount > 0 && selectedAvailable
        else -> !probing
    }
    val caption = when {
        checking -> "正在检测线路延迟，延迟越低越靠前。"
        selectedEndpointId != null && !probing && !selectedAvailable ->
            "已选择 $selectedName，但当前不可用；请改选其他线路或切回自动。"
        selectedEndpointId != null ->
            "已手动选择 $selectedName；版本检查和 APK 下载仅使用该线路。"
        update != null -> "自动选择：按 APK 线路延迟排序，失败时自动换线。"
        else -> "自动选择：按版本接口延迟排序；下载前会重新检测 APK 线路。"
    }

    FlClashDialog(
        title = "应用更新",
        onDismissRequest = onDismiss,
        confirmText = confirmText,
        confirmEnabled = confirmEnabled,
        onConfirm = {
            val available = update
            val downloaded = downloadedApk
            when {
                downloaded != null -> install(downloaded)
                available != null -> scope.launch {
                    val ordered = updateEndpointFetchOrder(
                        results = endpointResults,
                        selectedEndpointId = selectedEndpointId,
                    )
                    if (ordered.isEmpty()) {
                        error = if (selectedEndpointId != null) {
                            "所选线路当前不可用，请改选其他线路或切换自动选择"
                        } else {
                            "没有可用的下载线路，请先重新检测"
                        }
                        return@launch
                    }
                    downloading = true
                    progress = null
                    activeEndpointName = null
                    error = null
                    try {
                        val apk = updater.download(
                            update = available,
                            accelerators = ordered,
                            onEndpoint = { accelerator ->
                                withContext(Dispatchers.Main) {
                                    activeEndpointName = accelerator.name
                                    progress = null
                                }
                            },
                            onProgress = { value ->
                                withContext(Dispatchers.Main) { progress = value }
                            },
                        )
                        downloadedApk = apk
                        progress = 100
                        activeEndpointName = null
                        install(apk)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        error = failure.message ?: "下载更新失败"
                    } finally {
                        downloading = false
                        activeEndpointName = null
                    }
                }
                else -> {
                    checking = true
                    probing = true
                    error = null
                    checkRequest += 1
                }
            }
        },
        infoText = "当前版本 $currentVersion",
    ) {
        when {
            checking -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "正在检查 GitHub 最新版本…",
                    modifier = Modifier.padding(top = 9.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            downloading -> {
                LinearProgressIndicator(
                    progress = { (progress ?: 0) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    if (activeEndpointName != null) {
                        "正在通过 $activeEndpointName 下载 ${progress ?: 0}%"
                    } else {
                        "正在准备下载线路…"
                    },
                    modifier = Modifier.padding(top = 9.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            update != null -> {
                val available = update!!
                Text(
                    "发现新版本 ${available.version}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    buildString {
                        append(available.tag)
                        if (available.apkSize > 0) {
                            append(" · ")
                            append(ConnectionLabels.formatBytes(available.apkSize))
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (available.releaseNotes.isNotBlank()) {
                    Text(
                        available.releaseNotes,
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            error == null -> Text(
                "当前已是最新版本。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        error?.let { message ->
            FlClashCard(
                modifier = Modifier.padding(top = 9.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        FlClashCard(
            modifier = Modifier.padding(top = 12.dp),
            contentPadding = PaddingValues(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "更新线路",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                FlClashPillButton(
                    text = if (probing) "检测中" else "重新检测",
                    onClick = {
                        error = null
                        if (update != null) {
                            probing = true
                            probeRequest = (probeRequest ?: 0) + 1
                        } else {
                            checking = true
                            probing = true
                            checkRequest += 1
                        }
                    },
                    enabled = !checking && !downloading && !probing,
                    filled = true,
                )
            }
            Text(
                caption,
                modifier = Modifier.padding(top = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 290.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "auto-endpoint") {
                    FlClashEndpointRow(
                        title = "自动选择",
                        subtitle = if (probing) {
                            "正在检测线路延迟…"
                        } else {
                            "按延迟优先，失败时自动换线"
                        },
                        selected = selectedEndpointId == null,
                        enabled = !checking && !downloading && !probing,
                        latencyText = null,
                        onClick = { selectEndpoint(null) },
                        onDelete = null,
                    )
                }
                items(
                    items = endpointResults,
                    key = { "endpoint-${it.accelerator.id}" },
                ) { result ->
                    FlClashEndpointRow(
                        title = result.accelerator.name,
                        subtitle = when {
                            probing -> null
                            result.latencyMs == null && !result.error.isNullOrBlank() ->
                                result.error
                            !result.accelerator.builtIn -> "自定义线路"
                            else -> null
                        },
                        selected = selectedEndpointId == result.accelerator.id,
                        enabled = !checking && !downloading && !probing &&
                            result.available,
                        latencyText = when {
                            probing -> "检测中…"
                            result.latencyMs != null -> "${result.latencyMs} ms"
                            else -> "不可用"
                        },
                        onClick = { selectEndpoint(result.accelerator.id) },
                        onDelete = if (result.accelerator.builtIn) {
                            null
                        } else {
                            {
                                val updated = customAccelerators.filterNot {
                                    it.id == result.accelerator.id
                                }
                                customAccelerators = updated
                                acceleratorStore.saveCustom(updated)
                                if (selectedEndpointId == result.accelerator.id) {
                                    selectedEndpointId = null
                                    acceleratorStore.saveSelectedId(null)
                                }
                                refreshAfterAcceleratorChange()
                            }
                        },
                    )
                }
            }
            OutlinedTextField(
                value = customInput,
                onValueChange = {
                    if (it.length <= 512) {
                        customInput = it
                        addError = null
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 9.dp),
                enabled = !checking && !downloading && !probing,
                singleLine = true,
                isError = addError != null,
                placeholder = { Text("添加 https://... 加速地址") },
                shape = RoundedCornerShape(FlClashDimens.CardCorner),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            addError?.let { message ->
                Text(
                    message,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 7.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                FlClashPillButton(
                    text = "添加线路",
                    onClick = {
                        appendCustomUpdateAccelerator(
                            customAccelerators,
                            customInput,
                        ).fold(
                            onSuccess = { updated ->
                                customAccelerators = updated
                                acceleratorStore.saveCustom(updated)
                                customInput = ""
                                addError = null
                                refreshAfterAcceleratorChange()
                            },
                            onFailure = {
                                addError = it.message ?: "加速地址无效"
                            },
                        )
                    },
                    enabled = !checking && !downloading && !probing &&
                        customInput.isNotBlank(),
                    filled = true,
                )
            }
        }
    }
}

@Composable
private fun FlClashEndpointRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    enabled: Boolean,
    latencyText: String?,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    FlClashCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (enabled) {
                            Modifier.clickable(onClick = onClick)
                        } else {
                            Modifier
                        },
                    )
                    .padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        if (selected) "✓" else "○",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            subtitle,
                            modifier = Modifier.padding(top = 1.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                latencyText?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (it.endsWith("ms")) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            if (onDelete != null) {
                Spacer(Modifier.width(6.dp))
                FlClashPillButton(
                    text = "删除",
                    onClick = onDelete,
                    destructive = true,
                )
            }
        }
    }
}
