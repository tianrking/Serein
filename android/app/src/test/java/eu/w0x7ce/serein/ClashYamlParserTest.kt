package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.ClashYamlParser
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.YamlProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashYamlParserTest {

    private val sampleYaml = """
        # Sample Clash / Mihomo profile with mixed block and flow syntax
        proxies:
          - name: "🇯🇵 Tokyo Reality"
            type: vless
            server: jp.example.com
            port: 443
            uuid: 11111111-2222-3333-4444-555555555555
            flow: xtls-rprx-vision
            client-fingerprint: safari
          - { name: "🇸🇬 SG AnyTLS", type: anytls, server: sg.example.com, port: 8443, password: "secret", skip-cert-verify: true }
          - { name: "🇺🇸 US Hysteria2", type: hysteria2, server: us.example.com, port: 443, password: "hy2" }

        proxy-groups:
          - name: "Proxy"
            type: select
            proxies:
              - "🇯🇵 Tokyo Reality"
              - "🇸🇬 SG AnyTLS"
              - "🇺🇸 US Hysteria2"
          - { name: "AI", type: select, proxies: ["🇺🇸 US Hysteria2", "🇯🇵 Tokyo Reality"] }

        rules:
          - DOMAIN-REGEX,^(.+\.)?(openai|claude)\.com$,AI
          - IP-CIDR,192.168.0.0/16,DIRECT,no-resolve
          - DOMAIN-SUFFIX,github.com,Proxy
          - MATCH,Proxy
    """.trimIndent()

    @Test
    fun parsesBlockAndFlowStyleProxiesGroupsAndRules() {
        val parsed = ClashYamlParser.parse(sampleYaml, profileIdPrefix = "p1")

        assertEquals(3, parsed.nodes.size)
        assertEquals("🇯🇵 Tokyo Reality", parsed.nodes[0].name)
        assertEquals(ProtocolType.VLESS_REALITY, parsed.nodes[0].protocol)
        assertEquals("JP", parsed.nodes[0].countryCode)
        assertEquals("safari", parsed.nodes[0].utlsFingerprint)

        assertEquals("🇸🇬 SG AnyTLS", parsed.nodes[1].name)
        assertEquals(ProtocolType.ANYTLS, parsed.nodes[1].protocol)
        assertEquals(8443, parsed.nodes[1].port)
        assertTrue(parsed.nodes[1].skipCertVerify)

        assertEquals(ProtocolType.HYSTERIA2, parsed.nodes[2].protocol)

        assertEquals(2, parsed.groups.size)
        assertEquals("Proxy", parsed.groups[0].label)
        assertEquals(3, parsed.groups[0].candidateNodeIds.size)
        assertEquals("AI", parsed.groups[1].label)
        assertEquals(2, parsed.groups[1].candidateNodeIds.size)

        // MATCH is excluded from explicit rule list
        assertEquals(3, parsed.rules.size)
        assertEquals(RuleType.DOMAIN_REGEX, parsed.rules[0].type)
        assertEquals("AI", parsed.rules[0].target)
        assertEquals(RuleType.IP_CIDR, parsed.rules[1].type)
        assertTrue(parsed.rules[1].noResolve)
    }

    @Test
    fun validateYamlHandlesValidAndInvalidInputsWithoutCrashing() {
        val valid = ClashYamlParser.validateYaml(sampleYaml)
        assertTrue(valid.isValid)
        assertEquals(3, valid.proxyCount)
        assertEquals(2, valid.groupCount)
        assertEquals(3, valid.ruleCount)

        val empty = ClashYamlParser.validateYaml("   ")
        assertFalse(empty.isValid)
        assertNotNull(empty.error)

        val garbage = ClashYamlParser.validateYaml("{{not: [valid: yaml:::")
        assertFalse(garbage.isValid)
        assertNotNull(garbage.error)
    }

    @Test
    fun mergeRefreshPreservesOverlayRulesInjectedVaultNodesAndSelectedNode() {
        val initialParsed = ClashYamlParser.parse(sampleYaml, profileIdPrefix = "prof-a")
        val injectedVaultId = "vault-mieru-1"
        val customOverlay = RoutingRule(
            id = "ovl-1",
            type = RuleType.DOMAIN_REGEX,
            pattern = "^corp\\.internal$",
            target = "DIRECT",
            isGlobal = false,
            priorityTop = true
        )

        val existingProfile = YamlProfile(
            id = "prof-a",
            type = ProfileType.YAML,
            name = "Profile A",
            groups = initialParsed.groups.mapIndexed { idx, group ->
                if (idx == 0) {
                    group.copy(
                        selectedNodeId = injectedVaultId,
                        candidateNodeIds = listOf(injectedVaultId) + group.candidateNodeIds
                    )
                } else {
                    group
                }
            },
            nodes = initialParsed.nodes,
            injectedVaultIds = listOf(injectedVaultId),
            overlayRules = listOf(customOverlay),
            yamlSource = sampleYaml
        )

        val refreshedYaml = """
            proxies:
              - { name: "🇭🇰 HK New", type: trojan, server: hk.example.com, port: 443, password: "pw" }
              - { name: "🇯🇵 Tokyo Reality", type: vless, server: jp2.example.com, port: 443, uuid: "abc" }
            proxy-groups:
              - { name: "Proxy", type: select, proxies: ["🇭🇰 HK New", "🇯🇵 Tokyo Reality"] }
            rules:
              - DOMAIN-SUFFIX,example.org,Proxy
        """.trimIndent()

        val merged = ClashYamlParser.mergeRefresh(existingProfile, refreshedYaml, updatedLabel = "刚刚刷新")

        // Updated nodes from fresh subscription
        assertEquals(2, merged.nodes.size)
        assertEquals("🇭🇰 HK New", merged.nodes[0].name)

        // Overlay rules & injected Vault IDs are strictly preserved
        assertEquals(listOf(customOverlay), merged.overlayRules)
        assertEquals(listOf(injectedVaultId), merged.injectedVaultIds)

        // Previously selected injected Vault node stays selected & in candidates
        val proxyGroup = merged.groups.first { it.label == "Proxy" }
        assertEquals(injectedVaultId, proxyGroup.selectedNodeId)
        assertTrue(proxyGroup.candidateNodeIds.contains(injectedVaultId))
    }

    @Test
    fun parseBlockStyleNestedRealityAndWsOpts() {
        val yaml = """
            proxies:
              - name: "JP Reality Nested"
                type: vless
                server: jp.example.com
                port: 443
                uuid: 11111111-2222-3333-4444-555555555555
                servername: www.apple.com
                reality-opts:
                  public-key: pbk_nested_123
                  short-id: ab12cd34
              - name: "US WS Node"
                type: vless
                server: us.example.com
                port: 443
                uuid: 22222222-2222-3333-4444-555555555555
                network: ws
                ws-opts:
                  path: /serein-ws
                  headers:
                    Host: cdn.example.com
        """.trimIndent()

        val parsed = ClashYamlParser.parse(yaml, profileIdPrefix = "nested")
        assertEquals(2, parsed.nodes.size)

        val reality = parsed.nodes[0]
        assertEquals("www.apple.com", reality.params["sni"])
        assertEquals("pbk_nested_123", reality.params["publicKey"])
        assertEquals("ab12cd34", reality.params["shortId"])

        val wsNode = parsed.nodes[1]
        assertEquals("/serein-ws", wsNode.params["path"])
        assertEquals("cdn.example.com", wsNode.params["wsHost"])
    }
}
