# MHX-BOX

MHX-BOX（仓库名仍为 `mh-box`）是使用 Jetpack Compose、Material 3、Android
`VpnService` 和 mihomo 的独立 Android VPN 客户端。应用不生成节点或代理组；
运行时执行用户导入的完整 mihomo YAML 配置；内置改动仅包括一条 YouTube QUIC
阻断规则，以及用户在配置页手动设置的 `proxy-providers` 同名覆写。

## 外部配置

- 在首页右上角点击导入配置文件图标，输入完整 Clash/mihomo YAML 的 HTTPS 链接。
- 下载后先由锁定版本的 mihomo 解析器严格校验，再原子保存原始配置。
- 可保存多个完整配置并按 Clash Verge 的方式启用、更新或删除。
- 配置列表可直接打开内置 YAML 编辑器；保存前由锁定版本 mihomo 严格校验，再按
  版本文件原子写入。编辑保留原远端链接，后续点击“更新”会再次使用远端内容。
- 配置页的“订阅覆写”按钮允许手动输入 `proxy-providers` 名称与 HTTPS 链接，
  以固定 HTTP 间隔、健康检查和 `DIRECT` 拉取配置覆盖同名提供者，其他提供者
  保持不变；保存后自动持久化并重启当前连接。
- 每个配置的策略组节点选择单独持久化，并在内核重新启动后、界面显示连接成功前
  自动恢复。
- 代理、策略组、规则、规则提供者、嗅探和 DNS 均由导入配置决定。
- 内置 `mhbox-youtube` 使用随包 `geosite-youtube.mrs`，拒绝 YouTube 的
  UDP/443 QUIC，并始终排在配置中的 YouTube 规则之前，使流量回退到 TCP。
- 旧版单节点订阅、收藏和规则数据仍保留且可读取，但不会覆盖或注入完整配置。
- 配置中仅允许受管 home 目录内的相对本地资源路径；缺少本地规则文件会在导入
  时直接报错，不会跳过。

Android 适配层只接管运行环境所必需的内容：Mixed 端口、仅回环且随机的控制器
端口/密钥、TUN 文件描述符、应用白名单/黑名单、IPv6 防旁路、前台服务、通知、
磁贴、Wi-Fi 自动断开与状态展示。远程规则/代理提供者的启动等待上限为 20 秒，
超时会取消下载、清理内核并给出错误，避免一直停在“正在连接”。导入配置中的其他
监听器或 `tunnels` 若无法在 Android 生命周期内安全运行，会明确拒绝，而不是
悄悄删除。

TUN 栈默认使用 `mips`；旧版本默认的 `gvisor` 会执行一次兼容迁移，迁移后用户
仍可在设置中手动改回其他栈。首页 Clash 信息的规则数量可进入规则页，按实际匹配
顺序查看控制器 `/rules` 返回的规则、类型、策略、规则数量和命中次数，并支持搜索
与刷新。代理菜单先列手动选择组，再按实际规则首次引用顺序列出 AI、苹果、YouTube
等功能策略组，随后是香港、美国等地区策略组和其他辅助组，`MATCH` 对应的漏网之鱼
等兜底策略组固定排在最后；同层内保持配置顺序。

应用内更新采用完整 Release 流程：检查最新 GitHub Release、探测和切换加速线路、
下载 APK、校验包名/版本/签名后通过 Android `PackageInstaller` 会话安装；安装前会
停止正在运行的 VPN，覆盖失败时展示系统返回的具体原因。更新源只指向
`bydeng/mh-box`。
项目独立使用 `MHBOX_SIGNING_KEYSTORE_BASE64` 和 `MHBOX_SIGNING_PASSWORD`；
没有这两项密钥时，工作流只上传带调试签名的 Debug APK，不发布正式 Release。

## DNS

内置 DNS 覆写默认关闭。关闭时完整保留外部配置的 `dns`（包括
`nameserver-policy` 的顺序）。开启时由内核适配层替换为智能 DNS：

- 国内域名默认通过 `geosite:cn` 策略使用 `doh.pub`、阿里 DoH 直连解析，私有域名
  不进入 FakeIP；
- 国外域名、主 `nameserver` 和 `fallback` 强制附加到导入配置的首个代理/策略组，
  默认使用加密的 Google/Cloudflare DoH，避免解析请求从本地网络泄露；
