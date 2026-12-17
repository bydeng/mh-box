package io.singbox.compose.ui.flclash

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import io.singbox.compose.BuildConfig
import io.singbox.compose.data.AppNetworking
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.ConfigBuilder
import io.singbox.compose.data.DnsDefaults
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation
import io.singbox.compose.data.UiSnapshot

private enum class FlClashSettingsDialog {
    APPS,
    WIFI,
    DNS,
    PORT,
    RUNTIME,
    TUN,
    CLEAR_CACHE,
    ABOUT,
    UPDATE,
    KERNEL,
}

@Composable
internal fun FlClashSettingsScreen(
    snapshot: UiSnapshot,
    callbacks: FlClashCallbacks,
) {
    val context = LocalContext.current
    var dialog by remember { mutableStateOf<FlClashSettingsDialog?>(null) }
    var showLanWarning by remember { mutableStateOf(false) }
    var appListPermissionDenied by remember { mutableStateOf(false) }
    val appVersion = BuildConfig.VERSION_NAME
    val kernelVersion = remember { flClashCoreVersion() }
    val appListPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted || hasInstalledAppsPermission(context)) {
            appListPermissionDenied = false
            callbacks.onConfirmAppListAccess()
            dialog = FlClashSettingsDialog.APPS
        } else {
            appListPermissionDenied = true
            dialog = FlClashSettingsDialog.APPS
        }
    }

    fun openAppProxy() {
        if (snapshot.settings.appListAccessConfirmed &&
            (!requiresVendorInstalledAppsPermission() ||
                hasInstalledAppsPermission(context))
        ) {
            appListPermissionDenied = false
            dialog = FlClashSettingsDialog.APPS
        } else if (!requiresVendorInstalledAppsPermission() ||
            hasInstalledAppsPermission(context)
        ) {
            appListPermissionDenied = false
            callbacks.onConfirmAppListAccess()
            dialog = FlClashSettingsDialog.APPS
        } else {
            runCatching {
                appListPermissionLauncher.launch(INSTALLED_APPS_PERMISSION)
            }.onFailure {
                appListPermissionDenied = true
                dialog = FlClashSettingsDialog.APPS
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(FlClashDimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(FlClashDimens.GridSpacing),
    ) {
        item(key = "settings-header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "设置",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        "mh-box v$appVersion · mihomo $kernelVersion",
                        modifier = Modifier.padding(top = 3.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlClashPillButton(
                    text = "关于",
                    onClick = { dialog = FlClashSettingsDialog.ABOUT },
                )
                Spacer(Modifier.padding(horizontal = 4.dp))
                FlClashPillButton(
                    text = "检查更新",
                    onClick = { dialog = FlClashSettingsDialog.UPDATE },
                    filled = true,
                )
            }
        }

        item(key = "settings-connection") {
            FlClashSectionCard(
                title = "连接",
                subtitle = "运行模式、端口与系统接管",
            ) {
                FlClashSettingRow(
                    title = "运行模式",
                    subtitle = if (snapshot.settings.runtimeMode == RuntimeMode.VPN) {
                        "VPN"
                    } else {
                        "仅代理"
                    },
                    onClick = { dialog = FlClashSettingsDialog.RUNTIME },
                )
                FlClashSettingRow(
                    title = "代理端口",
                    subtitle = snapshot.settings.proxyPort.toString(),
                    onClick = { dialog = FlClashSettingsDialog.PORT },
                )
                FlClashSettingRow(
                    title = "TUN 模式",
                    subtitle = when (snapshot.settings.tunImplementation) {
                        TunImplementation.GVISOR -> "gVisor"
                        TunImplementation.SYSTEM -> "System"
                        TunImplementation.MIXED -> "Mixed"
                        TunImplementation.MIPS -> "MIPS"
                    },
                    onClick = { dialog = FlClashSettingsDialog.TUN },
                )
                FlClashSettingRow(
                    title = "IPv6",
                    subtitle = if (snapshot.settings.ipv6Enabled) "已开启" else "已关闭",
                    showChevron = false,
                    trailing = {
                        Switch(
                            checked = snapshot.settings.ipv6Enabled,
                            onCheckedChange = callbacks.onIpv6,
                        )
                    },
                )
                FlClashSettingRow(
                    title = "允许局域网访问",
                    subtitle = if (snapshot.settings.allowLan) {
                        "已监听 0.0.0.0:${snapshot.settings.proxyPort}"
                    } else {
                        "仅本机可用"
                    },
                    showChevron = false,
                    trailing = {
                        Switch(
                            checked = snapshot.settings.allowLan,
                            onCheckedChange = { enabled ->
                                if (enabled) showLanWarning = true else callbacks.onAllowLan(false)
                            },
                        )
                    },
                )
            }
        }

        item(key = "settings-network") {
            FlClashSectionCard(
                title = "网络与隐私",
                subtitle = "应用代理、Wi-Fi 与 DNS",
            ) {
                FlClashSettingRow(
                    title = "应用代理",
                    subtitle = flClashAppProxySummary(snapshot),
                    onClick = ::openAppProxy,
                )
                FlClashSettingRow(
                    title = "Wi-Fi 自动断开",
                    subtitle = if (snapshot.settings.blockedWifiSsids.isEmpty()) {
                        "未设置"
                    } else {
                        "已设置 ${snapshot.settings.blockedWifiSsids.size} 个"
                    },
                    onClick = { dialog = FlClashSettingsDialog.WIFI },
                )
                FlClashSettingRow(
                    title = "DNS",
                    subtitle = flClashDnsSummary(snapshot),
                    onClick = { dialog = FlClashSettingsDialog.DNS },
                )
                FlClashSettingRow(
                    title = "清理缓存",
                    subtitle = "DNS · FakeIP · 内核临时文件",
                    onClick = { dialog = FlClashSettingsDialog.CLEAR_CACHE },
                )
                FlClashSettingRow(
                    title = "mihomo 内核",
                    subtitle = "$kernelVersion · ${BuildConfig.CORE_COMMIT.take(12)}",
                    onClick = { dialog = FlClashSettingsDialog.KERNEL },
                )
            }
        }

        item(key = "settings-appearance") {
            FlClashSectionCard(
                title = "外观",
                subtitle = "两套界面共享同一状态与连接",
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        ThemeMode.SYSTEM to "跟随系统",
                        ThemeMode.LIGHT to "浅色",
                        ThemeMode.DARK to "深色",
                    ).forEach { (mode, label) ->
                        val active = snapshot.settings.themeMode == mode
                        Surface(
                            onClick = { callbacks.onTheme(mode) },
                            modifier = Modifier.weight(1f),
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
                                modifier = Modifier.padding(vertical = 9.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                },
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                Text(
                    "界面风格",
                    modifier = Modifier.padding(top = 12.dp, bottom = 7.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    UiStyleMode.entries.forEach { mode ->
                        val active = mode == UiStyleMode.FLCLASH
                        Surface(
                            onClick = {
                                if (mode != UiStyleMode.FLCLASH) {
                                    callbacks.onStyleMode(mode)
                                }
                            },
                            modifier = Modifier.weight(1f),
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
                                mode.label,
                                modifier = Modifier.padding(vertical = 9.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (active) {
                                    FontWeight.Bold
                                } else {
                                    FontWeight.Medium
                                },
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        item(key = "settings-restart") {
            FlClashPillButton(
                text = "重启当前连接",
                onClick = callbacks.onRestartConnection,
                modifier = Modifier.fillMaxWidth(),
                filled = true,
            )
        }
    }

    if (showLanWarning) {
        FlClashDialog(
            title = "允许局域网访问？",
            onDismissRequest = { showLanWarning = false },
            confirmText = "仍然开启",
            onConfirm = {
                callbacks.onAllowLan(true)
                showLanWarning = false
            },
        ) {
            Text(
                "开启后，Mixed 代理会无认证监听 0.0.0.0:${snapshot.settings.proxyPort}。" +
                    "同一局域网内的设备都可以使用代理与节点流量，并访问手机可连接的内网资源。" +
                    "请仅在可信网络中临时开启。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when (dialog) {
        FlClashSettingsDialog.APPS -> FlClashAppProxyDialog(
            initialMode = snapshot.settings.appProxyMode,
            initialPackages = snapshot.settings.appPackages,
            permissionDenied = appListPermissionDenied,
            onOpenAppSettings = { openFlClashApplicationSettings(context) },
            onDismiss = { dialog = null },
            onApply = { mode, packages ->
                callbacks.onAppProxy(mode, packages)
                dialog = null
            },
        )
        FlClashSettingsDialog.WIFI -> FlClashWifiFilterDialog(
            initialNetworks = snapshot.settings.blockedWifiSsids,
            onDismiss = { dialog = null },
            onApply = {
                callbacks.onBlockedWifi(it)
                dialog = null
            },
        )
        FlClashSettingsDialog.DNS -> FlClashDnsDialog(
            initialDirectDns = snapshot.settings.directDns,
            initialRemoteDns = snapshot.settings.remoteDns,
            initialOverride = snapshot.settings.dnsOverrideEnabled,
            onDismiss = { dialog = null },
            onApply = { direct, remote, override ->
                callbacks.onDnsSettings(direct, remote)
                callbacks.onDnsOverrideEnabled(override)
                dialog = null
            },
        )
        FlClashSettingsDialog.PORT -> FlClashProxyPortDialog(
            initialPort = snapshot.settings.proxyPort,
            onDismiss = { dialog = null },
            onApply = {
                callbacks.onProxyPort(it)
                dialog = null
            },
        )
        FlClashSettingsDialog.RUNTIME -> FlClashChoiceDialog(
            title = "运行模式",
            selected = snapshot.settings.runtimeMode,
            options = listOf(
                FlClashChoice(
                    RuntimeMode.VPN,
                    "VPN",
                    "通过系统 VPN 接管流量，可使用应用代理、分流规则和 TUN。",
                ),
                FlClashChoice(
                    RuntimeMode.PROXY,
                    "仅代理",
                    "不使用系统 VPN；启动本地 Mixed 代理 127.0.0.1:${snapshot.settings.proxyPort}。",
                ),
            ),
            onDismiss = { dialog = null },
            onApply = {
                callbacks.onRuntimeMode(it)
                dialog = null
            },
        )
        FlClashSettingsDialog.TUN -> FlClashChoiceDialog(
            title = "TUN 实现",
            selected = snapshot.settings.tunImplementation,
            options = listOf(
                FlClashChoice(
                    TunImplementation.GVISOR,
                    "gVisor",
                    "用户态网络栈，兼容性和默认体验最好。",
                ),
                FlClashChoice(
                    TunImplementation.SYSTEM,
                    "System",
                    "使用系统网络栈，资源占用更低。",
                ),
                FlClashChoice(
                    TunImplementation.MIXED,
                    "Mixed",
                    "混合系统与用户态处理，在性能和兼容性之间折中。",
                ),
                FlClashChoice(
                    TunImplementation.MIPS,
                    "MIPS",
                    "基于 mipstack 的轻量用户态网络栈，资源占用更低。",
                ),
            ),
            onDismiss = { dialog = null },
            onApply = {
                callbacks.onTunMode(it)
                dialog = null
            },
        )
        FlClashSettingsDialog.CLEAR_CACHE -> FlClashClearCacheDialog(
            onDismiss = { dialog = null },
            onConfirm = {
                callbacks.onClearCache()
                dialog = null
            },
        )
        FlClashSettingsDialog.ABOUT -> FlClashAboutDialog(
            appVersion = appVersion,
            kernelVersion = kernelVersion,
            onDismiss = { dialog = null },
        )
        FlClashSettingsDialog.KERNEL -> FlClashKernelDialog(
            currentVersion = kernelVersion,
            onOpenAppUpdate = {
                dialog = FlClashSettingsDialog.UPDATE
            },
            onDismiss = { dialog = null },
        )
        FlClashSettingsDialog.UPDATE -> FlClashUpdateDialog(
            currentVersion = appVersion,
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

private data class FlClashChoice<T>(
    val value: T,
    val title: String,
    val description: String,
)

@Composable
private fun <T> FlClashChoiceDialog(
    title: String,
    selected: T,
    options: List<FlClashChoice<T>>,
    onDismiss: () -> Unit,
    onApply: (T) -> Unit,
) {
    var value by remember(selected) { mutableStateOf(selected) }
    FlClashDialog(
        title = title,
        onDismissRequest = onDismiss,
        confirmText = "应用",
        onConfirm = { onApply(value) },
    ) {
        options.forEach { option ->
            FlClashCard(
                modifier = Modifier.padding(bottom = 8.dp),
                onClick = { value = option.value },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = value == option.value,
                        onClick = { value = option.value },
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 5.dp),
                    ) {
                        Text(
                            option.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            option.description,
                            modifier = Modifier.padding(top = 2.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlClashDnsDialog(
    initialDirectDns: String,
    initialRemoteDns: String,
    initialOverride: Boolean,
    onDismiss: () -> Unit,
    onApply: (String, String, Boolean) -> Unit,
) {
    var directDns by remember { mutableStateOf(initialDirectDns) }
    var remoteDns by remember { mutableStateOf(initialRemoteDns) }
    var overrideDns by remember { mutableStateOf(initialOverride) }
    val directError = ConfigBuilder.dnsValidationError(directDns)
    val remoteError = if (remoteDns.isBlank()) {
        "请输入远程 DNS 地址"
    } else {
        ConfigBuilder.dnsValidationError(remoteDns)
    }
    FlClashDialog(
        title = "DNS 设置",
        onDismissRequest = onDismiss,
        confirmText = "保存",
        confirmEnabled = !overrideDns || directError == null && remoteError == null,
        onConfirm = { onApply(directDns, remoteDns, overrideDns) },
        infoText = "默认使用外部配置的 DNS；开启后将由内置智能 DNS 覆写导入配置。",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                "使用内置 DNS 覆写外部配置",
                modifier = Modifier.weight(1f),
            )
            Switch(checked = overrideDns, onCheckedChange = { overrideDns = it })
        }
        Spacer(Modifier.height(9.dp))
        OutlinedTextField(
            value = directDns,
            onValueChange = { directDns = it },
            enabled = overrideDns,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("直连 DNS") },
            placeholder = { Text(DnsDefaults.DIRECT_DNS) },
            singleLine = true,
            shape = RoundedCornerShape(FlClashDimens.CardCorner),
            isError = directError != null,
            supportingText = if (directError != null) {
                { Text(directError) }
            } else {
                null
            },
        )
        Spacer(Modifier.height(9.dp))
        OutlinedTextField(
            value = remoteDns,
            onValueChange = { remoteDns = it },
            enabled = overrideDns,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("远程 DNS") },
            placeholder = { Text(DnsDefaults.REMOTE_DNS) },
            singleLine = true,
            shape = RoundedCornerShape(FlClashDimens.CardCorner),
            isError = remoteError != null,
            supportingText = if (remoteError != null) {
                { Text(remoteError) }
            } else {
                null
            },
        )
    }
}

@Composable
private fun FlClashProxyPortDialog(
    initialPort: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    var input by remember(initialPort) { mutableStateOf(initialPort.toString()) }
    val parsed = input.toIntOrNull()
    val valid = parsed != null &&
        parsed in AppNetworking.MIN_PROXY_PORT..AppNetworking.MAX_PROXY_PORT
    FlClashDialog(
        title = "代理端口",
        onDismissRequest = onDismiss,
        confirmText = "保存",
        confirmEnabled = valid,
        onConfirm = { parsed?.let(onApply) },
        infoText = "Mixed 代理使用此端口，应用更新、订阅和规则下载会自动跟随修改。",
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                if (value.length <= 5 && value.all(Char::isDigit)) input = value
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("端口") },
            supportingText = {
                Text("允许范围 ${AppNetworking.MIN_PROXY_PORT}–${AppNetworking.MAX_PROXY_PORT}")
            },
            isError = input.isNotBlank() && !valid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(FlClashDimens.CardCorner),
        )
    }
}

@Composable
private fun FlClashClearCacheDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    FlClashDialog(
        title = "清理缓存",
        onDismissRequest = onDismiss,
        confirmText = "立即清理",
        onConfirm = onConfirm,
    ) {
        Text(
            "将清除 DNS 查询缓存、FakeIP 地址映射和内核临时文件。VPN 正在运行时会自动重启连接。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FlClashAboutDialog(
    appVersion: String,
    kernelVersion: String,
    onDismiss: () -> Unit,
) {
    FlClashDialog(
        title = "关于 mh-box",
        onDismissRequest = onDismiss,
        confirmText = "知道了",
        onConfirm = onDismiss,
        showDismiss = false,
    ) {
        FlClashCard {
            FlClashInfoLine("应用版本", appVersion)
            FlClashInfoLine("内核版本", kernelVersion)
            FlClashInfoLine("内核架构", "arm64-v8a")
            FlClashInfoLine("内核提交", BuildConfig.CORE_COMMIT.take(12))
        }
        Text(
            "本应用直接绑定固定版本 mihomo，并使用独立的应用包名与数据目录。",
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FlClashInfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun flClashAppProxySummary(snapshot: UiSnapshot): String {
    val mode = when (snapshot.settings.appProxyMode) {
        AppProxyMode.ALL -> "全部应用"
        AppProxyMode.INCLUDE -> "白名单"
        AppProxyMode.EXCLUDE -> "黑名单"
    }
    val count = snapshot.settings.appPackages.size
    return if (snapshot.settings.appProxyMode == AppProxyMode.ALL) mode else "$mode · $count 个应用"
}

private fun flClashDnsSummary(snapshot: UiSnapshot): String {
    val direct = when {
        snapshot.settings.directDns.contains("223.5.5.5") -> "AliDNS"
        snapshot.settings.directDns.equals("local", ignoreCase = true) -> "local"
        else -> "直连 DNS"
    }
    val remote = when {
        snapshot.settings.remoteDns.contains("8.8.8.8") -> "Google"
        snapshot.settings.remoteDns.contains("1.1.1.1") -> "Cloudflare"
        else -> "远程 DNS"
    }
    return "$direct · $remote"
}

private fun flClashCoreVersion(): String = BuildConfig.CORE_VERSION

private const val INSTALLED_APPS_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"

private fun hasInstalledAppsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        INSTALLED_APPS_PERMISSION,
    ) == PackageManager.PERMISSION_GRANTED

private fun requiresVendorInstalledAppsPermission(): Boolean {
    val identity = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
    return listOf(
        "oneplus", "oppo", "oplus", "realme", "vivo", "iqoo", "xiaomi",
        "redmi", "poco", "honor", "huawei", "meizu", "nubia", "zte",
        "lenovo", "blackshark", "coolpad", "gionee", "smartisan", "hisense",
        "tcl", "transsion", "tecno", "infinix", "itel",
    ).any(identity::contains)
}

private fun openFlClashApplicationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "无法打开系统应用设置", Toast.LENGTH_SHORT).show()
    }
}
