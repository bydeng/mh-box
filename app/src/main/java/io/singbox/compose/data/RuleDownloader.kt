package io.singbox.compose.data

import android.content.Context
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

object RuleDownloader {
    private const val MAX_RULE_SIZE = 32 * 1024 * 1024
    private val network = HttpFetcher.create()

    suspend fun download(
        context: Context,
        name: String,
        sourceUrl: String,
        targetProfileId: String?,
    ): CustomRouteRule = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val folder = File(context.filesDir, "rules/custom").apply { mkdirs() }
        val downloaded = downloadAndValidate(
            folder = folder,
            safeId = id,
            sourceUrl = sourceUrl,
        )
        CustomRouteRule(
            id = id,
            name = name.trim().ifBlank { "自定义规则" },
            sourceUrl = sourceUrl.trim(),
            localPath = downloaded.first.absolutePath,
            format = downloaded.second,
            targetProfileId = targetProfileId,
        )
    }

    suspend fun update(
        context: Context,
        rule: CustomRouteRule,
    ): CustomRouteRule = withContext(Dispatchers.IO) {
        val folder = File(context.filesDir, "rules/custom").apply { mkdirs() }
        val safeId = rule.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val downloaded = downloadAndValidate(
            folder = folder,
            safeId = safeId,
            sourceUrl = rule.sourceUrl,
        )
        val target = downloaded.first
        val format = downloaded.second
        val previous = File(rule.localPath)
        if (previous.absolutePath != target.absolutePath) {
            previous.delete()
        }
        rule.copy(
            localPath = target.absolutePath,
            format = format,
            updatedAt = System.currentTimeMillis(),
        )
    }

    private suspend fun downloadAndValidate(
        folder: File,
        safeId: String,
        sourceUrl: String,
    ): Pair<File, RuleSetFormat> {
        val raw = File(folder, "$safeId.download")
        val temporary = File(folder, "$safeId.part")
        try {
            network.download(
                request = HttpRequestSpec(
                    url = sourceUrl.trim(),
                    connectTimeoutMs = 12_000,
                    readTimeoutMs = 25_000,
                    maxResponseBytes = MAX_RULE_SIZE.toLong(),
                    accept = "*/*",
                    userAgent = "mh-box/0.1",
                ),
                temporaryFile = temporary,
                targetFile = raw,
            )
            val format = detectFormat(raw)
            val extension = if (format == RuleSetFormat.BINARY) "srs" else "json"
            val target = File(folder, "$safeId.$extension")
            replaceAtomically(raw, target)
            return target to format
        } finally {
            raw.delete()
            temporary.delete()
        }
    }

    private fun replaceAtomically(source: File, target: File) {
        try {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(
                source.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }

    private fun detectFormat(file: File): RuleSetFormat {
        require(file.length() >= 3) { "规则文件为空或格式无效" }
        val header = ByteArray(3)
        file.inputStream().use { input ->
            var offset = 0
            while (offset < header.size) {
                val count = input.read(header, offset, header.size - offset)
                if (count < 0) break
                offset += count
            }
        }
        if (header[0] == 'S'.code.toByte() &&
            header[1] == 'R'.code.toByte() &&
            header[2] == 'S'.code.toByte()
        ) {
            return RuleSetFormat.BINARY
        }
        val text = file.readText(Charsets.UTF_8).trimStart()
        require(text.startsWith("{")) { "仅支持 sing-box .srs 或 source JSON 规则集" }
        val root = JSONObject(text)
        require(root.has("rules")) { "JSON 规则集中缺少 rules 字段" }
        return RuleSetFormat.SOURCE
    }
}
