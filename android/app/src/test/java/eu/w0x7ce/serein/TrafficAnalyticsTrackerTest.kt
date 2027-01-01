package eu.w0x7ce.serein

import eu.w0x7ce.serein.core.ClashApiTelemetryClient
import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficAnalyticsTrackerTest {

    @Test
    fun parsesRealClashApiConnectionsPayload() {
        val raw = """
            {
              "downloadTotal": 7114989,
              "uploadTotal": 628769,
              "memory": 21102592,
              "connections": [
                {
                  "id": "conn-1",
                  "upload": 1793,
                  "download": 6312,
                  "start": "2027-01-01T08:41:06.841303726Z",
                  "chains": ["proxy"],
                  "rule": "final",
                  "rulePayload": "",
                  "metadata": {
                    "network": "tcp",
                    "type": "mixed/mixed-in",
                    "sourceIP": "127.0.0.1",
                    "destinationIP": "172.217.118.4",
                    "sourcePort": "59336",
                    "destinationPort": "443",
                    "host": "play.googleapis.com",
                    "dnsMode": "normal",
                    "processPath": ""
                  }
                }
              ]
            }
        """.trimIndent()

        val snap = ClashApiTelemetryClient.parseConnectionsJson(raw, nowMs = 10_000L)
        assertEquals(7114989L, snap.downloadTotal)
        assertEquals(628769L, snap.uploadTotal)
        assertEquals(21102592L, snap.memoryBytes)
        assertEquals(1, snap.connections.size)

        val flow = snap.connections.first()
        assertEquals("conn-1", flow.id)
        assertEquals("play.googleapis.com:443", flow.host)
        assertEquals("172.217.118.4", flow.destinationIp)
        assertEquals("443", flow.port)
        assertEquals("TCP", flow.protocol)
        assertEquals("proxy", flow.target)
        assertEquals("final", flow.rule)
        assertEquals(6312L, flow.downloadBytes)
        assertEquals(1793L, flow.uploadBytes)
        assertTrue(flow.isActive)
    }

    @Test
    fun aggregatesPerSiteStatsTracksPeaksAndPreservesClosedFlows() {
        val tracker = TrafficAnalyticsTracker()
        tracker.reset(nowMs = 1_000L)

        val rawTick1 = """
            {
              "downloadTotal": 150000,
              "uploadTotal": 20000,
              "memory": 14000000,
              "connections": [
                {
                  "id": "g1",
                  "upload": 5000,
                  "download": 100000,
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "destinationIP": "142.250.1.1", "destinationPort": "443", "host": "www.google.com"}
                },
                {
                  "id": "c1",
                  "upload": 1000,
                  "download": 50000,
                  "chains": ["direct"],
                  "rule": "domain_suffix",
                  "rulePayload": ".cn",
                  "metadata": {"network": "tcp", "destinationIP": "114.114.114.114", "destinationPort": "443", "host": "example.cn"}
                }
              ]
            }
        """.trimIndent()
        val s1 = tracker.ingest(ClashApiTelemetryClient.parseConnectionsJson(rawTick1, 2_000L), nowMs = 2_000L)
        assertEquals(150000L, s1.rxBytesPerSec)
        assertEquals(20000L, s1.txBytesPerSec)
        assertEquals(150000L, s1.peakRxBytesPerSec)
        assertEquals(2, s1.siteStats.size)
        assertEquals("www.google.com", s1.siteStats[0].domain)
        assertEquals(2, s1.totalRequestsCaptured)

        // Tick 2: g1 downloads more, c1 closes.
        val rawTick2 = """
            {
              "downloadTotal": 350000,
              "uploadTotal": 30000,
              "memory": 15000000,
              "connections": [
                {
                  "id": "g1",
                  "upload": 15000,
                  "download": 300000,
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "destinationIP": "142.250.1.1", "destinationPort": "443", "host": "www.google.com"}
                }
              ]
            }
        """.trimIndent()
        val s2 = tracker.ingest(ClashApiTelemetryClient.parseConnectionsJson(rawTick2, 3_000L), nowMs = 3_000L)
        assertEquals(200000L, s2.rxBytesPerSec)
        assertEquals(200000L, s2.peakRxBytesPerSec)
        assertEquals(1, s2.activeConnections.size)
        assertEquals(2, s2.capturedFlows.size)

        val closed = s2.capturedFlows.first { it.id == "c1" }
        assertFalse(closed.isActive)
        assertEquals(0L, closed.rxBytesPerSec)
        assertEquals(50000L, closed.downloadBytes)

        val googleSite = s2.siteStats.first { it.domain == "www.google.com" }
        assertEquals(300000L, googleSite.downloadBytes)
        assertEquals(200000L, googleSite.rxBytesPerSec)
        assertEquals(200000L, googleSite.peakRxBytesPerSec)

        // Pause capture: global throughput still updates, capturedFlows unchanged.
        val rawTick3 = """
            {
              "downloadTotal": 400000,
              "uploadTotal": 35000,
              "memory": 15000000,
              "connections": []
            }
        """.trimIndent()
        val s3 = tracker.ingest(ClashApiTelemetryClient.parseConnectionsJson(rawTick3, 4_000L), nowMs = 4_000L, captureEnabled = false)
        assertEquals(50000L, s3.rxBytesPerSec)
        assertEquals(2, s3.capturedFlows.size)

        tracker.clear()
        val s4 = tracker.ingest(ClashApiTelemetryClient.parseConnectionsJson(rawTick3, 5_000L), nowMs = 5_000L, captureEnabled = true)
        assertEquals(0, s4.capturedFlows.size)
        assertEquals(0, s4.siteStats.size)
        assertEquals(0L, s4.rxBytesPerSec)
    }
}
