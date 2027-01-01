package eu.w0x7ce.serein.ui.editor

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.data.RuleEvalInput
import eu.w0x7ce.serein.data.RuleEvaluator
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.ProtocolSchemaCatalog
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.ui.components.AppleSegmentedControl
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.PushSubpageTopBar
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.components.stripFlagEmojis
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import java.util.UUID

@Composable
fun RuleEditorScreen(
    existingRule: RoutingRule?,
    activeProfile: YamlProfile?,
    snapshot: SereinSnapshot,
    onCancel: () -> Unit,
    onSave: (RoutingRule, Boolean) -> Unit,
    onDelete: (String, Boolean) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val isNew = existingRule == null
    val stableId = remember(existingRule?.id) {
        existingRule?.id ?: "rule-${UUID.randomUUID().toString().take(8)}"
    }

    var ruleType by remember(existingRule?.id) {
        mutableStateOf(existingRule?.type ?: RuleType.DOMAIN_REGEX)
    }
    var pattern by remember(existingRule?.id) {
        mutableStateOf(existingRule?.pattern ?: """^(.+\.)?(openai|chatgpt|claude)\.com$""")
    }
    var target by remember(existingRule?.id) {
        mutableStateOf(
            existingRule?.target
                ?: activeProfile?.groups?.firstOrNull()?.label
                ?: "DIRECT"
        )
    }
    var isGlobal by remember(existingRule?.id) {
        mutableStateOf(existingRule?.isGlobal ?: (activeProfile == null))
    }
    var priorityTop by remember(existingRule?.id) {
        mutableStateOf(existingRule?.priorityTop ?: true)
    }
    var noResolve by remember(existingRule?.id) {
        mutableStateOf(existingRule?.noResolve ?: false)
    }
    var note by remember(existingRule?.id) {
        mutableStateOf(existingRule?.note ?: "")
    }

    // Live Regex Sandbox test domains
    val sandboxDomains = remember {
        mutableStateListOf(
            "chat.openai.com",
            "api.claude.ai",
            "ads.example.com",
            "baidu.com"
        )
    }
    var newSandboxDomain by remember { mutableStateOf("") }

    val regexValidation = remember(ruleType, pattern) {
        if (ruleType == RuleType.DOMAIN_REGEX) RuleEvaluator.validateRegex(pattern) else null
    }
    val canSave = pattern.isNotBlank() &&
        target.isNotBlank() &&
        (ruleType != RuleType.DOMAIN_REGEX || regexValidation?.isValid == true)

    val targetOptions = remember(activeProfile, snapshot.vaultNodes) {
        buildList {
            activeProfile?.groups?.forEach { add(it.label) }
            add("DIRECT")
            add("REJECT")
            add("REJECT-DROP")
            snapshot.vaultNodes.forEach { add(stripFlagEmojis(it.name)) }
        }.distinct()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .navigationBarsPadding()
            .imePadding()
    ) {
        PushSubpageTopBar(
            title = if (isNew) strings.ruleEditor.titleNew else strings.ruleEditor.titleEdit,
            cancelLabel = strings.common.cancel,
            doneLabel = strings.common.save,
            doneEnabled = canSave,
            onCancel = onCancel,
            onDone = {
                val rule = RoutingRule(
                    id = stableId,
                    type = ruleType,
                    pattern = pattern.trim(),
                    target = target.trim(),
                    enabled = existingRule?.enabled ?: true,
                    noResolve = if (ruleType.supportsNoResolve) noResolve else false,
                    isGlobal = isGlobal,
                    priorityTop = priorityTop,
                    note = note.trim()
                )
                onSave(rule, isGlobal)
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Rule Type (All 10 RuleTypes)
            item(key = "rule-type") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.ruleEditor.sectionType)
                    InsetGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RuleType.entries.forEach { type ->
                                    SelectChip(
                                        label = "${strings.models.ruleTypeLabel(type)} (${type.clashName})",
                                        selected = type == ruleType,
                                        onClick = { ruleType = type }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Pattern & Live Regex Sandbox
            item(key = "rule-pattern") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(
                        title = strings.ruleEditor.sectionPattern,
                        trailing = {
                            if (ruleType == RuleType.DOMAIN_REGEX && regexValidation != null) {
                                Text(
                                    text = if (regexValidation.isValid) strings.ruleEditor.regexValid else strings.ruleEditor.regexInvalid,
                                    color = if (regexValidation.isValid) palette.success else palette.error,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    )

                    InsetGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.secondary)
                                    .padding(horizontal = 12.dp, vertical = 12.dp)
                            ) {
                                BasicTextField(
                                    value = pattern,
                                    onValueChange = { pattern = it },
                                    textStyle = TextStyle(
                                        color = palette.ink,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (pattern.isEmpty()) {
                                            Text(
                                                text = placeholderForRuleType(ruleType),
                                                color = palette.muted.copy(alpha = 0.65f),
                                                fontSize = 13.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }

                            if (ruleType == RuleType.DOMAIN_REGEX && regexValidation != null && !regexValidation.isValid) {
                                Text(
                                    text = if (pattern.isBlank()) {
                                        strings.ruleEditor.regexEmptyError
                                    } else {
                                        regexValidation.error ?: strings.ruleEditor.regexInvalidFallback
                                    },
                                    color = palette.error,
                                    fontSize = 12.sp
                                )
                            }

                            if (ruleType == RuleType.DOMAIN_REGEX) {
                                Text(
                                    text = strings.ruleEditor.regexPresets,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ProtocolSchemaCatalog.regexPresets.forEach { preset ->
                                        Surface(
                                            onClick = {
                                                pattern = preset.pattern
                                                if (preset.recommendedTarget in targetOptions) {
                                                    target = preset.recommendedTarget
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = palette.secondary
                                        ) {
                                            Text(
                                                text = strings.models.presetLabel(preset.id, preset.label),
                                                color = palette.ink,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Multi-Domain Live Regex Sandbox
                        if (ruleType == RuleType.DOMAIN_REGEX) {
                            InsetHairline(startIndent = 16.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = strings.ruleEditor.sandboxTitle,
                                    color = palette.ink,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                val previewRule = RoutingRule(
                                    id = "preview",
                                    type = RuleType.DOMAIN_REGEX,
                                    pattern = pattern,
                                    target = target
                                )

                                sandboxDomains.forEachIndexed { idx, domain ->
                                    val res = RuleEvaluator.evaluate(
                                        input = RuleEvalInput(host = domain),
                                        rules = listOf(previewRule)
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = domain,
                                            color = palette.ink,
                                            fontSize = 12.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (res.matched) strings.ruleEditor.sandboxHit else strings.ruleEditor.sandboxMiss,
                                            color = if (res.matched) palette.success else palette.muted,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (idx < sandboxDomains.lastIndex) {
                                        InsetHairline(startIndent = 0.dp)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(palette.secondary)
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                    ) {
                                        BasicTextField(
                                            value = newSandboxDomain,
                                            onValueChange = { newSandboxDomain = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = palette.ink,
                                                fontSize = 12.sp,
                                                fontFamily = FontFamily.Monospace
                                            ),
                                            cursorBrush = SolidColor(palette.accent),
                                            modifier = Modifier.fillMaxWidth(),
                                            decorationBox = { inner ->
                                                if (newSandboxDomain.isEmpty()) {
                                                    Text(
                                                        text = strings.ruleEditor.sandboxPlaceholder,
                                                        color = palette.muted.copy(alpha = 0.7f),
                                                        fontSize = 12.sp
                                                    )
                                                }
                                                inner()
                                            }
                                        )
                                    }
                                    Surface(
                                        onClick = {
                                            val clean = newSandboxDomain.trim()
                                            if (clean.isNotEmpty() && clean !in sandboxDomains) {
                                                sandboxDomains.add(0, clean)
                                                newSandboxDomain = ""
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = palette.accent
                                    ) {
                                        Text(
                                            text = strings.common.add,
                                            color = palette.onAccent,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Target, Scope, Priority & Note
            item(key = "rule-target-scope") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.ruleEditor.sectionTargetScope)
                    InsetGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.ruleEditor.targetLabel,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                targetOptions.forEach { option ->
                                    SelectChip(
                                        label = option,
                                        selected = option == target,
                                        onClick = { target = option }
                                    )
                                }
                            }
                        }

                        InsetHairline(startIndent = 16.dp)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.ruleEditor.scopeLabel,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            AppleSegmentedControl(
                                options = listOf(strings.ruleEditor.scopeCurrent, strings.ruleEditor.scopeGlobal),
                                selectedIndex = if (isGlobal) 1 else 0,
                                onSelect = { isGlobal = it == 1 }
                            )
                        }

                        InsetHairline(startIndent = 16.dp)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.ruleEditor.priorityLabel,
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                            AppleSegmentedControl(
                                options = listOf(strings.ruleEditor.priorityTop, strings.ruleEditor.priorityBottom),
                                selectedIndex = if (priorityTop) 0 else 1,
                                onSelect = { priorityTop = it == 0 }
                            )
                        }

                        if (ruleType.supportsNoResolve) {
                            InsetHairline(startIndent = 16.dp)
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
                                        text = "no-resolve",
                                        color = palette.ink,
                                        fontSize = 14.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = strings.ruleEditor.noResolveSubtitle,
                                        color = palette.muted,
                                        fontSize = 12.sp
                                    )
                                }
                                AppleToggleSwitch(
                                    checked = noResolve,
                                    onCheckedChange = { noResolve = it },
                                    small = true
                                )
                            }
                        }

                        InsetHairline(startIndent = 16.dp)

                        LabeledFieldRow(
                            label = strings.ruleEditor.noteLabel,
                            value = note,
                            placeholder = strings.ruleEditor.notePlaceholder,
                            onValueChange = { note = it }
                        )
                    }
                }
            }

            if (existingRule != null) {
                item(key = "rule-delete") {
                    InsetGroupedCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onDelete(existingRule.id, existingRule.isGlobal) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = strings.ruleEditor.deleteRule,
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

private fun placeholderForRuleType(type: RuleType): String = when (type) {
    RuleType.DOMAIN_REGEX -> """^(.+\.)?(openai|chatgpt)\.com$"""
    RuleType.DOMAIN_SUFFIX -> "claude.ai"
    RuleType.DOMAIN -> "api.github.com"
    RuleType.DOMAIN_KEYWORD -> "google"
    RuleType.IP_CIDR -> "192.168.0.0/16"
    RuleType.GEOSITE -> "OPENAI"
    RuleType.GEOIP -> "CN"
    RuleType.DST_PORT -> "443"
    RuleType.PROCESS_NAME -> "com.tencent.mm"
    RuleType.NETWORK -> "udp"
}
