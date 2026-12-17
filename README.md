# SBC-BOX

SBC-BOX 是使用 Jetpack Compose、Material 3、Android `VpnService` 和 mihomo
的独立 Android VPN 客户端。应用不生成节点、代理组或主分流规则；运行时只执行
用户导入的完整 mihomo YAML 配置。

## 外部配置

- 在“节点”或 FlClash 风格的“配置”页输入完整 Clash/mihomo YAML 的 HTTPS 链接。
- 下载后先由锁定版本的 mihomo 解析器严格校验，再原子保存原始配置。
- 可保存多个完整配置并按 Clash Verge 的方式启用、更新或删除。
- 代理、策略组、规则、规则提供者、嗅探和 DNS 均由导入配置决定。
- 旧版单节点订阅、收藏和规则数据仍保留且可读取，但不会覆盖或注入完整配置。
- 配置中仅允许受管 home 目录内的相对本地资源路径；缺少本地规则文件会在导入
  时直接报错，不会跳过。

Android 适配层只接管运行环境所必需的内容：Mixed 端口、仅回环且随机的控制器
端口/密钥、TUN 文件描述符、应用白名单/黑名单、IPv6 防旁路、前台服务、通知、
磁贴、Wi-Fi 自动断开与状态展示。导入配置中的其他监听器或 `tunnels` 若无法在
Android 生命周期内安全运行，会明确拒绝，而不是悄悄删除。

应用内更新继续沿用原 SBC-BOX 的完整流程：检查最新 GitHub Release、探测和切换
加速线路、下载 APK、校验包名/版本/签名后调起系统安装。更新源为新仓库
`bydeng/mh-box`。为支持从旧版连续覆盖升级，新仓库必须配置与原仓库相同的
`SBC_SIGNING_KEYSTORE_BASE64` 和 `SBC_SIGNING_PASSWORD`；没有这两项密钥时，
工作流只上传带调试签名的 Debug APK，不发布可供应用内更新的正式 Release。

## DNS

内置 DNS 覆写默认关闭。关闭时完整保留外部配置的 `dns`（包括
`nameserver-policy` 的顺序）。开启时由内核适配层替换为智能 DNS：

- 国内、私有及 Microsoft 中国例外走直连 DNS；
- 国外域名和 FakeIP 过滤清单中的例外走远程 DNS；
- 远程 DNS 附加到导入配置的首个代理/策略组，代理节点域名使用固定直连引导 DNS；
- VPN 启用 FakeIP；关闭 IPv6 时同时设置 `ipv6: false`、移除 IPv6 FakeIP 范围，
  并在主规则最前加入 `IP-CIDR,::/0,REJECT`。Android 仍捕获 IPv6 路由，避免绕过 VPN。

可选 DNS 的 `.mrs` 来源、用途和校验值见
[`docs/MIHOMO_RULE_MAPPING.md`](docs/MIHOMO_RULE_MAPPING.md)。

## 内核与桥接

- mihomo `v1.19.35`
- 提交 `af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0`
- 构建标签 `with_gvisor,cmfa`；`cmfa` 使用 Android 外部 TUN 文件描述符路径
- 桥接方式：`gomobile bind` 生成 JNI/Java AAR，Go 侧调用官方
  `executor.ParseWithBytes` / `hub.ApplyConfig`，不维护第二套代理实现
- ABI：`arm64-v8a`
- `gomobile`：Sagernet `v0.2.0-beta.2`（Go 1.27 构建所需）
- NDK：`27.2.12479018`
- `app/libs/mihomo-mobile.aar` SHA-256：
  `402762659f8ea1ba0751de2badd3c13351c56b63a63166fb172f8028bfdea858`
- 许可证：GPLv3，完整文本见 `THIRD_PARTY_NOTICES/mihomo-LICENSE.txt`

从固定 Go 模块校验和重新生成 AAR：

```bash
ANDROID_NDK_HOME=/path/to/ndk/27.2.12479018 scripts/build-mihomo-bridge.sh
```

校验一份原生配置：

```bash
scripts/validate-native-config.sh config.yaml /path/to/managed-home
```

规则下载脚本只使用已审核的固定提交：

```bash
scripts/update-rule-sets.sh
```

## 构建与测试

环境要求：JDK 17、Android SDK 35、Go 1.27.5、Android NDK 27.2。

```bash
./gradlew testDebugUnitTest
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease
```

桥接层使用与 APK 相同的 mihomo 模块版本执行真实解析测试：

```bash
cd kernel/mihomo-bridge
go test -tags 'with_gvisor,cmfa' ./mobile
```

测试覆盖原生代理字段、配置引用、离线 `.mrs` 加载、缺失策略拒绝、受管路径、
Android 接管字段、DNS 覆写开关及 IPv6 防旁路。GitHub Actions 在组装 APK 前
从固定源码重建 `mihomo-mobile.aar`，不下载第三方预编译内核，也不自动追随
mihomo 上游分支。
