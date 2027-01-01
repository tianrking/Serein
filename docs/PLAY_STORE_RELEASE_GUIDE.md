# Serein Google Play 上架与审核指南 (v1.0.0)

本文档提供 Google Play Console、GitHub Releases 与 F-Droid / IzzyOnDroid 上架所需的全部可直接复制的合规声明与核对清单。

---

## 1. 基础应用信息

| 字段 | 英文 (`en-US`) | 中文 (`zh-CN`) |
| :--- | :--- | :--- |
| **Application ID** | `eu.w0x7ce.serein` | `eu.w0x7ce.serein` |
| **Version** | `1.0.0` (`versionCode = 1`) | `1.0.0` (`versionCode = 1`) |
| **Category** | Tools（工具） | 工具 |
| **Tags** | Network, VPN, Utilities | 网络、工具 |
| **Price** | Free（免费，无内购、无广告） | 免费（无内购、无广告） |
| **Privacy Policy URL** | `https://github.com/tianrking/Serein/blob/main/PRIVACY.md` | `https://github.com/tianrking/Serein/blob/main/PRIVACY.md` |
| **Website / Support URL** | `https://github.com/tianrking/Serein/issues` | `https://github.com/tianrking/Serein/issues` |
| **License** | GPL-3.0 | GPL-3.0 |

商店文案与图片已按标准 Fastlane 目录整理在：
- `fastlane/metadata/android/en-US/`
- `fastlane/metadata/android/zh-CN/`
- 置顶大图：`assets/play-feature-graphic-1024x500.png`（严格 `1024×500` PNG）
- 应用图标：`assets/serein-play-icon-512.png`（`512×512` PNG）

---

## 2. `VpnService` 政策声明（必填）

在 Google Play Console → **应用内容（App content）→ VpnService** 中填写：

* **核心功能声明（Yes）**：
  > Serein is an open-source, user-configured encrypted network tunnel client and on-device traffic inspector. Establishing a local TUN interface via Android `VpnService` is its core functionality, enabling users to route device traffic securely through encrypted tunnels to remote servers explicitly configured and controlled by the user.
* **是否提供 VPN 服务或内置节点？** → **No**（纯客户端工具，用户自行配置节点）。
* **是否通过广告/数据分析或代理变现操控用户流量？** → **No**。
* **是否存在应用内显著披露（Prominent Disclosure）？** → **Yes**，首次连接前弹出隐私与 `VpnService` 授权说明对话框。
* **演示视频建议**：录制 20–30 秒真机录屏（启动 App → 展示 VpnService 说明弹窗 → 同意并连接 → 打开「数据」页展示本地实时流量波形与连接列表 → 断开连接）。

---

## 3. `FOREGROUND_SERVICE_SPECIAL_USE` 声明（必填）

* **Subtype**：`vpn`
* **说明文案（可直接粘贴）**：
  > Keeps the user-initiated encrypted `VpnService` tunnel and local real-time traffic monitor running reliably in the background with a persistent notification that provides live throughput stats and a one-tap Disconnect action.

---

## 4. 数据安全（Data Safety）表单

| 问题 | 选择 | 说明 |
| :--- | :--- | :--- |
| 应用是否收集或分享任何必要的用户数据？ | **No**（或在极其保守口径下仅披露可选的节点 IP GeoIP 查询） | 无开发者服务器、无广告 SDK、无统计 SDK、无账号系统 |
| 节点地区识别 GeoIP 说明（如审核追问） | Optional / Ephemeral | 仅将用户**已配置的节点服务器 IP**（不含私网地址、不含浏览目标）发送至 `ipwho.is` / `api.country.is` 获取国家码显示国旗；支持手动覆盖 |
| 抓包/流量分析数据是否上传？ | **No** | 仅在设备本地内存读取 `127.0.0.1` 回环接口元数据，可随时暂停或清空 |
| 数据删除机制 | 无需账号；清除应用数据或卸载即永久删除 | |

---

## 5. 内容分级（IARC）与目标受众

* **Target audience**：18+（建议勾选 18 岁及以上或 13+，避免儿童政策额外审查）。
* **Ads**：No（不包含任何广告）。
* **IARC 问卷**：全部选 **No**（无暴力、无赌博、无社交、无位置追踪、无内购）。

---

## 6. 正式签名 Keystore 安全备份与 GitHub Secrets

本机已生成正式上传签名密钥（**严格保存在仓库外，严禁提交到 Git**）：

* **目录**：`~/.serein-keystore/`（权限 `700`）
* **Keystore 文件**：`~/.serein-keystore/serein-upload.jks`（RSA 4096-bit，PKCS12，有效期 10,000 天）
* **配置文件**：`~/.serein-keystore/keystore.properties`（权限 `600`）
* **上传证书 PEM**：`~/.serein-keystore/upload_certificate.pem`
* **SHA-256 指纹**：`08:8C:9C:E0:84:43:D0:A1:27:D4:D5:F7:36:8F:40:DC:5E:DC:E0:4B:44:6F:47:C6:3A:0A:75:56:E4:11:53:B4`

> **强烈建议**：将 `~/.serein-keystore/` 加密备份至密码管理器（如 1Password / Bitwarden）及离线介质。一旦丢失且未启用 Play App Signing 上传密钥重置，将无法更新同一包名应用。

### 配置 GitHub Actions 自动签名发版（可选）

在 GitHub 仓库 **Settings → Secrets and variables → Actions** 中添加以下 4 个 Secrets，推送 `v*` 标签即可全自动构建签名 Release APK + AAB 并发布 GitHub Release：

1. `SEREIN_KEYSTORE_BASE64`：`base64 -i ~/.serein-keystore/serein-upload.jks | pbcopy`
2. `SEREIN_KEYSTORE_PASSWORD`：`keystore.properties` 中的 `storePassword`
3. `SEREIN_KEY_ALIAS`：`serein-upload`
4. `SEREIN_KEY_PASSWORD`：`keystore.properties` 中的 `keyPassword`
