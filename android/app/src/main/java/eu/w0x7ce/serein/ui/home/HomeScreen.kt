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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import eu.w0x7ce.serein.ui.components.AppleCheckmark
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.CircularFlagIcon
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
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
    onLoadDemo: () -> Unit,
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Apple-Style Large Header
        item(key = "home-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onOpenProfileSwitcher
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        SereinDewdropMark(size = 15.dp, tint = palette.accent)
                        Text(
                            text = when {
                                isEmptyState -> strings.home.notConfigured
                                activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT -> strings.home.pureVaultMode
                                else -> activeProfile.name
                            },
                            color = palette.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "▾",
                            color = palette.muted,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = strings.home.title,
                        color = palette.ink,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    )
                }

                // Clean top-right + button
                Surface(
                    onClick = onOpenAddSheet,
                    shape = CircleShape,
                    color = palette.card,
                    border = BorderStroke(0.5.dp, palette.cardBorder),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Canvas(modifier = Modifier.size(14.dp)) {
                            val stroke = 1.8.dp.toPx()
                            drawLine(
                                color = palette.ink,
                                start = Offset(size.width / 2f, 0f),
                                end = Offset(size.width / 2f, size.height),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = palette.ink,
                                start = Offset(0f, size.height / 2f),
                                end = Offset(size.width, size.height / 2f),
                                strokeWidth = stroke,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        // Optional Demo Preview Banner (only when user explicitly loaded demo preview)
        if (snapshot.isDemoData) {
            item(key = "home-demo-banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = palette.warning.copy(alpha = if (palette.isDark) 0.16f else 0.12f),
                    border = BorderStroke(0.5.dp, palette.warning.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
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

        // Serene Primary Control Card
        item(key = "home-hero") {
            PrimaryControlCard(
                tunnelState = tunnelState,
                elapsedSeconds = uiState.elapsedSeconds,
                selectedNode = selectedNode,
                routingMode = snapshot.settings.routingMode,
                onToggleTunnel = onToggleTunnel,
                onSelectRoutingMode = onSelectRoutingMode
            )
        }

        // Adaptive Workspace
        item(key = "home-workspace") {
            when {
                isEmptyState -> {
                    EmptyOnboardingWorkspace(
                        onImportYaml = onOpenImportYaml,
                        onCreateNode = onCreateNewNode,
                        onScanQr = onOpenQrScanner,
                        onImportClipboard = onImportClipboard,
                        onLoadDemo = onLoadDemo
                    )
                }

                activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT -> {
                    PureVaultWorkspace(
                        vaultNodes = snapshot.vaultNodes,
                        selectedNodeId = snapshot.activeVaultNodeId ?: selectedNode?.id,
                        protocolFilter = uiState.pureProtocolFilter,
                        isProbing = uiState.isProbing,
                        onSelectFilter = onSelectPureFilter,
                        onProbeAll = onProbeAll,
                        onSelectNode = onSelectNode,
                        onEditNode = onEditNode,
                        onCreateNode = onCreateNewNode
                    )
                }

                else -> {
                    YamlPolicyWorkspace(
                        profile = activeProfile,
                        vaultNodes = snapshot.vaultNodes,
                        activeGroupKey = uiState.activeGroupKey,
                        isProbing = uiState.isProbing,
                        onSelectGroup = onSelectGroup,
                        onProbeAll = onProbeAll,
                        onSelectNode = onSelectNode,
                        onEditNode = onEditNode
                    )
                }
            }
        }
    }
}

@Composable
private fun PrimaryControlCard(
    tunnelState: TunnelRuntimeState,
    elapsedSeconds: Long,
    selectedNode: NodeConfig?,
    routingMode: RoutingMode,
    onToggleTunnel: () -> Unit,
    onSelectRoutingMode: (RoutingMode) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val dotColor by animateColorAsState(
        targetValue = when (tunnelState.status) {
            TunnelStatus.CONNECTED -> palette.success
            TunnelStatus.CONNECTING, TunnelStatus.RECONNECTING -> palette.warning
            TunnelStatus.ERROR -> palette.error
            TunnelStatus.DISCONNECTED -> palette.muted.copy(alpha = 0.40f)
        },
        animationSpec = tween(260),
        label = "statusDot"
    )

    val pulseAlpha by rememberInfiniteTransition(label = "liveDot").animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
        label = "pulse"
    )
    val cardBorderColor by animateColorAsState(
        targetValue = if (tunnelState.isConnected) {
            palette.success.copy(alpha = 0.34f)
        } else {
            palette.cardBorder
        },
        animationSpec = tween(260),
        label = "heroBorder"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = palette.card,
        border = BorderStroke(if (tunnelState.isConnected) 0.9.dp else 0.5.dp, cardBorderColor),
        shadowElevation = if (palette.isDark) 0.dp else 5.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = if (tunnelState.isConnected) {
                        Brush.radialGradient(
                            colors = listOf(palette.success.copy(alpha = if (palette.isDark) 0.14f else 0.08f), Color.Transparent),
                            center = Offset(780f, 40f),
                            radius = 480f
                        )
                    } else {
                        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                    }
                )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(if (tunnelState.isConnected) pulseAlpha else 1f)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                            Text(
                                text = strings.tunnel.labelFor(tunnelState.status),
                                color = if (tunnelState.isConnected) palette.ink else palette.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (tunnelState.isConnected) {
                                Text(
                                    text = formatClock(elapsedSeconds),
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (selectedNode != null) {
                                CircularFlagIcon(countryCode = selectedNode.countryCode, size = 20.dp)
                            }
                            Text(
                                text = selectedNode?.let { stripFlagEmojis(it.name) } ?: strings.home.noNodeSelected,
                                color = palette.ink,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        val metaText = remember(selectedNode, tunnelState.isConnected, tunnelState.rxBytesPerSec, strings) {
                            if (selectedNode == null) {
                                strings.home.selectNodePrompt
                            } else {
                                val latencyStr = formatLatency(selectedNode.latencyMs, strings.home.latencyTimeout)
                                val base = "${selectedNode.protocol.displayName} · $latencyStr"
                                if (tunnelState.isConnected) {
                                    val rate = if (tunnelState.rxBytesPerSec > 0L) {
                                        formatRate(tunnelState.rxBytesPerSec)
                                    } else {
                                        "0.0 KB/s"
                                    }
                                    "$base · ↓ $rate"
                                } else {
                                    base
                                }
                            }
                        }

                        Text(
                            text = metaText,
                            color = palette.muted,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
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

                // Quiet 3-Way Segmented Control
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp, top = 2.dp)
                ) {
                    val modes = remember { listOf(RoutingMode.RULE, RoutingMode.GLOBAL, RoutingMode.DIRECT) }
                    val labels = remember(strings) {
                        listOf(strings.home.modeRule, strings.home.modeGlobal, strings.home.modeDirect)
                    }
                    val selectedIndex = modes.indexOf(routingMode).coerceAtLeast(0)
                    AppleSegmentedControl(
                        options = labels,
                        selectedIndex = selectedIndex,
                        onSelect = { idx -> onSelectRoutingMode(modes[idx]) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyOnboardingWorkspace(
    onImportYaml: () -> Unit,
    onCreateNode: () -> Unit,
    onScanQr: () -> Unit,
    onImportClipboard: () -> Unit,
    onLoadDemo: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    InsetGroupedCard(cornerRadius = 24.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.11f)),
                contentAlignment = Alignment.Center
            ) {
                SereinDewdropMark(size = 32.dp, tint = palette.accent)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = strings.home.emptyTitle,
                    color = palette.ink,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = strings.home.emptyBody,
                    color = palette.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Refined 2x2 Quick-Start Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickStartTile(
                    title = strings.home.importYamlCta,
                    kind = SereinBadgeKind.YAML_DOC,
                    tint = palette.accent,
                    onClick = onImportYaml,
                    modifier = Modifier.weight(1f)
                )
                QuickStartTile(
                    title = strings.home.scanQrCta,
                    kind = SereinBadgeKind.QR_CODE,
                    tint = palette.success,
                    onClick = onScanQr,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickStartTile(
                    title = strings.home.clipboardImportCta,
                    kind = SereinBadgeKind.CLIPBOARD,
                    tint = palette.warning,
                    onClick = onImportClipboard,
                    modifier = Modifier.weight(1f)
                )
                QuickStartTile(
                    title = strings.home.createNodeCta,
                    kind = SereinBadgeKind.PLUS_NODE,
                    tint = palette.ink,
                    onClick = onCreateNode,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = strings.home.loadDemoCta,
                color = palette.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onLoadDemo
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun QuickStartTile(
    title: String,
    kind: SereinBadgeKind,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSereinPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = palette.recessed,
        border = BorderStroke(0.5.dp, palette.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SettingBadgeIcon(kind = kind, tint = tint, size = 32.dp)
            Text(
                text = title,
                color = palette.ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PureVaultWorkspace(
    vaultNodes: List<NodeConfig>,
    selectedNodeId: String?,
    protocolFilter: ProtocolType?,
    isProbing: Boolean,
    onSelectFilter: (ProtocolType?) -> Unit,
    onProbeAll: () -> Unit,
    onSelectNode: (String) -> Unit,
    onEditNode: (String) -> Unit,
    onCreateNode: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val availableProtocols = remember(vaultNodes) {
        vaultNodes.map { it.protocol }.distinct()
    }
    val filteredNodes = remember(vaultNodes, protocolFilter) {
        if (protocolFilter == null) vaultNodes
        else vaultNodes.filter { it.protocol == protocolFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnderlineTabItem(
                    label = strings.fmt(strings.home.allCountTemplate, vaultNodes.size),
                    selected = protocolFilter == null,
                    onClick = { onSelectFilter(null) }
                )
                availableProtocols.forEach { proto ->
                    UnderlineTabItem(
                        label = proto.displayName,
                        selected = protocolFilter == proto,
                        onClick = { onSelectFilter(proto) }
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (isProbing) strings.home.probing else strings.home.probe,
                color = if (isProbing) palette.muted else palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable(
                        enabled = !isProbing && vaultNodes.isNotEmpty(),
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onProbeAll
                    )
                    .padding(vertical = 4.dp)
            )
        }

        if (filteredNodes.isEmpty()) {
            InsetGroupedCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = strings.home.noVaultNodesTitle,
                        color = palette.ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.home.noVaultNodesBody,
                        color = palette.muted,
                        fontSize = 12.sp
                    )
                    Text(
                        text = strings.home.newNodeAction,
                        color = palette.accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clickable(onClick = onCreateNode)
                            .padding(top = 4.dp)
                    )
                }
            }
        } else {
            InsetGroupedCard {
                filteredNodes.forEachIndexed { index, node ->
                    NodeRow(
                        node = node,
                        isSelected = node.id == selectedNodeId,
                        isInjectedVault = false,
                        onSelect = { onSelectNode(node.id) },
                        onEdit = { onEditNode(node.id) }
                    )
                    if (index < filteredNodes.lastIndex) {
                        InsetHairline(startIndent = 60.dp)
                    }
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
    isProbing: Boolean,
    onSelectGroup: (String) -> Unit,
    onProbeAll: () -> Unit,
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
        // Put injected vault nodes first or in group candidates cleanly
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (profile.groups.isEmpty()) {
                    UnderlineTabItem(
                        label = strings.home.allNodes,
                        selected = true,
                        onClick = {}
                    )
                } else {
                    profile.groups.forEach { group ->
                        UnderlineTabItem(
                            label = group.label,
                            selected = group.key == currentGroup?.key,
                            onClick = { onSelectGroup(group.key) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = if (isProbing) strings.home.probing else strings.home.probe,
                color = if (isProbing) palette.muted else palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clickable(
                        enabled = !isProbing && displayNodes.isNotEmpty(),
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onProbeAll
                    )
                    .padding(vertical = 4.dp)
            )
        }

        InsetGroupedCard {
            if (displayNodes.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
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
                    NodeRow(
                        node = node,
                        isSelected = node.id == currentGroup?.selectedNodeId,
                        isInjectedVault = isInjected,
                        onSelect = { onSelectNode(node.id) },
                        onEdit = { onEditNode(node.id) }
                    )
                    if (index < displayNodes.lastIndex) {
                        InsetHairline(startIndent = 60.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun UnderlineTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val textColor by animateColorAsState(
        targetValue = if (selected) palette.ink else palette.muted,
        animationSpec = tween(160),
        label = "tabColor"
    )
    Column(
        modifier = Modifier
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(if (selected) 20.dp else 0.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (selected) palette.accent else palette.canvas)
        )
    }
}

@Composable
private fun NodeRow(
    node: NodeConfig,
    isSelected: Boolean,
    isInjectedVault: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val cleanName = remember(node.name) { stripFlagEmojis(node.name) }
    val subtitle = remember(node.protocol, isInjectedVault, node.relayNodeId, strings) {
        buildString {
            append(node.protocol.displayName)
            if (isInjectedVault) append(" · ${strings.home.badgeInjected}")
            if (!node.relayNodeId.isNullOrBlank()) append(" · ${strings.home.badgeRelay}")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularFlagIcon(countryCode = node.countryCode, size = 32.dp)

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = cleanName,
                    color = palette.ink,
                    fontSize = 15.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isSelected) {
                    AppleCheckmark(color = palette.accent, size = 14.dp)
                }
            }
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        val latencyColor = when {
            node.latencyMs == null -> palette.muted.copy(alpha = 0.7f)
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
                .padding(start = 4.dp)
                .size(32.dp)
                .clip(CircleShape)
                .clickable(onClick = onEdit),
            contentAlignment = Alignment.Center
        ) {
            AppleChevron(size = 15.dp)
        }
    }
}

private fun formatLatency(latencyMs: Int?, timeoutLabel: String): String = when {
    latencyMs == null -> "—"
    latencyMs < 0 -> timeoutLabel
    else -> "$latencyMs ms"
}

private fun formatClock(totalSeconds: Long): String {
    val hrs = totalSeconds / 3600
    val mins = (totalSeconds % 3600) / 60
    val secs = totalSeconds % 60
    return if (hrs > 0) {
        String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format(Locale.US, "%02d:%02d", mins, secs)
    }
}

private fun formatRate(bytesPerSec: Long): String = when {
    bytesPerSec < 1024L -> "$bytesPerSec B/s"
    bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
}
