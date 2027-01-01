# Serein L5 Pluggable Protocol Engines

Serein decouples its stable **L4 Data Plane / Router** (TUN, FakeIP, DoH DNS, Rule Dispatch) from **L5 Protocol Engines**, so cutting-edge protocols (**AnyTLS**, **Mieru**, **Xray-XHTTP**, **NaiveProxy**, or your own custom Go/Rust/C++ transport) can be added in **under 10 minutes** without forking upstream `sing-box` or writing protocol-specific UI code.

---

## How Track B (Out-of-Process L5) Works

1. **Lazy Zero-Idle Spawning**: When idle or using an in-process protocol (e.g., VLESS-REALITY, Hysteria2, WireGuard), **0 external processes** run (**0 MB RAM**).
2. **Ephemeral Loopback SOCKS5 Bridge**: When you connect to a Track B node, Serein's L3 Orchestrator allocates an unused loopback port (`127.0.0.1:<port>`), writes a temporary runtime JSON config, spawns `lib<engine>.so`, and wires L4's sing-box outbound to `type: "socks"` on `127.0.0.1:<port>`.
3. **200 ms Watchdog Recovery**: If an aggressive Android OEM kills the child engine process, L3 automatically respawns it on the **exact same loopback port** after a 200 ms backoff so the VPN tunnel recovers transparently.
4. **Anti-Loop Isolation**: Android's `VpnService.Builder.addDisallowedApplication(packageName)` exempts Serein's own UID from TUN routing, preventing routing loops with zero source patches to third-party protocol binaries.

---

## Add a New Protocol Engine in 10 Minutes

### Step 1: Create `engines/<your-protocol>/schema.json`

Define your protocol's fields, defaults, secret flags (`"secret": true`), and binary name (`"engine_binary": "lib<name>.so"`). Serein's Jetpack Compose Node Editor renders the entire configuration form automatically from this schema.

See existing examples:
- [`anytls/schema.json`](anytls/schema.json)
- [`mieru/schema.json`](mieru/schema.json)
- [`xray-xhttp/schema.json`](xray-xhttp/schema.json)
- [`naiveproxy/schema.json`](naiveproxy/schema.json)

### Step 2: Expose a Local SOCKS5 Listener

Your engine binary (Go, Rust, or C/C++) simply needs to accept `-c <config_path>`, read the JSON config containing:

```json
{
  "protocol": "your-protocol",
  "listen": "127.0.0.1:20810",
  "server": "edge.example.com",
  "server_port": 443,
  "params": {},
  "secrets": {}
}
```

and bind a local SOCKS5 proxy at `listen`.

### Step 3: Cross-Compile with 16 KB ELF Page Alignment

Google Play mandates **16 KB memory page alignment** (`-Wl,-z,max-page-size=16384`) for Android 15+ devices. Use [`build-engine.sh`](build-engine.sh) to build and verify `arm64-v8a`, `armeabi-v7a`, and `x86_64` binaries in one command:

```bash
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/28.0.12674087"

# Example: build a Go engine into android/app/src/main/jniLibs/<abi>/libanytls.so
./engines/build-engine.sh \
  --name anytls \
  --lang go \
  --src ./path/to/anytls-client \
  --out ./android/app/src/main/jniLibs
```

The script injects `CGO_LDFLAGS="-Wl,-z,max-page-size=16384"` for every ABI and verifies every generated `.so` binary's ELF `PT_LOAD` alignment using `llvm-objdump`.

---

## Google Play Compliance Checklist

- **Zero Dynamic Code Loading (DCL)**: Never download binaries at runtime. Package lightweight Go/Rust engines inside `android/app/src/main/jniLibs/<abi>/lib<engine>.so`, and package heavy binaries (e.g., Chromium-based `libnaive.so`) via **Google Play Feature Delivery** dynamic feature modules.
- **Android 10+ `W^X` Execution**: Android permits executing packaged native binaries stored under `applicationInfo.nativeLibraryDir` (`jniLibs`) when named `lib*.so` with `android:extractNativeLibs="true"` (or uncompressed aligned `.so` in AAB).
- **16 KB Alignment Gate**: Always verify built artifacts with `make verify-16kb` or `./engines/build-engine.sh --verify-only <dir>`.
