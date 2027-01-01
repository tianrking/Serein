# Serein Privacy Policy

**Last Updated:** January 1, 2027  
**Application ID:** `eu.w0x7ce.serein`  
**Support & Privacy Contact:** https://github.com/tianrking/Serein/issues

## 1. Core Purpose, `VpnService` & Foreground Service Disclosure

Serein is an open-source, user-configured encrypted network tunnel client and local traffic inspector.

* **`android.permission.BIND_VPN_SERVICE` (`VpnService`)**: Used exclusively as Serein's core functionality to create a local device-level TUN interface and route device network traffic through end-to-end encrypted tunnels to remote servers explicitly configured and controlled by the user.
* **`FOREGROUND_SERVICE_SPECIAL_USE` (`vpn`)**: Keeps the user-initiated encrypted tunnel and live local traffic meter active reliably in the background with a persistent status notification and instant Disconnect control.
* **`CAMERA` (Optional)**: Used strictly offline on-device (CameraX + ZXing) to scan QR codes containing server configuration URIs. Camera frames never leave the device.
* **`RECEIVE_BOOT_COMPLETED` (Optional)**: Used only if the user explicitly enables auto-connect on boot in Settings.

## 2. Zero Data Collection & Zero Third-Party Tracking

* Serein **does not** collect, store on remote servers, transmit, or sell your browsing history, DNS queries, traffic payloads, device identifiers, advertising IDs, or personal information.
* Serein **does not** include any third-party advertising SDKs, analytics/crash-reporting SDKs, telemetry endpoints, or residential proxy monetization SDKs.
* All node configurations, YAML profiles, custom routing rules, and preferences are stored strictly locally on your device.

## 3. Optional Node GeoIP Flag Lookup

To automatically display the country flag and region label for a server node you configure, Serein sends **only the resolved IP address of that configured server node** (never private/loopback addresses and never your browsing destinations) to public GeoIP lookup endpoints:

* Primary: `https://ipwho.is/<node_ip>`
* Fallback: `https://api.country.is/<node_ip>`

Results are cached locally in memory and stored on-device with the node configuration. You may override any node's flag manually at any time inside the Node Editor.

## 4. On-Device Network Flow Analytics & Inspection

Serein's built-in **Data** tab (overview waveforms, per-site totals, per-app UID attribution, and waterfall connection inspector) reads metadata solely from the local loopback proxy interfaces (`127.0.0.1`). All captured flow records remain strictly inside local device memory, are never uploaded anywhere, and can be paused or permanently cleared with a single tap at any time.

## 5. No Traffic Manipulation

Serein never manipulates, intercepts, injects, or redirects user traffic or advertisements for monetization purposes. Routing decisions follow strictly the user's own local configuration and rules.

## 6. Data Deletion & Open-Source Verification

Because Serein operates without user accounts or developer-operated servers, clearing app storage or uninstalling Serein immediately and permanently removes all local data. Serein is open-source under GPL-3.0, and anyone may audit the source code and reproduce builds directly from https://github.com/tianrking/Serein.
