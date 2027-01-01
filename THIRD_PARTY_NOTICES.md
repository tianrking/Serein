# Third-Party Notices

Serein (`eu.w0x7ce.serein`) is licensed under **GPL-3.0**. This file lists the open-source libraries, specifications, and optional protocol engines referenced by the project.

## Core & Android Runtime Dependencies

| Component | License | Usage |
| :--- | :--- | :--- |
| [Jetpack Compose & AndroidX](https://developer.android.com/jetpack) | Apache-2.0 | Native UI, Lifecycle, DataStore, CameraX |
| [Kotlin & kotlinx.serialization / coroutines](https://github.com/JetBrains/kotlin) | Apache-2.0 | Language runtime, JSON serialization, concurrency |
| [ZXing Core](https://github.com/zxing/zxing) | Apache-2.0 | Offline QR code scanning & generation (zero telemetry) |
| [gopkg.in/yaml.v3](https://github.com/go-yaml/yaml) | MIT / Apache-2.0 | Clash YAML parsing in Go core |

## Supported Optional L4/L5 Engines & Protocol Specifications

| Component | License | Integration |
| :--- | :--- | :--- |
| [sing-box](https://github.com/SagerNet/sing-box) | GPL-3.0 | Optional build-tagged L4 Data Plane (`//go:build with_singbox`) |
| [AnyTLS](https://github.com/anytls/anytls-go) | MIT | Track B pluggable L5 engine (`libengine_anytls.so`) |
| [Mieru](https://github.com/enfein/mieru) | GPL-3.0 | Track B pluggable L5 engine (`libengine_mieru.so`) |
| [Xray-core](https://github.com/XTLS/Xray-core) | MPL-2.0 | Track B pluggable L5 engine for XHTTP (`libengine_xray_xhttp.so`) |
| [NaiveProxy](https://github.com/klzgrad/naiveproxy) | BSD-3-Clause | Track B optional Play Feature Delivery engine (`libengine_naive.so`) |
