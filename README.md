<p align="center">
  <img src="assets/serein-play-icon-512.png" width="112" height="112" alt="Serein App Icon" />
</p>

<h1 align="center">Serein</h1>

<p align="center">
  <strong>Quiet as evening rain. Open to every protocol.</strong><br/>
  Minimalist open-source Android encrypted tunnel client · 5-layer decoupled architecture · Multi-YAML Overlays · Registry-based i18n · Pluggable protocol engines
</p>

<p align="center">
  <strong>English</strong> | <a href="README_zh-CN.md">简体中文</a>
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

## Visual Preview

<p align="center">
  <img src="assets/screenshots/home-daylight.png" width="280" alt="Serein Home Screen — Daylight Theme" />
</p>

Designed around restrained Apple-inspired clarity: inset grouped porcelain cards, `0.5 dp` hairline dividers, crisp Compose Canvas circular vector flags, zero emoji clutter, and full-screen push editors. Ships with **6 curated themes**: **Daylight**, **Midnight**, **Rose**, **Azure**, **Lavender**, and **Sage**.

---

## Why Serein?

Most mobile proxy clients are locked to a single upstream core. When a new anti-censorship protocol emerges (**AnyTLS**, **Mieru**, **XHTTP**, custom obfuscation), users wait months for upstream merges.

**Serein** separates the stable **L4 Data Plane / Router** from pluggable **L5 Protocol Engines**:

- **Use `sing-box` where it excels** (TUN, FakeIP, DNS, mainstream protocols, low memory).
- **Ship new protocols immediately** via out-of-process Track B engines (`libengine_*.so`) or external Go `OutboundRegistry` plugins — **zero forks of upstream cores**.
- **True Multi-YAML Isolation + Overlay**: Maintain multiple independent Clash YAML profiles alongside a global Self-Hosted Protocol Vault. Custom rules (`DOMAIN-REGEX`, `IP-CIDR`, `PROCESS-NAME`, etc.) and injected nodes live in isolated **Overlays** and survive every subscription refresh.
- **Registry-Based Internationalization (i18n)**: Clean, type-safe, zero-coupling language packs via `SereinStringPackRegistry` — ships with **English** and **Simplified Chinese**, with instant hot-switching, BCP-47 fallback, RTL layout readiness, and zero UI edits required to add new languages.
- **Offline QR & Real Subscriptions**: Open-source **CameraX + ZXing** QR scanner (camera + gallery) & QR share generator, plus real HTTP/HTTPS Clash YAML subscription fetching with `subscription-userinfo` usage/expiry parsing.
- **Google Play Ready**: Zero Dynamic Code Loading (DCL), minimal permissions (no `QUERY_ALL_PACKAGES` / `REQUEST_INSTALL_PACKAGES`), prominent `VpnService` disclosure dialog before `VpnService.prepare()`, zero logs, and automated **16 KB ELF page-alignment verification**.

---

## 5-Layer Decoupled Architecture

```mermaid
flowchart TB
    L1["L1 · Native Android UI (Kotlin 2.1 + Jetpack Compose + M3)\n3-Tab Shell · 6 Themes · Circular Vector Flags · Registry i18n (en / zh-CN / RTL)"]
    L2["L2 · Canonical IR & Isolated Multi-YAML Overlay\ncore/ir/ (Go) + android/.../data/ (Kotlin + DataStore JSON)\nClash YAML · 8-Protocol URI Importers · 10 Rule Match Types"]
    L3["L3 · Control Plane Orchestrator\nLazy Spawn (0 MB Idle) · 200 ms Watchdog · TCP Probing\nUDP Auto-Fallback · Clash API Live Telemetry Poller"]
    L4["L4 · Data Plane / Router (sing-box v1.14.x + sing-tun gVisor)\nVerified sing-box v1.14.13 Config Compiler · FakeIP/DoH DNS\nFull-Device Transparent TUN (libengine_tun2socks.so SCM_RIGHTS) + Mixed Proxy"]
    L5["L5 · Pluggable Protocol Engine Pool (Zero-Fork, On-Demand)\nTrack A: Go OutboundRegistry (in-process / future iOS ready)\nTrack B: libengine_anytls.so · libengine_mieru.so · libengine_singbox.so · NaiveProxy"]

    L1 -->|"Immutable StateFlow API"| L2
    L2 -->|"Lifecycle & Orchestration"| L3
    L3 -->|"Loopback / TUN Descriptor"| L4
    L4 -->|"Pluggable Engine Contract"| L5
```

---

## Registry-Based Internationalization (i18n)

Serein's UI, Quick Settings Tile, foreground VPN notification, toasts, and starter data are fully driven by **`SereinStringPackRegistry`** (`android/app/src/main/java/eu/w0x7ce/serein/i18n/`):

- **Built-in packs**: `en` (**English**, default fallback) and `zh-CN` (**简体中文**).
- **Reactive hot-switching**: `SereinStringPackRegistry.registryVersion` (`StateFlow<Int>`) updates Compose UI, the language picker, the Quick Settings Tile, and the active VPN foreground notification immediately — no Activity recreation required.
- **Smart BCP-47 resolution**: Maps `zh_cn`, `zh-Hans-CN`, `zh-SG`, `zh-TW`, and `zh` cleanly to registered Chinese packs, and falls back to `en` for unknown locales.
- **RTL-ready**: `LanguageSpec.isRtl` drives Compose `LocalLayoutDirection` automatically for future Arabic / Persian / Hebrew packs.
- **Compile-time & test safety**: `SereinI18nTest` enforces zero blank values, zero CJK leakage in `EnStrings`, matching `{0}`/`{1}` template placeholders across packs, and dynamic 3rd-language registration.

