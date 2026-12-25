package io.singbox.compose.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyGroupsParserTest {
    @Test
    fun convertsMihomoControllerSnapshotIntoSelectableGroups() {
        val snapshot = JSONObject(
                """
                {
                  "proxies": {
                    "GLOBAL": {"type":"Fallback","now":"main","all":["main","DIRECT"]},
                    "main": {"type":"Selector","now":"香港 01","all":["香港 01","日本 02","美国 03","DIRECT"],"icon":"https://example.com/main.svg"},
                    "auto": {"type":"URLTest","now":"日本 02","all":["香港 01","日本 02"]},
                    "香港 01": {
                      "type":"Vless","alive":true,
                      "history":[{"delay":83},{"delay":72}]
                    },
                    "日本 02": {"type":"Trojan","alive":false,"history":[{"delay":0}]},
                    "DIRECT": {"type":"Direct","alive":true}
                  }
                }
                """.trimIndent(),
            )
        val providers = JSONObject(
            """
            {
              "providers": {
                "airport-provider": {
                  "name":"airport-provider",
                  "type":"Proxy",
                  "proxies":[
                    {
                      "name":"美国 03",
                      "type":"Vless",
                      "alive":true,
                      "history":[{"delay":126}]
                    }
                  ]
                }
              }
            }
            """.trimIndent(),
        )
        val groups = ProxyGroupsParser.parse(snapshot, providersRoot = providers)

        assertEquals(listOf("main", "auto"), groups.map { it.name })
        val main = groups.first()
        assertTrue(main.selectable)
        assertEquals("香港 01", main.selected)
        assertEquals("https://example.com/main.svg", main.icon)
        assertTrue(main.options.first { it.name == "香港 01" }.selected)
        assertEquals(72, main.options.first { it.name == "香港 01" }.delayMs)
        assertEquals("Vless", main.options.first().type)
        val unavailable = main.options.first { it.name == "日本 02" }
        assertFalse(unavailable.alive)
        assertEquals(null, unavailable.delayMs)
        assertEquals(ProxyDelayStatus.TIMEOUT, unavailable.delayStatus)
        assertEquals(
            ProxyDelayStatus.MEASURED,
            main.options.first { it.name == "香港 01" }.delayStatus,
        )
        assertFalse(groups.last().selectable)
        assertEquals("URLTest", groups.last().type)
        assertEquals(null, groups.last().icon)
        val providerNode = main.options.first { it.name == "美国 03" }
        assertEquals("Vless", providerNode.type)
        assertEquals("airport-provider", providerNode.providerName)
        assertEquals(126, providerNode.delayMs)
        assertEquals(ProxyDelayStatus.MEASURED, providerNode.delayStatus)
    }

    @Test
    fun filtersUnsafeProxyGroupIconUrls() {
        assertTrue(isAllowedProxyGroupIconUrl("https://example.com/main.svg"))
        assertTrue(isAllowedProxyGroupIconUrl("https://raw.githubusercontent.com/icons/a.png"))
        for (rejected in listOf(
            null,
            "",
            "http://example.com/main.png",
            "https://127.0.0.1/icon.png",
            "https://localhost/icon.png",
            "https://sub.localhost/icon.png",
            "https://[::1]/icon.png",
            "https://10.0.0.1/icon.png",
            "https://172.16.0.1/icon.png",
            "https://192.168.1.1/icon.png",
            "https://169.254.169.254/latest",
            "https://198.18.0.1/icon.png",
            "https://2130706433/icon.png",
            "https://intranet/icon.png",
            "https://user@example.com/icon.png",
            "file:///etc/passwd",
            "content://example/icon.png",
            "data:image/png;base64,AAAA",
        )) {
            assertFalse("expected unsafe icon URL to be rejected: $rejected", isAllowedProxyGroupIconUrl(rejected))
        }
    }

    @Test
    fun dropsUnsafeIconFromParsedGroup() {
        val snapshot = JSONObject(
            """
            {
              "proxies": {
                "main": {
                  "type": "Selector",
                  "now": "node",
                  "all": ["node"],
                  "icon": "http://127.0.0.1:2080/icon.png"
                },
                "node": {"type": "Socks5", "alive": true}
              }
            }
            """.trimIndent(),
        )
        val groups = ProxyGroupsParser.parse(snapshot)
        assertEquals(1, groups.size)
        assertEquals(null, groups.single().icon)
    }

    @Test
    fun countProxyNodesExcludesGroupsAndBuiltinTargets() {
        val snapshot = JSONObject(
            """
            {
              "proxies": {
                "节点选择": {
                  "type": "Selector",
                  "now": "香港节点",
                  "all": ["香港节点", "手动切换", "DIRECT"]
                },
                "香港节点": {
                  "type": "Selector",
                  "now": "香港 01",
                  "all": ["香港 01", "香港 02"]
                },
                "手动切换": {
                  "type": "Selector",
                  "now": "香港 01",
                  "all": ["香港 01", "香港 02", "日本 01", "REJECT"]
                },
                "香港 01": {"type": "Vless", "alive": true},
                "香港 02": {"type": "Trojan", "alive": true},
                "日本 01": {"type": "Vmess", "alive": true},
                "DIRECT": {"type": "Direct", "alive": true},
                "REJECT": {"type": "Reject", "alive": true}
              }
            }
            """.trimIndent(),
        )
        val groups = ProxyGroupsParser.parse(snapshot)
        assertEquals(3, groups.size)
        assertEquals(3, countProxyNodes(groups))
    }
}
