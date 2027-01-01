package eu.w0x7ce.serein.data

import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

/**
 * Pure-Kotlin URI parser & share-link generator supporting:
 * `anytls://`, `mieru://`, `vless://`, `hysteria2://`, `hy2://`, `ss://`, `trojan://`, `naive://`.
 */
object UriNodeParser {

    fun parseUri(rawUri: String): Result<NodeConfig> = runCatching {
        val trimmed = rawUri.trim()
        require(trimmed.contains("://")) { "无效的节点链接格式" }
        val scheme = trimmed.substringBefore("://").lowercase()
        when (scheme) {
            "anytls" -> parseAnyTls(trimmed)
            "mieru" -> parseMieru(trimmed)
            "vless" -> parseVless(trimmed)
            "hysteria2", "hy2" -> parseHysteria2(trimmed)
            "ss" -> parseShadowsocks(trimmed)
            "trojan" -> parseTrojan(trimmed)
            "naive", "naive+https", "naive+quic" -> parseNaive(trimmed, scheme)
            else -> error("不支持的协议前缀: $scheme://")
        }
    }

    /**
     * Parses newline-separated URI lists, or a Base64-encoded subscription payload containing URI lines.
     */
    fun parseBatch(rawText: String): List<NodeConfig> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val expandedText = if (!trimmed.contains("://") && !trimmed.contains('\n')) {
            decodeBase64Flex(trimmed) ?: trimmed
        } else {
            trimmed
        }

