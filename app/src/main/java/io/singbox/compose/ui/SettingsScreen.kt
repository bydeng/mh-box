package io.singbox.compose.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.singbox.compose.BuildConfig
import io.singbox.compose.R
import io.singbox.compose.core.WifiSsidReader
import io.singbox.compose.data.AppNetworking
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.ConfigBuilder
import io.singbox.compose.data.DnsDefaults
import io.singbox.compose.data.DnsOverrideSettings
import io.singbox.compose.data.ProxyAppDefaults
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.update.AppUpdate
import io.singbox.compose.update.AppUpdater
import io.singbox.compose.update.KernelRelease
import io.singbox.compose.update.KernelUpdater
import io.singbox.compose.update.MAX_CUSTOM_UPDATE_ACCELERATORS
import io.singbox.compose.update.UpdateAccelerator
import io.singbox.compose.update.UpdateAcceleratorStore
import io.singbox.compose.update.UpdateEndpointResult
import io.singbox.compose.update.UpdateInstallBus
import io.singbox.compose.update.UpdateInstallPhase
import io.singbox.compose.update.appendCustomUpdateAccelerator
import io.singbox.compose.update.updateEndpointFetchOrder
import io.singbox.compose.update.updateEndpointCandidates
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    snapshot: UiSnapshot,
    onTheme: (ThemeMode) -> Unit,
    onThemeStyle: (AppThemeStyle) -> Unit = {},
    onAppProxy: (AppProxyMode, Set<String>) -> Unit,
    onConfirmAppListAccess: () -> Unit,
    onBlockedWifi: (Set<String>) -> Unit,
    onDnsSettings: (String, String) -> Unit,
    onDnsOverride: (DnsOverrideSettings, Boolean) -> Unit,
    onRuntimeMode: (RuntimeMode) -> Unit,
    onTunMode: (TunImplementation) -> Unit,
    onIpv6: (Boolean) -> Unit,
    onAllowLan: (Boolean) -> Unit,
    onProxyPort: (Int) -> Unit,
    onClearCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager
                .getPackageInfo(context.packageName, 0)
                .versionName
                ?.trim()
        }.getOrNull()
            ?.takeIf(String::isNotBlank)
            ?: BuildConfig.VERSION_NAME
    }
    var showApps by remember { mutableStateOf(false) }
    var appListPermissionDenied by remember { mutableStateOf(false) }
    var showDns by remember { mutableStateOf(false) }
    var showRuntime by remember { mutableStateOf(false) }
    var showProxyPort by remember { mutableStateOf(false) }
    var showTun by remember { mutableStateOf(false) }
    var showWifi by remember { mutableStateOf(false) }
    var showKernel by remember { mutableStateOf(false) }
    var showClearCache by remember { mutableStateOf(false) }
    var showLanWarning by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    val appListPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted || hasInstalledAppsPermission(context)) {
            appListPermissionDenied = false
            onConfirmAppListAccess()
            showApps = true
        } else {
            appListPermissionDenied = true
            showApps = true
        }
    }

    fun requestAppListAccess() {
        if (!requiresVendorInstalledAppsPermission() ||
            hasInstalledAppsPermission(context)
        ) {
            appListPermissionDenied = false
            onConfirmAppListAccess()
            showApps = true
        } else {
            runCatching {
                appListPermissionLauncher.launch(INSTALLED_APPS_PERMISSION)
            }.onFailure {
                appListPermissionDenied = true
                showApps = true
            }
        }
    }

    if (LocalAppThemeStyle.current == AppThemeStyle.SIGNAL_DESK) {
        SignalSettingsContent(
            snapshot = snapshot,
            appVersion = appVersion,
            onTheme = onTheme,
            onThemeStyle = onThemeStyle,
            onOpenRuntime = { showRuntime = true },
            onOpenProxyPort = { showProxyPort = true },
            onOpenTun = { showTun = true },
            onIpv6 = onIpv6,
            onAllowLan = onAllowLan,
            onOpenLanWarning = { showLanWarning = true },
            onOpenApps = {
                if (snapshot.settings.appListAccessConfirmed &&
                    (!requiresVendorInstalledAppsPermission() ||
                        hasInstalledAppsPermission(context))
                ) {
                    showApps = true
                } else {
                    appListPermissionDenied = false
                    requestAppListAccess()
                }
            },
            onOpenWifi = { showWifi = true },
            onOpenDns = { showDns = true },
            onOpenClearCache = { showClearCache = true },
            onOpenUpdate = { showUpdate = true },
            onOpenAbout = { showAbout = true },
            modifier = modifier,
        )
    } else if (LocalAppThemeStyle.current == AppThemeStyle.OBSIDIAN_GLASS) {
        ObsidianSettingsContent(
            snapshot = snapshot,
            appVersion = appVersion,
            onTheme = onTheme,
            onThemeStyle = onThemeStyle,
            onOpenRuntime = { showRuntime = true },
            onOpenProxyPort = { showProxyPort = true },
            onOpenTun = { showTun = true },
            onIpv6 = onIpv6,
            onAllowLan = onAllowLan,
            onOpenLanWarning = { showLanWarning = true },
            onOpenApps = {
                if (snapshot.settings.appListAccessConfirmed &&
                    (!requiresVendorInstalledAppsPermission() ||
                        hasInstalledAppsPermission(context))
                ) {
                    showApps = true
                } else {
                    appListPermissionDenied = false
                    requestAppListAccess()
                }
            },
            onOpenWifi = { showWifi = true },
            onOpenDns = { showDns = true },
            onOpenClearCache = { showClearCache = true },
            onOpenUpdate = { showUpdate = true },
            onOpenAbout = { showAbout = true },
            modifier = modifier,
        )
    } else if (LocalAppThemeStyle.current == AppThemeStyle.SKY_LAVENDER) {
        SkyLavenderSettingsContent(
            snapshot = snapshot,
            appVersion = appVersion,
            onTheme = onTheme,
            onThemeStyle = onThemeStyle,
            onOpenRuntime = { showRuntime = true },
            onOpenProxyPort = { showProxyPort = true },
            onOpenTun = { showTun = true },
            onIpv6 = onIpv6,
            onAllowLan = onAllowLan,
            onOpenLanWarning = { showLanWarning = true },
            onOpenApps = {
                if (snapshot.settings.appListAccessConfirmed &&
                    (!requiresVendorInstalledAppsPermission() ||
                        hasInstalledAppsPermission(context))
                ) {
                    showApps = true
                } else {
                    appListPermissionDenied = false
                    requestAppListAccess()
                }
            },
            onOpenWifi = { showWifi = true },
            onOpenDns = { showDns = true },
            onOpenClearCache = { showClearCache = true },
            onOpenUpdate = { showUpdate = true },
            onOpenAbout = { showAbout = true },
            modifier = modifier,
        )
    } else {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = 28.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        ScreenHeader(
            title = "设置",
            iconRes = R.drawable.ic_page_settings,
            subtitle = "应用与系统",
        )
        Spacer(Modifier.height(10.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppDimens.LargeCardCorner))
                .clickable { showAbout = true },
            shape = RoundedCornerShape(AppDimens.LargeCardCorner),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            tonalElevation = 0.dp,
            border = if (LocalIsDarkTheme.current) {
                androidx.compose.foundation.BorderStroke(
                    1.dp,
                    AppSemanticColors.line.copy(alpha = 0.55f),
                )
            } else {
                null
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(AppSemanticColors.sageSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(appIconRes(R.drawable.ic_settings_brand)),
                        contentDescription = null,
                        modifier = Modifier.size(31.dp),
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 11.dp),
                ) {
                    Text(
                        "MHX-BOX",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "v$appVersion · mihomo ${coreVersion()}",
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = AppSemanticColors.muted,
                        letterSpacing = 0.sp,
                    )
                }
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                        .clickable { showUpdate = true },
                    shape = RoundedCornerShape(AppDimens.BadgeCorner),
                    color = AppSemanticColors.sageSoft,
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        "检查更新",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Icon(
                    painterResource(appIconRes(R.drawable.ic_arrow_forward)),
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp).size(14.dp),
                    tint = AppSemanticColors.subtle,
                )
            }
        }
        Spacer(Modifier.height(AppDimens.SectionSpacing))
        SectionLabel("连接", modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(6.dp))
        GroupedCard {
            CompactSettingRow(
                iconRes = R.drawable.ic_app_proxy,
                iconTint = AppSemanticColors.sage,
                title = "运行模式",
                value = if (snapshot.settings.runtimeMode == RuntimeMode.VPN) "VPN" else "仅代理",
                onClick = { showRuntime = true },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_direct,
                iconTint = AppSemanticColors.blue,
                title = "代理端口",
                value = snapshot.settings.proxyPort.toString(),
                onClick = { showProxyPort = true },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_nav_nodes,
                iconTint = AppSemanticColors.sand,
                title = "TUN 模式",
                value = when (snapshot.settings.tunImplementation) {
                    TunImplementation.GVISOR -> "gVisor"
                    TunImplementation.SYSTEM -> "System"
                    TunImplementation.MIXED -> "Mixed"
                    TunImplementation.MIPS -> "MIPS"
                },
                onClick = { showTun = true },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_globe,
                iconTint = AppSemanticColors.sage,
                title = "IPv6",
                value = if (snapshot.settings.ipv6Enabled) "开启" else "关闭",
                trailing = {
                    MorandiSwitch(
                        checked = snapshot.settings.ipv6Enabled,
                        onCheckedChange = onIpv6,
                    )
                },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_network,
                iconTint = AppSemanticColors.blue,
                title = "允许局域网访问",
                trailing = {
                    MorandiSwitch(
                        checked = snapshot.settings.allowLan,
                        onCheckedChange = { enabled ->
                            if (enabled) showLanWarning = true else onAllowLan(false)
                        },
                    )
                },
            )
        }
        Spacer(Modifier.height(AppDimens.SectionSpacing))
        SectionLabel("网络与隐私", modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(6.dp))
        GroupedCard {
            CompactSettingRow(
                iconRes = R.drawable.ic_nav_settings,
                iconTint = AppSemanticColors.blue,
                title = "应用代理",
                value = appProxySummary(snapshot),
                onClick = {
                    if (snapshot.settings.appListAccessConfirmed &&
                        (!requiresVendorInstalledAppsPermission() ||
                            hasInstalledAppsPermission(context))
                    ) {
                        showApps = true
                    } else {
                        appListPermissionDenied = false
                        requestAppListAccess()
                    }
                },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_block,
                iconTint = AppSemanticColors.rose,
                title = "Wi-Fi 自动断开",
                value = if (snapshot.settings.blockedWifiSsids.isEmpty()) {
                    "未设置"
                } else {
                    "已设置 ${snapshot.settings.blockedWifiSsids.size} 个"
                },
                onClick = { showWifi = true },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_ip,
                iconTint = AppSemanticColors.sand,
                title = "DNS",
                value = dnsCompactSummary(snapshot),
                onClick = { showDns = true },
            )
            CompactDivider()
            CompactSettingRow(
                iconRes = R.drawable.ic_cache,
                iconTint = AppSemanticColors.rose,
                title = "清理缓存",
                value = "DNS · FakeIP",
                onClick = { showClearCache = true },
            )
        }
        Spacer(Modifier.height(AppDimens.SectionSpacing))
        SectionLabel("外观", modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(6.dp))
        ThemeStyleSelector(snapshot.settings.themeStyle, onThemeStyle)
        Spacer(Modifier.height(8.dp))
        ThemeSelector(snapshot.settings.themeMode, onTheme)
    }
    }

    if (showApps) {
        AppProxyDialog(
            initialMode = snapshot.settings.appProxyMode,
            initialPackages = snapshot.settings.appPackages,
            permissionDenied = appListPermissionDenied,
            onOpenAppSettings = { openApplicationSettings(context) },
            onDismiss = { showApps = false },
            onApply = { mode, packages ->
                onAppProxy(mode, packages)
                showApps = false
            },
        )
    }

    if (showLanWarning) {
        UnifiedDialog(
            title = "允许局域网访问？",
            onDismissRequest = { showLanWarning = false },
            confirmText = "仍然开启",
            onConfirm = {
                onAllowLan(true)
                showLanWarning = false
            },
        ) {
            Text(
                "开启后，Mixed 代理会无认证监听 0.0.0.0:${snapshot.settings.proxyPort}。同一局域网内的任何设备都可以借用你的代理与节点流量，并访问手机可直接连接的内网资源。请仅在可信网络中临时开启。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
        }
    }

    if (showDns) {
        DnsSettingsDialog(
            initialDirectDns = snapshot.settings.directDns,
            initialRemoteDns = snapshot.settings.remoteDns,
            initialOverride = snapshot.settings.dnsOverrideEnabled,
            initialConfig = snapshot.settings.dnsOverrideConfig,
            onDismiss = { showDns = false },
            onApply = { config, override ->
                onDnsOverride(config, override)
                showDns = false
            },
        )
    }

    if (showRuntime) {
        RuntimeModeDialog(
            selected = snapshot.settings.runtimeMode,
            proxyPort = snapshot.settings.proxyPort,
            onDismiss = { showRuntime = false },
            onApply = {
                onRuntimeMode(it)
                showRuntime = false
            },
        )
    }

    if (showProxyPort) {
        ProxyPortDialog(
            initialPort = snapshot.settings.proxyPort,
            onDismiss = { showProxyPort = false },
            onApply = {
                onProxyPort(it)
                showProxyPort = false
            },
        )
    }

    if (showClearCache) {
        UnifiedDialog(
            title = "清理缓存",
            onDismissRequest = { showClearCache = false },
            confirmText = "立即清理",
            onConfirm = {
                onClearCache()
                showClearCache = false
            },
        ) {
            Text(
                "将清除 DNS 查询缓存、FakeIP 地址映射和内核临时文件。VPN 正在运行时会自动重启连接。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
        }
    }

    if (showTun) {
        TunModeDialog(
            selected = snapshot.settings.tunImplementation,
            onDismiss = { showTun = false },
            onApply = {
                onTunMode(it)
                showTun = false
            },
        )
    }

    if (showWifi) {
        WifiFilterDialog(
            initialNetworks = snapshot.settings.blockedWifiSsids,
            onDismiss = { showWifi = false },
            onApply = {
                onBlockedWifi(it)
                showWifi = false
            },
        )
    }

    if (showUpdate) {
        UpdateDialog(
            currentVersion = appVersion,
            onDismiss = { showUpdate = false },
        )
    }

    if (showKernel) {
        KernelDialog(
            currentVersion = coreVersion(),
            onOpenAppUpdate = {
                showKernel = false
                showUpdate = true
            },
            onDismiss = { showKernel = false },
        )
    }

    if (showAbout) {
        SecondaryDialog(
            title = "关于 MHX-BOX",
            onDismissRequest = { showAbout = false },
            infoText = "本应用直接绑定固定版本 mihomo，并使用独立的应用包名与数据目录。",
            confirmText = "知道了",
            contentScrollable = true,
            onConfirm = { showAbout = false },
        ) {
            InfoLine("应用版本", appVersion)
            InfoLine("内核版本", coreVersion())
            InfoLine("内核架构", "arm64-v8a")
            InfoLine("内核提交", BuildConfig.CORE_COMMIT.take(12))
            InfoLine("内核 SHA-256", BuildConfig.CORE_SHA256.take(16) + "…")
            Spacer(Modifier.height(12.dp))
            HeaderCapsuleButton(
                text = "检查内核更新",
                onClick = {
                    showAbout = false
                    showKernel = true
                },
                iconRes = R.drawable.ic_sync,
            )
        }
    }
}

@Composable
private fun ThemeSelector(selected: ThemeMode, onSelected: (ThemeMode) -> Unit) {
    val themes = listOf(
        Triple(ThemeMode.SYSTEM, "跟随系统", R.drawable.ic_theme_auto),
        Triple(ThemeMode.LIGHT, "浅色", R.drawable.ic_theme_light),
        Triple(ThemeMode.DARK, "深色", R.drawable.ic_theme_dark),
    )
    val segmentShape = RoundedCornerShape(AppDimens.CardCorner)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            AppSemanticColors.line.copy(alpha = 0.85f),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            themes.forEach { (mode, label, iconRes) ->
                val active = selected == mode
                val dark = LocalIsDarkTheme.current
                val activeTextColor = if (dark) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    AppSemanticColors.sage
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(segmentShape)
                        .background(
                            if (active) {
                                if (dark) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            } else {
                                Color.Transparent
                            },
                        )
                        .then(
                            if (active) {
                                Modifier.border(
                                    AppDimens.BorderWidth,
                                    MaterialTheme.colorScheme.primary,
                                    segmentShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelected(mode) }
                        .padding(horizontal = 3.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) {
                            if (dark) MaterialTheme.colorScheme.primary else AppSemanticColors.sage
                        } else {
                            AppSemanticColors.muted
                        },
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        label,
                        modifier = Modifier.padding(start = 4.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        ),
                        color = if (active) activeTextColor else AppSemanticColors.muted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeStyleSelector(selected: AppThemeStyle, onSelected: (AppThemeStyle) -> Unit) {
    val styles = listOf(
        Triple(AppThemeStyle.CLASSIC, "原版", R.drawable.ic_theme_auto),
        Triple(AppThemeStyle.SIGNAL_DESK, "信号台", R.drawable.ic_nav_routing),
        Triple(AppThemeStyle.OBSIDIAN_GLASS, "极夜琉璃", R.drawable.ic_theme_dark),
        Triple(AppThemeStyle.SKY_LAVENDER, "晴空", R.drawable.ic_theme_light),
    )
    val segmentShape = RoundedCornerShape(AppDimens.CardCorner)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            AppSemanticColors.line.copy(alpha = 0.85f),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            styles.forEach { (style, label, iconRes) ->
                val active = selected == style
                val dark = LocalIsDarkTheme.current
                val activeTextColor = if (dark) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    AppSemanticColors.sage
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(segmentShape)
                        .background(
                            if (active) {
                                if (dark) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            } else {
                                Color.Transparent
                            },
                        )
                        .then(
                            if (active) {
                                Modifier.border(
                                    AppDimens.BorderWidth,
                                    MaterialTheme.colorScheme.primary,
                                    segmentShape,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clickable { onSelected(style) }
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painterResource(appIconRes(iconRes)),
                        contentDescription = null,
                        tint = if (active) {
                            if (dark) MaterialTheme.colorScheme.primary else AppSemanticColors.sage
                        } else {
                            AppSemanticColors.muted
                        },
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        label,
                        modifier = Modifier.padding(start = 5.dp),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                        ),
                        color = if (active) activeTextColor else AppSemanticColors.muted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppProxyDialog(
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
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            val loaded = withContext(Dispatchers.IO) { loadInstalledApps(context) }
            val installedPackages = loaded.mapTo(mutableSetOf()) { it.packageName }
            selected = selected.filterTo(mutableSetOf()) { it in installedPackages }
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
                compareByDescending<InstalledApp> { it.packageName in selected }
                    .thenBy { it.label.lowercase() }
                    .thenBy { it.packageName },
            )
            .toList()
    }

    SecondaryDialog(
        title = "应用代理",
        onDismissRequest = onDismiss,
        infoText = when (mode) {
            AppProxyMode.ALL -> "所有应用都经过 VPN。"
            AppProxyMode.INCLUDE ->
                "仅勾选的应用进入 VPN；未勾选的应用直接使用系统网络。应用后会立即重建当前 VPN。\n\n" +
                    "默认会勾选浏览器、Google 服务组件和常见国外应用，可继续按需调整。"
            AppProxyMode.EXCLUDE -> "勾选的应用不经过 VPN，其余应用正常代理。"
        },
        confirmText = "应用",
        confirmEnabled = mode != AppProxyMode.INCLUDE || selected.isNotEmpty(),
        onConfirm = { onApply(mode, selected) },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(key = "controls") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        AppProxyMode.ALL to "全部",
                        AppProxyMode.INCLUDE to "白名单",
                        AppProxyMode.EXCLUDE to "黑名单",
                    ).forEach { (value, label) ->
                        FilterChip(
                            selected = mode == value,
                            onClick = { mode = value },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AppSemanticColors.sageSoft,
                                selectedLabelColor = AppSemanticColors.sage,
                            ),
                        )
                    }
                }
                if (permissionDenied) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Text(
                                "未获得应用列表权限，暂时无法读取已安装应用。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            HeaderCapsuleButton(
                                text = "打开应用权限",
                                onClick = onOpenAppSettings,
                            )
                        }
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
                    shape = RoundedCornerShape(AppDimens.CardCorner),
                )
                if (!loading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "已选 ${selected.size} 个",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppSemanticColors.sage,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "显示 ${filtered.size}/${apps.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AppSemanticColors.subtle,
                        )
                    }
                }
            }
            when {
                loading -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        }
                    }
                }
                apps.isEmpty() -> {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "没有读取到应用列表。请在系统应用设置中允许 MHX-BOX 读取应用列表后重试。",
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppSemanticColors.muted,
                                textAlign = TextAlign.Center,
                            )
                            HeaderCapsuleButton(
                                text = "打开系统设置",
                                onClick = { openApplicationSettings(context) },
                            )
                        }
                    }
                }
                else -> {
                    if (filtered.isEmpty()) {
                        item(key = "no-match") {
                            Text(
                                "没有匹配的应用",
                                modifier = Modifier.padding(vertical = 18.dp),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppSemanticColors.subtle,
                            )
                        }
                    }
                    items(filtered, key = { it.packageName }) { app ->
                        AppProxyAppRow(
                            app = app,
                            checked = app.packageName in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) {
                                    selected + app.packageName
                                } else {
                                    selected - app.packageName
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppProxyAppRow(
    app: InstalledApp,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(AppDimens.CardCorner)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            if (checked) semantic.sage else semantic.cardBorder(dark),
        ),
        shadowElevation = AppDimens.CardElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(start = 7.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(35.dp)
                    .clip(RoundedCornerShape(AppDimens.BadgeCorner))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 9.dp),
            ) {
                Text(
                    app.label,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = AppTextSizes.ItemTitle,
                        lineHeight = AppTextSizes.ItemTitleLine,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    app.packageName,
                    modifier = Modifier.padding(top = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = AppTextSizes.ItemMeta,
                        lineHeight = AppTextSizes.ItemMetaLine,
                        letterSpacing = 0.sp,
                    ),
                    color = AppSemanticColors.subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (checked || app.categoryLabels.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (checked) {
                            AppProxyTag("已选", semantic.sage)
                        }
                        app.categoryLabels.forEach { label ->
                            val tint = when (label) {
                                "浏览器" -> semantic.blue
                                "Google 服务" -> semantic.sage
                                "Google 应用" -> semantic.sand
                                else -> semantic.rose
                            }
                            AppProxyTag(label, tint)
                        }
                    }
                }
            }
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.size(42.dp),
            )
        }
    }
}