- bootstrap 与代理节点域名解析只使用直连 IP，不再使用可能与 Android 虚拟 DNS
  形成回环的 `system`；
- DNS 对话框提供“恢复默认”，恢复防泄露默认值且保留外部配置的原始 DNS；
- DNS 配置保存后，如果连接正在运行会自动重建代理使新配置立即生效；
- VPN 启用 FakeIP；关闭 IPv6 时同时设置 `ipv6: false`、移除 IPv6 FakeIP 范围，
  并在主规则最前加入 `IP-CIDR,::/0,REJECT`。Android 仍捕获 IPv6 路由，避免绕过 VPN。

可选 DNS 的 `.mrs` 来源、用途和校验值见
[`docs/MIHOMO_RULE_MAPPING.md`](docs/MIHOMO_RULE_MAPPING.md)。

## 数据与恢复

应用继续使用 `SharedPreferences + JSON 索引 + 独立 YAML 正文`，不引入 Room：

- 每个配置正文按 `ID + SHA-256` 写入独立版本文件并 `fsync`，配套 sidecar 保存
  可恢复元数据；索引提交成功后才清理旧版本。
- 删除配置先移除 sidecar，再提交索引，最后删除正文。启动时只读核对有限目录，
  可区分正文缺失、索引损坏、正文已写但索引未写等情况，并保留无法识别的文件。
- JSON 集合逐条解析；单条损坏只隔离该记录并产生恢复提示，不会把整个集合当作
  空数据后覆盖原值。
- 配置选择、删除、活动服务记录等关键写入使用同步落盘并经过单一持久化队列，
  选择/删除与 VPN 重启之间会等待队列排空。
- 云备份和设备迁移继续排除全部偏好、文件与数据库；完整订阅地址在界面中只显示
  脱敏主机，应用窗口启用最近任务预览保护。

应用同时随包提供经 SHA-256 锁定的 `GeoSite.dat`。包含 `GEOSITE` 规则的外部
配置会直接使用离线数据库完成导入校验和启动，不会在内核中等待默认 90 秒的
地理数据库下载。更新快照使用 `scripts/update-geodata.sh`，摘要变化时必须先
重新审核。

## 内核与桥接

- 每次 GitHub Actions 构建都查询 `MetaCubeX/mihomo` 官方最新稳定
  Release，使用其标签和提交更新 Go 模块并重新构建桥接库；解析、版本校验或
  编译失败时构建直接失败，不会回退到旧内核
- 仓库内当前 AAR 快照为 mihomo `v1.19.35`，提交
  `af0c8cd6fe314e01cad8bb6bfbe3df717262a1a0`；实际 APK 的版本、提交和
  SHA-256 会在每次构建时写入应用构建信息和 GitHub Release 说明
- 构建标签 `with_gvisor,cmfa`；`cmfa` 使用 Android 外部 TUN 文件描述符路径
- 桥接方式：`gomobile bind` 生成 JNI/Java AAR，Go 侧调用官方
  `executor.ParseWithBytes` / `hub.ApplyConfig`，不维护第二套代理实现
- ABI：`arm64-v8a`
- `gomobile`：Sagernet `v0.2.0-beta.2`（Go 1.27 构建所需）
- NDK：`27.2.12479018`
- `app/libs/mihomo-mobile.aar` SHA-256：
  `71d533a4627a560481c3732608c9d378452847b1de2dd804dff037ce3a576088`
- 许可证：GPLv3，完整文本见 `THIRD_PARTY_NOTICES/mihomo-LICENSE.txt`

## 图标与许可

应用图标、通知、快捷磁贴和设置页品牌图标使用 Lucide 的
[`shield-check`](https://github.com/lucide-icons/lucide/blob/main/icons/shield-check.svg)。
原图标为 ISC 许可，完整文本见 `THIRD_PARTY_NOTICES/lucide-LICENSE.txt`，并随
APK 打包到 `assets/licenses/lucide-LICENSE.txt`。

解析官方最新稳定版并从源码重新生成 AAR：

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
解析官方最新稳定 Release，从对应源码重建 `mihomo-mobile.aar`，不下载第三方
预编译内核。
