package io.singbox.compose.core

import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ConnectionTotalsParserTest {
    @Test
    fun readsCumulativeTotalsWithoutConstructingConnectionObjects() {
        val body = """
            {
              "connections": [
                {
                  "id": "first",
                  "metadata": {"host": "a\"}b,c", "destinationPort": 443},
                  "chains": ["proxy", "香港 01"]
                }
              ],
              "downloadTotal": 9007199254740993,
              "uploadTotal": 42
            }
        """.trimIndent()

        assertEquals(
            ConnectionTotals(uploadBytes = 42, downlinkBytes = 9007199254740993),
            ConnectionTotalsParser.parse(body),
        )
    }

    @Test
    fun acceptsEscapedKeysAndNumericStringsLikeJsonObjectOptLong() {
        val body = """
            {
              "download\u0054otal": "2048",
              "uploadTotal": 12.5,
              "ignored": {"nested": [true, false, null, "text]"]}
            }
        """.trimIndent()

        assertEquals(
            ConnectionTotals(uploadBytes = 12, downlinkBytes = 2048),
            ConnectionTotalsParser.parse(body),
        )
    }

    @Test
    fun missingAndNegativeCountersResolveToZero() {
        assertEquals(ConnectionTotals(0, 0), ConnectionTotalsParser.parse("{}"))
        assertEquals(
            ConnectionTotals(0, 0),
            ConnectionTotalsParser.parse(
                """{"uploadTotal":-5,"downloadTotal":"not-a-number"}""",
            ),
        )
    }

    @Test
    fun rejectsMalformedJsonInsteadOfSilentlyReportingZero() {
        assertThrows(JSONException::class.java) {
            ConnectionTotalsParser.parse("""{"uploadTotal":1,}""")
        }
        assertThrows(JSONException::class.java) {
            ConnectionTotalsParser.parse("""{"connections":[{"id":"broken"}]""")
        }
        assertThrows(JSONException::class.java) {
            ConnectionTotalsParser.parse("""{"uploadTotal":1} trailing""")
        }
    }
}
