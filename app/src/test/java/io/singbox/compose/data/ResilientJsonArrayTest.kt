package io.singbox.compose.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ResilientJsonArrayTest {
    @Test
    fun keepsValidRecordsWhenOneRecordIsDamaged() {
        val decoded = ResilientJsonArray.decode(
            """[{"id":"one"},{"broken":true},{"id":"two"}]""",
        ) { value ->
            require(value.has("id"))
            value.getString("id")
        }

        assertEquals(listOf("one", "two"), decoded.items)
        assertEquals(1, decoded.invalidCount)
    }

    @Test
    fun reportsWholeArrayCorruptionWithoutReturningSyntheticData() {
        val decoded = ResilientJsonArray.decode("{not-json") { it.toString() }

        assertTrue(decoded.items.isEmpty())
        assertEquals(1, decoded.invalidCount)
    }
}
