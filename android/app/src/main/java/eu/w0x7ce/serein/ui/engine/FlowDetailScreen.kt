package eu.w0x7ce.serein.ui.engine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.core.ClashApiTelemetryClient
import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import java.util.Locale

@Composable
fun FlowDetailScreen(
    flow: LiveConnection,
    isStarred: Boolean,
    isAppBypassed: Boolean,
    activeProfile: YamlProfile?,
    onBack: () -> Unit,
    onToggleStar: () -> Unit,
    onCopyHost: () -> Unit,
    onCopyIp: () -> Unit,
    onCopyJson: () -> Unit,
    onCopyCsvRow: () -> Unit,
    onCreateRule: (RuleType, String) -> Unit,
    onToggleAppBypass: () -> Unit,
    onPivotHost: () -> Unit,
    onPivotApp: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) }
    var useExactDomain by rememberSaveable { mutableStateOf(true) }

    val totalBytes = (flow.downloadBytes + flow.uploadBytes).coerceAtLeast(1L)
    val downPct = ((flow.downloadBytes * 100L) / totalBytes).toInt()
    val avgSpeed = TrafficAnalyticsTracker.avgFlowSpeedBps(flow)
    val isSlow = TrafficAnalyticsTracker.isSlowOrStalledFlow(flow)
    val isTracker = TrafficAnalyticsTracker.isLikelyTrackerHost(flow.host)
    val serviceLabel = remember(flow) { TrafficAnalyticsTracker.classifyProtocolLabel(flow) }
    val prettyJson = remember(flow) { TrafficAnalyticsTracker.exportSingleFlowPrettyJson(flow) }
    val startTimeMs = remember(flow.startedAtMs) { TrafficAnalyticsTracker.formatTimeOfDayWithMillis(flow.startedAtMs) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .navigationBarsPadding()
    ) {
        // Clean full-screen top bar with Back, Host title, and Star button
        Surface(
            color = palette.card.copy(alpha = if (palette.isDark) 0.92f else 0.95f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.common.back,
                        color = palette.accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onBack)
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = flow.host,
                            color = palette.ink,
                            fontSize = 14.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${strings.engine.flowDetailTitle} · $serviceLabel",
                            color = palette.muted,
                            fontSize = 10.sp
                        )
                    }
                    Text(
                        text = if (isStarred) "★" else "☆",
                        color = if (isStarred) palette.warning else palette.muted,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onToggleStar)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(palette.hairline.copy(alpha = 0.7f))
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            AppleSegmentedControl(
                options = listOf(
                    strings.engine.flowTabSummary,
                    strings.engine.flowTabActions,
                    strings.engine.flowTabRaw
                ),
                selectedIndex = activeTab,
                onSelect = { activeTab = it },
                modifier = Modifier.fillMaxWidth()
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (activeTab) {
                0 -> {
                    item(key = "flow-copy-bar") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FlowCopyPill(strings.sheets.copyHost, onCopyHost, Modifier.weight(1f))
                            FlowCopyPill(strings.sheets.copyIp, onCopyIp, Modifier.weight(1f))
                            FlowCopyPill(strings.sheets.copyJson, onCopyJson, Modifier.weight(1f))
                        }
                    }

                    item(key = "flow-ratio") {
                        InsetGroupedCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(palette.accent.copy(alpha = 0.25f))
                                ) {
                                    val dlW = (flow.downloadBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    val ulW = (1f - dlW).coerceAtLeast(0f)
                                    if (dlW > 0f) Box(Modifier.weight(dlW.coerceAtLeast(0.02f)).height(8.dp).background(palette.success))
                                    if (ulW > 0f) Box(Modifier.weight(ulW.coerceAtLeast(0.02f)).height(8.dp).background(palette.accent))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "↓ ${ClashApiTelemetryClient.formatCompactBytes(flow.downloadBytes)} ($downPct%)",
                                        color = palette.success,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "↑ ${ClashApiTelemetryClient.formatCompactBytes(flow.uploadBytes)} (${100 - downPct}%)",
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    item(key = "flow-timing") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderRow(title = strings.engine.flowSectionTiming)
                            InsetGroupedCard {
                                InspectorKvRow(strings.sheets.flowDetailStartTime, startTimeMs)
                                InsetHairline(startIndent = 16.dp)
                                InspectorKvRow(
                                    strings.sheets.flowDetailDuration,
                                    if (flow.durationMs < 1000L) "${flow.durationMs}ms"
                                    else String.format(Locale.US, "%.2fs", flow.durationMs / 1000.0)
                                )
                                InsetHairline(startIndent = 16.dp)
                                InspectorKvRow(
                                    strings.sheets.flowDetailSpeed,
                                    if (flow.isActive && flow.rxBytesPerSec > 0L) {
                                        "↓ ${ClashApiTelemetryClient.formatCompactBytes(flow.rxBytesPerSec)}/s · ↑ ${ClashApiTelemetryClient.formatCompactBytes(flow.txBytesPerSec)}/s"
                                    } else {
                                        "${ClashApiTelemetryClient.formatCompactBytes(avgSpeed)}/s"
                                    },
                                    valueColor = if (flow.isActive) palette.success else palette.ink
                                )
                                InsetHairline(startIndent = 16.dp)
                                InspectorKvRow(
                                    strings.sheets.flowDetailStatus,
                                    buildString {
                                        append(if (flow.isActive) strings.engine.flowLiveBadge else strings.engine.flowClosedBadge)
                                        if (isSlow) append(" · ${strings.engine.slowBadge}")
                                        if (isTracker) append(" · ${strings.engine.trackerBadge}")
                                    },
                                    valueColor = when {
                                        isTracker -> palette.error
                                        isSlow -> palette.warning
                                        flow.isActive -> palette.success
                                        else -> palette.muted
                                    }
                                )
                            }
                        }
                    }

                    item(key = "flow-network") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderRow(title = strings.engine.flowSectionNetwork)
                            InsetGroupedCard {
                                if (flow.packageName.isNotBlank()) {
                                    InspectorKvRow(
                                        strings.sheets.flowDetailApp,
                                        "${flow.appName} (${flow.packageName})",
                                        valueColor = palette.accent
                                    )
                                    InsetHairline(startIndent = 16.dp)
                                }
                                InspectorKvRow(
                                    strings.sheets.flowDetailDestination,
                                    buildString {
                                        append(flow.destinationIp.ifBlank { flow.host })
                                        if (flow.port.isNotBlank()) append(":${flow.port}")
                                    }
                                )
                                if (flow.sourcePort > 0) {
                                    InsetHairline(startIndent = 16.dp)
                                    InspectorKvRow(strings.engine.flowSourcePort, flow.sourcePort.toString())
                                }
                                InsetHairline(startIndent = 16.dp)
                                InspectorKvRow(strings.engine.flowServiceLabel, "${flow.protocol} · $serviceLabel")
                                InsetHairline(startIndent = 16.dp)
                                InspectorKvRow(
                                    strings.sheets.flowDetailRoute,
                                    buildString {
                                        if (flow.rule.isNotBlank()) append("${flow.rule} → ")
                                        append(flow.target.uppercase(Locale.US))
                                    },
                                    valueColor = when {
                                        flow.target.equals("direct", true) -> palette.success
                                        flow.target.equals("reject", true) -> palette.error
                                        else -> palette.accent
                                    }
                                )
                            }
                        }
                    }
                }

                1 -> {
                    item(key = "flow-quick-rules") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SectionHeaderRow(title = strings.engine.flowSectionQuickRules)
                            AppleSegmentedControl(
                                options = listOf(strings.engine.ruleScopeExact, strings.engine.ruleScopeSuffix),
                                selectedIndex = if (useExactDomain) 0 else 1,
                                onSelect = { useExactDomain = it == 0 },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val ruleType = if (useExactDomain) RuleType.DOMAIN else RuleType.DOMAIN_SUFFIX
                            val targets = remember(activeProfile) {
                                buildList {
                                    add("PROXY")
                                    activeProfile?.groups?.forEach { add(it.label) }
                                    add("DIRECT")
                                    add("REJECT")
                                }.distinct()
                            }
                            InsetGroupedCard {
                                targets.forEachIndexed { idx, target ->
                                    val label = when (target) {
                                        "PROXY" -> strings.sheets.ruleSetProxy
                                        "DIRECT" -> strings.sheets.ruleSetDirect
                                        "REJECT" -> strings.sheets.ruleSetReject
                                        else -> strings.fmt(strings.sheets.ruleSetTargetTemplate, target)
                                    }
                                    Text(
                                        text = label,
                                        color = when (target) {
                                            "REJECT" -> palette.error
                                            "PROXY" -> palette.accent
                                            else -> palette.ink
                                        },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onCreateRule(ruleType, target) }
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                    if (idx < targets.lastIndex) InsetHairline(startIndent = 16.dp)
                                }
                            }
                        }
                    }

                    item(key = "flow-pivots") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SectionHeaderRow(title = strings.engine.flowSectionPivots)
                            InsetGroupedCard {
                                Text(
                                    text = strings.sheets.flowActionFilterHost,
                                    color = palette.accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = onPivotHost)
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                )
                                if (flow.packageName.isNotBlank()) {
                                    InsetHairline(startIndent = 16.dp)
                                    Text(
                                        text = strings.sheets.flowActionFilterApp,
                                        color = palette.accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onPivotApp)
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                    InsetHairline(startIndent = 16.dp)
                                    Text(
                                        text = if (isAppBypassed) strings.sheets.appActionBypassOn else strings.sheets.appActionBypassOff,
                                        color = if (isAppBypassed) palette.warning else palette.ink,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onToggleAppBypass)
                                            .padding(horizontal = 16.dp, vertical = 14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "flow-raw-actions") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FlowCopyPill(strings.sheets.copyJson, onCopyJson, Modifier.weight(1f))
                            FlowCopyPill(strings.engine.copyCsvRow, onCopyCsvRow, Modifier.weight(1f))
                        }
                    }
                    item(key = "flow-raw-json") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (palette.isDark) Color(0xFF14171D) else Color(0xFFF3F5F8),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = prettyJson,
                                color = palette.ink,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowCopyPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = palette.card,
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                color = palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InspectorKvRow(
    label: String,
    value: String,
    valueColor: Color = LocalSereinPalette.current.ink
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = palette.muted, fontSize = 12.sp)
        Spacer(modifier = Modifier.padding(horizontal = 6.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
