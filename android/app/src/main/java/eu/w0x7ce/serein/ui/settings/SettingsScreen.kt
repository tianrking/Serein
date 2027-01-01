package eu.w0x7ce.serein.ui.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.model.SereinSettings
import eu.w0x7ce.serein.model.SereinThemeId
import eu.w0x7ce.serein.ui.components.AppleCheckmark
import eu.w0x7ce.serein.ui.components.AppleChevron
import eu.w0x7ce.serein.ui.components.AppleToggleSwitch
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.PushSubpageTopBar
import eu.w0x7ce.serein.ui.components.SectionHeaderRow
import eu.w0x7ce.serein.ui.components.SereinBadgeKind
import eu.w0x7ce.serein.ui.components.SettingBadgeIcon
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import eu.w0x7ce.serein.ui.theme.SereinPalettes
import java.util.Locale

@Composable
fun SettingsScreen(
    settings: SereinSettings,
    onBack: () -> Unit,
    onSelectTheme: (SereinThemeId) -> Unit,
    onSelectLanguage: (String) -> Unit,
    onUpdateSettings: ((SereinSettings) -> SereinSettings) -> Unit,
    onExportBackup: () -> Unit,
    onResetStarterData: () -> Unit,
    onClearToEmptyState: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val systemLocale = remember(configuration) {
        configuration.locales.get(0) ?: Locale.getDefault()
    }
    val registryVersion by SereinStringPackRegistry.registryVersion.collectAsState()
    val registeredLanguages = remember(registryVersion) {
        SereinStringPackRegistry.registeredLanguages()
    }
    val resolvedSystemSpec = remember(systemLocale, registryVersion) {
        SereinStringPackRegistry.resolveSpec(SereinStringPackRegistry.SYSTEM_TAG, systemLocale)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
    ) {
        PushSubpageTopBar(
            title = strings.settings.title,
            cancelLabel = strings.common.back,
            doneLabel = strings.common.done,
            onCancel = onBack,
            onDone = onBack
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Section 0: Registry-Driven Language Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.settings.sectionLanguage)
                    InsetGroupedCard {
                        val isSystemSelected = settings.languageTag.equals(
                            SereinStringPackRegistry.SYSTEM_TAG,
                            ignoreCase = true
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLanguage(SereinStringPackRegistry.SYSTEM_TAG) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settings.languageFollowSystem,
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = if (isSystemSelected) FontWeight.SemiBold else FontWeight.Medium
                                )
                                Text(
                                    text = strings.fmt(
                                        strings.settings.languageFollowSystemSubtitleTemplate,
                                        resolvedSystemSpec.nativeName
                                    ),
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                            }
                            if (isSystemSelected) {
                                AppleCheckmark(color = palette.accent, size = 16.dp)
                            }
                        }

                        registeredLanguages.forEach { spec ->
                            InsetHairline(startIndent = 16.dp)
                            val selected = !isSystemSelected &&
                                settings.languageTag.equals(spec.tag, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectLanguage(spec.tag) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = spec.nativeName,
                                        color = palette.ink,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                    Text(
                                        text = spec.englishName,
                                        color = palette.muted,
                                        fontSize = 12.sp
                                    )
                                }
                                if (selected) {
                                    AppleCheckmark(color = palette.accent, size = 16.dp)
                                }
                            }
                        }
                    }
                }
            }

            // Section 1: Curated 6 Romantic Themes
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.settings.sectionAppearance)
                    InsetGroupedCard {
                        SereinPalettes.all.forEachIndexed { index, item ->
                            val selected = settings.themeId == item.themeId
                            val themeLabel = strings.themes.forId(item.themeId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectTheme(item.themeId) }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                // Dual-tone poetic theme swatch
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            brush = Brush.linearGradient(
                                                colors = listOf(item.swatchLight, item.swatchAccent)
                                            )
                                        )
                                        .border(
                                            width = 0.5.dp,
                                            color = if (palette.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f),
                                            shape = CircleShape
                                        )
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = themeLabel.name,
                                        color = palette.ink,
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                    Text(
                                        text = themeLabel.subtitle,
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (selected) {
                                    AppleCheckmark(color = palette.accent, size = 16.dp)
                                }
                            }
                            if (index < SereinPalettes.all.lastIndex) {
                                InsetHairline(startIndent = 56.dp)
                            }
                        }
                    }
                }
            }

            // Section 2: Network, DNS & Watchdog (7 essential switches)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.settings.sectionNetwork)
                    InsetGroupedCard {
                        SettingsSwitchRow(
                            title = strings.settings.fakeIpTitle,
                            subtitle = strings.settings.fakeIpSubtitle,
                            badgeKind = SereinBadgeKind.SHIELD,
                            badgeTint = palette.accent,
                            checked = settings.fakeIpDns,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(fakeIpDns = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.lanShareTitle,
                            subtitle = strings.settings.lanShareSubtitle,
                            badgeKind = SereinBadgeKind.WIFI,
                            badgeTint = palette.success,
                            checked = settings.lanShare,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(lanShare = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.ipv6Title,
                            subtitle = strings.settings.ipv6Subtitle,
                            badgeKind = SereinBadgeKind.GLOBE,
                            badgeTint = palette.accent,
                            checked = settings.ipv6Enabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(ipv6Enabled = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.udpFallbackTitle,
                            subtitle = strings.settings.udpFallbackSubtitle,
                            badgeKind = SereinBadgeKind.PULSE,
                            badgeTint = palette.warning,
                            checked = settings.udpAutoFallback,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(udpAutoFallback = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.proxySubTitle,
                            subtitle = strings.settings.proxySubSubtitle,
                            badgeKind = SereinBadgeKind.SYNC,
                            badgeTint = palette.accent,
                            checked = settings.proxySubUpdate,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(proxySubUpdate = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.watchdogTitle,
                            subtitle = strings.settings.watchdogSubtitle,
                            badgeKind = SereinBadgeKind.SHIELD,
                            badgeTint = palette.success,
                            checked = settings.watchdogEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(watchdogEnabled = v) } }
                        )
                        InsetHairline(startIndent = 58.dp)
                        SettingsSwitchRow(
                            title = strings.settings.autoStartTitle,
                            subtitle = strings.settings.autoStartSubtitle,
                            badgeKind = SereinBadgeKind.LOCK,
                            badgeTint = palette.muted,
                            checked = settings.autoStartOnBoot,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoStartOnBoot = v) } }
                        )
                    }
                }
            }

            // Section 3: Backup & Android System Integration
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.settings.sectionBackupSystem)
                    InsetGroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onExportBackup)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingBadgeIcon(kind = SereinBadgeKind.BACKUP, tint = palette.accent, size = 30.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settings.exportBackupTitle,
                                    color = palette.accent,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = strings.settings.exportBackupSubtitle,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                            }
                            AppleChevron()
                        }

                        InsetHairline(startIndent = 58.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(Settings.ACTION_VPN_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(intent) }
                                }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SettingBadgeIcon(kind = SereinBadgeKind.LOCK, tint = palette.success, size = 30.dp)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.settings.alwaysOnTitle,
                                    color = palette.ink,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = strings.settings.alwaysOnSubtitle,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = strings.settings.openSystem,
                                    color = palette.muted,
                                    fontSize = 12.sp
                                )
                                AppleChevron()
                            }
                        }
                    }
                }
            }

            // Section 4: Open-Source & Google Play Compliance + Reset Tools
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeaderRow(title = strings.settings.sectionMaintenance)
                    InsetGroupedCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onResetStarterData)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.settings.resetStarter,
                                color = palette.ink,
                                fontSize = 14.sp
                            )
                            AppleChevron()
                        }
                        InsetHairline(startIndent = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onClearToEmptyState)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.settings.clearEmpty,
                                color = palette.error,
                                fontSize = 14.sp
                            )
                        }
                        InsetHairline(startIndent = 16.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = strings.settings.complianceTitle,
                                color = palette.ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = strings.settings.complianceSubtitle,
                                color = palette.muted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    badgeKind: SereinBadgeKind,
    badgeTint: Color,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingBadgeIcon(kind = badgeKind, tint = badgeTint, size = 30.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
        AppleToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            small = true
        )
    }
}
