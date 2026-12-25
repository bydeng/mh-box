package io.singbox.compose.ui

import io.singbox.compose.data.AppProxyMode
import io.singbox.compose.data.AppThemeStyle
import io.singbox.compose.data.DnsOverrideSettings
import io.singbox.compose.data.MihomoProfileDraft
import io.singbox.compose.data.MihomoProfileSummary
import io.singbox.compose.data.RuntimeMode
import io.singbox.compose.data.ThemeMode
import io.singbox.compose.data.TunImplementation

/**
 * Single business-action surface for the application UI.
 * Navigation and confirmation presentation stay in each UI shell; state and
 * service mutations enter through this object.
 */
data class AppUiActions(
    val onStartConnection: () -> Unit,
    val onImportMihomoProfile: suspend (MihomoProfileDraft) -> MihomoProfileSummary,
    val onUpdateMihomoProfile: suspend (String) -> MihomoProfileSummary,
    val onLoadMihomoProfile: suspend (String) -> String,
    val onSaveMihomoProfileYaml: suspend (String, String) -> MihomoProfileSummary,
    val onSelectMihomoProfile: (String) -> Unit,
    val onDeleteMihomoProfile: (String) -> Unit,
    val onAppProxy: (AppProxyMode, Set<String>) -> Unit,
    val onConfirmAppListAccess: () -> Unit,
    val onBlockedWifi: (Set<String>) -> Unit,
    val onDnsSettings: (String, String) -> Unit,
    val onDnsOverride: (DnsOverrideSettings, Boolean) -> Unit,
    val onSaveProxyProviderOverrides: suspend (Map<String, String>) -> Unit,
    val onRuntimeMode: (RuntimeMode) -> Unit,
    val onTunMode: (TunImplementation) -> Unit,
    val onIpv6: (Boolean) -> Unit,
    val onAllowLan: (Boolean) -> Unit,
    val onProxyPort: (Int) -> Unit,
    val onClearCache: () -> Unit,
    val onCloseAllConnections: () -> Unit,
    val onTheme: (ThemeMode) -> Unit,
    val onThemeStyle: (AppThemeStyle) -> Unit = {},
    val onRestartConnection: () -> Unit,
    val onStopConnection: () -> Unit,
)
