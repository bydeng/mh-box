package io.singbox.compose.data

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpFetcherTest {
    @Test
    fun followsHttpsRedirectAndPreservesRequestHeaders() = runBlocking {
        val calls = mutableListOf<URL>()
        val connections = mutableListOf<FakeHttpConnection>()
        val client = HttpFetcher.create { url ->
            calls += url
            val redirected = url.path == "/latest"
            FakeHttpConnection(
                url = url,
                responseCode = if (redirected) 302 else 200,
                body = if (redirected) ByteArray(0) else "ok".toByteArray(),
                headers = if (redirected) {
                    mapOf("Location" to "/release.json")
                } else {
                    emptyMap()
                },
            ).also(connections::add)
        }

        val body = client.getText(
            request(
                url = "https://updates.example.test/latest",
                headers = mapOf("X-Test" to "1"),
            ),
        )

        assertEquals("ok", body)
        assertEquals(
            listOf(
                "https://updates.example.test/latest",
                "https://updates.example.test/release.json",
            ),
            calls.map(URL::toString),
        )
        assertTrue(connections.all { it.getRequestProperty("Accept") == "application/json" })
        assertTrue(connections.all { it.getRequestProperty("User-Agent") == "MHBOX-TEST" })
        assertTrue(connections.all { it.getRequestProperty("X-Test") == "1" })
    }

    @Test
    fun rejectsHttpsToHttpRedirect() = runBlocking {
        var calls = 0
        val client = HttpFetcher.create { url ->
            calls++
            FakeHttpConnection(
                url = url,
                responseCode = 302,
                body = ByteArray(0),
                headers = mapOf("Location" to "http://insecure.example.test/file"),
            )
        }

        val result = runCatching {
            client.getBytes(request("https://updates.example.test/start"))
        }

        assertTrue(result.exceptionOrNull() is InsecureNetworkUrlException)
        assertEquals(1, calls)
    }

    @Test
    fun rejectsRedirectOutsideAllowedOfficialHosts() = runBlocking {
        var calls = 0
        val client = HttpFetcher.create { url ->
            calls++
            FakeHttpConnection(
                url = url,
                responseCode = 302,
                body = ByteArray(0),
                headers = mapOf("Location" to "https://evil.example.test/release.json"),
            )
        }

        val result = runCatching {
            client.getBytes(
                request("https://api.github.com/repos/bydeng/mh-box/releases/latest")
                    .copy(allowedRedirectHosts = setOf("api.github.com")),
            )
        }

        assertTrue(result.exceptionOrNull() is InvalidNetworkUrlException)
        assertEquals(1, calls)
    }

    @Test
    fun stripsCredentialsOnCrossOriginRedirect() = runBlocking {
        val connections = mutableListOf<FakeHttpConnection>()
        val client = HttpFetcher.create { url ->
            val redirected = url.host == "origin.example.test"
            FakeHttpConnection(
                url = url,
                responseCode = if (redirected) 302 else 200,
                body = if (redirected) ByteArray(0) else "ok".toByteArray(),
                headers = if (redirected) {
                    mapOf("Location" to "https://cdn.example.test/file")
                } else {
                    emptyMap()
                },
            ).also(connections::add)
        }

        client.getText(
            request(
                url = "https://origin.example.test/start",
                headers = mapOf(
                    "Authorization" to "Bearer secret",
                    "Cookie" to "session=secret",
                    "X-Trace" to "kept",
                ),
            ),
        )

        assertEquals("Bearer secret", connections[0].getRequestProperty("Authorization"))
        assertEquals(null, connections[1].getRequestProperty("Authorization"))
        assertEquals(null, connections[1].getRequestProperty("Cookie"))
        assertEquals("kept", connections[1].getRequestProperty("X-Trace"))
    }

    @Test
    fun rejectsResponseAboveDeclaredOrStreamingLimit() = runBlocking {
        val declaredClient = HttpFetcher.create { url ->
            FakeHttpConnection(
                url = url,
                responseCode = 200,
                body = ByteArray(128),
                declaredLength = 128,
            )
        }
        val declared = runCatching {
            declaredClient.getBytes(request(maxBytes = 64))
        }
        assertTrue(declared.exceptionOrNull() is NetworkResponseTooLargeException)

        val streamingClient = HttpFetcher.create { url ->
            FakeHttpConnection(
                url = url,
                responseCode = 200,
                body = ByteArray(128),
                declaredLength = -1,
            )
        }
        val streaming = runCatching {
            streamingClient.getBytes(request(maxBytes = 64))
        }
        assertTrue(streaming.exceptionOrNull() is NetworkResponseTooLargeException)
    }

    @Test
    fun readsOnlyRequestedPrefixWithoutConsumingWholeResponse() = runBlocking {
        val client = HttpFetcher.create { url ->
            FakeHttpConnection(
                url = url,
                responseCode = 200,
                body = ByteArray(10_000) { index -> index.toByte() },
                declaredLength = 10_000,
            )
        }

        val prefix = client.readPrefix(
            request = request(maxBytes = 10_000),
            maxBytes = 32,
        )

        assertEquals(32, prefix.size)
        assertArrayEquals(ByteArray(32) { index -> index.toByte() }, prefix)
    }

    @Test
    fun failedDownloadLeavesExistingTargetUntouched() = runBlocking {
        val directory = Files.createTempDirectory("sbc-http-fetcher").toFile()
        val target = directory.resolve("update.apk")
        val temporary = directory.resolve("update.apk.part")
        target.writeText("old")
        val client = HttpFetcher.create { url ->
            FakeHttpConnection(
                url = url,
                responseCode = 200,
                body = ByteArray(128),
                declaredLength = -1,
            )
        }
        try {
            val result = runCatching {
                client.download(
                    request = request(maxBytes = 64),
                    temporaryFile = temporary,
                    targetFile = target,
                )
            }
            assertTrue(result.exceptionOrNull() is NetworkResponseTooLargeException)
            assertEquals("old", target.readText())
            assertFalse(temporary.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun successfulDownloadAtomicallyReplacesTargetAndReportsProgress() = runBlocking {
        val directory = Files.createTempDirectory("sbc-http-fetcher").toFile()
        val target = directory.resolve("update.apk")
        val temporary = directory.resolve("update.apk.part")
        target.writeText("old")
        val expected = ByteArray(256 * 1024) { index -> (index and 0xff).toByte() }
        val client = HttpFetcher.create { url ->
            FakeHttpConnection(
                url = url,
                responseCode = 200,
                body = expected,
                declaredLength = expected.size.toLong(),
            )
        }
        val progress = mutableListOf<Int?>()
        try {
            val downloaded = client.download(
                request = request(maxBytes = expected.size.toLong()),
                temporaryFile = temporary,
                targetFile = target,
                onProgress = { progress += it },
            )
            assertArrayEquals(expected, downloaded.readBytes())
            assertFalse(temporary.exists())
            assertTrue(progress.first() == null)
            assertTrue(progress.filterNotNull().isNotEmpty())
            assertEquals(100, progress.filterNotNull().last())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun timeoutIsMappedToStructuredNetworkError() = runBlocking {
        val client = HttpFetcher.create { url ->
            object : FakeHttpConnection(url, 200, ByteArray(0)) {
                override fun getResponseCode(): Int {
                    throw SocketTimeoutException("read timed out")
                }
            }
        }

        val result = runCatching {
            client.getBytes(request("https://updates.example.test/timeout"))
        }

        assertTrue(result.exceptionOrNull() is NetworkTimeoutException)
    }

    private fun request(
        url: String = "https://updates.example.test/file",
        maxBytes: Long = 1024L * 1024L,
        headers: Map<String, String> = emptyMap(),
    ): HttpRequestSpec = HttpRequestSpec(
        url = url,
        connectTimeoutMs = 2_000,
        readTimeoutMs = 2_000,
        maxResponseBytes = maxBytes,
        accept = "application/json",
        userAgent = "MHBOX-TEST",
        headers = headers,
    )

    private open class FakeHttpConnection(
        url: URL,
        private val responseCode: Int,
        private val body: ByteArray,
        private val declaredLength: Long = body.size.toLong(),
        private val headers: Map<String, String> = emptyMap(),
    ) : HttpURLConnection(url) {
        private var input: InputStream = ByteArrayInputStream(body)

        override fun connect() = Unit

        override fun disconnect() = Unit

        override fun usingProxy(): Boolean = false

        override fun getResponseCode(): Int = responseCode

        override fun getInputStream(): InputStream = input

        override fun getHeaderField(name: String?): String? = headers[name]

        override fun getContentLengthLong(): Long = declaredLength
    }
}
