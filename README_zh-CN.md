<p align="center">
  <img src="assets/serein-play-icon-512.png" width="112" height="112" alt="Serein App Icon" />
</p>

<h1 align="center">Serein</h1>

<p align="center">
  <strong>静谧如暮雨，开放予万般协议。</strong><br/>
  极简高质开源 Android 加密隧道客户端 · 五层解耦架构 · 多独立 YAML Overlay · 注册式国际化 i18n · 可插拔任意新协议引擎
</p>

<p align="center">
  <a href="README.md">English</a> | <strong>简体中文</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="GPL-3.0" />
  <img src="https://img.shields.io/badge/Android-Kotlin%202.1%20%2B%20Compose-3DDC84.svg" alt="Android Compose" />
  <img src="https://img.shields.io/badge/Core-Go%201.26%20Decoupled-00ADD8.svg" alt="Go Core" />
  <img src="https://img.shields.io/badge/i18n%20Registry-en%20%C2%B7%20zh--CN%20%C2%B7%20Extensible-5E5CE6.svg" alt="i18n Registry" />
  <img src="https://img.shields.io/badge/Google%20Play-16%20KB%20%2F%2064%20KB%20Aligned-34A853.svg" alt="16KB Ready" />
  <img src="https://img.shields.io/badge/Application%20ID-eu.w0x7ce.serein-1D1D1F.svg" alt="eu.w0x7ce.serein" />
</p>

---

## 界面预览

<p align="center">
  <img src="assets/screenshots/home-daylight.png" width="280" alt="Serein 主界面 — 晨白主题" />
</p>

遵循克制的 Apple 级极简视觉语言：内嵌分组瓷白卡片、`0.5 dp` 发丝级分割线、Compose Canvas 圆形矢量国旗、零 Emoji 杂讯与全屏 Push 编辑器。内置 **6 套精选主题**：**晨白**、**午夜**、**玫瑰云霞**、**蔚蓝海风**、**暮色薰衣草**、**青玉森雾**。

---

## 为什么选择 Serein？

绝大多数移动端代理客户端都深度绑定单一上游核心。每当出现新的抗审查协议（**AnyTLS**、**Mieru**、**XHTTP**、自定义混淆）时，用户往往需要等待数月才能合并。

**Serein** 将稳定的 **L4 路由底座** 与可插拔的 **L5 协议引擎池** 彻底解耦：

- **发挥 `sing-box` 的强项**：TUN、FakeIP、DNS、主流协议与极低内存占用。
- **零 Fork 快速接入新协议**：通过 Track B 独立按需子进程（`libengine_*.so`）或外部 Go `OutboundRegistry` 插件即时扩展，无需改动上游核心源码。
- **真正的多独立 YAML 隔离 + Overlay**：同时管理多份独立 Clash YAML 订阅与全局「纯自建协议节点库」。自定义规则（`DOMAIN-REGEX`、`IP-CIDR`、`PROCESS-NAME` 等）与自建挂载节点独立存放于 **Overlay**，订阅刷新永不覆盖。
- **注册式国际化（i18n）架构**：基于 `SereinStringPackRegistry` 实现类型安全、零耦合的语言包注册机制。首期内置 **English** 与 **简体中文**，支持即时热切换、BCP-47 智能回退与 RTL 布局就绪，后续扩展新语言无需修改任何界面代码。
- **离线扫码与真实订阅拉取**：集成纯开源 **CameraX + ZXing** 扫码（相机 + 相册识别）与节点二维码生成；支持 HTTP/HTTPS 订阅拉取与 `subscription-userinfo` 流量/到期解析。
- **Google Play 合规就绪**：零动态代码下载（DCL），最小权限（无 `QUERY_ALL_PACKAGES` / `REQUEST_INSTALL_PACKAGES`），调用 `VpnService.prepare()` 前弹出醒目披露说明，零日志，并通过自动化 **16 KB ELF 页对齐校验**。

---

## 五层解耦架构

