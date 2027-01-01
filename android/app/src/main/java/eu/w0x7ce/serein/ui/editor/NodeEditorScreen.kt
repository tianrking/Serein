package eu.w0x7ce.serein.ui.editor

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.data.GeoIpResult
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolSchemaCatalog
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.SchemaFieldInputType
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.ui.components.AppleCheckmark
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.CircularFlagIcon
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.PushSubpageTopBar
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.components.stripFlagEmojis
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import kotlinx.coroutines.launch
import java.util.UUID

private val REGION_CODES = listOf(
    "US", "JP", "HK", "SG", "GB", "DE", "KR", "TW", "NL", "CA",
    "FR", "AU", "CH", "SE", "FI", "IT", "PL", "RU", "IN", "VN", "TH", "TR", "CN", "UN"
)

@Composable
fun NodeEditorScreen(
    existingNode: NodeConfig?,
    snapshot: SereinSnapshot,
    allNodes: List<NodeConfig>,
    onCancel: () -> Unit,
    onSave: (NodeConfig, Set<String>) -> Unit,
    onProbeDraft: suspend (NodeConfig) -> Int,
    onDetectRegion: suspend (String) -> GeoIpResult? = { null },
    onCopyShareUri: (NodeConfig) -> Unit,
    onShowQrShare: (NodeConfig) -> Unit = {},
    onDuplicate: (NodeConfig) -> Unit,
    onDelete: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val scope = rememberCoroutineScope()
    val isNew = existingNode == null
    val stableId = remember(existingNode?.id) {
        existingNode?.id ?: "vault-${UUID.randomUUID().toString().take(8)}"
    }

    var protocol by remember(existingNode?.id) {
        mutableStateOf(existingNode?.protocol ?: ProtocolType.ANYTLS)
    }
    var engineId by remember(existingNode?.id) {
        mutableStateOf(existingNode?.engineId ?: protocol.defaultEngineId)
    }
    var countryCode by remember(existingNode?.id) {
        mutableStateOf(existingNode?.countryCode ?: "UN")
    }
    var countryManualOverride by remember(existingNode?.id) {
        mutableStateOf(existingNode?.countryManualOverride ?: false)
    }
    var resolvedIp by remember(existingNode?.id) {
        mutableStateOf(existingNode?.resolvedIp.orEmpty())
    }
    var regionLabel by remember(existingNode?.id) {
        mutableStateOf(existingNode?.regionLabel.orEmpty())
    }
    var isDetectingRegion by remember { mutableStateOf(false) }
    var showManualFlagPicker by remember { mutableStateOf(false) }
    var name by remember(existingNode?.id) {
        mutableStateOf(existingNode?.let { stripFlagEmojis(it.name) } ?: "")
    }
    var host by remember(existingNode?.id) {
        mutableStateOf(existingNode?.host ?: "")
    }
    var portText by remember(existingNode?.id) {
        mutableStateOf((existingNode?.port ?: ProtocolSchemaCatalog.schemaFor(protocol).defaultPort).toString())
    }
    var relayNodeId by remember(existingNode?.id) {
        mutableStateOf(existingNode?.relayNodeId)
    }
    var skipCertVerify by remember(existingNode?.id) {
        mutableStateOf(existingNode?.skipCertVerify ?: false)
    }
    var utlsFingerprint by remember(existingNode?.id) {
        mutableStateOf(existingNode?.utlsFingerprint ?: "chrome")
    }
    var tlsPadding by remember(existingNode?.id) {
        mutableStateOf(existingNode?.tlsPadding ?: "balanced")
    }

    val paramsMap = remember(existingNode?.id) {
        mutableStateMapOf<String, String>().apply {
            existingNode?.params?.let { putAll(it) }
            ProtocolSchemaCatalog.schemaFor(protocol).fields.forEach { field ->
                if (!containsKey(field.key) && field.defaultValue.isNotEmpty()) {
                    put(field.key, field.defaultValue)
                }
            }
        }
    }
    val revealedSecrets = remember { mutableStateMapOf<String, Boolean>() }

    val yamlProfiles = remember(snapshot.profiles) {
        snapshot.profiles.filter { it.type == ProfileType.YAML }
    }
    var mountedYamlIds by remember(existingNode?.id, yamlProfiles) {
        mutableStateOf(
            yamlProfiles
                .filter { existingNode != null && existingNode.id in it.injectedVaultIds }
                .map { it.id }
                .toSet()
        )
    }

    var isTestingConnectivity by remember { mutableStateOf(false) }
    var probeResultMs by remember { mutableStateOf<Int?>(existingNode?.latencyMs) }

    val schema = remember(protocol) { ProtocolSchemaCatalog.schemaFor(protocol) }
    val portInt = portText.toIntOrNull()
    val canSave = host.isNotBlank() && portInt != null && portInt in 1..65535

    LaunchedEffect(existingNode?.id) {
        if (existingNode != null && !countryManualOverride && existingNode.host.isNotBlank() &&
            (countryCode.equals("UN", true) || resolvedIp.isBlank())
        ) {
            isDetectingRegion = true
            onDetectRegion(existingNode.host)?.let { geo ->
                countryCode = geo.countryCode
                resolvedIp = geo.ip
                regionLabel = geo.regionLabel
            }
            isDetectingRegion = false
        }
    }

    fun buildDraft(): NodeConfig = NodeConfig(
        id = stableId,
        countryCode = countryCode,
        name = name.trim().ifEmpty { "${protocol.displayName} ${host.trim()}" },
        protocol = protocol,
        host = host.trim(),
        port = portInt ?: schema.defaultPort,
        engineId = engineId,
        latencyMs = probeResultMs,
        relayNodeId = relayNodeId,
        skipCertVerify = skipCertVerify,
        utlsFingerprint = utlsFingerprint,
        tlsPadding = tlsPadding,
        params = paramsMap.filterValues { it.isNotBlank() }.toMap(),
        countryManualOverride = countryManualOverride,
        resolvedIp = resolvedIp,
        regionLabel = regionLabel
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .navigationBarsPadding()
            .imePadding()
    ) {
        PushSubpageTopBar(
            title = if (isNew) strings.nodeEditor.titleNew else strings.nodeEditor.titleEdit,
            cancelLabel = strings.common.cancel,
            doneLabel = strings.common.save,
            doneEnabled = canSave,
            onCancel = onCancel,
            onDone = { onSave(buildDraft(), mountedYamlIds) }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Section 1: Protocol & Engine
            item(key = "node-proto-engine") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.nodeEditor.sectionProtocolEngine)
                    InsetGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = strings.nodeEditor.transportProtocol,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ProtocolType.entries.forEach { proto ->
                                    val selected = proto == protocol
                                    SelectChip(
                                        label = proto.displayName,
                                        selected = selected,
                                        onClick = {
                                            protocol = proto
                                            val nextSchema = ProtocolSchemaCatalog.schemaFor(proto)
                                            engineId = nextSchema.engineChoices.firstOrNull() ?: proto.defaultEngineId
                                            if (isNew) {
                                                portText = nextSchema.defaultPort.toString()
                                            }
                                            nextSchema.fields.forEach { f ->
                                                if (!paramsMap.containsKey(f.key) && f.defaultValue.isNotEmpty()) {
                                                    paramsMap[f.key] = f.defaultValue
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                            Text(
                                text = strings.models.protocolSubtitle(protocol, schema.subtitle),
                                color = palette.muted,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }

                        InsetHairline(startIndent = 16.dp)

                        // Driver Engine Picker
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.nodeEditor.driverEngine,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                schema.engineChoices.forEach { choiceId ->
                                    SelectChip(
                                        label = strings.models.engineNameById(choiceId),
                                        selected = choiceId == engineId,
                                        onClick = { engineId = choiceId }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Server & Connectivity Probe
            item(key = "node-server") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.nodeEditor.sectionServer)
                    InsetGroupedCard {
                        // Smart IP Auto-Region Card (collapsible manual override)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularFlagIcon(countryCode = countryCode, size = 28.dp)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isDetectingRegion) {
                                                strings.nodeEditor.regionDetecting
                                            } else {
                                                regionLabel.ifBlank { countryCode }
                                            },
                                            color = palette.ink,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(5.dp),
                                            color = (if (countryManualOverride) palette.warning else palette.accent)
                                                .copy(alpha = if (palette.isDark) 0.20f else 0.12f)
                                        ) {
                                            Text(
                                                text = if (countryManualOverride) {
                                                    strings.nodeEditor.regionManualBadge
                                                } else {
                                                    strings.nodeEditor.regionAutoBadge
                                                },
                                                color = if (countryManualOverride) palette.warning else palette.accent,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = resolvedIp.ifBlank { strings.nodeEditor.regionPendingHint },
                                        color = palette.muted,
                                        fontSize = 11.sp,
                                        fontFamily = if (resolvedIp.isNotBlank()) FontFamily.Monospace else FontFamily.SansSerif,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (host.isNotBlank()) {
                                    Text(
                                        text = strings.nodeEditor.regionDetectAction,
                                        color = if (isDetectingRegion) palette.muted else palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = !isDetectingRegion) {
                                                isDetectingRegion = true
                                                countryManualOverride = false
                                                scope.launch {
                                                    onDetectRegion(host.trim())?.let { geo ->
                                                        countryCode = geo.countryCode
                                                        resolvedIp = geo.ip
                                                        regionLabel = geo.regionLabel
                                                    }
                                                    isDetectingRegion = false
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = if (showManualFlagPicker) strings.common.hide else strings.nodeEditor.regionOverrideAction,
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showManualFlagPicker = !showManualFlagPicker }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                )
                            }

                            if (showManualFlagPicker) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    REGION_CODES.forEach { code ->
                                        val selected = code == countryCode.uppercase()
                                        Surface(
                                            onClick = {
                                                countryCode = code
                                                countryManualOverride = true
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) palette.accent.copy(alpha = 0.14f) else palette.secondary,
                                            border = if (selected) BorderStroke(1.dp, palette.accent) else null
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                CircularFlagIcon(countryCode = code, size = 16.dp)
                                                Text(
                                                    text = code,
                                                    color = if (selected) palette.accent else palette.ink,
                                                    fontSize = 11.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }
                                if (countryManualOverride && host.isNotBlank()) {
                                    Text(
                                        text = strings.nodeEditor.regionResetAuto,
                                        color = palette.accent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.clickable {
                                            countryManualOverride = false
                                            isDetectingRegion = true
                                            scope.launch {
                                                onDetectRegion(host.trim())?.let { geo ->
                                                    countryCode = geo.countryCode
                                                    resolvedIp = geo.ip
                                                    regionLabel = geo.regionLabel
                                                }
                                                isDetectingRegion = false
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        InsetHairline(startIndent = 16.dp)

                        LabeledFieldRow(
                            label = strings.nodeEditor.nodeName,
                            value = name,
                            placeholder = strings.nodeEditor.nodeNamePlaceholder,
                            onValueChange = { name = it }
                        )

                        InsetHairline(startIndent = 16.dp)

                        LabeledFieldRow(
                            label = strings.nodeEditor.serverAddress,
                            value = host,
                            placeholder = strings.nodeEditor.serverAddressPlaceholder,
                            monospace = true,
                            onValueChange = { host = it }
                        )

                        InsetHairline(startIndent = 16.dp)

                        LabeledFieldRow(
                            label = strings.nodeEditor.port,
                            value = portText,
                            placeholder = schema.defaultPort.toString(),
                            monospace = true,
                            keyboardType = KeyboardType.Number,
                            onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) }
                        )

                        InsetHairline(startIndent = 16.dp)

                        // Live Connectivity Test Button
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = canSave && !isTestingConnectivity) {
                                    isTestingConnectivity = true
                                    scope.launch {
                                        if (!countryManualOverride && (countryCode.equals("UN", true) || resolvedIp.isBlank())) {
                                            launch {
                                                isDetectingRegion = true
                                                onDetectRegion(host.trim())?.let { geo ->
                                                    countryCode = geo.countryCode
                                                    resolvedIp = geo.ip
                                                    regionLabel = geo.regionLabel
                                                }
                                                isDetectingRegion = false
                                            }
                                        }
                                        probeResultMs = onProbeDraft(buildDraft())
                                        isTestingConnectivity = false
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isTestingConnectivity) strings.nodeEditor.probeRunning else strings.nodeEditor.probeAction,
                                color = if (canSave && !isTestingConnectivity) palette.accent else palette.muted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            val resultText = when {
                                isTestingConnectivity -> strings.nodeEditor.probeStatusTesting
                                probeResultMs == null -> strings.nodeEditor.probeStatusUntested
                                probeResultMs!! < 0 -> strings.nodeEditor.probeStatusTimeout
                                else -> "${probeResultMs} ms"
                            }
                            val resultColor = when {
                                probeResultMs == null || isTestingConnectivity -> palette.muted
                                probeResultMs!! < 0 -> palette.error
                                else -> palette.success
                            }
                            Text(
                                text = resultText,
                                color = resultColor,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Section 3: Protocol Schema Params & Security
            item(key = "node-params") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.fmt(strings.nodeEditor.sectionParamsTemplate, protocol.displayName))
                    InsetGroupedCard {
                        schema.fields.forEach { field ->
                            val currentVal = paramsMap[field.key] ?: field.defaultValue
                            val localizedFieldLabel = strings.models.fieldLabel(protocol, field.key, field.label)
                            val localizedFieldPlaceholder = strings.models.fieldPlaceholder(protocol, field.key, field.placeholder)
                            when (field.inputType) {
                                SchemaFieldInputType.SELECT -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 13.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = localizedFieldLabel,
                                            color = palette.muted,
                                            fontSize = 12.sp
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            field.options.forEach { opt ->
                                                val displayOpt = opt.ifEmpty { strings.common.none }
                                                SelectChip(
                                                    label = displayOpt,
                                                    selected = currentVal == opt,
                                                    onClick = { paramsMap[field.key] = opt }
                                                )
                                            }
                                        }
                                    }
                                }

                                SchemaFieldInputType.PASSWORD -> {
                                    val revealed = revealedSecrets[field.key] == true
                                    LabeledFieldRow(
                                        label = localizedFieldLabel,
                                        value = currentVal,
                                        placeholder = localizedFieldPlaceholder,
                                        monospace = true,
                                        isPassword = !revealed,
                                        trailingActionText = if (revealed) strings.common.hide else strings.common.show,
                                        onTrailingAction = { revealedSecrets[field.key] = !revealed },
                                        onValueChange = { paramsMap[field.key] = it }
                                    )
                                }

                                else -> {
                                    LabeledFieldRow(
                                        label = localizedFieldLabel,
                                        value = currentVal,
                                        placeholder = localizedFieldPlaceholder,
                                        monospace = field.inputType == SchemaFieldInputType.NUMBER || field.key == "sni",
                                        keyboardType = if (field.inputType == SchemaFieldInputType.NUMBER) KeyboardType.Number else KeyboardType.Text,
                                        onValueChange = { paramsMap[field.key] = it }
                                    )
                                }
                            }
                            InsetHairline(startIndent = 16.dp)
                        }

                        if (schema.supportsTlsPadding) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.nodeEditor.tlsPaddingPolicy,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                                val paddingChoices = remember { listOf("minimal", "balanced", "aggressive") }
                                val paddingLabels = remember(strings) {
                                    listOf(
                                        strings.nodeEditor.paddingMinimal,
                                        strings.nodeEditor.paddingBalanced,
                                        strings.nodeEditor.paddingAggressive
                                    )
                                }
                                val selectedIdx = paddingChoices.indexOf(tlsPadding).coerceAtLeast(1)
                                AppleSegmentedControl(
                                    options = paddingLabels,
                                    selectedIndex = selectedIdx,
                                    onSelect = { tlsPadding = paddingChoices[it] }
                                )
                            }
                            InsetHairline(startIndent = 16.dp)
                        }

                        if (schema.supportsUtls) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = strings.nodeEditor.utlsFingerprint,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ProtocolSchemaCatalog.utlsFingerprints.forEach { fp ->
                                        SelectChip(
                                            label = fp,
                                            selected = fp == utlsFingerprint,
                                            onClick = { utlsFingerprint = fp }
                                        )
                                    }
                                }
                            }
                            InsetHairline(startIndent = 16.dp)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = strings.nodeEditor.allowInsecure,
                                    color = palette.ink,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = strings.nodeEditor.allowInsecureSubtitle,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                            }
                            AppleToggleSwitch(
                                checked = skipCertVerify,
                                onCheckedChange = { skipCertVerify = it },
                                small = true
                            )
                        }
                    }
                }
            }

            // Section 4: Chained Relay & Independent YAML Mount
            item(key = "node-relay-yaml") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.nodeEditor.sectionRelayYaml)
                    InsetGroupedCard {
                        val relayCandidates = remember(allNodes, stableId) {
                            allNodes.filter { it.id != stableId }
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.nodeEditor.relayNodeLabel,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                SelectChip(
                                    label = strings.nodeEditor.relayNone,
                                    selected = relayNodeId == null,
                                    onClick = { relayNodeId = null }
                                )
                                relayCandidates.forEach { candidate ->
                                    SelectChip(
                                        label = stripFlagEmojis(candidate.name),
                                        selected = relayNodeId == candidate.id,
                                        onClick = { relayNodeId = candidate.id }
                                    )
                                }
                            }
                        }

                        if (yamlProfiles.isNotEmpty()) {
                            yamlProfiles.forEach { profile ->
                                InsetHairline(startIndent = 16.dp)
                                val mounted = profile.id in mountedYamlIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = strings.fmt(strings.nodeEditor.injectIntoTemplate, profile.name),
                                            color = palette.ink,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = strings.nodeEditor.injectSubtitle,
                                            color = palette.muted,
                                            fontSize = 12.sp
                                        )
                                    }
                                    AppleToggleSwitch(
                                        checked = mounted,
                                        onCheckedChange = { checked ->
                                            mountedYamlIds = if (checked) {
                                                mountedYamlIds + profile.id
                                            } else {
                                                mountedYamlIds - profile.id
                                            }
                                        },
                                        small = true
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 5: Existing Node Actions
            if (existingNode != null) {
                item(key = "node-actions") {
                    InsetGroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopyShareUri(buildDraft()) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.nodeEditor.copyShareUri,
                                color = palette.accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "${protocol.shortBadge.lowercase()}://",
                                color = palette.muted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        InsetHairline(startIndent = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onShowQrShare(buildDraft()) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.nodeEditor.showQrShare,
                                color = palette.accent,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "QR",
                                color = palette.muted,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        InsetHairline(startIndent = 16.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDuplicate(buildDraft()) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = strings.nodeEditor.duplicateNode,
                                color = palette.ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        InsetHairline(startIndent = 16.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDelete(existingNode.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = strings.nodeEditor.deleteNode,
                                color = palette.error,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SelectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalSereinPalette.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) palette.accent else palette.secondary
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (selected) {
                AppleCheckmark(color = palette.onAccent, size = 12.dp)
            }
            Text(
                text = label,
                color = if (selected) palette.onAccent else palette.ink,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun LabeledFieldRow(
    label: String,
    value: String,
    placeholder: String,
    monospace: Boolean = false,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    trailingActionText: String? = null,
    onTrailingAction: (() -> Unit)? = null,
    onValueChange: (String) -> Unit
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(106.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = TextStyle(
                color = palette.ink,
                fontSize = 14.sp,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.SansSerif
            ),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = palette.muted.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                inner()
            }
        )
        if (trailingActionText != null && onTrailingAction != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = trailingActionText,
                color = palette.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTrailingAction
                    )
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }
}
