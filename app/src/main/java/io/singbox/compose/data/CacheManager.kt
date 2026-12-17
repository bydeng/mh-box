package io.singbox.compose.data

import android.content.Context
import java.io.File

data class CacheClearResult(
    val filesRemoved: Int,
    val bytesFreed: Long,
)

object CacheManager {
    fun clear(context: Context): CacheClearResult {
        val workingDirectory = File(context.filesDir, "mihomo")
        val cacheFiles = workingDirectory.listFiles()
            .orEmpty()
            .filter { it.isFile && it.name.isKernelCacheFile() }

        var filesRemoved = 0
        var bytesFreed = 0L
        cacheFiles.forEach { file ->
            val size = file.length()
            if (file.delete()) {
                filesRemoved++
                bytesFreed += size
            }
        }

        listOf(
            File(context.cacheDir, "mihomo"),
            File(context.cacheDir, "singbox"),
        ).filter(File::exists).forEach { temporaryDirectory ->
            temporaryDirectory.walkBottomUp().forEach { entry ->
                if (entry.isFile) {
                    val size = entry.length()
                    if (entry.delete()) {
                        filesRemoved++
                        bytesFreed += size
                    }
                } else {
                    entry.delete()
                }
            }
        }
        return CacheClearResult(filesRemoved, bytesFreed)
    }

    private fun String.isKernelCacheFile(): Boolean =
        this == "cache.db" ||
            startsWith("cache.db-") ||
            startsWith("fakeip") ||
            endsWith(".cache")
}
