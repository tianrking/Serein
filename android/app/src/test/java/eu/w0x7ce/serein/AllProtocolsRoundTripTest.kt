package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.ClashYamlParser
import eu.w0x7ce.serein.data.RuleEvalInput
import eu.w0x7ce.serein.data.RuleEvaluator
import eu.w0x7ce.serein.data.SubscriptionFetcher
import eu.w0x7ce.serein.data.UriNodeParser
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolSchemaCatalog
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.YamlProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AllProtocolsRoundTripTest {

    @Test
    fun allEightProtocolsHaveValidSchemasAndShareUris() {
        val sampleNodes = listOf(
            NodeConfig(
                id = "t-anytls", countryCode = "JP", name = "Tokyo AnyTLS",
                protocol = ProtocolType.ANYTLS, host = "jp.example.com", port = 443,
                params = mapOf("password" to "pass-anytls", "sni" to "cdn.example.com")
            ),
            NodeConfig(
                id = "t-mieru", countryCode = "US", name = "US Mieru",
                protocol = ProtocolType.MIERU, host = "us.example.com", port = 20122,
                params = mapOf("username" to "u1", "password" to "p1", "transport" to "TCP")
            ),
            NodeConfig(
                id = "t-vless", countryCode = "HK", name = "HK VLESS",
                protocol = ProtocolType.VLESS_REALITY, host = "hk.example.com", port = 443,
                params = mapOf("uuid" to "b831381d-6324-4d53-ad4f-8cda48b30811", "sni" to "www.apple.com", "publicKey" to "pub123")
            ),
            NodeConfig(
                id = "t-hy2", countryCode = "SG", name = "SG Hy2",
                protocol = ProtocolType.HYSTERIA2, host = "sg.example.com", port = 8443,
                params = mapOf("password" to "hy2pass", "sni" to "sg.example.com")
            ),
            NodeConfig(
                id = "t-naive", countryCode = "GB", name = "UK Naive",
                protocol = ProtocolType.NAIVE_PROXY, host = "uk.example.com", port = 443,
                params = mapOf("username" to "nu", "password" to "np")
            ),
            NodeConfig(
                id = "t-ss", countryCode = "DE", name = "DE SS",
                protocol = ProtocolType.SHADOWSOCKS, host = "de.example.com", port = 8388,
                params = mapOf("cipher" to "2022-blake3-aes-128-gcm", "password" to "sssecret")
            ),
            NodeConfig(
                id = "t-trojan", countryCode = "TW", name = "TW Trojan",
                protocol = ProtocolType.TROJAN, host = "tw.example.com", port = 443,
                params = mapOf("password" to "trojanpass", "sni" to "tw.example.com")
            ),
            NodeConfig(
                id = "t-wg", countryCode = "NL", name = "NL WireGuard",
                protocol = ProtocolType.WIREGUARD, host = "nl.example.com", port = 51820,
                params = mapOf("privateKey" to "priv", "peerPublicKey" to "pub", "address" to "10.0.0.2/32")
            )
        )

        assertEquals(ProtocolType.entries.size, sampleNodes.size)

        sampleNodes.forEach { node ->
            val schema = ProtocolSchemaCatalog.schemaFor(node.protocol)
            assertTrue("Schema fields missing for ${node.protocol}", schema.fields.isNotEmpty())
            val uri = UriNodeParser.toShareUri(node)
            assertTrue("Share URI must contain scheme separator for ${node.protocol}: $uri", uri.contains("://"))
            if (node.protocol != ProtocolType.WIREGUARD) {
                val parsed = UriNodeParser.parseUri(uri)
                assertTrue("URI parse failed for ${node.protocol}: $uri -> ${parsed.exceptionOrNull()}", parsed.isSuccess)
                assertEquals(node.protocol, parsed.getOrThrow().protocol)
                assertEquals(node.host, parsed.getOrThrow().host)
                assertEquals(node.port, parsed.getOrThrow().port)
            }
        }
    }

    @Test
    fun fullMultiProtocolClashYamlPreservesOverlayAndRegexOnRefresh() {
        val yaml = """
            mode: rule
            proxies:
              - name: "JP AnyTLS"
                type: anytls
                server: jp.example.com
                port: 443
                password: secret
              - name: "US Mieru"
                type: mieru
                server: us.example.com
                port: 20122
                username: u1
                password: p1
              - name: "HK VLESS"
                type: vless
                server: hk.example.com
                port: 443
                uuid: b831381d-6324-4d53-ad4f-8cda48b30811
              - name: "SG Hy2"
                type: hysteria2
                server: sg.example.com
                port: 8443
                password: hy2
              - name: "DE SS"
                type: ss
                server: de.example.com
                port: 8388
                cipher: aes-256-gcm
                password: pass
              - name: "TW Trojan"
                type: trojan
                server: tw.example.com
                port: 443
                password: tpass
            proxy-groups:
              - name: "Proxy"
                type: select
                proxies: ["JP AnyTLS", "HK VLESS", "SG Hy2"]
              - name: "AI"
                type: select
                proxies: ["US Mieru", "JP AnyTLS"]
            rules:
              - DOMAIN-SUFFIX,github.com,Proxy
              - GEOIP,CN,DIRECT
              - MATCH,Proxy
        """.trimIndent()

        val parsed = ClashYamlParser.parse(yaml, "multi")
        assertEquals(6, parsed.nodes.size)
        assertEquals(2, parsed.groups.size)

        val customOverlayRule = RoutingRule(
            id = "ovl-ai-regex",
            type = RuleType.DOMAIN_REGEX,
            pattern = """^(.+\.)?(openai|chatgpt|claude)\.(com|ai)$""",
            target = "AI",
            enabled = true,
            isGlobal = false,
            priorityTop = true
        )
        val existing = YamlProfile(
            id = "prof-1",
            type = ProfileType.YAML,
            name = "Multi.yaml",
            groups = parsed.groups,
            nodes = parsed.nodes,
            injectedVaultIds = listOf("vault-custom-1"),
            overlayRules = listOf(customOverlayRule),
            yamlSource = yaml
        )

        val refreshed = ClashYamlParser.mergeRefresh(existing, yaml)
        assertEquals(listOf("vault-custom-1"), refreshed.injectedVaultIds)
        assertEquals(1, refreshed.overlayRules.size)

        val eval = RuleEvaluator.evaluateWithLayers(
            input = RuleEvalInput(host = "api.claude.ai"),
            profileOverlayRules = refreshed.overlayRules,
            globalRules = emptyList(),
            profileBaseRules = parsed.rules
        )
        assertTrue(eval.matched)
        assertEquals("AI", eval.target)
    }

    @Test
    fun subscriptionHeadersParseUsageAndTitleCorrectly() {
        val futureExpire = (System.currentTimeMillis() / 1000L) + 10L * 86_400L
        val usage = SubscriptionFetcher.parseSubscriptionUserInfo(
            "upload=1073741824; download=2147483648; total=10737418240; expire=$futureExpire"
        )
        assertNotNull(usage)
        assertEquals(3.0, usage!!.usedGb!!, 0.01)
        assertEquals(10.0, usage.totalGb!!, 0.01)
        assertTrue(usage.resetDays!! in 9..10)

        val title = SubscriptionFetcher.parseProfileTitle(null, "attachment; filename*=UTF-8''CloudNet%20Pro.yaml")
        assertEquals("CloudNet Pro.yaml", title)
    }
}