@Composable
private fun AppProxyTag(
    text: String,
    tint: Color,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = tint.copy(alpha = 0.14f),
        tonalElevation = 0.dp,
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = AppTextSizes.ItemMeta,
                lineHeight = AppTextSizes.ItemMetaLine,
                letterSpacing = 0.sp,
            ),
            color = tint,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun KernelDialog(
    currentVersion: String,
    onOpenAppUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val updater = remember { KernelUpdater() }
    var checkRequest by remember { mutableIntStateOf(0) }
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

    val confirmText = when {
        checking -> "检测中"
        release?.updateAvailable == true -> "检查应用更新"
        else -> "重新检测"
    }
    SecondaryDialog(
        title = "mihomo 内核",
        onDismissRequest = onDismiss,
        confirmText = confirmText,
        confirmEnabled = !checking,
        contentScrollable = true,
        onConfirm = {
            if (release?.updateAvailable == true) {
                onOpenAppUpdate()
            } else {
                checkRequest += 1
            }
        },
    ) {
        Text(
            "当前内核 $currentVersion",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "arm64-v8a · ${BuildConfig.CORE_COMMIT.take(12)}",
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = AppSemanticColors.subtle,
        )
        Spacer(Modifier.height(14.dp))
        when {
            checking -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(9.dp))
                Text(
                    "正在检查 Sagernet 官方最新稳定版…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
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
                        AppSemanticColors.blue
                    } else {
                        AppSemanticColors.sage
                    },
                )
                if (latest.publishedAt.isNotBlank()) {
                    Text(
                        "发布时间 ${latest.publishedAt.take(10)}",
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppSemanticColors.subtle,
                    )
                }
                Text(
                    if (latest.updateAvailable) {
                        "GitHub 会自动从官方源码编译新内核并生成新版 APK。通常几分钟后即可在应用更新中安装。"
                    } else {
                        "当前 APP 已包含官方最新稳定内核。"
                    },
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
                if (latest.releaseNotes.isNotBlank()) {
                    Text(
                        latest.releaseNotes,
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = AppSemanticColors.subtle,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (error != null) {
            SettingsErrorBanner(
                message = error.orEmpty(),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

@Composable
private fun UpdateDialog(
    currentVersion: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val updater = remember(appContext) {
        AppUpdater(appContext)
    }
    val acceleratorStore = remember(appContext) {
        UpdateAcceleratorStore(appContext)
    }
    val initialCustomAccelerators = remember(acceleratorStore) {
        acceleratorStore.loadCustom()
    }
    val initialCandidates = remember(initialCustomAccelerators) {
        updateEndpointCandidates(initialCustomAccelerators)
    }
    val initialSelectedEndpointId = remember(acceleratorStore, initialCandidates) {
        acceleratorStore.loadSelectedId()?.takeIf { selectedId ->
            initialCandidates.any { it.id == selectedId }
        }
    }
    val scope = rememberCoroutineScope()
    var customAccelerators by remember {
        mutableStateOf(initialCustomAccelerators)
    }
    var selectedEndpointId by remember {
        mutableStateOf(initialSelectedEndpointId)
    }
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
    var installing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val installStatus by UpdateInstallBus.state.collectAsStateWithLifecycle()
    var probeTargetUrl by remember {
        mutableStateOf(AppUpdater.LATEST_RELEASE_URL)
    }
    var endpointResults by remember {
        mutableStateOf(
            initialCandidates.map { UpdateEndpointResult(it) },
        )
    }
    LaunchedEffect(Unit) {
        UpdateInstallBus.clear()
    }
    LaunchedEffect(installStatus) {
        when (installStatus.phase) {
            UpdateInstallPhase.SUCCEEDED -> {
                installing = false
                error = null
                downloadedApk = null
                progress = null
            }
            UpdateInstallPhase.FAILED -> {
                installing = false
                error = installStatus.message ?: "系统安装失败"
            }
            else -> Unit
        }
    }
    fun startInstallSession(apk: File) {
        if (installing) return
        installing = true
        error = null
        scope.launch {
            try {
                updater.install(apk)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                error = failure.message ?: "无法启动系统安装"
            } finally {
                installing = false
            }
        }
    }
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val apk = pendingInstall
        pendingInstall = null
        if (apk != null && updater.canInstallPackages()) {
            startInstallSession(apk)
        } else {
            error = "请允许 MHX-BOX 安装未知应用后再试"
        }
    }

    fun install(apk: File) {
        error = null
        if (updater.canInstallPackages()) {
            startInstallSession(apk)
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
        endpointResults = candidates.map { UpdateEndpointResult(it) }
        try {
            val outcome = updater.findLatestUpdate(candidates, selectedEndpointId)
            update = outcome.update
            probeTargetUrl = outcome.update?.apkUrl ?: AppUpdater.LATEST_RELEASE_URL
            endpointResults = outcome.endpoints
            error = outcome.error
            checking = false
            if (outcome.update != null) {
                endpointResults = candidates.map { UpdateEndpointResult(it) }
                val apkEndpoints = updater.probeEndpoints(outcome.update.apkUrl, candidates)
                endpointResults = apkEndpoints
                if (apkEndpoints.none { it.available }) {
                    error = "没有可用的下载线路，请重新检测延迟或添加其他加速地址"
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
        endpointResults = candidates.map { UpdateEndpointResult(it) }
        try {
            val probed = updater.probeEndpoints(probeTargetUrl, candidates)
            endpointResults = probed
            if (update != null && probed.none { it.available }) {
                error = "没有可用的下载线路，请重新检测延迟或添加其他加速地址"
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

    val availableEndpointCount = endpointResults.count { it.available }
    val selectedEndpointResult = selectedEndpointId?.let { selectedId ->
        endpointResults.firstOrNull { it.accelerator.id == selectedId }
    }
    val selectedEndpointAvailable = selectedEndpointId == null || selectedEndpointResult?.available == true
    val selectedEndpointName = selectedEndpointResult?.accelerator?.name ?: "所选线路"
    val confirmText = when {
        checking -> "检查中"
        downloading -> "下载中"
        installing -> "准备安装"
        downloadedApk != null -> "安装更新"
        update != null && probing -> "检测中"
        update != null && selectedEndpointId != null && !selectedEndpointAvailable -> "所选线路不可用"
        update != null && availableEndpointCount > 0 -> "下载并安装"
        update != null -> "暂无可用线路"
        else -> "重新检查"
    }
    val confirmEnabled = when {
        checking || downloading || installing -> false
        downloadedApk != null -> true
        update != null -> !probing && availableEndpointCount > 0 && selectedEndpointAvailable
        else -> !probing
    }
    val cardCaption = when {
        checking -> "正在检测线路延迟，延迟越低越靠前。"
        selectedEndpointId != null && !probing && !selectedEndpointAvailable ->
            "已选择 $selectedEndpointName，但当前不可用；请改选其他线路或切换自动选择。"
        selectedEndpointId != null ->
            "已手动选择 $selectedEndpointName；版本检查和 APK 下载仅使用该线路。"
        update != null -> "自动选择：按 APK 线路延迟从低到高排序，失败时自动换线。"
        else -> "自动选择：按版本接口延迟排序；下载前会重新检测 APK 线路延迟。"
    }
    val displayedEndpoints = endpointResults.ifEmpty {
        updateEndpointCandidates(customAccelerators).map { UpdateEndpointResult(it) }
    }

    SecondaryDialog(
        title = "应用更新",
        onDismissRequest = onDismiss,
        confirmText = confirmText,
        confirmEnabled = confirmEnabled,
        contentScrollable = true,
        onConfirm = {
            val available = update
            val downloaded = downloadedApk
            when {
                downloaded != null -> install(downloaded)
                available != null -> scope.launch {
                    val orderedAccelerators = updateEndpointFetchOrder(
                        results = endpointResults,
                        selectedEndpointId = selectedEndpointId,
                    )
                    if (orderedAccelerators.isEmpty()) {
                        error = if (selectedEndpointId != null) {
                            "所选线路当前不可用，请改选其他线路或切换自动选择"
                        } else {
                            "没有可用的下载线路，请先重新检测延迟"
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
                            accelerators = orderedAccelerators,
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
    ) {
        Text(
            "当前版本 $currentVersion",
            style = MaterialTheme.typography.bodyMedium,
            color = AppSemanticColors.muted,
        )
        Spacer(Modifier.height(6.dp))
        when {
            checking -> {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(9.dp))
                Text(
                    "正在检查 GitHub 最新版本…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
            }
            downloading -> {
                LinearProgressIndicator(
                    progress = { (progress ?: 0) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(9.dp))
                Text(
                    if (activeEndpointName != null) {
                        "正在通过 ${activeEndpointName} 下载 APK ${progress ?: 0}%"
                    } else {
                        "正在准备下载线路…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
            }
            update != null -> {
                val available = update!!
                Text(
                    "发现新版本 ${available.version}",
                    style = MaterialTheme.typography.titleMedium,
                    color = AppSemanticColors.blue,
                )
                Text(
                    buildString {
                        append(available.tag)
                        if (available.apkSize > 0) {
                            append(" · ")
                            append(formatTraffic(available.apkSize))
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppSemanticColors.subtle,
                )
                if (available.releaseNotes.isNotBlank()) {
                    Text(
                        available.releaseNotes,
                        modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppSemanticColors.muted,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "下载后会校验包名、版本和签名，再打开系统安装界面。",
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = AppSemanticColors.subtle,
                )
            }
            error == null -> {
                Text(
                    "当前已是最新版本。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppSemanticColors.muted,
                )
            }
        }
        if (error != null) {
            SettingsErrorBanner(
                message = error.orEmpty(),
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        UpdateAcceleratorsCard(
            results = displayedEndpoints,
            selectedEndpointId = selectedEndpointId,
            probing = probing,
            controlsEnabled = !checking && !downloading && !probing,
            caption = cardCaption,
            onSelectAuto = { selectEndpoint(null) },
            onSelectEndpoint = { accelerator -> selectEndpoint(accelerator.id) },
            onRefresh = {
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
            onAdd = { raw ->
                appendCustomUpdateAccelerator(customAccelerators, raw).fold(
                    onSuccess = { updated ->
                        customAccelerators = updated
                        acceleratorStore.saveCustom(updated)
                        refreshAfterAcceleratorChange()
                        null
                    },
                    onFailure = { it.message ?: "加速地址无效" },
                )
            },
            onDelete = { accelerator ->
                if (!accelerator.builtIn) {
                    val updated = customAccelerators.filterNot { it.id == accelerator.id }
                    if (updated.size != customAccelerators.size) {
                        customAccelerators = updated
                        acceleratorStore.saveCustom(updated)
                        if (selectedEndpointId == accelerator.id) {
                            selectedEndpointId = null
                            acceleratorStore.saveSelectedId(null)
                        }
                        refreshAfterAcceleratorChange()
                    }
                }
            },
        )
    }
}

@Composable
private fun UpdateAcceleratorsCard(
    results: List<UpdateEndpointResult>,
    selectedEndpointId: String?,
    probing: Boolean,
    controlsEnabled: Boolean,
    caption: String,
    onSelectAuto: () -> Unit,
    onSelectEndpoint: (UpdateAccelerator) -> Unit,
    onRefresh: () -> Unit,
    onAdd: (String) -> String?,
    onDelete: (UpdateAccelerator) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var addError by remember { mutableStateOf<String?>(null) }
    var showHelp by remember { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(AppDimens.LargeCardCorner),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "更新线路",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                HeaderCapsuleButton(
                    text = "说明",
                    onClick = { showHelp = true },
                )
                Spacer(Modifier.size(5.dp))
                HeaderCapsuleButton(
                    text = if (probing) "检测中" else "重新检测",
                    onClick = onRefresh,
                    enabled = controlsEnabled,
                    primary = true,
                    iconRes = R.drawable.ic_sync,
                )
            }
            Spacer(Modifier.height(7.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                UpdateAutoEndpointRow(
                    selected = selectedEndpointId == null,
                    probing = probing,
                    controlsEnabled = controlsEnabled,
                    onClick = onSelectAuto,
                )
                results.forEachIndexed { index, result ->
                    UpdateEndpointRow(
                        rank = index + 1,
                        result = result,
                        selected = selectedEndpointId == result.accelerator.id,
                        probing = probing,
                        controlsEnabled = controlsEnabled,
                        onClick = { onSelectEndpoint(result.accelerator) },
                        onDelete = onDelete,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = input,
                onValueChange = {
                    if (it.length <= 512) {
                        input = it
                        addError = null
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = controlsEnabled,
                singleLine = true,
                isError = addError != null,
                placeholder = { Text("添加 https://... 加速地址") },
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
            if (addError != null) {
                Text(
                    addError.orEmpty(),
                    modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                HeaderCapsuleButton(
                    text = "添加",
                    onClick = {
                        val validationError = onAdd(input)
                        if (validationError == null) {
                            input = ""
                            addError = null
                        } else {
                            addError = validationError
                        }
                    },
                    enabled = controlsEnabled && input.isNotBlank(),
                    primary = true,
                    iconRes = R.drawable.ic_add,
                )
            }
        }
    }
    if (showHelp) {
        UnifiedDialog(
            title = "更新线路说明",
            onDismissRequest = { showHelp = false },
            confirmText = "知道了",
            onConfirm = { showHelp = false },
        ) {
            Text(
                "$caption\n\n前缀会自动补 /；也可使用含 {url} 的模板，" +
                    "最多 $MAX_CUSTOM_UPDATE_ACCELERATORS 个。\n\n" +
                    "点击线路可手动固定该线路；手动线路不可用时不会自动切换，" +
                    "请在列表中选择其他线路或切回自动选择。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.muted,
            )
        }
    }
}

@Composable
private fun UpdateAutoEndpointRow(
    selected: Boolean,
    probing: Boolean,
    controlsEnabled: Boolean,
    onClick: () -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val accent = if (dark) MaterialTheme.colorScheme.primary else semantic.sage
    val onAccent = semantic.onAccentStrong
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(AppDimens.CardCorner),
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            semantic.cardBorder(dark),
        ),
        shadowElevation = AppDimens.CardElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = controlsEnabled, onClick = onClick)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) accent else AppSemanticColors.blueSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(appIconRes(if (selected) R.drawable.ic_check else R.drawable.ic_sync)),
                    contentDescription = null,
                    tint = if (selected) onAccent else AppSemanticColors.blue,
                    modifier = Modifier.size(if (selected) 13.dp else 14.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    "自动选择",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (probing) "正在检测线路延迟…" else "按延迟优先，失败时自动换线",
                    style = MaterialTheme.typography.labelSmall,
                    color = AppSemanticColors.subtle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun UpdateEndpointRow(
    rank: Int,
    result: UpdateEndpointResult,
    selected: Boolean,
    probing: Boolean,
    controlsEnabled: Boolean,
    onClick: () -> Unit,
    onDelete: (UpdateAccelerator) -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val accent = if (dark) MaterialTheme.colorScheme.primary else semantic.sage
    val onAccent = semantic.onAccentStrong
    val latencyText = when {
        probing -> "检测中…"
        result.latencyMs != null -> "${result.latencyMs} ms"
        else -> "不可用"
    }
    val latencyColor = when {
        probing -> AppSemanticColors.muted
        result.latencyMs != null -> AppSemanticColors.sage
        else -> AppSemanticColors.rose
    }
    val subtitle = when {
        probing -> null
        result.latencyMs == null && !result.error.isNullOrBlank() -> result.error
        !result.accelerator.builtIn -> "自定义线路"
        else -> null
    }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(AppDimens.CardCorner),
        border = androidx.compose.foundation.BorderStroke(
            AppDimens.BorderWidth,
            semantic.cardBorder(dark),
        ),
        shadowElevation = AppDimens.CardElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    enabled = controlsEnabled && result.available,
                    onClick = onClick,
                )
                .padding(
                    start = 9.dp,
                    top = 5.dp,
                    bottom = 5.dp,
                    end = if (result.accelerator.builtIn) 10.dp else 0.dp,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(23.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) accent else semantic.blueSoft),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_check)),
                        contentDescription = null,
                        tint = onAccent,
                        modifier = Modifier.size(13.dp),
                    )
                } else {
                    Text(
                        rank.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.blue,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    result.accelerator.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = AppSemanticColors.subtle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                latencyText,
                modifier = Modifier
                    .widthIn(min = 62.dp)
                    .padding(start = 6.dp),
                style = MaterialTheme.typography.labelLarge,
                color = latencyColor,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
            if (!result.accelerator.builtIn) {
                IconButton(
                    onClick = { onDelete(result.accelerator) },
                    enabled = controlsEnabled,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        painterResource(appIconRes(R.drawable.ic_delete)),
                        contentDescription = "删除 ${result.accelerator.name}",
                        tint = if (controlsEnabled) {
                            AppSemanticColors.rose
                        } else {
                            AppSemanticColors.subtle
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiFilterDialog(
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
    val wifiPermissions = requiredWifiPermissions()
    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants.values.all { it } || hasWifiPermissions(context)
        val pending = pendingNetworks
        pendingNetworks = null
        if (pending != null) {
            if (granted) {
                onApply(pending)
            } else {
                permissionDenied = true
            }
        } else if (granted) {
            permissionDenied = false
            scanning = true
            scope.launch {
                locationDisabled = !isLocationServiceEnabled(context)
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

    fun scanCurrentWifiOnce() {
        if (!hasWifiPermissions(context)) {
            permissionDenied = false
            wifiPermissionLauncher.launch(wifiPermissions)
            return
        }
        scanning = true
        scope.launch {
            locationDisabled = !isLocationServiceEnabled(context)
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
        if (merged.isEmpty() || hasWifiPermissions(context)) {
            onApply(merged)
        } else {
            pendingNetworks = merged
            wifiPermissionLauncher.launch(wifiPermissions)
        }
    }

    LaunchedEffect(Unit) {
        scanCurrentWifiOnce()
    }

    SecondaryDialog(
        title = "Wi-Fi 自动断开",
        onDismissRequest = onDismiss,
        infoText = "VPN 已连接时，只要检测到列表中的 Wi-Fi，就会自动停止连接。" +
            "打开此页面时只读取一次当前 Wi-Fi。",
        confirmText = "保存",
        contentScrollable = true,
        onConfirm = ::save,
    ) {
        if (permissionDenied) {
            SettingsErrorBanner(
                message = "未获得 Wi-Fi 读取权限，规则暂时无法生效。请重新保存，并允许“附近的设备”；Android 12 及以下需允许位置信息。",
            )
            Spacer(Modifier.height(9.dp))
        }
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(appIconRes(R.drawable.ic_wifi)),
                    contentDescription = null,
                    tint = AppSemanticColors.blue,
                    modifier = Modifier.size(18.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 8.dp),
                ) {
                    Text(
                        "当前 Wi-Fi",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppSemanticColors.subtle,
                    )
                    Text(
                        when {
                            scanning -> "正在读取…"
                            currentSsid != null -> currentSsid.orEmpty()
                            else -> "系统未返回当前 Wi-Fi"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val ssid = currentSsid
                if (!scanning && ssid != null) {
                    HeaderCapsuleButton(
                        text = if (ssid in networks) "已加入" else "加入",
                        onClick = { networks = networks + ssid },
                        enabled = ssid !in networks,
                        primary = ssid !in networks,
                        iconRes = if (ssid !in networks) R.drawable.ic_add else null,
                    )
                }
            }
        }
        if (!scanning && currentSsid == null) {
            Text(
                if (locationDisabled) {
                    "定位服务当前关闭。一加/Oppo 等系统需要开启定位服务才能返回 Wi-Fi 名称。"
                } else {
                    "系统仍未返回 Wi-Fi 名称，请确认已允许“附近的设备”和精确定位权限。"
                },
                modifier = Modifier.padding(top = 7.dp),
                style = MaterialTheme.typography.labelSmall,
                color = AppSemanticColors.subtle,
            )
            if (locationDisabled) {
                HeaderCapsuleButton(
                    text = "打开定位设置",
                    onClick = { openLocationSettings(context) },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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
                shape = RoundedCornerShape(AppDimens.CardCorner),
            )
            Spacer(Modifier.size(7.dp))
            HeaderCapsuleButton(
                text = "添加",
                onClick = {
                    val value = input.trim()
                    if (value.isNotBlank()) {
                        networks = networks + value
                        input = ""
                    }
                },
                enabled = input.isNotBlank(),
                primary = true,
                iconRes = R.drawable.ic_add,
            )
        }
        Spacer(Modifier.height(9.dp))
        if (networks.isEmpty()) {
            Text(
                "尚未添加 Wi-Fi。",
                style = MaterialTheme.typography.bodyMedium,
                color = AppSemanticColors.subtle,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                networks.forEach { ssid ->
                    val dark = LocalIsDarkTheme.current
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppDimens.CardCorner),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            AppSemanticColors.line.copy(alpha = if (dark) 0.62f else 0.52f),
                        ),
                        shadowElevation = 1.dp,
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 7.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(35.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(AppSemanticColors.blueSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(appIconRes(R.drawable.ic_wifi)),
                                    contentDescription = null,
                                    tint = AppSemanticColors.blue,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 9.dp),
                            ) {
                                Text(
                                    ssid,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp,
                                    ),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "命中后自动断开 VPN",
                                    modifier = Modifier.padding(top = 1.dp),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 9.sp,
                                        lineHeight = 11.sp,
                                        letterSpacing = 0.sp,
                                    ),
                                    color = AppSemanticColors.muted,
                                )
                            }
                            IconButton(
                                onClick = { networks = networks - ssid },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    painterResource(appIconRes(R.drawable.ic_delete)),
                                    contentDescription = "删除",
                                    tint = AppSemanticColors.rose,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun requiredWifiPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasWifiPermissions(context: Context): Boolean =
    requiredWifiPermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

private fun isLocationServiceEnabled(context: Context): Boolean {
    val manager = context.getSystemService(LocationManager::class.java) ?: return false
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        manager.isLocationEnabled
    } else {
        @Suppress("DEPRECATION")
        manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }
}

private fun openLocationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.onFailure {
        Toast.makeText(context, "无法打开系统定位设置", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun SettingsErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            message,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = AppSemanticColors.muted,
        )
        Text(
            value,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.End,
        )
    }
}

private data class InstalledApp(
    val packageName: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.ImageBitmap,
    val categoryLabels: List<String>,
)

private fun openApplicationSettings(context: Context) {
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

private const val INSTALLED_APPS_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"

private fun hasInstalledAppsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        INSTALLED_APPS_PERMISSION,
    ) == PackageManager.PERMISSION_GRANTED

private fun requiresVendorInstalledAppsPermission(): Boolean {
    val identity = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase()
    return listOf(
        "oneplus",
        "oppo",
        "oplus",
        "realme",
        "vivo",
        "iqoo",
        "xiaomi",
        "redmi",
        "poco",
        "honor",
        "huawei",
        "meizu",
        "nubia",
        "zte",
        "lenovo",
        "blackshark",
        "coolpad",
        "gionee",
        "smartisan",
        "hisense",
        "tcl",
        "transsion",
        "tecno",
        "infinix",
        "itel",
    ).any(identity::contains)
}

private fun loadInstalledApps(context: Context): List<InstalledApp> {
    val packageManager = context.packageManager
    val browserPackages = ProxyAppDefaults.browserCategoryPackages(packageManager)
    return packageManager
        .getInstalledApplications(PackageManager.GET_META_DATA)
        .asSequence()
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map {
            InstalledApp(
                it.packageName,
                it.loadLabel(context.packageManager).toString(),
                drawableToImageBitmap(it.loadIcon(context.packageManager)),
                ProxyAppDefaults.recommendationLabels(
                    packageName = it.packageName,
                    browserCategory = it.packageName in browserPackages,
                ),
            )
        }
        .sortedBy { it.label.lowercase() }
        .toList()
}

private fun drawableToImageBitmap(drawable: android.graphics.drawable.Drawable): androidx.compose.ui.graphics.ImageBitmap {
    val size = 72
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}

internal fun appProxySummary(snapshot: UiSnapshot): String {
    val mode = when (snapshot.settings.appProxyMode) {
        AppProxyMode.ALL -> "全部应用"
        AppProxyMode.INCLUDE -> "白名单"
        AppProxyMode.EXCLUDE -> "黑名单"
    }
    val count = snapshot.settings.appPackages.size
    return if (snapshot.settings.appProxyMode == AppProxyMode.ALL) mode else "$mode · $count 个应用"
}

@Composable
private fun DnsSettingsDialog(
    initialDirectDns: String,
    initialRemoteDns: String,
    initialOverride: Boolean,
    initialConfig: DnsOverrideSettings,
    onDismiss: () -> Unit,
    onApply: (DnsOverrideSettings, Boolean) -> Unit,
) {
    var config by remember { mutableStateOf(initialConfig) }
    var overrideDns by remember { mutableStateOf(initialOverride) }
    val validationError = if (overrideDns) config.validationError() else null
    SecondaryDialog(
        title = "DNS 设置",
        onDismissRequest = onDismiss,
        infoText = "按 Clash Verge Rev 的 DNS 覆写表单生成 mihomo 原生 DNS 配置。默认关闭并完整保留外部配置的 DNS；开启后替代外部 dns 与 hosts。保存时若 VPN 正在运行会自动重启使设置立即生效。",
        confirmEnabled = validationError == null,
        contentScrollable = true,
        onConfirm = { onApply(config, overrideDns) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(
                "使用内置 DNS 覆写外部配置",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
            )
            MorandiSwitch(checked = overrideDns, onCheckedChange = { overrideDns = it })
        }
        if (validationError != null) {
            SettingsErrorBanner(
                message = validationError,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        DnsOverrideForm(
            config = config,
            enabled = overrideDns,
            onChange = { config = it },
        )
    }
}

@Composable
private fun ProxyPortDialog(
    initialPort: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    var input by remember(initialPort) { mutableStateOf(initialPort.toString()) }
    val parsedPort = input.toIntOrNull()
    val valid = parsedPort != null &&
        parsedPort in AppNetworking.MIN_PROXY_PORT..AppNetworking.MAX_PROXY_PORT

    SecondaryDialog(
        title = "代理端口",
        onDismissRequest = onDismiss,
        infoText = "Mixed 代理使用此端口，应用更新、订阅和规则下载会自动跟随修改。" +
            "修改后请按页面提示手动重启当前连接。",
        confirmText = "保存",
        confirmEnabled = valid,
        contentScrollable = true,
        onConfirm = {
            parsedPort?.let(onApply)
        },
    ) {
        OutlinedTextField(
            value = input,
            onValueChange = { value ->
                if (value.length <= 5 && value.all(Char::isDigit)) {
                    input = value
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("端口") },
            supportingText = {
                Text("允许范围 ${AppNetworking.MIN_PROXY_PORT}–${AppNetworking.MAX_PROXY_PORT}")
            },
            isError = input.isNotBlank() && !valid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            shape = RoundedCornerShape(AppDimens.CardCorner),
        )
    }
}

@Composable
private fun RuntimeModeDialog(
    selected: RuntimeMode,
    proxyPort: Int,
    onDismiss: () -> Unit,
    onApply: (RuntimeMode) -> Unit,
) {
    ChoiceDialog(
        title = "运行模式",
        selected = selected,
        options = listOf(
            Choice(
                RuntimeMode.VPN,
                "VPN",
                "通过系统 VPN 接管流量，可使用应用代理、分流规则和 TUN。",
            ),
            Choice(
                RuntimeMode.PROXY,
                "仅代理",
                "不使用系统 VPN；启动本地 Mixed 代理 127.0.0.1:$proxyPort，由应用手动连接。",
            ),
        ),
        onDismiss = onDismiss,
        onApply = onApply,
    )
}

@Composable
private fun TunModeDialog(
    selected: TunImplementation,
    onDismiss: () -> Unit,
    onApply: (TunImplementation) -> Unit,
) {
    ChoiceDialog(
        title = "TUN 实现",
        selected = selected,
        options = listOf(
            Choice(
                TunImplementation.GVISOR,
                "gVisor",
                "用户态网络栈，兼容性和默认体验最好。",
            ),
            Choice(
                TunImplementation.SYSTEM,
                "System",
                "使用系统网络栈，资源占用更低，部分设备兼容性不同。",
            ),
            Choice(
                TunImplementation.MIXED,
                "Mixed",
                "混合系统与用户态处理，在性能和兼容性之间折中。",
            ),
            Choice(
                TunImplementation.MIPS,
                "MIPS",
                "基于 mipstack 的轻量用户态网络栈，资源占用更低。",
            ),
        ),
        onDismiss = onDismiss,
        onApply = onApply,
    )
}

private data class Choice<T>(
    val value: T,
    val title: String,
    val description: String,
)

@Composable
private fun <T> ChoiceDialog(
    title: String,
    selected: T,
    options: List<Choice<T>>,
    onDismiss: () -> Unit,
    onApply: (T) -> Unit,
) {
    var value by remember(selected) { mutableStateOf(selected) }
    SecondaryDialog(
        title = title,
        onDismissRequest = onDismiss,
        contentScrollable = true,
        onConfirm = { onApply(value) },
    ) {
        options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { value = option.value }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = value == option.value,
                    onClick = { value = option.value },
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 5.dp),
                ) {
                    Text(option.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        option.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppSemanticColors.muted,
                    )
                }
            }
        }
    }
}

internal fun dnsCompactSummary(snapshot: UiSnapshot): String {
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

internal fun coreVersion(): String = BuildConfig.CORE_VERSION
