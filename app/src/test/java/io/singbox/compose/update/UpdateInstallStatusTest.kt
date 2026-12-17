package io.singbox.compose.update

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInstallStatusTest {
    @Test
    fun ignoresCallbacksFromAnOlderInstallSession() {
        UpdateInstallBus.start(10)
        UpdateInstallBus.fail(10, "第一次失败")
        assertEquals(UpdateInstallPhase.FAILED, UpdateInstallBus.state.value.phase)

        UpdateInstallBus.start(11)
        UpdateInstallBus.fail(10, "迟到的旧回调")

        assertEquals(11, UpdateInstallBus.state.value.sessionId)
        assertEquals(UpdateInstallPhase.STARTING, UpdateInstallBus.state.value.phase)
        UpdateInstallBus.succeed(11)
        assertEquals(UpdateInstallPhase.SUCCEEDED, UpdateInstallBus.state.value.phase)
        UpdateInstallBus.clear()
    }

    @Test
    fun mapsPackageInstallerConflictsToActionableMessages() {
        assertTrue(
            updateInstallFailureMessage(
                PackageInstaller.STATUS_FAILURE_CONFLICT,
                null,
            ).contains("签名或包名"),
        )
        assertTrue(
            updateInstallFailureMessage(
                PackageInstaller.STATUS_FAILURE_STORAGE,
                null,
            ).contains("存储空间"),
        )
        assertTrue(
            updateInstallFailureMessage(
                PackageInstaller.STATUS_FAILURE_ABORTED,
                null,
            ).contains("取消"),
        )
    }
}