```mermaid
flowchart TB
    L1["L1 · 原生 Android UI (Kotlin 2.1 + Jetpack Compose + M3)\n三栏极简壳 · 6 套主题 · 圆形矢量国旗 · 注册式 i18n (en / zh-CN / RTL)"]
    L2["L2 · Canonical IR 与多独立 YAML Overlay\ncore/ir/ (Go) + android/.../data/ (Kotlin + DataStore JSON)\nClash YAML · 8 协议 URI 导入 · 10 类原生规则匹配"]
    L3["L3 · 控制面编排器\n按需拉起 (待机 0 MB) · 200 ms Watchdog · 并发 TCP 测速\nUDP 自动降级 · Clash API 实时遥测轮询"]
    L4["L4 · 数据面 / 路由底座 (sing-box v1.14.x + sing-tun gVisor)\n实测验证的 sing-box v1.14.13 配置编译器 · FakeIP/DoH DNS\n全设备透明 TUN (libengine_tun2socks.so SCM_RIGHTS) + 混合代理回退"]
    L5["L5 · 可插拔协议引擎池 (零 Fork · 按需启动)\nTrack A: Go OutboundRegistry (进程内 / 预留 iOS)\nTrack B: libengine_anytls.so · libengine_mieru.so · libengine_singbox.so · NaiveProxy"]

    L1 -->|"不可变 StateFlow API"| L2
    L2 -->|"生命周期与编排"| L3
    L3 -->|"回环端口 / TUN 描述符"| L4
    L4 -->|"可插拔引擎契约"| L5
```

---

## 注册式国际化（i18n）设计

Serein 的全部界面、快捷开关磁贴、前台 VPN 通知、Toast 与示例数据均由 **`SereinStringPackRegistry`**（`android/app/src/main/java/eu/w0x7ce/serein/i18n/`）统一驱动：

- **内置语言包**：`en`（**English**，默认兜底）与 `zh-CN`（**简体中文**）。
- **响应式热切换**：通过 `SereinStringPackRegistry.registryVersion`（`StateFlow<Int>`）即时驱动 Compose 界面、设置页语言列表、快捷开关磁贴及活跃 VPN 通知栏刷新，无需重建 Activity。
- **BCP-47 智能回退**：自动将 `zh_cn`、`zh-Hans-CN`、`zh-SG`、`zh-TW`、`zh` 匹配到已注册的中文语言包，未知语种安全回退至 `en`。
- **原生 RTL 就绪**：`LanguageSpec.isRtl` 自动切换 Compose `LocalLayoutDirection`，为后续阿拉伯语、波斯语等语言做好准备。
- **单测严格护航**：`SereinI18nTest` 自动校验零空白词条、`EnStrings` 零中文残留、`{0}`/`{1}` 占位符完全一致以及动态注册第三语言能力。

未来新增任意语言（如日语 `ja`）无需修改任何 UI 页面，只需注册语言包：

```kotlin
val JaStrings = EnStrings.copy(
    languageSpec = LanguageSpec(tag = "ja", nativeName = "日本語", englishName = "Japanese"),
    tabs = EnStrings.tabs.copy(home = "接続", profiles = "プロファイル", engine = "エンジン")
)
SereinStringPackRegistry.register(JaStrings.languageSpec) { JaStrings }
```

---

## 实现进度（诚实核对矩阵）

