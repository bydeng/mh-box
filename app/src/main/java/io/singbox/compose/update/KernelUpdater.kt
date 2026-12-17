package io.singbox.compose.update

import io.singbox.compose.BuildConfig
import io.singbox.compose.data.DEFAULT_JSON_MAX_BYTES
import io.singbox.compose.data.HttpFetcher
import io.singbox.compose.data.HttpRequestSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class KernelRelease(
    val version: String,
    val publishedAt: String,
    val releaseNotes: String,
    val updateAvailable: Boolean,
)

class KernelUpdater {
    private val network = HttpFetcher.create()

    suspend fun check(currentVersion: String): KernelRelease = withContext(Dispatchers.IO) {
        val release = network.getJson(
            HttpRequestSpec(
                url = LATEST_RELEASE_URL,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 20_000,
                maxResponseBytes = DEFAULT_JSON_MAX_BYTES,
                accept = "application/vnd.github+json",
                userAgent = "SBC-BOX/${BuildConfig.VERSION_NAME}",
            ),
        )
        val version = release.optString("tag_name").removePrefix("v").trim()
        KernelRelease(
            version = version,
            publishedAt = release.optString("published_at"),
            releaseNotes = release.opt("body")
                ?.takeUnless { it == org.json.JSONObject.NULL }
                ?.toString()
                ?.trim()
                .orEmpty(),
            updateAvailable = VersionComparator.isNewer(version, currentVersion),
        )
    }

    private companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/MetaCubeX/mihomo/releases/latest"
    }
}
