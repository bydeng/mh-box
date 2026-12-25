package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UnlockService
import io.singbox.compose.data.UnlockState
import io.singbox.compose.data.UnlockTestResult
import io.singbox.compose.data.UnlockTestService
import io.singbox.compose.data.UnlockTestStore
import io.singbox.compose.data.unlockRegionLabel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

private val UNLOCK_TIME_FORMATTER =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
        .withZone(ZoneId.systemDefault())

private val UnlockSuccessBorderLight = Color(0xFF2E7A54)
private val UnlockSuccessBorderDark = Color(0xFF7BC69D)
private val UnlockFailureBorderLight = Color(0xFFA94747)
private val UnlockFailureBorderDark = Color(0xFFF08C8C)

@Composable
fun UnlockTestScreen(
    connection: VpnConnectionState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val store = remember(context) { UnlockTestStore(context) }
    val scope = rememberCoroutineScope()
    val services = remember {
        UnlockService.entries.sortedBy { it.displayName.lowercase(Locale.ROOT) }
    }
    var results by remember { mutableStateOf(store.load()) }
    var testing by remember { mutableStateOf(emptySet<UnlockService>()) }
    var testingAll by remember { mutableStateOf(false) }
    val connected = connection.status == VpnStatus.CONNECTED
    val semantic = AppSemanticColors

    fun applyResult(result: UnlockTestResult) {
        val updated = results + (result.service to result)
        results = updated
        store.save(updated)
        testing = testing - result.service
    }

    fun checkOne(service: UnlockService) {
        if (!connected || testingAll || service in testing) return
        testing = testing + service
        scope.launch {
            try {
                applyResult(UnlockTestService.check(service))
            } finally {
                testing = testing - service
            }
        }
    }

    fun checkAll() {
        if (!connected || testingAll || testing.isNotEmpty()) return
        testingAll = true
        testing = services.toSet()
        scope.launch {
            try {
                UnlockTestService.checkAll(::applyResult)
            } finally {
                testing = emptySet()
                testingAll = false
            }
        }
    }

    if (LocalAppThemeStyle.current == io.singbox.compose.data.AppThemeStyle.SIGNAL_DESK) {
        SignalUnlockTestBody(
            connection = connection,
            services = services,
            results = results,
            testing = testing,
            testingAll = testingAll,
            onTestOne = { checkOne(it) },
            onTestAll = { checkAll() },
            onBack = onBack,
        )
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "unlock-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppDimens.ScreenHorizontal),
            ) {
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HeaderIconButton(
                        onClick = onBack,
                        iconRes = R.drawable.ic_arrow_back,
                        contentDescription = "返回首页",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 9.dp),
                    ) {
                        Text(
                            "解锁测试",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            "检测当前出口支持情况",
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.muted,
                        )
                    }
                    HeaderCapsuleButton(
                        text = if (testingAll) "测试中..." else "测试全部",
                        onClick = ::checkAll,
                        enabled = connected && !testingAll && testing.isEmpty(),
                        primary = true,
                        iconRes = if (testingAll) null else R.drawable.ic_speed,
                    )
                }
                if (!connected) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(AppDimens.CardCorner),
                        color = semantic.sandSoft.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, semantic.sand.copy(alpha = 0.28f)),
                        tonalElevation = 0.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                painterResource(appIconRes(R.drawable.ic_globe)),
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = semantic.sand,
                            )
                            Text(
                                "请先连接 VPN，解锁检测只会通过当前代理出口发起请求。",
                                modifier = Modifier.padding(start = 8.dp),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        items(
            items = services,
            key = { it.id },
            contentType = { "unlock-service" },
        ) { service ->
            UnlockServiceCard(
                service = service,
                result = results[service] ?: UnlockTestResult(service),
                testing = service in testing,
                canTest = connected && !testingAll,
                onTest = { checkOne(service) },
            )
        }

        item(key = "unlock-footer") {
            Text(
                "检测结果仅代表当前代理出口；切换节点或配置后请重新检测。",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .padding(top = 4.dp, bottom = 8.dp),
                style = MaterialTheme.typography.labelSmall.copy(
                    lineHeight = 15.sp,
                ),
                color = semantic.muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnlockServiceCard(
    service: UnlockService,
    result: UnlockTestResult,
    testing: Boolean,
    canTest: Boolean,
    onTest: () -> Unit,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(AppDimens.CardCorner)
    val tone = unlockTone(result.state, testing, semantic)
    val resultBorderColor = unlockResultBorderColor(result.state, testing, dark)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.ScreenHorizontal)
            .padding(bottom = AppDimens.ListSpacing),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = AppDimens.CardElevation,
        border = BorderStroke(
            width = if (resultBorderColor != null) 1.5.dp else AppDimens.BorderWidth,
            color = resultBorderColor ?: AppSemanticColors.cardBorder(dark),
        ),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Image(
                        painter = painterResource(appIconRes(unlockServiceIcon(service))),
                        contentDescription = null,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Text(
                        service.displayName,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                        ),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(
                        onClick = onTest,
                        enabled = canTest && !testing,
                    ) {
                        if (testing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(17.dp),
                                color = semantic.blue,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painterResource(appIconRes(R.drawable.ic_restart)),
                                contentDescription = "测试 ${service.displayName}",
                                modifier = Modifier.size(18.dp),
                                tint = if (canTest) {
                                    semantic.blue
                                } else {
                                    semantic.subtle.copy(alpha = 0.5f)
                                },
                            )
                        }
                    }
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    UnlockStatusChip(
                        text = unlockStatusText(result, testing),
                        tone = tone,
                        state = if (testing) UnlockState.TESTING else result.state,
                    )
                    val regionLabel = unlockRegionLabel(result.region)
                    if (regionLabel.isNotBlank() && !testing) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            tonalElevation = 0.dp,
                        ) {
                            Text(
                                regionLabel,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                CompactDivider()
                Text(
                    if (testing) "正在检测..." else formatUnlockTime(result.checkedAt),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp, bottom = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = AppTextSizes.ItemMeta,
                        lineHeight = AppTextSizes.ItemMetaLine,
                    ),
                    color = semantic.muted,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@DrawableRes
internal fun unlockServiceIcon(service: UnlockService): Int = when (service) {
    UnlockService.BILIBILI_MAINLAND,
    UnlockService.BILIBILI_HK_MC_TW -> R.drawable.ic_service_bilibili
    UnlockService.CHATGPT_WEB -> R.drawable.ic_service_chatgpt
    UnlockService.CLAUDE -> R.drawable.ic_service_claude
    UnlockService.GEMINI -> R.drawable.ic_service_gemini
    UnlockService.MUSE_AI -> R.drawable.ic_service_muse_ai
    UnlockService.YOUTUBE_PREMIUM -> R.drawable.ic_service_youtube
    UnlockService.BAHAMUT_ANIME -> R.drawable.ic_service_bahamut
    UnlockService.NETFLIX -> R.drawable.ic_service_netflix
    UnlockService.DISNEY_PLUS -> R.drawable.ic_service_disney_plus
    UnlockService.PRIME_VIDEO -> R.drawable.ic_service_prime_video
    UnlockService.SPOTIFY -> R.drawable.ic_service_spotify
    UnlockService.TIKTOK -> R.drawable.ic_service_tiktok
}

internal fun unlockResultBorderColor(
    state: UnlockState,
    testing: Boolean,
    dark: Boolean,
): Color? {
    if (testing) return null
    return when (state) {
        UnlockState.YES -> if (dark) UnlockSuccessBorderDark else UnlockSuccessBorderLight
        UnlockState.NO, UnlockState.FAILED ->
            if (dark) UnlockFailureBorderDark else UnlockFailureBorderLight
        UnlockState.PENDING,
        UnlockState.TESTING,
        UnlockState.RISKY,
        UnlockState.SOON -> null
    }
}

@Composable
private fun UnlockStatusChip(
    text: String,
    tone: Color,
    state: UnlockState,
    modifier: Modifier = Modifier,
) {
    val iconRes = when (state) {
        UnlockState.YES -> R.drawable.ic_check
        UnlockState.NO, UnlockState.FAILED -> R.drawable.ic_close
        UnlockState.RISKY, UnlockState.PENDING -> R.drawable.ic_globe
        UnlockState.SOON, UnlockState.TESTING -> R.drawable.ic_restart
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = tone.copy(alpha = 0.13f),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                painterResource(appIconRes(iconRes)),
                contentDescription = null,
                modifier = Modifier.size(11.dp),
                tint = tone,
            )
            Text(
                text,
                style = MaterialTheme.typography.labelSmall,
                color = tone,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun unlockTone(
    state: UnlockState,
    testing: Boolean,
    semantic: io.singbox.compose.ui.SemanticColors,
): Color {
    if (testing) return semantic.blue
    return when (state) {
        UnlockState.YES -> semantic.sage
        UnlockState.NO, UnlockState.FAILED -> semantic.rose
        UnlockState.RISKY, UnlockState.SOON -> semantic.sand
        UnlockState.PENDING, UnlockState.TESTING -> semantic.subtle
    }
}

private fun unlockStatusText(
    result: UnlockTestResult,
    testing: Boolean,
): String {
    if (testing) return "检测中..."
    return when (result.state) {
        UnlockState.PENDING -> "待检测"
        UnlockState.TESTING -> "检测中..."
        UnlockState.YES -> "支持"
        UnlockState.NO -> result.note
            ?.takeIf(String::isNotBlank)
            ?.let { "不支持（$it）" }
            ?: "不支持"
        UnlockState.RISKY -> result.note
            ?.takeIf(String::isNotBlank)
            ?.let { "存疑 · $it" }
            ?: "存疑"
        UnlockState.SOON -> "即将上线"
        UnlockState.FAILED -> result.note
            ?.takeIf(String::isNotBlank)
            ?.let { "测试失败（$it）" }
            ?: "测试失败"
    }
}

private fun formatUnlockTime(timestamp: Long): String {
    if (timestamp <= 0L) return "-- --"
    return UNLOCK_TIME_FORMATTER.format(Instant.ofEpochMilli(timestamp))
}
