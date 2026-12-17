# 随包 mihomo 规则快照

`mrs/` 中的文件是 mihomo 原生 `.mrs`，来自
`MetaCubeX/meta-rules-dat` 的 `meta` 分支固定提交
`76807ccacb0c5fa7fbaabd3653bd1b1071c7dc08`。

`fakeipfilter-*.list` 是将 `qichiyuhub/rule` 固定提交中的 FakeIP 域名 JSON
清单展开为 mihomo classical text 规则后的离线快照。完整来源、路径、用途和
SHA-256 见仓库的 `docs/MIHOMO_RULE_MAPPING.md`。

这些文件供可选的智能 DNS 覆写和离线校验使用；普通连接只运行用户导入的
完整 mihomo 配置。更新脚本为 `scripts/update-rule-sets.sh`。
