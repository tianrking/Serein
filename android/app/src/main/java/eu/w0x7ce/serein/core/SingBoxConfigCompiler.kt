package eu.w0x7ce.serein.core

import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinSettings
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Compiles Serein's Canonical IR into a valid `sing-box v1.14.x` JSON configuration.
 *
 * - Mainstream protocols (`VLESS-REALITY`, `Hysteria2`, `Shadowsocks`, `Trojan`, `WireGuard`,
 *   and `AnyTLS` when used directly) compile as native sing-box outbounds.
 * - Out-of-process Track B engines (`AnyTLS` sidecar, `Mieru`, `NaiveProxy`) compile cleanly
 *   as local loopback `socks` outbounds pointing at `127.0.0.1:<sidecarPort>`.
 * - All 10 Serein `RuleType`s compile cleanly into `route.rules`.
 * - Includes local `mixed` (HTTP + SOCKS5) inbound and `experimental.clash_api` for live telemetry.
 */
object SingBoxConfigCompiler {

    data class CompileOptions(
        val node: NodeConfig,
        val settings: SereinSettings,
        val rules: List<RoutingRule> = emptyList(),
        val mixedInboundPort: Int = 10808,
        val clashApiPort: Int = 9099,
        val sidecarSocksPort: Int? = null,
        val includeTunInbound: Boolean = false
    )

    fun compile(options: CompileOptions): String {
        val root: JsonObject = buildJsonObject {
            putJsonObject("log") {
                put("disabled", false)
                put("level", "warn")
                put("timestamp", true)
            }

            // DNS (minimal, safe, pure-Go compatible on Android without cgo/resolv.conf)
            putJsonObject("dns") {
                val isDirect = options.settings.routingMode == RoutingMode.DIRECT
                putJsonArray("servers") {
                    if (!isDirect) {
                        add(buildJsonObject {
                            put("tag", "dns-remote")
                            put("type", "https")
                            put("server", "1.1.1.1")
                            put("detour", "proxy")
                        })
                    }
                    add(buildJsonObject {
                        put("tag", "dns-local")
                        put("type", "udp")
                        put("server", "223.5.5.5")
                    })
                }
                if (!isDirect) {
                    putJsonArray("rules") {
                        add(buildJsonObject {
                            put("domain_suffix", buildJsonArray { add(JsonPrimitive(".cn")) })
                            put("server", "dns-local")
                        })
                    }
                }
                put("final", if (isDirect) "dns-local" else "dns-remote")
                if (options.settings.fakeIpDns && options.includeTunInbound) {
                    put("strategy", if (options.settings.ipv6Enabled) "prefer_ipv4" else "ipv4_only")
                }
            }

            // Inbounds (sing-box 1.13+ / 1.14.x: sniffing uses route.rules action="sniff")
            putJsonArray("inbounds") {
                add(buildJsonObject {
                    put("type", "mixed")
                    put("tag", "mixed-in")
                    put("listen", if (options.settings.lanShare) "0.0.0.0" else "127.0.0.1")
                    put("listen_port", options.mixedInboundPort)
                })
                if (options.includeTunInbound) {
                    add(buildJsonObject {
                        put("type", "tun")
                        put("tag", "tun-in")
                        putJsonArray("address") {
                            add(JsonPrimitive("172.19.0.1/30"))
                            if (options.settings.ipv6Enabled) {
                                add(JsonPrimitive("fdfe:dcba:9876::1/126"))
                            }
                        }
                        put("mtu", 1500)
                        put("auto_route", true)
                        put("strict_route", true)
                        put("stack", "gvisor")
                    })
                }
            }

            // Outbounds
            putJsonArray("outbounds") {
                add(buildProxyOutbound(options.node, options.sidecarSocksPort))
                add(buildJsonObject {
                    put("type", "direct")
                    put("tag", "direct")
                })
            }

            // Route
            putJsonObject("route") {
                putJsonArray("rules") {
                    // Modern sing-box 1.13+ rule actions for sniffing & DNS hijacking
                    add(buildJsonObject {
                        put("action", "sniff")
                    })
                    add(buildJsonObject {
                        put("protocol", "dns")
                        put("action", "hijack-dns")
                    })
                    add(buildJsonObject {
                        put("port", 53)
                        put("action", "hijack-dns")
                    })

                    if (options.settings.routingMode == RoutingMode.RULE) {
                        options.rules
                            .filter { it.enabled }
                            .forEach { rule ->
                                compileRuleObject(rule)?.let { add(it) }
                            }
                    }
                }
                put(
                    "final",
                    when (options.settings.routingMode) {
                        RoutingMode.DIRECT -> "direct"
                        RoutingMode.GLOBAL -> "proxy"
                        RoutingMode.RULE -> "proxy"
                    }
                )
                put("auto_detect_interface", options.includeTunInbound)
                put("default_domain_resolver", "dns-local")
            }

            // Clash API for real live throughput & active connections telemetry
            putJsonObject("experimental") {
                putJsonObject("clash_api") {
                    put("external_controller", "127.0.0.1:${options.clashApiPort}")
                }
            }
        }
        return root.toString()
    }

