package io.singbox.compose.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MihomoStartPolicyTest {
    @Test
    fun explicitRestartAlwaysRebuildsEvenWhenProfileTextIsUnchanged() {
        assertTrue(
            shouldSkipTunnelStart(
                action = ServiceController.ACTION_START,
                coreStarted = true,
                sameConfig = true,
                sameExternalMode = true,
            ),
        )
        assertFalse(
            shouldSkipTunnelStart(
                action = ServiceController.ACTION_RESTART,
                coreStarted = true,
                sameConfig = true,
                sameExternalMode = true,
            ),
        )
        assertFalse(
            shouldSkipTunnelStart(
                action = ServiceController.ACTION_START,
                coreStarted = true,
                sameConfig = false,
                sameExternalMode = true,
            ),
        )
    }

    @Test
    fun startAfterStopOrWhileStoppingIsNeverSkipped() {
        assertFalse(
            shouldSkipTunnelStart(
                action = ServiceController.ACTION_START,
                coreStarted = true,
                sameConfig = true,
                sameExternalMode = true,
                desiredRunning = false,
            ),
        )
        assertFalse(
            shouldSkipTunnelStart(
                action = ServiceController.ACTION_START,
                coreStarted = true,
                sameConfig = true,
                sameExternalMode = true,
                stopping = true,
            ),
        )
    }
}
