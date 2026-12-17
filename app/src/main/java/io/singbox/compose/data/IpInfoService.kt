package io.singbox.compose.data

import android.content.Context
import io.singbox.compose.BuildConfig
import java.util.Collections
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class PublicIpInfo(
    val ip: String = "",
    val countryCode: String = "",
    val country: String = "",
    val region: String = "",
    val city: String = "",
    val organization: String = "",
    val asn: Int = 0,
    val asnOrganization: String = "",
    val longitude: Double = 0.0,
    val latitude: Double = 0.0,
    val timezone: String = "",
    val fetchedAt: Long = 0L,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("ip", ip)
        .put("countryCode", countryCode)
        .put("country", country)
        .put("region", region)
        .put("city", city)
        .put("organization", organization)
        .put("asn", asn)
        .put("asnOrganization", asnOrganization)
        .put("longitude", longitude)
        .put("latitude", latitude)
        .put("timezone", timezone)
        .put("fetchedAt", fetchedAt)

    companion object {
        fun fromJson(value: JSONObject): PublicIpInfo = PublicIpInfo(
            ip = value.optString("ip"),
            countryCode = value.optString("countryCode"),
            country = value.optString("country"),
            region = value.optString("region"),
            city = value.optString("city"),
            organization = value.optString("organization"),
            asn = value.optInt("asn"),
            asnOrganization = value.optString("asnOrganization"),
            longitude = value.optDouble("longitude", 0.0).finiteOrZero(),
            latitude = value.optDouble("latitude", 0.0).finiteOrZero(),
            timezone = value.optString("timezone"),
            fetchedAt = value.optLong("fetchedAt"),
        )
    }
}

object IpInfoService {
    private val network = HttpFetcher.create()

    private data class Service(
        val url: String,
        val map: (JSONObject) -> PublicIpInfo,
    )

    private val services = listOf(
        Service("https://api.ip.sb/geoip") { data ->
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = data.optString("country_code"),
                country = data.optString("country"),
                region = data.optString("region"),
                city = data.optString("city"),
                organization = data.optString("organization").ifBlank { data.optString("isp") },
                asn = parseAsn(data.opt("asn")),
                asnOrganization = data.optString("asn_organization"),
                longitude = data.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = data.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = data.optString("timezone"),
            )
        },
        Service("https://ipapi.co/json") { data ->
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = data.optString("country_code"),
                country = data.optString("country_name"),
                region = data.optString("region"),
                city = data.optString("city"),
                organization = data.optString("org"),
                asn = parseAsn(data.opt("asn")),
                asnOrganization = data.optString("org"),
                longitude = data.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = data.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = data.optString("timezone"),
            )
        },
        Service("https://api.ipapi.is/") { data ->
            val location = data.optJSONObject("location") ?: JSONObject()
            val autonomous = data.optJSONObject("asn") ?: JSONObject()
            val company = data.optJSONObject("company") ?: JSONObject()
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = location.optString("country_code"),
                country = location.optString("country"),
                region = location.optString("state"),
                city = location.optString("city"),
                organization = autonomous.optString("org").ifBlank { company.optString("name") },
                asn = parseAsn(autonomous.opt("asn")),
                asnOrganization = autonomous.optString("org"),
                longitude = location.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = location.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = location.optString("timezone"),
            )
        },
        Service("https://ipwho.is/") { data ->
            val connection = data.optJSONObject("connection") ?: JSONObject()
            val timezone = data.optJSONObject("timezone") ?: JSONObject()
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = data.optString("country_code"),
                country = data.optString("country"),
                region = data.optString("region"),
                city = data.optString("city"),
                organization = connection.optString("org").ifBlank { connection.optString("isp") },
                asn = parseAsn(connection.opt("asn")),
                asnOrganization = connection.optString("isp"),
                longitude = data.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = data.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = timezone.optString("id"),
            )
        },
        Service("https://ip.api.skk.moe/cf-geoip") { data ->
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = data.optString("country"),
                country = data.optString("country"),
                region = data.optString("region"),
                city = data.optString("city"),
                organization = data.optString("asOrg"),
                asn = parseAsn(data.opt("asn")),
                asnOrganization = data.optString("asOrg"),
                longitude = data.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = data.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = data.optString("timezone"),
            )
        },
        Service("https://get.geojs.io/v1/ip/geo.json") { data ->
            PublicIpInfo(
                ip = data.optString("ip"),
                countryCode = data.optString("country_code"),
                country = data.optString("country"),
                region = data.optString("region"),
                city = data.optString("city"),
                organization = data.optString("organization_name"),
                asn = parseAsn(data.opt("asn")),
                asnOrganization = data.optString("organization_name"),
                longitude = data.optDouble("longitude", 0.0).finiteOrZero(),
                latitude = data.optDouble("latitude", 0.0).finiteOrZero(),
                timezone = data.optString("timezone"),
            )
        },
    )

    suspend fun fetch(): PublicIpInfo = withContext(Dispatchers.IO) {
        val shuffled = services.toMutableList().also(Collections::shuffle)
        var lastError: Throwable? = null
        for (service in shuffled) {
            try {
                val data = network.getJson(
                    HttpRequestSpec(
                        url = service.url,
                        connectTimeoutMs = 5_000,
                        readTimeoutMs = 5_000,
                        maxResponseBytes = 512L * 1024L,
                        accept = "application/json",
                        userAgent = "mh-box/${BuildConfig.VERSION_NAME}",
                    ),
                )
                val info = service.map(data)
                if (info.ip.isNotBlank()) {
                    return@withContext info.copy(fetchedAt = System.currentTimeMillis())
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                lastError = error
            }
        }
        throw IllegalStateException(
            lastError?.message?.takeIf(String::isNotBlank) ?: "暂无可用的 IP 检测服务",
            lastError,
        )
    }

    private fun parseAsn(value: Any?): Int = when (value) {
        is Number -> value.toInt()
        is String -> value.removePrefix("AS").removePrefix("as").toIntOrNull() ?: 0
        else -> 0
    }
}

class IpInfoCache(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("home_ip_info", Context.MODE_PRIVATE)

    fun load(): PublicIpInfo? = runCatching {
        preferences.getString(KEY_INFO, null)
            ?.let(::JSONObject)
            ?.let(PublicIpInfo::fromJson)
    }.getOrNull()

    fun save(info: PublicIpInfo) {
        preferences.edit().putString(KEY_INFO, info.toJson().toString()).apply()
    }

    fun autoRefresh(): Boolean = preferences.getBoolean(KEY_AUTO_REFRESH, true)

    fun setAutoRefresh(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_AUTO_REFRESH, enabled).apply()
    }

    private companion object {
        const val KEY_INFO = "info"
        const val KEY_AUTO_REFRESH = "auto_refresh"
    }
}

private fun Double.finiteOrZero(): Double = if (isFinite()) this else 0.0
