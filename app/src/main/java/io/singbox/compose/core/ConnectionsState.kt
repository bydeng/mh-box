package io.singbox.compose.core

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConnectionInfo(
    val id: String,
    val host: String,
    val destination: String,
    val network: String,
    val protocol: String,
    val nodeName: String,
    val uploadBytes: Long,
    val downloadBytes: Long,
    val createdAt: Long,
    val connected: Boolean = true,
    val closedAt: Long = 0,
    val rule: String = "",
    val direct: Boolean = false,
)

data class ConnectionsSnapshot(
    val connections: List<ConnectionInfo> = emptyList(),
) {
    private val derived: Derived

    init {
        val active = ArrayList<ConnectionInfo>(connections.size)
        val closed = ArrayList<ConnectionInfo>()
        var uploadBytes = 0L
        var downloadBytes = 0L
        connections.forEach { connection ->
            if (connection.connected) {
                active += connection
                uploadBytes += connection.uploadBytes
                downloadBytes += connection.downloadBytes
            } else {
                closed += connection
            }
        }
        derived = Derived(active, closed, uploadBytes, downloadBytes)
    }

    val activeConnections: List<ConnectionInfo>
        get() = derived.active

    val closedConnections: List<ConnectionInfo>
        get() = derived.closed

    val activeUploadBytes: Long
        get() = derived.uploadBytes

    val activeDownloadBytes: Long
        get() = derived.downloadBytes

    private data class Derived(
        val active: List<ConnectionInfo>,
        val closed: List<ConnectionInfo>,
        val uploadBytes: Long,
        val downloadBytes: Long,
    )
}

object ConnectionsBus {
    private val mutableState = MutableStateFlow(ConnectionsSnapshot())
    val state = mutableState.asStateFlow()

    fun update(connections: List<ConnectionInfo>) {
        mutableState.value = ConnectionsSnapshot(
            connections = connections.sortedWith(
                compareByDescending<ConnectionInfo> { it.connected }
                    .thenByDescending { if (it.connected) it.createdAt else it.closedAt }
                    .thenBy { it.host },
            ),
        )
    }

    fun clear() {
        mutableState.value = ConnectionsSnapshot()
    }
}

class ConnectionEventTracker(
    private val maxClosedConnections: Int = 50,
) {
    private val lock = Any()
    private val active = LinkedHashMap<String, ConnectionInfo>()
    private val closed = ArrayDeque<ConnectionInfo>()

    init {
        require(maxClosedConnections > 0)
    }

    fun upsert(connection: ConnectionInfo) {
        synchronized(lock) {
            val current = if (connection.connected && connection.closedAt == 0L) {
                connection
            } else {
                connection.copy(connected = true, closedAt = 0)
            }
            val previous = active[current.id]
            active[current.id] = if (previous == null) {
                current
            } else {
                val uploadBytes = maxOf(previous.uploadBytes, current.uploadBytes)
                val downloadBytes = maxOf(previous.downloadBytes, current.downloadBytes)
                val createdAt = previous.createdAt.takeIf { it > 0 } ?: current.createdAt
                if (uploadBytes == current.uploadBytes &&
                    downloadBytes == current.downloadBytes &&
                    createdAt == current.createdAt
                ) {
                    current
                } else {
                    current.copy(
                        uploadBytes = uploadBytes,
                        downloadBytes = downloadBytes,
                        createdAt = createdAt,
                    )
                }
            }
        }
    }

    fun close(
        id: String,
        closing: ConnectionInfo? = null,
        closedAt: Long = 0,
    ) {
        if (id.isBlank()) return
        synchronized(lock) {
            val previous = active.remove(id)
            val fromEvent = closing
            val base = previous ?: fromEvent ?: return
            val finalizedClosedAt = closedAt.takeIf { it > 0 }
                ?: fromEvent?.closedAt?.takeIf { it > 0 }
                ?: System.currentTimeMillis()
            val finalized = base.copy(
                id = id,
                host = fromEvent?.host
                    ?.takeIf { it.isNotBlank() && it != "未知目标" }
                    ?: base.host,
                destination = fromEvent?.destination.orEmpty().ifBlank { base.destination },
                network = fromEvent?.network.orEmpty().ifBlank { base.network },
                protocol = fromEvent?.protocol.orEmpty().ifBlank { base.protocol },
                nodeName = fromEvent?.nodeName.orEmpty().ifBlank { base.nodeName },
                rule = fromEvent?.rule.orEmpty().ifBlank { base.rule },
                direct = fromEvent?.direct ?: base.direct,
                uploadBytes = maxOf(base.uploadBytes, fromEvent?.uploadBytes ?: 0),
                downloadBytes = maxOf(base.downloadBytes, fromEvent?.downloadBytes ?: 0),
                connected = false,
                closedAt = finalizedClosedAt,
            )
            closed.removeAll { it.id == id }
            closed.addFirst(finalized)
            while (closed.size > maxClosedConnections) {
                closed.removeLast()
            }
        }
    }

    fun resetActive() {
        synchronized(lock) {
            active.clear()
        }
    }

    fun snapshot(): List<ConnectionInfo> = synchronized(lock) {
        active.values.toList() + closed.toList()
    }

    fun clear() {
        synchronized(lock) {
            active.clear()
            closed.clear()
        }
    }
}

