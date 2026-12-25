package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation
import io.singbox.compose.data.UiSnapshot

@Composable
internal fun SignalSettingsContent(
    snapshot: UiSnapshot,
    appVersion: String,
    onTheme: (ThemeMode) -> Unit,
    onThemeStyle: (AppThemeStyle) -> Unit,
    onOpenRuntime: () -> Unit,
    onOpenProxyPort: () -> Unit,
    onOpenTun: () -> Unit,
    onIpv6: (Boolean) -> Unit,
    onAllowLan: (Boolean) -> Unit,
    onOpenLanWarning: () -> Unit,
    onOpenApps: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDns: () -> Unit,
    onOpenClearCache: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenAbout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        SignalTabHeader(
            title = "设置",
            subtitle = "连接方式、隐私与外观",
            actions = {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = p.surface,
                    border = BorderStroke(1.dp, p.lineSoft),
                    tonalElevation = 0.dp,
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "v$appVersion",
                            style = signalDisplayStyle(11.sp, FontWeight.SemiBold),
                            color = p.muted,
                            maxLines = 1,
                        )
                    }
                }
            },
        )
        Spacer(Modifier.height(6.dp))
        SignalBrandCard(
            appVersion = appVersion,
            onAbout = onOpenAbout,
            onUpdate = onOpenUpdate,
        )
        SignalSectionLabel("连接方式")
        SignalSheetCard {
            SignalSettingsRow(
                iconRes = R.drawable.ic_app_proxy,
                tone = SignalTone.OK,
                title = "运行模式",
                value = if (snapshot.settings.runtimeMode == io.singbox.compose.data.RuntimeMode.VPN) {
                    "VPN"
                } else {
                    "仅代理"
                },
                onClick = onOpenRuntime,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_direct,
                tone = SignalTone.SKY,
                title = "代理端口",
                value = snapshot.settings.proxyPort.toString(),
                onClick = onOpenProxyPort,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_nav_routing,
                tone = SignalTone.SAND,
                title = "TUN 模式",
                value = when (snapshot.settings.tunImplementation) {
                    TunImplementation.GVISOR -> "gVisor"
                    TunImplementation.SYSTEM -> "System"
                    TunImplementation.MIXED -> "Mixed"
                    TunImplementation.MIPS -> "MIPS"
                },
                onClick = onOpenTun,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_globe,
                tone = SignalTone.OK,
                title = "IPv6",
                trailing = {
                    SignalToggle(
                        checked = snapshot.settings.ipv6Enabled,
                        onCheckedChange = onIpv6,
                    )
                },
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_network,
                tone = SignalTone.SKY,
                title = "允许局域网访问",
                trailing = {
                    SignalToggle(
                        checked = snapshot.settings.allowLan,
                        onCheckedChange = { enabled ->
                            if (enabled) onOpenLanWarning() else onAllowLan(false)
                        },
                    )
                },
            )
        }
        SignalSectionLabel("网络与隐私")
        SignalSheetCard {
            SignalSettingsRow(
                iconRes = R.drawable.ic_app_proxy,
                tone = SignalTone.SKY,
                title = "应用代理",
                value = appProxySummary(snapshot),
                onClick = onOpenApps,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_block,
                tone = SignalTone.ROSE,
                title = "Wi-Fi 自动断开",
                value = if (snapshot.settings.blockedWifiSsids.isEmpty()) {
                    "未设置"
                } else {
                    "已设置 ${snapshot.settings.blockedWifiSsids.size} 个"
                },
                onClick = onOpenWifi,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_ip,
                tone = SignalTone.SAND,
                title = "DNS",
                value = dnsCompactSummary(snapshot),
                onClick = onOpenDns,
            )
            SignalRowDivider()
            SignalSettingsRow(
                iconRes = R.drawable.ic_cache,
                tone = SignalTone.ORANGE,
                title = "清理缓存",
                value = "DNS 与 FakeIP",
                onClick = onOpenClearCache,
            )
        }
        SignalSectionLabel("外观")
        SignalThemeStyleSeg(
            selected = snapshot.settings.themeStyle,
            onSelected = onThemeStyle,
        )
        Spacer(Modifier.height(8.dp))
        SignalThemeSeg(
            selected = snapshot.settings.themeMode,
            onSelected = onTheme,
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                "MHX-BOX $appVersion · mihomo ${formatKernelVersion(coreVersion())}",
                style = signalMonoStyle(9.5.sp, FontWeight.Medium),
                color = p.subtle,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SignalBrandCard(
    appVersion: String,
    onAbout: () -> Unit,
    onUpdate: () -> Unit,
) {
    val p = signalPalette()
    Surface(
        onClick = onAbout,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SignalBrandMark(size = 42.dp, corner = 14.dp, iconSize = 23.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 10.dp),
            ) {
                Text(
                    "MHX-BOX",
                    style = signalDisplayStyle(17.sp, FontWeight.Bold, 0.4.sp, 18.sp),
                    color = p.ink,
                )
                Text(
                    "v$appVersion · mihomo ${formatKernelVersion(coreVersion())} / arm64-v8a",
                    modifier = Modifier.padding(top = 5.dp),
                    style = signalDisplayStyle(10.5.sp, FontWeight.Medium, 0.1.sp),
                    color = p.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Surface(
                onClick = onUpdate,
                shape = RoundedCornerShape(9.dp),
                color = p.limeSoft,
                border = BorderStroke(1.dp, p.limeLine),
                tonalElevation = 0.dp,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 26.dp)
                        .padding(horizontal = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "检查更新",
                        style = signalBodyStyle(10.5.sp, FontWeight.Bold),
                        color = p.limeInk,
                        maxLines = 1,
                    )
                }
            }
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = null,
                tint = p.subtle,
                modifier = Modifier
                    .padding(start = 5.dp)
                    .size(13.dp),
            )
        }
    }
}

@Composable
private fun SignalSheetCard(content: @Composable () -> Unit) {
    val p = signalPalette()
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Column(content = { content() })
    }
}

@Composable
private fun SignalRowDivider() {
    val p = signalPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(p.lineSoft),
    )
}

@Composable
private fun SignalSettingsRow(
    iconRes: Int,
    tone: SignalTone,
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = signalPalette()
    val base = Modifier
        .fillMaxWidth()
        .heightIn(min = 46.dp)
        .then(
            if (onClick != null) {
                Modifier.clickable(onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(start = 12.dp, end = 12.dp, top = 7.dp, bottom = 7.dp)
    Row(
        modifier = base,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SignalTile(
            iconRes = iconRes,
            tone = tone,
            size = 30.dp,
            corner = 10.dp,
        )
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = signalBodyStyle(13.5.sp, FontWeight.Bold),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value != null) {
            Text(
                value,
                style = signalBodyStyle(12.sp, FontWeight.SemiBold),
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            trailing()
        }
        if (onClick != null) {
            Icon(
                painterResource(appIconRes(R.drawable.ic_arrow_right)),
                contentDescription = null,
                tint = p.subtle,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
