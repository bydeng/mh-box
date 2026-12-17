package io.singbox.compose.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.singbox.compose.R
import io.singbox.compose.data.NodeSortOrder
import io.singbox.compose.data.ProxyProfile
import java.util.Locale

private val nodeRegionOrder = RegionCatalog.regions.withIndex()
    .associate { (index, region) -> region.code to index }

internal fun filterNodeSearchResults(
    profiles: List<ProxyProfile>,
    query: String,
): List<ProxyProfile> {
    val raw = query.trim()
    if (raw.isBlank()) return emptyList()
    val compactQuery = normalizeNodeSearch(raw)
    if (compactQuery.isBlank()) return emptyList()
    val region = RegionCatalog.resolve(raw)
    val regionAliases = region
        ?.let { info ->
            (info.aliases + info.code)
                .map(::normalizeNodeSearch)
                .filter { it.isNotBlank() }
                .distinct()
                .sortedByDescending { it.length }
        }
        .orEmpty()
    val regionOnly = compactQuery in regionAliases
    val remainder = if (region == null) {
        compactQuery
    } else {
        var value = compactQuery
        regionAliases.forEach { alias -> value = value.replace(alias, "") }
        value
    }
    val extraNeedles = Regex("[a-z]+|\\d+|[\\u4e00-\\u9fff]+")
        .findAll(remainder)
        .map { it.value }
        .filter { it.isNotBlank() }
        .toList()
    return profiles.filter { profile ->
        val searchable = buildString {
            append(profile.name)
            append(' ')
            append(profile.host)
            append(' ')
            append(profile.type.label)
        }
        val compactText = normalizeNodeSearch(searchable)
        if (compactText.contains(compactQuery) ||
            searchable.contains(raw, ignoreCase = true)
        ) {
            return@filter true
        }
        if (region == null) return@filter false
        val profileRegion = RegionCatalog.resolve(profile.name)?.code ?: return@filter false
        if (profileRegion != region.code) return@filter false
        regionOnly || extraNeedles.all { needle -> compactText.contains(needle) }
    }
}

internal fun sortNodeProfiles(
    profiles: List<ProxyProfile>,
    order: NodeSortOrder,
): List<ProxyProfile> = when (order) {
    NodeSortOrder.LATENCY -> profiles.sortedWith(
        compareBy<ProxyProfile> { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { nodeRegionRank(it) }
            .thenBy { nodeSortName(it) }
            .thenBy { it.id },
    )
    NodeSortOrder.REGION -> profiles.sortedWith(
        compareBy<ProxyProfile> { nodeRegionRank(it) }
            .thenBy { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { nodeSortName(it) }
            .thenBy { it.id },
    )
    NodeSortOrder.NAME -> profiles.sortedWith(
        compareBy<ProxyProfile> { nodeSortName(it) }
            .thenBy { nodeRegionRank(it) }
            .thenBy { it.latencyMs ?: Int.MAX_VALUE }
            .thenBy { it.id },
    )
}

private fun nodeRegionRank(profile: ProxyProfile): Int =
    RegionCatalog.resolve(profile.name)?.let { nodeRegionOrder[it.code] } ?: Int.MAX_VALUE

private fun nodeSortName(profile: ProxyProfile): String =
    profile.compactDisplayName().trim().lowercase(Locale.ROOT)

private fun normalizeNodeSearch(value: String): String = buildString {
    value.lowercase().forEach { character ->
        if (character.isLetterOrDigit()) append(character)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NodeCard(
    profile: ProxyProfile,
    selected: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
    latencyError: String? = null,
) {
    val semantic = AppSemanticColors
    val dark = LocalIsDarkTheme.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppDimens.CardCorner),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            AppDimens.BorderWidth,
            if (selected) semantic.sage else semantic.cardBorder(dark),
        ),
        shadowElevation = AppDimens.CardElevation,
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onMore)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegionBadge(
                name = profile.name,
                size = 31.dp,
                corner = 10.dp,
                fontSize = 12.sp,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 8.dp),
            ) {
                Text(
                    profile.compactDisplayName(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = AppTextSizes.ItemTitle,
                        lineHeight = AppTextSizes.ItemTitleLine,
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(profile.type.label)
                        regionLabel(profile.name)?.let { append(" · $it") }
                    },
                    modifier = Modifier.padding(top = 1.dp),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = AppTextSizes.ItemMeta,
                        lineHeight = AppTextSizes.ItemMetaLine,
                    ),
                    color = semantic.muted,
                    letterSpacing = 0.sp,
                    maxLines = 1,
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(17.dp)
                        .clip(CircleShape)
                        .background(semantic.accentStrong),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_check),
                        contentDescription = "当前节点",
                        tint = semantic.onAccentStrong,
                        modifier = Modifier.size(10.dp),
                    )
                }
                Spacer(Modifier.size(4.dp))
            }
            when {
                latencyError != null -> Text(
                    latencyError,
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.rose,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                profile.latencyMs != null -> Text(
                    "${profile.latencyMs} ms",
                    style = MaterialTheme.typography.labelLarge,
                    color = latencyColor(profile.latencyMs),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onFavorite),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(
                        if (profile.favorite) R.drawable.ic_star else R.drawable.ic_star_outline,
                    ),
                    contentDescription = if (profile.favorite) "取消收藏" else "收藏",
                    tint = if (profile.favorite) semantic.sand else semantic.subtle,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
internal fun latencyColor(latency: Int?): androidx.compose.ui.graphics.Color = when {
    latency == null -> AppSemanticColors.subtle
    latency < 120 -> AppSemanticColors.sage
    latency < 260 -> AppSemanticColors.sand
    else -> AppSemanticColors.rose
}

internal fun ProxyProfile.compactDisplayName(): String =
    name.withoutNodeFlagEmoji().ifBlank { "未命名节点" }

private fun regionLabel(name: String): String? =
    RegionCatalog.resolve(name)?.displayName
