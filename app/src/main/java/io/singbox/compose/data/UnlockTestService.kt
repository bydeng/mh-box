package io.singbox.compose.data

import android.content.Context
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.VpnStatus
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.net.ssl.SSLException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class UnlockService(
    val id: String,
    val displayName: String,
) {
    BILIBILI_MAINLAND("bilibili_mainland", "哔哩哔哩大陆"),
    BILIBILI_HK_MC_TW("bilibili_hk_mc_tw", "哔哩哔哩港澳台"),
    CHATGPT_WEB("chatgpt_web", "ChatGPT Web"),
    CLAUDE("claude", "Claude"),
    GEMINI("gemini", "Gemini"),
    MUSE_AI("muse_ai", "Muse AI"),
    YOUTUBE_PREMIUM("youtube_premium", "YouTube Premium"),
    BAHAMUT_ANIME("bahamut_anime", "Bahamut Anime"),
    NETFLIX("netflix", "Netflix"),
    DISNEY_PLUS("disney_plus", "Disney+"),
    PRIME_VIDEO("prime_video", "Prime Video"),
    SPOTIFY("spotify", "Spotify"),
    TIKTOK("tiktok", "TikTok"),
    ;

    companion object {
        fun fromId(value: String): UnlockService? =
            entries.firstOrNull { it.id == value }
    }
}

enum class UnlockState {
    PENDING,
    TESTING,
    YES,
    NO,
    RISKY,
    SOON,
    FAILED,
}

data class UnlockTestResult(
    val service: UnlockService,
    val state: UnlockState = UnlockState.PENDING,
    val region: String? = null,
    val note: String? = null,
    val checkedAt: Long = 0L,
)

object UnlockTestService {
    private const val MAX_CONCURRENT_CHECKS = 4
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    private const val BAHAMUT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
    private const val DISNEY_AUTH =
        "Bearer ZGlzbmV5JmJyb3dzZXImMS4wLjA.Cu56AgSfBTDag5NiRA81oLHkDZfu5L3CKadnefEAY84"
    private const val BILIBILI_MAINLAND_URL =
        "https://api.bilibili.com/pgc/player/web/playurl?" +
            "avid=82846771&qn=0&type=&otype=json&ep_id=307247&fourk=1&fnver=0&fnval=16&module=bangumi"
    private const val BILIBILI_HK_MC_TW_URL =
        "https://api.bilibili.com/pgc/player/web/playurl?" +
            "avid=18281381&cid=29892777&qn=0&type=&otype=json&ep_id=183799&fourk=1&fnver=0&fnval=16&module=bangumi"
    private const val FAST_NETFLIX_URL =
        "https://api.fast.com/netflix/speedtest/v2?" +
            "https=true&token=YXNkZmFzZGxmbnNkYWZoYXNkZmhrYWxm&urlCount=5"
    private const val CLAUDE_BLOCKED_CODES =
        "AF,BY,CN,CU,HK,IR,KP,MO,RU,SY"
    private const val GEMINI_BLOCKED_CODES =
        "CHN,RUS,BLR,CUB,IRN,PRK,SYR,HKG,MAC"

