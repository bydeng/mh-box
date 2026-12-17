# mihomo rule-provider 清单

应用运行时的代理、策略组和主分流规则来自用户导入的完整 mihomo YAML。
应用只注入一条内置的 YouTube QUIC 阻断规则，以及 IPv6 关闭时的前置
`IP-CIDR,::/0,REJECT`；不会把其他内部规则混入用户配置。DNS 快照只供可选的
“内置 DNS 覆写”使用。该开关默认关闭，开启后才会注册 `sbc-dns-*` 提供者
并替换外部配置的 `dns`。

## 自动注入的内置主规则

| 数据来源 | meta/geo 路径 | 提供者 | behavior / format | 规则与目标 |
| --- | --- | --- | --- | --- |
| YouTube 域名（固定提交 `76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08`） | `geo/geosite/youtube.mrs` | `mhbox-youtube` | `domain` / `mrs` | `AND,((RULE-SET,mhbox-youtube),(NETWORK,UDP),(DST-PORT,443)),REJECT` |

该提供者始终使用随包文件
`rules/mrs/geosite-youtube.mrs`（SHA-256
`f26438652435269e553a000aea4470288f75b2364169d652c4cdaa8019c436d`），
即使导入配置里存在同名提供者，也会替换为这份本地只读快照，不能由远端
覆盖。规则会去重，并插在第一条 YouTube 相关规则（`youtube`、
`googlevideo`、`youtu.be`、`ytimg`）之前；如果配置没有显式 YouTube
规则，则紧跟在关闭 IPv6 时的 `IP-CIDR,::/0,REJECT` 之后、其他规则之前。
这样已有的 YouTube/Google 代理规则不能抢先匹配 UDP/443，浏览器会回退到
TCP/443，广告拦截、局域网直连及 IPV6 路由顺序保持不变。

所有主提供者均来自
`https://github.com/MetaCubeX/meta-rules-dat/tree/meta/geo` 的固定提交
`76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08`。下载地址使用该提交的
`raw.githubusercontent.com/.../geo/...`，不是可变的 `meta` 分支地址。

## 可选 DNS 覆写实际引用的提供者

| 原规则用途 | meta/geo 路径 | 提供者 | behavior / format | 目标 |
| --- | --- | --- | --- | --- |
| Microsoft 中国域名优先直连解析 | `geo/geosite/microsoft@cn.mrs` | `sbc-dns-ms-cn` | `domain` / `mrs` | 直连 DNS |
| Bilibili 域名直连解析 | `geo/geosite/bilibili.mrs` | `sbc-dns-bilibili` | `domain` / `mrs` | 直连 DNS |
| 中国域名直连解析 | `geo/geosite/cn.mrs` | `sbc-dns-cn` | `domain` / `mrs` | 直连 DNS |
| 私有域名本地解析 | `geo/geosite/private.mrs` | `sbc-dns-private` | `domain` / `mrs` | 直连 DNS |
| 非中国域名经代理解析 | `geo/geosite/geolocation-!cn.mrs` | `sbc-dns-not-cn` | `domain` / `mrs` | 远程 DNS，`#<导入配置的首个策略组>` |
| 国内 FakeIP 过滤 | `qichiyuhub/rule/rules/fakeipfilter-cn.json`（审核后转换为 classical text） | `sbc-dns-fake-cn` | `classical` / `text` | `real-ip` |
| 国外 FakeIP 过滤 | `qichiyuhub/rule/rules/fakeipfilter-!cn.json`（审核后转换为 classical text） | `sbc-dns-fake-foreign` | `classical` / `text` | `real-ip` |

`fake-ip-filter` 中的规则为 `RULE-SET,sbc-dns-fake-cn,real-ip` 和
`RULE-SET,sbc-dns-fake-foreign,real-ip`。转换只展开原 JSON 的
`domain`、`domain_suffix`、`domain_regex` 到 mihomo 的 `DOMAIN`、
`DOMAIN-SUFFIX`、`DOMAIN-REGEX`，不读取或转换 sing-box `.srs`。

