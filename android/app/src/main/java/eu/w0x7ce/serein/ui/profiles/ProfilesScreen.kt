package eu.w0x7ce.serein.ui.profiles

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import eu.w0x7ce.serein.data.ClashYamlParser
import eu.w0x7ce.serein.data.RuleEvalInput
import eu.w0x7ce.serein.data.RuleEvalResult
import eu.w0x7ce.serein.data.RuleEvaluator
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.i18n.SereinStrings
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.ui.components.AppleCheckmark
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.AppleConfirmDialog
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.components.SereinBadgeKind
import eu.w0x7ce.serein.ui.components.SettingBadgeIcon
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import java.util.Locale

@Composable
fun ProfilesScreen(
    snapshot: SereinSnapshot,
    activeProfile: YamlProfile?,
    onOpenImportYaml: () -> Unit,
    onSelectProfile: (String) -> Unit,
    onSwitchPureVault: () -> Unit,
    onRefreshProfile: (String) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onOpenYamlEditor: (String) -> Unit,
    onOpenPerApp: () -> Unit,
    onAddRule: () -> Unit,
    onEditRule: (RoutingRule) -> Unit,
    onToggleRule: (RoutingRule) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val yamlProfiles = remember(snapshot.profiles) {
        snapshot.profiles.filter { it.type == ProfileType.YAML }
    }
    val isPureVaultActive = activeProfile == null || activeProfile.type == ProfileType.PURE_VAULT
    val directAppCount = remember(snapshot.perAppItems) {
        snapshot.perAppItems.count { it.directBypass }
    }

    var pendingDeleteProfile by remember { mutableStateOf<YamlProfile?>(null) }
    var testDomain by remember { mutableStateOf("chat.openai.com") }
    var evalResult by remember(activeProfile?.id, snapshot.globalRules, activeProfile?.overlayRules, snapshot.settings.routingMode) {
        mutableStateOf<RuleEvalResult?>(
            evaluateDomainForProfile(testDomain, activeProfile, snapshot)
        )
    }

    val combinedRules: List<RoutingRule> = remember(activeProfile, snapshot.globalRules) {
        val overlay = activeProfile?.overlayRules.orEmpty()
        overlay + snapshot.globalRules
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Large Title Header
        item(key = "profiles-header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.profiles.subtitle,
                        color = palette.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = strings.profiles.title,
                        color = palette.ink,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.5).sp
                    )
                }

                Text(
                    text = strings.profiles.importYaml,
                    color = palette.accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenImportYaml
                        )
                        .padding(bottom = 4.dp)
                )
            }
        }

        // Profiles Inset Grouped Card
        item(key = "profiles-list") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(title = strings.profiles.sectionProfiles)
                InsetGroupedCard {
                    yamlProfiles.forEachIndexed { index, profile ->
                        val isActive = profile.id == activeProfile?.id
                        YamlProfileRow(
                            profile = profile,
                            isActive = isActive,
                            onSelect = { onSelectProfile(profile.id) },
                            onRefresh = { onRefreshProfile(profile.id) },
                            onEditYaml = { onOpenYamlEditor(profile.id) },
                            onDelete = { pendingDeleteProfile = profile }
                        )
                        InsetHairline(startIndent = 16.dp)
                    }

                    // Pure Self-Built Mode Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onSwitchPureVault)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingBadgeIcon(kind = SereinBadgeKind.PLUS_NODE, tint = palette.success, size = 32.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = strings.profiles.pureVaultMode,
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = if (isPureVaultActive) FontWeight.SemiBold else FontWeight.Medium
                                )
                                if (isPureVaultActive) {
                                    AppleCheckmark(color = palette.accent, size = 14.dp)
                                }
                            }
                            Text(
                                text = strings.fmt(strings.profiles.pureVaultMetaTemplate, snapshot.vaultNodes.size),
                                color = palette.muted,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = if (isPureVaultActive) strings.profiles.activeBadge else strings.profiles.switchAction,
                            color = if (isPureVaultActive) palette.muted else palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Routing Tools (Per-App + Inline Real RuleEvaluator Domain Tester)
        item(key = "profiles-tools") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(title = strings.profiles.sectionTools)
                InsetGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenPerApp)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.profiles.perAppProxy,
                            color = palette.ink,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = strings.fmt(strings.profiles.directCountTemplate, directAppCount),
                                color = palette.muted,
                                fontSize = 13.sp
                            )
                            AppleChevron(size = 15.dp)
                        }
                    }

                    InsetHairline(startIndent = 16.dp)

                    // Inline Domain Hit Tester
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.profiles.domainTester,
                                color = palette.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = activeProfile?.name ?: strings.profiles.globalRulesLabel,
                                color = palette.muted,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(palette.secondary)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                BasicTextField(
                                    value = testDomain,
                                    onValueChange = {
                                        testDomain = it
                                        evalResult = evaluateDomainForProfile(it, activeProfile, snapshot)
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        color = palette.ink,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.fillMaxWidth(),
                                    decorationBox = { inner ->
                                        if (testDomain.isEmpty()) {
                                            Text(
                                                text = strings.profiles.domainTesterPlaceholder,
                                                color = palette.muted,
                                                fontSize = 13.sp
                                            )
                                        }
                                        inner()
                                    }
                                )
                            }

                            Surface(
                                onClick = {
                                    evalResult = evaluateDomainForProfile(testDomain, activeProfile, snapshot)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = palette.ink
                            ) {
                                Text(
                                    text = strings.common.test,
                                    color = palette.card,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }
                        }

                        evalResult?.let { res ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = localizedEvalReason(res, snapshot.settings.routingMode, strings),
                                    color = palette.muted,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = res.target,
                                    color = when (res.target.uppercase()) {
                                        "DIRECT" -> palette.success
                                        "REJECT", "REJECT-DROP" -> palette.error
                                        else -> palette.accent
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        // Custom Rules (Overlay + Global)
        item(key = "profiles-rules") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(
                    title = strings.profiles.sectionRules,
                    trailing = {
                        Text(
                            text = strings.profiles.addRule,
                            color = palette.accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onAddRule
                                )
                        )
                    }
                )

                InsetGroupedCard {
                    if (combinedRules.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = strings.profiles.emptyRules,
                                color = palette.muted,
                                fontSize = 13.sp
                            )
                        }
                    } else {
                        combinedRules.forEachIndexed { index, rule ->
                            RuleListRow(
                                rule = rule,
                                onClick = { onEditRule(rule) },
                                onToggle = { onToggleRule(rule) }
                            )
                            if (index < combinedRules.lastIndex) {
                                InsetHairline(startIndent = 16.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDeleteProfile?.let { target ->
        AppleConfirmDialog(
            title = strings.profiles.deleteConfirmTitle,
            body = strings.fmt(strings.profiles.deleteConfirmBodyTemplate, target.name),
            cancelLabel = strings.common.cancel,
            confirmLabel = strings.profiles.actionDelete,
            destructive = true,
            onDismiss = { pendingDeleteProfile = null },
            onConfirm = {
                pendingDeleteProfile = null
                onDeleteProfile(target.id)
            }
        )
    }
}

@Composable
private fun YamlProfileRow(
    profile: YamlProfile,
    isActive: Boolean,
    onSelect: () -> Unit,
    onRefresh: () -> Unit,
    onEditYaml: () -> Unit,
    onDelete: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val remainingGb = (profile.totalGb - profile.usedGb).coerceAtLeast(0.0)
    val metaLine = buildString {
        if (profile.totalGb > 0.0) {
            append(
                strings.fmt(
                    strings.profiles.remainingGbTemplate,
                    String.format(Locale.US, "%.1f", remainingGb)
                )
            )
        }
        append(strings.fmt(strings.profiles.profileMetaTemplate, profile.groups.size, profile.overlayRules.size))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingBadgeIcon(kind = SereinBadgeKind.YAML_DOC, tint = palette.accent, size = 32.dp)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = profile.name,
                        color = palette.ink,
                        fontSize = 15.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isActive) {
                        AppleCheckmark(color = palette.accent, size = 14.dp)
                    }
                }
                Text(
                    text = metaLine,
                    color = palette.muted,
                    fontSize = 12.sp
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 44.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ProfileActionPill(
                label = strings.profiles.actionRefresh,
                color = palette.accent,
                onClick = onRefresh
            )
            ProfileActionPill(
                label = strings.profiles.actionSource,
                color = palette.ink,
                onClick = onEditYaml
            )
            ProfileActionPill(
                label = strings.profiles.actionDelete,
                color = palette.error,
                onClick = onDelete
            )
        }
    }
}

@Composable
private fun ProfileActionPill(
    label: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.10f)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun RuleListRow(
    rule: RoutingRule,
    onClick: () -> Unit,
    onToggle: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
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
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = rule.pattern,
                color = if (rule.enabled) palette.ink else palette.muted,
                fontSize = 13.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${rule.type.clashName} · ${if (rule.isGlobal) strings.profiles.scopeGlobal else strings.profiles.scopeCurrentProfile} → ${rule.target}",
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        AppleToggleSwitch(
            checked = rule.enabled,
            onCheckedChange = { onToggle() },
            small = true
        )
    }
}

private fun localizedEvalReason(
    result: RuleEvalResult,
    routingMode: RoutingMode,
    strings: SereinStrings
): String {
    val matchedRule = result.matchedRule
    return when {
        matchedRule != null -> strings.fmt(
            strings.profiles.evalMatchedReason,
            matchedRule.type.clashName,
            matchedRule.pattern,
            result.target
        )
        routingMode == RoutingMode.GLOBAL -> strings.fmt(strings.profiles.evalGlobalModeReason, result.target)
        routingMode == RoutingMode.DIRECT -> strings.profiles.evalDirectModeReason
        else -> strings.fmt(strings.profiles.evalFallbackReason, result.target)
    }
}

private fun evaluateDomainForProfile(
    rawInput: String,
    activeProfile: YamlProfile?,
    snapshot: SereinSnapshot
): RuleEvalResult? {
    val clean = rawInput.trim()
    if (clean.isEmpty()) return null
    val baseRules = activeProfile?.yamlSource?.takeIf { it.isNotBlank() }?.let {
        ClashYamlParser.parse(it, activeProfile.id).rules
    }.orEmpty()
    val defaultTarget = activeProfile?.groups?.firstOrNull()?.label ?: "PROXY"
    return RuleEvaluator.evaluateWithLayers(
        input = RuleEvalInput(host = clean),
        profileOverlayRules = activeProfile?.overlayRules.orEmpty(),
        globalRules = snapshot.globalRules,
        profileBaseRules = baseRules,
        routingMode = snapshot.settings.routingMode,
        defaultTarget = defaultTarget
    )
}
