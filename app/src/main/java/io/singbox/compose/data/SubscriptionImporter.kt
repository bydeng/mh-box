package io.singbox.compose.data

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object SubscriptionImporter {
    private val network = HttpFetcher.create()

    suspend fun fetch(url: String): List<ProxyProfile> = withContext(Dispatchers.IO) {
        val content = network.getText(
            HttpRequestSpec(
                url = url.trim(),
                connectTimeoutMs = 12_000,
                readTimeoutMs = 18_000,
                maxResponseBytes = MAX_SUBSCRIPTION_SIZE.toLong(),
                accept = "*/*",
                userAgent = "mh-box/0.1",
            ),
        )
        ShareLinkParser.parseMany(content)
    }

    fun nameFromUrl(url: String): String = runCatching {
        val uri = URI(url)
        val segment = uri.path
            ?.trimEnd('/')
            ?.substringAfterLast('/')
            ?.takeIf { it.isNotBlank() }
        segment
            ?.let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: uri.host
            ?: "订阅"
    }.getOrDefault("订阅")

    private const val MAX_SUBSCRIPTION_SIZE = 8 * 1024 * 1024
}
