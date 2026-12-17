package io.singbox.compose.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class UpdateInstallPhase {
    IDLE,
    STARTING,
    PENDING_CONFIRMATION,
    SUCCEEDED,
    FAILED,
}

data class UpdateInstallStatus(
    val phase: UpdateInstallPhase = UpdateInstallPhase.IDLE,
    val sessionId: Int? = null,
    val message: String? = null,
)

object UpdateInstallBus {
    private val mutableState = MutableStateFlow(UpdateInstallStatus())
    val state = mutableState.asStateFlow()

    fun start(sessionId: Int) {
        mutableState.value = UpdateInstallStatus(
            phase = UpdateInstallPhase.STARTING,
            sessionId = sessionId,
        )
    }

    fun pending(sessionId: Int) {
        if (!isCurrent(sessionId)) return
        mutableState.value = UpdateInstallStatus(
            phase = UpdateInstallPhase.PENDING_CONFIRMATION,
            sessionId = sessionId,
        )
    }

    fun succeed(sessionId: Int) {
        if (!isCurrent(sessionId)) return
        mutableState.value = UpdateInstallStatus(
            phase = UpdateInstallPhase.SUCCEEDED,
            sessionId = sessionId,
        )
    }

    fun fail(sessionId: Int, message: String) {
        if (!isCurrent(sessionId)) return
        mutableState.value = UpdateInstallStatus(
            phase = UpdateInstallPhase.FAILED,
            sessionId = sessionId,
            message = message,
        )
    }

    fun clear() {
        mutableState.value = UpdateInstallStatus()
    }

    private fun isCurrent(sessionId: Int): Boolean =
        sessionId > 0 && mutableState.value.sessionId == sessionId
}

/**
 * Receives PackageInstaller session updates through an explicit, app-owned
 * PendingIntent. Android requires the app to launch the confirmation intent
 * supplied with STATUS_PENDING_USER_ACTION; forwarding it as an installed-app
 * update keeps signature/version validation in the system installer.
 */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val sessionId = intent.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1)
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE,
        )
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val confirmation = IntentCompat.getParcelableExtra(
                intent,
                Intent.EXTRA_INTENT,
                Intent::class.java,
            )
            if (confirmation == null) {
                UpdateInstallBus.fail(sessionId, "系统未返回安装确认界面")
                return
            }
            confirmation.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(confirmation) }
                .onSuccess { UpdateInstallBus.pending(sessionId) }
                .onFailure {
                    UpdateInstallBus.fail(
                        sessionId,
                        "无法打开系统安装界面：${it.message ?: it.javaClass.simpleName}",
                    )
                }
            return
        }
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> UpdateInstallBus.succeed(sessionId)
            else -> {
                val detail = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    ?.trim()
                    ?.takeIf(String::isNotBlank)
                UpdateInstallBus.fail(
                    sessionId,
                    updateInstallFailureMessage(status, detail),
                )
            }
        }
    }

    companion object {
        private const val ACTION_INSTALL_STATUS =
            "io.singbox.compose.action.UPDATE_INSTALL_STATUS"

        fun callback(
            context: Context,
            sessionId: Int,
        ): PendingIntent {
            val intent = Intent(context, UpdateInstallReceiver::class.java)
                .setAction(ACTION_INSTALL_STATUS)
                .setPackage(context.packageName)
            var flags = PendingIntent.FLAG_UPDATE_CURRENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or PendingIntent.FLAG_MUTABLE
            }
            return PendingIntent.getBroadcast(context, sessionId, intent, flags)
        }
    }
}

internal fun updateInstallFailureMessage(status: Int, detail: String?): String = when (status) {
    PackageInstaller.STATUS_FAILURE_CONFLICT ->
        "无法覆盖安装：签名或包名与当前安装版本冲突"
    PackageInstaller.STATUS_FAILURE_STORAGE ->
        "安装失败：存储空间不足或安装会话读写失败"
    PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ->
        "安装失败：更新包与当前 Android 系统不兼容"
    PackageInstaller.STATUS_FAILURE_INVALID ->
        "安装失败：更新 APK 无效或已损坏"
    PackageInstaller.STATUS_FAILURE_BLOCKED ->
        "安装被系统或安全策略阻止"
    PackageInstaller.STATUS_FAILURE_ABORTED ->
        "安装已取消"
    PackageInstaller.STATUS_FAILURE_TIMEOUT ->
        "系统安装会话超时，请重试"
    else -> detail?.let { "安装失败：$it" } ?: "系统安装器返回失败（状态 $status）"
}
