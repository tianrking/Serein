package eu.w0x7ce.serein

import eu.w0x7ce.serein.core.ClashApiTelemetryClient
import eu.w0x7ce.serein.core.ResolvedAppOwner
import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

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

    @Test
    fun extractsRootDomainsAndComputesAppRouteProtocolDimensionsAndExport() {
        assertEquals("googleapis.com", TrafficAnalyticsTracker.extractRootDomain("play-fe.googleapis.com"))
        assertEquals("example.co.uk", TrafficAnalyticsTracker.extractRootDomain("a.b.example.co.uk"))
        assertEquals("example.com.cn", TrafficAnalyticsTracker.extractRootDomain("api.example.com.cn"))
        assertEquals("1.1.1.1", TrafficAnalyticsTracker.extractRootDomain("1.1.1.1"))

        val tracker = TrafficAnalyticsTracker()
        tracker.reset(nowMs = 1_000L)
        val raw = """
            {
              "downloadTotal": 160000,
              "uploadTotal": 12000,
              "memory": 12000000,
              "connections": [
                {
                  "id": "f1",
                  "upload": 4000,
                  "download": 80000,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "sourcePort": "50001", "destinationIP": "142.250.1.1", "destinationPort": "443", "host": "play-fe.googleapis.com"}
                },
                {
                  "id": "f2",
                  "upload": 2000,
                  "download": 40000,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "sourcePort": "50002", "destinationIP": "142.250.1.2", "destinationPort": "443", "host": "android.googleapis.com"}
                },
                {
                  "id": "f3",
                  "upload": 1000,
                  "download": 30000,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["direct"],
                  "rule": "domain_suffix",
                  "rulePayload": ".cn",
                  "metadata": {"network": "tcp", "sourcePort": "50003", "destinationIP": "114.114.114.114", "destinationPort": "80", "host": "static.example.cn"}
                },
                {
                  "id": "f4",
                  "upload": 500,
                  "download": 500,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["proxy"],
                  "rule": "hijack-dns",
                  "metadata": {"network": "udp", "sourcePort": "50004", "destinationIP": "1.1.1.1", "destinationPort": "53", "host": "1.1.1.1"}
                }
              ]
            }
        """.trimIndent()
        val snap = ClashApiTelemetryClient.parseConnectionsJson(raw, nowMs = 3_000L)
        val summary = tracker.ingest(
            snapshot = snap,
            nowMs = 3_000L,
            appOwnerLookup = { conn ->
                when (conn.sourcePort) {
                    50001, 50002 -> ResolvedAppOwner(10100, "Google Play", "com.android.vending")
                    50003 -> ResolvedAppOwner(10200, "Chrome", "com.android.chrome")
                    else -> null
                }
            }
        )

        // Root site aggregation merges play-fe + android under googleapis.com
        assertEquals("googleapis.com", summary.rootSiteStats.first().domain)
        assertEquals(2, summary.rootSiteStats.first().requestCount)

        // App attribution groups flows by packageName and collects topDomains
        assertEquals(2, summary.appStats.size)
        val playApp = summary.appStats.first()
        assertEquals("com.android.vending", playApp.packageName)
        assertEquals("Google Play", playApp.appName)
        assertEquals(2, playApp.requestCount)
        assertEquals(2, playApp.topDomains.size)

        // Route split contains PROXY & DIRECT
        assertEquals("PROXY", summary.routeBreakdown.first().route)
        assertTrue(summary.routeBreakdown.any { it.route == "DIRECT" })

        // Protocol split classifies HTTPS, HTTP, DNS
        val protoLabels = summary.protocolBreakdown.map { it.label }.toSet()
        assertTrue("HTTPS" in protoLabels)
        assertTrue("HTTP" in protoLabels)
        assertTrue("DNS" in protoLabels)

        // Export JSON contains key sections
        val jsonReport = TrafficAnalyticsTracker.exportReportJson(
            nodeName = "Test-Node",
            totalRxBytes = summary.totalRxBytes,
            totalTxBytes = summary.totalTxBytes,
            peakRxBytesPerSec = summary.peakRxBytesPerSec,
            avgRxBytesPerSec = summary.avgRxBytesPerSec,
            routeBreakdown = summary.routeBreakdown,
            protocolBreakdown = summary.protocolBreakdown,
            rootSites = summary.rootSiteStats,
            apps = summary.appStats,
            flows = summary.capturedFlows
        )
        assertTrue(jsonReport.contains("\"topApps\""))
        assertTrue(jsonReport.contains("\"com.android.vending\""))
        assertTrue(jsonReport.contains("\"googleapis.com\""))
    }

    @Test
    fun detectsTrackersSlowFlowsInsightsAndExportsCsvAndFlowJson() {
        assertTrue(TrafficAnalyticsTracker.isLikelyTrackerHost("firebaselogging-pa.googleapis.com:443"))
        assertTrue(TrafficAnalyticsTracker.isLikelyTrackerHost("ads.example.com"))
        assertFalse(TrafficAnalyticsTracker.isLikelyTrackerHost("www.google.com:443"))

        val tracker = TrafficAnalyticsTracker()
        tracker.reset(nowMs = 1_000L)
        val raw = """
            {
              "downloadTotal": 10000,
              "uploadTotal": 2000,
              "memory": 9000000,
              "connections": [
                {
                  "id": "t1",
                  "upload": 500,
                  "download": 1000,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "sourcePort": "60001", "destinationIP": "1.2.3.4", "destinationPort": "443", "host": "app-measurement.com"}
                },
                {
                  "id": "s1",
                  "upload": 500,
                  "download": 0,
                  "start": "2027-01-01T08:00:00Z",
                  "chains": ["proxy"],
                  "rule": "final",
                  "metadata": {"network": "tcp", "sourcePort": "60002", "destinationIP": "5.6.7.8", "destinationPort": "443", "host": "slow.example.com"}
                }
              ]
            }
        """.trimIndent()
        val snap = ClashApiTelemetryClient.parseConnectionsJson(raw, nowMs = Instant.parse("2027-01-01T08:00:08Z").toEpochMilli())
        val summary = tracker.ingest(
            snapshot = snap,
            nowMs = Instant.parse("2027-01-01T08:00:08Z").toEpochMilli(),
            appOwnerLookup = { ResolvedAppOwner(10100, "DemoApp", "com.example.demo") }
        )

        assertEquals(1, summary.insights.trackerFlowCount)
        assertEquals(2, summary.insights.slowFlowCount)
        assertEquals("DemoApp", summary.insights.topAppName)
        assertEquals(100, summary.insights.topAppSharePercent)

        val csv = TrafficAnalyticsTracker.exportReportCsv(summary.capturedFlows)
        assertTrue(csv.startsWith("timestamp,app,package,host,dest_ip,port,protocol,route,rule,download_bytes,upload_bytes,duration_ms,avg_bps,status"))
        assertTrue(csv.contains("app-measurement.com:443"))
        assertTrue(csv.contains("DemoApp"))

        val singleJson = TrafficAnalyticsTracker.exportSingleFlowJson(summary.capturedFlows.first { it.id == "t1" })
        assertTrue(singleJson.contains("\"tracker\":true"))
        assertTrue(singleJson.contains("\"com.example.demo\""))
    }
}
