package io.singbox.compose.data

import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.VpnStatus
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

/**
 * Keeps mh-box's own update and download requests inside the active tunnel.
 *
 * The app package is excluded from the Android VPN interface to avoid routing
 * loops. When core is ready, traffic therefore uses the loopback Mixed inbound.
 */
object AppNetworking {
    const val MIXED_PROXY_HOST = "127.0.0.1"
    const val MIXED_PROXY_LAN_HOST = "0.0.0.0"
    const val DEFAULT_MIXED_PROXY_PORT = 2080
    const val MIN_PROXY_PORT = 1024
    const val MAX_PROXY_PORT = 65535

    private val activeMixedPort = AtomicInteger(DEFAULT_MIXED_PROXY_PORT)

    fun setMixedProxyPort(port: Int) {
        activeMixedPort.set(port.coerceIn(MIN_PROXY_PORT, MAX_PROXY_PORT))
    }

    internal fun currentMixedProxyPort(): Int = activeMixedPort.get()

    fun openConnection(url: URL): HttpURLConnection {
        val proxy = if (ConnectionStateBus.state.value.status == VpnStatus.CONNECTED) {
            Proxy(
                Proxy.Type.HTTP,
                InetSocketAddress(MIXED_PROXY_HOST, activeMixedPort.get()),
            )
        } else {
            Proxy.NO_PROXY
        }
        return url.openConnection(proxy) as HttpURLConnection
    }
}
