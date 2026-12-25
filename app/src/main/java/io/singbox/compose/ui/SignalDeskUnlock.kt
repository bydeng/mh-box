package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UnlockService
import io.singbox.compose.data.UnlockState
import io.singbox.compose.data.UnlockTestResult
import io.singbox.compose.data.unlockRegionLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SIGNAL_UNLOCK_TIME_FORMATTER =
    DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

@Composable
internal fun SignalUnlockTestBody(
    connection: VpnConnectionState,
    services: List<UnlockService>,
    results: Map<UnlockService, UnlockTestResult>,
    testing: Set<UnlockService>,
    testingAll: Boolean,
    onTestOne: (UnlockService) -> Unit,
    onTestAll: () -> Unit,
    onBack: () -> Unit,
) {
    val p = signalPalette()
    val connected = connection.status == VpnStatus.CONNECTED
    val nodeName = connection.nodeName.withoutNodeFlagEmoji()
    val latencyMs = rememberCurrentNodeLatency(connection.nodeName)
    val okCount = services.count { results[it]?.state == UnlockState.YES }
    val warnCount = services.count {
        val state = results[it]?.state
        state == UnlockState.RISKY || state == UnlockState.SOON
    }
    val badCount = services.count {
        val state = results[it]?.state
        state == UnlockState.NO || state == UnlockState.FAILED
    }
    val totalClassified = okCount + warnCount + badCount

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "signal-unlock-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(9.dp))
                SignalSubHeader(
                    title = "解锁测试",
                    subtitle = "检测当前代理出口",
                    onBack = onBack,
                    actions = {
                        SignalCapsuleButton(
                            text = if (testingAll) "测试中..." else "测试全部",
                            onClick = onTestAll,
                            enabled = connected && !testingAll && testing.isEmpty(),
                            tone = SignalButtonTone.INK,
                            iconRes = if (testingAll) null else R.drawable.ic_speed,
                        )
                    },
                )
                if (!connected) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = p.sandSoft,
                        border = BorderStroke(1.dp, p.sand.copy(alpha = 0.28f)),
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painterResource(appIconRes(R.drawable.ic_globe)),
                                contentDescription = null,
                                tint = p.sandInk,
                                modifier = Modifier.size(17.dp),
                            )
                            Text(
                                "请先连接 VPN，解锁检测只会通过当前代理出口发起请求。",
                                modifier = Modifier.padding(start = 8.dp),
                                style = signalBodyStyle(11.5.sp, FontWeight.Medium),
                                color = p.sandInk,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                SignalUnlockSummary(
                    nodeName = connection.nodeName,
                    latencyMs = latencyMs,
                    okCount = okCount,
                    warnCount = warnCount,
                    badCount = badCount,
                    totalClassified = totalClassified,
                )
                Spacer(Modifier.height(10.dp))
            }
        }

        items(
            items = services.chunked(2),
            key = { row -> "signal-unlock-row-${row.first().id}" },
        ) { row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { service ->
                    SignalUnlockServiceCard(
                        service = service,
                        result = results[service] ?: UnlockTestResult(service),
                        testing = service in testing,
                        canTest = connected && !testingAll,
                        onTest = { onTestOne(service) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        item(key = "signal-unlock-footer") {
            Text(
                "检测结果仅代表当前代理出口；切换节点或配置后请重新检测。",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .padding(top = 2.dp, bottom = 8.dp),
                style = signalBodyStyle(10.5.sp, FontWeight.Medium, 15.sp),
                color = p.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SignalUnlockSummary(
    nodeName: String,
    latencyMs: Int?,
    okCount: Int,
    warnCount: Int,
    badCount: Int,
    totalClassified: Int,
) {
    val p = signalPalette()
    val trimmed = nodeName.withoutNodeFlagEmoji()
    SignalCard(
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(start = 13.dp, end = 13.dp, top = 12.dp, bottom = 11.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            SignalTile(
                iconRes = R.drawable.ic_globe,
                tone = SignalTone.SKY,
                size = 36.dp,
                corner = 12.dp,
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "当前出口",
                    style = signalBodyStyle(10.5.sp, FontWeight.SemiBold),
                    color = p.muted,
                )
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (trimmed.isNotBlank()) {
                        SignalFlag(nodeName, size = 15.dp)
                    }
                    Text(
                        trimmed.ifBlank { "尚未连接节点" },
                        style = signalBodyStyle(14.5.sp, FontWeight.ExtraBold),
                        color = p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (latencyMs != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = p.okSoft,
                    tonalElevation = 0.dp,
                ) {
                    Text(
                        "$latencyMs ms",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = signalMonoStyle(11.sp, FontWeight.Bold),
                        color = p.ok,
                        maxLines = 1,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 11.dp)
                .height(8.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (totalClassified == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(p.line),
                )
            } else {
                if (okCount > 0) {
                    Box(
                        modifier = Modifier
                            .weight(okCount.toFloat())
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.ok),
                    )
                }
                if (warnCount > 0) {
                    Box(
                        modifier = Modifier
                            .weight(warnCount.toFloat())
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.sand),
                    )
                }
                if (badCount > 0) {
                    Box(
                        modifier = Modifier
                            .weight(badCount.toFloat())
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(p.rose),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SignalUnlockLegend(color = p.ok, text = "支持 $okCount 项")
            SignalUnlockLegend(color = p.sand, text = "存疑 $warnCount 项")
            SignalUnlockLegend(color = p.rose, text = "不支持 $badCount 项")
        }
    }
}

@Composable
private fun SignalUnlockLegend(color: Color, text: String) {
    val p = signalPalette()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text,
            style = signalBodyStyle(11.sp, FontWeight.SemiBold),
            color = p.muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun SignalUnlockServiceCard(
    service: UnlockService,
    result: UnlockTestResult,
    testing: Boolean,
    canTest: Boolean,
    onTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = signalPalette()
    val state = if (testing) UnlockState.TESTING else result.state
    val (foreground, background) = signalUnlockToneColors(p, state)
    val regionLabel = unlockRegionLabel(result.region)
    val enabled = canTest && !testing
    Surface(
        onClick = onTest,
        enabled = enabled,
        modifier = modifier.heightIn(min = 88.dp),
        shape = RoundedCornerShape(18.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.lineSoft),
        shadowElevation = 1.dp,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 88.dp)
                .padding(horizontal = 9.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Image(
                    painter = painterResource(appIconRes(unlockServiceIcon(service))),
                    contentDescription = null,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop,
                )
                Text(
                    service.displayName,
                    modifier = Modifier.weight(1f),
                    style = signalBodyStyle(11.5.sp, FontWeight.ExtraBold),
                    color = p.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (testing) {
                    Box(
                        modifier = Modifier.size(17.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = p.skyInk,
                            strokeWidth = 2.dp,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(background),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (state) {
                            UnlockState.YES -> Icon(
                                painterResource(appIconRes(R.drawable.ic_check)),
                                contentDescription = "支持",
                                tint = foreground,
                                modifier = Modifier.size(10.dp),
                            )
                            UnlockState.NO, UnlockState.FAILED -> Icon(
                                painterResource(appIconRes(R.drawable.ic_close)),
                                contentDescription = "不支持",
                                tint = foreground,
                                modifier = Modifier.size(10.dp),
                            )
                            UnlockState.RISKY, UnlockState.SOON, UnlockState.PENDING -> Text(
                                "?",
                                style = signalDisplayStyle(10.5.sp, FontWeight.Bold),
                                color = foreground,
                            )
                            UnlockState.TESTING -> Text(
                                "…",
                                style = signalDisplayStyle(10.5.sp, FontWeight.Bold),
                                color = foreground,
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SignalPill(
                    text = signalUnlockStatusText(state),
                    foreground = foreground,
                    background = background,
                    fontSize = 10.sp,
                    minHeight = 19.dp,
                )
                if (regionLabel.isNotBlank() && !testing && state != UnlockState.PENDING) {
                    SignalPill(
                        text = regionLabel,
                        foreground = p.muted,
                        background = p.surface2,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        minHeight = 19.dp,
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        testing -> "…"
                        result.checkedAt > 0L -> SIGNAL_UNLOCK_TIME_FORMATTER.format(
                            Instant.ofEpochMilli(result.checkedAt),
                        )
                        else -> ""
                    },
                    style = signalMonoStyle(9.sp, FontWeight.Medium, (-0.2).sp),
                    color = p.subtle,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun signalUnlockToneColors(p: SignalPalette, state: UnlockState): Pair<Color, Color> =
    when (state) {
        UnlockState.YES -> p.ok to p.okSoft
        UnlockState.NO, UnlockState.FAILED -> p.roseInk to p.roseSoft
        UnlockState.RISKY, UnlockState.SOON -> p.sandInk to p.sandSoft
        UnlockState.TESTING -> p.skyInk to p.skySoft
        UnlockState.PENDING -> p.muted to p.surface2
    }

private fun signalUnlockStatusText(state: UnlockState): String = when (state) {
    UnlockState.PENDING -> "待检测"
    UnlockState.TESTING -> "检测中"
    UnlockState.YES -> "支持"
    UnlockState.NO -> "不支持"
    UnlockState.RISKY -> "存疑"
    UnlockState.SOON -> "存疑"
    UnlockState.FAILED -> "不支持"
}
