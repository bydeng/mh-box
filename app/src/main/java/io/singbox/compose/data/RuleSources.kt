package io.singbox.compose.data

object RuleSources {
    const val META_RULES_BRANCH = "meta"
    const val META_RULES_COMMIT = "76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08"
    const val QICHIYUHUB_RULE_BRANCH = "main"
    const val QICHIYUHUB_RULE_COMMIT = "0ab739e77758cfafb8a146e7afcd99cb7e146dd7"

    private const val ROOT =
        "https://raw.githubusercontent.com/MetaCubeX/meta-rules-dat/$META_RULES_COMMIT"
    private const val QICHIYUHUB_ROOT =
        "https://raw.githubusercontent.com/qichiyuhub/rule/$QICHIYUHUB_RULE_COMMIT"

    val ads = url("geo/geosite/category-ads-all.mrs")
    val chinaDomains = url("geo/geosite/cn.mrs")
    val chinaIp = url("geo/geoip/cn.mrs")
    val ai = url("geo/geosite/category-ai-!cn.mrs")
    val bilibili = url("geo/geosite/bilibili.mrs")
    val youtube = url("geo/geosite/youtube.mrs")
    val telegram = url("geo/geoip/telegram.mrs")
    val google = url("geo/geosite/google.mrs")
    val github = url("geo/geosite/github.mrs")
    val onedrive = url("geo/geosite/onedrive.mrs")
    val microsoft = url("geo/geosite/microsoft.mrs")
    val telegramDomain = url("geo/geosite/telegram.mrs")
    val privateDomains = url("geo/geosite/private.mrs")
    val microsoftCn = url("geo/geosite/microsoft@cn.mrs")
    val geolocationNotCn = url("geo/geosite/geolocation-!cn.mrs")
    val fakeIpFilterCn = "$QICHIYUHUB_ROOT/rules/fakeipfilter-cn.json"
    val fakeIpFilterNotCn = "$QICHIYUHUB_ROOT/rules/fakeipfilter-!cn.json"

    fun url(path: String): String = "$ROOT/${path.trimStart('/')}"
}