        return expandedText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { parseUri(it).getOrNull() }
            .toList()
    }

    fun toShareUri(node: NodeConfig): String {
        val nameFragment = urlEncode(node.name)
        val hostPart = formatHost(node.host)

        return when (node.protocol) {
            ProtocolType.ANYTLS -> {
                val password = urlEncode(node.params["password"].orEmpty())
                val query = buildQuery(
                    "sni" to node.params["sni"],
                    "alpn" to node.params["alpn"],
                    "fp" to node.utlsFingerprint.takeIf { it.isNotBlank() },
                    "padding" to node.tlsPadding.takeIf { it.isNotBlank() },
                    "insecure" to if (node.skipCertVerify) "1" else null
                )
                "anytls://$password@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.MIERU -> {
                val user = urlEncode(node.params["username"].orEmpty())
                val pass = urlEncode(node.params["password"].orEmpty())
                val query = buildQuery(
                    "transport" to node.params["transport"],
                    "multiplexing" to node.params["multiplexing"],
                    "mtu" to node.params["mtu"]
                )
                "mieru://$user:$pass@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.VLESS_REALITY -> {
                val uuid = urlEncode(node.params["uuid"].orEmpty())
                val query = buildQuery(
                    "encryption" to "none",
                    "security" to "reality",
                    "flow" to node.params["flow"],
                    "sni" to node.params["sni"],
                    "fp" to node.utlsFingerprint.takeIf { it.isNotBlank() },
                    "pbk" to node.params["publicKey"],
                    "sid" to node.params["shortId"],
                    "type" to (node.params["network"] ?: "tcp")
                )
                "vless://$uuid@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.HYSTERIA2 -> {
                val password = urlEncode(node.params["password"].orEmpty())
                val query = buildQuery(
                    "sni" to node.params["sni"],
                    "obfs" to node.params["obfs"]?.takeIf { it != "none" },
                    "obfs-password" to node.params["obfsPassword"],
                    "insecure" to if (node.skipCertVerify) "1" else null
                )
                "hysteria2://$password@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.SHADOWSOCKS -> {
                val cipher = node.params["cipher"] ?: "2022-blake3-aes-128-gcm"
                val password = node.params["password"].orEmpty()
                val userInfo = Base64.getUrlEncoder().withoutPadding()
                    .encodeToString("$cipher:$password".toByteArray(StandardCharsets.UTF_8))
                val query = buildQuery(
                    "plugin" to node.params["plugin"]?.takeIf { it.isNotBlank() }?.let { plugin ->
                        val opts = node.params["pluginOpts"].orEmpty()
                        if (opts.isNotBlank()) "$plugin;$opts" else plugin
                    }
                )
                "ss://$userInfo@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.TROJAN -> {
                val password = urlEncode(node.params["password"].orEmpty())
                val query = buildQuery(
                    "sni" to node.params["sni"],
                    "alpn" to node.params["alpn"],
                    "fp" to node.utlsFingerprint.takeIf { it.isNotBlank() },
                    "type" to node.params["network"],
                    "allowInsecure" to if (node.skipCertVerify) "1" else null
                )
                "trojan://$password@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.NAIVE_PROXY -> {
                val user = urlEncode(node.params["username"].orEmpty())
                val pass = urlEncode(node.params["password"].orEmpty())
                val query = buildQuery(
                    "scheme" to (node.params["scheme"] ?: "https"),
                    "sni" to node.params["sni"],
                    "padding" to node.tlsPadding.takeIf { it.isNotBlank() }
                )
                "naive://$user:$pass@$hostPart:${node.port}$query#$nameFragment"
            }

            ProtocolType.WIREGUARD -> {
                val privKey = urlEncode(node.params["privateKey"].orEmpty())
                val query = buildQuery(
                    "publickey" to node.params["peerPublicKey"],
                    "address" to node.params["localAddress"],
                    "reserved" to node.params["reserved"],
                    "mtu" to node.params["mtu"]
                )
                "wireguard://$privKey@$hostPart:${node.port}$query#$nameFragment"
            }
        }
    }

    private fun parseAnyTls(raw: String): NodeConfig {
        val uri = parseStandardUri(raw)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val name = decodeFragment(uri.rawFragment) ?: "AnyTLS $host"
        val password = urlDecode(uri.rawUserInfo.orEmpty())

        return NodeConfig(
            id = newNodeId("anytls"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.ANYTLS,
            host = host,
            port = port,
            engineId = ProtocolType.ANYTLS.defaultEngineId,
            skipCertVerify = isTruthy(query["insecure"]) || isTruthy(query["allowInsecure"]),
            utlsFingerprint = query["fp"] ?: query["fingerprint"] ?: "chrome",
            tlsPadding = query["padding"] ?: "balanced",
            params = buildMap {
                if (password.isNotEmpty()) put("password", password)
                query["sni"]?.let { put("sni", it) }
                query["alpn"]?.let { put("alpn", it) }
                query["idleSessionCheckInterval"]?.let { put("idleSessionCheckInterval", it) }
                query["minIdleSession"]?.let { put("minIdleSession", it) }
            }
        )
    }

    private fun parseMieru(raw: String): NodeConfig {
        val uri = parseStandardUri(raw)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 8443
        val name = decodeFragment(uri.rawFragment) ?: "Mieru $host"
        val (user, pass) = splitUserPass(uri.rawUserInfo)

        return NodeConfig(
            id = newNodeId("mieru"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.MIERU,
            host = host,
            port = port,
            engineId = ProtocolType.MIERU.defaultEngineId,
            params = buildMap {
                if (user.isNotEmpty()) put("username", user)
                if (pass.isNotEmpty()) put("password", pass)
                put("transport", (query["transport"] ?: "TCP").uppercase())
                query["multiplexing"]?.let { put("multiplexing", it) }
                query["mtu"]?.let { put("mtu", it) }
            }
        )
    }

    private fun parseVless(raw: String): NodeConfig {
        val uri = parseStandardUri(raw)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val name = decodeFragment(uri.rawFragment) ?: "VLESS $host"
        val uuid = urlDecode(uri.rawUserInfo.orEmpty())
        require(uuid.isNotBlank()) { "VLESS 链接缺少 UUID" }

        return NodeConfig(
            id = newNodeId("vless"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.VLESS_REALITY,
            host = host,
            port = port,
            engineId = ProtocolType.VLESS_REALITY.defaultEngineId,
            skipCertVerify = isTruthy(query["allowInsecure"]) || isTruthy(query["insecure"]),
            utlsFingerprint = query["fp"] ?: "chrome",
            params = buildMap {
                put("uuid", uuid)
                query["flow"]?.let { put("flow", it) }
                query["sni"]?.let { put("sni", it) }
                (query["pbk"] ?: query["publicKey"])?.let { put("publicKey", it) }
                (query["sid"] ?: query["shortId"])?.let { put("shortId", it) }
                put("network", query["type"] ?: "tcp")
                query["security"]?.let { put("security", it) }
            }
        )
    }

    private fun parseHysteria2(raw: String): NodeConfig {
        val uri = parseStandardUri(raw)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val name = decodeFragment(uri.rawFragment) ?: "Hysteria2 $host"
        val password = urlDecode(uri.rawUserInfo.orEmpty())

        return NodeConfig(
            id = newNodeId("hy2"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.HYSTERIA2,
            host = host,
            port = port,
            engineId = ProtocolType.HYSTERIA2.defaultEngineId,
            skipCertVerify = isTruthy(query["insecure"]) || isTruthy(query["allowInsecure"]),
            params = buildMap {
                if (password.isNotEmpty()) put("password", password)
                query["sni"]?.let { put("sni", it) }
                query["obfs"]?.let { put("obfs", it) }
                query["obfs-password"]?.let { put("obfsPassword", it) }
                query["upmbps"]?.let { put("upMbps", it) }
                query["downmbps"]?.let { put("downMbps", it) }
            }
        )
    }

    private fun parseShadowsocks(raw: String): NodeConfig {
        val withoutScheme = raw.substringAfter("://")
        val fragmentIdx = withoutScheme.indexOf('#')
        val fragment = if (fragmentIdx >= 0) urlDecode(withoutScheme.substring(fragmentIdx + 1)) else null
        val beforeFragment = if (fragmentIdx >= 0) withoutScheme.substring(0, fragmentIdx) else withoutScheme

        val queryIdx = beforeFragment.indexOf('?')
        val queryStr = if (queryIdx >= 0) beforeFragment.substring(queryIdx + 1) else null
        val authority = if (queryIdx >= 0) beforeFragment.substring(0, queryIdx) else beforeFragment
        val query = parseQuery(queryStr)

        val cipher: String
        val password: String
        val host: String
        val port: Int

        if (authority.contains("@")) {
            // SIP002: ss://base64(method:password)@host:port
            val rawUserInfo = authority.substringBefore("@")
            val hostPort = authority.substringAfter("@")
            val decodedUserInfo = if (rawUserInfo.contains(":")) {
                urlDecode(rawUserInfo)
            } else {
                decodeBase64Flex(rawUserInfo) ?: urlDecode(rawUserInfo)
            }
            require(decodedUserInfo.contains(":")) { "Shadowsocks 认证信息格式错误" }
            cipher = decodedUserInfo.substringBefore(":")
            password = decodedUserInfo.substringAfter(":")
            val parsedHostPort = splitHostPort(hostPort)
            host = parsedHostPort.first
            port = parsedHostPort.second
        } else {
            // Legacy: ss://base64(method:password@host:port)
            val decoded = decodeBase64Flex(authority) ?: error("无法解码 Shadowsocks Base64 链接")
            require(decoded.contains("@")) { "Shadowsocks 链接缺少主机信息" }
            val userInfo = decoded.substringBeforeLast("@")
            val hostPort = decoded.substringAfterLast("@")
            cipher = userInfo.substringBefore(":")
            password = userInfo.substringAfter(":")
            val parsedHostPort = splitHostPort(hostPort)
            host = parsedHostPort.first
            port = parsedHostPort.second
        }

        val name = fragment?.takeIf { it.isNotBlank() } ?: "Shadowsocks $host"
        val pluginRaw = query["plugin"]
        val pluginName = pluginRaw?.substringBefore(";")
        val pluginOpts = pluginRaw?.substringAfter(";", "")

        return NodeConfig(
            id = newNodeId("ss"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.SHADOWSOCKS,
            host = host,
            port = port,
            engineId = ProtocolType.SHADOWSOCKS.defaultEngineId,
            params = buildMap {
                put("cipher", cipher)
                put("password", password)
                if (!pluginName.isNullOrBlank()) put("plugin", pluginName)
                if (!pluginOpts.isNullOrBlank()) put("pluginOpts", pluginOpts)
            }
        )
    }

    private fun parseTrojan(raw: String): NodeConfig {
        val uri = parseStandardUri(raw)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val name = decodeFragment(uri.rawFragment) ?: "Trojan $host"
        val password = urlDecode(uri.rawUserInfo.orEmpty())

        return NodeConfig(
            id = newNodeId("trojan"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.TROJAN,
            host = host,
            port = port,
            engineId = ProtocolType.TROJAN.defaultEngineId,
            skipCertVerify = isTruthy(query["allowInsecure"]) || isTruthy(query["insecure"]),
            utlsFingerprint = query["fp"] ?: "chrome",
            params = buildMap {
                if (password.isNotEmpty()) put("password", password)
                query["sni"]?.let { put("sni", it) }
                query["alpn"]?.let { put("alpn", it) }
                put("network", query["type"] ?: "tcp")
            }
        )
    }

    private fun parseNaive(raw: String, originalScheme: String): NodeConfig {
        val normalized = if (originalScheme.startsWith("naive+")) {
            "naive://" + raw.substringAfter("://")
        } else {
            raw
        }
        val uri = parseStandardUri(normalized)
        val query = parseQuery(uri.rawQuery)
        val host = requireHost(uri)
        val port = uri.port.takeIf { it in 1..65535 } ?: 443
        val name = decodeFragment(uri.rawFragment) ?: "NaiveProxy $host"
        val (user, pass) = splitUserPass(uri.rawUserInfo)
        val scheme = query["scheme"] ?: when (originalScheme) {
            "naive+quic" -> "quic"
            else -> "https"
        }

        return NodeConfig(
            id = newNodeId("naive"),
            countryCode = ClashYamlParser.inferCountryCode(name),
            name = name,
            protocol = ProtocolType.NAIVE_PROXY,
            host = host,
            port = port,
            engineId = ProtocolType.NAIVE_PROXY.defaultEngineId,
            tlsPadding = query["padding"] ?: "balanced",
            params = buildMap {
                if (user.isNotEmpty()) put("username", user)
                if (pass.isNotEmpty()) put("password", pass)
                put("scheme", scheme)
                query["sni"]?.let { put("sni", it) }
            }
        )
    }

    private fun parseStandardUri(raw: String): URI {
        // Encode spaces in fragment if any so java.net.URI parses cleanly
        val safe = raw.replace(" ", "%20")
        return URI(safe)
    }

    private fun requireHost(uri: URI): String {
        val host = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]")
        require(!host.isNullOrBlank()) { "节点链接缺少服务器地址" }
        return host
    }

    private fun splitHostPort(hostPort: String): Pair<String, Int> {
        val cleaned = hostPort.trim().removeSuffix("/")
        val host: String
        val portStr: String
        if (cleaned.startsWith("[")) {
            val endBracket = cleaned.indexOf(']')
            require(endBracket > 0) { "无效的 IPv6 地址格式" }
            host = cleaned.substring(1, endBracket)
            portStr = cleaned.substring(endBracket + 1).removePrefix(":")
        } else {
            val colonIdx = cleaned.lastIndexOf(':')
            require(colonIdx > 0) { "缺少端口号" }
            host = cleaned.substring(0, colonIdx)
            portStr = cleaned.substring(colonIdx + 1)
        }
        val port = portStr.toIntOrNull() ?: error("无效端口号: $portStr")
        require(port in 1..65535) { "端口超出范围: $port" }
        return host to port
    }

    private fun splitUserPass(rawUserInfo: String?): Pair<String, String> {
        if (rawUserInfo.isNullOrEmpty()) return "" to ""
        val decoded = urlDecode(rawUserInfo)
        return if (decoded.contains(":")) {
            decoded.substringBefore(":") to decoded.substringAfter(":")
        } else {
            decoded to ""
        }
    }

    private fun parseQuery(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return rawQuery.split("&")
            .mapNotNull { part ->
                if (part.isBlank()) return@mapNotNull null
                val eq = part.indexOf('=')
                if (eq < 0) {
                    urlDecode(part) to ""
                } else {
                    urlDecode(part.substring(0, eq)) to urlDecode(part.substring(eq + 1))
                }
            }
            .toMap()
    }

    private fun buildQuery(vararg pairs: Pair<String, String?>): String {
        val encoded = pairs
            .mapNotNull { (k, v) ->
                if (v.isNullOrBlank()) null else "${urlEncode(k)}=${urlEncode(v)}"
            }
        return if (encoded.isEmpty()) "" else "?" + encoded.joinToString("&")
    }

    private fun formatHost(host: String): String =
        if (host.contains(":") && !host.startsWith("[")) "[$host]" else host

    private fun decodeFragment(rawFragment: String?): String? =
        rawFragment?.takeIf { it.isNotBlank() }?.let { urlDecode(it) }

    private fun isTruthy(value: String?): Boolean =
        value.equals("1", ignoreCase = true) || value.equals("true", ignoreCase = true)

    private fun urlEncode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    private fun urlDecode(value: String): String =
        runCatching { URLDecoder.decode(value, StandardCharsets.UTF_8.name()) }.getOrDefault(value)

    private fun decodeBase64Flex(input: String): String? {
        val normalized = input.trim().replace('-', '+').replace('_', '/')
        val padLen = (4 - normalized.length % 4) % 4
        val padded = normalized + "=".repeat(padLen)
        return runCatching {
            String(Base64.getDecoder().decode(padded), StandardCharsets.UTF_8)
        }.getOrNull()
    }

    private fun newNodeId(prefix: String): String =
        "vault-$prefix-${UUID.randomUUID().toString().take(8)}"
}
