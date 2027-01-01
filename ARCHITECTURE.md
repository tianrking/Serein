# Serein Architecture Blueprint

Serein is designed around strict **5-layer decoupling** so Android ships first with flagship native quality, while Linux, Windows, and Apple platforms reuse the exact same `core/` business logic and protocol abstractions.

## Layer Overview

1. **L1 · Native UI (`android/.../ui/` + `android/.../i18n/`)**
   - Pure Jetpack Compose + Material 3 consuming immutable `StateFlow` UI state.
   - Zero protocol-specific UI hardcoding: node editors render dynamically from `core/registry` JSON Schemas.
   - Adaptive Home mode: hides policy group tabs when using Pure Self-Built Vault; automatically reveals policy groups when an independent Clash YAML profile is active.
   - **Registry-Based i18n (`SereinStringPackRegistry`)**: Immutable `SereinStrings` packs registered by BCP-47 tag (`en` default fallback, `zh-CN` built-in). Reactive `registryVersion` (`StateFlow<Int>`) drives instant hot-switching across Compose screens, `SettingsScreen` language selector, `SereinTileService`, and `SereinVpnService` foreground notifications (`ACTION_REFRESH_LOCALE`). `LanguageSpec.isRtl` automatically switches Compose `LocalLayoutDirection`.
2. **L2 · Canonical IR & Overlay (`core/ir/` + `android/.../data/`)**
   - Internal database stores Serein's own Canonical IR (`Node`, `Profile`, `PolicyGroup`, `Rule`, `Overlay`) rather than raw Clash YAML or sing-box JSON.
   - Each YAML profile is completely isolated with its own policy groups, subscription metadata, injected Vault nodes, and Overlay rules.
   - Supports 10 native rule match types including live `DOMAIN-REGEX`, `IP-CIDR (no-resolve)`, `GEOSITE`, `GEOIP`, `DST-PORT`, `PROCESS-NAME`, and `NETWORK`.
3. **L3 · Control Plane Orchestrator (`core/orchestrator/`)**
   - Manages tunnel lifecycle state machine, lazy spawning of out-of-process L5 engines (0 MB RAM when idle), 200 ms Watchdog auto-recovery against aggressive Android OEM process killers, concurrent TLS latency probing, and UDP Auto-Fallback.
4. **L4 · Data Plane / Router (`core/router/` + `SereinVpnService`)**
   - Handles Android `VpnService` TUN descriptor, FakeIP/DoH DNS, Per-App split tunneling, and rule dispatch.
   - **Dual-Mode Safe Tunneling & Anti-Blackhole Fallback**: Native in-process TUN is used when `libcore.aar` reports `SupportsTUN() == true`. Otherwise, Serein launches the bundled pure-Go `libengine_singbox.so` (`127.0.0.1:10808` + Clash API `127.0.0.1:9099`) and hands Android's real `VpnService.establish()` `tunFd` via `LocalSocket` `SCM_RIGHTS` to `libengine_tun2socks.so` (`sing-tun` + `gVisor` stack) for **full-device transparent VPN tunneling with zero NDK requirement**. If the bridge fails to acknowledge (`'K'`), `SereinVpnService` closes the TUN descriptor immediately and keeps the safe mixed proxy running.
   - Uses `VpnService.Builder.addDisallowedApplication(packageName)` for zero-source-modification anti-loop isolation of child L5 protocol engines, while routing subscription updates explicitly through the local mixed proxy port when enabled.
5. **L5 · Pluggable Protocol Engine Pool (`core/registry/` + `engines/`)**
   - **Track A (In-Process)**: Mainstream protocols + custom Go outbounds registered externally without forking upstream core.
   - **Track B (Out-of-Process On-Demand)**: Any Go/Rust/C++ protocol binary packaged cleanly inside `jniLibs` (or Google Play Feature Delivery for heavy engines like NaiveProxy) exposing a local SOCKS5 endpoint.

## Google Play Compliance Guarantees

- **Zero Dynamic Code Loading (DCL)**: No runtime binary downloads from external URLs. All native libraries ship inside signed AAB / Play Feature Delivery.
- **16 KB Memory Page Alignment**: Every compiled `.so` binary is built with NDK r28+ and `-Wl,-z,max-page-size=16384`, verified automatically in CI via `android/scripts/verify_16kb.sh`.
- **Prominent VpnService Disclosure**: Explicit user consent dialog is required prior to invoking `VpnService.prepare()`.
