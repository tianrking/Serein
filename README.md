<p align="center">
  <img src="assets/serein-play-icon-512.png" width="112" height="112" alt="Serein App Icon" />
</p>

<h1 align="center">Serein</h1>

<p align="center">
  <strong>Quiet as evening rain. Open to every protocol.</strong><br/>
  极简高质开源 Android 加密隧道客户端 · 五层解耦 · 多独立 YAML Overlay · 可插拔任意新协议引擎
</p>

<p align="center">
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="GPL-3.0" />
  <img src="https://img.shields.io/badge/Android-Kotlin%202.1%20%2B%20Compose-3DDC84.svg" alt="Android Compose" />
  <img src="https://img.shields.io/badge/Core-Go%201.26%20Decoupled-00ADD8.svg" alt="Go Core" />
  <img src="https://img.shields.io/badge/Google%20Play-16%20KB%20%2F%2064%20KB%20Aligned-34A853.svg" alt="16KB Ready" />
  <img src="https://img.shields.io/badge/Application%20ID-eu.w0x7ce.serein-1D1D1F.svg" alt="eu.w0x7ce.serein" />
</p>

---

## Why Serein?

Most mobile proxy clients are locked to a single upstream core. When a new anti-censorship protocol emerges (**AnyTLS**, **Mieru**, **XHTTP**, custom obfuscation), users wait months for upstream merges.

**Serein** separates the stable **L4 Data Plane / Router** from pluggable **L5 Protocol Engines**:

- **Use `sing-box` where it excels** (TUN, FakeIP, DNS, mainstream protocols, low memory).
- **Ship new protocols immediately** via out-of-process Track B engines (`libengine_*.so`) or external Go `OutboundRegistry` plugins — **zero forks of upstream cores**.
- **True Multi-YAML Isolation + Overlay**: Maintain multiple independent Clash YAML profiles alongside a global Self-Built Protocol Vault. Custom rules (`DOMAIN-REGEX`, `IP-CIDR`, `PROCESS-NAME`, etc.) and injected nodes live in isolated **Overlays** and survive every subscription refresh.
- **Minimalist Apple-Grade UI**: 6 curated themes (**Daylight / 晨白**, **Midnight / 午夜**, **Rose Mist / 玫瑰云霞**, **Coastal Azure / 蔚蓝海风**, **Twilight Lavender / 暮色薰衣草**, **Botanical Sage / 青玉森雾**), crisp circular vector Canvas flags, inset-grouped lists, zero emoji clutter, and full-screen push editors.
- **Offline QR & Real Subscriptions**: Open-source **CameraX + ZXing** QR scanner (camera + gallery) & QR share generator, plus real HTTP/HTTPS Clash YAML subscription fetching with `subscription-userinfo` usage/expiry parsing.
- **Google Play Ready**: Zero Dynamic Code Loading (DCL), minimal permissions (no `QUERY_ALL_PACKAGES` / `REQUEST_INSTALL_PACKAGES`), prominent `VpnService` disclosure dialog before `VpnService.prepare()`, zero logs, and automated **16 KB ELF page-alignment verification**.

---

## 5-Layer Decoupled Architecture

```text
┌────────────────────────────────────────────────────────────────────┐
│  L1 · Native Android UI (Kotlin 2.1 + Jetpack Compose + M3)        │
│       Adaptive 3-Tab Shell (连接 / 配置 / 引擎) · 6 Curated Themes  │
│       Circular Vector Flags · Schema Node Editor · Regex Sandbox   │
├────────────────────── Immutable StateFlow API ─────────────────────┤
│  L2 · Canonical IR & Isolated Multi-YAML Overlay                   │
│       core/ir/ (Go) + android/.../data/ (Kotlin + DataStore JSON)  │
│       Clash YAML / 8-Protocol URI Importers · 10 Rule Match Types  │
├────────────────────── Lifecycle & Orchestration ───────────────────┤
│  L3 · Control Plane Orchestrator                                   │
│       Lazy Spawn (0 MB Idle) · 200 ms Watchdog · TCP Probing       │
│       UDP Auto-Fallback · Clash API Live Telemetry Poller          │
├────────────────────── Loopback / TUN Descriptor ───────────────────┤
│  L4 · Data Plane / Router (sing-box v1.14.x)                       │
│       Verified sing-box v1.14.13 Config Compiler · FakeIP/DoH DNS  │
│       Per-App Bypass · Disallowed-Self Anti-Loop · Mixed Inbound   │
├────────────────────── Pluggable Engine Contract ───────────────────┤
│  L5 · Protocol Engine Pool (Zero-Fork, On-Demand)                  │
│       Track A: Go OutboundRegistry (in-process / future iOS ready) │
│       Track B: libengine_anytls.so · libengine_mieru.so · xray...  │
└────────────────────────────────────────────────────────────────────┘
```