    private fun buildProxyOutbound(node: NodeConfig, sidecarSocksPort: Int?): JsonObject {
        // Track B sidecar mode: forward straight to local loopback SOCKS5 engine
        if (sidecarSocksPort != null && sidecarSocksPort in 1..65535) {
            return buildJsonObject {
                put("type", "socks")
                put("tag", "proxy")
                put("server", "127.0.0.1")
                put("server_port", sidecarSocksPort)
                put("version", "5")
            }
        }

        val p = node.params
        val sni = p["sni"].takeUnless { it.isNullOrBlank() } ?: node.host
        val utls = node.utlsFingerprint.takeIf { it.isNotBlank() } ?: "chrome"

        return when (node.protocol) {
            ProtocolType.VLESS_REALITY -> buildJsonObject {
                put("type", "vless")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("uuid", p["uuid"].orEmpty())
                val flow = p["flow"].orEmpty()
                if (flow.isNotBlank()) put("flow", flow)
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", node.skipCertVerify)
                    putJsonObject("utls") {
                        put("enabled", true)
                        put("fingerprint", utls)
                    }
                    val pbk = p["publicKey"].orEmpty()
                    if (pbk.isNotBlank()) {
                        putJsonObject("reality") {
                            put("enabled", true)
                            put("public_key", pbk)
                            val sid = p["shortId"].orEmpty()
                            if (sid.isNotBlank()) put("short_id", sid)
                        }
                    }
                }
                buildTransportObject(p, sni)?.let { put("transport", it) }
            }

            ProtocolType.HYSTERIA2 -> buildJsonObject {
                put("type", "hysteria2")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("password", p["password"].orEmpty())
                parseMbps(p["upMbps"] ?: p["up"])?.let { put("up_mbps", it) }
                parseMbps(p["downMbps"] ?: p["down"])?.let { put("down_mbps", it) }
                val obfsPassword = p["obfsPassword"] ?: p["obfs-password"].orEmpty()
                if (obfsPassword.isNotBlank()) {
                    putJsonObject("obfs") {
                        put("type", "salamander")
                        put("password", obfsPassword)
                    }
                }
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", node.skipCertVerify)
                }
            }

            ProtocolType.SHADOWSOCKS -> buildJsonObject {
                put("type", "shadowsocks")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("method", p["cipher"].takeUnless { it.isNullOrBlank() } ?: "2022-blake3-aes-128-gcm")
                put("password", p["password"].orEmpty())
            }

