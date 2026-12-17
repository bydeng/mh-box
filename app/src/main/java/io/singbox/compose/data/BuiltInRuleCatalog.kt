package io.singbox.compose.data

data class BuiltInRuleDefinition(
    val id: String,
    val name: String,
    val assetName: String,
    val sourceUrl: String,
)

/**
 * Reference-profile routing categories that use the app's per-rule node model.
 *
 * Direct-only categories (private, Microsoft CN, China IP and the
 * foreign fallback) stay in ConfigBuilder because custom rules target proxy
 * nodes rather than the built-in direct/block outbounds.
 */
object BuiltInRuleCatalog {
    const val VERSION = 6
    val retiredIds = setOf("builtin-apple", "builtin-steam")
    private val retiredNames = setOf(
        "apple",
        "apple 国内",
        "apple国内",
        "steam",
        "steam 国内",
        "steam国内",
        "苹果",
    )

    fun isRetired(rule: CustomRouteRule): Boolean {
        val id = rule.id.trim().lowercase()
        val name = rule.name.trim().lowercase()
        val source = rule.sourceUrl.trim().lowercase()
        return id in retiredIds ||
            name in retiredNames ||
            source.contains("/geosite/apple") ||
            source.contains("/geosite/steam") ||
            source.contains("/geoip/apple") ||
            source.contains("/geoip/steam")
    }

    val definitions = listOf(
        BuiltInRuleDefinition(
            id = "builtin-ai",
            name = "AI",
            assetName = "geosite-category-ai-!cn.mrs",
            sourceUrl = RuleSources.ai,
        ),
        BuiltInRuleDefinition(
            id = "builtin-youtube",
            name = "YouTube",
            assetName = "geosite-youtube.mrs",
            sourceUrl = RuleSources.youtube,
        ),
        BuiltInRuleDefinition(
            id = "builtin-google",
            name = "Google",
            assetName = "geosite-google.mrs",
            sourceUrl = RuleSources.google,
        ),
        BuiltInRuleDefinition(
            id = "builtin-github",
            name = "GitHub",
            assetName = "geosite-github.mrs",
            sourceUrl = RuleSources.github,
        ),
        BuiltInRuleDefinition(
            id = "builtin-onedrive",
            name = "OneDrive",
            assetName = "geosite-onedrive.mrs",
            sourceUrl = RuleSources.onedrive,
        ),
        BuiltInRuleDefinition(
            id = "builtin-microsoft",
            name = "Microsoft",
            assetName = "geosite-microsoft.mrs",
            sourceUrl = RuleSources.microsoft,
        ),
        BuiltInRuleDefinition(
            id = "builtin-telegram-domain",
            name = "Telegram 域名",
            assetName = "geosite-telegram.mrs",
            sourceUrl = RuleSources.telegramDomain,
        ),
        BuiltInRuleDefinition(
            id = "builtin-telegram",
            name = "Telegram IP",
            assetName = "geoip-telegram.mrs",
            sourceUrl = RuleSources.telegram,
        ),
    )

    fun migrate(
        stored: List<CustomRouteRule>,
        localPaths: Map<String, String>,
    ): List<CustomRouteRule> {
        val existingById = stored.associateBy { it.id }
        val canonicalUrls = definitions.mapTo(mutableSetOf()) { it.sourceUrl }
        val builtInIds = definitions.mapTo(mutableSetOf()) { it.id }
        val userDuplicatesBySource = stored
            .filter { it.id !in builtInIds }
            .groupBy { it.sourceUrl.trim() }
        val canonical = definitions.map { definition ->
            val localPath = requireNotNull(localPaths[definition.id]) {
                "Missing local path for ${definition.id}"
            }
            val existing = existingById[definition.id]
            val duplicate = userDuplicatesBySource[definition.sourceUrl]?.firstOrNull()
            val previous = existing ?: duplicate
            previous?.copy(
                id = definition.id,
                name = definition.name,
                sourceUrl = definition.sourceUrl,
                localPath = localPath,
                format = RuleSetFormat.MRS,
                targetProfileId = existing?.targetProfileId ?: duplicate?.targetProfileId,
                enabled = existing?.enabled ?: duplicate?.enabled ?: true,
            ) ?: CustomRouteRule(
                id = definition.id,
                name = definition.name,
                sourceUrl = definition.sourceUrl,
                localPath = localPath,
                format = RuleSetFormat.MRS,
                targetProfileId = null,
                enabled = true,
            )
        }
        val userRules = stored.filter { rule ->
            !isRetired(rule) &&
                rule.id !in builtInIds &&
                rule.sourceUrl.trim() !in canonicalUrls
        }
        return canonical + userRules
    }
}
