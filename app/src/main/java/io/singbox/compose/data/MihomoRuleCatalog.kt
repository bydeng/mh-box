package io.singbox.compose.data

import java.io.File

internal enum class MihomoRuleBehavior(val value: String) {
    DOMAIN("domain"),
    IPCIDR("ipcidr"),
    CLASSICAL("classical"),
}

internal data class MihomoRuleProvider(
    val name: String,
    val assetFileName: String,
    val sourceUrl: String?,
    val remotePath: String?,
    val behavior: MihomoRuleBehavior,
    val format: String,
    val autoUpdate: Boolean,
    val localPath: String? = null,
)

/**
 * Reviewed routing inventory for the switch from sing-box rule sets to
 * meta-rules-dat's meta branch. Each entry is the same semantic category at an
 * immutable commit; SHA-256 values live in RULE_MAPPING.md and are checked by
 * the offline asset test.
 */
internal object MihomoRuleCatalog {
    val ads = primary(
        name = "ads",
        asset = "geosite-category-ads-all.mrs",
        url = RuleSources.ads,
        path = "geo/geosite/category-ads-all.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val chinaDomains = primary(
        name = "cn-domain",
        asset = "geosite-cn.mrs",
        url = RuleSources.chinaDomains,
        path = "geo/geosite/cn.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val chinaIp = primary(
        name = "cn-ip",
        asset = "geoip-cn.mrs",
        url = RuleSources.chinaIp,
        path = "geo/geoip/cn.mrs",
        behavior = MihomoRuleBehavior.IPCIDR,
    )
    val bilibili = primary(
        name = "bilibili",
        asset = "geosite-bilibili.mrs",
        url = RuleSources.bilibili,
        path = "geo/geosite/bilibili.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val youtube = primary(
        name = "youtube",
        asset = "geosite-youtube.mrs",
        url = RuleSources.youtube,
        path = "geo/geosite/youtube.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val privateDomains = primary(
        name = "dns-private",
        asset = "geosite-private.mrs",
        url = RuleSources.privateDomains,
        path = "geo/geosite/private.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val microsoftCn = primary(
        name = "dns-ms-cn",
        asset = "geosite-microsoft@cn.mrs",
        url = RuleSources.microsoftCn,
        path = "geo/geosite/microsoft@cn.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )
    val geolocationNotCn = primary(
        name = "dns-not-cn",
        asset = "geosite-geolocation-!cn.mrs",
        url = RuleSources.geolocationNotCn,
        path = "geo/geosite/geolocation-!cn.mrs",
        behavior = MihomoRuleBehavior.DOMAIN,
    )

    val fakeIpCn = MihomoRuleProvider(
        name = "fakeip-cn",
        assetFileName = "fakeipfilter-cn.list",
        sourceUrl = null,
        remotePath = null,
        behavior = MihomoRuleBehavior.CLASSICAL,
        format = "text",
        autoUpdate = false,
    )
    val fakeIpForeign = MihomoRuleProvider(
        name = "fakeip-foreign",
        assetFileName = "fakeipfilter-!cn.list",
        sourceUrl = null,
        remotePath = null,
        behavior = MihomoRuleBehavior.CLASSICAL,
        format = "text",
        autoUpdate = false,
    )

    val primaryProviders: List<MihomoRuleProvider> = listOf(
        ads,
        chinaDomains,
        chinaIp,
        bilibili,
        youtube,
        privateDomains,
        microsoftCn,
        geolocationNotCn,
    )

    val localProviders: List<MihomoRuleProvider> = listOf(fakeIpCn, fakeIpForeign)

    val bundledProviders: List<MihomoRuleProvider> = primaryProviders + localProviders

    fun custom(rule: CustomRouteRule): MihomoRuleProvider {
        val format = when (rule.format) {
            RuleSetFormat.MRS -> "mrs"
            RuleSetFormat.TEXT -> "text"
            RuleSetFormat.BINARY ->
                throw IllegalArgumentException(
                    "自定义规则“${rule.name}”仍是旧 sing-box .srs 格式，mihomo 无法读取。" +
                        "原文件已保留；请用 mihomo .mrs 或文本规则地址重新导入该规则",
                )
            RuleSetFormat.SOURCE ->
                throw IllegalArgumentException(
                    "自定义规则“${rule.name}”仍是旧 sing-box JSON 源格式，mihomo 无法读取。" +
                        "原文件已保留；请用 mihomo .mrs 或文本规则地址重新导入该规则",
                )
        }
        val behavior = if (rule.format == RuleSetFormat.TEXT) {
            MihomoRuleBehavior.CLASSICAL
        } else {
            inferMrsBehavior(rule)
        }
        return MihomoRuleProvider(
            name = "custom-${rule.id.replace("-", "")}",
            assetFileName = File(rule.localPath).name,
            sourceUrl = rule.sourceUrl.takeIf(String::isNotBlank),
            remotePath = null,
            behavior = behavior,
            format = format,
            autoUpdate = rule.id.startsWith("builtin-"),
            localPath = rule.localPath,
        )
    }

    fun inferMrsBehavior(rule: CustomRouteRule): MihomoRuleBehavior {
        val hint = "${rule.sourceUrl} ${rule.localPath}".lowercase()
        return when {
            "/geoip/" in hint || File(rule.localPath).name.startsWith("geoip-") ->
                MihomoRuleBehavior.IPCIDR
            "/geosite/" in hint || File(rule.localPath).name.startsWith("geosite-") ->
                MihomoRuleBehavior.DOMAIN
            else -> throw IllegalArgumentException(
                "自定义 .mrs 规则“${rule.name}”无法判定 behavior。" +
                    "请使用 meta-rules-dat 的 geo/geosite 或 geo/geoip 规则地址",
            )
        }
    }

    private fun primary(
        name: String,
        asset: String,
        url: String,
        path: String,
        behavior: MihomoRuleBehavior,
    ): MihomoRuleProvider = MihomoRuleProvider(
        name = name,
        assetFileName = asset,
        sourceUrl = url,
        remotePath = path,
        behavior = behavior,
        format = "mrs",
        autoUpdate = true,
    )
}
