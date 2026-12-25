package io.singbox.compose.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import io.singbox.compose.data.AppThemeStyle

internal enum class YamlTokenType {
    KEY,
    STRING,
    NUMBER,
    BOOLEAN,
    COMMENT,
    ANCHOR,
    PUNCTUATION,
    BLOCK,
}

internal data class YamlToken(
    val start: Int,
    val end: Int,
    val type: YamlTokenType,
)

private val YAML_BOOLEAN_LITERALS = setOf(
    "true", "false", "yes", "no", "on", "off", "null", "~",
)

private val YAML_NUMBER_REGEX = Regex(
    """^[-+]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][-+]?\d+)?$|^0x[0-9a-fA-F]+$""",
)

/**
 * Lightweight line-based YAML tokenizer for read-friendly editor highlighting.
 * It is intentionally tolerant: anything unrecognised stays plain text instead
 * of failing, because the real mihomo validator runs on save.
 */
internal fun parseYamlTokens(source: String): List<YamlToken> {
    if (source.isEmpty()) return emptyList()
    val tokens = ArrayList<YamlToken>()
    var lineStart = 0
    var blockIndent = -1
    while (lineStart < source.length) {
        var lineEnd = source.indexOf('\n', lineStart)
        if (lineEnd < 0) lineEnd = source.length
        var contentEnd = lineEnd
        if (contentEnd > lineStart && source[contentEnd - 1] == '\r') contentEnd--
        val nextLine = lineEnd + 1
        val indent = leadingIndent(source, lineStart, contentEnd)
        val blank = lineStart + indent >= contentEnd
        if (blockIndent >= 0) {
            if (blank || indent > blockIndent) {
                if (!blank) {
                    tokens += YamlToken(
                        lineStart + indent,
                        contentEnd,
                        YamlTokenType.STRING,
                    )
                }
                lineStart = nextLine
                continue
            }
            blockIndent = -1
        }
        if (!blank) {
            val opensBlock = parseYamlLine(source, lineStart, contentEnd, tokens)
            if (opensBlock) blockIndent = indent
        }
        lineStart = nextLine
    }
    return tokens.sortedBy { it.start }
}

private fun leadingIndent(source: String, start: Int, end: Int): Int {
    var index = start
    while (index < end && (source[index] == ' ' || source[index] == '\t')) index++
    return index - start
}

private fun skipSpaces(source: String, from: Int, end: Int): Int {
    var index = from
    while (index < end && source[index].isWhitespace()) index++
    return index
}

private fun findCommentStart(source: String, start: Int, end: Int): Int {
    var single = false
    var double = false
    var index = start
    while (index < end) {
        val char = source[index]
        if (double) {
            if (char == '\\' && index + 1 < end) {
                index += 2
                continue
            }
            if (char == '"') double = false
        } else if (single) {
            if (char == '\'') {
                if (index + 1 < end && source[index + 1] == '\'') {
                    index += 2
                    continue
                }
                single = false
            }
        } else {
            when (char) {
                '"' -> double = true
                '\'' -> single = true
                '#' -> {
                    if (index == start || source[index - 1].isWhitespace()) return index
                }
            }
        }
        index++
    }
    return -1
}

private fun findMappingColon(source: String, start: Int, end: Int): Int {
    var single = false
    var double = false
    var index = start
    while (index < end) {
        val char = source[index]
        if (double) {
            if (char == '\\' && index + 1 < end) {
                index += 2
                continue
            }
            if (char == '"') double = false
        } else if (single) {
            if (char == '\'') {
                if (index + 1 < end && source[index + 1] == '\'') {
                    index += 2
                    continue
                }
                single = false
            }
        } else {
            when (char) {
                '"' -> double = true
                '\'' -> single = true
                ':' -> {
                    if (index + 1 == end || source[index + 1].isWhitespace()) return index
                }
            }
        }
        index++
    }
    return -1
}

private fun findClosingQuote(source: String, start: Int, end: Int, quote: Char): Int {
    var index = start + 1
    while (index < end) {
        val char = source[index]
        if (quote == '"' && char == '\\' && index + 1 < end) {
            index += 2
            continue
        }
        if (char == quote) {
            if (quote == '\'' && index + 1 < end && source[index + 1] == '\'') {
                index += 2
                continue
            }
            return index + 1
        }
        index++
    }
    return end
}

private fun parseYamlLine(
    source: String,
    start: Int,
    end: Int,
    tokens: MutableList<YamlToken>,
): Boolean {
    if (start >= end) return false
    val commentIndex = findCommentStart(source, start, end)
    val contentEnd = if (commentIndex >= 0) commentIndex else end
    if (commentIndex >= 0) {
        tokens += YamlToken(commentIndex, end, YamlTokenType.COMMENT)
    }
    var pos = skipSpaces(source, start, contentEnd)
    if (pos >= contentEnd) return false

    val trimmed = source.substring(pos, contentEnd).trimEnd()
    if (trimmed == "---" || trimmed == "...") {
        tokens += YamlToken(pos, pos + trimmed.length, YamlTokenType.PUNCTUATION)
        return false
    }

    while (pos < contentEnd &&
        source[pos] == '-' &&
        (pos + 1 == contentEnd || source[pos + 1].isWhitespace())
    ) {
        tokens += YamlToken(pos, pos + 1, YamlTokenType.PUNCTUATION)
        pos = skipSpaces(source, pos + 1, contentEnd)
    }
    if (pos >= contentEnd) return false

    val colon = findMappingColon(source, pos, contentEnd)
    if (colon >= 0) {
        var keyEnd = colon
        while (keyEnd > pos && source[keyEnd - 1].isWhitespace()) keyEnd--
        if (keyEnd > pos) {
            tokens += YamlToken(pos, keyEnd, YamlTokenType.KEY)
        }
        tokens += YamlToken(colon, colon + 1, YamlTokenType.PUNCTUATION)
        return highlightYamlScalar(source, colon + 1, contentEnd, tokens)
    }
    return highlightYamlScalar(source, pos, contentEnd, tokens)
}

