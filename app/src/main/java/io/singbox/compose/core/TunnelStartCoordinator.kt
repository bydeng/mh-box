package io.singbox.compose.core

import android.content.Context
import android.content.Intent
import io.singbox.compose.data.AppRepository
import io.singbox.compose.data.StartRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Single preparation path for main-window start/restart, quick-tile launches
 * and the Activity result that grants VPN consent. Service restoration enters
 * through the same StartRequest/ServiceController boundary.
 */
internal class TunnelStartCoordinator(context: Context) {
    private val appContext = context.applicationContext
    private val repository = AppRepository(appContext)

    suspend fun prepareSelected(): StartRequest = withContext(Dispatchers.IO) {
        val snapshot = repository.load()
        val profile = snapshot.selectedMihomoProfile
            ?: error("请先导入并启用一个 mihomo 配置")
        val yaml = repository.loadMihomoProfile(profile)
            ?: error("已保存的 mihomo 配置不存在，请重新导入或更新")
        StartRequest(
            config = yaml,
            nodeName = profile.name,
            externalMihomo = true,
            runtimeMode = snapshot.settings.runtimeMode,
        )
    }

    fun externalStartIntent(): Intent =
        ServiceController.openAppIntent(appContext).putExtra(
            ServiceController.EXTRA_INTERNAL_START_TOKEN,
            repository.issueInternalStartToken(),
        )

    fun consumeExternalStart(intent: Intent?): Boolean {
        val token = intent?.getStringExtra(ServiceController.EXTRA_INTERNAL_START_TOKEN)
            ?: return false
        intent.removeExtra(ServiceController.EXTRA_INTERNAL_START_TOKEN)
        return repository.consumeInternalStartToken(token)
    }
}