    suspend fun check(service: UnlockService): UnlockTestResult = withContext(Dispatchers.IO) {
        if (ConnectionStateBus.state.value.status != VpnStatus.CONNECTED) {
            return@withContext failed(service, "请先连接")
        }
        try {
            when (service) {
                UnlockService.BILIBILI_MAINLAND ->
                    checkBilibili(service, BILIBILI_MAINLAND_URL)
                UnlockService.BILIBILI_HK_MC_TW ->
                    checkBilibili(service, BILIBILI_HK_MC_TW_URL)
                UnlockService.CHATGPT_WEB -> checkChatGpt()
                UnlockService.CLAUDE -> checkClaude()
                UnlockService.GEMINI -> checkGemini()
                UnlockService.MUSE_AI -> checkMuseAi()
                UnlockService.YOUTUBE_PREMIUM -> checkYoutubePremium()
                UnlockService.BAHAMUT_ANIME -> checkBahamutAnime()
                UnlockService.NETFLIX -> checkNetflix()
                UnlockService.DISNEY_PLUS -> checkDisneyPlus()
                UnlockService.PRIME_VIDEO -> checkPrimeVideo()
                UnlockService.SPOTIFY -> checkSpotify()
                UnlockService.TIKTOK -> checkTikTok()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SocketTimeoutException) {
            failed(service, "检测超时")
        } catch (_: SSLException) {
            failed(service, "TLS 握手失败")
        } catch (_: IOException) {
            failed(service, "网络连接失败")
        } catch (_: Exception) {
            failed(service)
        }
    }

    suspend fun checkAll(
        onComplete: (UnlockTestResult) -> Unit = {},
    ): List<UnlockTestResult> = coroutineScope {
        val gate = Semaphore(MAX_CONCURRENT_CHECKS)
        UnlockService.entries.map { service ->
            async {
                gate.withPermit {
                    check(service).also(onComplete)
                }
            }
        }.awaitAll()
    }

    private fun checkBilibili(service: UnlockService, url: String): UnlockTestResult {
        val response = request(url)
        val code = runCatching { JSONObject(response.body).optInt("code", Int.MIN_VALUE) }
            .getOrDefault(Int.MIN_VALUE)
        val state = when (code) {
            0 -> UnlockState.YES
            -10403 -> UnlockState.NO
            else -> UnlockState.FAILED
        }
        return checked(service, state)
    }

    private fun checkChatGpt(): UnlockTestResult {
        val region = traceLocation("https://chat.openai.com/cdn-cgi/trace")
        val response = try {
            request("https://api.openai.com/compliance/cookie_requirements")
        } catch (_: IOException) {
            return failed(UnlockService.CHATGPT_WEB)
        }
        return if (response.body.contains("unsupported_country", ignoreCase = true)) {
            checked(
                UnlockService.CHATGPT_WEB,
                UnlockState.NO,
                region = region,
                note = "不支持的国家/地区",
            )
        } else {
            checked(UnlockService.CHATGPT_WEB, UnlockState.YES, region = region)
        }
    }

    private fun checkClaude(): UnlockTestResult {
        val code = traceLocation("https://claude.ai/cdn-cgi/trace")
            ?.trim()
            ?.uppercase(Locale.ROOT)
            .orEmpty()
        if (code.isEmpty()) {
            return failed(UnlockService.CLAUDE)
        }
        val blocked = code in CLAUDE_BLOCKED_CODES.split(",")
        return checked(
            UnlockService.CLAUDE,
            if (blocked) UnlockState.NO else UnlockState.YES,
            region = code,
        )
    }

    private fun checkGemini(): UnlockTestResult {
        val response = request("https://gemini.google.com")
        val code = response.body
            .substringAfter(""",2,1,200,"""", missingDelimiterValue = "")
            .take(3)
            .takeIf { value ->
                value.length == 3 && value.all { it in 'A'..'Z' }
            }
            ?: return failed(UnlockService.GEMINI)
        val blocked = code in GEMINI_BLOCKED_CODES.split(",")
        return checked(
            UnlockService.GEMINI,
            if (blocked) UnlockState.NO else UnlockState.YES,
            region = code,
        )
    }

    private fun checkMuseAi(): UnlockTestResult {
        val response = request("https://muse.ai")
        val finalHost = runCatching { URI(response.finalUrl).host }.getOrNull()
        val lowerBody = response.body.lowercase(Locale.ROOT)
        val antiBot = finalHost == "auth.muse.ai" ||
            "sorry, something went wrong" in lowerBody ||
            "static.facebook.com/images/logos" in lowerBody
        val state = when {
            antiBot -> UnlockState.RISKY
            response.code in 200..299 -> UnlockState.YES
            else -> restrictedState(response.code) ?: UnlockState.FAILED
        }
        return checked(
            UnlockService.MUSE_AI,
            state,
            note = "人机验证".takeIf { antiBot },
        )
    }

    private fun checkYoutubePremium(): UnlockTestResult {
        val response = request("https://www.youtube.com/premium?hl=en")
        val lowerBody = response.body.lowercase(Locale.ROOT)
        val unavailable = listOf(
            "youtube premium is not available in your country",
            "premium is not available in your country",
            "premium is not available in your region",
        ).any(lowerBody::contains)
        val state = when {
            unavailable -> UnlockState.NO
            response.code in 200..299 && listOf(
                "youtube premium",
                "ad-free",
                "\"browseid\":\"spunlimited\"",
            ).any(lowerBody::contains) -> UnlockState.YES
            else -> UnlockState.FAILED
        }
        return checked(
            UnlockService.YOUTUBE_PREMIUM,
            state,
            region = extractYoutubeRegion(response.body),
        )
    }

    private fun checkBahamutAnime(): UnlockTestResult {
        val headers = mapOf("User-Agent" to BAHAMUT_USER_AGENT)
        val deviceResponse = request(
            "https://ani.gamer.com.tw/ajax/getdeviceid.php",
            headers = headers,
        )
        val deviceId = runCatching {
            JSONObject(deviceResponse.body).optString("deviceid")
        }.getOrNull().orEmpty()
        if (deviceId.isBlank()) {
            return failed(UnlockService.BAHAMUT_ANIME)
        }
        val tokenUrl = "https://ani.gamer.com.tw/ajax/token.php?" +
            "adID=89422&sn=37783&device=${encodeQuery(deviceId)}"
        val unlocked = try {
            request(tokenUrl, headers = headers).body.contains("animeSn")
        } catch (_: IOException) {
            false
        }
        if (!unlocked) {
            return checked(UnlockService.BAHAMUT_ANIME, UnlockState.NO)
        }
        val region = try {
            val home = request("https://ani.gamer.com.tw/", headers = headers).body
            home.substringAfter("data-geo=\"", missingDelimiterValue = "")
                .substringBefore('"')
                .takeIf(String::isNotBlank)
        } catch (_: IOException) {
            null
        }
        return checked(UnlockService.BAHAMUT_ANIME, UnlockState.YES, region)
    }

    private fun checkNetflix(): UnlockTestResult {
        val cdn = try {
            request(FAST_NETFLIX_URL)
        } catch (_: IOException) {
            null
        }
        if (cdn != null) {
            if (cdn.code == HttpURLConnection.HTTP_FORBIDDEN) {
                return checked(UnlockService.NETFLIX, UnlockState.NO, note = "IP 被 Netflix 禁止")
            }
            val country = runCatching {
                JSONObject(cdn.body)
                    .optJSONArray("targets")
                    ?.optJSONObject(0)
                    ?.optJSONObject("location")
                    ?.optString("country")
                    ?.takeIf(String::isNotBlank)
            }.getOrNull()
            if (country != null) {
                return checked(UnlockService.NETFLIX, UnlockState.YES, region = country)
            }
        }

        val first = try {
            request("https://www.netflix.com/title/81280792")
        } catch (_: IOException) {
            return failed(UnlockService.NETFLIX)
        }
        val second = try {
            request("https://www.netflix.com/title/70143836")
        } catch (_: IOException) {
            return failed(UnlockService.NETFLIX)
        }
        if (first.code == HttpURLConnection.HTTP_NOT_FOUND &&
            second.code == HttpURLConnection.HTTP_NOT_FOUND
        ) {
            return checked(UnlockService.NETFLIX, UnlockState.NO, note = "仅限原创")
        }
        if (first.code == HttpURLConnection.HTTP_FORBIDDEN ||
            second.code == HttpURLConnection.HTTP_FORBIDDEN
        ) {
            return checked(UnlockService.NETFLIX, UnlockState.NO)
        }
        if (first.code == HttpURLConnection.HTTP_OK ||
            second.code == HttpURLConnection.HTTP_OK ||
            first.code == HttpURLConnection.HTTP_MOVED_PERM ||
            second.code == HttpURLConnection.HTTP_MOVED_PERM
        ) {
            val regionResponse = try {
                request(
                    "https://www.netflix.com/title/80018499",
                    followRedirects = false,
                )
            } catch (_: IOException) {
                return checked(UnlockService.NETFLIX, UnlockState.YES)
            }
            val region = regionResponse.location
                ?.split('/')
                ?.getOrNull(3)
                ?.substringBefore('-')
                ?.uppercase(Locale.ROOT)
                ?.takeIf(String::isNotBlank)
                ?: "us"
            return checked(UnlockService.NETFLIX, UnlockState.YES, region = region)
        }
        return failed(UnlockService.NETFLIX)
    }

    private fun checkDisneyPlus(): UnlockTestResult {
        val auth = mapOf("Authorization" to DISNEY_AUTH)
        val deviceResponse = postJson(
            url = "https://disney.api.edge.bamgrid.com/devices",
            json = JSONObject()
                .put("deviceFamily", "browser")
                .put("applicationRuntime", "chrome")
                .put("deviceProfile", "windows")
                .put("attributes", JSONObject()),
            headers = auth,
        )
        if (deviceResponse.code == HttpURLConnection.HTTP_FORBIDDEN) {
            return checked(UnlockService.DISNEY_PLUS, UnlockState.NO, note = "IP 被 Disney+ 禁止")
        }
        val assertion = runCatching {
            JSONObject(deviceResponse.body).optString("assertion")
        }.getOrNull().orEmpty()
        if (assertion.isBlank()) {
            return failed(UnlockService.DISNEY_PLUS, "无法获取设备断言")
        }

        val tokenResponse = postForm(
            url = "https://disney.api.edge.bamgrid.com/token",
            form = listOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:token-exchange",
                "latitude" to "0",
                "longitude" to "0",
                "platform" to "browser",
                "subject_token" to assertion,
                "subject_token_type" to "urn:bamtech:params:oauth:token-type:device",
            ),
            headers = auth,
        )
        if (tokenResponse.code == HttpURLConnection.HTTP_FORBIDDEN ||
            tokenResponse.body.contains("forbidden-location") ||
            tokenResponse.body.contains("403 ERROR")
        ) {
            return checked(UnlockService.DISNEY_PLUS, UnlockState.NO, note = "IP 被 Disney+ 禁止")
        }
        val refreshToken = runCatching {
            JSONObject(tokenResponse.body).optString("refresh_token")
        }.getOrNull().orEmpty()
        if (refreshToken.isBlank()) {
            return failed(UnlockService.DISNEY_PLUS, "无法获取刷新令牌")
        }

        val unavailable = try {
            val response = request("https://disneyplus.com")
            response.finalUrl.contains("preview") || response.finalUrl.contains("unavailable")
        } catch (_: IOException) {
            true
        }
        val graph = postJson(
            url = "https://disney.api.edge.bamgrid.com/graph/v1/device/graphql",
            json = JSONObject()
                .put(
                    "query",
                    "mutation refreshToken(\$input: RefreshTokenInput!) { " +
                        "refreshToken(refreshToken: \$input) { activeSession { sessionId } } }",
                )
                .put(
                    "variables",
                    JSONObject().put("input", JSONObject().put("refreshToken", refreshToken)),
                ),
            headers = auth,
        )
        if (graph.code !in 200..299 || graph.body.isBlank()) {
            return fallbackDisney() ?: failed(UnlockService.DISNEY_PLUS)
        }
        val data = runCatching { JSONObject(graph.body) }.getOrNull()
            ?: return fallbackDisney() ?: failed(UnlockService.DISNEY_PLUS)
        val region = findString(data, "countryCode")?.uppercase(Locale.ROOT)
            ?: return fallbackDisney()
                ?: checked(UnlockService.DISNEY_PLUS, UnlockState.NO)
        if (region == "JP") {
            return checked(UnlockService.DISNEY_PLUS, UnlockState.YES, region)
        }
        if (unavailable) {
            return checked(UnlockService.DISNEY_PLUS, UnlockState.NO)
        }
        return when (findBoolean(data, "inSupportedLocation")) {
            true -> checked(UnlockService.DISNEY_PLUS, UnlockState.YES, region)
            false -> checked(
                UnlockService.DISNEY_PLUS,
                UnlockState.SOON,
                region,
                note = "即将上线",
            )
            null -> failed(UnlockService.DISNEY_PLUS)
        }
    }

    private fun fallbackDisney(): UnlockTestResult? {
        val response = try {
            request("https://www.disneyplus.com/")
        } catch (_: IOException) {
            return null
        }
        val region = extractQuotedField(response.body, "region") ?: return null
        return checked(UnlockService.DISNEY_PLUS, UnlockState.YES, region)
    }

    private fun checkPrimeVideo(): UnlockTestResult {
        val response = request("https://www.primevideo.com")
        if ("isServiceRestricted" in response.body) {
            return checked(
                UnlockService.PRIME_VIDEO,
                UnlockState.NO,
                note = "服务不可用",
            )
        }
        val region = extractQuotedField(response.body, "currentTerritory")
            ?: return failed(UnlockService.PRIME_VIDEO)
        return checked(UnlockService.PRIME_VIDEO, UnlockState.YES, region = region)
    }

    private fun checkSpotify(): UnlockTestResult {
        val response = request(
            "https://www.spotify.com/api/content/v1/country-selector?platform=web&format=json",
        )
        val state = restrictedState(response.code) ?: if (
            response.body.contains("not available in your country", ignoreCase = true)
        ) {
            UnlockState.NO
        } else {
            UnlockState.YES
        }
        val region = extractSpotifyRegion(response.finalUrl)
            ?: extractQuotedField(response.body, "countryCode")?.uppercase(Locale.ROOT)
        return checked(UnlockService.SPOTIFY, state, region = region)
    }

    private fun checkTikTok(): UnlockTestResult {
        var (state, region) = checkTikTokUrl("https://www.tiktok.com/cdn-cgi/trace")
        if (region == null || state == UnlockState.FAILED) {
            val (fallbackState, fallbackRegion) = checkTikTokUrl("https://www.tiktok.com/")
            if (state != UnlockState.NO) {
                state = fallbackState
            }
            region = region ?: fallbackRegion
        }
        return checked(UnlockService.TIKTOK, state, region = region)
    }

    private fun checkTikTokUrl(url: String): Pair<UnlockState, String?> {
        val response = try {
            request(url)
        } catch (_: IOException) {
            return UnlockState.FAILED to null
        }
        val state = restrictedState(response.code) ?: run {
            val body = response.body.lowercase(Locale.ROOT)
            if (listOf(
                    "access denied",
                    "not available in your region",
                    "tiktok is not available",
                ).any(body::contains)
            ) {
                UnlockState.NO
            } else {
                UnlockState.YES
            }
        }
        val region = extractQuotedField(response.body, "region")
            ?.substringBefore('-')
            ?.uppercase(Locale.ROOT)
            ?.takeIf(String::isNotBlank)
        return state to region
    }

    private fun traceLocation(url: String): String? {
        val body = try {
            request(url).body
        } catch (_: IOException) {
            return null
        }
        return body.lineSequence()
            .firstOrNull { it.startsWith("loc=") }
            ?.removePrefix("loc=")
            ?.trim()
            ?.takeIf(String::isNotBlank)
    }

    private fun restrictedState(code: Int): UnlockState? = when {
        code == HttpURLConnection.HTTP_FORBIDDEN || code == 451 -> UnlockState.NO
        code !in 200..299 -> UnlockState.FAILED
        else -> null
    }

    private fun checked(
        service: UnlockService,
        state: UnlockState,
        region: String? = null,
        note: String? = null,
    ): UnlockTestResult = UnlockTestResult(
        service = service,
        state = state,
        region = normalizeRegionCode(region),
        note = note?.trim()?.takeIf(String::isNotBlank),
        checkedAt = System.currentTimeMillis(),
    )

    private fun failed(
        service: UnlockService,
        note: String? = null,
    ): UnlockTestResult = checked(service, UnlockState.FAILED, note = note)

    private fun extractYoutubeRegion(body: String): String? {
        listOf("GL", "countryCode", "country_code").firstNotNullOfOrNull { key ->
            extractQuotedField(body, key)
        }?.let { return it.uppercase(Locale.ROOT) }
        val rawValue = body
            .substringAfter("id=\"country-code\"", missingDelimiterValue = "")
            .takeIf { it.isNotEmpty() }
            ?: body
                .substringAfter("id='country-code'", missingDelimiterValue = "")
                .takeIf { it.isNotEmpty() }
        return rawValue
            ?.substringAfter('>')
            ?.substringBefore('<')
            ?.trim()
            ?.takeIf(String::isNotBlank)
            ?.uppercase(Locale.ROOT)
    }

    private fun extractSpotifyRegion(finalUrl: String): String? {
        val segment = runCatching { URI(finalUrl).path }.getOrNull()
            ?.split('/')
            ?.firstOrNull(String::isNotBlank)
            ?: return null
        if (segment == "api") return null
        return segment.substringBefore('-')
            .uppercase(Locale.ROOT)
            .takeIf { it.length == 2 }
    }

    private fun postJson(
        url: String,
        json: JSONObject,
        headers: Map<String, String>,
    ): HttpResponse = request(
        url = url,
        method = "POST",
        headers = headers,
        body = json.toString().toByteArray(StandardCharsets.UTF_8),
        contentType = "application/json",
        followRedirects = false,
    )

    private fun postForm(
        url: String,
        form: List<Pair<String, String>>,
        headers: Map<String, String>,
    ): HttpResponse = request(
        url = url,
        method = "POST",
        headers = headers,
        body = form.joinToString("&") { (key, value) ->
            "${encodeQuery(key)}=${encodeQuery(value)}"
        }.toByteArray(StandardCharsets.UTF_8),
        contentType = "application/x-www-form-urlencoded",
        followRedirects = false,
    )

    private fun request(
        url: String,
        method: String = "GET",
        headers: Map<String, String> = emptyMap(),
        body: ByteArray? = null,
        contentType: String? = null,
        followRedirects: Boolean = true,
    ): HttpResponse {
        var currentUrl = URL(url)
        var currentMethod = method
        var currentBody = body
        var currentContentType = contentType
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val connection = AppNetworking.openConnection(currentUrl) as HttpURLConnection
            try {
                connection.requestMethod = currentMethod
                connection.connectTimeout = CONNECT_TIMEOUT_MS
                connection.readTimeout = READ_TIMEOUT_MS
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", DEFAULT_USER_AGENT)
                connection.setRequestProperty("Accept", "*/*")
                headers.forEach { (name, value) ->
                    connection.setRequestProperty(name, value)
                }
                currentContentType?.let {
                    connection.setRequestProperty("Content-Type", it)
                }
                if (currentBody != null) {
                    connection.doOutput = true
                    connection.outputStream.use { it.write(currentBody) }
                }
                val code = connection.responseCode
                val location = connection.getHeaderField("Location")
                if (followRedirects &&
                    code in REDIRECT_CODES &&
                    !location.isNullOrBlank()
                ) {
                    if (redirectCount >= MAX_REDIRECTS) {
                        throw IOException("Too many redirects")
                    }
                    val next = URL(currentUrl, location)
                    if (next.protocol != "https" && next.protocol != "http") {
                        throw IOException("Unsupported redirect scheme")
                    }
                    if (code == HttpURLConnection.HTTP_SEE_OTHER ||
                        ((code == HttpURLConnection.HTTP_MOVED_PERM ||
                            code == HttpURLConnection.HTTP_MOVED_TEMP) &&
                            currentMethod == "POST")
                    ) {
                        currentMethod = "GET"
                        currentBody = null
                        currentContentType = null
                    }
                    currentUrl = next
                    return@repeat
                }
                val stream = if (code in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }
                return HttpResponse(
                    code = code,
                    body = readLimited(stream),
                    finalUrl = currentUrl.toString(),
                    location = location,
                )
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Too many redirects")
    }

    private data class HttpResponse(
        val code: Int,
        val body: String,
        val finalUrl: String,
        val location: String?,
    )

    private fun readLimited(stream: java.io.InputStream?): String {
        if (stream == null) return ""
        return stream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (total < MAX_RESPONSE_BYTES) {
                val remaining = MAX_RESPONSE_BYTES - total
                val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                if (read < 0) break
                output.write(buffer, 0, read)
                total += read
            }
            output.toString(StandardCharsets.UTF_8.name())
        }
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun extractQuotedField(body: String, key: String): String? {
        val marker = "\"$key\""
        val markerIndex = body.indexOf(marker)
        if (markerIndex < 0) return null
        val colonIndex = body.indexOf(':', markerIndex + marker.length)
        if (colonIndex < 0) return null
        val openingQuote = body.indexOf('"', colonIndex + 1)
        if (openingQuote < 0) return null
        val closingQuote = body.indexOf('"', openingQuote + 1)
        if (closingQuote < 0) return null
        return body.substring(openingQuote + 1, closingQuote)
    }

    private fun findString(value: Any?, key: String): String? {
        return when (value) {
            is JSONObject -> {
                (value.opt(key) as? String)
                    ?: value.keys().asSequence().firstNotNullOfOrNull { child ->
                        findString(value.opt(child), key)
                    }
            }
            is JSONArray -> (0 until value.length()).asSequence()
                .firstNotNullOfOrNull { index -> findString(value.opt(index), key) }
            else -> null
        }
    }

    private fun findBoolean(value: Any?, key: String): Boolean? {
        return when (value) {
            is JSONObject -> {
                (value.opt(key) as? Boolean)
                    ?: value.keys().asSequence().firstNotNullOfOrNull { child ->
                        findBoolean(value.opt(child), key)
                    }
            }
            is JSONArray -> (0 until value.length()).asSequence()
                .firstNotNullOfOrNull { index -> findBoolean(value.opt(index), key) }
            else -> null
        }
    }

    private const val MAX_REDIRECTS = 8
    private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
}

class UnlockTestStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): Map<UnlockService, UnlockTestResult> {
        val pending = UnlockService.entries.associateWith { service ->
            UnlockTestResult(service)
        }
        val raw = preferences.getString(KEY_RESULTS, null)
        if (raw.isNullOrBlank()) return pending
        val decoded = ResilientJsonArray.decode(raw) { value ->
            val serviceId = value.optString("service").trim()
            val service = UnlockService.fromId(serviceId)
                ?: throw IllegalArgumentException("Unknown unlock service")
            val state = UnlockState.entries.firstOrNull {
                it.name == value.optString("state")
            } ?: throw IllegalArgumentException("Invalid unlock state")
            if (state == UnlockState.TESTING || state == UnlockState.PENDING) {
                throw IllegalArgumentException("Transient unlock state")
            }
            val region = value.optString("region")
                .trim()
                .uppercase(Locale.ROOT)
                .takeIf(::validRegionCode)
            val note = value.optString("note")
                .trim()
                .take(80)
                .takeIf(String::isNotBlank)
            val checkedAt = value.optLong("checkedAt", 0L).coerceAtLeast(0L)
            UnlockTestResult(
                service = service,
                state = state,
                region = region,
                note = note,
                checkedAt = checkedAt,
            )
        }
        return pending + decoded.items.associateBy(UnlockTestResult::service)
    }

