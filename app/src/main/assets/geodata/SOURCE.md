# GeoSite.dat 离线快照

`GeoSite.dat` 来自
`https://github.com/MetaCubeX/meta-rules-dat/releases/latest` 的
`geosite.dat` 资产，SHA-256 固定为：

`efc67820c087c8ab64add55bb659ae8dc539692f799304d817d5a2fc3298937b`

应用将它复制到独立的 mihomo home 中，用于 `GEOSITE` 规则和 DNS 策略的离线
校验与运行，避免首次导入配置时依赖 GitHub 下载速率。更新脚本
`scripts/update-geodata.sh` 只有在摘要匹配当前审核版本时才会替换文件；
上游资产变化时脚本会失败并要求重新审核。

`country.mmdb` 同样来自 `meta-rules-dat` 的 `latest` Release，SHA-256 为
`5f1f154a7e42033876932006ecec6439569d021de000c7e00a6d32a7b7514cd9`，
供 DNS `fallback-filter.geoip` 在 Android 上离线使用。
