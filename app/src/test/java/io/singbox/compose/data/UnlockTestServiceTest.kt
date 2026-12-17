package io.singbox.compose.data

import io.singbox.compose.core.ConnectionStateBus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnlockTestServiceTest {
    @Test
    fun exposesClashVergeUnlockItems() {
        val names = UnlockService.entries.map { it.displayName }
        assertTrue("Netflix" in names)
        assertTrue("Disney+" in names)
        assertTrue("YouTube Premium" in names)
        assertTrue("ChatGPT Web" in names)
        assertEquals(13, names.distinct().size)
    }

    @Test
    fun refusesToBypassVpnWhenCheckingWithoutProxy() = runBlocking {
        ConnectionStateBus.setDisconnected()
        val result = UnlockTestService.check(UnlockService.NETFLIX)
        assertEquals(UnlockState.FAILED, result.state)
        assertEquals("请先连接", result.note)
    }

    @Test
    fun convertsAlpha2AndAlpha3RegionsToFlags() {
        assertEquals("🇺🇸US", unlockRegionLabel("us"))
        assertEquals("🇺🇸USA", unlockRegionLabel("usa"))
        assertEquals("", unlockRegionLabel("not-a-code"))
    }
}
