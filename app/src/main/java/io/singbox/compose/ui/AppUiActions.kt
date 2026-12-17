package io.singbox.compose.ui

import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.CustomRouteRule
import io.singbox.compose.data.DnsOverrideSettings
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.ProxyProfile
import io.singbox.compose.data.RoutingMode
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.SubscriptionDraft
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation

/**
 * Single business-action surface shared by the classic and FlClash UIs.
 * Navigation and confirmation presentation stay in each UI shell; state and
 * service mutations enter through this object.
 */
data class AppUiActions(
    val onStartConnection: () -> Unit,
    val onSelectProfile: (String) -> Unit,
    val onDeleteProfile: (String) -> Unit,
    val onLatencies: (Map<String, Int>) -> Unit,
    val onNodeSort: (NodeSortOrder) -> Unit,
    val onImport: (List<ProxyProfile>, SubscriptionDraft?) -> Unit,
    val onImportMihomoProfile: suspend (MihomoProfileDraft) -> MihomoProfileSummary,
    val onUpdateMihomoProfile: suspend (String) -> MihomoProfileSummary,
    val onSelectMihomoProfile: (String) -> Unit,
    val onDeleteMihomoProfile: (String) -> Unit,
    val onRoutingMode: (RoutingMode) -> Unit,
    val onRequestLatencyTest: () -> Unit,
    val onUpdateSubscription: (String) -> Unit,
    val onAddCustomRule: (CustomRouteRule) -> Unit,
    val onUpdateCustomRules: (List<CustomRouteRule>) -> Unit,
    val onDeleteCustomRule: (String) -> Unit,
    val onToggleCustomRule: (String, Boolean) -> Unit,
    val onAppProxy: (AppProxyMode, Set<String>) -> Unit,
    val onConfirmAppListAccess: () -> Unit,
    val onBlockedWifi: (Set<String>) -> Unit,
    val onDnsSettings: (String, String) -> Unit,
    val onDnsOverrideEnabled: (Boolean) -> Unit,
    val onDnsOverrideConfig: (DnsOverrideSettings) -> Unit,
    val onRuntimeMode: (RuntimeMode) -> Unit,
    val onTunMode: (TunImplementation) -> Unit,
    val onIpv6: (Boolean) -> Unit,
    val onAllowLan: (Boolean) -> Unit,
    val onProxyPort: (Int) -> Unit,
    val onClearCache: () -> Unit,
    val onCloseAllConnections: () -> Unit,
    val onTheme: (ThemeMode) -> Unit,
    val onStyleMode: (io.singbox.compose.ui.flclash.UiStyleMode) -> Unit,
    val onBypassLan: (Boolean) -> Unit,
    val onBlockQuic: (Boolean) -> Unit,
    val onBlockAds: (Boolean) -> Unit,
    val onGooglePlay: (Boolean) -> Unit,
    val onChinaDomains: (Boolean) -> Unit,
    val onChinaIp: (Boolean) -> Unit,
    val onRestartConnection: () -> Unit,
)
