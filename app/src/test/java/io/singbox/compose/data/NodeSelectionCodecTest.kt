package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NodeSelectionCodecTest {
    @Test
    fun roundTripsSelectionsPerProfile() {
        val value = mapOf(
            "profile-a" to mapOf("主策略组" to "香港 01", "自动" to "日本 02"),
            "profile-b" to mapOf("主策略组" to "新加坡 01"),
        )

        assertEquals(value, NodeSelectionCodec.decode(NodeSelectionCodec.encode(value)))
    }

    @Test
    fun damagedSelectionStorageDoesNotCrashLoading() {
        assertTrue(NodeSelectionCodec.decode("{broken").isEmpty())
    }
}
