package io.singbox.compose.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import io.singbox.compose.BuildConfig
import io.singbox.compose.data.HttpFetcher
import io.singbox.compose.data.HttpRequestSpec
import io.singbox.compose.data.NetworkHttpStatusException
import io.singbox.compose.data.NetworkTimeoutException
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class AppUpdate(
    val version: String,
    val tag: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSize: Long,
)

data class AppUpdateCheck(
    val update: AppUpdate?,
    val endpoints: List<UpdateEndpointResult>,
    val error: String? = null,
)

private data class EndpointFetchOutcome(
    val update: AppUpdate? = null,
    val failure: Exception? = null,
)

class AppUpdater(private val context: Context) {
    private val network = HttpFetcher.create()

    suspend fun findLatestUpdate(
        accelerators: List<UpdateAccelerator>,
        selectedEndpointId: String? = null,
    ): AppUpdateCheck = withContext(Dispatchers.IO) {
        val endpoints = probeEndpointsInternal(LATEST_RELEASE_URL, accelerators)
        val available = endpoints.filter { it.available }
        if (available.isEmpty()) {
            error("无法访问 GitHub 更新服务，请检查网络或添加可用的加速地址")
        }
        val fetchOrder = updateEndpointFetchOrder(endpoints, selectedEndpointId)
        if (selectedEndpointId != null && fetchOrder.isEmpty()) {
            val selectedName = endpoints
                .firstOrNull { it.accelerator.id == selectedEndpointId }
                ?.accelerator
                ?.name
                ?: "所选线路"
            return@withContext AppUpdateCheck(
                update = null,
                endpoints = endpoints,
                error = "$selectedName 当前不可用，请改选其他线路或切换自动选择",
            )
        }

        val outcomes = coroutineScope {
            fetchOrder.map { accelerator ->
                async(Dispatchers.IO) {
                    try {
                        EndpointFetchOutcome(update = fetchLatestUpdate(accelerator))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        EndpointFetchOutcome(failure = failure)
                    }
                }
            }.awaitAll()
        }
        val newest = outcomes
            .mapNotNull { it.update }
            .maxWithOrNull { first, second ->
                VersionComparator.compare(first.version, second.version)
            }
        if (newest != null) {
            return@withContext AppUpdateCheck(newest, endpoints)
        }
        if (outcomes.any { it.failure == null }) {
            return@withContext AppUpdateCheck(null, endpoints)
        }
        val lastFailure = outcomes.mapNotNull { it.failure }.firstOrNull()
        if (selectedEndpointId != null) {
            return@withContext AppUpdateCheck(
                update = null,
                endpoints = endpoints,
                error = "所选线路检查更新失败：${lastFailure?.message ?: "未知错误"}",
            )
        }
        error("检查更新失败：${lastFailure?.message ?: "所有线路均不可用"}")
    }

    suspend fun probeEndpoints(
        targetUrl: String,
        accelerators: List<UpdateAccelerator>,
    ): List<UpdateEndpointResult> = probeEndpointsInternal(targetUrl, accelerators)

    private suspend fun fetchLatestUpdate(accelerator: UpdateAccelerator): AppUpdate? {
        val release = try {
            network.getJson(
                HttpRequestSpec(
                    url = buildAcceleratedUrl(LATEST_RELEASE_URL, accelerator),
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                    readTimeoutMs = READ_TIMEOUT_MS,
                    maxResponseBytes = MAX_JSON_SIZE,
                    accept = "application/vnd.github+json",
                    userAgent = "SBC-BOX/${BuildConfig.VERSION_NAME}",
                ),
            )
        } catch (failure: NetworkHttpStatusException) {
            if (failure.statusCode == 404) {
                error("无法访问公开的 GitHub Release，请确认仓库可公开访问")
            }
            throw failure
        }
        val tag = release.optString("tag_name").trim()
        if (tag.isBlank()) error("更新接口返回内容无效")
        val version = tag.removePrefix("v").trim()
        if (!VersionComparator.isNewer(version, BuildConfig.VERSION_NAME)) {
            return null
        }
        val assets = release.optJSONArray("assets")
            ?: error("最新版本没有可下载的文件")
        val apkAsset = buildList {
            for (index in 0 until assets.length()) {
                add(assets.getJSONObject(index))
            }
        }.firstOrNull {
            it.optString("name").endsWith(".apk", ignoreCase = true)
        } ?: error("最新版本没有 APK 文件")
        val apkUrl = apkAsset.getString("browser_download_url").trim()
        if (!apkUrl.startsWith("https://", ignoreCase = true)) {
            error("更新接口返回了不安全的下载地址")
        }

        return AppUpdate(
            version = version,
            tag = tag,
            releaseNotes = release.opt("body")
                ?.takeUnless { it == JSONObject.NULL }
                ?.toString()
                ?.trim()
                .orEmpty(),
            apkUrl = apkUrl,
            apkSize = apkAsset.optLong("size"),
        )
    }

