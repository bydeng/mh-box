package io.singbox.compose.data

import org.json.JSONArray
import org.json.JSONObject

internal data class DecodedJsonArray<T>(
    val items: List<T>,
    val invalidCount: Int,
)

/** Decodes each record independently so one damaged object cannot hide the rest. */
internal object ResilientJsonArray {
    fun <T> decode(
        raw: String,
        parse: (JSONObject) -> T,
    ): DecodedJsonArray<T> {
        val array = runCatching { JSONArray(raw) }.getOrElse {
            return DecodedJsonArray(emptyList(), 1)
        }
        val items = mutableListOf<T>()
        var invalid = 0
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
            if (item == null) {
                invalid++
                continue
            }
            runCatching { parse(item) }
                .onSuccess(items::add)
                .onFailure { invalid++ }
        }
        return DecodedJsonArray(items, invalid)
    }
}