    fun save(results: Map<UnlockService, UnlockTestResult>) {
        val array = JSONArray()
        UnlockService.entries.forEach { service ->
            val result = results[service] ?: return@forEach
            if (result.state == UnlockState.PENDING ||
                result.state == UnlockState.TESTING
            ) {
                return@forEach
            }
            array.put(
                JSONObject()
                    .put("service", service.id)
                    .put("state", result.state.name)
                    .put("region", result.region.orEmpty())
                    .put("note", result.note.orEmpty())
                    .put("checkedAt", result.checkedAt),
            )
        }
        preferences.edit().putString(KEY_RESULTS, array.toString()).apply()
    }

    companion object {
        private const val PREFERENCES_NAME = "unlock_test_results"
        private const val KEY_RESULTS = "results"
    }
}

internal fun normalizeRegionCode(raw: String?): String? {
    val code = raw?.trim()?.uppercase(Locale.ROOT)?.takeIf(::validRegionCode)
    return code
}

private fun validRegionCode(code: String): Boolean =
    code.length in 2..3 && code.all { it in 'A'..'Z' }

internal fun unlockRegionLabel(raw: String?): String {
    val code = normalizeRegionCode(raw) ?: return ""
    val alpha2 = when (code.length) {
        2 -> code.takeIf { it in Locale.getISOCountries().toSet() }
        3 -> ALPHA3_TO_ALPHA2[code]
        else -> null
    }
    if (alpha2 == null) return code
    val first = Character.toChars(0x1F1E6 + (alpha2[0] - 'A'))
    val second = Character.toChars(0x1F1E6 + (alpha2[1] - 'A'))
    return "${String(first)}${String(second)}$code"
}

