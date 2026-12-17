package io.singbox.compose.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyFormattingTest {
    @Test
    fun redactsSubscriptionTokensPathAndQuery() {
        val rendered = redactUrlForDisplay(
            "https://sub.example.test/Z08K6MiX/secret-token/api/file/Clash?token=abc",
        )

        assertEquals("https://sub.example.test/••••", rendered)
        assertFalse(rendered.contains("Z08K6MiX"))
        assertFalse(rendered.contains("secret-token"))
        assertFalse(rendered.contains("token=abc"))
    }
}
