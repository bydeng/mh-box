package io.singbox.compose.data

import org.json.JSONObject

internal object NodeSelectionCodec {
    fun decode(raw: String?): Map<String, Map<String, String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                val profileIds = root.keys()
                while (profileIds.hasNext()) {
                    val profileId = profileIds.next()
                    val groups = root.optJSONObject(profileId) ?: continue
                    val selections = buildMap {
                        val groupNames = groups.keys()
                        while (groupNames.hasNext()) {
                            val group = groupNames.next()
                            val proxy = groups.optString(group).trim()
                            if (group.isNotBlank() && proxy.isNotBlank()) {
                                put(group, proxy)
                            }
                        }
                    }
                    if (selections.isNotEmpty()) put(profileId, selections)
                }
            }
        }.getOrDefault(emptyMap())
    }

    fun encode(value: Map<String, Map<String, String>>): String {
        val root = JSONObject()
        value.forEach { (profileId, groups) ->
            val groupObject = JSONObject()
            groups.forEach { (group, proxy) -> groupObject.put(group, proxy) }
            root.put(profileId, groupObject)
        }
        return root.toString()
    }
}
