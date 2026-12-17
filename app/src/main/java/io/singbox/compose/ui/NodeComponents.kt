package io.singbox.compose.ui

import io.singbox.compose.data.ProxyProfile

/** Legacy profile names remain readable; production UI no longer uses node cards. */
internal fun ProxyProfile.compactDisplayName(): String =
    name.withoutNodeFlagEmoji().ifBlank { "未命名节点" }
