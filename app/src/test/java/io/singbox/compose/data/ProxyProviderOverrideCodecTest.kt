package io.singbox.compose.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyProviderOverrideCodecTest {
    @Test
    fun roundTripsNamedHttpsProviderOverrides() {
        val overrides = mapOf(
            "订阅" to "https://sub.example/download/self?target=ClashMeta",
            "备用" to "https://backup.example/subscription",
        )

        assertEquals(
            overrides,
            ProxyProviderOverrideCodec.decode(ProxyProviderOverrideCodec.encode(overrides)),
        )
        val kernelJson = JSONObject(ProxyProviderOverrideCodec.toKernelJson(overrides))
        assertEquals(
            overrides["订阅"],
            kernelJson.getString("订阅"),
        )
    }

    @Test
    fun rejectsMissingNameAndNonHttpsOrCredentialBearingUrls() {
        assertFalse(ProxyProviderOverrideCodec.validName(" "))
        assertFalse(ProxyProviderOverrideCodec.validName("订阅\n注入"))
        assertTrue(ProxyProviderOverrideCodec.validUrl("https://sub.example/path?target=ClashMeta"))
        assertFalse(ProxyProviderOverrideCodec.validUrl("http://sub.example/path"))
        assertFalse(ProxyProviderOverrideCodec.validUrl("https://user:pass@sub.example/path"))
        assertFalse(ProxyProviderOverrideCodec.validUrl("file:///tmp/config.yaml"))
    }
}