    suspend fun download(
        update: AppUpdate,
        accelerators: List<UpdateAccelerator>,
        onEndpoint: suspend (UpdateAccelerator) -> Unit,
        onProgress: suspend (Int?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (accelerators.isEmpty()) {
            error("没有可用的下载线路，请先重新检测延迟")
        }
        val directory = File(context.cacheDir, UPDATE_DIRECTORY).apply { mkdirs() }
        val target = File(directory, "SBC-BOX-${update.version}.apk")
        val partial = File(directory, "${target.name}.part")
        var lastFailure: Exception? = null

        for (accelerator in accelerators) {
            partial.delete()
            try {
                onEndpoint(accelerator)
                onProgress(null)
                return@withContext downloadFromEndpoint(
                    update = update,
                    accelerator = accelerator,
                    target = target,
                    partial = partial,
                    onProgress = onProgress,
                )
            } catch (cancelled: CancellationException) {
                partial.delete()
                throw cancelled
            } catch (failure: Exception) {
                partial.delete()
                lastFailure = failure
            }
        }
        error("所有下载线路均失败：${lastFailure?.message ?: "未知错误"}")
    }

    private suspend fun downloadFromEndpoint(
        update: AppUpdate,
        accelerator: UpdateAccelerator,
        target: File,
        partial: File,
        onProgress: suspend (Int?) -> Unit,
    ): File {
        if (update.apkSize > MAX_APK_SIZE) {
            error("更新 APK 超过允许的大小")
        }
        val downloaded = network.download(
            request = HttpRequestSpec(
                url = buildAcceleratedUrl(update.apkUrl, accelerator),
                connectTimeoutMs = CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
                maxResponseBytes = MAX_APK_SIZE,
                accept = "application/octet-stream, */*;q=0.8",
                userAgent = "SBC-BOX/${BuildConfig.VERSION_NAME}",
                headers = mapOf("Accept-Encoding" to "identity"),
            ),
            temporaryFile = partial,
            targetFile = target,
            onProgress = onProgress,
        )
        try {
            if (downloaded.length() < MIN_APK_SIZE) error("下载的 APK 文件不完整")
            validateDownloadedApk(downloaded)
            return downloaded
        } catch (failure: Exception) {
            downloaded.delete()
            throw failure
        } finally {
            partial.delete()
        }
    }

    private suspend fun probeEndpointsInternal(
        targetUrl: String,
        accelerators: List<UpdateAccelerator>,
    ): List<UpdateEndpointResult> = coroutineScope {
        accelerators.map { accelerator ->
            async(Dispatchers.IO) {
                probeEndpoint(targetUrl, accelerator)
            }
        }.awaitAll().let(::sortUpdateEndpointResults)
    }

    private suspend fun probeEndpoint(
        targetUrl: String,
        accelerator: UpdateAccelerator,
    ): UpdateEndpointResult {
        val startedAt = System.nanoTime()
        return try {
            val request = HttpRequestSpec(
                url = buildAcceleratedUrl(targetUrl, accelerator),
                connectTimeoutMs = PROBE_TIMEOUT_MS,
                readTimeoutMs = PROBE_TIMEOUT_MS,
                maxResponseBytes = MAX_APK_SIZE,
                accept = "application/vnd.github+json, application/octet-stream;q=0.9, */*;q=0.8",
                userAgent = "SBC-BOX/${BuildConfig.VERSION_NAME}",
                headers = mapOf(
                    "Range" to "bytes=0-1023",
                    "Accept-Encoding" to "identity",
                ),
            )
            val buffer = network.readPrefix(request, PROBE_BYTES)
            val received = buffer.size
            if (received == 0) error("返回内容为空")
            when {
                targetUrl.substringBefore('?').endsWith(".apk", ignoreCase = true) -> {
                    if (received < 2 ||
                        buffer[0] != 'P'.code.toByte() ||
                        buffer[1] != 'K'.code.toByte()
                    ) {
                        error("返回内容不是有效的 APK")
                    }
                }
                targetUrl.contains("api.github.com/repos/") -> {
                    val firstContent = buffer.take(received)
                        .firstOrNull { !it.toInt().toChar().isWhitespace() }
                    if (firstContent != '{'.code.toByte()) {
                        error("返回内容不是有效的 JSON")
                    }
                }
            }
            val latencyMs = ((System.nanoTime() - startedAt) / 1_000_000L)
                .coerceAtLeast(1L)
            UpdateEndpointResult(
                accelerator = accelerator,
                latencyMs = latencyMs,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            UpdateEndpointResult(
                accelerator = accelerator,
                latencyMs = null,
                error = when (failure) {
                    is NetworkTimeoutException -> "连接超时"
                    else -> failure.message?.takeIf { it.isNotBlank() } ?: "连接失败"
                },
            )
        }
    }

    fun canInstallPackages(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
        return intent.takeIf {
            it.resolveActivity(context.packageManager) != null
        } ?: Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
    }

    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, APK_MIME_TYPE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun validateDownloadedApk(apk: File) {
        val packageManager = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: error("无法读取下载的 APK")
        if (archive.packageName != context.packageName) {
            error("下载文件的包名不匹配")
        }
        val installed = packageManager.getPackageInfo(context.packageName, flags)
        if (versionCode(archive) <= versionCode(installed)) {
            error("下载的 APK 版本不高于当前版本")
        }
        val installedSigners = signerHashes(installed)
        val archiveSigners = signerHashes(archive)
        if (installedSigners.isEmpty() || installedSigners != archiveSigners) {
            error("APK 签名与当前版本不一致，无法覆盖安装")
        }
    }

    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    private fun signerHashes(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners.orEmpty()
        } else {
            @Suppress("DEPRECATION")
            info.signatures.orEmpty()
        }
        return signatures.mapTo(mutableSetOf()) { signature ->
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        }
    }

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/bydeng/mh-box/releases/latest"
        private const val UPDATE_DIRECTORY = "updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val PROBE_TIMEOUT_MS = 8_000
        private const val PROBE_BYTES = 1_024
        private const val MAX_JSON_SIZE = 1024L * 1024L
        private const val MAX_APK_SIZE = 256L * 1024L * 1024L
        private const val MIN_APK_SIZE = 1_000_000L
    }
}
