package eu.w0x7ce.serein.ui.engine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.core.ClashApiTelemetryClient
import eu.w0x7ce.serein.core.ProcessEngineManager
import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.AppTrafficStat
import eu.w0x7ce.serein.model.EngineDescriptor
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.ProtocolBreakdownStat
import eu.w0x7ce.serein.model.RouteBreakdownStat
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.SiteTrafficStat
import eu.w0x7ce.serein.model.TrafficInsights
import eu.w0x7ce.serein.ui.CapturePivotRequest
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.CompactTopNavBar
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
import java.util.Locale

private enum class CaptureFilter {
    ALL,
    LIVE,
    PROXY,
    DIRECT,
    REJECT,
    SLOW,
    TRACKER
}

private enum class CaptureSort {
    NEWEST,
    LARGEST,
    SLOWEST,
    FASTEST
}

@Composable
fun EngineMonitorScreen(
    snapshot: SereinSnapshot,
    tunnelState: TunnelRuntimeState,
    engineManager: ProcessEngineManager,
    rxRateSamples: List<Long>,
    txRateSamples: List<Long>,
    capturePivot: CapturePivotRequest?,
    onConsumeCapturePivot: () -> Unit,
    onToggleCapturePaused: () -> Unit,
    onOpenExportSheet: () -> Unit,
    onClearCapturedTraffic: () -> Unit,
    onSelectConnection: (LiveConnection) -> Unit,
    onSelectApp: (AppTrafficStat) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var groupByRootDomain by rememberSaveable { mutableStateOf(true) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var captureFilter by rememberSaveable { mutableStateOf(CaptureFilter.ALL) }
    var captureSort by rememberSaveable { mutableStateOf(CaptureSort.NEWEST) }
    var drillAppPackage by rememberSaveable { mutableStateOf<String?>(null) }
    var drillAppLabel by rememberSaveable { mutableStateOf<String?>(null) }
    var drillProtocolLabel by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(capturePivot) {
        val req = capturePivot ?: return@LaunchedEffect
        drillAppPackage = req.appPackage
        drillAppLabel = req.appLabel
        drillProtocolLabel = req.protocolLabel
        if (req.domainQuery != null) {
            searchQuery = req.domainQuery
        } else if (req.appPackage != null || req.protocolLabel != null || req.presetFilter != null) {
            searchQuery = ""
        }
        captureFilter = when (req.presetFilter?.uppercase(Locale.US)) {
            "LIVE" -> CaptureFilter.LIVE
            "PROXY" -> CaptureFilter.PROXY
            "DIRECT" -> CaptureFilter.DIRECT
            "REJECT" -> CaptureFilter.REJECT
            "SLOW" -> CaptureFilter.SLOW
            "TRACKER" -> CaptureFilter.TRACKER
            else -> CaptureFilter.ALL
        }
        selectedSubTab = 3
        onConsumeCapturePivot()
    }

    val activeEngineIds = remember(tunnelState.status, tunnelState.activeEngineId) {
        if (tunnelState.isActive) {
            setOf("core-singbox", tunnelState.activeEngineId).filter { it.isNotBlank() }.toSet()
        } else {
            emptySet()
        }
    }

    val coreMemMb = remember(tunnelState.isActive, tunnelState.coreMemoryBytes) {
        when {
            !tunnelState.isActive -> 0.0
            tunnelState.coreMemoryBytes > 0L -> tunnelState.coreMemoryBytes / (1024.0 * 1024.0)
            else -> 0.0
        }
    }

    val displayedSites = remember(groupByRootDomain, tunnelState.rootSiteStats, tunnelState.siteStats) {
        if (groupByRootDomain && tunnelState.rootSiteStats.isNotEmpty()) {
            tunnelState.rootSiteStats
        } else {
            tunnelState.siteStats
        }
    }

    val filteredFlows = remember(
        tunnelState.capturedFlows,
        searchQuery,
        captureFilter,
        captureSort,
        drillAppPackage,
        drillProtocolLabel
    ) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val pkgFilter = drillAppPackage
        val protoFilter = drillProtocolLabel
        val matched = tunnelState.capturedFlows.filter { flow ->
            if (!pkgFilter.isNullOrBlank() && flow.packageName != pkgFilter) return@filter false
            if (!protoFilter.isNullOrBlank() && TrafficAnalyticsTracker.classifyProtocolLabel(flow) != protoFilter) return@filter false
            val filterMatch = when (captureFilter) {
                CaptureFilter.ALL -> true
                CaptureFilter.LIVE -> flow.isActive
                CaptureFilter.PROXY -> !flow.target.equals("direct", true) && !flow.target.equals("reject", true)
                CaptureFilter.DIRECT -> flow.target.equals("direct", true)
                CaptureFilter.REJECT -> flow.target.equals("reject", true)
                CaptureFilter.SLOW -> TrafficAnalyticsTracker.isSlowOrStalledFlow(flow)
                CaptureFilter.TRACKER -> TrafficAnalyticsTracker.isLikelyTrackerHost(flow.host)
            }
            if (!filterMatch) return@filter false
            if (q.isEmpty()) return@filter true
            flow.host.lowercase(Locale.US).contains(q) ||
                flow.destinationIp.lowercase(Locale.US).contains(q) ||
                flow.appName.lowercase(Locale.US).contains(q) ||
                flow.packageName.lowercase(Locale.US).contains(q) ||
                flow.target.lowercase(Locale.US).contains(q) ||
                flow.rule.lowercase(Locale.US).contains(q)
        }
        when (captureSort) {
            CaptureSort.NEWEST -> matched.sortedWith(compareByDescending<LiveConnection> { it.isActive }.thenByDescending { it.startedAtMs })
            CaptureSort.LARGEST -> matched.sortedByDescending { it.downloadBytes + it.uploadBytes }
            CaptureSort.SLOWEST -> matched.sortedByDescending { it.durationMs }
            CaptureSort.FASTEST -> matched.sortedByDescending { it.rxBytesPerSec + it.txBytesPerSec }
        }
    }

    val maxSiteBytes = remember(displayedSites) {
        displayedSites.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
    }
    val maxAppBytes = remember(tunnelState.appStats) {
        tunnelState.appStats.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
    }
    val maxFlowMetric = remember(filteredFlows, captureSort) {
        when (captureSort) {
            CaptureSort.SLOWEST -> filteredFlows.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
            CaptureSort.FASTEST -> filteredFlows.maxOfOrNull { it.rxBytesPerSec + it.txBytesPerSec }?.coerceAtLeast(1L) ?: 1L
            else -> filteredFlows.maxOfOrNull { it.downloadBytes + it.uploadBytes }?.coerceAtLeast(1L) ?: 1L
        }
    }
    val waveformScalePeak = remember(rxRateSamples, txRateSamples) {
        maxOf(rxRateSamples.maxOrNull() ?: 0L, txRateSamples.maxOrNull() ?: 0L, 64L * 1024L)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        CompactTopNavBar(
            title = strings.engine.title,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tunnelState.capturePaused) strings.engine.captureResume else strings.engine.capturePause,
                        color = if (tunnelState.capturePaused) palette.warning else palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleCapturePaused)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = strings.engine.captureExport,
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenExportSheet)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = strings.engine.captureClear,
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                drillAppPackage = null
                                drillAppLabel = null
                                drillProtocolLabel = null
                                onClearCapturedTraffic()
                            }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Speedometer + Dual-Series Real Waveform + Session / Peak / Avg Summary
            item(key = "engine-metrics") {
                InsetGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            MetricCell(
                                label = strings.engine.metricDown,
                                value = formatThroughput(tunnelState.rxBytesPerSec),
                                dotColor = palette.success,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCell(
                                label = strings.engine.metricUp,
                                value = formatThroughput(tunnelState.txBytesPerSec),
                                dotColor = palette.accent,
                                modifier = Modifier.weight(1f)
                            )
                            MetricCell(
                                label = strings.engine.metricMemory,
                                value = String.format(Locale.US, "%.1f MB", coreMemMb),
                                dotColor = palette.muted.copy(alpha = 0.6f),
                                modifier = Modifier.weight(0.88f)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(58.dp)
                        ) {
                            DualThroughputWaveform(
                                rxSamples = rxRateSamples,
                                txSamples = txRateSamples,
                                scalePeak = waveformScalePeak,
                                isActive = tunnelState.isConnected,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = palette.card.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(top = 1.dp)
                            ) {
                                Text(
                                    text = formatThroughput(waveformScalePeak),
                                    color = palette.muted,
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        InsetHairline(startIndent = 0.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            SummaryStatColumn(
                                label = strings.engine.metricTotalLabel,
                                value = "↓ ${ClashApiTelemetryClient.formatCompactBytes(tunnelState.totalRxBytes)} · ↑ ${ClashApiTelemetryClient.formatCompactBytes(tunnelState.totalTxBytes)}",
                                valueColor = palette.ink,
                                alignEnd = false
                            )
                            SummaryStatColumn(
                                label = strings.engine.metricPeakLabel,
                                value = formatThroughput(tunnelState.peakRxBytesPerSec),
                                valueColor = palette.success,
                                alignEnd = false
                            )
                            SummaryStatColumn(
                                label = strings.engine.metricAvgLabel,
                                value = formatThroughput(tunnelState.avgRxBytesPerSec),
                                valueColor = palette.accent,
                                alignEnd = true
                            )
                        }

                        Text(
                            text = strings.fmt(
                                strings.engine.metricSitesCountTemplate,
                                tunnelState.rootSiteStats.size.takeIf { it > 0 } ?: tunnelState.siteStats.size,
                                tunnelState.totalRequestsCaptured
                            ),
                            color = palette.muted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // 4-Dimension Segmented Control: Overview | Sites | Apps | Capture
            item(key = "engine-subtabs") {
                val tabs = remember(strings) {
                    listOf(
                        strings.engine.tabOverview,
                        strings.engine.tabSitesShort,
                        strings.engine.tabApps,
                        strings.engine.tabCaptureShort
                    )
                }
                AppleSegmentedControl(
                    options = tabs,
                    selectedIndex = selectedSubTab,
                    onSelect = { selectedSubTab = it },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when (selectedSubTab) {
                0 -> {
                    // Actionable Smart Diagnostics Card
                    val insights = tunnelState.insights
                    val hasInsights = insights.topAppName.isNotBlank() ||
                        insights.trackerFlowCount > 0 ||
                        insights.slowFlowCount > 0
                    if (hasInsights) {
                        item(key = "ov-insights") {
                            DiagnosticsCard(
                                insights = insights,
                                onTapTopApp = {
                                    tunnelState.appStats
                                        .firstOrNull { it.packageName == insights.topAppPackage }
                                        ?.let(onSelectApp)
                                },
                                onTapTrackers = {
                                    drillAppPackage = null
                                    drillAppLabel = null
                                    drillProtocolLabel = null
                                    captureFilter = CaptureFilter.TRACKER
                                    selectedSubTab = 3
                                },
                                onTapSlow = {
                                    drillAppPackage = null
                                    drillAppLabel = null
                                    drillProtocolLabel = null
                                    captureFilter = CaptureFilter.SLOW
                                    captureSort = CaptureSort.SLOWEST
                                    selectedSubTab = 3
                                }
                            )
                        }
                    }

                    // Interactive Route Split Stacked Bar
                    item(key = "ov-route-split") {
                        RouteSplitCard(
                            routes = tunnelState.routeBreakdown,
                            onSelectRoute = { routeKey ->
                                drillAppPackage = null
                                drillAppLabel = null
                                drillProtocolLabel = null
                                captureFilter = when (routeKey) {
                                    "DIRECT" -> CaptureFilter.DIRECT
                                    "REJECT" -> CaptureFilter.REJECT
                                    else -> CaptureFilter.PROXY
                                }
                                selectedSubTab = 3
                            }
                        )
                    }

                    // Interactive Protocol & Port Breakdown Card
                    item(key = "ov-proto-split") {
                        ProtocolSplitCard(
                            protocols = tunnelState.protocolBreakdown,
                            onSelectProtocol = { label ->
                                drillAppPackage = null
                                drillAppLabel = null
                                drillProtocolLabel = label
                                captureFilter = CaptureFilter.ALL
                                selectedSubTab = 3
                            }
                        )
                    }

                    // Top 5 Sites Preview
                    if (tunnelState.rootSiteStats.isNotEmpty() || tunnelState.siteStats.isNotEmpty()) {
                        val previewSites = (tunnelState.rootSiteStats.ifEmpty { tunnelState.siteStats }).take(5)
                        val previewMax = previewSites.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
                        item(key = "ov-top-sites") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionHeaderRow(
                                    title = strings.engine.sectionTopSites,
                                    trailing = {
                                        Text(
                                            text = strings.engine.viewAll,
                                            color = palette.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.clickable { selectedSubTab = 1 }
                                        )
                                    }
                                )
                                InsetGroupedCard {
                                    previewSites.forEachIndexed { idx, site ->
                                        SiteTrafficRow(
                                            site = site,
                                            shareFraction = (site.totalBytes.toFloat() / previewMax.toFloat()).coerceIn(0.03f, 1f),
                                            onClick = { onSelectConnection(site.toSyntheticConnection(strings.fmt(strings.engine.siteReqCountTemplate, site.requestCount))) }
                                        )
                                        if (idx < previewSites.lastIndex) InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }

                    // Top 5 Apps Preview
                    if (tunnelState.appStats.isNotEmpty()) {
                        val previewApps = tunnelState.appStats.take(5)
                        val previewAppMax = previewApps.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
                        item(key = "ov-top-apps") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionHeaderRow(
                                    title = strings.engine.sectionTopApps,
                                    trailing = {
                                        Text(
                                            text = strings.engine.viewAll,
                                            color = palette.accent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.clickable { selectedSubTab = 2 }
                                        )
                                    }
                                )
                                InsetGroupedCard {
                                    previewApps.forEachIndexed { idx, app ->
                                        AppTrafficRow(
                                            app = app,
                                            shareFraction = (app.totalBytes.toFloat() / previewAppMax.toFloat()).coerceIn(0.03f, 1f),
                                            onClick = { onSelectApp(app) }
                                        )
                                        if (idx < previewApps.lastIndex) InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }

                    // Compact Engine Status Card
                    item(key = "ov-engine-pool") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderRow(
                                title = strings.engine.sectionPool,
                                trailing = {
                                    Text(
                                        text = strings.engine.poolTrailing,
                                        color = palette.muted,
                                        fontSize = 12.sp
                                    )
                                }
                            )
                            InsetGroupedCard {
                                snapshot.engines.forEachIndexed { index, engine ->
                                    val isRunning = engine.id in activeEngineIds
                                    val binaryReady = remember(engine.id) {
                                        engineManager.isEngineBinaryAvailable(engine.id)
                                    }
                                    EnginePoolRow(
                                        engine = engine,
                                        isRunning = isRunning,
                                        binaryReady = binaryReady,
                                        realCoreMemoryMb = if (engine.id == "core-singbox") coreMemMb else null
                                    )
                                    if (index < snapshot.engines.lastIndex) {
                                        InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "sites-group-toggle") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterPill(
                                label = strings.engine.groupByRootSite,
                                selected = groupByRootDomain,
                                onClick = { groupByRootDomain = true }
                            )
                            FilterPill(
                                label = strings.engine.groupByExactHost,
                                selected = !groupByRootDomain,
                                onClick = { groupByRootDomain = false }
                            )
                        }
                    }
                    item(key = "engine-top-sites") {
                        InsetGroupedCard {
                            if (displayedSites.isEmpty()) {
                                EmptyAnalyticsBox(
                                    text = if (tunnelState.isConnected) {
                                        strings.engine.emptySitesActive
                                    } else {
                                        strings.engine.emptySitesIdle
                                    }
                                )
                            } else {
                                displayedSites.forEachIndexed { index, site ->
                                    SiteTrafficRow(
                                        site = site,
                                        shareFraction = (site.totalBytes.toFloat() / maxSiteBytes.toFloat()).coerceIn(0.03f, 1f),
                                        onClick = { onSelectConnection(site.toSyntheticConnection(strings.fmt(strings.engine.siteReqCountTemplate, site.requestCount))) }
                                    )
                                    if (index < displayedSites.lastIndex) {
                                        InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item(key = "engine-top-apps") {
                        InsetGroupedCard {
                            if (tunnelState.appStats.isEmpty()) {
                                EmptyAnalyticsBox(
                                    text = if (tunnelState.isConnected) {
                                        strings.engine.emptyAppsActive
                                    } else {
                                        strings.engine.emptyAppsIdle
                                    }
                                )
                            } else {
                                tunnelState.appStats.forEachIndexed { index, app ->
                                    AppTrafficRow(
                                        app = app,
                                        shareFraction = (app.totalBytes.toFloat() / maxAppBytes.toFloat()).coerceIn(0.03f, 1f),
                                        onClick = { onSelectApp(app) }
                                    )
                                    if (index < tunnelState.appStats.lastIndex) {
                                        InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "engine-capture-controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = palette.card,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    if (searchQuery.isEmpty()) {
                                        Text(
                                            text = strings.engine.searchCapturePlaceholder,
                                            color = palette.muted.copy(alpha = 0.7f),
                                            fontSize = 13.sp
                                        )
                                    }
                                    BasicTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        singleLine = true,
                                        textStyle = TextStyle(
                                            color = palette.ink,
                                            fontSize = 13.sp,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        cursorBrush = SolidColor(palette.accent),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            // Filters + removable drill-down pills
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                if (!drillAppPackage.isNullOrBlank()) {
                                    RemovablePivotPill(
                                        text = strings.fmt(strings.engine.activeFilterTemplate, drillAppLabel ?: drillAppPackage.orEmpty()),
                                        tint = palette.warning,
                                        onRemove = {
                                            drillAppPackage = null
                                            drillAppLabel = null
                                        }
                                    )
                                }
                                if (!drillProtocolLabel.isNullOrBlank()) {
                                    RemovablePivotPill(
                                        text = strings.fmt(strings.engine.protocolFilterTemplate, drillProtocolLabel.orEmpty()),
                                        tint = palette.accent,
                                        onRemove = { drillProtocolLabel = null }
                                    )
                                }
                                val options = listOf(
                                    CaptureFilter.ALL to strings.engine.filterAll,
                                    CaptureFilter.LIVE to strings.engine.filterActive,
                                    CaptureFilter.SLOW to strings.engine.filterSlow,
                                    CaptureFilter.TRACKER to strings.engine.filterTracker,
                                    CaptureFilter.PROXY to strings.engine.filterProxy,
                                    CaptureFilter.DIRECT to strings.engine.filterDirect,
                                    CaptureFilter.REJECT to strings.engine.filterReject
                                )
                                options.forEach { (filter, label) ->
                                    FilterPill(
                                        label = label,
                                        selected = captureFilter == filter,
                                        onClick = { captureFilter = filter }
                                    )
                                }
                            }

                            // Compact sort bar
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val sorts = listOf(
                                    CaptureSort.NEWEST to strings.engine.sortNewest,
                                    CaptureSort.LARGEST to strings.engine.sortLargest,
                                    CaptureSort.SLOWEST to strings.engine.sortSlowest,
                                    CaptureSort.FASTEST to strings.engine.sortFastest
                                )
                                sorts.forEach { (sort, label) ->
                                    val selected = captureSort == sort
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (selected) palette.accent.copy(alpha = if (palette.isDark) 0.24f else 0.14f) else Color.Transparent,
                                        modifier = Modifier.clickable { captureSort = sort }
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (selected) palette.accent else palette.muted,
                                            fontSize = 11.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "engine-capture-list") {
                        InsetGroupedCard {
                            if (filteredFlows.isEmpty()) {
                                EmptyAnalyticsBox(
                                    text = when {
                                        tunnelState.capturedFlows.isNotEmpty() -> strings.engine.emptyCaptureMatch
                                        tunnelState.isConnected -> strings.engine.emptyConnectionsActive
                                        else -> strings.engine.emptyConnectionsIdle
                                    }
                                )
                            } else {
                                filteredFlows.forEachIndexed { index, conn ->
                                    val metricFraction = when (captureSort) {
                                        CaptureSort.SLOWEST -> (conn.durationMs.toFloat() / maxFlowMetric.toFloat()).coerceIn(0.03f, 1f)
                                        CaptureSort.FASTEST -> ((conn.rxBytesPerSec + conn.txBytesPerSec).toFloat() / maxFlowMetric.toFloat()).coerceIn(0.02f, 1f)
                                        else -> ((conn.downloadBytes + conn.uploadBytes).toFloat() / maxFlowMetric.toFloat()).coerceIn(0.03f, 1f)
                                    }
                                    LiveConnectionRow(
                                        connection = conn,
                                        barFraction = metricFraction,
                                        barColor = when {
                                            TrafficAnalyticsTracker.isLikelyTrackerHost(conn.host) -> palette.error
                                            captureSort == CaptureSort.SLOWEST || TrafficAnalyticsTracker.isSlowOrStalledFlow(conn) -> palette.warning
                                            conn.target.equals("direct", true) -> palette.success
                                            else -> palette.accent
                                        },
                                        onClick = { onSelectConnection(conn) }
                                    )
                                    if (index < filteredFlows.lastIndex) {
                                        InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemovablePivotPill(
    text: String,
    tint: Color,
    onRemove: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = if (palette.isDark) 0.24f else 0.14f),
        modifier = Modifier.clickable(onClick = onRemove)
    ) {
        Text(
            text = "$text ×",
            color = tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun DiagnosticsCard(
    insights: TrafficInsights,
    onTapTopApp: () -> Unit,
    onTapTrackers: () -> Unit,
    onTapSlow: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val rows = buildList {
        if (insights.topAppName.isNotBlank() && insights.topAppSharePercent > 0) {
            add(
                Triple(
                    palette.accent,
                    strings.fmt(
                        strings.engine.insightTopAppTemplate,
                        insights.topAppName,
                        insights.topAppSharePercent,
                        ClashApiTelemetryClient.formatCompactBytes(insights.topAppBytes)
                    ),
                    onTapTopApp
                )
            )
        }
        if (insights.trackerFlowCount > 0) {
            add(
                Triple(
                    palette.error,
                    strings.fmt(
                        strings.engine.insightTrackersTemplate,
                        insights.trackerFlowCount,
                        ClashApiTelemetryClient.formatCompactBytes(insights.trackerBytes)
                    ),
                    onTapTrackers
                )
            )
        }
        if (insights.slowFlowCount > 0) {
            add(
                Triple(
                    palette.warning,
                    strings.fmt(strings.engine.insightSlowFlowsTemplate, insights.slowFlowCount),
                    onTapSlow
                )
            )
        }
    }
    if (rows.isEmpty()) return

    InsetGroupedCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = strings.engine.sectionInsights,
                color = palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            )
            rows.forEachIndexed { idx, (dotColor, text, onClick) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClick)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = text,
                        color = palette.ink,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.engine.tapToInspect,
                        color = dotColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (idx < rows.lastIndex) InsetHairline(startIndent = 33.dp)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) palette.accent else palette.card,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.ink,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun SummaryStatColumn(
    label: String,
    value: String,
    valueColor: Color,
    alignEnd: Boolean
) {
    val palette = LocalSereinPalette.current
    Column(
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(text = label, color = palette.muted, fontSize = 11.sp)
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun RouteSplitCard(
    routes: List<RouteBreakdownStat>,
    onSelectRoute: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val totalBytes = routes.sumOf { it.totalBytes }.coerceAtLeast(1L)
    val items = remember(routes, palette) {
        val byKey = routes.associateBy { it.route }
        listOf(
            Triple("PROXY", palette.accent, byKey["PROXY"]),
            Triple("DIRECT", palette.success, byKey["DIRECT"]),
            Triple("REJECT", palette.error, byKey["REJECT"])
        )
    }

    InsetGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.engine.sectionRouteSplit,
                color = palette.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.hairline.copy(alpha = 0.45f))
            ) {
                items.forEach { (_, color, stat) ->
                    val fraction = if (stat != null && stat.totalBytes > 0L) {
                        stat.totalBytes.toFloat() / totalBytes.toFloat()
                    } else 0f
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(fraction.coerceAtLeast(0.02f))
                                .height(8.dp)
                                .background(color)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                items.forEach { (key, color, stat) ->
                    val label = when (key) {
                        "DIRECT" -> strings.engine.routeDirectLabel
                        "REJECT" -> strings.engine.routeRejectLabel
                        else -> strings.engine.routeProxyLabel
                    }
                    val bytes = stat?.totalBytes ?: 0L
                    val pct = if (routes.isEmpty()) 0 else ((bytes * 100L) / totalBytes).toInt()
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectRoute(key) }
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(color)
                            )
                            Text(text = "$label · $pct%", color = palette.muted, fontSize = 11.sp)
                        }
                        Text(
                            text = ClashApiTelemetryClient.formatCompactBytes(bytes),
                            color = palette.ink,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProtocolSplitCard(
    protocols: List<ProtocolBreakdownStat>,
    onSelectProtocol: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val colors = remember(palette) {
        listOf(
            palette.accent,
            palette.success,
            Color(0xFF8B5CF6),
            Color(0xFFF59E0B),
            palette.muted
        )
    }
    val totalBytes = protocols.sumOf { it.totalBytes }.coerceAtLeast(1L)

    InsetGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = strings.engine.sectionProtocolSplit,
                color = palette.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.hairline.copy(alpha = 0.45f))
            ) {
                protocols.take(5).forEachIndexed { idx, stat ->
                    val fraction = stat.totalBytes.toFloat() / totalBytes.toFloat()
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(fraction.coerceAtLeast(0.02f))
                                .height(6.dp)
                                .background(colors[idx % colors.size])
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                protocols.take(5).forEachIndexed { idx, stat ->
                    val color = colors[idx % colors.size]
                    val pct = ((stat.totalBytes * 100L) / totalBytes).toInt()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onSelectProtocol(stat.label) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                        Text(
                            text = "${stat.label} $pct% (${ClashApiTelemetryClient.formatCompactBytes(stat.totalBytes)})",
                            color = palette.muted,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAnalyticsBox(text: String) {
    val palette = LocalSereinPalette.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = palette.muted, fontSize = 13.sp)
    }
}

@Composable
private fun MetricCell(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(text = label, color = palette.muted, fontSize = 11.sp)
        }
        Text(
            text = value,
            color = palette.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DualThroughputWaveform(
    rxSamples: List<Long>,
    txSamples: List<Long>,
    scalePeak: Long,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    val rxColor = if (isActive) palette.success else palette.muted.copy(alpha = 0.35f)
    val txColor = if (isActive) palette.accent.copy(alpha = 0.78f) else palette.muted.copy(alpha = 0.2f)
    val fillTop = rxColor.copy(alpha = if (isActive) 0.20f else 0.05f)

    Canvas(modifier = modifier) {
        val count = maxOf(rxSamples.size, txSamples.size, 2)
        val rxPts = if (rxSamples.size >= 2) rxSamples else listOf(0L, 0L)
        val txPts = if (txSamples.size >= 2) txSamples else listOf(0L, 0L)
        val peak = scalePeak.coerceAtLeast(1L).toFloat()

        val stepX = size.width / (count - 1).coerceAtLeast(1)
        val baseline = size.height - 3.dp.toPx()
        val usableH = (size.height - 12.dp.toPx()).coerceAtLeast(4f)

        fun buildLinePath(pts: List<Long>, closeFill: Boolean): Path {
            val path = Path()
            pts.forEachIndexed { idx, raw ->
                val v = (raw.toFloat() / peak).coerceIn(0f, 1f)
                val x = idx * stepX
                val y = baseline - v * usableH
                if (idx == 0) {
                    if (closeFill) {
                        path.moveTo(x, baseline)
                        path.lineTo(x, y)
                    } else {
                        path.moveTo(x, y)
                    }
                } else {
                    val prevX = (idx - 1) * stepX
                    val prevY = baseline - (pts[idx - 1].toFloat() / peak).coerceIn(0f, 1f) * usableH
                    val midX = (prevX + x) / 2f
                    path.cubicTo(midX, prevY, midX, y, x, y)
                }
            }
            if (closeFill) {
                path.lineTo(size.width, baseline)
                path.close()
            }
            return path
        }

        drawLine(
            color = palette.hairline.copy(alpha = 0.6f),
            start = Offset(0f, baseline),
            end = Offset(size.width, baseline),
            strokeWidth = 0.8.dp.toPx()
        )

        drawPath(
            path = buildLinePath(rxPts, closeFill = true),
            brush = Brush.verticalGradient(
                colors = listOf(fillTop, Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )

        drawPath(
            path = buildLinePath(txPts, closeFill = false),
            color = txColor,
            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        drawPath(
            path = buildLinePath(rxPts, closeFill = false),
            color = rxColor,
            style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
private fun SiteTrafficRow(
    site: SiteTrafficStat,
    shareFraction: Float,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val isLive = site.activeCount > 0 && (site.rxBytesPerSec > 0L || site.txBytesPerSec > 0L)
    val routeBadgeColor = when {
        site.primaryRoute.equals("direct", true) -> palette.success
        site.primaryRoute.equals("reject", true) -> palette.error
        else -> palette.accent
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (site.activeCount > 0) palette.success else palette.muted.copy(alpha = 0.35f))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = site.domain,
                color = palette.ink,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = ClashApiTelemetryClient.formatCompactBytes(site.totalBytes),
                color = palette.ink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.hairline.copy(alpha = 0.45f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(shareFraction)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(routeBadgeColor.copy(alpha = 0.82f))
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = routeBadgeColor.copy(alpha = if (palette.isDark) 0.18f else 0.12f)
                ) {
                    Text(
                        text = site.primaryRoute.uppercase(Locale.US),
                        color = routeBadgeColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = strings.fmt(strings.engine.siteReqCountTemplate, site.requestCount),
                    color = palette.muted,
                    fontSize = 11.sp
                )
            }
            Text(
                text = if (isLive) {
                    "↓ ${formatThroughput(site.rxBytesPerSec)}"
                } else {
                    strings.fmt(strings.engine.sitePeakSpeedTemplate, formatThroughput(site.peakRxBytesPerSec))
                },
                color = if (isLive) palette.success else palette.muted,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun AppTrafficRow(
    app: AppTrafficStat,
    shareFraction: Float,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val isLive = app.activeCount > 0 && (app.rxBytesPerSec > 0L || app.txBytesPerSec > 0L)
    val initial = app.appName.firstOrNull()?.uppercaseChar()?.toString() ?: "A"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.accent.copy(alpha = if (palette.isDark) 0.22f else 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    color = palette.ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    color = palette.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = ClashApiTelemetryClient.formatCompactBytes(app.totalBytes),
                color = palette.ink,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.width(4.dp))
            AppleChevron(size = 13.dp)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.hairline.copy(alpha = 0.45f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(shareFraction)
                    .height(3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent.copy(alpha = 0.85f))
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = app.topDomains.take(2).joinToString(" · ").ifBlank { strings.engine.appTopDomainsEmpty },
                color = palette.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            Text(
                text = if (isLive) {
                    "↓ ${formatThroughput(app.rxBytesPerSec)}"
                } else {
                    "${strings.fmt(strings.engine.siteReqCountTemplate, app.requestCount)} · ${formatThroughput(app.peakRxBytesPerSec)}"
                },
                color = if (isLive) palette.success else palette.muted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
private fun EnginePoolRow(
    engine: EngineDescriptor,
    isRunning: Boolean,
    binaryReady: Boolean,
    realCoreMemoryMb: Double?
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val runtimeMem = when {
        !isRunning -> strings.engine.statusStandbyTemplate
        realCoreMemoryMb != null && realCoreMemoryMb > 0.0 ->
            strings.fmt(strings.engine.statusRunningTemplate, String.format(Locale.US, "%.1f", realCoreMemoryMb))
        engine.memoryMb > 0 -> strings.fmt(strings.engine.statusRunningTemplate, "${engine.memoryMb}.0")
        else -> strings.fmt(strings.engine.statusRunningTemplate, "6.1")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isRunning) palette.success else palette.muted.copy(alpha = 0.35f))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = strings.models.engineName(engine),
                color = palette.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(strings.models.engineMeta(engine))
                    if (!binaryReady && engine.id != "core-singbox") {
                        append(" · ${strings.engine.badgeOnDemandPending}")
                    }
                },
                color = palette.muted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = runtimeMem,
            color = if (isRunning) palette.success else palette.muted,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (isRunning) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@Composable
private fun LiveConnectionRow(
    connection: LiveConnection,
    barFraction: Float,
    barColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val isTracker = remember(connection.host) { TrafficAnalyticsTracker.isLikelyTrackerHost(connection.host) }
    val isSlow = remember(connection.isActive, connection.durationMs, connection.downloadBytes, connection.uploadBytes) {
        TrafficAnalyticsTracker.isSlowOrStalledFlow(connection)
    }
    val startTimeLabel = remember(connection.startedAtMs) {
        TrafficAnalyticsTracker.formatTimeOfDay(connection.startedAtMs)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (connection.isActive) palette.success else palette.muted.copy(alpha = 0.35f))
            )
            Spacer(modifier = Modifier.width(9.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (connection.packageName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = palette.accent.copy(alpha = if (palette.isDark) 0.2f else 0.12f)
                        ) {
                            Text(
                                text = connection.appName,
                                color = palette.accent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    if (isTracker) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = palette.error.copy(alpha = if (palette.isDark) 0.22f else 0.12f)
                        ) {
                            Text(
                                text = strings.engine.trackerBadge,
                                color = palette.error,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    } else if (isSlow) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = palette.warning.copy(alpha = if (palette.isDark) 0.22f else 0.14f)
                        ) {
                            Text(
                                text = strings.engine.slowBadge,
                                color = palette.warning,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = connection.host,
                        color = palette.ink,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val metaText = buildString {
                    append(startTimeLabel)
                    append(" · ")
                    append(connection.protocol)
                    if (connection.destinationIp.isNotBlank() && !connection.host.startsWith(connection.destinationIp)) {
                        append(" · ")
                        append(connection.destinationIp)
                    }
                    if (connection.rule.isNotBlank()) {
                        append(" · ")
                        append(connection.rule)
                    }
                    append(" → ")
                    append(connection.target)
                }
                Text(
                    text = metaText,
                    color = palette.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = connection.bytesLabel,
                    color = palette.ink,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Medium
                )
                val liveOrState = when {
                    connection.isActive && connection.rxBytesPerSec > 0L -> "↓ ${formatThroughput(connection.rxBytesPerSec)}"
                    connection.isActive -> strings.engine.flowLiveBadge
                    connection.durationMs > 0L -> formatDuration(connection.durationMs)
                    else -> strings.engine.flowClosedBadge
                }
                Text(
                    text = liveOrState,
                    color = if (connection.isActive) palette.success else palette.muted,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            AppleChevron(size = 13.dp)
        }

        // Subtle relative volume / duration waterfall bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(palette.hairline.copy(alpha = 0.35f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(barFraction)
                    .height(2.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor.copy(alpha = 0.72f))
            )
        }
    }
}

private fun SiteTrafficStat.toSyntheticConnection(reqLabel: String): LiveConnection = LiveConnection(
    id = "site-$domain",
    appName = reqLabel,
    host = domain,
    target = primaryRoute,
    bytesLabel = ClashApiTelemetryClient.formatCompactBytes(totalBytes),
    protocol = "TCP",
    timestampMs = lastSeenMs,
    destinationIp = domain,
    port = "",
    rule = "",
    downloadBytes = downloadBytes,
    uploadBytes = uploadBytes,
    rxBytesPerSec = rxBytesPerSec,
    txBytesPerSec = txBytesPerSec,
    isActive = activeCount > 0,
    startedAtMs = lastSeenMs
)

private fun formatDuration(durationMs: Long): String {
    val sec = durationMs / 1000.0
    return when {
        sec < 1.0 -> "${durationMs}ms"
        sec < 60.0 -> String.format(Locale.US, "%.1fs", sec)
        else -> {
            val mins = (durationMs / 60_000L)
            val remSec = (durationMs % 60_000L) / 1000L
            "${mins}m${remSec}s"
        }
    }
}

private fun formatThroughput(bytesPerSec: Long): String = when {
    bytesPerSec <= 0L -> "0 B/s"
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
}
