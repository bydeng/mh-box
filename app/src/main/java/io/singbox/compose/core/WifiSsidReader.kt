package io.singbox.compose.core

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

data class CurrentWifi(
    val ssid: String,
    val bssid: String = "",
)

object WifiSsidReader {
    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun current(context: Context): CurrentWifi? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val connectivity = context.applicationContext
                .getSystemService(ConnectivityManager::class.java)
            val network = connectivity?.activeNetwork ?: return null
            return fromCapabilities(connectivity.getNetworkCapabilities(network))
        }
        val manager = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager
        return runCatching { manager?.connectionInfo }
            .getOrNull()
            ?.toCurrentWifi()
            ?.takeIf { it.ssid.isNotBlank() }
    }

    fun fromCapabilities(capabilities: NetworkCapabilities?): CurrentWifi? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
            return null
        }
        return (capabilities.transportInfo as? WifiInfo)
            ?.toCurrentWifi()
            ?.takeIf { it.ssid.isNotBlank() }
    }

    fun currentSsid(context: Context): String? = current(context)?.ssid

    private fun WifiInfo.toCurrentWifi(): CurrentWifi = CurrentWifi(
        ssid = normalizeSsid(ssid).orEmpty(),
        bssid = bssid
            ?.takeUnless {
                it.isBlank() ||
                    it.equals("02:00:00:00:00:00", ignoreCase = true)
            }
            .orEmpty(),
    )

    private fun normalizeSsid(raw: String?): String? {
        val candidate = raw
            ?.trim()
            ?.trim('"')
            ?.takeIf { it.isNotBlank() }
            ?: return null
        return candidate.takeUnless {
            it.equals("<unknown ssid>", ignoreCase = true) ||
                it.equals("unknown ssid", ignoreCase = true) ||
                it == "0x"
        }
    }
}