object ConnectionLabels {
    private val ruleSetTagPattern =
        Regex("""rule_set=\[([^\]]+)]|rule_set=([^\s]+)""")
    private val builtInRuleNames = mapOf(
        "dns-not-cn" to "国外网站",
        "cn-domain" to "中国大陆域名",
        "cn-ip" to "中国大陆 IP",
        "bilibili" to "哔哩哔哩直连",
        "youtube" to "YouTube QUIC 拦截",
        "ads" to "广告拦截",
        "dns-private" to "局域网直连",
        "dns-ms-cn" to "Microsoft 国内",
        "dns-fake-cn" to "DNS 国内",
        "dns-fake-foreign" to "DNS 国外",
        "custom-builtinai" to "AI",
        "custom-builtinyoutube" to "YouTube",
        "custom-builtingoogle" to "Google",
        "custom-builtingithub" to "GitHub",
        "custom-builtinonedrive" to "OneDrive",
        "custom-builtinmicrosoft" to "Microsoft",
        "custom-builtintelegramdomain" to "Telegram 域名",
        "custom-builtintelegram" to "Telegram IP",
    )
    private val mihomoPayloadNames = mapOf(
        "cn-domain" to "中国大陆域名",
        "cn_domain" to "中国大陆域名",
        "geosite-cn" to "中国大陆域名",
        "cn-ip" to "中国大陆 IP",
        "geoip-cn" to "中国大陆 IP",
        "private" to "局域网直连",
        "private_domain" to "局域网直连",
        "ads" to "广告拦截",
        "category-ads-all" to "广告拦截",
        "mhbox-youtube" to "YouTube QUIC 拦截",
        "youtube" to "YouTube",
        "google" to "Google",
        "telegram" to "Telegram",
        "microsoft" to "Microsoft",
        "github" to "GitHub",
        "bilibili" to "哔哩哔哩",
        "geolocation-!cn" to "国外网站",
        "global" to "国外网站",
    )

    fun nodeName(
        outbound: String,
        chain: List<String>,
        activeNodeName: String,
        profileNamesByTag: Map<String, String>,
    ): String {
        val candidates = (listOf(outbound) + chain)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        candidates.forEach { tag ->
            when {
                tag == "proxy" -> return activeNodeName.ifBlank { "当前节点" }
                tag == "direct" -> return "直连"
                tag == "block" -> return "拦截"
                tag in profileNamesByTag -> return profileNamesByTag.getValue(tag)
            }
        }
        return when {
            "direct" in candidates -> "直连"
            "proxy" in candidates -> activeNodeName.ifBlank { "当前节点" }
            else -> "当前节点"
        }
    }

    fun isDirectOutbound(outbound: String, chain: List<String>): Boolean =
        (listOf(outbound) + chain).any { it.trim() == "direct" }

