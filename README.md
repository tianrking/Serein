<p align="center">
  <img src="assets/serein-logo.svg" width="108" height="108" alt="Serein Logo" />
</p>

<h1 align="center">Serein</h1>

<p align="center">
  <strong>Quiet as evening rain. Open to every protocol.</strong><br/>
  面向 Google Play 的极简高质开源 Android 加密隧道客户端 · 五层解耦 · 多独立 YAML · 可插拔任意新协议引擎
</p>

<p align="center">
  <img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="GPL-3.0" />
  <img src="https://img.shields.io/badge/Android-Kotlin%20%2B%20Compose-3DDC84.svg" alt="Android Compose" />
  <img src="https://img.shields.io/badge/Core-Go%201.26%20Decoupled-00ADD8.svg" alt="Go Core" />
  <img src="https://img.shields.io/badge/Google%20Play-16%20KB%20Page%20Ready-34A853.svg" alt="16KB Ready" />
</p>

---

## Why Serein?

* **Decoupled 5-Layer Architecture**: Separates the stable **L4 Data Plane / Router** (TUN, FakeIP, DNS, Routing) from pluggable **L5 Protocol Engines** — add cutting-edge protocols (**AnyTLS**, **Mieru**, **VLESS-REALITY**, **Hysteria2**, **NaiveProxy**, **XHTTP**, or your own custom protocol) without waiting for upstream core merges.
* **True Multi-YAML Isolation + Overlay**: Import multiple independent Clash YAML subscriptions alongside a global Self-Built Protocol Vault. Custom rules and injected new-protocol nodes live in per-profile **Overlays** and survive every subscription refresh.
* **Adaptive Minimalist UI**: Built natively in **Kotlin + Jetpack Compose** with 6 curated themes (**Daylight**, **Midnight**, **Rose Mist**, **Coastal Azure**, **Twilight Lavender**, **Botanical Sage**), crisp circular vector flags, inset-grouped lists, full-screen Schema-driven Node Editor, live **DOMAIN-REGEX** Rule Sandbox, and line-numbered YAML editor.
* **Google Play Ready**: Strict zero Dynamic Code Loading (DCL), NDK **16 KB memory page alignment** verification in CI, prominent `VpnService` disclosure & consent flow, zero logs, and open-source transparency.

## Repository Structure

```text
Serein/
├── core/        # Cross-platform Go 1.26 core (IR, YAML/URI importers, regex rule engine, orchestrator, mobile bridge)
├── engines/     # L5 pluggable engine schemas & 16 KB aligned Android cross-compile scripts
├── android/     # Native Android app (eu.w0x7ce.serein) in Kotlin + Jetpack Compose + Room + VpnService
├── assets/      # Vector brand logos & Play Store assets
└── .github/     # CI workflow: Go tests, Android unit tests, 16 KB ELF alignment gate, APK/AAB builds
```

## Quick Start

```bash
# Run Go core unit tests (YAML import, Overlay isolation, Regex rule engine, Orchestrator)
make test-core

# Build & test Android native app
make test-android
make android-debug

# Verify 16 KB ELF page alignment on all native .so artifacts
make verify-16kb
```

## Documentation

* [ARCHITECTURE.md](ARCHITECTURE.md) — 5-Layer decoupled architecture & protocol lifecycle
* [PRIVACY.md](PRIVACY.md) — Zero-log privacy policy & Google Play `VpnService` disclosure
* [engines/README.md](engines/README.md) — How to plug in a new protocol engine in minutes

## License

Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
