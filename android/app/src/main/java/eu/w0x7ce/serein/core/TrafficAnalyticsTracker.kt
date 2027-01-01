package eu.w0x7ce.serein.core

import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.SiteTrafficStat
import java.util.Locale

data class TelemetrySummary(
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    val peakRxBytesPerSec: Long,
    val peakTxBytesPerSec: Long,
    val coreMemoryBytes: Long,
    val activeConnections: List<LiveConnection>,
    val capturedFlows: List<LiveConnection>,
    val siteStats: List<SiteTrafficStat>,
    val totalRequestsCaptured: Int
)

/**
 * Pure-Kotlin real-time traffic analytics and flow capture aggregator.
 * Computes global & per-flow speeds, peak throughput, per-website traffic rankings,
 * and preserves completed requests for inspection and one-tap rule creation.
 */
class TrafficAnalyticsTracker(
    private val maxCapturedFlows: Int = 250,
    private val maxSiteStats: Int = 60
) {
    private data class MutableSiteStats(
        val domain: String,
        var downloadBytes: Long = 0L,
        var uploadBytes: Long = 0L,
        var rxBytesPerSec: Long = 0L,
        var txBytesPerSec: Long = 0L,
        var peakRxBytesPerSec: Long = 0L,
        var requestCount: Int = 0,
        var activeCount: Int = 0,
        var primaryRoute: String = "proxy",
        var lastSeenMs: Long = 0L
    )

    private var lastSampleMs: Long = 0L
    private var lastGlobalDown: Long = 0L
    private var lastGlobalUp: Long = 0L
    private var peakRxBytesPerSec: Long = 0L
    private var peakTxBytesPerSec: Long = 0L
    private var totalRequestsCaptured: Int = 0
    private var lastMemoryBytes: Long = 0L

    private val seenFlowIds = HashSet<String>()
    private val capturedFlows = LinkedHashMap<String, LiveConnection>()
    private val siteStats = LinkedHashMap<String, MutableSiteStats>()

    @Synchronized
    fun reset(nowMs: Long = System.currentTimeMillis()) {
        lastSampleMs = nowMs
        lastGlobalDown = 0L
        lastGlobalUp = 0L
        peakRxBytesPerSec = 0L
        peakTxBytesPerSec = 0L
        totalRequestsCaptured = 0
        lastMemoryBytes = 0L
        seenFlowIds.clear()
        capturedFlows.clear()
        siteStats.clear()
    }

    @Synchronized
    fun clear() {
        peakRxBytesPerSec = 0L
        peakTxBytesPerSec = 0L
        totalRequestsCaptured = 0
        seenFlowIds.clear()
        capturedFlows.clear()
        siteStats.clear()
    }

    @Synchronized
    fun ingest(
        snapshot: ClashConnectionsSnapshot,
        nowMs: Long,
        captureEnabled: Boolean = true
    ): TelemetrySummary {
        val elapsedMs = if (lastSampleMs > 0L) (nowMs - lastSampleMs).coerceAtLeast(200L) else 1000L
        val elapsedSec = elapsedMs / 1000.0

        val globalDeltaDown = (snapshot.downloadTotal - lastGlobalDown).coerceAtLeast(0L)
        val globalDeltaUp = (snapshot.uploadTotal - lastGlobalUp).coerceAtLeast(0L)
        val rxRate = (globalDeltaDown / elapsedSec).toLong()
        val txRate = (globalDeltaUp / elapsedSec).toLong()

        lastSampleMs = nowMs
        lastGlobalDown = snapshot.downloadTotal
        lastGlobalUp = snapshot.uploadTotal
        lastMemoryBytes = snapshot.memoryBytes

        if (rxRate > peakRxBytesPerSec) peakRxBytesPerSec = rxRate
        if (txRate > peakTxBytesPerSec) peakTxBytesPerSec = txRate

        val activeIds = HashSet<String>(snapshot.connections.size)
        val liveConnectionsOut = ArrayList<LiveConnection>(snapshot.connections.size)

        if (captureEnabled) {
            siteStats.values.forEach { site ->
                site.rxBytesPerSec = 0L
                site.txBytesPerSec = 0L
                site.activeCount = 0
            }

            snapshot.connections.forEach { incoming ->
                activeIds.add(incoming.id)
                val previous = capturedFlows[incoming.id]
                val prevDown = previous?.downloadBytes ?: 0L
                val prevUp = previous?.uploadBytes ?: 0L
                val deltaDown = (incoming.downloadBytes - prevDown).coerceAtLeast(0L)
                val deltaUp = (incoming.uploadBytes - prevUp).coerceAtLeast(0L)
                val flowRxRate = if (previous != null) (deltaDown / elapsedSec).toLong() else (incoming.downloadBytes / elapsedSec).toLong()
                val flowTxRate = if (previous != null) (deltaUp / elapsedSec).toLong() else (incoming.uploadBytes / elapsedSec).toLong()

                val updatedFlow = incoming.copy(
                    rxBytesPerSec = flowRxRate,
                    txBytesPerSec = flowTxRate,
                    bytesLabel = ClashApiTelemetryClient.formatCompactBytes(incoming.downloadBytes + incoming.uploadBytes),
                    timestampMs = nowMs,
                    isActive = true
                )
                capturedFlows[incoming.id] = updatedFlow
                liveConnectionsOut.add(updatedFlow)

                val domain = cleanDomainKey(incoming)
                val site = siteStats.getOrPut(domain) { MutableSiteStats(domain = domain) }
                if (seenFlowIds.add(incoming.id)) {
                    site.requestCount++
                    totalRequestsCaptured++
                }
                site.downloadBytes += deltaDown
                site.uploadBytes += deltaUp
                site.rxBytesPerSec += flowRxRate
                site.txBytesPerSec += flowTxRate
                site.activeCount++
                site.primaryRoute = incoming.target
                site.lastSeenMs = nowMs
            }

            siteStats.values.forEach { site ->
                if (site.rxBytesPerSec > site.peakRxBytesPerSec) {
                    site.peakRxBytesPerSec = site.rxBytesPerSec
                }
            }

            // Mark flows no longer present in the live snapshot as completed while preserving details.
            capturedFlows.entries.forEach { entry ->
                val flow = entry.value
                if (flow.isActive && entry.key !in activeIds) {
                    entry.setValue(
                        flow.copy(
                            isActive = false,
                            rxBytesPerSec = 0L,
                            txBytesPerSec = 0L
                        )
                    )
                }
            }

            evictExcessFlows()
        } else {
            liveConnectionsOut.addAll(snapshot.connections)
        }

        val sortedFlows = capturedFlows.values
            .sortedWith(compareByDescending<LiveConnection> { it.isActive }.thenByDescending { it.timestampMs })

        val sortedSites = siteStats.values
            .sortedWith(compareByDescending<MutableSiteStats> { it.downloadBytes + it.uploadBytes }.thenByDescending { it.requestCount })
            .take(maxSiteStats)
            .map { s ->
                SiteTrafficStat(
                    domain = s.domain,
                    downloadBytes = s.downloadBytes,
                    uploadBytes = s.uploadBytes,
                    rxBytesPerSec = s.rxBytesPerSec,
                    txBytesPerSec = s.txBytesPerSec,
                    peakRxBytesPerSec = s.peakRxBytesPerSec,
                    requestCount = s.requestCount,
                    activeCount = s.activeCount,
                    primaryRoute = s.primaryRoute,
                    lastSeenMs = s.lastSeenMs
                )
            }

        return TelemetrySummary(
            rxBytesPerSec = rxRate,
            txBytesPerSec = txRate,
            totalRxBytes = snapshot.downloadTotal,
            totalTxBytes = snapshot.uploadTotal,
            peakRxBytesPerSec = peakRxBytesPerSec,
            peakTxBytesPerSec = peakTxBytesPerSec,
            coreMemoryBytes = lastMemoryBytes,
            activeConnections = liveConnectionsOut.sortedByDescending { it.rxBytesPerSec + it.txBytesPerSec },
            capturedFlows = sortedFlows,
            siteStats = sortedSites,
            totalRequestsCaptured = totalRequestsCaptured
        )
    }

    private fun evictExcessFlows() {
        if (capturedFlows.size <= maxCapturedFlows) return
        val iter = capturedFlows.entries.iterator()
        while (capturedFlows.size > maxCapturedFlows && iter.hasNext()) {
            val entry = iter.next()
            if (!entry.value.isActive) {
                iter.remove()
            }
        }
        val fallbackIter = capturedFlows.entries.iterator()
        while (capturedFlows.size > maxCapturedFlows && fallbackIter.hasNext()) {
            fallbackIter.next()
            fallbackIter.remove()
        }
    }

    private fun cleanDomainKey(connection: LiveConnection): String {
        val raw = connection.host.trim()
        val withoutPort = if (raw.startsWith("[")) {
            raw.substringAfter("[").substringBefore("]")
        } else {
            raw.substringBefore(":")
        }
        return withoutPort.ifBlank { connection.destinationIp }.ifBlank { "unknown" }.lowercase(Locale.US)
    }
}
