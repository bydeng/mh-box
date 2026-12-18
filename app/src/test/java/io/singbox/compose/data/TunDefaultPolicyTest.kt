package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TunDefaultPolicyTest {
    @Test
    fun newInstallUsesMips() {
        assertEquals(TunImplementation.MIPS, AppSettings().tunImplementation)
    }

    @Test
    fun oneTimeMigrationMovesLegacyGvisorDefaultToMips() {
        assertEquals(
            TunImplementation.MIPS,
            migrateDefaultTunStack(TunImplementation.GVISOR, policyVersion = 0),
        )
        assertEquals(
            TunImplementation.SYSTEM,
            migrateDefaultTunStack(TunImplementation.SYSTEM, policyVersion = 0),
        )
        assertEquals(
            TunImplementation.GVISOR,
            migrateDefaultTunStack(TunImplementation.GVISOR, policyVersion = 1),
        )
    }
}
