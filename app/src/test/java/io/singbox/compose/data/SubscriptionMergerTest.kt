package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionMergerTest {
    @Test
    fun removesStaleSubscriptionNodesAndPreservesMetadata() {
        val old = profile("old-id", "old.example.com", latency = 88)
        val stale = profile("stale-id", "stale.example.com")
        val group = SubscriptionGroup(
            id = "group-1",
            name = "Old",
            url = "https://example.com/sub",
        )
        val imported = profile("new-id", "old.example.com")

        val result = SubscriptionMerger.merge(
            currentProfiles = listOf(old, stale),
            currentSubscriptions = listOf(group),
            importedProfiles = listOf(imported),
            draft = SubscriptionDraft("New", group.url),
            selectedProfileId = old.id,
            now = 1000,
        )

        assertEquals(1, result.profiles.size)
        val merged = result.profiles.single()
        assertEquals("old-id", merged.id)
        assertEquals(88, merged.latencyMs)
        assertEquals("group-1", merged.subscriptionId)
        assertTrue(result.profiles.none { it.host == "stale.example.com" })
        assertEquals("New", result.subscription.name)
    }

    @Test
    fun preservesMetadataWhenSubscriptionRotatesLinkParameters() {
        val group = SubscriptionGroup(
            id = "group-1",
            name = "机场",
            url = "https://example.com/sub",
        )
        val old = profile(
            id = "preserved-id",
            host = "edge.example.com",
            latency = 42,
            sourceUri = "vless://uuid@edge.example.com:443?token=old#Tokyo-01",
            name = "Tokyo 01",
        )
        val imported = profile(
            id = "new-id",
            host = "edge.example.com",
            sourceUri = "vless://uuid@edge.example.com:443?token=new#Tokyo-01",
            name = "Tokyo 01",
        )

        val merged = SubscriptionMerger.merge(
            currentProfiles = listOf(old),
            currentSubscriptions = listOf(group),
            importedProfiles = listOf(imported),
            draft = SubscriptionDraft(group.name, group.url),
            selectedProfileId = old.id,
            now = 1000,
        ).profiles.single()

        assertEquals("preserved-id", merged.id)
        assertEquals(42, merged.latencyMs)
    }

    private fun profile(
        id: String,
        host: String,
        latency: Int? = null,
        sourceUri: String? = null,
        name: String = host,
    ) = ProxyProfile(
        id = id,
        name = name,
        type = ProxyType.SOCKS,
        host = host,
        port = 1080,
        outbound = "{}",
        latencyMs = latency,
        sourceUri = sourceUri,
        subscriptionId = "group-1",
    )
}
