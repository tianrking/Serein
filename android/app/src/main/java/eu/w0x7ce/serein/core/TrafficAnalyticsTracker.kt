package eu.w0x7ce.serein.core

import eu.w0x7ce.serein.model.AppTrafficStat
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.ProtocolBreakdownStat
import eu.w0x7ce.serein.model.RouteBreakdownStat
import eu.w0x7ce.serein.model.SiteTrafficStat
import eu.w0x7ce.serein.model.TrafficInsights
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class TelemetrySummary(
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val avgRxBytesPerSec: Long,
    val totalRxBytes: Long,
    val totalTxBytes: Long,
    val peakRxBytesPerSec: Long,
    val peakTxBytesPerSec: Long,
    val coreMemoryBytes: Long,
    val activeConnections: List<LiveConnection>,
    val capturedFlows: List<LiveConnection>,
    val siteStats: List<SiteTrafficStat>,
    val rootSiteStats: List<SiteTrafficStat>,
    val appStats: List<AppTrafficStat>,
    val routeBreakdown: List<RouteBreakdownStat>,
    val protocolBreakdown: List<ProtocolBreakdownStat>,
    val totalRequestsCaptured: Int,
    val insights: TrafficInsights = TrafficInsights()
)

/**
 * Pure-Kotlin multi-dimensional real-time traffic analytics and flow capture aggregator.
 * Computes global & per-flow speeds, peak/avg throughput, exact & root-domain website stats,
 * Android per-App usage rankings, route split (`PROXY`/`DIRECT`/`REJECT`), protocol/port split,
 * and structured JSON report exports.
 */
