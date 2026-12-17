package io.singbox.compose.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray

data class HttpRequestSpec(
    val url: String,
    val connectTimeoutMs: Int,
    val readTimeoutMs: Int,
    val maxResponseBytes: Long,
    val maxRedirects: Int = DEFAULT_MAX_REDIRECTS,
    val accept: String = "*/*",
    val userAgent: String = DEFAULT_USER_AGENT,
    val headers: Map<String, String> = emptyMap(),
    val allowedRedirectHosts: Set<String>? = null,
)

sealed class NetworkException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

class InvalidNetworkUrlException(
    message: String,
    cause: Throwable? = null,
) : NetworkException(message, cause)

class InsecureNetworkUrlException(
    message: String,
) : NetworkException(message)

class TooManyNetworkRedirectsException(
    message: String,
) : NetworkException(message)

class NetworkHttpStatusException(
    val statusCode: Int,
    message: String,
) : NetworkException(message)

class NetworkResponseTooLargeException(
    val limitBytes: Long,
    message: String,
) : NetworkException(message)

class NetworkTimeoutException(
    message: String,
    cause: Throwable? = null,
) : NetworkException(message, cause)

class NetworkConnectionException(
    message: String,
    cause: Throwable? = null,
) : NetworkException(message, cause)

/**
 * The single HTTP/HTTPS contract used by subscriptions, rule sets and app or
 * kernel updates. It preserves AppNetworking's dynamic local Mixed proxy path,
 * follows redirects manually and rejects every HTTPS -> non-HTTPS downgrade.
 */
object HttpFetcher {
    fun create(
        connectionFactory: (URL) -> HttpURLConnection = AppNetworking::openConnection,
    ): NetworkClient = DefaultNetworkClient(connectionFactory)
}

interface NetworkClient {
    suspend fun getBytes(request: HttpRequestSpec): ByteArray

    suspend fun getText(request: HttpRequestSpec): String

    suspend fun getJson(request: HttpRequestSpec): JSONObject

    suspend fun getJsonArray(request: HttpRequestSpec): JSONArray

    suspend fun readPrefix(
        request: HttpRequestSpec,
        maxBytes: Int,
    ): ByteArray

    suspend fun download(
        request: HttpRequestSpec,
        temporaryFile: File,
        targetFile: File,
        onProgress: suspend (Int?) -> Unit = {},
    ): File
}

