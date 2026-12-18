package io.singbox.compose.core

import org.json.JSONException

internal data class ConnectionTotals(
    val uploadBytes: Long,
    val downlinkBytes: Long,
)

/**
 * Reads the two cumulative counters from mihomo's /connections response
 * without constructing the potentially large connections array.
 */
internal object ConnectionTotalsParser {
    fun parse(body: String): ConnectionTotals {
        val reader = Reader(body)
        reader.skipWhitespace()
        reader.expect('{')
        var upload = 0L
        var download = 0L
        reader.skipWhitespace()
        if (reader.consume('}')) return ConnectionTotals(0, 0)

        while (true) {
            reader.skipWhitespace()
            val key = reader.readString()
            reader.skipWhitespace()
            reader.expect(':')
            reader.skipWhitespace()
            when (key) {
                "uploadTotal" -> {
                    upload = reader.readLongValue().coerceAtLeast(0)
                    reader.skipWhitespace()
                }
                "downloadTotal" -> {
                    download = reader.readLongValue().coerceAtLeast(0)
                    reader.skipWhitespace()
                }
                else -> {
                    reader.skipValue()
                    reader.skipWhitespace()
                }
            }
            when {
                reader.consume(',') -> Unit
                reader.consume('}') -> {
                    reader.skipWhitespace()
                    if (!reader.atEnd()) {
                        throw JSONException("Unexpected data after /connections response")
                    }
                    return ConnectionTotals(upload, download)
                }
                else -> throw JSONException("Expected ',' or '}' in /connections response")
            }
        }
    }

    private class Reader(
        private val text: String,
    ) {
        private var index = 0

        fun atEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun consume(expected: Char): Boolean {
            if (index < text.length && text[index] == expected) {
                index++
                return true
            }
            return false
        }

        fun expect(expected: Char) {
            if (!consume(expected)) {
                throw JSONException("Expected '$expected' in /connections response")
            }
        }

        fun readString(): String {
            expect('"')
            val start = index
            var escaped = false
            while (index < text.length) {
                val char = text[index++]
                if (escaped) {
                    escaped = false
                } else if (char == '\\') {
                    escaped = true
                } else if (char == '"') {
                    val raw = text.substring(start, index - 1)
                    if ('\\' !in raw) return raw
                    return decodeJsonString(raw)
                }
            }
            throw JSONException("Unterminated string in /connections response")
        }

        fun readLongValue(): Long {
            if (index >= text.length) {
                throw JSONException("Missing value in /connections response")
            }
            return when (val char = text[index]) {
                '"' -> {
                    val value = readString()
                    value.toLongOrNull() ?: readDecimal(value)
                }
                '{', '[' -> {
                    skipValue()
                    0L
                }
                't', 'f', 'n' -> {
                    readPrimitive()
                    0L
                }
                else -> {
                    if (char != '-' && !char.isDigit()) {
                        throw JSONException("Invalid counter value in /connections response")
                    }
                    val value = readPrimitive()
                    value.toLongOrNull() ?: readDecimal(value)
                }
            }
        }

        private fun readDecimal(textValue: String): Long =
            textValue.toDoubleOrNull()?.toLong() ?: 0L

        private fun readPrimitive(): String {
            val start = index
            while (index < text.length) {
                val char = text[index]
                if (char.isWhitespace() || char == ',' || char == '}' || char == ']') break
                index++
            }
            if (start == index) throw JSONException("Missing JSON value")
            return text.substring(start, index)
        }

        fun skipValue() {
            if (atEnd()) throw JSONException("Missing JSON value")
            when (text[index]) {
                '{', '[' -> skipComposite()
                '"' -> skipString()
                else -> skipPrimitive()
            }
        }

        private fun skipString() {
            expect('"')
            var escaped = false
            while (index < text.length) {
                val char = text[index++]
                if (escaped) {
                    escaped = false
                } else if (char == '\\') {
                    escaped = true
                } else if (char == '"') {
                    return
                }
            }
            throw JSONException("Unterminated string in /connections response")
        }

        private fun skipPrimitive() {
            val start = index
            while (index < text.length) {
                val char = text[index]
                if (char.isWhitespace() || char == ',' || char == '}' || char == ']') break
                index++
            }
            if (start == index) throw JSONException("Missing JSON value")
        }

        private fun skipComposite() {
            val expectedClosers = ArrayDeque<Char>()
            while (index < text.length) {
                when (text[index++]) {
                    '"' -> {
                        index--
                        skipString()
                    }
                    '{' -> expectedClosers.addLast('}')
                    '[' -> expectedClosers.addLast(']')
                    '}', ']' -> {
                        val expected = expectedClosers.removeLastOrNull()
                            ?: throw JSONException("Unexpected closing delimiter")
                        if (text[index - 1] != expected) {
                            throw JSONException("Mismatched JSON delimiter")
                        }
                        if (expectedClosers.isEmpty()) return
                    }
                }
            }
            throw JSONException("Unterminated JSON value in /connections response")
        }

        private fun decodeJsonString(raw: String): String {
            val result = StringBuilder(raw.length)
            var offset = 0
            while (offset < raw.length) {
                val char = raw[offset++]
                if (char != '\\') {
                    result.append(char)
                    continue
                }
                if (offset >= raw.length) throw JSONException("Invalid string escape")
                when (val escaped = raw[offset++]) {
                    '"', '\\', '/' -> result.append(escaped)
                    'b' -> result.append('\b')
                    'f' -> result.append('\u000C')
                    'n' -> result.append('\n')
                    'r' -> result.append('\r')
                    't' -> result.append('\t')
                    'u' -> {
                        if (offset + 4 > raw.length) throw JSONException("Invalid unicode escape")
                        val hex = raw.substring(offset, offset + 4)
                        val code = hex.toIntOrNull(16)
                            ?: throw JSONException("Invalid unicode escape")
                        result.append(code.toChar())
                        offset += 4
                    }
                    else -> throw JSONException("Unsupported string escape")
                }
            }
            return result.toString()
        }
    }
}
