package io.singbox.compose.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MihomoConfigBuilderTest {
    @Test
    fun emitsNativeMihomoSectionsInsteadOfSingBoxJson() {
        val yaml = build()
        assertTrue(yaml.contains("proxies:\n"))
        assertTrue(yaml.contains("proxy-groups:\n"))
        assertTrue(yaml.contains("rule-providers:\n"))
        assertTrue(yaml.contains("mixed-port: 2080"))
        assertTrue(yaml.contains("external-controller: \"127.0.0.1:19097\""))
        assertFalse(yaml.contains("\"inbounds\""))
        assertFalse(yaml.contains("\"outbounds\""))
    }

    @Test
    fun primaryProvidersUsePinnedMetaMrsOnly() {
        val yaml = build()
        assertTrue(yaml.contains("format: \"mrs\""))
        assertTrue(yaml.contains(RuleSources.META_RULES_COMMIT))
        assertFalse(yaml.contains(".srs"))
        assertTrue(yaml.contains("RULE-SET,cn-ip,DIRECT"))
        assertTrue(yaml.contains("RULE-SET,ads,REJECT"))
    }

    @Test
    fun ipv6OffCapturesAndRejectsBeforeOtherRules() {
        val yaml = build()
        val ipv6Reject = yaml.indexOf("IP-CIDR,::/0,REJECT")
        val ads = yaml.indexOf("RULE-SET,ads,REJECT")
        assertTrue(ipv6Reject in 0 until ads)
        assertTrue(yaml.contains("ipv6: false"))
    }

    @Test
    fun legacySrsCustomRuleFailsLoudlyInsteadOfBeingDropped() {
        val legacy = CustomRouteRule(
            id = "legacy",
            name = "旧规则",
            sourceUrl = "https://example.com/old.srs",
            localPath = "files/old.srs",
            format = RuleSetFormat.BINARY,
        )
        val error = runCatching {
            build(customRules = listOf(legacy))
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("旧 sing-box .srs"))
    }

    private fun build(customRules: List<CustomRouteRule> = emptyList()): String =
        ConfigBuilder.buildWithRuntime(
            profile = ProxyProfile(
                id = "fixture",
                name = "Fixture",
                type = ProxyType.SOCKS,
                host = "example.com",
                port = 1080,
                outbound = """{"type":"socks","server":"example.com","server_port":1080}""",
            ),
            routing = RoutingSettings(),
            customRules = customRules,
            runtimeValues = ConfigRuntimeValues(19097, "fixture-secret"),
        )
}
