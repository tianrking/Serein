package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.RuleEvalInput
import eu.w0x7ce.serein.data.RuleEvaluator
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEvaluatorTest {

    @Test
    fun domainRegexMatchesCaseInsensitivelyAndValidatesSyntax() {
        assertTrue(RuleEvaluator.validateRegex("""^(.+\.)?(openai|claude)\.com$""").isValid)
        assertFalse(RuleEvaluator.validateRegex("[unclosed-group").isValid)
        assertFalse(RuleEvaluator.validateRegex("   ").isValid)

        val rules = listOf(
            RoutingRule(
                id = "r1",
                type = RuleType.DOMAIN_REGEX,
                pattern = """^(.+\.)?(openai|claude)\.com$""",
                target = "AI Services"
            )
        )

        val hit = RuleEvaluator.evaluate(RuleEvalInput(host = "API.OpenAI.com"), rules)
        assertTrue(hit.matched)
        assertEquals("AI Services", hit.target)
        assertEquals("r1", hit.matchedRule?.id)

        val miss = RuleEvaluator.evaluate(RuleEvalInput(host = "openai.com.evil.org"), rules)
        assertFalse(miss.matched)
        assertEquals("PROXY", miss.target)
    }

    @Test
    fun ipv4CidrBitmaskMatchingHandlesByteAndNonByteBoundaries() {
        // Non-byte-aligned /22: 103.4.96.0 .. 103.4.99.255
        assertTrue(RuleEvaluator.matchesIpv4Cidr("103.4.96.1", "103.4.96.0/22"))
        assertTrue(RuleEvaluator.matchesIpv4Cidr("103.4.99.254", "103.4.96.0/22"))
        assertFalse(RuleEvaluator.matchesIpv4Cidr("103.4.100.1", "103.4.96.0/22"))

        // /30 subnet: 172.19.0.0 .. 172.19.0.3
        assertTrue(RuleEvaluator.matchesIpv4Cidr("172.19.0.2", "172.19.0.0/30"))
        assertFalse(RuleEvaluator.matchesIpv4Cidr("172.19.0.4", "172.19.0.0/30"))

        // Invalid IP / CIDR never crashes
        assertFalse(RuleEvaluator.matchesIpv4Cidr("999.1.1.1", "10.0.0.0/8"))
        assertFalse(RuleEvaluator.matchesIpv4Cidr("10.0.0.1", "10.0.0.0/33"))

        val rules = listOf(
            RoutingRule(
                id = "cidr-lan",
                type = RuleType.IP_CIDR,
                pattern = "192.168.0.0/16",
                target = "DIRECT",
                noResolve = true
            )
        )
        val result = RuleEvaluator.evaluate(RuleEvalInput(ip = "192.168.42.10"), rules)
        assertTrue(result.matched)
        assertEquals("DIRECT", result.target)
    }

    @Test
    fun layeredPriorityAndMultiYamlOverlayIsolationWorkStrictly() {
        val profileAOverlay = listOf(
            RoutingRule(
                id = "a-top",
                type = RuleType.DOMAIN_SUFFIX,
                pattern = "example.com",
                target = "ProfileA-Custom",
                isGlobal = false,
                priorityTop = true
            )
        )
        val profileBOverlay = emptyList<RoutingRule>()

        val globalRules = listOf(
            RoutingRule(
                id = "g-top",
                type = RuleType.DOMAIN_SUFFIX,
                pattern = "example.com",
                target = "Global-Target",
                isGlobal = true,
                priorityTop = true
            )
        )

        val baseRules = listOf(
            RoutingRule(
                id = "base-1",
                type = RuleType.DOMAIN_SUFFIX,
                pattern = "example.com",
                target = "YAML-Base",
                isGlobal = false,
                priorityTop = false
            )
        )

        // Profile A's top Overlay wins over Global top and YAML base
        val resA = RuleEvaluator.evaluateWithLayers(
            input = RuleEvalInput(host = "api.example.com"),
            profileOverlayRules = profileAOverlay,
            globalRules = globalRules,
            profileBaseRules = baseRules
        )
        assertEquals("ProfileA-Custom", resA.target)
        assertEquals("a-top", resA.matchedRule?.id)

        // Profile B is isolated from Profile A's Overlay, so it hits Global top rule
        val resB = RuleEvaluator.evaluateWithLayers(
            input = RuleEvalInput(host = "api.example.com"),
            profileOverlayRules = profileBOverlay,
            globalRules = globalRules,
            profileBaseRules = baseRules
        )
        assertEquals("Global-Target", resB.target)
        assertEquals("g-top", resB.matchedRule?.id)
    }

    @Test
    fun supportsPortRangesProcessNameNetworkGeoSiteAndRoutingModes() {
        val rules = listOf(
            RoutingRule("disabled", RuleType.DOMAIN, "blocked.test", "REJECT", enabled = false),
            RoutingRule("port", RuleType.DST_PORT, "8000-8080,9443", "DirectPort"),
            RoutingRule("proc", RuleType.PROCESS_NAME, "curl", "DevProxy"),
            RoutingRule("net", RuleType.NETWORK, "udp", "UdpFast"),
            RoutingRule("geo", RuleType.GEOSITE, "GITHUB", "GitProxy")
        )

        // Disabled rule is skipped
        val disabledRes = RuleEvaluator.evaluate(RuleEvalInput(host = "blocked.test", dstPort = 443), rules)
        assertFalse(disabledRes.matched)

        // Port range
        assertEquals("DirectPort", RuleEvaluator.evaluate(RuleEvalInput(dstPort = 8050), rules).target)
        assertEquals("DirectPort", RuleEvaluator.evaluate(RuleEvalInput(dstPort = 9443), rules).target)

        // Process name
        assertEquals("DevProxy", RuleEvaluator.evaluate(RuleEvalInput(dstPort = 443, processName = "curl"), rules).target)

        // Network
        assertEquals("UdpFast", RuleEvaluator.evaluate(RuleEvalInput(dstPort = 443, network = "UDP"), rules).target)

        // GeoSite
        val geoRes = RuleEvaluator.evaluate(RuleEvalInput(host = "raw.githubusercontent.com", dstPort = 443), rules)
        assertNotNull(geoRes.matchedRule)
        assertEquals("GitProxy", geoRes.target)

        // RoutingMode GLOBAL & DIRECT bypass rule table
        assertEquals(
            "DIRECT",
            RuleEvaluator.evaluate(RuleEvalInput(host = "github.com"), rules, RoutingMode.DIRECT).target
        )
        assertEquals(
            "PROXY",
            RuleEvaluator.evaluate(RuleEvalInput(ip = "192.168.1.1"), rules, RoutingMode.GLOBAL, defaultTarget = "PROXY").target
        )
    }
}
