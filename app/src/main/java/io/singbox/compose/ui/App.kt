package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.core.ServiceController
import io.singbox.compose.core.ControllerConsumer
import io.singbox.compose.core.ControllerPolling
import io.singbox.compose.R
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.TunImplementation
import io.singbox.compose.ui.design.AppControlSizes
import io.singbox.compose.ui.design.AppRadii
import io.singbox.compose.ui.design.AppSpacing
import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    HOME("首页", R.drawable.ic_nav_home),
    CONNECTIONS("连接", R.drawable.ic_nav_connections),
    ROUTING("代理", R.drawable.ic_nav_routing),
    SETTINGS("设置", R.drawable.ic_nav_settings),
}

@Composable
fun SingBoxApp(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    actions: AppUiActions,
) {
    if (!snapshot.initialized) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        )
        return
    }
    var tab by remember { mutableStateOf(AppTab.HOME) }
    var fullConfigImportRequest by remember { mutableIntStateOf(0) }
    var showConfigManager by remember { mutableStateOf(false) }
    var showUnlockTest by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    val tabHistory = remember { mutableStateListOf<AppTab>() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val semantic = AppSemanticColors
    val context = LocalContext.current
    val themeStyle = LocalAppThemeStyle.current
    val signalStyle = themeStyle == AppThemeStyle.SIGNAL_DESK
    val obsidianStyle = themeStyle == AppThemeStyle.OBSIDIAN_GLASS
    val skyStyle = themeStyle == AppThemeStyle.SKY_LAVENDER

    LaunchedEffect(snapshot.dataRecoveryMessage) {
        snapshot.dataRecoveryMessage?.takeIf(String::isNotBlank)?.let { message ->
            snackbar.showSnackbar("数据恢复：$message")
        }
    }

    fun navigateTo(target: AppTab) {
        if (target == tab) return
        if (target == AppTab.HOME) {
            tabHistory.clear()
            showConfigManager = false
            showUnlockTest = false
            showRules = false
        } else {
            tabHistory.add(tab)
        }
        tab = target
    }

    DisposableEffect(tab, showConfigManager) {
        val consumer = when (tab) {
            AppTab.HOME ->
                if (showConfigManager) ControllerConsumer.PROXY_GROUPS else ControllerConsumer.TRAFFIC
            AppTab.CONNECTIONS -> ControllerConsumer.CONNECTIONS
            AppTab.ROUTING -> ControllerConsumer.PROXY_GROUPS
            AppTab.SETTINGS -> null
        }
        if (consumer != null) ControllerPolling.setActive(consumer, true)
        onDispose {
            if (consumer != null) ControllerPolling.setActive(consumer, false)
        }
    }

    BackHandler(
        enabled = tab == AppTab.HOME &&
            (showConfigManager || showUnlockTest || showRules),
    ) {
        showConfigManager = false
        showUnlockTest = false
        showRules = false
    }
    BackHandler(enabled = tab != AppTab.HOME) {
        tab = tabHistory.removeLastOrNull() ?: AppTab.HOME
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                when {
                    signalStyle || obsidianStyle || skyStyle -> Modifier.background(MaterialTheme.colorScheme.background)
                    else -> Modifier
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    semantic.sage.copy(alpha = 0.10f),
                                    Color.Transparent,
                                ),
                                radius = 1100f,
                            ),
                        )
                        .background(MaterialTheme.colorScheme.background)
                },
            ),
    ) {
        if (signalStyle) {
            SignalGridBackdrop(modifier = Modifier.matchParentSize())
        } else if (obsidianStyle) {
            ObsidianGlassBackdrop(modifier = Modifier.matchParentSize())
        } else if (skyStyle) {
            SkyLavenderBackdrop(modifier = Modifier.matchParentSize())
        }
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                Column {
                    RestartConnectionBanner(
                        visible = snapshot.restartRequired &&
                            (connection.status == VpnStatus.CONNECTED ||
                                connection.status == VpnStatus.CONNECTING),
                        onRestart = actions.onRestartConnection,
                    )
                    BottomBar(
                        selected = tab,
                        onSelect = ::navigateTo,
                    )
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding())
                    .statusBarsPadding(),
            ) {
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                        (
                            fadeIn(tween(180)) +
                                slideInHorizontally(tween(260)) { it / 14 * direction }
                            ) togetherWith (
                            fadeOut(tween(140)) +
                                slideOutHorizontally(tween(220)) { -it / 14 * direction }
                            )
                    },
                    label = "tab transition",
                ) { currentTab ->
                    when (currentTab) {
                        AppTab.HOME -> when {
                            showConfigManager -> {
                                ConfigurationManagerScreen(
                                    snapshot = snapshot,
                                    actions = actions,
                                    onBack = { showConfigManager = false },
                                    openImportRequest = fullConfigImportRequest,
                                )
                            }
                            showUnlockTest -> {
                                UnlockTestScreen(
                                    connection = connection,
                                    onBack = { showUnlockTest = false },
                                )
                            }
                            showRules -> {
                                RulesScreen(
                                    connection = connection,
                                    onBack = { showRules = false },
                                )
                            }
                            else -> {
                                HomeScreen(
                                    snapshot = snapshot,
                                    connection = connection,
                                    onToggleConnection = {
                                        if (connection.status == VpnStatus.CONNECTED ||
                                            connection.status == VpnStatus.CONNECTING
                                        ) {
                                            actions.onStopConnection()
                                        } else if (snapshot.selectedMihomoProfile == null) {
                                            scope.launch {
                                                snackbar.showSnackbar("请先导入并启用一个 mihomo 配置")
                                            }
                                            showUnlockTest = false
                                            showRules = false
                                            showConfigManager = true
                                            fullConfigImportRequest++
                                        } else {
                                            actions.onStartConnection()
                                        }
                                    },
                                    onImportConfig = {
                                        showUnlockTest = false
                                        showRules = false
                                        showConfigManager = true
                                        fullConfigImportRequest++
                                    },
                                    onOpenConfig = {
                                        showUnlockTest = false
                                        showRules = false
                                        showConfigManager = true
                                    },
                                    onOpenUnlockTest = {
                                        showConfigManager = false
                                        showRules = false
                                        showUnlockTest = true
                                    },
                                    onOpenRules = {
                                        showConfigManager = false
                                        showUnlockTest = false
                                        showRules = true
                                    },
                                    onRestartConnection = actions.onRestartConnection,
                                )
                            }
                        }
                        AppTab.CONNECTIONS -> ConnectionsScreen(
                            connection = connection,
                            customRules = snapshot.customRules,
                            onDisconnectAll = actions.onCloseAllConnections,
                        )
                        AppTab.ROUTING -> RoutingScreen(
                            snapshot = snapshot,
                            onSelectProxy = { group, proxy ->
                                ServiceController.selectProxy(context, group, proxy)
                            },
                            onTestGroup = { group ->
                                ServiceController.testProxyGroup(context, group)
                            },
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            snapshot = snapshot,
                            onTheme = actions.onTheme,
                            onThemeStyle = actions.onThemeStyle,
                            onAppProxy = actions.onAppProxy,
                            onConfirmAppListAccess = actions.onConfirmAppListAccess,
                            onBlockedWifi = actions.onBlockedWifi,
                            onDnsSettings = actions.onDnsSettings,
                            onDnsOverride = actions.onDnsOverride,
                            onRuntimeMode = actions.onRuntimeMode,
                            onTunMode = actions.onTunMode,
                            onIpv6 = actions.onIpv6,
                            onAllowLan = actions.onAllowLan,
                            onProxyPort = actions.onProxyPort,
                            onClearCache = actions.onClearCache,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestartConnectionBanner(
    visible: Boolean,
    onRestart: () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + expandVertically(tween(220)),
        exit = fadeOut(tween(140)) + shrinkVertically(tween(180)),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.BannerHorizontal,
                    vertical = AppSpacing.Xs,
                ),
        ) {
            val stacked = shouldStackInlineActions(
                availableWidth = maxWidth,
                fontScale = LocalDensity.current.fontScale,
                minInlineWidth = 240.dp,
            )
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(AppRadii.CardLarge),
                border = BorderStroke(
                    AppDimens.BorderWidth,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                ),
            ) {
                if (stacked) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppSpacing.BannerInnerHorizontal,
                                vertical = AppSpacing.BannerInnerVertical,
                            ),
                    ) {
                        RestartConnectionBannerText()
                        Spacer(Modifier.height(AppSpacing.Sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            HeaderCapsuleButton(
                                text = "立即重启",
                                onClick = onRestart,
                                primary = true,
                                iconRes = R.drawable.ic_restart,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = AppSpacing.BannerInnerHorizontal,
                                vertical = AppSpacing.BannerInnerVertical,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RestartConnectionBannerText(modifier = Modifier.weight(1f))
                        HeaderCapsuleButton(
                            text = "立即重启",
                            onClick = onRestart,
                            primary = true,
                            iconRes = R.drawable.ic_restart,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RestartConnectionBannerText(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            "网络设置已修改",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
            "需要重启连接后生效",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
        )
    }
}

@Composable
private fun BottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    if (LocalAppThemeStyle.current == AppThemeStyle.OBSIDIAN_GLASS) {
        ObsidianBottomNavBar(
            labels = AppTab.entries.map { it.label to it.iconRes },
            selectedIndex = selected.ordinal,
            onSelectIndex = { index -> onSelect(AppTab.entries[index]) },
        )
        return
    }
    if (LocalAppThemeStyle.current == AppThemeStyle.SKY_LAVENDER) {
        SkyBottomNavBar(
            labels = AppTab.entries.map { it.label to it.iconRes },
            selectedIndex = selected.ordinal,
            onSelectIndex = { index -> onSelect(AppTab.entries[index]) },
        )
        return
    }
    val signalStyle = LocalAppThemeStyle.current == AppThemeStyle.SIGNAL_DESK
    val dark = LocalIsDarkTheme.current
    val activeOutline = AppSemanticColors.sage
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(
                horizontal = if (signalStyle) 14.dp else AppSpacing.BottomBarHorizontal,
                vertical = AppSpacing.BottomBarVertical,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (signalStyle) 62.dp else AppControlSizes.BottomBarMinHeight),
            color = if (signalStyle) {
                if (dark) Color(0xFF13241E) else Color(0xFF0D1F1A)
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)
            },
            shape = RoundedCornerShape(if (signalStyle) 24.dp else AppRadii.BottomBar),
            shadowElevation = 12.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(
                AppDimens.BorderWidth,
                if (signalStyle) {
                    Color.White.copy(alpha = 0.06f)
                } else {
                    AppSemanticColors.line.copy(
                        alpha = if (dark) 0.75f else 0.45f,
                    )
                },
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (signalStyle) 6.dp else AppSpacing.BottomBarInset),
            ) {
                AppTab.entries.forEach { tab ->
                    val active = tab == selected
                    val container by animateColorAsState(
                        if (active) {
                            if (signalStyle) Color(0xFFD9F36A) else MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(220),
                        label = "bottom nav selection",
                    )
                    val labelColor by animateColorAsState(
                        when {
                            active && signalStyle -> Color(0xFF13260F)
                            active -> MaterialTheme.colorScheme.onPrimaryContainer
                            signalStyle -> Color.White.copy(alpha = 0.62f)
                            else -> AppSemanticColors.subtle
                        },
                        animationSpec = tween(220),
                        label = "bottom nav label color",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = if (signalStyle) 50.dp else AppControlSizes.BottomBarItemMinHeight)
                            .clip(RoundedCornerShape(if (signalStyle) 19.dp else AppRadii.BottomBarItem))
                            .background(container)
                            .then(
                                if (active && !signalStyle) {
                                    Modifier.drawBehind {
                                        drawRoundRect(
                                            color = activeOutline.copy(alpha = 0.14f),
                                            cornerRadius = CornerRadius(
                                                AppRadii.BottomBarItem.toPx(),
                                                AppRadii.BottomBarItem.toPx(),
                                            ),
                                            style = Stroke(width = AppDimens.BorderWidth.toPx()),
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelect(tab) }
                            .padding(vertical = if (signalStyle) 5.dp else AppSpacing.BottomBarItemVertical),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painterResource(appIconRes(tab.iconRes)),
                            contentDescription = tab.label,
                            tint = labelColor,
                            modifier = Modifier
                                .size(if (signalStyle) 19.dp else 21.dp)
                                .alpha(if (active) 1f else 0.82f),
                        )
                        Spacer(Modifier.size(3.dp))
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = labelColor,
                        )
                    }
                }
            }
        }
    }
}