private val ALPHA3_TO_ALPHA2 = mapOf(
    "ARE" to "AE",
    "ARG" to "AR",
    "AUS" to "AU",
    "AUT" to "AT",
    "BEL" to "BE",
    "BGD" to "BD",
    "BGR" to "BG",
    "BLR" to "BY",
    "BRA" to "BR",
    "CAN" to "CA",
    "CHE" to "CH",
    "CHL" to "CL",
    "CHN" to "CN",
    "COL" to "CO",
    "CUB" to "CU",
    "CZE" to "CZ",
    "DEU" to "DE",
    "DNK" to "DK",
    "EGY" to "EG",
    "ESP" to "ES",
    "EST" to "EE",
    "FIN" to "FI",
    "FRA" to "FR",
    "GBR" to "GB",
    "GRC" to "GR",
    "HKG" to "HK",
    "HRV" to "HR",
    "HUN" to "HU",
    "IDN" to "ID",
    "IND" to "IN",
    "IRL" to "IE",
    "IRN" to "IR",
    "ISR" to "IL",
    "ITA" to "IT",
    "JPN" to "JP",
    "KAZ" to "KZ",
    "KHM" to "KH",
    "KOR" to "KR",
    "LKA" to "LK",
    "LTU" to "LT",
    "LUX" to "LU",
    "LVA" to "LV",
    "MAC" to "MO",
    "MAR" to "MA",
    "MEX" to "MX",
    "MYS" to "MY",
    "NGA" to "NG",
    "NLD" to "NL",
    "NOR" to "NO",
    "NZL" to "NZ",
    "PAK" to "PK",
    "PER" to "PE",
    "PHL" to "PH",
    "POL" to "PL",
    "PRK" to "KP",
    "PRT" to "PT",
    "QAT" to "QA",
    "ROU" to "RO",
    "RUS" to "RU",
    "SAU" to "SA",
    "SGP" to "SG",
    "SRB" to "RS",
    "SVK" to "SK",
    "SVN" to "SI",
    "SWE" to "SE",
    "SYR" to "SY",
    "THA" to "TH",
    "TUN" to "TN",
    "TUR" to "TR",
    "TWN" to "TW",
    "UKR" to "UA",
    "USA" to "US",
    "VEN" to "VE",
    "VNM" to "VN",
    "ZAF" to "ZA",
)