    fun ruleName(
        rule: String,
        customRuleNamesByTag: Map<String, String> = emptyMap(),
    ): String {
        val raw = rule.trim()
        if (raw.contains("mhbox-youtube", ignoreCase = true) &&
            raw.contains("NETWORK,UDP", ignoreCase = true) &&
            raw.contains("DST-PORT,443", ignoreCase = true)
        ) {
            return "YouTube QUIC 拦截"
        }
        if (raw.isBlank() ||
            raw.equals("final", ignoreCase = true) ||
            raw.equals("match", ignoreCase = true)
        ) {
            return "默认路由"
        }
        if ('=' !in raw && ',' in raw) {
            val type = raw.substringBefore(',').trim()
            val payload = raw.substringAfter(',').trim()
            if (type.lowercase() in mihomoRuleTypes) {
                return mihomoRuleName(type, payload, customRuleNamesByTag)
            }
        }

        val tags = ruleSetTagPattern.findAll(raw)
            .flatMap { match ->
                val value = match.groupValues[1].ifBlank { match.groupValues[2] }
                value.split(Regex("\\s+")).asSequence()
            }
            .map { it.trim().trim('[', ']') }
            .filter { it.isNotBlank() }
            .toList()
        tags.forEach { tag ->
            customRuleNamesByTag[tag]?.trim()?.takeIf { it.isNotBlank() }?.let { return it }
        }
        tags.forEach { tag ->
            builtInRuleNames[tag]?.let { return it }
            if (tag.startsWith("custom-")) {
                return tag.removePrefix("custom-").ifBlank { "自定义规则" }
            }
            if (tag.isNotBlank()) return tag
        }

        return when {
            raw.contains("protocol=dns") || raw.contains("port=53") -> "DNS 劫持"
            raw.contains("protocol=quic") || raw.contains("port=853") -> "QUIC 拦截"
            raw.contains("ip_is_private=true") -> "局域网直连"
            raw.contains("8.218.1.244") -> "DNS 直连"
            raw.contains("network=icmp") -> "ICMP"
            raw.contains("inbound=mixed-in") -> "本机代理"
            raw.contains("bilibili.com") ||
                raw.contains("hdslb.com") ||
                raw.contains("szbdyd.com") ||
                raw.contains("b23.tv") -> "哔哩哔哩直连"
            raw.contains("browserleaks.com") ||
                raw.contains("github.com") ||
                raw.contains("githubusercontent.com") -> "强制代理"
            raw.contains("googleapis.com") ||
                raw.contains("play.google.com") -> "Google Play"
            raw.contains("domain_suffix=") -> when {
                raw.contains("localhost") ||
                    raw.contains("home.arpa") ||
                    raw.contains("localdomain") -> "局域网直连"
                else -> "域名规则"
            }
            raw.contains("domain_keyword=") || raw.contains("domain=") -> "域名规则"
            raw.contains("ip_cidr=") -> "IP 规则"
            raw.contains("port=") -> "端口规则"
            raw.contains("network=") -> "网络规则"
            else -> "其他规则"
        }
    }

    fun formatBytes(bytes: Long): String {
        val value = bytes.coerceAtLeast(0)
        if (value < 1024) return "$value B"
        val units = arrayOf("KB", "MB", "GB", "TB")
        var scaled = value.toDouble()
        var unitIndex = -1
        while (scaled >= 1024 && unitIndex < units.lastIndex) {
            scaled /= 1024
            unitIndex++
        }
        return if (scaled >= 100) {
            String.format(Locale.US, "%.0f %s", scaled, units[unitIndex])
        } else {
            String.format(Locale.US, "%.1f %s", scaled, units[unitIndex])
        }
    }

    private fun mihomoRuleName(
        type: String,
        payload: String,
        customRuleNamesByTag: Map<String, String>,
    ): String {
        customRuleNamesByTag[payload]?.trim()?.takeIf(String::isNotBlank)?.let { return it }
        val payloadLower = payload.lowercase()
        mihomoPayloadNames[payloadLower]?.let { return it }
        return when (type.lowercase()) {
            "match" -> "默认路由"
            "ruleset" -> payload.ifBlank { "规则集" }
            "geosite" -> if (payload.isBlank()) "GeoSite 域名规则" else "GeoSite · $payload"
            "geoip" -> if (payload.isBlank()) "GeoIP 规则" else "GeoIP · $payload"
            "domain", "domainsuffix", "domainkeyword", "domainregex", "domainwildcard" ->
                if (payload.isBlank()) "域名规则" else "域名规则 · $payload"
            "ipcidr", "srcipcidr", "ipsuffix" ->
                if (payload.isBlank()) "IP 规则" else "IP 规则 · $payload"
            "dstport", "srcport", "inport" ->
                if (payload.isBlank()) "端口规则" else "端口规则 · $payload"
            "network" -> if (payload.isBlank()) "网络规则" else "网络规则 · $payload"
            "processname", "processpath", "processnameregex", "processpathregex",
            "processnamewildcard", "processpathwildcard" -> "进程规则"
            "and", "or", "not" -> "复合规则"
            else -> payload.ifBlank { type }
        }
    }

    private val mihomoRuleTypes = setOf(
        "match",
        "ruleset",
        "geosite",
        "geoip",
        "domain",
        "domainsuffix",
        "domainkeyword",
        "domainregex",
        "domainwildcard",
        "ipcidr",
        "srcipcidr",
        "ipsuffix",
        "dstport",
        "srcport",
        "inport",
        "network",
        "processname",
        "processpath",
        "processnameregex",
        "processpathregex",
        "processnamewildcard",
        "processpathwildcard",
        "and",
        "or",
        "not",
    )
}