private class DefaultNetworkClient(
    private val connectionFactory: (URL) -> HttpURLConnection,
) : NetworkClient {
    override suspend fun getBytes(request: HttpRequestSpec): ByteArray =
        withContext(Dispatchers.IO) {
            val connection = open(request)
            try {
                readBounded(connection, request.maxResponseBytes)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: NetworkException) {
                throw error
            } catch (error: IOException) {
                throw mapIoFailure(error, "读取响应失败")
            } finally {
                connection.disconnect()
            }
        }

    override suspend fun getText(request: HttpRequestSpec): String =
        getBytes(request).toString(Charsets.UTF_8)

    override suspend fun getJson(request: HttpRequestSpec): JSONObject {
        val text = getText(request).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return try {
            JSONObject(text)
        } catch (error: Exception) {
            throw NetworkConnectionException("服务器返回的内容不是有效 JSON", error)
        }
    }

    override suspend fun getJsonArray(request: HttpRequestSpec): JSONArray {
        val text = getText(request).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return try {
            JSONArray(text)
        } catch (error: Exception) {
            throw NetworkConnectionException("服务器返回的内容不是有效 JSON 数组", error)
        }
    }

    override suspend fun readPrefix(
        request: HttpRequestSpec,
        maxBytes: Int,
    ): ByteArray = withContext(Dispatchers.IO) {
        require(maxBytes >= 0) { "maxBytes 不能为负数" }
        val connection = open(request)
        try {
            val output = java.io.ByteArrayOutputStream(minOf(maxBytes, 16 * 1024))
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                while (output.size() < maxBytes) {
                    currentCoroutineContext().ensureActive()
                    val wanted = minOf(buffer.size, maxBytes - output.size())
                    val count = input.read(buffer, 0, wanted)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
            output.toByteArray()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: NetworkException) {
            throw error
        } catch (error: IOException) {
            throw mapIoFailure(error, "读取响应失败")
        } finally {
            connection.disconnect()
        }
    }

    override suspend fun download(
        request: HttpRequestSpec,
        temporaryFile: File,
        targetFile: File,
        onProgress: suspend (Int?) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val parent = targetFile.parentFile
            ?: throw InvalidNetworkUrlException("下载目标目录无效")
        if (!parent.exists() && !parent.mkdirs()) {
            throw NetworkConnectionException("无法创建下载目录")
        }
        temporaryFile.parentFile?.mkdirs()
        val connection = open(request)
        var completed = false
        try {
            val contentLength = connection.contentLengthLong
            if (contentLength > request.maxResponseBytes) {
                throw NetworkResponseTooLargeException(
                    limitBytes = request.maxResponseBytes,
                    message = "下载内容超过大小限制",
                )
            }
            var copied = 0L
            var lastProgress = -1
            onProgress(null)
            connection.inputStream.use { input ->
                FileOutputStream(temporaryFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        copied += count
                        if (copied > request.maxResponseBytes) {
                            throw NetworkResponseTooLargeException(
                                limitBytes = request.maxResponseBytes,
                                message = "下载内容超过大小限制",
                            )
                        }
                        output.write(buffer, 0, count)
                        if (contentLength > 0) {
                            val progress = ((copied * 100L) / contentLength)
                                .toInt()
                                .coerceIn(0, 100)
                            if (progress != lastProgress) {
                                lastProgress = progress
                                onProgress(progress)
                            }
                        }
                    }
                    output.flush()
                    output.fd.sync()
                }
            }
            replaceAtomically(temporaryFile, targetFile)
            completed = true
            targetFile
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: NetworkException) {
            throw error
        } catch (error: IOException) {
            throw mapIoFailure(error, "下载失败")
        } finally {
            connection.disconnect()
            if (!completed) temporaryFile.delete()
        }
    }

    private suspend fun open(request: HttpRequestSpec): HttpURLConnection {
        var url = parseHttpsUrl(request.url, initial = true)
        enforceAllowedHost(url, request.allowedRedirectHosts, initial = true)
        val initialHost = url.host.lowercase()
        val initialPort = url.port
        repeat(request.maxRedirects + 1) { redirect ->
            currentCoroutineContext().ensureActive()
            val connection = try {
                connectionFactory(url).apply {
                    connectTimeout = request.connectTimeoutMs
                    readTimeout = request.readTimeoutMs
                    instanceFollowRedirects = false
                    useCaches = false
                    setRequestProperty("Accept", request.accept)
                    setRequestProperty("User-Agent", request.userAgent)
                    request.headers.forEach { (name, value) ->
                        val sensitive = name.equals("Authorization", true) ||
                            name.equals("Proxy-Authorization", true) ||
                            name.equals("Cookie", true)
                        val sameOrigin = url.host.equals(initialHost, true) &&
                            url.port == initialPort
                        if (!sensitive || sameOrigin) {
                            setRequestProperty(name, value)
                        }
                    }
                }
            } catch (error: Exception) {
                throw mapIoFailure(error, "无法创建网络连接")
            }
            val code = try {
                connection.responseCode
            } catch (cancelled: CancellationException) {
                connection.disconnect()
                throw cancelled
            } catch (error: IOException) {
                connection.disconnect()
                throw mapIoFailure(error, "网络请求失败")
            }
            if (code in REDIRECT_CODES) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                if (location.isNullOrBlank()) {
                    throw NetworkConnectionException("服务器返回了无效跳转")
                }
                if (redirect >= request.maxRedirects) {
                    throw TooManyNetworkRedirectsException("网络请求跳转次数过多")
                }
                url = try {
                    URL(url, location)
                } catch (error: Exception) {
                    throw InvalidNetworkUrlException("服务器返回了无效跳转地址", error)
                }
                url = parseHttpsUrl(url.toString(), initial = false)
                enforceAllowedHost(url, request.allowedRedirectHosts, initial = false)
            } else {
                if (code !in 200..299) {
                    connection.disconnect()
                    throw NetworkHttpStatusException(code, "服务器返回 HTTP $code")
                }
                return connection
            }
        }
        throw TooManyNetworkRedirectsException("网络请求跳转次数过多")
    }

    private suspend fun readBounded(
        connection: HttpURLConnection,
        limit: Long,
    ): ByteArray {
        val declared = connection.contentLengthLong
        if (declared > limit) {
            throw NetworkResponseTooLargeException(
                limitBytes = limit,
                message = "响应内容超过大小限制",
            )
        }
        val initial = declared.takeIf { it in 1..Int.MAX_VALUE }?.toInt() ?: 16 * 1024
        val output = java.io.ByteArrayOutputStream(
            initial.coerceIn(16 * 1024, MAX_INITIAL_BUFFER),
        )
        connection.inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size().toLong() + count > limit) {
                    throw NetworkResponseTooLargeException(
                        limitBytes = limit,
                        message = "响应内容超过大小限制",
                    )
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private fun parseHttpsUrl(raw: String, initial: Boolean): URL {
        val url = try {
            URL(raw.trim())
        } catch (error: Exception) {
            throw InvalidNetworkUrlException(
                if (initial) "网络地址格式不正确" else "服务器返回了无效跳转地址",
                error,
            )
        }
        if (!url.protocol.equals("https", ignoreCase = true)) {
            throw InsecureNetworkUrlException(
                if (initial) {
                    "为保证安全，地址必须使用 HTTPS"
                } else {
                    "已拒绝不安全的 HTTPS 降级跳转"
                },
            )
        }
        return url
    }

    private fun enforceAllowedHost(
        url: URL,
        allowedHosts: Set<String>?,
        initial: Boolean,
    ) {
        if (allowedHosts == null) return
        val allowed = allowedHosts.any { it.equals(url.host, ignoreCase = true) }
        if (!allowed) {
            throw InvalidNetworkUrlException(
                if (initial) "网络地址主机未获允许" else "服务器跳转到了未授权主机",
            )
        }
    }

    private fun mapIoFailure(error: Throwable, prefix: String): NetworkException = when (error) {
        is NetworkException -> error
        is SocketTimeoutException -> NetworkTimeoutException("$prefix：连接超时", error)
        else -> NetworkConnectionException(
            "$prefix：${error.message?.takeIf(String::isNotBlank) ?: "网络错误"}",
            error,
        )
    }

    private fun replaceAtomically(temporary: File, target: File) {
        try {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private companion object {
        val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        const val MAX_INITIAL_BUFFER = 8 * 1024 * 1024
    }
}

const val DEFAULT_MAX_REDIRECTS = 5
const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000
const val DEFAULT_READ_TIMEOUT_MS = 30_000
const val DEFAULT_JSON_MAX_BYTES = 1024L * 1024L
const val DEFAULT_USER_AGENT = "mh-box/0.1"
