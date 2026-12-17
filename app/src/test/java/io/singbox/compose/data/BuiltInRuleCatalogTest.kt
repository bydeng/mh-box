package io.singbox.compose.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInRuleCatalogTest {
    @Test
    fun migratesReferenceProfileRulesAndLetsThemWinOverDuplicates() {
        val localPaths = BuiltInRuleCatalog.definitions.associate {
            it.id to "files/${it.id}.srs"
        }
        val old = listOf(
            CustomRouteRule(
                id = "builtin-ai",
                name = "AI 旧名称",
                sourceUrl = "https://example.com/old-ai.srs",
                localPath = "files/old-ai.srs",
                format = RuleSetFormat.SOURCE,
                targetProfileId = "node-hk",
                enabled = true,
                addedAt = 10,
            ),
            CustomRouteRule(
                id = "builtin-youtube",
                name = "YouTube",
                sourceUrl = RuleSources.youtube,
                localPath = "files/youtube.srs",
                format = RuleSetFormat.BINARY,
                targetProfileId = "node-jp",
                enabled = false,
                addedAt = 20,
            ),
            CustomRouteRule(
                id = "builtin-telegram",
                name = "Telegram",
                sourceUrl = RuleSources.telegram,
                localPath = "files/telegram.srs",
                format = RuleSetFormat.BINARY,
                enabled = true,
                addedAt = 30,
            ),
            CustomRouteRule(
                id = "user-google-copy",
                name = "Google",
                sourceUrl = RuleSources.google,
                localPath = "files/user-google.srs",
                format = RuleSetFormat.BINARY,
                targetProfileId = "node-us",
            ),
            CustomRouteRule(
                id = "user-custom",
                name = "我的规则",
                sourceUrl = "https://rules.example/custom.srs",
                localPath = "files/user-custom.srs",
                format = RuleSetFormat.BINARY,
                targetProfileId = "node-sg",
                enabled = false,
            ),
            CustomRouteRule(
                id = "builtin-apple",
                name = "Apple",
                sourceUrl = "https://example.com/apple.srs",
                localPath = "files/apple-removed.srs",
                format = RuleSetFormat.BINARY,
            ),
            CustomRouteRule(
                id = "builtin-steam",
                name = "Steam",
                sourceUrl = "https://example.com/steam.srs",
                localPath = "files/steam-removed.srs",
                format = RuleSetFormat.BINARY,
            ),
            CustomRouteRule(
                id = "user-apple-rule",
                name = "Apple",
                sourceUrl = "https://rules.example/custom-apple.srs",
                localPath = "files/user-apple-removed.srs",
                format = RuleSetFormat.BINARY,
            ),
            CustomRouteRule(
                id = "user-steam-rule",
                name = "游戏平台",
                sourceUrl = "https://rules.example/geo/geosite/steam.srs",
                localPath = "files/user-steam-removed.srs",
                format = RuleSetFormat.BINARY,
            ),
        )

        val migrated = BuiltInRuleCatalog.migrate(old, localPaths)

        assertEquals(
            BuiltInRuleCatalog.definitions.map { it.id } + "user-custom",
            migrated.map { it.id },
        )
        assertEquals(9, migrated.size)
        assertTrue(migrated.none { it.id == "builtin-apple" })
        assertTrue(migrated.none { it.id == "builtin-steam" })
        assertTrue(migrated.none { it.id == "user-apple-rule" })
        assertTrue(migrated.none { it.id == "user-steam-rule" })
        val ai = migrated.first { it.id == "builtin-ai" }
        assertEquals("AI", ai.name)
        assertEquals(RuleSources.ai, ai.sourceUrl)
        assertEquals("files/builtin-ai.srs", ai.localPath)
        assertEquals(RuleSetFormat.MRS, ai.format)
        assertEquals("node-hk", ai.targetProfileId)
        assertEquals(10, ai.addedAt)

        val youtube = migrated.first { it.id == "builtin-youtube" }
        assertFalse(youtube.enabled)
        assertEquals("node-jp", youtube.targetProfileId)
        assertEquals(20, youtube.addedAt)

        val telegramIp = migrated.first { it.id == "builtin-telegram" }
        assertEquals("Telegram IP", telegramIp.name)
        assertEquals(RuleSources.telegram, telegramIp.sourceUrl)
        val telegramDomain = migrated.first { it.id == "builtin-telegram-domain" }
        assertEquals("Telegram 域名", telegramDomain.name)
        assertEquals(RuleSources.telegramDomain, telegramDomain.sourceUrl)

        val google = migrated.first { it.id == "builtin-google" }
        assertEquals("node-us", google.targetProfileId)
        assertTrue(migrated.none { it.id == "user-google-copy" })
        val userRule = migrated.last()
        assertEquals("user-custom", userRule.id)
        assertEquals("node-sg", userRule.targetProfileId)
        assertFalse(userRule.enabled)
    }

    @Test
    fun migrationIsStableAfterAllReferenceRulesExist() {
        val localPaths = BuiltInRuleCatalog.definitions.associate {
            it.id to "files/${it.id}.srs"
        }
        val once = BuiltInRuleCatalog.migrate(emptyList(), localPaths)
        val twice = BuiltInRuleCatalog.migrate(once, localPaths)

        assertEquals(once, twice)
        assertEquals(8, twice.size)
        assertTrue(twice.all { RuleSources.META_RULES_COMMIT in it.sourceUrl })
    }
}