## 随包离线快照校验值

以下文件均放在 `app/src/main/assets/rules/mrs/`。
`geosite-youtube.mrs` 用于上面的内置 QUIC 阻断规则；其余 `.mrs` 供 DNS
覆写或兼容旧导入数据使用，不会自动注入外部配置的主分流规则。

| 文件 | meta/geo 路径 | SHA-256 |
| --- | --- | --- |
| `geosite-category-ads-all.mrs` | `geosite/category-ads-all.mrs` | `da6584bedc88a7bcefb6d4349cf923d94a80ff5758b847a816926f93df96d61b` |
| `geosite-cn.mrs` | `geosite/cn.mrs` | `0b8c7c4d9773471991dd65737fdb16f3bf1baf2512c8b764d4c235318f01b7c6` |
| `geoip-cn.mrs` | `geoip/cn.mrs` | `aa4ca144d92cb78fe57d5dec51a18968e09513cbd56e525cb994808ab272eab7` |
| `geosite-private.mrs` | `geosite/private.mrs` | `df452ab1bfb572f366f00001fa4525f16f137dc670aed2c60af0100dc397d3ec` |
| `geosite-microsoft@cn.mrs` | `geosite/microsoft@cn.mrs` | `ba61438136448454859e2eda5e1c0500a2415e6f794c4b0cdc35d2353b0bc009` |
| `geosite-bilibili.mrs` | `geosite/bilibili.mrs` | `5f5329b62eb0f4f27d900f15b085e1d89dd01f21c2613835fbc76fcecf86e0b8` |
| `geosite-youtube.mrs` | `geosite/youtube.mrs` | `f26438652435269e553a000aea4470288f75b2364169d652c4cdaa8019c436d` |
| `geosite-geolocation-!cn.mrs` | `geosite/geolocation-!cn.mrs` | `596975ee80fdedd9df4e38f234a4dba0ecd53822d6e0d3f9d230af2fe45266ab` |
| `geosite-category-ai-!cn.mrs` | `geosite/category-ai-!cn.mrs` | `48b7d01a047f07fd7db20007d8044a0dd7280e9ce915d9bebfafd7d3d1bcfc12` |
| `geosite-google.mrs` | `geosite/google.mrs` | `9ce4574d0e1077a565feef3c3f33de5ab50ac686c62738b039f5849c8db8a3e3` |
| `geosite-github.mrs` | `geosite/github.mrs` | `a15bd2cdd84db2ebcdca1ae3041265f90172445ebd6c07a6eb3118e5929e5fac` |
| `geosite-onedrive.mrs` | `geosite/onedrive.mrs` | `0ecdba8f4bfa5161df4d0923ddba160ce6e85fc0c8cfa0ac5b9bac27384ac8bc` |
| `geosite-microsoft.mrs` | `geosite/microsoft.mrs` | `06cff380c68739a6702a2e8f63cc97821291a3817fc8a1f580dedd7dbd884ab5` |
| `geosite-telegram.mrs` | `geosite/telegram.mrs` | `ffa4d1d3e8649965e529c1c570d8add75a0d6f70aa8503ece8add841ce48c0e7` |
| `geoip-telegram.mrs` | `geoip/telegram.mrs` | `d121af95b9aeca3d8c29b2112d5e6685b2a6716383df8ae31b5fbb3408c527b3` |

`fakeipfilter-cn.list` 与 `fakeipfilter-!cn.list` 不冒充 `.mrs`，其文件
SHA-256 可用 `sha256sum app/src/main/assets/rules/*.list` 重算。运行
`scripts/update-rule-sets.sh` 可以重下上述固定提交并核对摘要；升级提交必须
经过规则差异审核，不能用定时任务自动追随上游分支。