---

## Implementation Status (Honest Matrix)

| Module | Status | Notes |
| :--- | :--- | :--- |
| Brand Identity & Icons (`Serein`) | Done | `assets/serein-logo.svg`, `serein-logo-mono.svg`, `serein-play-icon-512.png`, `serein-icon-1024.png`, Android Adaptive + Monochrome Icon |
| Android UI (6 Themes, 3 Tabs, Editors) | Done | Verified on real `NX721J` hardware, 0 crashes, 0 compiler warnings |
| Multi-YAML Isolation, Overlay & Backup | Done | Independent profiles, subscription refresh preserving Overlays, `.serein` export/import |
| 8-Protocol URI / Schema / YAML Tests | Done | `AnyTLS`, `Mieru`, `VLESS-REALITY`, `Hysteria2`, `NaiveProxy`, `Shadowsocks`, `WireGuard`, `Trojan` |
| QR Scanner (Camera + Gallery) & Share | Done | Pure open-source CameraX + Apache-2.0 ZXing (zero Play Services telemetry) |
| HTTP/HTTPS Subscription Fetcher | Done | Parses `subscription-userinfo`, `profile-title`, `content-disposition`, Base64 |
| `sing-box v1.14.13` & `Mieru v3.41.0` Compilers | Done | `sing-box check -c` verified `EXIT=0` on real `NX721J` hardware |
| Pure-Go 16 KB / 64 KB Aligned L5 Engines | Done | `libengine_anytls.so` (5.8 MB), `libengine_mieru.so` (13 MB), `libengine_singbox.so` (41 MB) all verified `align 2**16` and executed on `NX721J` |
| Go Decoupled Core (`core/`) | Done | 5/5 packages pass `go test -race ./...` + `-tags with_singbox` |
| `Clash API` Live Telemetry | Done | Polls `127.0.0.1:9099/connections` for real rates & active connection list |
| Full-Device `TUN` via `libcore.aar` | CI-Ready | `gomobile` + NDK r28 workflow configured in `.github/workflows/ci.yml`; run `make build-core-aar` locally with NDK r28+ or via GitHub Actions |

> In pure-Go mode (before `libcore.aar` is added), `SereinVpnService` runs the real `libengine_singbox.so` (+ Track B sidecars) exposing a live mixed SOCKS5/HTTP proxy on `127.0.0.1:10808` (or `0.0.0.0:10808` when LAN Sharing is on) **without** opening an undrained TUN descriptor, so test devices never lose connectivity.

---

## Repository Layout

```text
Serein/
├── core/        # Cross-platform Go 1.26 core (IR, YAML/URI importers, regex rules, orchestrator, router, gomobile bridge)
├── engines/     # L5 engine JSON schemas, zero-NDK pure-Go builder (build-purego-engine.sh), & NDK builder (build-engine.sh)
├── android/     # Native Android client (eu.w0x7ce.serein): Kotlin, Compose, DataStore JSON, CameraX+ZXing, VpnService, TileService
├── assets/      # Vector logos (color + mono) & 512px/1024px Play Store PNG icons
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

- [ARCHITECTURE.md](ARCHITECTURE.md) — 5-layer decoupled architecture & Google Play compliance guarantees
- [CONTRIBUTING.md](CONTRIBUTING.md) — Prerequisites, commands, adding new L5 protocol engines, PR checklist
- [PRIVACY.md](PRIVACY.md) — Zero-log privacy policy & `VpnService` disclosure
- [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) — Open-source dependency & engine licenses
- [engines/README.md](engines/README.md) — Adding or building any Go / Rust / C++ L5 protocol engine

---

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
