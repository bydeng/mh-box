package io.singbox.compose.data

import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Downloads complete remote mihomo profiles; validation is done by the Go engine. */
object MihomoProfileImporter {
    private const val MAX_PROFILE_BYTES = 8 * 1024 * 1024
    private val network = HttpFetcher.create()

    suspend fun download(url: String): String = withContext(Dispatchers.IO) {
        val content = network.getText(
            HttpRequestSpec(
                url = url.trim(),
                connectTimeoutMs = 12_000,
                readTimeoutMs = 25_000,
                maxResponseBytes = MAX_PROFILE_BYTES.toLong(),
                accept = "application/yaml,text/yaml,text/plain,*/*",
                userAgent = "SBC-BOX/0.1 mihomo",
            ),
        ).trim()
        require(content.isNotEmpty()) { "mihomo 配置为空" }
        require(!content.contains("://") || content.contains(':') && content.contains('\n')) {
            "该链接返回的不是完整 mihomo YAML 配置"
        }
        content
    }

    fun sha256(content: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(content.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
}
