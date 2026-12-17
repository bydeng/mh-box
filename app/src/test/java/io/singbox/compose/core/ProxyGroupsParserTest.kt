package io.singbox.compose.core

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyGroupsParserTest {
    @Test
    fun convertsMihomoControllerSnapshotIntoSelectableGroups() {
        val groups = ProxyGroupsParser.parse(
            JSONObject(
                """
                {
                  "proxies": {
                    "GLOBAL": {"type":"Fallback","now":"main","all":["main","DIRECT"]},
                    "main": {"type":"Selector","now":"香港 01","all":["香港 01","日本 02","DIRECT"],"icon":"https://example.com/main.svg"},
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
            ),
        )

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
    }
}
