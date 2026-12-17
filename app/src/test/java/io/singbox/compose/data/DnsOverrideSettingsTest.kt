package io.singbox.compose.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsOverrideSettingsTest {
    @Test
    fun defaultFakeIpFilterIncludesChinaGeoSite() {
        val config = DnsOverrideSettings()

        assertTrue(config.fakeIpFilter.split(',').map(String::trim).contains("geosite:cn"))
        val kernelDns = JSONObject(config.toKernelJson()).getJSONObject("dns")
        val filters = kernelDns.getJSONArray("fake-ip-filter")
        assertTrue((0 until filters.length()).any { filters.getString(it) == "geosite:cn" })
    }

    @Test
    fun upgradesOnlyTheLegacyCanonicalDefault() {
        val legacy =
            "*.lan, *.local, *.arpa, time.*.com, ntp.*.com, +.market.xiaomi.com, " +
                "localhost.ptlogin2.qq.com, *.msftncsi.com, www.msftconnecttest.com"
        val migrated = DnsOverrideSettings.fromJson(
            JSONObject().put("fakeIpFilter", legacy),
        )
        assertTrue(migrated.fakeIpFilter.startsWith("geosite:cn, "))

        val custom = "*.example.internal, geosite:private"
        val preserved = DnsOverrideSettings.fromJson(
            JSONObject().put("fakeIpFilter", custom),
        )
        assertEquals(custom, preserved.fakeIpFilter)
        assertFalse(preserved.fakeIpFilter.contains("geosite:cn"))
    }
}
