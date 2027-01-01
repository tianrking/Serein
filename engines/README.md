# Serein L5 Pluggable Protocol Engines

Serein decouples the **L4 Data Plane / Router** from **L5 Protocol Engines** so new anti-censorship protocols can ship in days without waiting for upstream merges.

## Option A — Pure-Go Quick Build (Recommended, Zero NDK Required!)

Go 1.26's internal linker emits **64 KB (`2**16`) ELF `PT_LOAD` alignment** on `arm64`, exceeding Google Play's **16 KB (`2**14`)** page-size requirement with zero NDK download:

```bash
# Build individual real upstream engines into android/app/src/main/jniLibs/arm64-v8a/
bash engines/build-purego-engine.sh anytls    # github.com/anytls/anytls-go v0.0.13
bash engines/build-purego-engine.sh mieru     # github.com/enfein/mieru v3.41.0
bash engines/build-purego-engine.sh singbox   # github.com/SagerNet/sing-box v1.14.13
bash engines/build-purego-engine.sh xray      # github.com/XTLS/Xray-core v26.3.27 (XHTTP)

# Or build AnyTLS + Mieru + sing-box together
bash engines/build-purego-engine.sh all
```

> Tip: In networks where `proxy.golang.org` drops connections, run with:
> `GOPROXY="https://goproxy.cn,direct" bash engines/build-purego-engine.sh all`

## Option B — Multi-ABI NDK Build (Go / Rust / C++)

For `armeabi-v7a`, `x86_64`, or CGO/Rust/C++ engines (like NaiveProxy):

```bash
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/28.2.13676358"
bash engines/build-engine.sh \
  --name engine_<proto> \
  --lang <go|rust|c> \
  --src <source_dir> \
  --out android/app/src/main/jniLibs
```

## 16 KB ELF Page Alignment Verification

Every binary placed under `android/app/src/main/jniLibs/` must pass:

```bash
make verify-16kb
```

The verifier automatically uses `llvm-objdump` / `readelf` / `objdump`, with a built-in pure-Python ELF32/ELF64 `PT_LOAD` fallback so it works on macOS, Linux, and CI.

## Google Play Compliance

- Never download `.so` binaries at runtime (Dynamic Code Loading violates Play policy).
- Bundle lightweight engines in `jniLibs` (with `useLegacyPackaging = true`), or ship heavy engines (e.g., Chromium-backed NaiveProxy) via **Google Play Feature Delivery**.
- Each engine has a declarative `schema.json` in `engines/<name>/schema.json` driving Serein's Compose dynamic Node Editor automatically.