| 模块 | 状态 | 说明 |
| :--- | :--- | :--- |
| 品牌标识与图标 (`Serein`) | 已完成 | `assets/serein-logo.svg`、`serein-logo-mono.svg`、`serein-play-icon-512.png`、`serein-icon-1024.png`、Android 自适应与单色图标 |
| Android 界面（6 主题、3 标签页、编辑器） | 已完成 | 已在 `NX721J` 真机验证，零崩溃、零编译警告 |
| 注册式 i18n（`en` + `zh-CN`） | 已完成 | 响应式 `SereinStringPackRegistry`、BCP-47 回退、RTL 就绪、通知栏与磁贴联动刷新、单测覆盖 |
| 多 YAML 隔离、Overlay 与备份 | 已完成 | 独立配置、订阅刷新保留 Overlay、`.serein` 备份导出/导入 |
| 8 大协议 URI / Schema / YAML 测试 | 已完成 | `AnyTLS`、`Mieru`、`VLESS-REALITY`、`Hysteria2`、`NaiveProxy`、`Shadowsocks`、`WireGuard`、`Trojan` |
| 离线扫码（相机 + 相册）与二维码分享 | 已完成 | 纯开源 CameraX + Apache-2.0 ZXing（零 Play Services 遥测） |
| HTTP/HTTPS 订阅拉取 | 已完成 | 解析 `subscription-userinfo`、`profile-title`、`content-disposition` 与 Base64 |
| `sing-box v1.14.13` & `Mieru v3.41.0` 编译器 | 已完成 | 已在 `NX721J` 真机实测 `sing-box check -c` 返回 `EXIT=0` |
| 纯 Go 16 KB / 64 KB 对齐 L5 引擎 | 已完成 | `libengine_anytls.so` (5.8 MB)、`libengine_mieru.so` (13 MB)、`libengine_singbox.so` (41 MB)、`libengine_tun2socks.so` (7.7 MB) 均通过 `align 2**16` |
| Go 解耦核心（`core/`） | 已完成 | 5/5 包通过 `go test -race ./...` 与 `-tags with_singbox`，内置 `SupportsTUN()` 防断网门控 |
| `Clash API` 实时遥测 | 已完成 | 轮询 `127.0.0.1:9099/connections` 同步真实速率与活跃连接列表 |
| 全设备透明 `TUN` 接管 | 已完成（零 NDK） | 纯 Go `libengine_tun2socks.so`（`sing-tun` + `gVisor` + `SCM_RIGHTS` FD 移交）将全系统 TCP/UDP/DNS 流量接入 `libengine_singbox.so`；启动失败自动安全回退到本地混合代理 |

> 当 `libengine_tun2socks.so` 返回 `'K'` 就绪确认后，Serein 即以真实全设备透明 VPN 模式运行（`VpnService.establish()` → `SCM_RIGHTS` → `sing-tun gVisor` → `libengine_singbox.so`）；若桥接未就绪或失败，会立即关闭 TUN 并安全回退至 `127.0.0.1:10808` 混合代理，保证手机绝不断网。

---

## 仓库目录结构

```text
Serein/
├── core/        # 跨平台 Go 1.26 核心（IR、YAML/URI 导入、正则规则、编排器、路由、gomobile 桥接）
├── engines/     # L5 引擎 JSON Schema、零 NDK 纯 Go 构建脚本与 NDK 构建脚本
├── android/     # 原生 Android 客户端（eu.w0x7ce.serein）：Kotlin、Compose、i18n 注册表、DataStore JSON、CameraX+ZXing、VpnService
├── assets/      # 矢量 Logo（彩色 + 单色）、512px/1024px Play 商店 PNG 图标与真机截图
└── .github/     # GitHub Actions CI（Go 竞态测试、NDK r28 libcore.aar 构建、16 KB 对齐门禁、APK 与 AAB 产物）
```

---

## 快速开始（任意 macOS / Linux）

```bash
# 1. 运行 Go 核心测试（无需 NDK，极速执行）
make test-core

# 2. 构建真实 arm64 L5 引擎（零 NDK 依赖，64 KB 页对齐！）
bash engines/build-purego-engine.sh all
# 如访问 proxy.golang.org 较慢可指定镜像：
GOPROXY="https://goproxy.cn,direct" bash engines/build-purego-engine.sh all

# 3. 校验全部 .so 的 16 KB ELF LOAD 页对齐
make verify-16kb

# 4. 运行 Android 单元测试并构建 Debug APK
make test-android
make android-debug

# 5. 可选：构建全设备 TUN 所需的 libcore.aar（需 NDK r28+ 与 gomobile）
make bootstrap
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/28.2.13676358"
make build-core-aar
```

---

## 文档索引

- [ARCHITECTURE.md](ARCHITECTURE.md) — 五层解耦架构、注册式 i18n、防断网双模式与 Google Play 合规保证
- [CONTRIBUTING.md](CONTRIBUTING.md) — 开发环境、常用命令、新增 L5 协议引擎与 PR 检查清单
- [PRIVACY.md](PRIVACY.md) — 零日志隐私政策与 `VpnService` 披露声明
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — 开源依赖与引擎许可证说明
- [engines/README.md](engines/README.md) — 添加或构建 Go / Rust / C++ L5 协议引擎指南

---

## 开源许可

基于 **GNU General Public License v3.0** 开源 — 详见 [LICENSE](LICENSE)。
