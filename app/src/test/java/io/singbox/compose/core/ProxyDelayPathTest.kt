package io.singbox.compose.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ProxyDelayPathTest {
    @Test
    fun topLevelProxyUsesProxyDelayEndpoint() {
        assertEquals(
            "/proxies/%E9%A6%99%E6%B8%AF%2001/delay" +
                "?url=http%3A%2F%2Fcp.cloudflare.com%2Fgenerate_204&timeout=10000",
            proxyDelayPath(
                proxy = "香港 01",
                providerName = null,
                testUrl = "http://cp.cloudflare.com/generate_204",
                timeoutMs = 10_000,
            ),
        )
    }

    @Test
    fun providerProxyUsesProviderHealthcheckEndpoint() {
        assertEquals(
            "/providers/proxies/airport-provider/%E7%BE%8E%E5%9B%BD%2003/healthcheck" +
                "?url=http%3A%2F%2Fcp.cloudflare.com%2Fgenerate_204&timeout=10000",
            proxyDelayPath(
                proxy = "美国 03",
                providerName = "airport-provider",
                testUrl = "http://cp.cloudflare.com/generate_204",
                timeoutMs = 10_000,
            ),
        )
    }
}
