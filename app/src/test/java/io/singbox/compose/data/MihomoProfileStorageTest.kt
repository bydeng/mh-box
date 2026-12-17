package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MihomoProfileStorageTest {
    @Test
    fun localNamesAreDerivedOnlyFromValidatedIdAndHash() {
        val summary = MihomoProfileSummary(
            id = "profile_01",
            name = "../../escape",
            url = "https://example.test/secret",
            sha256 = "a".repeat(64),
            addedAt = 1,
        )

        val yaml = MihomoProfileStorage.versionedFileName(summary)
        assertEquals("profile_01-${"a".repeat(64)}.yaml", yaml)
        assertEquals(yaml.removeSuffix(".yaml") + ".meta.json", MihomoProfileStorage.sidecarName(yaml))
        assertFalse(yaml.contains("escape"))
        assertFalse(yaml.contains("secret"))
    }

    @Test
    fun rejectsTraversalAndInvalidHashBeforeFormingPaths() {
        assertFalse(MihomoProfileStorage.isValidId("../profile"))
        assertFalse(MihomoProfileStorage.isValidId("profile/child"))
        val bad = MihomoProfileSummary(
            id = "valid-id",
            name = "name",
            url = "https://example.test",
            sha256 = "../bad",
            addedAt = 1,
        )
        assertTrue(runCatching { MihomoProfileStorage.versionedFileName(bad) }.isFailure)
    }
}
