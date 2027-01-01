# Contributing to Serein

Thank you for helping build **Serein** — an open-source, modular encrypted network tunnel designed for Android (and later Linux, Windows, and Apple platforms) with strict **5-layer decoupling** and **Google Play compliance**.

## Repository Layout

```text
Serein/
├── core/        # Cross-platform Go 1.26 core (Canonical IR, YAML/URI importers, regex rules, orchestrator, mobile bridge)
├── engines/     # L5 pluggable protocol engine schemas & 16 KB aligned Android cross-compile scripts
├── android/     # Native Android app (eu.w0x7ce.serein) in Kotlin + Jetpack Compose + Material 3
├── assets/      # Brand SVG logos & Play Store icons
└── .github/     # CI workflows (Go race tests, 16 KB libcore.aar build, alignment gate, APK/AAB build)
```

## Prerequisites (Any macOS / Linux Machine)

| Tool | Minimum Version | Purpose |
| :--- | :--- | :--- |
| **Go** | `1.26+` | `core/` tests & `gomobile` core binding |
| **JDK** | `17` | Android Gradle build |
| **Android SDK** | API `35` + Build-Tools `35.0.0` | Android app compilation |
| **Android NDK** | `r28+` (`28.2.13676358`) | Building 16 KB page-aligned `libcore.aar` & `libengine_*.so` |
| **gomobile / gobind** | latest | Generating `android/app/libs/libcore.aar` |

Install `gomobile` quickly:

```bash
go install golang.org/x/mobile/cmd/gomobile@latest
go install golang.org/x/mobile/cmd/gobind@latest
gomobile init
```

## Common Developer Commands

```bash
# 1. Verify Go core (fast, no NDK needed)
make test-core

# 2. Verify Android unit tests & build Debug APK
make test-android
make android-debug

# 3. Build 16 KB aligned libcore.aar (requires NDK r28+ & gomobile)
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/28.2.13676358"
make build-core-aar

# 4. Verify 16 KB ELF LOAD alignment on every .so (works on macOS & Linux)
make verify-16kb

# 5. Build Google Play App Bundle (AAB)
make android-aab
```

## Adding a New Protocol Engine (L5)

Serein is built so **nobody has to wait for upstream cores**:

1. **Track B (Fastest, any language Go/Rust/C++)**:
   - Create `engines/<proto>/schema.json` defining form fields, defaults, secret flags, and UDP support.
   - Compile the binary with `engines/build-engine.sh --name engine_<proto> --lang <go|rust|c> --src <dir> --out android/app/src/main/jniLibs`.
   - Run `make verify-16kb` to confirm `PT_LOAD` alignment `>= 16384`.
2. **Track A (In-process Go module)**:
   - Implement `registry.CustomOutbound` in your own Go package under `core/registry/` and register it via `registry.DefaultRegistry().Register(...)` — no forks required.

## Google Play Compliance Checklist

Before opening a PR that touches Android permissions, native binaries, or VPN behavior:

- [ ] **No Dynamic Code Loading (DCL)**: Never download `.so`, `.dex`, or `.apk` executables at runtime.
- [ ] **16 KB Page Alignment**: All `.so` artifacts must pass `android/scripts/verify_16kb.sh`.
- [ ] **Minimal Permissions**: Do not add `QUERY_ALL_PACKAGES` or `REQUEST_INSTALL_PACKAGES`.
- [ ] **Explicit Consent**: Keep `VpnConsentDisclosureDialog` gating `VpnService.prepare()`.
- [ ] **Zero Logs / Zero Tracking**: Do not add analytics, crash-reporting trackers, or ad SDKs.

## Commit Convention

Use Conventional Commits: `feat(scope): ...`, `fix(scope): ...`, `chore: ...`, `docs: ...`, `test: ...`.