class TrafficAnalyticsTracker(
    private val maxCapturedFlows: Int = 250,
    private val maxSiteStats: Int = 80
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

    private data class MutableAppStats(
        val packageName: String,
        var appName: String,
        var downloadBytes: Long = 0L,
        var uploadBytes: Long = 0L,
        var rxBytesPerSec: Long = 0L,
        var txBytesPerSec: Long = 0L,
        var peakRxBytesPerSec: Long = 0L,
        var requestCount: Int = 0,
        var activeCount: Int = 0,
        var lastSeenMs: Long = 0L,
        val domainBytes: HashMap<String, Long> = HashMap()
    )

    private data class MutableRouteStats(
        val route: String,
        var downloadBytes: Long = 0L,
        var uploadBytes: Long = 0L,
        var requestCount: Int = 0
    )

    private data class MutableProtocolStats(
        val label: String,
        var totalBytes: Long = 0L,
        var requestCount: Int = 0
    )

    private var sessionStartedMs: Long = 0L
    private var lastSampleMs: Long = 0L
    private var lastGlobalDown: Long = 0L
    private var lastGlobalUp: Long = 0L
    private var peakRxBytesPerSec: Long = 0L
    private var peakTxBytesPerSec: Long = 0L
    private var totalRequestsCaptured: Int = 0
    private var lastMemoryBytes: Long = 0L

    private val seenFlowIds = HashSet<String>()
    private val flowOwners = HashMap<String, ResolvedAppOwner>()
    private val capturedFlows = LinkedHashMap<String, LiveConnection>()
    private val siteStats = LinkedHashMap<String, MutableSiteStats>()
    private val rootSiteStats = LinkedHashMap<String, MutableSiteStats>()
    private val appStats = LinkedHashMap<String, MutableAppStats>()
    private val routeStats = LinkedHashMap<String, MutableRouteStats>()
    private val protocolStats = LinkedHashMap<String, MutableProtocolStats>()

    @Synchronized
    fun reset(nowMs: Long = System.currentTimeMillis()) {
        sessionStartedMs = nowMs
        lastSampleMs = nowMs
        lastGlobalDown = 0L
        lastGlobalUp = 0L
        peakRxBytesPerSec = 0L
        peakTxBytesPerSec = 0L
        totalRequestsCaptured = 0
        lastMemoryBytes = 0L
        seenFlowIds.clear()
        flowOwners.clear()
        capturedFlows.clear()
        siteStats.clear()
        rootSiteStats.clear()
        appStats.clear()
        routeStats.clear()
        protocolStats.clear()
    }

    @Synchronized
    fun clear() {
        peakRxBytesPerSec = 0L
        peakTxBytesPerSec = 0L
        totalRequestsCaptured = 0
        seenFlowIds.clear()
        flowOwners.clear()
        capturedFlows.clear()
        siteStats.clear()
        rootSiteStats.clear()
        appStats.clear()
        routeStats.clear()
        protocolStats.clear()
    }

    @Synchronized
    fun ingest(
        snapshot: ClashConnectionsSnapshot,
        nowMs: Long,
        captureEnabled: Boolean = true,
        appOwnerLookup: (LiveConnection) -> ResolvedAppOwner? = { null }
    ): TelemetrySummary {
        if (sessionStartedMs == 0L) sessionStartedMs = nowMs
        val elapsedMs = if (lastSampleMs > 0L) (nowMs - lastSampleMs).coerceAtLeast(200L) else 1000L
        val elapsedSec = elapsedMs / 1000.0
        val sessionElapsedSec = ((nowMs - sessionStartedMs).coerceAtLeast(1000L)) / 1000.0

        val globalDeltaDown = (snapshot.downloadTotal - lastGlobalDown).coerceAtLeast(0L)
        val globalDeltaUp = (snapshot.uploadTotal - lastGlobalUp).coerceAtLeast(0L)
        val rxRate = (globalDeltaDown / elapsedSec).toLong()
        val txRate = (globalDeltaUp / elapsedSec).toLong()
        val avgRxRate = (snapshot.downloadTotal / sessionElapsedSec).toLong()

        lastSampleMs = nowMs
        lastGlobalDown = snapshot.downloadTotal
        lastGlobalUp = snapshot.uploadTotal
        lastMemoryBytes = snapshot.memoryBytes

        if (rxRate > peakRxBytesPerSec) peakRxBytesPerSec = rxRate
        if (txRate > peakTxBytesPerSec) peakTxBytesPerSec = txRate

        val activeIds = HashSet<String>(snapshot.connections.size)
        val liveConnectionsOut = ArrayList<LiveConnection>(snapshot.connections.size)

        if (captureEnabled) {
            siteStats.values.forEach { it.rxBytesPerSec = 0L; it.txBytesPerSec = 0L; it.activeCount = 0 }
            rootSiteStats.values.forEach { it.rxBytesPerSec = 0L; it.txBytesPerSec = 0L; it.activeCount = 0 }
            appStats.values.forEach { it.rxBytesPerSec = 0L; it.txBytesPerSec = 0L; it.activeCount = 0 }

            snapshot.connections.forEach { incoming ->
                activeIds.add(incoming.id)
                val previous = capturedFlows[incoming.id]
                val prevDown = previous?.downloadBytes ?: 0L
                val prevUp = previous?.uploadBytes ?: 0L
                val deltaDown = (incoming.downloadBytes - prevDown).coerceAtLeast(0L)
                val deltaUp = (incoming.uploadBytes - prevUp).coerceAtLeast(0L)
                val flowRxRate = if (previous != null) (deltaDown / elapsedSec).toLong() else (incoming.downloadBytes / elapsedSec).toLong()
                val flowTxRate = if (previous != null) (deltaUp / elapsedSec).toLong() else (incoming.uploadBytes / elapsedSec).toLong()

                val cachedOwner = flowOwners[incoming.id] ?: appOwnerLookup(incoming)?.also {
                    flowOwners[incoming.id] = it
                }
                val resolvedAppName = cachedOwner?.appName ?: previous?.appName?.takeIf { previous.packageName.isNotBlank() } ?: incoming.appName
                val resolvedPackage = cachedOwner?.packageName ?: previous?.packageName.orEmpty()

                val updatedFlow = incoming.copy(
                    appName = resolvedAppName,
                    packageName = resolvedPackage,
                    rxBytesPerSec = flowRxRate,
                    txBytesPerSec = flowTxRate,
                    bytesLabel = ClashApiTelemetryClient.formatCompactBytes(incoming.downloadBytes + incoming.uploadBytes),
                    timestampMs = nowMs,
                    isActive = true,
                    durationMs = (nowMs - incoming.startedAtMs).coerceAtLeast(0L)
                )
                capturedFlows[incoming.id] = updatedFlow
                liveConnectionsOut.add(updatedFlow)

                val isNewFlow = seenFlowIds.add(incoming.id)
                if (isNewFlow) totalRequestsCaptured++

                val domain = cleanDomainKey(incoming)
                val rootDomain = extractRootDomain(domain)

                updateSiteBucket(siteStats, domain, incoming.target, deltaDown, deltaUp, flowRxRate, flowTxRate, isNewFlow, nowMs)
                updateSiteBucket(rootSiteStats, rootDomain, incoming.target, deltaDown, deltaUp, flowRxRate, flowTxRate, isNewFlow, nowMs)

                val appKey = resolvedPackage.ifBlank { "" }
                if (appKey.isNotEmpty()) {
                    val app = appStats.getOrPut(appKey) {
                        MutableAppStats(packageName = appKey, appName = resolvedAppName)
                    }
                    app.appName = resolvedAppName
                    if (isNewFlow) app.requestCount++
                    app.downloadBytes += deltaDown
                    app.uploadBytes += deltaUp
                    app.rxBytesPerSec += flowRxRate
                    app.txBytesPerSec += flowTxRate
                    app.activeCount++
                    app.lastSeenMs = nowMs
                    if (domain != "unknown") {
                        app.domainBytes[domain] = (app.domainBytes[domain] ?: 0L) + deltaDown + deltaUp
                    }
                }

                val routeKey = normalizeRouteKey(incoming.target)
                val routeBucket = routeStats.getOrPut(routeKey) { MutableRouteStats(route = routeKey) }
                if (isNewFlow) routeBucket.requestCount++
                routeBucket.downloadBytes += deltaDown
                routeBucket.uploadBytes += deltaUp

                val protoKey = classifyProtocolLabel(incoming)
                val protoBucket = protocolStats.getOrPut(protoKey) { MutableProtocolStats(label = protoKey) }
                if (isNewFlow) protoBucket.requestCount++
                protoBucket.totalBytes += (deltaDown + deltaUp)
            }

            siteStats.values.forEach { if (it.rxBytesPerSec > it.peakRxBytesPerSec) it.peakRxBytesPerSec = it.rxBytesPerSec }
            rootSiteStats.values.forEach { if (it.rxBytesPerSec > it.peakRxBytesPerSec) it.peakRxBytesPerSec = it.rxBytesPerSec }
            appStats.values.forEach { if (it.rxBytesPerSec > it.peakRxBytesPerSec) it.peakRxBytesPerSec = it.rxBytesPerSec }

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
        val sortedRootSites = toSortedSiteStats(rootSiteStats)
        val sortedApps = appStats.values
            .sortedWith(compareByDescending<MutableAppStats> { it.downloadBytes + it.uploadBytes }.thenByDescending { it.requestCount })
            .take(40)
            .map { a ->
                AppTrafficStat(
                    packageName = a.packageName,
                    appName = a.appName,
                    downloadBytes = a.downloadBytes,
                    uploadBytes = a.uploadBytes,
                    rxBytesPerSec = a.rxBytesPerSec,
                    txBytesPerSec = a.txBytesPerSec,
                    peakRxBytesPerSec = a.peakRxBytesPerSec,
                    requestCount = a.requestCount,
                    activeCount = a.activeCount,
                    topDomains = a.domainBytes.entries
                        .sortedByDescending { it.value }
                        .take(3)
                        .map { it.key },
                    lastSeenMs = a.lastSeenMs
                )
            }

        val totalCapturedBytes = sortedFlows.sumOf { it.downloadBytes + it.uploadBytes }.coerceAtLeast(1L)
        val slowFlowCount = sortedFlows.count { isSlowOrStalledFlow(it) }
        val trackerFlows = sortedFlows.filter { isLikelyTrackerHost(it.host) }
        val topApp = sortedApps.firstOrNull()
        val topSite = sortedRootSites.firstOrNull()
        val insights = TrafficInsights(
            slowFlowCount = slowFlowCount,
            trackerFlowCount = trackerFlows.size,
            trackerBytes = trackerFlows.sumOf { it.downloadBytes + it.uploadBytes },
            topAppName = topApp?.appName.orEmpty(),
            topAppPackage = topApp?.packageName.orEmpty(),
            topAppBytes = topApp?.totalBytes ?: 0L,
            topAppSharePercent = if (topApp != null) ((topApp.totalBytes * 100L) / totalCapturedBytes).toInt().coerceIn(0, 100) else 0,
            topSiteDomain = topSite?.domain.orEmpty(),
            topSiteBytes = topSite?.totalBytes ?: 0L,
            topSiteSharePercent = if (topSite != null) ((topSite.totalBytes * 100L) / totalCapturedBytes).toInt().coerceIn(0, 100) else 0
        )

        return TelemetrySummary(
            rxBytesPerSec = rxRate,
            txBytesPerSec = txRate,
            avgRxBytesPerSec = avgRxRate,
            totalRxBytes = snapshot.downloadTotal,
            totalTxBytes = snapshot.uploadTotal,
            peakRxBytesPerSec = peakRxBytesPerSec,
            peakTxBytesPerSec = peakTxBytesPerSec,
            coreMemoryBytes = lastMemoryBytes,
            activeConnections = liveConnectionsOut.sortedByDescending { it.rxBytesPerSec + it.txBytesPerSec },
            capturedFlows = sortedFlows,
            siteStats = toSortedSiteStats(siteStats),
            rootSiteStats = sortedRootSites,
            appStats = sortedApps,
            routeBreakdown = routeStats.values
                .sortedByDescending { it.downloadBytes + it.uploadBytes }
                .map { RouteBreakdownStat(it.route, it.downloadBytes, it.uploadBytes, it.requestCount) },
            protocolBreakdown = protocolStats.values
                .sortedByDescending { it.totalBytes }
                .map { ProtocolBreakdownStat(it.label, it.totalBytes, it.requestCount) },
            totalRequestsCaptured = totalRequestsCaptured,
            insights = insights
        )
    }

    private fun updateSiteBucket(
        map: MutableMap<String, MutableSiteStats>,
        key: String,
        route: String,
        deltaDown: Long,
        deltaUp: Long,
        flowRxRate: Long,
        flowTxRate: Long,
        isNewFlow: Boolean,
        nowMs: Long
    ) {
        val bucket = map.getOrPut(key) { MutableSiteStats(domain = key) }
        if (isNewFlow) bucket.requestCount++
        bucket.downloadBytes += deltaDown
        bucket.uploadBytes += deltaUp
        bucket.rxBytesPerSec += flowRxRate
        bucket.txBytesPerSec += flowTxRate
        bucket.activeCount++
        bucket.primaryRoute = route
        bucket.lastSeenMs = nowMs
    }

    private fun toSortedSiteStats(map: Map<String, MutableSiteStats>): List<SiteTrafficStat> =
        map.values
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

    private fun evictExcessFlows() {
        if (capturedFlows.size <= maxCapturedFlows) return
        val iter = capturedFlows.entries.iterator()
        while (capturedFlows.size > maxCapturedFlows && iter.hasNext()) {
            val entry = iter.next()
            if (!entry.value.isActive) {
                flowOwners.remove(entry.key)
                iter.remove()
            }
        }
        val fallbackIter = capturedFlows.entries.iterator()
        while (capturedFlows.size > maxCapturedFlows && fallbackIter.hasNext()) {
            val entry = fallbackIter.next()
            flowOwners.remove(entry.key)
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

    companion object {
        private val MULTI_PART_TLDS = setOf(
            "co.uk", "org.uk", "ac.uk", "gov.uk",
            "com.cn", "net.cn", "org.cn", "gov.cn", "edu.cn",
            "com.hk", "edu.hk", "gov.hk",
            "co.jp", "ne.jp", "or.jp",
            "com.tw", "org.tw",
            "com.au", "com.sg", "com.br"
        )

        private val IPV4_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")
        private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
        private val TIME_MS_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")
        private val prettyJson = Json { prettyPrint = true }
        private val TRACKER_SUBSTRINGS = listOf(
            "doubleclick",
            "googlesyndication",
            "googleadservices",
            "google-analytics",
            "app-measurement",
            "crashlytics",
            "firebaselogging",
            "firebase-settings",
            "adservice",
            "telemetry",
            "metrics",
            "tracker",
            "umeng",
            "bugly",
            "adjust.com",
            "appsflyer",
            "branch.io",
            "mixpanel",
            "amplitude",
            "sentry.io",
            "segment.io"
        )
        private val TRACKER_PREFIXES = listOf("ads.", "ad.", "log.", "stats.")

        fun isLikelyTrackerHost(host: String): Boolean {
            val clean = host.trim().lowercase(Locale.US).substringBefore(":")
            if (clean.isEmpty()) return false
            if (TRACKER_SUBSTRINGS.any { clean.contains(it) }) return true
            return TRACKER_PREFIXES.any { clean.startsWith(it) }
        }

        fun avgFlowSpeedBps(conn: LiveConnection): Long {
            val total = (conn.downloadBytes + conn.uploadBytes).coerceAtLeast(0L)
            val durationMs = conn.durationMs.coerceAtLeast(1_000L)
            return (total * 1_000L) / durationMs
        }

        fun isSlowOrStalledFlow(conn: LiveConnection): Boolean {
            val total = conn.downloadBytes + conn.uploadBytes
            return (conn.isActive && conn.durationMs >= 5_000L && conn.downloadBytes == 0L) ||
                (conn.durationMs >= 3_000L && total > 0L && avgFlowSpeedBps(conn) < 2_048L)
        }

        fun formatTimeOfDay(epochMs: Long): String = runCatching {
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIME_FMT)
        }.getOrDefault("--:--:--")

        fun formatTimeOfDayWithMillis(epochMs: Long): String = runCatching {
            Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(TIME_MS_FMT)
        }.getOrDefault("--:--:--.---")

        fun exportSingleFlowPrettyJson(flow: LiveConnection): String {
            val elem = prettyJson.parseToJsonElement(exportSingleFlowJson(flow))
            return prettyJson.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), elem)
        }

        fun exportSingleFlowJson(flow: LiveConnection): String = buildJsonObject {
            put("id", flow.id)
            put("host", flow.host)
            put("destIp", flow.destinationIp)
            put("port", flow.port)
            put("protocol", flow.protocol)
            put("app", flow.appName)
            put("package", flow.packageName)
            put("route", flow.target)
            put("rule", flow.rule)
            put("downloadBytes", flow.downloadBytes)
            put("uploadBytes", flow.uploadBytes)
            put("rxBps", flow.rxBytesPerSec)
            put("txBps", flow.txBytesPerSec)
            put("avgBps", avgFlowSpeedBps(flow))
            put("durationMs", flow.durationMs)
            put("startedAtMs", flow.startedAtMs)
            put("active", flow.isActive)
            put("tracker", isLikelyTrackerHost(flow.host))
            put("slow", isSlowOrStalledFlow(flow))
        }.toString()

        private fun csvEscape(raw: String): String {
            return if (raw.contains(',') || raw.contains('"') || raw.contains('\n')) {
                "\"${raw.replace("\"", "\"\"")}\""
            } else {
                raw
            }
        }

        fun exportReportCsv(flows: List<LiveConnection>): String {
            val sb = StringBuilder()
            sb.appendLine("timestamp,app,package,host,dest_ip,port,protocol,route,rule,download_bytes,upload_bytes,duration_ms,avg_bps,status")
            flows.forEach { f ->
                val ts = runCatching { Instant.ofEpochMilli(f.startedAtMs).toString() }.getOrDefault("")
                val status = when {
                    f.isActive -> "LIVE"
                    isSlowOrStalledFlow(f) -> "SLOW"
                    else -> "DONE"
                }
                sb.append(csvEscape(ts)).append(',')
                sb.append(csvEscape(f.appName)).append(',')
                sb.append(csvEscape(f.packageName)).append(',')
                sb.append(csvEscape(f.host)).append(',')
                sb.append(csvEscape(f.destinationIp)).append(',')
                sb.append(csvEscape(f.port)).append(',')
                sb.append(csvEscape(f.protocol)).append(',')
                sb.append(csvEscape(f.target)).append(',')
                sb.append(csvEscape(f.rule)).append(',')
                sb.append(f.downloadBytes).append(',')
                sb.append(f.uploadBytes).append(',')
                sb.append(f.durationMs).append(',')
                sb.append(avgFlowSpeedBps(f)).append(',')
                sb.append(status).append('\n')
            }
            return sb.toString()
        }

        fun extractRootDomain(host: String): String {
            val clean = host.trim().lowercase(Locale.US).trimEnd('.')
            if (clean.isEmpty() || clean.contains(":") || IPV4_REGEX.matches(clean)) return clean
            val parts = clean.split('.').filter { it.isNotEmpty() }
            if (parts.size <= 2) return clean
            val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
            return if (lastTwo in MULTI_PART_TLDS && parts.size >= 3) {
                "${parts[parts.size - 3]}.$lastTwo"
            } else {
                lastTwo
            }
        }

        fun normalizeRouteKey(raw: String): String {
            val upper = raw.trim().uppercase(Locale.US)
            return when {
                upper == "DIRECT" -> "DIRECT"
                upper == "REJECT" || upper == "BLOCK" -> "REJECT"
                else -> "PROXY"
            }
        }

        fun classifyProtocolLabel(conn: LiveConnection): String {
            val proto = conn.protocol.uppercase(Locale.US)
            return when {
                conn.port == "53" -> "DNS"
                proto == "TCP" && conn.port == "443" -> "HTTPS"
                proto == "TCP" && conn.port == "80" -> "HTTP"
                proto == "UDP" && conn.port == "443" -> "QUIC/UDP"
                proto == "UDP" -> "UDP"
                else -> "TCP"
            }
        }

        fun exportReportJson(
            nodeName: String,
            totalRxBytes: Long,
            totalTxBytes: Long,
            peakRxBytesPerSec: Long,
            avgRxBytesPerSec: Long,
            routeBreakdown: List<RouteBreakdownStat>,
            protocolBreakdown: List<ProtocolBreakdownStat>,
            rootSites: List<SiteTrafficStat>,
            apps: List<AppTrafficStat>,
            flows: List<LiveConnection>
        ): String {
            return buildJsonObject {
                put("app", "Serein")
                put("node", nodeName)
                put("totalDownloadBytes", totalRxBytes)
                put("totalUploadBytes", totalTxBytes)
                put("peakDownloadBps", peakRxBytesPerSec)
                put("avgDownloadBps", avgRxBytesPerSec)
                putJsonArray("routes") {
                    routeBreakdown.forEach { r ->
                        add(buildJsonObject {
                            put("route", r.route)
                            put("downloadBytes", r.downloadBytes)
                            put("uploadBytes", r.uploadBytes)
                            put("requests", r.requestCount)
                        })
                    }
                }
                putJsonArray("protocols") {
                    protocolBreakdown.forEach { p ->
                        add(buildJsonObject {
                            put("label", p.label)
                            put("totalBytes", p.totalBytes)
                            put("requests", p.requestCount)
                        })
                    }
                }
                putJsonArray("topSites") {
                    rootSites.take(30).forEach { s ->
                        add(buildJsonObject {
                            put("domain", s.domain)
                            put("downloadBytes", s.downloadBytes)
                            put("uploadBytes", s.uploadBytes)
                            put("peakDownloadBps", s.peakRxBytesPerSec)
                            put("requests", s.requestCount)
                            put("route", s.primaryRoute)
                        })
                    }
                }
                putJsonArray("topApps") {
                    apps.take(30).forEach { a ->
                        add(buildJsonObject {
                            put("app", a.appName)
                            put("package", a.packageName)
                            put("downloadBytes", a.downloadBytes)
                            put("uploadBytes", a.uploadBytes)
                            put("requests", a.requestCount)
                            put("topDomains", buildJsonArray { a.topDomains.forEach { add(JsonPrimitive(it)) } })
                        })
                    }
                }
                putJsonArray("recentFlows") {
                    flows.take(100).forEach { f ->
                        add(buildJsonObject {
                            put("host", f.host)
                            put("destIp", f.destinationIp)
                            put("port", f.port)
                            put("protocol", f.protocol)
                            put("app", f.appName)
                            put("package", f.packageName)
                            put("route", f.target)
                            put("rule", f.rule)
                            put("downloadBytes", f.downloadBytes)
                            put("uploadBytes", f.uploadBytes)
                            put("durationMs", f.durationMs)
                            put("active", f.isActive)
                        })
                    }
                }
            }.toString()
        }
    }
}