private fun highlightYamlScalar(
    source: String,
    from: Int,
    to: Int,
    tokens: MutableList<YamlToken>,
): Boolean {
    var pos = skipSpaces(source, from, to)
    while (pos < to) {
        val char = source[pos]
        if (char == '|' || char == '>') {
            var end = pos + 1
            while (end < to && (source[end] == '+' || source[end] == '-' || source[end].isDigit())) {
                end++
            }
            tokens += YamlToken(pos, end, YamlTokenType.BLOCK)
            return true
        }
        if (char == '&' || char == '*' || char == '!') {
            var end = pos + 1
            while (end < to && !source[end].isWhitespace()) end++
            tokens += YamlToken(pos, end, YamlTokenType.ANCHOR)
            pos = skipSpaces(source, end, to)
            continue
        }
        if (char == '"' || char == '\'') {
            val end = findClosingQuote(source, pos, to, char)
            tokens += YamlToken(pos, end, YamlTokenType.STRING)
            return false
        }
        break
    }
    if (pos >= to) return false
    var end = to
    while (end > pos && source[end - 1].isWhitespace()) end--
    if (end <= pos) return false
    val value = source.substring(pos, end)
    val type = when {
        value.lowercase() in YAML_BOOLEAN_LITERALS -> YamlTokenType.BOOLEAN
        YAML_NUMBER_REGEX.matches(value) -> YamlTokenType.NUMBER
        else -> YamlTokenType.STRING
    }
    tokens += YamlToken(pos, end, type)
    return false
}

@Immutable
internal data class YamlHighlightColors(
    val key: Color,
    val string: Color,
    val number: Color,
    val boolean: Color,
    val comment: Color,
    val anchor: Color,
    val punctuation: Color,
    val block: Color,
)

@Composable
internal fun rememberYamlHighlightColors(): YamlHighlightColors {
    val signal = LocalAppThemeStyle.current == AppThemeStyle.SIGNAL_DESK
    val palette = signalPalette()
    val scheme = MaterialTheme.colorScheme
    val semantic = AppSemanticColors
    return remember(signal, palette, scheme, semantic) {
        if (signal) {
            YamlHighlightColors(
                key = palette.skyInk,
                string = palette.ok,
                number = palette.orangeInk,
                boolean = palette.sandInk,
                comment = palette.subtle,
                anchor = palette.roseInk,
                punctuation = palette.muted,
                block = palette.orangeInk,
            )
        } else {
            YamlHighlightColors(
                key = semantic.blue,
                string = semantic.sage,
                number = semantic.sand,
                boolean = semantic.rose,
                comment = semantic.subtle,
                anchor = scheme.primary,
                punctuation = semantic.muted,
                block = semantic.sand,
            )
        }
    }
}

internal fun buildYamlHighlightedString(
    source: String,
    tokens: List<YamlToken>,
    colors: YamlHighlightColors,
): AnnotatedString = buildAnnotatedString {
    append(source)
    tokens.forEach { token ->
        val start = token.start.coerceIn(0, source.length)
        val end = token.end.coerceIn(start, source.length)
        if (end <= start) return@forEach
        val style = when (token.type) {
            YamlTokenType.KEY -> SpanStyle(color = colors.key, fontWeight = FontWeight.SemiBold)
            YamlTokenType.STRING -> SpanStyle(color = colors.string)
            YamlTokenType.NUMBER -> SpanStyle(color = colors.number)
            YamlTokenType.BOOLEAN -> SpanStyle(color = colors.boolean, fontWeight = FontWeight.Medium)
            YamlTokenType.COMMENT -> SpanStyle(
                color = colors.comment,
                fontStyle = FontStyle.Italic,
            )
            YamlTokenType.ANCHOR -> SpanStyle(color = colors.anchor)
            YamlTokenType.PUNCTUATION -> SpanStyle(color = colors.punctuation)
            YamlTokenType.BLOCK -> SpanStyle(
                color = colors.block,
                fontWeight = FontWeight.SemiBold,
            )
        }
        addStyle(style, start, end)
    }
}

internal class YamlHighlightVisualTransformation(
    private val colors: YamlHighlightColors,
) : VisualTransformation {
    private var cachedSource: String? = null
    private var cachedResult: AnnotatedString? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val source = text.text
        val highlighted = if (source == cachedSource && cachedResult != null) {
            cachedResult!!
        } else {
            buildYamlHighlightedString(source, parseYamlTokens(source), colors).also {
                cachedSource = source
                cachedResult = it
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    override fun equals(other: Any?): Boolean =
        other is YamlHighlightVisualTransformation && other.colors == colors

    override fun hashCode(): Int = colors.hashCode()
}
