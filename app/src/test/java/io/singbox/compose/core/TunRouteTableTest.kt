package io.singbox.compose.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TunRouteTableTest {
    @Test
    fun parsesPublicCaptureAndFakeIpRoutes() {
        val table = TunRouteTable.parse(
            """{"inet4":["1.0.0.0/8","198.18.0.0/16"],"inet6":["2001::/16","fdfe:dcba:9876::/64"]}""",
        )

        assertEquals(
            listOf(
                TunRoute("1.0.0.0", 8),
                TunRoute("198.18.0.0", 16),
            ),
            table.ipv4,
        )
        assertEquals(
            listOf(
                TunRoute("2001::", 16),
                TunRoute("fdfe:dcba:9876::", 64),
            ),
            table.ipv6,
        )
    }
}
