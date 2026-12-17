package io.singbox.compose.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateAcceleratorsTest {
    @Test
    fun normalizesPrefixAndTemplate() {
        assertEquals(
            "https://gh.example/proxy/",
            normalizeAcceleratorPrefix(" HTTPS://GH.EXAMPLE/proxy ").getOrThrow(),
        )
        assertEquals(
            "https://gh.example/proxy/{url}",
            normalizeAcceleratorPrefix("https://gh.example/proxy/{url}").getOrThrow(),
        )
    }

    @Test
    fun rejectsUnsafeOrAmbiguousAccelerators() {
        assertTrue(normalizeAcceleratorPrefix("http://gh.example/").isFailure)
        assertTrue(normalizeAcceleratorPrefix("https://user:pass@gh.example/").isFailure)
        assertTrue(normalizeAcceleratorPrefix("https://gh.example/?url=").isFailure)
        assertTrue(normalizeAcceleratorPrefix("https://{url}").isFailure)
        assertTrue(normalizeAcceleratorPrefix("   ").isFailure)
    }

    @Test
    fun buildsOfficialPrefixAndTemplateUrls() {
        val target =
            "https://github.com/bydeng/mh-box/releases/download/v1.0.0/mh-box.apk"
        val candidates = updateEndpointCandidates(emptyList())

        assertEquals(target, buildAcceleratedUrl(target, candidates.first()))
        assertEquals(
            "https://gh-proxy.org/$target",
            buildAcceleratedUrl(target, candidates[1]),
        )

        val template = UpdateAccelerator(
            id = "template",
            name = "gh.example",
            prefix = "https://gh.example/fetch?url={url}",
            builtIn = false,
        )
        assertEquals(
            "https://gh.example/fetch?url=$target",
            buildAcceleratedUrl(target, template),
        )
    }

    @Test
    fun sortsAvailableEndpointsByLatencyAndPutsFailuresLast() {
        val results = listOf(
            UpdateEndpointResult(accelerator("slow"), latencyMs = 420),
            UpdateEndpointResult(accelerator("offline"), error = "连接超时"),
            UpdateEndpointResult(accelerator("fast"), latencyMs = 85),
            UpdateEndpointResult(accelerator("also-fast"), latencyMs = 85),
        )

        val sorted = sortUpdateEndpointResults(results)

        assertEquals(listOf(85L, 85L, 420L), sorted.take(3).map { it.latencyMs })
        assertNull(sorted.last().latencyMs)
        assertEquals("offline", sorted.last().accelerator.name)
    }

    @Test
    fun manualSelectionUsesOnlyTheChosenAvailableEndpoint() {
        val results = listOf(
            UpdateEndpointResult(accelerator("fast"), latencyMs = 40),
            UpdateEndpointResult(accelerator("chosen"), latencyMs = 380),
            UpdateEndpointResult(accelerator("offline"), error = "连接超时"),
        )

        assertEquals(
            listOf("chosen"),
            updateEndpointFetchOrder(results, "chosen").map { it.name },
        )
        assertTrue(updateEndpointFetchOrder(results, "offline").isEmpty())
        assertTrue(updateEndpointFetchOrder(results, "missing").isEmpty())
    }

    @Test
    fun automaticSelectionUsesLatencyOrderAndExcludesFailures() {
        val results = listOf(
            UpdateEndpointResult(accelerator("slow"), latencyMs = 420),
            UpdateEndpointResult(accelerator("offline"), error = "连接超时"),
            UpdateEndpointResult(accelerator("fast"), latencyMs = 85),
        )

        assertEquals(
            listOf("fast", "slow"),
            updateEndpointFetchOrder(results, null).map { it.name },
        )
    }

    @Test
    fun persistsValidCustomAcceleratorsAndDropsDuplicates() {
        val first = appendCustomUpdateAccelerator(emptyList(), "https://mirror.example")
            .getOrThrow()
        assertTrue(
            appendCustomUpdateAccelerator(first, "HTTPS://MIRROR.EXAMPLE/").isFailure,
        )
        assertTrue(
            appendCustomUpdateAccelerator(first, "https://gh-proxy.org/").isFailure,
        )
        val both = appendCustomUpdateAccelerator(
            first,
            "https://mirror.example/fetch/{url}",
        ).getOrThrow()

        val restored = parseCustomAccelerators(serializeCustomAccelerators(both))

        assertEquals(
            listOf("https://mirror.example/", "https://mirror.example/fetch/{url}"),
            restored.map { it.prefix },
        )
        assertTrue(parseCustomAccelerators("not-json").isEmpty())
    }

    private fun accelerator(name: String) = UpdateAccelerator(
        id = name,
        name = name,
        prefix = "https://$name.example/",
        builtIn = false,
    )
}
