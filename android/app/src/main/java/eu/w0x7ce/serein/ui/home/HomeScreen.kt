package eu.w0x7ce.serein.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.PolicyGroup
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.ui.SereinUiState
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.CircularFlagIcon
import eu.w0x7ce.serein.ui.components.CompactTopNavBar
import eu.w0x7ce.serein.ui.components.InfoCircleIcon
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.QrScanNavIcon
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.components.SereinBadgeKind
import eu.w0x7ce.serein.ui.components.SereinDewdropMark
import eu.w0x7ce.serein.ui.components.SettingBadgeIcon
import eu.w0x7ce.serein.ui.components.stripFlagEmojis
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
import eu.w0x7ce.serein.vpn.TunnelStatus
import java.util.Locale

@Composable
fun HomeScreen(
    snapshot: SereinSnapshot,
    tunnelState: TunnelRuntimeState,
    uiState: SereinUiState,
    activeProfile: YamlProfile?,
    selectedNode: NodeConfig?,
    onOpenProfileSwitcher: () -> Unit,
    onOpenAddSheet: () -> Unit,
    onOpenImportYaml: () -> Unit,
    onCreateNewNode: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onImportClipboard: () -> Unit,
    onExitDemo: () -> Unit,
    onToggleTunnel: () -> Unit,
    onSelectRoutingMode: (RoutingMode) -> Unit,
    onSelectGroup: (String) -> Unit,
    onSelectPureFilter: (ProtocolType?) -> Unit,
    onProbeAll: () -> Unit,
    onSelectNode: (String) -> Unit,
    onEditNode: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val isEmptyState = snapshot.profiles.isEmpty() && snapshot.vaultNodes.isEmpty()
    val serverCount = remember(snapshot, activeProfile) {
        when {
            activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT -> snapshot.vaultNodes.size
            else -> (activeProfile.nodes + snapshot.vaultNodes.filter { it.id in activeProfile.injectedVaultIds })
                .distinctBy { it.id }.size
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Shadowrocket-grade Top Nav: 1-tap QR (left) · Profile Switcher (center) · + Add (right)
        CompactTopNavBar(
            leading = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenQrScanner),
                    contentAlignment = Alignment.Center
                ) {
                    QrScanNavIcon(color = palette.accent, size = 20.dp)
                }
            },
            center = {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenProfileSwitcher
                        )
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SereinDewdropMark(size = 15.dp, tint = palette.accent)
                    Text(
                        text = when {
                            isEmptyState -> strings.home.title
                            activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT -> strings.home.pureVaultMode
                            else -> activeProfile.name
                        },
                        color = palette.ink,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "▾",
                        color = palette.muted,
                        fontSize = 12.sp
                    )
                }
            },
            trailing = {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenAddSheet),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(16.dp)) {
                        val s = 2.dp.toPx()
                        drawLine(palette.accent, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), s, StrokeCap.Round)
                        drawLine(palette.accent, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), s, StrokeCap.Round)
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (snapshot.isDemoData) {
                item(key = "home-demo-banner") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.warning.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                        border = BorderStroke(0.5.dp, palette.warning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.home.demoBannerText,
                                color = palette.ink,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            )
                            Text(
                                text = strings.home.exitDemoAction,
                                color = palette.warning,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable(onClick = onExitDemo)
                            )
                        }
                    }
                }
            }

            // Compact Shadowrocket-Style Primary Control Panel
            item(key = "home-control-panel") {
                CompactControlPanel(
                    tunnelState = tunnelState,
                    elapsedSeconds = uiState.elapsedSeconds,
                    selectedNode = selectedNode,
                    routingMode = snapshot.settings.routingMode,
                    serverCount = serverCount,
                    isProbing = uiState.isProbing,
                    onToggleTunnel = onToggleTunnel,
                    onSelectRoutingMode = onSelectRoutingMode,
                    onProbeAll = onProbeAll,
                    onImportClipboard = onImportClipboard
                )
            }

            // Workspace: Clean iOS Add-Server List when empty, or high-density Server List when populated
            item(key = "home-workspace") {
                when {
                    isEmptyState -> {
                        CleanAddServerList(
                            onScanQr = onOpenQrScanner,
                            onImportClipboard = onImportClipboard,
                            onImportYaml = onOpenImportYaml,
                            onCreateNode = onCreateNewNode
                        )
                    }

                    activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT -> {
                        PureVaultWorkspace(
                            vaultNodes = snapshot.vaultNodes,
                            selectedNodeId = snapshot.activeVaultNodeId ?: selectedNode?.id,
                            protocolFilter = uiState.pureProtocolFilter,
                            onSelectFilter = onSelectPureFilter,
                            onSelectNode = onSelectNode,
                            onEditNode = onEditNode
                        )
                    }

                    else -> {
                        YamlPolicyWorkspace(
                            profile = activeProfile,
                            vaultNodes = snapshot.vaultNodes,
                            activeGroupKey = uiState.activeGroupKey,
                            onSelectGroup = onSelectGroup,
                            onSelectNode = onSelectNode,
                            onEditNode = onEditNode
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactControlPanel(
    tunnelState: TunnelRuntimeState,
    elapsedSeconds: Long,
    selectedNode: NodeConfig?,
    routingMode: RoutingMode,
    serverCount: Int,
    isProbing: Boolean,
    onToggleTunnel: () -> Unit,
    onSelectRoutingMode: (RoutingMode) -> Unit,
    onProbeAll: () -> Unit,
    onImportClipboard: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val dotColor by animateColorAsState(
        targetValue = when {
            tunnelState.status == TunnelStatus.CONNECTED && tunnelState.tunActive -> palette.success
            tunnelState.status == TunnelStatus.CONNECTED -> palette.warning
            tunnelState.status == TunnelStatus.CONNECTING || tunnelState.status == TunnelStatus.RECONNECTING -> palette.warning
            tunnelState.status == TunnelStatus.ERROR -> palette.error
            else -> palette.muted.copy(alpha = 0.42f)
        },
        animationSpec = tween(220),
        label = "statusDot"
    )
    val pulseAlpha by rememberInfiniteTransition(label = "liveDot").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "pulse"
    )

    InsetGroupedCard(cornerRadius = 16.dp) {
        // Row 1: Primary Toggle + Active Node
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedNode != null) {
                CircularFlagIcon(countryCode = selectedNode.countryCode, size = 28.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(palette.secondary),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedNode != null) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(if (tunnelState.isConnected) pulseAlpha else 1f)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                    }
                    Text(
                        text = selectedNode?.let { stripFlagEmojis(it.name) } ?: strings.home.noNodeSelected,
                        color = palette.ink,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val statusSubline = if (selectedNode == null) {
                    strings.home.selectNodePrompt
                } else if (tunnelState.isConnected && tunnelState.tunActive) {
                    "VPN · ${formatClock(elapsedSeconds)} · ↓ ${formatRate(tunnelState.rxBytesPerSec)} · ↑ ${formatRate(tunnelState.txBytesPerSec)}"
                } else if (tunnelState.isConnected) {
                    "SOCKS 127.0.0.1:${tunnelState.localSocksPort} · ${formatClock(elapsedSeconds)}"
                } else {
                    "${strings.tunnel.labelFor(tunnelState.status)} · ${selectedNode.protocol.shortBadge} · ${formatLatency(selectedNode.latencyMs, strings.home.latencyTimeout)}"
                }

                Text(
                    text = statusSubline,
                    color = when {
                        tunnelState.isConnected && tunnelState.tunActive -> palette.success
                        tunnelState.isConnected -> palette.warning
                        else -> palette.muted
                    },
                    fontSize = 11.sp,
                    fontFamily = if (tunnelState.isConnected) FontFamily.Monospace else FontFamily.SansSerif,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AppleToggleSwitch(
                checked = tunnelState.isActive,
                onCheckedChange = { onToggleTunnel() },
                small = false
            )
        }

        InsetHairline(startIndent = 16.dp)

        // Row 2: Routing Mode
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = strings.home.routingLabel,
                color = palette.ink,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            val modes = remember { listOf(RoutingMode.RULE, RoutingMode.GLOBAL, RoutingMode.DIRECT) }
            val labels = remember(strings) {
                listOf(strings.home.modeRule, strings.home.modeGlobal, strings.home.modeDirect)
            }
            AppleSegmentedControl(
                options = labels,
                selectedIndex = modes.indexOf(routingMode).coerceAtLeast(0),
                onSelect = { idx -> onSelectRoutingMode(modes[idx]) },
                modifier = Modifier.weight(1f)
            )
        }

        InsetHairline(startIndent = 16.dp)

        // Row 3: Quick Actions (Connectivity Test · Clipboard Import)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clickable(enabled = !isProbing && serverCount > 0, onClick = onProbeAll)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isProbing) strings.home.probing else strings.home.connectivityTest,
                    color = if (serverCount > 0 && !isProbing) palette.accent else palette.muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (serverCount > 0) {
                    Text(
                        text = serverCount.toString(),
                        color = palette.muted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            Box(
                modifier = Modifier
                    .width(0.5.dp)
                    .height(22.dp)
                    .background(palette.hairline)
            )

            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .height(44.dp)
                    .clickable(onClick = onImportClipboard)
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.home.clipboardImportCta,
                    color = palette.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun CleanAddServerList(
    onScanQr: () -> Unit,
    onImportClipboard: () -> Unit,
    onImportYaml: () -> Unit,
    onCreateNode: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeaderRow(title = strings.home.addServerSection)
        InsetGroupedCard(cornerRadius = 16.dp) {
            AddServerActionRow(
                kind = SereinBadgeKind.QR_CODE,
                tint = palette.success,
                title = strings.home.scanQrCta,
                subtitle = strings.sheets.addScanQrSubtitle,
                onClick = onScanQr
            )
            InsetHairline(startIndent = 58.dp)
            AddServerActionRow(
                kind = SereinBadgeKind.CLIPBOARD,
                tint = palette.warning,
                title = strings.home.clipboardImportCta,
                subtitle = strings.sheets.addClipboardSubtitle,
                onClick = onImportClipboard
            )
            InsetHairline(startIndent = 58.dp)
            AddServerActionRow(
                kind = SereinBadgeKind.YAML_DOC,
                tint = palette.accent,
                title = strings.home.importYamlCta,
                subtitle = strings.sheets.addImportYamlSubtitle,
                onClick = onImportYaml
            )
            InsetHairline(startIndent = 58.dp)
            AddServerActionRow(
                kind = SereinBadgeKind.PLUS_NODE,
                tint = palette.ink,
                title = strings.home.createNodeCta,
                subtitle = strings.sheets.addNewNodeSubtitle,
                onClick = onCreateNode
            )
        }
    }
}

@Composable
private fun AddServerActionRow(
    kind: SereinBadgeKind,
    tint: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingBadgeIcon(kind = kind, tint = tint, size = 32.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = title,
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        AppleChevron(size = 14.dp)
    }
}

@Composable
private fun PureVaultWorkspace(
    vaultNodes: List<NodeConfig>,
    selectedNodeId: String?,
    protocolFilter: ProtocolType?,
    onSelectFilter: (ProtocolType?) -> Unit,
    onSelectNode: (String) -> Unit,
    onEditNode: (String) -> Unit
) {
    val strings = LocalSereinStrings.current
    val availableProtocols = remember(vaultNodes) {
        vaultNodes.map { it.protocol }.distinct()
    }
    val filteredNodes = remember(vaultNodes, protocolFilter) {
        if (protocolFilter == null) vaultNodes
        else vaultNodes.filter { it.protocol == protocolFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (availableProtocols.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterPill(
                    label = strings.fmt(strings.home.allCountTemplate, vaultNodes.size),
                    selected = protocolFilter == null,
                    onClick = { onSelectFilter(null) }
                )
                availableProtocols.forEach { proto ->
                    FilterPill(
                        label = proto.shortBadge,
                        selected = protocolFilter == proto,
                        onClick = { onSelectFilter(proto) }
                    )
                }
            }
        } else {
            SectionHeaderRow(title = strings.fmt(strings.home.serverCountTemplate, filteredNodes.size))
        }

        InsetGroupedCard(cornerRadius = 16.dp) {
            filteredNodes.forEachIndexed { index, node ->
                CompactServerRow(
                    node = node,
                    isSelected = node.id == selectedNodeId,
                    isInjectedVault = false,
                    onSelect = { onSelectNode(node.id) },
                    onEdit = { onEditNode(node.id) }
                )
                if (index < filteredNodes.lastIndex) {
                    InsetHairline(startIndent = 56.dp)
                }
            }
        }
    }
}

@Composable
private fun YamlPolicyWorkspace(
    profile: YamlProfile,
    vaultNodes: List<NodeConfig>,
    activeGroupKey: String?,
    onSelectGroup: (String) -> Unit,
    onSelectNode: (String) -> Unit,
    onEditNode: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val currentGroup: PolicyGroup? = remember(profile.groups, activeGroupKey) {
        profile.groups.firstOrNull { it.key == activeGroupKey } ?: profile.groups.firstOrNull()
    }
    val vaultIds = remember(vaultNodes) { vaultNodes.map { it.id }.toSet() }
    val injectedVault = remember(vaultNodes, profile.injectedVaultIds) {
        vaultNodes.filter { it.id in profile.injectedVaultIds }
    }

    val displayNodes: List<NodeConfig> = remember(profile, currentGroup, injectedVault) {
        val byId = (profile.nodes + injectedVault).associateBy { it.id }
        val ordered = mutableListOf<NodeConfig>()
        currentGroup?.candidateNodeIds?.forEach { candidateId ->
            byId[candidateId]?.let { ordered += it }
        }
        injectedVault.forEach { vNode ->
            if (ordered.none { it.id == vNode.id }) ordered += vNode
        }
        if (ordered.isEmpty()) {
            ordered += profile.nodes
            ordered += injectedVault
        }
        ordered.distinctBy { it.id }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (profile.groups.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profile.groups.forEach { group ->
                    FilterPill(
                        label = group.label,
                        selected = group.key == currentGroup?.key,
                        onClick = { onSelectGroup(group.key) }
                    )
                }
            }
        } else {
            SectionHeaderRow(title = strings.fmt(strings.home.serverCountTemplate, displayNodes.size))
        }

        InsetGroupedCard(cornerRadius = 16.dp) {
            if (displayNodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.home.noGroupNodes,
                        color = palette.muted,
                        fontSize = 13.sp
                    )
                }
            } else {
                displayNodes.forEachIndexed { index, node ->
                    val isInjected = node.id in vaultIds && node.id in profile.injectedVaultIds
                    CompactServerRow(
                        node = node,
                        isSelected = node.id == currentGroup?.selectedNodeId,
                        isInjectedVault = isInjected,
                        onSelect = { onSelectNode(node.id) },
                        onEdit = { onEditNode(node.id) }
                    )
                    if (index < displayNodes.lastIndex) {
                        InsetHairline(startIndent = 56.dp)
                    }
                }
            }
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
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) palette.accent else palette.card,
        border = if (selected) null else BorderStroke(0.5.dp, palette.cardBorder)
    ) {
        Text(
            text = label,
            color = if (selected) palette.onAccent else palette.muted,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
        )
    }
}

/**
 * High-density Shadowrocket-style server row with left accent selection bar,
 * circular vector flag, compact protocol badge, monospace latency, and info disclosure button.
 */
@Composable
private fun CompactServerRow(
    node: NodeConfig,
    isSelected: Boolean,
    isInjectedVault: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val cleanName = remember(node.name) { stripFlagEmojis(node.name) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 6.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left selection accent bar
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(26.dp)
                .clip(CircleShape)
                .background(if (isSelected) palette.accent else palette.card)
        )

        Spacer(modifier = Modifier.width(8.dp))
        CircularFlagIcon(countryCode = node.countryCode, size = 28.dp)
        Spacer(modifier = Modifier.width(11.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = cleanName,
                color = if (isSelected) palette.accent else palette.ink,
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = palette.secondary
                ) {
                    Text(
                        text = node.protocol.shortBadge,
                        color = palette.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
                Text(
                    text = buildString {
                        append(node.host)
                        if (isInjectedVault) append(" · ${strings.home.badgeInjected}")
                        if (!node.relayNodeId.isNullOrBlank()) append(" · ${strings.home.badgeRelay}")
                    },
                    color = palette.muted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        val latencyColor = when {
            node.latencyMs == null -> palette.muted.copy(alpha = 0.65f)
            node.latencyMs < 0 -> palette.error
            node.latencyMs <= 120 -> palette.success
            node.latencyMs <= 260 -> palette.warning
            else -> palette.error
        }

        Text(
            text = formatLatency(node.latencyMs, strings.home.latencyTimeout),
            color = latencyColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )

        Box(
            modifier = Modifier
                .padding(start = 6.dp)
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onEdit),
            contentAlignment = Alignment.Center
        ) {
            InfoCircleIcon(color = palette.accent.copy(alpha = 0.85f), size = 19.dp)
        }
    }
}

private fun formatLatency(ms: Int?, timeoutLabel: String): String = when {
    ms == null -> "—"
    ms < 0 -> timeoutLabel
    else -> "$ms ms"
}

private fun formatRate(bytesPerSec: Long): String = when {
    bytesPerSec <= 0L -> "0 B/s"
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
}

private fun formatClock(totalSeconds: Long): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}
