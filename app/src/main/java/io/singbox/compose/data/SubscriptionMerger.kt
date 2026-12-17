package io.singbox.compose.data

import java.util.UUID

data class SubscriptionMergeResult(
    val profiles: List<ProxyProfile>,
    val subscriptions: List<SubscriptionGroup>,
    val selectedProfileId: String?,
    val subscription: SubscriptionGroup,
)

object SubscriptionMerger {
    fun merge(
        currentProfiles: List<ProxyProfile>,
        currentSubscriptions: List<SubscriptionGroup>,
        importedProfiles: List<ProxyProfile>,
        draft: SubscriptionDraft,
        selectedProfileId: String?,
        now: Long = System.currentTimeMillis(),
        newGroupId: String = UUID.randomUUID().toString(),
    ): SubscriptionMergeResult {
        val existingGroup = currentSubscriptions.firstOrNull { it.url == draft.url }
        val group = existingGroup?.copy(
            name = draft.name,
            updatedAt = now,
        ) ?: SubscriptionGroup(
            id = newGroupId,
            name = draft.name,
            url = draft.url,
            addedAt = now,
            updatedAt = now,
        )
        val importedKeys = importedProfiles.mapTo(mutableSetOf()) { it.identityKey() }
        val retained = currentProfiles.filterNot {
            it.subscriptionId == group.id ||
                (it.subscriptionId == null && it.identityKey() in importedKeys)
        }
        val previousPool = currentProfiles
            .filter { it.subscriptionId == null || it.subscriptionId == group.id }
            .toMutableList()
        val imported = importedProfiles.map { profile ->
            val exactIndex = previousPool.indexOfFirst {
                it.identityKey() == profile.identityKey()
            }
            val endpointIndex = if (exactIndex >= 0) {
                exactIndex
            } else {
                previousPool.indexOfFirst {
                    it.endpointIdentityKey() == profile.endpointIdentityKey()
                }
            }
            val previous = if (endpointIndex >= 0) {
                previousPool.removeAt(endpointIndex)
            } else {
                null
            }
            profile.copy(
                id = previous?.id ?: profile.id,
                latencyMs = previous?.latencyMs,
                subscriptionId = group.id,
            )
        }
        val profiles = retained + imported
        val subscriptions = currentSubscriptions.filterNot { it.id == group.id } + group
        val selected = selectedProfileId
            ?.takeIf { id -> profiles.any { it.id == id } }
            ?: imported.firstOrNull()?.id
            ?: profiles.firstOrNull()?.id
        return SubscriptionMergeResult(
            profiles = profiles,
            subscriptions = subscriptions,
            selectedProfileId = selected,
            subscription = group,
        )
    }
}

internal fun ProxyProfile.identityKey(): String =
    sourceUri ?: "$name|$type|$host|$port|$outbound"

private fun ProxyProfile.endpointIdentityKey(): String =
    "${type.name}|${host.trim().lowercase()}|$port"
