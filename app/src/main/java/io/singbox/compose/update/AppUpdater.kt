package io.singbox.compose.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.singbox.compose.BuildConfig
import io.singbox.compose.core.ConnectionStateBus
import io.singbox.compose.core.ServiceController
import io.singbox.compose.core.VpnStatus
import io.singbox.compose.data.HttpFetcher
import io.singbox.compose.data.HttpRequestSpec
import io.singbox.compose.data.NetworkHttpStatusException
import io.singbox.compose.data.NetworkTimeoutException
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

data class AppUpdate(
    val version: String,
    val tag: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSize: Long,
    val expectedSha256: String? = null,
    val assetName: String = "",
)

data class AppUpdateCheck(
    val update: AppUpdate?,
    val endpoints: List<UpdateEndpointResult>,
    val error: String? = null,
)

class AppUpdater(private val context: Context) {
    private val network = HttpFetcher.create()

    suspend fun findLatestUpdate(
        accelerators: List<UpdateAccelerator>,
        selectedEndpointId: String? = null,
    ): AppUpdateCheck = withContext(Dispatchers.IO) {
        val endpoints = probeEndpointsInternal(LATEST_RELEASE_URL, accelerators)
        if (selectedEndpointId != null &&
            endpoints.none { it.available && it.accelerator.id == selectedEndpointId }
        ) {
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

        // Accelerator endpoints transport release bytes only. Update metadata
        // and its trusted digest always come directly from the official GitHub
        // API and are never accepted from a third-party proxy.
        val update = try {
            fetchLatestUpdateOfficial()
        } catch (failure: Exception) {
            return@withContext AppUpdateCheck(
                update = null,
                endpoints = endpoints,
                error = "检查更新失败：${failure.message ?: "官方更新服务不可用"}",
            )
        }
        return@withContext AppUpdateCheck(update = update, endpoints = endpoints)
    }

    suspend fun probeEndpoints(
        targetUrl: String,
        accelerators: List<UpdateAccelerator>,
    ): List<UpdateEndpointResult> = probeEndpointsInternal(targetUrl, accelerators)

    private suspend fun fetchLatestUpdateOfficial(): AppUpdate? {
        val releases = try {
            network.getJsonArray(
                HttpRequestSpec(
                    url = LATEST_RELEASES_URL,
                    connectTimeoutMs = CONNECT_TIMEOUT_MS,
                    readTimeoutMs = READ_TIMEOUT_MS,
                    maxResponseBytes = MAX_JSON_SIZE,
                    accept = "application/vnd.github+json",
                    userAgent = "mh-box/${BuildConfig.VERSION_NAME}",
                    allowedRedirectHosts = setOf("api.github.com"),
                ),
            )
        } catch (failure: NetworkHttpStatusException) {
            if (failure.statusCode == 404) {
                error("无法访问公开的 GitHub Release，请确认仓库可公开访问")
            }
            throw failure
        }
        return UpdateSecurity.parseLatestRelease(releases, installedVersionName())
    }

    private fun installedVersionName(): String = runCatching {
        context.packageManager
            .getPackageInfo(context.packageName, 0)
            .versionName
            ?.trim()
            ?.takeIf(String::isNotBlank)
    }.getOrNull() ?: BuildConfig.VERSION_NAME

    suspend fun download(
        update: AppUpdate,
        accelerators: List<UpdateAccelerator>,
        onEndpoint: suspend (UpdateAccelerator) -> Unit,
        onProgress: suspend (Int?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (accelerators.isEmpty()) {
            error("没有可用的下载线路，请先重新检测延迟")
        }
        UpdateSecurity.validateUpdateForDownload(update)
        val directory = File(context.cacheDir, UPDATE_DIRECTORY).apply { mkdirs() }
        val published = File(directory, UpdateSecurity.PUBLISHED_APK_NAME)
        var lastFailure: Exception? = null

        for (accelerator in accelerators) {
            val staging = File(directory, "staging-${UUID.randomUUID()}").apply { mkdirs() }
            val candidate = File(staging, "candidate.apk")
            val partial = File(staging, "candidate.apk.part")
            try {
                onEndpoint(accelerator)
                onProgress(null)
                return@withContext downloadFromEndpoint(
                    update = update,
                    accelerator = accelerator,
                    candidate = candidate,
                    partial = partial,
                    published = published,
                    onProgress = onProgress,
                )
            } catch (cancelled: CancellationException) {
                staging.deleteRecursively()
                throw cancelled
            } catch (failure: Exception) {
                lastFailure = failure
            } finally {
                staging.deleteRecursively()
            }
        }
        error("所有下载线路均失败：${lastFailure?.message ?: "未知错误"}")
    }

    private suspend fun downloadFromEndpoint(
        update: AppUpdate,
        accelerator: UpdateAccelerator,
        candidate: File,
        partial: File,
        published: File,
        onProgress: suspend (Int?) -> Unit,
    ): File {
        UpdateSecurity.validateUpdateForDownload(update)
        val downloaded = network.download(
            request = HttpRequestSpec(
                url = buildAcceleratedUrl(update.apkUrl, accelerator),
                connectTimeoutMs = CONNECT_TIMEOUT_MS,
                readTimeoutMs = READ_TIMEOUT_MS,
                maxResponseBytes = UpdateSecurity.MAX_APK_SIZE,
                accept = "application/octet-stream, */*;q=0.8",
                userAgent = "mh-box/${BuildConfig.VERSION_NAME}",
                headers = mapOf("Accept-Encoding" to "identity"),
            ),
            temporaryFile = partial,
            targetFile = candidate,
            onProgress = onProgress,
        )
        val archiveIdentity = readApkIdentity(downloaded)
        val installedIdentity = readInstalledIdentity()
        UpdateSecurity.validateAndPublish(
            candidate = downloaded,
            published = published,
            update = update,
            archiveIdentity = archiveIdentity,
            installedIdentity = installedIdentity,
        )
        return published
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
                maxResponseBytes = UpdateSecurity.MAX_APK_SIZE,
                accept = "application/vnd.github+json, application/octet-stream;q=0.9, */*;q=0.8",
                userAgent = "mh-box/${BuildConfig.VERSION_NAME}",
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

    suspend fun install(apk: File): Unit = withContext(Dispatchers.IO) {
        require(apk.isFile) { "更新 APK 已不存在，请重新下载" }
        val archiveIdentity = readApkIdentity(apk)
        val installedIdentity = readInstalledIdentity()
        UpdateSecurity.validateInstallCompatibility(archiveIdentity, installedIdentity)
        val status = ConnectionStateBus.state.value.status
        if (status == VpnStatus.CONNECTED || status == VpnStatus.CONNECTING) {
            ServiceController.stop(context.applicationContext)
        }

        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL,
        ).apply {
            setSize(apk.length())
        }
        val sessionId = installer.createSession(params)
        UpdateInstallBus.start(sessionId)
        val session = installer.openSession(sessionId)
        var committed = false
        try {
            FileInputStream(apk).use { input ->
                session.openWrite("base.apk", 0L, apk.length()).use { output ->
                    input.copyTo(output, DEFAULT_BUFFER_SIZE)
                    session.fsync(output)
                }
            }
            val callback = UpdateInstallReceiver.callback(
                context.applicationContext,
                sessionId,
            )
            session.commit(callback.intentSender)
            committed = true
        } catch (cancelled: CancellationException) {
            UpdateInstallBus.fail(sessionId, "安装已取消")
            throw cancelled
        } catch (failure: Exception) {
            UpdateInstallBus.fail(
                sessionId,
                failure.message?.takeIf(String::isNotBlank) ?: "无法启动系统安装会话",
            )
            throw failure
        } finally {
            if (!committed) {
                runCatching { session.abandon() }
            }
            runCatching { session.close() }
        }
    }

    private fun readApkIdentity(apk: File): ApkIdentity {
        val packageManager = context.packageManager
        val flags = packageFlags()
        val archive = packageManager.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: error("无法读取下载的 APK")
        return archive.identity()
    }

    private fun readInstalledIdentity(): ApkIdentity {
        val installed = context.packageManager.getPackageInfo(
            context.packageName,
            packageFlags(),
        )
        return installed.identity()
    }

    private fun packageFlags(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }

    private fun PackageInfo.identity(): ApkIdentity = ApkIdentity(
        packageName = packageName,
        versionCode = versionCode(this),
        signerHashes = signerHashes(this),
    )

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
        const val LATEST_RELEASES_URL =
            "https://api.github.com/repos/bydeng/mh-box/releases?per_page=30"
        private const val UPDATE_DIRECTORY = "updates"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val PROBE_TIMEOUT_MS = 8_000
        private const val PROBE_BYTES = 1_024
        private const val MAX_JSON_SIZE = 1024L * 1024L
    }
}
