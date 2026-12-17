package io.singbox.compose.ui.flclash

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.core.ServiceController
import io.singbox.compose.core.VpnConnectionState
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.UiSnapshot
import io.singbox.compose.ui.AppUiActions
import kotlinx.coroutines.launch

typealias FlClashCallbacks = AppUiActions

private enum class FlClashTab(
    val label: String,
    @DrawableRes val iconRes: Int,
) {
    DASHBOARD("仪表盘", R.drawable.ic_nav_home),
    PROXIES("代理", R.drawable.ic_nav_nodes),
    CONNECTIONS("连接", R.drawable.ic_nav_connections),
    PROFILES("配置", R.drawable.ic_nav_routing),
    SETTINGS("设置", R.drawable.ic_nav_settings),
}

private enum class FlClashDetail {
    NONE,
    RULE_EDITOR,
    IMPORT,
}

@Composable
fun FlClashMainScreen(
    snapshot: UiSnapshot,
    connection: VpnConnectionState,
    actions: AppUiActions,
) {
    var tab by rememberSaveable { mutableStateOf(FlClashTab.DASHBOARD) }
    var detail by rememberSaveable { mutableStateOf(FlClashDetail.NONE) }
    var editingRuleId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun toggleConnectionFromUi() {
        if (connection.status == VpnStatus.CONNECTED ||
            connection.status == VpnStatus.CONNECTING
        ) {
            ServiceController.stop(context)
        } else if (snapshot.selectedMihomoProfile == null) {
            scope.launch {
                snackbar.showSnackbar("请先导入并启用一个 mihomo 配置")
            }
            tab = FlClashTab.PROXIES
        } else {
            actions.onStartConnection()
        }
    }
    BackHandler(
        enabled = detail == FlClashDetail.IMPORT ||
            (detail == FlClashDetail.NONE && tab != FlClashTab.DASHBOARD),
    ) {
        if (detail != FlClashDetail.NONE) {
            detail = FlClashDetail.NONE
            editingRuleId = null
        } else {
            tab = FlClashTab.DASHBOARD
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (detail == FlClashDetail.NONE) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp,
                ) {
                    FlClashTab.entries.forEach { item ->
                        val selected = item == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { tab = item },
                            icon = {
                                Icon(
                                    painterResource(item.iconRes),
                                    contentDescription = item.label,
                                )
                            },
                            label = { Text(item.label, fontSize = 11.sp) },
                            alwaysShowLabel = true,
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (detail == FlClashDetail.NONE && tab == FlClashTab.DASHBOARD) {
                FlClashConnectButton(
                    status = connection.status,
                    onClick = ::toggleConnectionFromUi,
                )
            }
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (detail) {
                FlClashDetail.RULE_EDITOR -> {
                    val existing = editingRuleId?.let { id ->
                        snapshot.customRules.firstOrNull { it.id == id }
                    }
                    FlClashRuleEditorPage(
                        snapshot = snapshot,
                        existing = existing,
                        onBack = {
                            detail = FlClashDetail.NONE
                            editingRuleId = null
                        },
                        onSaved = { rule ->
                            if (existing == null) {
                                actions.onAddCustomRule(rule)
                            } else {
                                actions.onUpdateCustomRules(listOf(rule))
                            }
                            detail = FlClashDetail.NONE
                            editingRuleId = null
                        },
                        onDelete = existing?.let { rule ->
                            {
                                actions.onDeleteCustomRule(rule.id)
                                detail = FlClashDetail.NONE
                                editingRuleId = null
                            }
                        },
                    )
                }
                FlClashDetail.IMPORT -> FlClashImportDialog(
                    onDismiss = { detail = FlClashDetail.NONE },
                    onImport = { profiles, subscription ->
                        actions.onImport(profiles, subscription)
                        detail = FlClashDetail.NONE
                    },
                )
                FlClashDetail.NONE -> when (tab) {
                    FlClashTab.DASHBOARD -> FlClashDashboard(
                        snapshot = snapshot,
                        connection = connection,
                        callbacks = actions,
                        onOpenProxies = { tab = FlClashTab.PROXIES },
                    )
                    FlClashTab.PROXIES -> FlClashProxiesScreen(
                        snapshot = snapshot,
                        callbacks = actions,
                        onImport = { detail = FlClashDetail.IMPORT },
                    )
                    FlClashTab.CONNECTIONS -> FlClashConnectionsScreen(
                        connection = connection,
                        customRules = snapshot.customRules,
                        onDisconnectAll = actions.onCloseAllConnections,
                    )
                    FlClashTab.PROFILES -> FlClashProfilesScreen(
                        snapshot = snapshot,
                        callbacks = actions,
                        onOpenRuleEditor = { ruleId ->
                            editingRuleId = ruleId
                            detail = FlClashDetail.RULE_EDITOR
                        },
                        onOpenImport = { detail = FlClashDetail.IMPORT },
                    )
                    FlClashTab.SETTINGS -> FlClashSettingsScreen(snapshot, actions)
                }
            }
        }
    }
}

@Composable
private fun FlClashConnectButton(
    status: VpnStatus,
    onClick: () -> Unit,
) {
    val connected = status == VpnStatus.CONNECTED
    val connecting = status == VpnStatus.CONNECTING
    val container = when {
        connected -> MaterialTheme.colorScheme.primary
        connecting -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val content = when {
        connected -> MaterialTheme.colorScheme.onPrimary
        connecting -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = Modifier.navigationBarsPadding(),
        shape = RoundedCornerShape(FlClashDimens.LargeCorner),
        containerColor = container,
        contentColor = content,
        elevation = FloatingActionButtonDefaults.elevation(2.dp),
        icon = {
            Icon(
                painterResource(R.drawable.ic_power),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        text = {
            Text(
                when (status) {
                    VpnStatus.CONNECTED -> "断开"
                    VpnStatus.CONNECTING -> "连接中"
                    else -> "连接"
                },
                fontWeight = FontWeight.Bold,
            )
        },
    )
}