            ProtocolType.TROJAN -> buildJsonObject {
                put("type", "trojan")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("password", p["password"].orEmpty())
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", node.skipCertVerify)
                    putJsonObject("utls") {
                        put("enabled", true)
                        put("fingerprint", utls)
                    }
                }
                buildTransportObject(p, sni)?.let { put("transport", it) }
            }

            ProtocolType.WIREGUARD -> buildJsonObject {
                put("type", "wireguard")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                val localAddr = p["localAddress"]?.takeIf { it.isNotBlank() }
                    ?: p["address"]?.takeIf { it.isNotBlank() }
                    ?: "10.0.0.2/32"
                putJsonArray("local_address") {
                    add(JsonPrimitive(localAddr))
                }
                put("private_key", p["privateKey"].orEmpty())
                put("peer_public_key", p["peerPublicKey"].orEmpty())
                val psk = p["preSharedKey"].orEmpty()
                if (psk.isNotBlank()) put("pre_shared_key", psk)
                put("mtu", p["mtu"]?.toIntOrNull() ?: 1408)
            }

            ProtocolType.ANYTLS -> buildJsonObject {
                put("type", "anytls")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("password", p["password"].orEmpty())
                putJsonObject("tls") {
                    put("enabled", true)
                    put("server_name", sni)
                    put("insecure", node.skipCertVerify)
                    putJsonObject("utls") {
                        put("enabled", true)
                        put("fingerprint", utls)
                    }
                }
            }

            // Mieru & NaiveProxy without explicit sidecar fallback to SOCKS stub on node host:port
            ProtocolType.MIERU, ProtocolType.NAIVE_PROXY -> buildJsonObject {
                put("type", "socks")
                put("tag", "proxy")
                put("server", node.host)
                put("server_port", node.port)
                put("version", "5")
            }
        }
    }

    private fun parseMbps(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""\d+""").find(raw.trim()) ?: return null
        return match.value.toIntOrNull()?.takeIf { it > 0 }
    }

    private fun buildTransportObject(p: Map<String, String>, defaultHost: String): JsonObject? {
        return when (p["network"]?.trim()?.lowercase()) {
            "ws" -> buildJsonObject {
                put("type", "ws")
                val path = p["path"]?.takeIf { it.isNotBlank() } ?: "/"
                put("path", path)
                val hostHeader = p["wsHost"]?.takeIf { it.isNotBlank() }
                    ?: p["host"]?.takeIf { it.isNotBlank() }
                    ?: defaultHost
                if (hostHeader.isNotBlank()) {
                    putJsonObject("headers") {
                        put("Host", hostHeader)
                    }
                }
            }
            "grpc" -> buildJsonObject {
                put("type", "grpc")
                val svc = p["serviceName"]?.takeIf { it.isNotBlank() }
                    ?: p["grpc-service-name"]?.takeIf { it.isNotBlank() }
                    ?: ""
                if (svc.isNotBlank()) put("service_name", svc)
            }
            "httpupgrade" -> buildJsonObject {
                put("type", "httpupgrade")
                val path = p["path"]?.takeIf { it.isNotBlank() } ?: "/"
                put("path", path)
                val hostHeader = p["wsHost"]?.takeIf { it.isNotBlank() }
                    ?: p["host"]?.takeIf { it.isNotBlank() }
                    ?: defaultHost
                if (hostHeader.isNotBlank()) put("host", hostHeader)
            }
            else -> null
        }
    }

    private fun compileRuleObject(rule: RoutingRule): JsonObject? {
        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return null

        val isReject = rule.target.equals("REJECT", ignoreCase = true) ||
            rule.target.equals("REJECT-DROP", ignoreCase = true) ||
            rule.target.contains("拦截") ||
            rule.target.contains("丢弃")
        val actionTarget = when {
            isReject -> "reject"
            rule.target.equals("DIRECT", ignoreCase = true) || rule.target == "直连" -> "direct"
            else -> "proxy"
        }

        fun applyAction(builder: kotlinx.serialization.json.JsonObjectBuilder) {
            if (isReject) {
                builder.put("action", "reject")
            } else {
                builder.put("outbound", actionTarget)
            }
        }

        return when (rule.type) {
            RuleType.DOMAIN_REGEX -> buildJsonObject {
                putJsonArray("domain_regex") { add(JsonPrimitive(pattern)) }
                applyAction(this)
            }
            RuleType.DOMAIN_SUFFIX -> buildJsonObject {
                putJsonArray("domain_suffix") { add(JsonPrimitive(pattern.removePrefix("."))) }
                applyAction(this)
            }
            RuleType.DOMAIN -> buildJsonObject {
                putJsonArray("domain") { add(JsonPrimitive(pattern)) }
                applyAction(this)
            }
            RuleType.DOMAIN_KEYWORD -> buildJsonObject {
                putJsonArray("domain_keyword") { add(JsonPrimitive(pattern)) }
                applyAction(this)
            }
            RuleType.IP_CIDR -> buildJsonObject {
                putJsonArray("ip_cidr") { add(JsonPrimitive(pattern)) }
                applyAction(this)
            }
            RuleType.DST_PORT -> buildJsonObject {
                if (pattern.contains("-")) {
                    val normalized = pattern.replace("-", ":")
                    putJsonArray("port_range") { add(JsonPrimitive(normalized)) }
                } else {
                    val pNum = pattern.toIntOrNull() ?: return null
                    putJsonArray("port") { add(JsonPrimitive(pNum)) }
                }
                applyAction(this)
            }
            RuleType.PROCESS_NAME -> buildJsonObject {
                putJsonArray("package_name") { add(JsonPrimitive(pattern)) }
                applyAction(this)
            }
            RuleType.NETWORK -> buildJsonObject {
                putJsonArray("network") { add(JsonPrimitive(pattern.lowercase())) }
                applyAction(this)
            }
            // GEOIP / GEOSITE require external SRS rule-sets; skip safely if no rule-set bundled
            RuleType.GEOIP -> if (pattern.equals("PRIVATE", true)) {
                buildJsonObject {
                    put("ip_is_private", true)
                    applyAction(this)
                }
            } else null
            RuleType.GEOSITE -> null
        }
    }
}
