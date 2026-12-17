package io.singbox.compose.data

internal object MihomoProfileStorage {
    fun isValidId(id: String): Boolean =
        id.isNotBlank() && id.length <= 128 &&
            id.all { it.isLetterOrDigit() || it == '_' || it == '-' }

    fun safeId(id: String): String =
        id.replace(Regex("[^a-zA-Z0-9_-]"), "_")

    fun versionedFileName(summary: MihomoProfileSummary): String {
        require(isValidId(summary.id)) { "配置 ID 格式无效" }
        val hash = summary.sha256.trim().lowercase()
        require(Regex("""^[0-9a-f]{64}$""").matches(hash)) { "配置 SHA-256 格式无效" }
        return "${safeId(summary.id)}-$hash.yaml"
    }

    fun legacyFileName(id: String): String {
        require(isValidId(id)) { "配置 ID 格式无效" }
        return "${safeId(id)}.yaml"
    }

    fun sidecarName(yamlName: String): String =
        yamlName.removeSuffix(".yaml") + ".meta.json"
}
