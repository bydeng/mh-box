package io.singbox.compose.core

import android.content.Context
import android.content.Intent
import android.os.ResultReceiver
import androidx.core.content.ContextCompat
import io.singbox.compose.MainActivity

object ServiceController {
    const val ACTION_START = "io.singbox.compose.action.START"
    const val ACTION_RESTART = "io.singbox.compose.action.RESTART"
    const val ACTION_TEST_LATENCY = "io.singbox.compose.action.TEST_LATENCY"
    const val ACTION_TRAFFIC_FOREGROUND = "io.singbox.compose.action.TRAFFIC_FOREGROUND"
    const val ACTION_CLOSE_CONNECTIONS = "io.singbox.compose.action.CLOSE_CONNECTIONS"
    const val ACTION_CLEAR_CACHE = "io.singbox.compose.action.CLEAR_CACHE"
    const val ACTION_REFRESH_PROXY_GROUPS = "io.singbox.compose.action.REFRESH_PROXY_GROUPS"
    const val ACTION_SELECT_PROXY = "io.singbox.compose.action.SELECT_PROXY"
    const val ACTION_TEST_PROXY_GROUP = "io.singbox.compose.action.TEST_PROXY_GROUP"
    const val ACTION_REFRESH_RULES = "io.singbox.compose.action.REFRESH_RULES"
    const val ACTION_STOP = "io.singbox.compose.action.STOP"
    const val EXTRA_CONFIG = "config"
    const val EXTRA_NODE_NAME = "node_name"
    const val EXTRA_EXTERNAL_MIHOMO = "external_mihomo"
    const val EXTRA_INTERNAL_START_TOKEN = "internal_start_token"
    const val EXTRA_RESULT_RECEIVER = "result_receiver"
    const val EXTRA_PROXY_GROUP = "proxy_group"
    const val EXTRA_PROXY_NAME = "proxy_name"
    const val EXTRA_CACHE_FILES_REMOVED = "cache_files_removed"
    const val EXTRA_CACHE_BYTES_FREED = "cache_bytes_freed"
    const val EXTRA_CACHE_ERROR = "cache_error"

    fun start(
        context: Context,
        config: String,
        nodeName: String,
        externalMihomo: Boolean = false,
    ) {
        val intent = Intent(context, MihomoVpnService::class.java)
            .setAction(ACTION_START)
            .putExtra(EXTRA_CONFIG, config)
            .putExtra(EXTRA_NODE_NAME, nodeName)
            .putExtra(EXTRA_EXTERNAL_MIHOMO, externalMihomo)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, MihomoVpnService::class.java)
            .setAction(ACTION_STOP)
        context.startService(intent)
    }

    fun restart(
        context: Context,
        config: String,
        nodeName: String,
        externalMihomo: Boolean = false,
    ) {
        val intent = Intent(context, MihomoVpnService::class.java)
            .setAction(ACTION_RESTART)
            .putExtra(EXTRA_CONFIG, config)
            .putExtra(EXTRA_NODE_NAME, nodeName)
            .putExtra(EXTRA_EXTERNAL_MIHOMO, externalMihomo)
        ContextCompat.startForegroundService(context, intent)
    }

    fun testLatency(context: Context) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_TEST_LATENCY),
        )
    }

    fun closeConnections(context: Context) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_CLOSE_CONNECTIONS),
        )
    }

    fun clearCache(context: Context, receiver: ResultReceiver) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_CLEAR_CACHE)
                .putExtra(EXTRA_RESULT_RECEIVER, receiver),
        )
    }

    fun setTrafficForeground(context: Context, foreground: Boolean) {
        AppForegroundState.isForeground = foreground
        if (ConnectionStateBus.state.value.status == VpnStatus.CONNECTED ||
            ConnectionStateBus.state.value.status == VpnStatus.CONNECTING
        ) {
            context.startService(
                Intent(context, MihomoVpnService::class.java)
                    .setAction(ACTION_TRAFFIC_FOREGROUND)
                    .putExtra("foreground", foreground),
            )
        }
    }

    fun refreshProxyGroups(context: Context) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_REFRESH_PROXY_GROUPS),
        )
    }

    fun selectProxy(context: Context, group: String, proxy: String) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_SELECT_PROXY)
                .putExtra(EXTRA_PROXY_GROUP, group)
                .putExtra(EXTRA_PROXY_NAME, proxy),
        )
    }

    fun testProxyGroup(context: Context, group: String) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_TEST_PROXY_GROUP)
                .putExtra(EXTRA_PROXY_GROUP, group),
        )
    }

    fun refreshRules(context: Context) {
        context.startService(
            Intent(context, MihomoVpnService::class.java)
                .setAction(ACTION_REFRESH_RULES),
        )
    }

    fun openAppIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
}
