package io.singbox.compose.ui

import androidx.annotation.DrawableRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.core.ServiceController
import io.singbox.compose.R
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.data.TunImplementation
import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    HOME("首页", R.drawable.ic_nav_home),
    NODES("节点", R.drawable.ic_nav_nodes),
    CONNECTIONS("连接", R.drawable.ic_nav_connections),
    ROUTING("分流", R.drawable.ic_nav_routing),
    SETTINGS("设置", R.drawable.ic_nav_settings),
}

@Composable
fun SingBoxApp(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    actions: AppUiActions,
    openNodesRequested: Boolean,
    onOpenNodesHandled: () -> Unit,
) {
    var tab by remember { mutableStateOf(AppTab.HOME) }
    val tabHistory = remember { mutableStateListOf<AppTab>() }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val semantic = AppSemanticColors
    val context = LocalContext.current

    fun navigateTo(target: AppTab) {
        if (target == tab) return
        if (target == AppTab.HOME) {
            tabHistory.clear()
        } else {
            tabHistory.add(tab)
        }
        tab = target
    }

    BackHandler(enabled = tab != AppTab.HOME) {
        tab = tabHistory.removeLastOrNull() ?: AppTab.HOME
    }

    LaunchedEffect(openNodesRequested) {
        if (openNodesRequested) {
            navigateTo(AppTab.NODES)
            onOpenNodesHandled()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        semantic.sage.copy(alpha = 0.10f),
                        Color.Transparent,
                    ),
                    radius = 1100f,
                ),
            )
            .background(MaterialTheme.colorScheme.background),
    ) {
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
                        AppTab.HOME -> HomeScreen(
                            snapshot = snapshot,
                            connection = connection,
                            onToggleConnection = {
                                if (connection.status == VpnStatus.CONNECTED ||
                                    connection.status == VpnStatus.CONNECTING
                                ) {
                                    ServiceController.stop(context)
                                } else if (snapshot.selectedMihomoProfile == null) {
                                    scope.launch {
                                        snackbar.showSnackbar("请先导入并启用一个 mihomo 配置")
                                    }
                                    navigateTo(AppTab.NODES)
                                } else {
                                    actions.onStartConnection()
                                }
                            },
                            onOpenNodes = { navigateTo(AppTab.NODES) },
                            onOpenRouting = { navigateTo(AppTab.ROUTING) },
                            onSelectProfile = actions.onSelectProfile,
                            onFavorite = actions.onFavorite,
                            onUpdateAllSubscriptions = actions.onUpdateAllSubscriptions,
                        )
                        AppTab.NODES -> NodesScreen(
                            snapshot = snapshot,
                            externalProfiles = {
                                ExternalMihomoProfilesCard(snapshot, actions)
                            },
                            onSelect = actions.onSelectProfile,
                            onDelete = actions.onDeleteProfile,
                            onLatencies = actions.onLatencies,
                            onFavorite = actions.onFavorite,
                            onSort = actions.onNodeSort,
                            onImport = actions.onImport,
                            onUpdateSubscription = actions.onUpdateSubscription,
                            onRequestLatencyTest = actions.onRequestLatencyTest,
                        )
                        AppTab.CONNECTIONS -> ConnectionsScreen(
                            connection = connection,
                            customRules = snapshot.customRules,
                            onDisconnectAll = actions.onCloseAllConnections,
                        )
                        AppTab.ROUTING -> RoutingScreen(
                            snapshot = snapshot,
                            onMode = actions.onRoutingMode,
                            onBypassLan = actions.onBypassLan,
                            onBlockQuic = actions.onBlockQuic,
                            onBlockAds = actions.onBlockAds,
                            onGooglePlay = actions.onGooglePlay,
                            onChinaDomains = actions.onChinaDomains,
                            onChinaIp = actions.onChinaIp,
                            onAddCustomRule = actions.onAddCustomRule,
                            onUpdateCustomRules = actions.onUpdateCustomRules,
                            onDeleteCustomRule = actions.onDeleteCustomRule,
                            onToggleCustomRule = actions.onToggleCustomRule,
                        )
                        AppTab.SETTINGS -> SettingsScreen(
                            snapshot = snapshot,
                            onTheme = actions.onTheme,
                            onSwitchToFlClash = {
                                actions.onStyleMode(io.singbox.compose.ui.flclash.UiStyleMode.FLCLASH)
                            },
                            onAppProxy = actions.onAppProxy,
                            onConfirmAppListAccess = actions.onConfirmAppListAccess,
                            onBlockedWifi = actions.onBlockedWifi,
                            onDnsSettings = actions.onDnsSettings,
                            onDnsOverrideEnabled = actions.onDnsOverrideEnabled,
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
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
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

@Composable
private fun BottomBar(
    selected: AppTab,
    onSelect: (AppTab) -> Unit,
) {
    val activeOutline = AppSemanticColors.sage
    val motion = rememberInfiniteTransition(label = "bottomNavSelection")
    val activeBreath = motion.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "activeTabBreath",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 17.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(25.dp),
            shadowElevation = 12.dp,
            tonalElevation = 0.dp,
            border = BorderStroke(
                1.dp,
                AppSemanticColors.line.copy(
                    alpha = if (LocalIsDarkTheme.current) 0.75f else 0.45f,
                ),
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(5.dp),
            ) {
                AppTab.entries.forEach { tab ->
                    val active = tab == selected
                    val container by animateColorAsState(
                        if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        animationSpec = tween(220),
                        label = "bottom nav selection",
                    )
                    val labelColor by animateColorAsState(
                        if (active) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            AppSemanticColors.subtle
                        },
                        animationSpec = tween(220),
                        label = "bottom nav label color",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(19.dp))
                            .background(container)
                            .then(
                                if (active) {
                                    Modifier.drawBehind {
                                        drawRoundRect(
                                            color = activeOutline.copy(
                                                alpha = 0.08f + activeBreath.value * 0.14f,
                                            ),
                                            cornerRadius = CornerRadius(19.dp.toPx(), 19.dp.toPx()),
                                            style = Stroke(width = 1.dp.toPx()),
                                        )
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelect(tab) }
                            .padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = labelColor,
                            modifier = Modifier
                                .size(21.dp)
                                .alpha(if (active) 1f else 0.82f),
                        )
                        Spacer(Modifier.size(3.dp))
                        Text(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = labelColor,
                        )
                    }
                }
            }
        }
    }
}
