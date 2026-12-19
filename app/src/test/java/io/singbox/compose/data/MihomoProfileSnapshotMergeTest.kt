package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MihomoProfileSnapshotMergeTest {
    @Test
    fun staleSnapshotCannotReplaceNewerProfileOrRemovePersistedOne() {
        val oldA = profile("a", "old", updatedAt = 10)
        val newA = profile("a", "new", updatedAt = 20)
        val persistedB = profile("b", "persisted", updatedAt = 5)
        val stale = listOf(oldA)

        assertEquals(
            listOf(newA, persistedB),
            mergeMihomoProfileSnapshots(
                persisted = listOf(newA, persistedB),
                incoming = stale,
            ),
        )
    }

    @Test
    fun equalTimestampCannotSwitchContentAndFreshProfileIsAppended() {
        val committed = profile("a", "new", updatedAt = 20)
        val conflicting = profile("a", "other", updatedAt = 20)
        val fresh = profile("c", "fresh", updatedAt = 3)

        assertEquals(
            listOf(committed, fresh),
            mergeMihomoProfileSnapshots(
                persisted = listOf(committed),
                incoming = listOf(conflicting, fresh),
            ),
        )
    }

    private fun profile(id: String, sha: String, updatedAt: Long) = MihomoProfileSummary(
        id = id,
        name = id,
        url = "https://example.invalid/$id",
        sha256 = sha,
        addedAt = 1,
        updatedAt = updatedAt,
    )
}
