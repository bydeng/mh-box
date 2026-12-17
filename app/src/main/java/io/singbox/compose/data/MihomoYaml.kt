package io.singbox.compose.data

/**
 * Small deterministic YAML emitter for the native mihomo configuration.
 *
 * Keeping the emitter here avoids exposing a YAML library or mihomo field names
 * to ViewModels and UI code. All user-controlled strings are double quoted.
 */
internal sealed interface MihomoYaml {
    data class MapValue(val entries: LinkedHashMap<String, MihomoYaml>) : MihomoYaml
    data class ListValue(val items: List<MihomoYaml>) : MihomoYaml
    data class Scalar(val encoded: String) : MihomoYaml
}

internal fun mihomoMap(block: MihomoMapBuilder.() -> Unit): MihomoYaml.MapValue =
    MihomoMapBuilder().apply(block).build()

internal class MihomoMapBuilder {
    private val entries = linkedMapOf<String, MihomoYaml>()

    operator fun set(key: String, value: String) {
        entries[key] = mihomoString(value)
    }

    operator fun set(key: String, value: Number) {
        entries[key] = MihomoYaml.Scalar(value.toString())
    }

    operator fun set(key: String, value: Boolean) {
        entries[key] = MihomoYaml.Scalar(value.toString())
    }

    operator fun set(key: String, value: MihomoYaml) {
        entries[key] = value
    }

    infix fun String.to(value: String) {
        entries[this] = mihomoString(value)
    }

    infix fun String.to(value: Number) {
        entries[this] = MihomoYaml.Scalar(value.toString())
    }

    infix fun String.to(value: Boolean) {
        entries[this] = MihomoYaml.Scalar(value.toString())
    }

    infix fun String.to(value: MihomoYaml) {
        entries[this] = value
    }

    fun putIf(condition: Boolean, key: String, value: MihomoYaml) {
        if (condition) entries[key] = value
    }

    fun putIfNotBlank(key: String, value: String?) {
        if (!value.isNullOrBlank()) entries[key] = mihomoString(value)
    }

    fun putStrings(key: String, values: Collection<String>) {
        if (values.isNotEmpty()) entries[key] = mihomoStrings(values)
    }

    fun build(): MihomoYaml.MapValue = MihomoYaml.MapValue(entries)
}

internal fun mihomoList(vararg values: MihomoYaml): MihomoYaml.ListValue =
    MihomoYaml.ListValue(values.toList())

internal fun mihomoStrings(values: Collection<String>): MihomoYaml.ListValue =
    MihomoYaml.ListValue(values.map(::mihomoString))

internal fun mihomoString(value: String): MihomoYaml.Scalar =
    MihomoYaml.Scalar("\"${value.yamlEscaped()}\"")

internal fun MihomoYaml.render(): String = buildString {
    append(renderNode(this@render, 0))
}

private fun renderNode(node: MihomoYaml, indent: Int): String = when (node) {
    is MihomoYaml.Scalar -> node.encoded
    is MihomoYaml.MapValue -> renderMap(node, indent)
    is MihomoYaml.ListValue -> renderList(node, indent)
}

private fun renderMap(node: MihomoYaml.MapValue, indent: Int): String {
    if (node.entries.isEmpty()) return "{}"
    return buildString {
        node.entries.forEach { (key, value) ->
            append(" ".repeat(indent))
            append(yamlKey(key))
            append(':')
            when (value) {
                is MihomoYaml.Scalar -> append(' ').append(value.encoded).append('\n')
                is MihomoYaml.MapValue -> {
                    if (value.entries.isEmpty()) {
                        append(" {}\n")
                    } else {
                        append('\n').append(renderMap(value, indent + 2))
                    }
                }
                is MihomoYaml.ListValue -> {
                    if (value.items.isEmpty()) {
                        append(" []\n")
                    } else {
                        append('\n').append(renderList(value, indent + 2))
                    }
                }
            }
        }
    }
}

private fun renderList(node: MihomoYaml.ListValue, indent: Int): String {
    if (node.items.isEmpty()) return "[]"
    return buildString {
        node.items.forEach { value ->
            append(" ".repeat(indent)).append("- ")
            when (value) {
                is MihomoYaml.Scalar -> append(value.encoded).append('\n')
                is MihomoYaml.MapValue -> {
                    if (value.entries.isEmpty()) {
                        append("{}\n")
                    } else {
                        val entries = value.entries.entries.toList()
                        val first = entries.first()
                        append(yamlKey(first.key)).append(':')
                        when (val firstValue = first.value) {
                            is MihomoYaml.Scalar ->
                                append(' ').append(firstValue.encoded).append('\n')
                            is MihomoYaml.MapValue -> {
                                if (firstValue.entries.isEmpty()) {
                                    append(" {}\n")
                                } else {
                                    append('\n').append(renderMap(firstValue, indent + 4))
                                }
                            }
                            is MihomoYaml.ListValue -> {
                                if (firstValue.items.isEmpty()) {
                                    append(" []\n")
                                } else {
                                    append('\n').append(renderList(firstValue, indent + 4))
                                }
                            }
                        }
                        entries.drop(1).forEach { (key, nested) ->
                            append(" ".repeat(indent + 2)).append(yamlKey(key)).append(':')
                            when (nested) {
                                is MihomoYaml.Scalar ->
                                    append(' ').append(nested.encoded).append('\n')
                                is MihomoYaml.MapValue -> {
                                    if (nested.entries.isEmpty()) {
                                        append(" {}\n")
                                    } else {
                                        append('\n').append(renderMap(nested, indent + 4))
                                    }
                                }
                                is MihomoYaml.ListValue -> {
                                    if (nested.items.isEmpty()) {
                                        append(" []\n")
                                    } else {
                                        append('\n').append(renderList(nested, indent + 4))
                                    }
                                }
                            }
                        }
                    }
                }
                is MihomoYaml.ListValue -> append('\n').append(renderList(value, indent + 2))
            }
        }
    }
}

private fun yamlKey(value: String): String =
    if (value.matches(Regex("""[A-Za-z0-9_.-]+"""))) value else mihomoString(value).encoded

private fun String.yamlEscaped(): String = buildString(length) {
    this@yamlEscaped.forEach { character ->
        when (character) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (character.code < 0x20) {
                append("\\u").append(character.code.toString(16).padStart(4, '0'))
            } else {
                append(character)
            }
        }
    }
}
