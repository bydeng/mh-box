package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation
import io.singbox.compose.data.UiSnapshot

@Composable
internal fun ObsidianSettingsContent(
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
    val p = obsidianPalette()
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 28.dp),
    ) {
        Spacer(Modifier.height(9.dp))
        ObsidianTabHeader(
            title = "设置",
            subtitle = "连接方式、隐私与外观",
        )
        Spacer(Modifier.height(10.dp))

        ObsidianGlassCard(
            shape = RoundedCornerShape(22.dp),
            onClick = onOpenAbout,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ObsidianBrandMark(size = 42.dp, corner = 14.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 11.dp),
                ) {
                    Text(
                        "MHX-BOX",
                        style = obsidianBodyStyle(16.sp, FontWeight.ExtraBold),
                        color = p.ink,
                    )
                    Text(
                        "v$appVersion · mihomo ${formatKernelVersion(coreVersion())}",
                        modifier = Modifier.padding(top = 3.dp),
                        style = obsidianMonoStyle(10.5.sp, FontWeight.Medium),
                        color = p.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                ObsidianPillButton(
                    text = "检查更新",
                    onClick = onOpenUpdate,
                )
            }
        }

        ObsidianSectionHeader("连接方式")
        ObsidianGlassCard(shape = RoundedCornerShape(20.dp)) {
            ObsidianSettingRow(
                iconRes = R.drawable.ic_app_proxy,
                iconBg = p.mintSoft,
                iconTint = p.mint,
                title = "运行模式",
                value = if (snapshot.settings.runtimeMode == RuntimeMode.VPN) "VPN" else "仅代理",
                onClick = onOpenRuntime,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_direct,
                iconBg = p.cyanSoft,
                iconTint = p.cyan,
                title = "代理端口",
                value = snapshot.settings.proxyPort.toString(),
                onClick = onOpenProxyPort,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_nav_routing,
                iconBg = p.amberSoft,
                iconTint = p.amber,
                title = "TUN 模式",
                value = when (snapshot.settings.tunImplementation) {
                    TunImplementation.GVISOR -> "gVisor"
                    TunImplementation.SYSTEM -> "System"
                    TunImplementation.MIXED -> "Mixed"
                    TunImplementation.MIPS -> "MIPS"
                },
                onClick = onOpenTun,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_globe,
                iconBg = p.mintSoft,
                iconTint = p.mint,
                title = "IPv6",
                trailing = {
                    ObsidianToggle(
                        checked = snapshot.settings.ipv6Enabled,
                        onCheckedChange = onIpv6,
                    )
                },
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_network,
                iconBg = p.cyanSoft,
                iconTint = p.cyan,
                title = "允许局域网访问",
                trailing = {
                    ObsidianToggle(
                        checked = snapshot.settings.allowLan,
                        onCheckedChange = { enabled ->
                            if (enabled) onOpenLanWarning() else onAllowLan(false)
                        },
                    )
                },
            )
        }

        ObsidianSectionHeader("网络与隐私")
        ObsidianGlassCard(shape = RoundedCornerShape(20.dp)) {
            ObsidianSettingRow(
                iconRes = R.drawable.ic_app_proxy,
                iconBg = p.cyanSoft,
                iconTint = p.cyan,
                title = "应用代理",
                value = appProxySummary(snapshot),
                onClick = onOpenApps,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_block,
                iconBg = p.roseSoft,
                iconTint = p.rose,
                title = "Wi-Fi 自动断开",
                value = if (snapshot.settings.blockedWifiSsids.isEmpty()) {
                    "未设置"
                } else {
                    "已设置 ${snapshot.settings.blockedWifiSsids.size} 个"
                },
                onClick = onOpenWifi,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_ip,
                iconBg = p.amberSoft,
                iconTint = p.amber,
                title = "DNS",
                value = dnsCompactSummary(snapshot),
                onClick = onOpenDns,
            )
            ObsidianRowDivider()
            ObsidianSettingRow(
                iconRes = R.drawable.ic_cache,
                iconBg = p.roseSoft,
                iconTint = p.rose,
                title = "清理缓存",
                value = "DNS 与 FakeIP",
                onClick = onOpenClearCache,
            )
        }

        ObsidianSectionHeader("外观")
        ObsidianThemeStyleSeg(
            selected = snapshot.settings.themeStyle,
            onSelected = onThemeStyle,
        )
        Spacer(Modifier.height(8.dp))
        ObsidianThemeModeSeg(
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
                style = obsidianMonoStyle(10.sp, FontWeight.Medium),
                color = p.subtle,
            )
        }
    }
}

@Composable
private fun ObsidianSectionHeader(title: String) {
    val p = obsidianPalette()
    Text(
        title,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 7.dp),
        style = obsidianBodyStyle(12.sp, FontWeight.Bold),
        color = p.muted,
    )
}

@Composable
private fun ObsidianRowDivider() {
    val p = obsidianPalette()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(p.border),
    )
}

@Composable
private fun ObsidianSettingRow(
    @DrawableRes iconRes: Int,
    iconBg: Color,
    iconTint: Color,
    title: String,
    value: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val p = obsidianPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = obsidianBodyStyle(13.5.sp, FontWeight.SemiBold),
            color = p.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (value != null) {
            Text(
                value,
                style = obsidianBodyStyle(12.sp, FontWeight.Medium),
                color = p.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) trailing()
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
