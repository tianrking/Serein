package eu.w0x7ce.serein

import eu.w0x7ce.serein.core.MieruConfigCompiler
import eu.w0x7ce.serein.core.SingBoxConfigCompiler
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinSettings
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigCompilersTest {

    @Test
    fun singBoxCompilerGeneratesValidJsonForSidecarAndRegexRules() {
        val node = NodeConfig(
            id = "n1",
            countryCode = "JP",
            name = "Tokyo AnyTLS",
            protocol = ProtocolType.ANYTLS,
            host = "jp.example.com",
            port = 443,
            params = mapOf("password" to "secret")
        )
        val rules = listOf(
            RoutingRule("r1", RuleType.DOMAIN_REGEX, """^(.+\.)?openai\.com$""", "AI"),
            RoutingRule("r2", RuleType.DOMAIN_SUFFIX, "weixin.qq.com", "DIRECT"),
            RoutingRule("r3", RuleType.IP_CIDR, "192.168.0.0/16", "DIRECT"),
            RoutingRule("r4", RuleType.DST_PORT, "8000-8999", "DIRECT"),
            RoutingRule("r5", RuleType.PROCESS_NAME, "com.tencent.mm", "DIRECT"),
            RoutingRule("r6", RuleType.NETWORK, "UDP", "REJECT")
        )
        val json = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(
                node = node,
                settings = SereinSettings(routingMode = RoutingMode.RULE, lanShare = true),
                rules = rules,
                mixedInboundPort = 10808,
                clashApiPort = 9099,
                sidecarSocksPort = 41234,
                includeTunInbound = false
            )
        )
        assertTrue(json.contains("\"type\":\"socks\""))
        assertTrue(json.contains("\"server_port\":41234"))
        assertTrue(json.contains("\"listen\":\"0.0.0.0\""))
        assertTrue(json.contains("\"domain_regex\""))
        assertTrue(json.contains("\"package_name\""))
        assertTrue(json.contains("\"port_range\""))
        assertTrue(json.contains("\"external_controller\":\"127.0.0.1:9099\""))
    }

    @Test
    fun singBoxCompilerGeneratesNativeRealityOutbound() {
        val node = NodeConfig(
            id = "n2",
            countryCode = "HK",
            name = "HK Reality",
            protocol = ProtocolType.VLESS_REALITY,
            host = "hk.example.com",
            port = 443,
            params = mapOf(
                "uuid" to "b831381d-6324-4d53-ad4f-8cda48b30811",
                "sni" to "www.apple.com",
                "publicKey" to "pubKey123",
                "shortId" to "abcd",
                "flow" to "xtls-rprx-vision"
            )
        )
        val json = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(
                node = node,
                settings = SereinSettings(),
                mixedInboundPort = 10808,
                clashApiPort = 9099
            )
        )
        assertTrue(json.contains("\"type\":\"vless\""))
        assertTrue(json.contains("\"reality\":{\"enabled\":true"))
        assertTrue(json.contains("\"flow\":\"xtls-rprx-vision\""))
    }

    @Test
    fun mieruCompilerGeneratesValidClientConfig() {
        val node = NodeConfig(
            id = "m1",
            countryCode = "US",
            name = "US Mieru",
            protocol = ProtocolType.MIERU,
            host = "us.example.com",
            port = 20122,
            params = mapOf(
                "username" to "alice",
                "password" to "pass123",
                "transport" to "TCP",
                "multiplexing" to "MULTIPLEXING_HIGH"
            )
        )
        val json = MieruConfigCompiler.compile(node = node, socks5Port = 41500, rpcPort = 41501)
        assertTrue(json.contains("\"activeProfile\":\"serein\""))
        assertTrue(json.contains("\"domainName\":\"us.example.com\""))
        assertTrue(json.contains("\"socks5Port\":41500"))
        assertTrue(json.contains("\"rpcPort\":41501"))
        assertTrue(json.contains("\"MULTIPLEXING_HIGH\""))
        assertTrue(json.contains("\"noCheckUpdate\":true"))
    }

    @Test
    fun singBoxCompilerHandlesWireGuardLocalAddressHysteriaMbpsAndWsTransport() {
        val wgNode = NodeConfig(
            id = "wg1",
            countryCode = "DE",
            name = "DE WG",
            protocol = ProtocolType.WIREGUARD,
            host = "de.example.com",
            port = 51820,
            params = mapOf(
                "localAddress" to "10.66.66.2/32",
                "privateKey" to "priv",
                "peerPublicKey" to "pub"
            )
        )
        val wgJson = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(node = wgNode, settings = SereinSettings())
        )
        assertTrue(wgJson.contains("\"local_address\":[\"10.66.66.2/32\"]"))

        val hy2Node = NodeConfig(
            id = "hy1",
            countryCode = "SG",
            name = "SG Hy2",
            protocol = ProtocolType.HYSTERIA2,
            host = "sg.example.com",
            port = 443,
            params = mapOf("password" to "pw", "up" to "50 Mbps", "down" to "100 Mbps")
        )
        val hy2Json = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(node = hy2Node, settings = SereinSettings())
        )
        assertTrue(hy2Json.contains("\"up_mbps\":50"))
        assertTrue(hy2Json.contains("\"down_mbps\":100"))

        val wsNode = NodeConfig(
            id = "ws1",
            countryCode = "US",
            name = "US WS",
            protocol = ProtocolType.VLESS_REALITY,
            host = "us.example.com",
            port = 443,
            params = mapOf(
                "uuid" to "11111111-2222-3333-4444-555555555555",
                "network" to "ws",
                "path" to "/serein",
                "wsHost" to "cdn.example.com"
            )
        )
        val wsJson = SingBoxConfigCompiler.compile(
            SingBoxConfigCompiler.CompileOptions(node = wsNode, settings = SereinSettings())
        )
        assertTrue(wsJson.contains("\"transport\":{\"type\":\"ws\",\"path\":\"/serein\",\"headers\":{\"Host\":\"cdn.example.com\"}}"))
    }
}
