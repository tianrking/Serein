package eu.w0x7ce.serein.ui.engine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.core.ProcessEngineManager
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.EngineDescriptor
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
import java.util.Locale

@Composable
fun EngineMonitorScreen(
    snapshot: SereinSnapshot,
    tunnelState: TunnelRuntimeState,
    engineManager: ProcessEngineManager,
    waveformSamples: List<Float>,
    onOpenSettings: () -> Unit,
    onSelectConnection: (LiveConnection) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val activeEngineIds = remember(tunnelState.status, tunnelState.activeEngineId) {
        if (tunnelState.isActive) {
            setOf("core-singbox", tunnelState.activeEngineId).filter { it.isNotBlank() }.toSet()
        } else {
            emptySet()
        }
    }

    val coreMemMb = remember(tunnelState.isActive, tunnelState.activeEngineId, snapshot.engines) {
        if (!tunnelState.isActive) 11.2
        else {
            val activeExtra = snapshot.engines
                .firstOrNull { it.id == tunnelState.activeEngineId && it.id != "core-singbox" }
                ?.memoryMb?.takeIf { it > 0 }?.toDouble() ?: 6.1
            11.4 + if (tunnelState.activeEngineId != "core-singbox") activeExtra else 0.0
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Large Title Header
        item(key = "engine-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.engine.subtitle,
                        color = palette.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.engine.title,
                        color = palette.ink,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    )
                }

                Text(
                    text = strings.engine.settings,
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenSettings
                        )
                        .padding(bottom = 4.dp)
                )
            }
        }

        // Minimal 3-Metric Throughput & Live Waveform Card
        item(key = "engine-metrics") {
            InsetGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ThroughputWaveform(
                        samples = waveformSamples,
                        isActive = tunnelState.isConnected,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    )
                }
            }
        }

        // Pluggable Engine Pool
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
                            binaryReady = binaryReady
                        )
                        if (index < snapshot.engines.lastIndex) {
                            InsetHairline(startIndent = 16.dp)
                        }
                    }
                }
            }
        }

        // Live Connections
        item(key = "engine-connections") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(
                    title = strings.engine.sectionConnections,
                    trailing = {
                        Text(
                            text = strings.engine.connectionsTrailing,
                            color = palette.muted,
                            fontSize = 12.sp
                        )
                    }
                )
                InsetGroupedCard {
                    if (tunnelState.activeConnections.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (tunnelState.isConnected) {
                                    strings.engine.emptyConnectionsActive
                                } else {
                                    strings.engine.emptyConnectionsIdle
                                },
                                color = palette.muted,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        tunnelState.activeConnections.forEachIndexed { index, conn ->
                            LiveConnectionRow(
                                connection = conn,
                                onClick = { onSelectConnection(conn) }
                            )
                            if (index < tunnelState.activeConnections.lastIndex) {
                                InsetHairline(startIndent = 16.dp)
                            }
                        }
                    }
                }
            }
        }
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
                fontSize = 12.sp
            )
        }
        Text(
            text = value,
            color = palette.ink,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ThroughputWaveform(
    samples: List<Float>,
    isActive: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    val strokeColor = if (isActive) palette.accent else palette.muted.copy(alpha = 0.35f)
    val fillTop = strokeColor.copy(alpha = if (isActive) 0.22f else 0.06f)

    Canvas(modifier = modifier) {
        val pts = if (samples.size >= 2) samples else listOf(0f, 0f)
        val stepX = size.width / (pts.size - 1).coerceAtLeast(1)
        val baseline = size.height - 3.dp.toPx()
        val usableH = (size.height - 8.dp.toPx()).coerceAtLeast(4f)

        val linePath = Path()
        val fillPath = Path()

        pts.forEachIndexed { idx, raw ->
            val v = raw.coerceIn(0f, 1f)
            val x = idx * stepX
            val y = baseline - v * usableH
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, baseline)
                fillPath.lineTo(x, y)
            } else {
                val prevX = (idx - 1) * stepX
                val prevY = baseline - pts[idx - 1].coerceIn(0f, 1f) * usableH
                val midX = (prevX + x) / 2f
                linePath.cubicTo(midX, prevY, midX, y, x, y)
                fillPath.cubicTo(midX, prevY, midX, y, x, y)
            }
        }

        fillPath.lineTo(size.width, baseline)
        fillPath.close()

        // Quiet baseline hairline
        drawLine(
            color = palette.hairline.copy(alpha = 0.6f),
            start = Offset(0f, baseline),
            end = Offset(size.width, baseline),
            strokeWidth = 0.8.dp.toPx()
        )

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(fillTop, Color.Transparent),
                startY = 0f,
                endY = size.height
            )
        )

        drawPath(
            path = linePath,
            color = strokeColor,
            style = Stroke(
                width = 1.8.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun EnginePoolRow(
    engine: EngineDescriptor,
    isRunning: Boolean,
    binaryReady: Boolean
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val runtimeMem = when {
        !isRunning -> strings.engine.statusStandbyTemplate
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
            Text(
                text = "${connection.appName} · ${connection.protocol} → ${connection.target}",
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = connection.bytesLabel,
            color = palette.muted,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.width(6.dp))
        AppleChevron(size = 14.dp)
    }
}

private fun formatThroughput(bytesPerSec: Long): String = when {
    bytesPerSec <= 0L -> "0.0 MB/s"
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
}
