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
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.EngineDescriptor
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.SiteTrafficStat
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
    DIRECT
}

@Composable
fun EngineMonitorScreen(
    snapshot: SereinSnapshot,
    tunnelState: TunnelRuntimeState,
    engineManager: ProcessEngineManager,
    rxRateSamples: List<Long>,
    txRateSamples: List<Long>,
    onToggleCapturePaused: () -> Unit,
    onClearCapturedTraffic: () -> Unit,
    onSelectConnection: (LiveConnection) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    var selectedSubTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var captureFilter by rememberSaveable { mutableStateOf(CaptureFilter.ALL) }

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

    val filteredFlows = remember(tunnelState.capturedFlows, searchQuery, captureFilter) {
        val q = searchQuery.trim().lowercase(Locale.US)
        tunnelState.capturedFlows.filter { flow ->
            val filterMatch = when (captureFilter) {
                CaptureFilter.ALL -> true
                CaptureFilter.LIVE -> flow.isActive
                CaptureFilter.PROXY -> !flow.target.equals("direct", true) && !flow.target.equals("reject", true)
                CaptureFilter.DIRECT -> flow.target.equals("direct", true)
            }
            if (!filterMatch) return@filter false
            if (q.isEmpty()) return@filter true
            flow.host.lowercase(Locale.US).contains(q) ||
                flow.destinationIp.lowercase(Locale.US).contains(q) ||
                flow.target.lowercase(Locale.US).contains(q) ||
                flow.rule.lowercase(Locale.US).contains(q)
        }
    }

    val maxSiteBytes = remember(tunnelState.siteStats) {
        tunnelState.siteStats.maxOfOrNull { it.totalBytes }?.coerceAtLeast(1L) ?: 1L
    }

    Column(modifier = Modifier.fillMaxSize()) {
        CompactTopNavBar(
            title = strings.engine.title,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (tunnelState.capturePaused) strings.engine.captureResume else strings.engine.capturePause,
                        color = if (tunnelState.capturePaused) palette.warning else palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleCapturePaused)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                    Text(
                        text = strings.engine.captureClear,
                        color = palette.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onClearCapturedTraffic)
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
            // Card 1: Real Live Speedometer + Dual-Series Auto-Scaling Waveform + Session Summary
            item(key = "engine-metrics") {
                InsetGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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

                        DualThroughputWaveform(
                            rxSamples = rxRateSamples,
                            txSamples = txRateSamples,
                            isActive = tunnelState.isConnected,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                        )

                        InsetHairline(startIndent = 0.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.engine.metricTotalLabel,
                                    color = palette.muted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "↓ ${ClashApiTelemetryClient.formatCompactBytes(tunnelState.totalRxBytes)} · ↑ ${ClashApiTelemetryClient.formatCompactBytes(tunnelState.totalTxBytes)}",
                                    color = palette.ink,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.engine.metricPeakLabel,
                                    color = palette.muted,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = formatThroughput(tunnelState.peakRxBytesPerSec),
                                    color = palette.success,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Text(
                            text = strings.fmt(
                                strings.engine.metricSitesCountTemplate,
                                tunnelState.siteStats.size,
                                tunnelState.totalRequestsCaptured
                            ),
                            color = palette.muted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Segmented Sub-Tab Switcher: Top Sites | Live Capture | Engines
            item(key = "engine-subtabs") {
                val tabs = remember(strings) {
                    listOf(strings.engine.tabSites, strings.engine.tabCapture, strings.engine.tabEngines)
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
                    item(key = "engine-top-sites") {
                        InsetGroupedCard {
                            if (tunnelState.siteStats.isEmpty()) {
                                EmptyAnalyticsBox(
                                    text = if (tunnelState.isConnected) {
                                        strings.engine.emptySitesActive
                                    } else {
                                        strings.engine.emptySitesIdle
                                    }
                                )
                            } else {
                                tunnelState.siteStats.forEachIndexed { index, site ->
                                    SiteTrafficRow(
                                        site = site,
                                        shareFraction = (site.totalBytes.toFloat() / maxSiteBytes.toFloat()).coerceIn(0.03f, 1f),
                                        onClick = {
                                            val synth = LiveConnection(
                                                id = "site-${site.domain}",
                                                appName = strings.fmt(strings.engine.siteReqCountTemplate, site.requestCount),
                                                host = site.domain,
                                                target = site.primaryRoute,
                                                bytesLabel = ClashApiTelemetryClient.formatCompactBytes(site.totalBytes),
                                                protocol = "TCP",
                                                timestampMs = site.lastSeenMs,
                                                destinationIp = site.domain,
                                                port = "",
                                                rule = "",
                                                downloadBytes = site.downloadBytes,
                                                uploadBytes = site.uploadBytes,
                                                rxBytesPerSec = site.rxBytesPerSec,
                                                txBytesPerSec = site.txBytesPerSec,
                                                isActive = site.activeCount > 0,
                                                startedAtMs = site.lastSeenMs
                                            )
                                            onSelectConnection(synth)
                                        }
                                    )
                                    if (index < tunnelState.siteStats.lastIndex) {
                                        InsetHairline(startIndent = 16.dp)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "engine-capture-controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val options = listOf(
                                    CaptureFilter.ALL to strings.engine.filterAll,
                                    CaptureFilter.LIVE to strings.engine.filterActive,
                                    CaptureFilter.PROXY to strings.engine.filterProxy,
                                    CaptureFilter.DIRECT to strings.engine.filterDirect
                                )
                                options.forEach { (filter, label) ->
                                    val active = captureFilter == filter
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) palette.accent else palette.card,
                                        modifier = Modifier.clickable { captureFilter = filter }
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (active) palette.onAccent else palette.ink,
                                            fontSize = 12.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
                                    LiveConnectionRow(
                                        connection = conn,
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

                else -> {
                    item(key = "engine-pool") {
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
        Text(
            text = text,
            color = palette.muted,
            fontSize = 13.sp
        )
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
            Text(
                text = label,
                color = palette.muted,
                fontSize = 11.sp
            )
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
        val peak = maxOf(
            rxPts.maxOrNull() ?: 0L,
            txPts.maxOrNull() ?: 0L,
            64L * 1024L
        ).toFloat()

        val stepX = size.width / (count - 1).coerceAtLeast(1)
        val baseline = size.height - 3.dp.toPx()
        val usableH = (size.height - 8.dp.toPx()).coerceAtLeast(4f)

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
            style = Stroke(
                width = 1.4.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )

        drawPath(
            path = buildLinePath(rxPts, closeFill = false),
            color = rxColor,
            style = Stroke(
                width = 1.9.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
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

        // Sleek 3dp proportional traffic share bar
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
                fontSize = 15.sp,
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
                fontSize = 12.sp,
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
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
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
            Text(
                text = connection.host,
                color = palette.ink,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val metaText = buildString {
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
                fontSize = 11.sp,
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
            val liveOrState = if (connection.isActive && connection.rxBytesPerSec > 0L) {
                "↓ ${formatThroughput(connection.rxBytesPerSec)}"
            } else if (connection.isActive) {
                strings.engine.flowLiveBadge
            } else {
                strings.engine.flowClosedBadge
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
}

private fun formatThroughput(bytesPerSec: Long): String = when {
    bytesPerSec <= 0L -> "0 B/s"
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
}
