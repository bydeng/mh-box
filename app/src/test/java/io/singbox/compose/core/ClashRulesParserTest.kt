package io.singbox.compose.core

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashRulesParserTest {
    @Test
    fun parsesControllerRulesInRuntimeOrderWithHitMetadata() {
        val root = JSONObject().put(
            "rules",
            JSONArray()
                .put(
                    JSONObject()
                        .put("index", 1)
                        .put("type", "RuleSet")
                        .put("payload", "youtube")
                        .put("proxy", "Proxy")
                        .put("size", 1234)
                        .put(
                            "extra",
                            JSONObject()
                                .put("disabled", true)
                                .put("hitCount", 9),
                        ),
                )
                .put(
                    JSONObject()
                        .put("index", 0)
                        .put("type", "Match")
                        .put("payload", "")
                        .put("proxy", "DIRECT"),
                ),
        )

        val rules = parseClashRules(root)

        assertEquals(listOf(0, 1), rules.map { it.index })
        assertEquals("Match", rules[0].type)
        assertEquals("DIRECT", rules[0].proxy)
        assertFalse(rules[0].disabled)
        assertEquals("youtube", rules[1].payload)
        assertEquals(1234, rules[1].size)
        assertTrue(rules[1].disabled)
        assertEquals(9L, rules[1].hitCount)
    }

    @Test
    fun missingRulesArrayIsAnEmptyResult() {
        assertTrue(parseClashRules(JSONObject()).isEmpty())
    }
}
