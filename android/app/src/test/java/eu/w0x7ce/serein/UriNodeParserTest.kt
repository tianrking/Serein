package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.UriNodeParser
import eu.w0x7ce.serein.model.ProtocolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class UriNodeParserTest {

    @Test
    fun parsesAndRoundTripsAllSupportedSchemes() {
        val uris = listOf(
            "anytls://mySecretPass@jp.example.com:443?sni=edge.example.com&fp=chrome&padding=aggressive&insecure=1#Tokyo%20AnyTLS" to ProtocolType.ANYTLS,
            "mieru://alice:secret123@sg.example.com:8443?transport=UDP&multiplexing=MULTIPLEXING_HIGH&mtu=1380#SG%20Mieru" to ProtocolType.MIERU,
            "vless://11111111-2222-3333-4444-555555555555@us.example.com:443?encryption=none&security=reality&flow=xtls-rprx-vision&sni=www.apple.com&fp=safari&pbk=PublicKeyXYZ&sid=a1b2c3#US%20Reality" to ProtocolType.VLESS_REALITY,
            "hysteria2://hy2pass@de.example.com:443?sni=cdn.example.com&obfs=salamander&obfs-password=obfsKey#DE%20Hy2" to ProtocolType.HYSTERIA2,
            "hy2://hy2pass2@hk.example.com:8443?sni=hk.example.com#HK%20Hy2" to ProtocolType.HYSTERIA2,
            "trojan://trojanPass@uk.example.com:443?sni=uk.example.com&alpn=h2#UK%20Trojan" to ProtocolType.TROJAN,
            "naive://nuser:npass@fr.example.com:443?scheme=https&sni=fr.example.com&padding=balanced#FR%20Naive" to ProtocolType.NAIVE_PROXY
        )

        for ((uri, expectedProtocol) in uris) {
            val parsed = UriNodeParser.parseUri(uri).getOrThrow()
            assertEquals("Failed for URI: $uri", expectedProtocol, parsed.protocol)

            val regenerated = UriNodeParser.toShareUri(parsed)
            val reparsed = UriNodeParser.parseUri(regenerated).getOrThrow()
            assertEquals(parsed.protocol, reparsed.protocol)
            assertEquals(parsed.host, reparsed.host)
            assertEquals(parsed.port, reparsed.port)
            assertEquals(parsed.name, reparsed.name)
        }
    }

    @Test
    fun parsesSip002AndLegacyShadowsocksUris() {
        val sip002Creds = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("2022-blake3-aes-128-gcm:key123".toByteArray(StandardCharsets.UTF_8))
        val sip002Uri = "ss://$sip002Creds@ss1.example.com:8388#JP%20SS2022"
        val node1 = UriNodeParser.parseUri(sip002Uri).getOrThrow()
        assertEquals(ProtocolType.SHADOWSOCKS, node1.protocol)
        assertEquals("2022-blake3-aes-128-gcm", node1.params["cipher"])
        assertEquals("key123", node1.params["password"])
        assertEquals("ss1.example.com", node1.host)
        assertEquals(8388, node1.port)
        assertEquals("JP", node1.countryCode)

        val legacyPayload = Base64.getEncoder()
            .encodeToString("aes-256-gcm:oldpass@ss2.example.com:9000".toByteArray(StandardCharsets.UTF_8))
        val legacyUri = "ss://$legacyPayload#SG%20Legacy"
        val node2 = UriNodeParser.parseUri(legacyUri).getOrThrow()
        assertEquals("aes-256-gcm", node2.params["cipher"])
        assertEquals("oldpass", node2.params["password"])
        assertEquals("ss2.example.com", node2.host)
        assertEquals(9000, node2.port)
    }

    @Test
    fun parseBatchSupportsBase64EncodedSubscriptionLists() {
        val plainList = """
            anytls://p1@a.example.com:443#JP-1
            hy2://p2@b.example.com:443#SG-2
        """.trimIndent()
        val encoded = Base64.getEncoder().encodeToString(plainList.toByteArray(StandardCharsets.UTF_8))

        val nodes = UriNodeParser.parseBatch(encoded)
        assertEquals(2, nodes.size)
        assertEquals(ProtocolType.ANYTLS, nodes[0].protocol)
        assertEquals(ProtocolType.HYSTERIA2, nodes[1].protocol)
    }

    @Test
    fun rejectsUnknownSchemeCleanly() {
        val result = UriNodeParser.parseUri("ftp://example.com:21")
        assertTrue(result.isFailure)
    }
}