Adding a new language (e.g., Japanese `ja`) requires **zero changes to any UI screen**:

```kotlin
val JaStrings = EnStrings.copy(
    languageSpec = LanguageSpec(tag = "ja", nativeName = "日本語", englishName = "Japanese"),
    tabs = EnStrings.tabs.copy(home = "接続", profiles = "プロファイル", engine = "エンジン")
)
SereinStringPackRegistry.register(JaStrings.languageSpec) { JaStrings }
```

---

## Implementation Status (Honest Matrix)

| Module | Status | Notes |
| :--- | :--- | :--- |
| Brand Identity & Icons (`Serein`) | Done | `assets/serein-logo.svg`, `serein-logo-mono.svg`, `serein-play-icon-512.png`, `serein-icon-1024.png`, Android Adaptive + Monochrome Icon |
| Android UI (6 Themes, 3 Tabs, Editors) | Done | Verified on real `NX721J` hardware, 0 crashes, 0 compiler warnings |
| Registry-Based i18n (`en` + `zh-CN`) | Done | Reactive `SereinStringPackRegistry`, BCP-47 fallback, RTL-ready, notification & tile sync, unit-tested |
| Multi-YAML Isolation, Overlay & Backup | Done | Independent profiles, subscription refresh preserving Overlays, `.serein` export/import |
| 8-Protocol URI / Schema / YAML Tests | Done | `AnyTLS`, `Mieru`, `VLESS-REALITY`, `Hysteria2`, `NaiveProxy`, `Shadowsocks`, `WireGuard`, `Trojan` |
| QR Scanner (Camera + Gallery) & Share | Done | Pure open-source CameraX + Apache-2.0 ZXing (zero Play Services telemetry) |
| HTTP/HTTPS Subscription Fetcher | Done | Parses `subscription-userinfo`, `profile-title`, `content-disposition`, Base64 |
| `sing-box v1.14.13` & `Mieru v3.41.0` Compilers | Done | `sing-box check -c` verified `EXIT=0` on real `NX721J` hardware |
| Pure-Go 16 KB / 64 KB Aligned L5 Engines | Done | `libengine_anytls.so` (5.8 MB), `libengine_mieru.so` (13 MB), `libengine_singbox.so` (41 MB), `libengine_tun2socks.so` (7.7 MB) all verified `align 2**16` |
| Go Decoupled Core (`core/`) | Done | 5/5 packages pass `go test -race ./...` + `-tags with_singbox`; `SupportsTUN()` safety gate included |
| `Clash API` Live Telemetry | Done | Polls `127.0.0.1:9099/connections` for real rates & active connection list |
| Full-Device Transparent `TUN` | Done (Zero NDK) | Pure-Go `libengine_tun2socks.so` (`sing-tun` + `gVisor` + `SCM_RIGHTS` FD handoff via `LocalSocket`) routes all device TCP/UDP/DNS through `libengine_singbox.so`; falls back safely to local mixed proxy if unavailable |

> When `libengine_tun2socks.so` acknowledges startup (`'K'`), Serein runs full-device transparent VPN via `VpnService.establish()` → `SCM_RIGHTS` → `sing-tun` (`gVisor`) → `libengine_singbox.so`. If the bridge is absent or fails to start, Serein closes the TUN descriptor immediately and falls back safely to mixed SOCKS5/HTTP proxy on `127.0.0.1:10808`.

---

## Repository Layout

```text
Serein/
├── core/        # Cross-platform Go 1.26 core (IR, YAML/URI importers, regex rules, orchestrator, router, gomobile bridge)
├── engines/     # L5 engine JSON schemas, zero-NDK pure-Go builder (build-purego-engine.sh), & NDK builder (build-engine.sh)
├── android/     # Native Android client (eu.w0x7ce.serein): Kotlin, Compose, i18n Registry, DataStore JSON, CameraX+ZXing, VpnService
├── assets/      # Vector logos (color + mono), 512px/1024px Play Store PNG icons, and device screenshots
└── .github/     # GitHub Actions CI (Go race tests, NDK r28 libcore.aar build, 16 KB ELF gate, APK & AAB artifacts)
```

---

## Quick Start (Any macOS / Linux Machine)

```bash
# 1. Run Go core tests (fast, zero NDK required)
make test-core

# 2. Build real arm64 L5 engines (zero NDK required, 64 KB aligned!)
bash engines/build-purego-engine.sh all
# Or if proxy.golang.org is slow in your network:
GOPROXY="https://goproxy.cn,direct" bash engines/build-purego-engine.sh all

# 3. Verify 16 KB ELF LOAD alignment on every .so binary
make verify-16kb

# 4. Run Android unit tests & build Debug APK
make test-android
make android-debug

# 5. Optional: Build full-device TUN libcore.aar (requires NDK r28+ & gomobile)
make bootstrap
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/28.2.13676358"
make build-core-aar
```

---

## Documentation

- [ARCHITECTURE.md](ARCHITECTURE.md) — 5-layer decoupled architecture, i18n registry, dual-mode safe tunneling & Play compliance
- [CONTRIBUTING.md](CONTRIBUTING.md) — Prerequisites, commands, adding new L5 protocol engines, PR checklist
- [PRIVACY.md](PRIVACY.md) — Zero-log privacy policy & `VpnService` disclosure
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — Open-source dependency & engine licenses
- [engines/README.md](engines/README.md) — Adding or building any Go / Rust / C++ L5 protocol engine

---

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
