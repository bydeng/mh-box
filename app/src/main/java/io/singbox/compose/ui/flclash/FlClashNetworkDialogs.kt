package io.singbox.compose.ui.flclash

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.singbox.compose.BuildConfig
import io.singbox.compose.core.WifiSsidReader
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.ProxyAppDefaults
import io.singbox.compose.update.KernelRelease
import io.singbox.compose.update.KernelUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class FlClashInstalledApp(
    val packageName: String,
    val label: String,
    val categoryLabels: List<String>,
)

@Composable
internal fun FlClashAppProxyDialog(
    initialMode: AppProxyMode,
    initialPackages: Set<String>,
    permissionDenied: Boolean,
    onOpenAppSettings: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (AppProxyMode, Set<String>) -> Unit,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initialMode) }
    var selected by remember { mutableStateOf(initialPackages) }
    var search by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<FlClashInstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            val loaded = withContext(Dispatchers.IO) {
                loadFlClashInstalledApps(context)
            }
            val installed = loaded.mapTo(mutableSetOf()) { it.packageName }
            selected = selected.filterTo(mutableSetOf()) { it in installed }
            apps = loaded
        } finally {
            loading = false
        }
    }
    val filtered = remember(apps, search, selected) {
        apps.asSequence()
            .filter {
                search.isBlank() ||
                    it.label.contains(search, ignoreCase = true) ||
                    it.packageName.contains(search, ignoreCase = true)
            }
            .sortedWith(
                compareByDescending<FlClashInstalledApp> { it.packageName in selected }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName },
            )
            .toList()
    }

    FlClashDialog(
        title = "应用代理",
        onDismissRequest = onDismiss,
        confirmText = "应用",
        confirmEnabled = mode != AppProxyMode.INCLUDE || selected.isNotEmpty(),
        onConfirm = { onApply(mode, selected) },
        infoText = when (mode) {
            AppProxyMode.ALL -> "所有应用都经过 VPN。"
            AppProxyMode.INCLUDE ->
                "仅勾选的应用进入 VPN；未勾选的应用直接使用系统网络。应用后立即重建当前 VPN。"
            AppProxyMode.EXCLUDE -> "勾选的应用不经过 VPN，其余应用正常代理。"
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                AppProxyMode.ALL to "全部",
                AppProxyMode.INCLUDE to "白名单",
                AppProxyMode.EXCLUDE to "黑名单",
            ).forEach { (value, label) ->
                val active = mode == value
                Surface(
                    onClick = { mode = value },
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        if (permissionDenied) {
            FlClashCard(
                modifier = Modifier.padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    "未获得应用列表权限，暂时无法读取已安装应用。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(7.dp))
                FlClashPillButton(
                    text = "打开应用权限",
                    onClick = onOpenAppSettings,
                )
            }
        }
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            placeholder = { Text("搜索应用") },
            singleLine = true,
            shape = RoundedCornerShape(FlClashDimens.CardCorner),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "已选 ${selected.size} 个",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.weight(1f))
            if (!loading) {
                Text(
                    "显示 ${filtered.size}/${apps.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
            apps.isEmpty() -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "没有读取到应用列表。请允许 SBC-BOX 读取应用列表后重试。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlClashPillButton(
                    text = "打开系统设置",
                    onClick = onOpenAppSettings,
                )
            }
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 4.dp),
            ) {
                if (filtered.isEmpty()) {
                    item(key = "apps-empty") {
                        Text(
                            "没有匹配的应用。",
                            modifier = Modifier.padding(vertical = 16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(filtered, key = { it.packageName }) { app ->
                    val checked = app.packageName in selected
                    fun setChecked(shouldCheck: Boolean) {
                        selected = if (shouldCheck) {
                            selected + app.packageName
                        } else {
                            selected - app.packageName
                        }
                    }
                    FlClashCard(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { setChecked(!checked) }
                                    .padding(vertical = 3.dp),
                            ) {
                                Text(
                                    app.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    app.packageName,
                                    modifier = Modifier.padding(top = 1.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (app.categoryLabels.isNotEmpty()) {
                                    Text(
                                        app.categoryLabels.joinToString(" · "),
                                        modifier = Modifier.padding(top = 3.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Checkbox(
                                checked = checked,
                                onCheckedChange = ::setChecked,
                                modifier = Modifier.size(42.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlClashWifiFilterDialog(
    initialNetworks: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var networks by remember { mutableStateOf(initialNetworks) }
    var input by remember { mutableStateOf("") }
    var currentSsid by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(true) }
    var permissionDenied by remember { mutableStateOf(false) }
    var locationDisabled by remember { mutableStateOf(false) }
    var pendingNetworks by remember { mutableStateOf<Set<String>?>(null) }
    val permissions = flClashWifiPermissions()
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants.values.all { it } || hasFlClashWifiPermissions(context)
        val pending = pendingNetworks
        pendingNetworks = null
        if (pending != null) {
            if (granted) onApply(pending) else permissionDenied = true
        } else if (granted) {
            permissionDenied = false
            scanning = true
            scope.launch {
                locationDisabled = !isFlClashLocationEnabled(context)
                currentSsid = withContext(Dispatchers.IO) {
                    WifiSsidReader.currentSsid(context)
                }
                scanning = false
            }
        } else {
            scanning = false
            permissionDenied = true
        }
    }

    fun scanOnce() {
        if (!hasFlClashWifiPermissions(context)) {
            runCatching { permissionLauncher.launch(permissions) }
                .onFailure {
                    scanning = false
                    permissionDenied = true
                }
            return
        }
        scanning = true
        scope.launch {
            locationDisabled = !isFlClashLocationEnabled(context)
            currentSsid = withContext(Dispatchers.IO) {
                WifiSsidReader.currentSsid(context)
            }
            scanning = false
        }
    }

    fun save() {
        val newSsid = input.trim()
        val merged = if (newSsid.isBlank()) networks else networks + newSsid
        permissionDenied = false
        if (merged.isEmpty() || hasFlClashWifiPermissions(context)) {
            onApply(merged)
        } else {
            pendingNetworks = merged
            runCatching { permissionLauncher.launch(permissions) }.onFailure {
                permissionDenied = true
            }
        }
    }

    LaunchedEffect(Unit) { scanOnce() }

    FlClashDialog(
        title = "Wi-Fi 自动断开",
        onDismissRequest = onDismiss,
        confirmText = "保存",
        onConfirm = ::save,
        infoText = "VPN 已连接时，检测到列表中的 Wi-Fi 会自动停止连接。页面打开时只读取一次当前 Wi-Fi。",
    ) {
        if (permissionDenied) {
            FlClashCard(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    "未获得 Wi-Fi 读取权限。请允许“附近的设备”；Android 12 及以下需允许位置信息。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        FlClashCard(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "当前 Wi-Fi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        when {
                            scanning -> "正在读取…"
                            currentSsid != null -> currentSsid.orEmpty()
                            else -> "系统未返回当前 Wi-Fi"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                currentSsid?.let { ssid ->
                    if (!scanning) {
                        FlClashPillButton(
                            text = if (ssid in networks) "已加入" else "加入",
                            onClick = { networks = networks + ssid },
                            enabled = ssid !in networks,
                            filled = ssid !in networks,
                        )
                    }
                }
            }
        }
        if (!scanning && currentSsid == null) {
            Text(
                if (locationDisabled) {
                    "定位服务已关闭。部分 ColorOS/OPPO 设备需要开启定位才能返回 Wi-Fi 名称。"
                } else {
                    "系统未返回 Wi-Fi 名称，请确认已允许附近设备和精确定位权限。"
                },
                modifier = Modifier.padding(top = 7.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (locationDisabled) {
                Spacer(Modifier.height(7.dp))
                FlClashPillButton(
                    text = "打开定位设置",
                    onClick = { openFlClashLocationSettings(context) },
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("输入 Wi-Fi 名称（SSID）") },
                singleLine = true,
                shape = RoundedCornerShape(FlClashDimens.CardCorner),
            )
            Spacer(Modifier.width(7.dp))
            FlClashPillButton(
                text = "添加",
                onClick = {
                    val value = input.trim()
                    if (value.isNotBlank()) {
                        networks = networks + value
                        input = ""
                    }
                },
                enabled = input.isNotBlank(),
                filled = true,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (networks.isEmpty()) {
            Text(
                "尚未添加 Wi-Fi。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(networks.toList(), key = { it }) { ssid ->
                    FlClashCard(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    ssid,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "命中后自动断开 VPN",
                                    modifier = Modifier.padding(top = 1.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FlClashPillButton(
                                text = "删除",
                                onClick = { networks = networks - ssid },
                                destructive = true,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FlClashKernelDialog(
    currentVersion: String,
    onOpenAppUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val updater = remember { KernelUpdater() }
    var checkRequest by remember { mutableStateOf(0) }
    var checking by remember { mutableStateOf(true) }
    var release by remember { mutableStateOf<KernelRelease?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(checkRequest) {
        checking = true
        error = null
        release = null
        runCatching { updater.check(currentVersion) }
            .onSuccess { release = it }
            .onFailure { error = it.message ?: "检查官方内核失败" }
        checking = false
    }

    FlClashDialog(
        title = "mihomo 内核",
        onDismissRequest = onDismiss,
        confirmText = when {
            checking -> "检测中"
            release?.updateAvailable == true -> "检查应用更新"
            else -> "重新检测"
        },
        confirmEnabled = !checking,
        onConfirm = {
            if (release?.updateAvailable == true) {
                onOpenAppUpdate()
            } else {
                checkRequest += 1
            }
        },
    ) {
        FlClashCard {
            Text(
                "当前内核 $currentVersion",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "arm64-v8a · ${BuildConfig.CORE_COMMIT.take(12)}",
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            checking -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    "正在检查 Sagernet 官方最新稳定版…",
                    modifier = Modifier.padding(top = 9.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            release != null -> {
                val latest = release!!
                Text(
                    if (latest.updateAvailable) {
                        "发现官方新内核 ${latest.version}"
                    } else {
                        "官方最新稳定版 ${latest.version}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (latest.updateAvailable) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
                if (latest.publishedAt.isNotBlank()) {
                    Text(
                        "发布时间 ${latest.publishedAt.take(10)}",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    if (latest.updateAvailable) {
                        "GitHub 会自动从官方源码编译新内核并生成新版 APK。"
                    } else {
                        "当前 APP 已包含官方最新稳定内核。"
                    },
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (latest.releaseNotes.isNotBlank()) {
                    Text(
                        latest.releaseNotes,
                        modifier = Modifier.padding(top = 9.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        error?.let { message ->
            FlClashCard(
                modifier = Modifier.padding(top = 10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun loadFlClashInstalledApps(context: Context): List<FlClashInstalledApp> {
    val packageManager = context.packageManager
    val browserPackages = ProxyAppDefaults.browserCategoryPackages(packageManager)
    return packageManager
        .getInstalledApplications(PackageManager.GET_META_DATA)
        .asSequence()
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map {
            FlClashInstalledApp(
                packageName = it.packageName,
                label = it.loadLabel(packageManager).toString(),
                categoryLabels = ProxyAppDefaults.recommendationLabels(
                    packageName = it.packageName,
                    browserCategory = it.packageName in browserPackages,
                ),
            )
        }
        .sortedBy { it.label.lowercase() }
        .toList()
}

private fun flClashWifiPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasFlClashWifiPermissions(context: Context): Boolean =
    flClashWifiPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

private fun isFlClashLocationEnabled(context: Context): Boolean {
    val manager = context.getSystemService(LocationManager::class.java) ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}

private fun openFlClashLocationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "无法打开系统定位设置", Toast.LENGTH_SHORT).show()
    }
}
