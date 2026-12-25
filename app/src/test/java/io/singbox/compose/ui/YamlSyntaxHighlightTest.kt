package io.singbox.compose.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YamlSyntaxHighlightTest {
    private fun tokens(source: String): List<Pair<String, YamlTokenType>> =
        parseYamlTokens(source).map { source.substring(it.start, it.end) to it.type }

    @Test
    fun highlightsKeysNumbersAndComments() {
        val source = "port: 7890 # listen\nmode: rule\n"
        assertEquals(
            listOf(
                "port" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "7890" to YamlTokenType.NUMBER,
                "# listen" to YamlTokenType.COMMENT,
                "mode" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "rule" to YamlTokenType.STRING,
            ),
            tokens(source),
        )
    }

    @Test
    fun handlesListItemsQuotedHashesUrlsAndAnchors() {
        val source = "- name: \"HK #1\" # tag\n" +
            "  url: https://a.b:8443/x#part\n" +
            "  pass: 'a''#b'\n" +
            "  anchor: &base value\n" +
            "  alias: *base\n"
        assertEquals(
            listOf(
                "-" to YamlTokenType.PUNCTUATION,
                "name" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "\"HK #1\"" to YamlTokenType.STRING,
                "# tag" to YamlTokenType.COMMENT,
                "url" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "https://a.b:8443/x#part" to YamlTokenType.STRING,
                "pass" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "'a''#b'" to YamlTokenType.STRING,
                "anchor" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "&base" to YamlTokenType.ANCHOR,
                "value" to YamlTokenType.STRING,
                "alias" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "*base" to YamlTokenType.ANCHOR,
            ),
            tokens(source),
        )
    }

    @Test
    fun keepsBlockScalarBodyAsStrings() {
        val source = "script: |\n  key: not-a-key\n  # not-a-comment\nnext: yes\n"
        assertEquals(
            listOf(
                "script" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "|" to YamlTokenType.BLOCK,
                "key: not-a-key" to YamlTokenType.STRING,
                "# not-a-comment" to YamlTokenType.STRING,
                "next" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "yes" to YamlTokenType.BOOLEAN,
            ),
            tokens(source),
        )
    }

    @Test
    fun classifiesBooleanNumberAndDocumentMarkers() {
        val source = "---\na: -12\nb: +3.5\nc: 1e3\nd: 0xFF\ne: ~\nf: Off\ng: 5000ms\n"
        assertEquals(
            listOf(
                "---" to YamlTokenType.PUNCTUATION,
                "a" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "-12" to YamlTokenType.NUMBER,
                "b" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "+3.5" to YamlTokenType.NUMBER,
                "c" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "1e3" to YamlTokenType.NUMBER,
                "d" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "0xFF" to YamlTokenType.NUMBER,
                "e" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "~" to YamlTokenType.BOOLEAN,
                "f" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "Off" to YamlTokenType.BOOLEAN,
                "g" to YamlTokenType.KEY,
                ":" to YamlTokenType.PUNCTUATION,
                "5000ms" to YamlTokenType.STRING,
            ),
            tokens(source),
        )
    }

    @Test
    fun visualTransformationKeepsTextOffsetsAndAppliesStyles() {
        val colors = YamlHighlightColors(
            key = Color(0xFF111111),
            string = Color(0xFF222222),
            number = Color(0xFF333333),
            boolean = Color(0xFF444444),
            comment = Color(0xFF555555),
            anchor = Color(0xFF666666),
            punctuation = Color(0xFF777777),
            block = Color(0xFF888888),
        )
        val transformation = YamlHighlightVisualTransformation(colors)
        val source = "a: 1 # note"
        val transformed = transformation.filter(AnnotatedString(source))
        assertEquals(source, transformed.text.text)
        assertEquals(OffsetMapping.Identity, transformed.offsetMapping)
        val spans = transformed.text.spanStyles
        assertTrue(spans.any { it.start == 0 && it.end == 1 && it.item.color == colors.key })
        assertTrue(spans.any { it.start == 3 && it.end == 4 && it.item.color == colors.number })
        assertTrue(spans.any { it.start == 5 && it.end == 11 && it.item.color == colors.comment })
    }
}
