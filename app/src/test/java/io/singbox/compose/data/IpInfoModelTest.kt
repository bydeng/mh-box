package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Test

class IpInfoModelTest {
    @Test
    fun ipInfoCacheJsonRoundTripsAllDisplayedFields() {
        val original = PublicIpInfo(
            ip = "203.0.113.8",
            countryCode = "JP",
            country = "Japan",
            region = "Tokyo",
            city = "Chiyoda",
            organization = "Example ISP",
            asn = 64500,
            asnOrganization = "Example AS",
            longitude = 139.75,
            latitude = 35.68,
            timezone = "Asia/Tokyo",
            fetchedAt = 1234L,
        )

        assertEquals(original, PublicIpInfo.fromJson(original.toJson()))
    }
}
