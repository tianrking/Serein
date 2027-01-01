package eu.w0x7ce.serein

import eu.w0x7ce.serein.data.NodeGeoIpResolver
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NodeGeoIpResolverTest {

    @Test
    fun parsesIpWhoIsAndCountryIsResponses() {
        val ipWhoRaw = """
            {
              "ip": "34.3.96.109",
              "success": true,
              "country_code": "US",
              "city": "The Dalles"
            }
        """.trimIndent()
        val parsed = NodeGeoIpResolver.parseIpWhoIsJson(ipWhoRaw, "34.3.96.109")
        assertNotNull(parsed)
        assertEquals("US", parsed!!.countryCode)
        assertEquals("The Dalles, US", parsed.regionLabel)
        assertEquals("34.3.96.109", parsed.ip)

        val failedWho = """{"success":false,"message":"reserved range"}"""
        assertNull(NodeGeoIpResolver.parseIpWhoIsJson(failedWho, "127.0.0.1"))

        val countryIsRaw = """{"ip":"1.1.1.1","country":"UK"}"""
        val fallback = NodeGeoIpResolver.parseCountryIsJson(countryIsRaw, "1.1.1.1")
        assertNotNull(fallback)
        assertEquals("GB", fallback!!.countryCode)
        assertEquals("GB", fallback.regionLabel)
    }

    @Test
    fun nodeConfigDefaultsToAutoGeoDetection() {
        val node = NodeConfig(
            id = "n1",
            name = "GCP-HY2",
            protocol = ProtocolType.HYSTERIA2,
            host = "gcp.w0x7ce.eu",
            port = 443
        )
        assertEquals("UN", node.countryCode)
        assertFalse(node.countryManualOverride)
        assertEquals("", node.resolvedIp)
        assertEquals("", node.regionLabel)
    }
}
