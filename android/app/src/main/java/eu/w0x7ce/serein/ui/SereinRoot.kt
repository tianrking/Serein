package eu.w0x7ce.serein.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.w0x7ce.serein.i18n.LocalSereinStrings
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.ui.components.AppleCheckmark
import eu.w0x7ce.serein.ui.components.InsetGroupedCard
import eu.w0x7ce.serein.ui.components.InsetHairline
import eu.w0x7ce.serein.ui.components.VpnConsentDisclosureDialog
import eu.w0x7ce.serein.ui.editor.NodeEditorScreen
import eu.w0x7ce.serein.ui.editor.RuleEditorScreen
import eu.w0x7ce.serein.ui.editor.YamlEditorScreen
import eu.w0x7ce.serein.ui.engine.EngineMonitorScreen
import eu.w0x7ce.serein.ui.engine.FlowDetailScreen
import eu.w0x7ce.serein.ui.home.HomeScreen
import eu.w0x7ce.serein.ui.profiles.ProfilesScreen
import eu.w0x7ce.serein.ui.qr.NodeQrShareSheetContent
import eu.w0x7ce.serein.ui.qr.QrScannerScreen
import eu.w0x7ce.serein.ui.settings.PerAppScreen
import eu.w0x7ce.serein.ui.settings.SettingsScreen
import eu.w0x7ce.serein.ui.theme.LocalSereinPalette
import eu.w0x7ce.serein.ui.theme.SereinAtmosphericWash
import eu.w0x7ce.serein.ui.theme.SereinTheme

@Composable
fun SereinRoot(
    viewModel: SereinViewModel,
    onRequestVpnPermission: (Intent) -> Unit
) {
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val tunnelState by viewModel.tunnelState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val activeProfile = remember(snapshot) { viewModel.repository.activeProfile(snapshot) }
    val selectedNode = remember(snapshot) { viewModel.repository.activeSelectedNode(snapshot) }
    val allNodes = remember(snapshot) { viewModel.repository.allKnownNodes(snapshot) }

    BackHandler(enabled = uiState.activeSheet != null || uiState.subPageStack.isNotEmpty()) {
        if (uiState.activeSheet != null) {
            viewModel.dismissSheet()
        } else {
            viewModel.popSubPage()
        }
    }

    SereinTheme(
        themeId = snapshot.settings.themeId,
        languageTag = snapshot.settings.languageTag
    ) {
        val palette = LocalSereinPalette.current
        val strings = LocalSereinStrings.current

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas)
        ) {
            // Subtle romantic watercolor top atmospheric wash
            SereinAtmosphericWash()

            // Main 3-Tab Shell
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = uiState.activeTab,
                        transitionSpec = {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        },
                        label = "tabSwitch"
                    ) { tab ->
                        when (tab) {
                            SereinTab.HOME -> HomeScreen(
                                snapshot = snapshot,
                                tunnelState = tunnelState,
                                uiState = uiState,
                                activeProfile = activeProfile,
                                selectedNode = selectedNode,
                                onOpenProfileSwitcher = { viewModel.openSheet(SereinSheet.ProfileSwitcher) },
                                onOpenAddSheet = { viewModel.openSheet(SereinSheet.AddAction) },
                                onOpenImportYaml = { viewModel.openSheet(SereinSheet.ImportYaml) },
                                onCreateNewNode = { viewModel.pushSubPage(SereinSubPage.NodeEditor(null, isNew = true)) },
                                onOpenQrScanner = { viewModel.pushSubPage(SereinSubPage.QrScanner) },
                                onImportClipboard = viewModel::importFromClipboard,
                                onExitDemo = viewModel::exitDemoMode,
                                onToggleTunnel = { viewModel.toggleTunnel(onRequestVpnPermission) },
                                onSelectRoutingMode = viewModel::setRoutingMode,
                                onSelectGroup = viewModel::selectGroupKey,
                                onSelectPureFilter = viewModel::selectPureProtocolFilter,
                                onProbeAll = viewModel::probeAllActiveNodes,
                                onSelectNode = viewModel::selectNodeInCurrentWorkspace,
                                onEditNode = { nodeId -> viewModel.pushSubPage(SereinSubPage.NodeEditor(nodeId, isNew = false)) }
                            )

                            SereinTab.PROFILES -> ProfilesScreen(
                                snapshot = snapshot,
                                activeProfile = activeProfile,
                                onOpenImportYaml = { viewModel.openSheet(SereinSheet.ImportYaml) },
                                onSelectProfile = viewModel::selectProfile,
                                onSwitchPureVault = viewModel::switchToPureVaultMode,
                                onRefreshProfile = viewModel::refreshProfile,
                                onDeleteProfile = viewModel::deleteProfile,
                                onOpenYamlEditor = { pid -> viewModel.pushSubPage(SereinSubPage.YamlEditor(pid)) },
                                onOpenPerApp = { viewModel.pushSubPage(SereinSubPage.PerApp) },
                                onAddRule = { viewModel.pushSubPage(SereinSubPage.RuleEditor(null, isGlobal = activeProfile == null, isNew = true)) },
                                onEditRule = { rule ->
                                    viewModel.pushSubPage(
                                        SereinSubPage.RuleEditor(
                                            ruleId = rule.id,
                                            isGlobal = rule.isGlobal,
                                            isNew = false
                                        )
                                    )
                                },
                                onToggleRule = viewModel::toggleRuleEnabled
                            )

                            SereinTab.DATA -> EngineMonitorScreen(
                                snapshot = snapshot,
                                tunnelState = tunnelState,
                                engineManager = viewModel.engineManager,
                                rxRateSamples = uiState.rxRateSamples,
                                txRateSamples = uiState.txRateSamples,
                                capturePivot = uiState.capturePivot,
                                onConsumeCapturePivot = viewModel::consumeCapturePivot,
                                onToggleCapturePaused = viewModel::toggleCapturePaused,
                                onOpenExportSheet = { viewModel.openSheet(SereinSheet.ExportTrafficReport) },
                                onClearCapturedTraffic = viewModel::clearCapturedTraffic,
                                onSelectConnection = { conn ->
                                    viewModel.openSheet(SereinSheet.ConnectionRuleAction(conn))
                                },
                                onInspectFlow = { conn ->
                                    viewModel.pushSubPage(SereinSubPage.FlowDetail(conn.id, conn))
                                },
                                onToggleFlowStar = viewModel::toggleFlowStar,
                                onSelectApp = { app ->
                                    viewModel.openSheet(SereinSheet.AppTrafficDetail(app))
                                }
                            )

                            SereinTab.SETTINGS -> SettingsScreen(
                                settings = snapshot.settings,
                                onSelectTheme = viewModel::setTheme,
                                onSelectLanguage = viewModel::setLanguage,
                                onUpdateSettings = viewModel::updateSettings,
                                onExportBackup = viewModel::exportBackupToClipboard,
                                onClearToEmptyState = viewModel::clearToEmptyState
                            )
                        }
                    }
                }

                // Translucent Apple-Style 3-Tab Bottom Navigation Bar
                SereinBottomTabBar(
                    activeTab = uiState.activeTab,
                    onSelectTab = viewModel::selectTab
                )
            }

            // Full-Screen Apple Push Subpages
            AnimatedVisibility(
                visible = uiState.topSubPage != null,
                enter = slideInHorizontally(tween(260)) { it } + fadeIn(tween(200)),
                exit = slideOutHorizontally(tween(220)) { it } + fadeOut(tween(160))
            ) {
                when (val page = uiState.topSubPage) {
                    is SereinSubPage.NodeEditor -> {
                        val existing = if (page.isNew || page.nodeId == null) null
                        else allNodes.firstOrNull { it.id == page.nodeId }
                        NodeEditorScreen(
                            existingNode = existing,
                            snapshot = snapshot,
                            allNodes = allNodes,
                            onCancel = viewModel::popSubPage,
                            onSave = viewModel::saveNode,
                            onProbeDraft = viewModel::probeSingleNode,
                            onDetectRegion = viewModel::detectNodeRegion,
                            onCopyShareUri = viewModel::copyNodeShareUri,
                            onShowQrShare = { node -> viewModel.openSheet(SereinSheet.NodeQrShare(node)) },
                            onDuplicate = viewModel::duplicateNode,
                            onDelete = viewModel::deleteNode
                        )
                    }

                    is SereinSubPage.RuleEditor -> {
                        val existing = if (page.isNew || page.ruleId == null) null
                        else if (page.isGlobal) snapshot.globalRules.firstOrNull { it.id == page.ruleId }
                        else activeProfile?.overlayRules?.firstOrNull { it.id == page.ruleId }
                        RuleEditorScreen(
                            existingRule = existing,
                            activeProfile = activeProfile,
                            snapshot = snapshot,
                            onCancel = viewModel::popSubPage,
                            onSave = viewModel::saveRule,
                            onDelete = viewModel::deleteRule
                        )
                    }

                    is SereinSubPage.YamlEditor -> {
                        val profile = snapshot.profiles.firstOrNull { it.id == page.profileId }
                        if (profile != null) {
                            YamlEditorScreen(
                                profile = profile,
                                onCancel = viewModel::popSubPage,
                                onApply = { text -> viewModel.updateProfileYaml(profile.id, text) }
                            )
                        } else {
                            LaunchedEffect(page.profileId) {
                                viewModel.popSubPage()
                            }
                        }
                    }

                    is SereinSubPage.FlowDetail -> {
                        val liveFlow = tunnelState.capturedFlows
                            .firstOrNull { it.id == page.flowId }
                            ?: page.fallbackFlow
                        val isStarred = liveFlow.id in tunnelState.starredFlowIds
                        val isBypassed = snapshot.perAppItems
                            .firstOrNull { it.packageName == liveFlow.packageName }
                            ?.directBypass == true
                        FlowDetailScreen(
                            flow = liveFlow,
                            isStarred = isStarred,
                            isAppBypassed = isBypassed,
                            activeProfile = activeProfile,
                            onBack = viewModel::popSubPage,
                            onToggleStar = { viewModel.toggleFlowStar(liveFlow.id) },
                            onCopyHost = {
                                val clean = liveFlow.host.substringBefore(":")
                                viewModel.copyTextWithToast("Host", clean, clean)
                            },
                            onCopyIp = {
                                val ip = liveFlow.destinationIp.ifBlank { liveFlow.host.substringBefore(":") }
                                viewModel.copyTextWithToast("IP", ip, ip)
                            },
                            onCopyJson = {
                                val raw = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.exportSingleFlowPrettyJson(liveFlow)
                                viewModel.copyTextWithToast("Flow JSON", raw, "JSON")
                            },
                            onCopyCsvRow = {
                                val csv = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.exportReportCsv(listOf(liveFlow))
                                viewModel.copyTextWithToast("Flow CSV", csv, "CSV")
                            },
                            onCreateRule = { ruleType, target ->
                                viewModel.saveQuickRuleForHost(
                                    host = liveFlow.host,
                                    ruleType = ruleType,
                                    target = target,
                                    noteSource = liveFlow.appName
                                )
                            },
                            onToggleAppBypass = {
                                viewModel.togglePerAppBypassFromInspector(liveFlow.packageName, liveFlow.appName)
                            },
                            onPivotHost = {
                                val clean = liveFlow.host.substringBefore(":")
                                viewModel.popSubPage()
                                viewModel.pivotToCapture(domainQuery = clean)
                            },
                            onPivotApp = {
                                viewModel.popSubPage()
                                viewModel.pivotToCapture(
                                    appPackage = liveFlow.packageName,
                                    appLabel = liveFlow.appName
                                )
                            }
                        )
                    }

                    SereinSubPage.PerApp -> PerAppScreen(
                        apps = snapshot.perAppItems,
                        onBack = viewModel::popSubPage,
                        onToggleBypass = viewModel::togglePerAppBypass,
                        onSetAllBypass = viewModel::setAllPerAppBypass,
                        onRefreshApps = viewModel::refreshInstalledApps
                    )

                    SereinSubPage.QrScanner -> QrScannerScreen(
                        onCancel = viewModel::popSubPage,
                        onDecoded = viewModel::importFromDecodedQr,
                        onGalleryError = viewModel::showToast
                    )

                    null -> Unit
                }
            }

            // Quiet Bottom Action Sheets
            val sheet = uiState.activeSheet
            if (sheet != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = viewModel::dismissSheet
                        ),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .imePadding()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { /* consume click */ },
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = palette.canvas
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 36.dp, height = 4.dp)
                                    .clip(CircleShape)
                                    .background(palette.hairline)
                                    .align(Alignment.CenterHorizontally)
                            )

                            when (sheet) {
                                SereinSheet.ProfileSwitcher -> ProfileSwitcherSheetContent(
                                    snapshot = snapshot,
                                    activeProfileId = activeProfile?.id,
                                    onSelectProfile = viewModel::selectProfile,
                                    onSwitchPureVault = viewModel::switchToPureVaultMode,
                                    onDismiss = viewModel::dismissSheet
                                )

                                SereinSheet.AddAction -> AddActionSheetContent(
                                    onScanQr = { viewModel.pushSubPage(SereinSubPage.QrScanner) },
                                    onImportClipboard = viewModel::importFromClipboard,
                                    onNewNode = { viewModel.pushSubPage(SereinSubPage.NodeEditor(null, isNew = true)) },
                                    onImportYaml = { viewModel.openSheet(SereinSheet.ImportYaml) },
                                    onNewRule = {
                                        viewModel.pushSubPage(
                                            SereinSubPage.RuleEditor(
                                                ruleId = null,
                                                isGlobal = activeProfile == null,
                                                isNew = true
                                            )
                                        )
                                    },
                                    onDismiss = viewModel::dismissSheet
                                )

                                SereinSheet.ImportYaml -> ImportYamlSheetContent(
                                    onImport = viewModel::importYamlProfile,
                                    onFetchUrl = { name, url ->
                                        viewModel.showToast(strings.toasts.fetchingSubscription)
                                        viewModel.importSubscriptionFromUrl(name, url)
                                    },
                                    onDismiss = viewModel::dismissSheet
                                )

                                is SereinSheet.NodeQrShare -> NodeQrShareSheetContent(
                                    node = sheet.node,
                                    onCopyUri = { viewModel.copyNodeShareUri(sheet.node) },
                                    onDismiss = viewModel::dismissSheet
                                )

                                is SereinSheet.ConnectionRuleAction -> ConnectionRuleSheetContent(
                                    connection = sheet.connection,
                                    activeProfile = activeProfile,
                                    onCopyHost = {
                                        val clean = sheet.connection.host.substringBefore(":")
                                        viewModel.copyTextWithToast("Host", clean, clean)
                                    },
                                    onCopyIp = {
                                        val ip = sheet.connection.destinationIp.ifBlank { sheet.connection.host.substringBefore(":") }
                                        viewModel.copyTextWithToast("IP", ip, ip)
                                    },
                                    onCopyJson = {
                                        val raw = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.exportSingleFlowJson(sheet.connection)
                                        viewModel.copyTextWithToast("Flow JSON", raw, "JSON")
                                    },
                                    onFilterByHost = {
                                        val clean = sheet.connection.host.substringBefore(":")
                                        viewModel.pivotToCapture(domainQuery = clean)
                                    },
                                    onFilterByApp = {
                                        viewModel.pivotToCapture(
                                            appPackage = sheet.connection.packageName,
                                            appLabel = sheet.connection.appName
                                        )
                                    },
                                    onSelectTarget = { target ->
                                        viewModel.saveQuickRuleForConnection(sheet.connection, target)
                                    },
                                    onDismiss = viewModel::dismissSheet
                                )

                                is SereinSheet.AppTrafficDetail -> {
                                    val isBypassed = snapshot.perAppItems
                                        .firstOrNull { it.packageName == sheet.app.packageName }
                                        ?.directBypass == true
                                    AppTrafficDetailSheetContent(
                                        app = sheet.app,
                                        isBypassed = isBypassed,
                                        onViewCapturedFlows = {
                                            viewModel.pivotToCapture(
                                                appPackage = sheet.app.packageName,
                                                appLabel = sheet.app.appName
                                            )
                                        },
                                        onToggleBypass = {
                                            viewModel.togglePerAppBypassFromInspector(
                                                sheet.app.packageName,
                                                sheet.app.appName
                                            )
                                        },
                                        onDismiss = viewModel::dismissSheet
                                    )
                                }

                                SereinSheet.ExportTrafficReport -> ExportTrafficReportSheetContent(
                                    onExportJson = viewModel::exportTrafficReportToClipboard,
                                    onExportCsv = viewModel::exportTrafficCsvToClipboard,
                                    onDismiss = viewModel::dismissSheet
                                )
                            }
                        }
                    }
                }
            }

            // Google Play VpnService Prominent Disclosure Dialog
            if (uiState.showVpnConsentDialog) {
                VpnConsentDisclosureDialog(
                    onDismiss = viewModel::dismissVpnConsent,
                    onAccept = { viewModel.acceptVpnConsentAndStart(onRequestVpnPermission) }
                )
            }

            // Whisper-Quiet Floating Pill Toast
            AnimatedVisibility(
                visible = uiState.toastMessage != null,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 2 },
                exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 2 },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 10.dp, start = 24.dp, end = 24.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = palette.ink,
                    shadowElevation = 8.dp
                ) {
                    Text(
                        text = uiState.toastMessage.orEmpty(),
                        color = palette.card,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SereinBottomTabBar(
    activeTab: SereinTab,
    onSelectTab: (SereinTab) -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.card.copy(alpha = 0.92f))
    ) {
        InsetHairline(startIndent = 0.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SereinTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val color = if (selected) palette.accent else palette.muted
                val pillColor = if (selected) {
                    palette.accent.copy(alpha = if (palette.isDark) 0.20f else 0.12f)
                } else {
                    Color.Transparent
                }
                val tabLabel = when (tab) {
                    SereinTab.HOME -> strings.tabs.home
                    SereinTab.PROFILES -> strings.tabs.profiles
                    SereinTab.DATA -> strings.tabs.engine
                    SereinTab.SETTINGS -> strings.tabs.settings
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { onSelectTab(tab) }
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(pillColor)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TabVectorIcon(tab = tab, color = color, selected = selected)
                    }
                    Text(
                        text = tabLabel,
                        color = color,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun TabVectorIcon(tab: SereinTab, color: Color, selected: Boolean) {
    Canvas(modifier = Modifier.size(21.dp)) {
        val stroke = Stroke(width = (if (selected) 1.95f else 1.65f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val w = size.width
        val h = size.height
        when (tab) {
            SereinTab.HOME -> {
                val path = Path().apply {
                    moveTo(w * 0.5f, h * 0.10f)
                    lineTo(w * 0.84f, h * 0.24f)
                    lineTo(w * 0.84f, h * 0.52f)
                    cubicTo(w * 0.84f, h * 0.74f, w * 0.68f, h * 0.86f, w * 0.5f, h * 0.92f)
                    cubicTo(w * 0.32f, h * 0.86f, w * 0.16f, h * 0.74f, w * 0.16f, h * 0.52f)
                    lineTo(w * 0.16f, h * 0.24f)
                    close()
                }
                if (selected) drawPath(path, color = color.copy(alpha = 0.18f))
                drawPath(path, color = color, style = stroke)
            }

            SereinTab.PROFILES -> {
                val path = Path().apply {
                    moveTo(w * 0.24f, h * 0.12f)
                    lineTo(w * 0.62f, h * 0.12f)
                    lineTo(w * 0.80f, h * 0.30f)
                    lineTo(w * 0.80f, h * 0.88f)
                    lineTo(w * 0.24f, h * 0.88f)
                    close()
                }
                if (selected) drawPath(path, color = color.copy(alpha = 0.18f))
                drawPath(path, color = color, style = stroke)
                val fold = Path().apply {
                    moveTo(w * 0.60f, h * 0.12f)
                    lineTo(w * 0.60f, h * 0.31f)
                    lineTo(w * 0.80f, h * 0.31f)
                }
                drawPath(fold, color = color, style = stroke)
            }

            SereinTab.DATA -> {
                val path = Path().apply {
                    moveTo(w * 0.08f, h * 0.52f)
                    lineTo(w * 0.26f, h * 0.52f)
                    lineTo(w * 0.40f, h * 0.18f)
                    lineTo(w * 0.58f, h * 0.84f)
                    lineTo(w * 0.72f, h * 0.52f)
                    lineTo(w * 0.92f, h * 0.52f)
                }
                drawPath(path, color = color, style = stroke)
            }

            SereinTab.SETTINGS -> {
                // Clean minimalist gear sliders / hex-ring
                val cx = w * 0.5f
                val cy = h * 0.5f
                val outerR = w * 0.36f
                drawCircle(color = color, radius = outerR, center = androidx.compose.ui.geometry.Offset(cx, cy), style = stroke)
                if (selected) {
                    drawCircle(color = color.copy(alpha = 0.20f), radius = outerR, center = androidx.compose.ui.geometry.Offset(cx, cy))
                }
                drawCircle(color = color, radius = w * 0.14f, center = androidx.compose.ui.geometry.Offset(cx, cy), style = stroke)
                for (i in 0 until 6) {
                    val rad = (i * 60.0) * Math.PI / 180.0
                    val sx = cx + (outerR * kotlin.math.cos(rad)).toFloat()
                    val sy = cy + (outerR * kotlin.math.sin(rad)).toFloat()
                    val ex = cx + (w * 0.46f * kotlin.math.cos(rad)).toFloat()
                    val ey = cy + (w * 0.46f * kotlin.math.sin(rad)).toFloat()
                    drawLine(
                        color = color,
                        start = androidx.compose.ui.geometry.Offset(sx, sy),
                        end = androidx.compose.ui.geometry.Offset(ex, ey),
                        strokeWidth = (if (selected) 2.2f else 1.9f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String, onDismiss: () -> Unit) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = palette.ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = strings.common.done,
            color = palette.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .clickable(onClick = onDismiss)
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp)
        )
    }
}

@Composable
private fun ProfileSwitcherSheetContent(
    snapshot: eu.w0x7ce.serein.model.SereinSnapshot,
    activeProfileId: String?,
    onSelectProfile: (String) -> Unit,
    onSwitchPureVault: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    SheetHeader(strings.sheets.switchProfileTitle, onDismiss)
    InsetGroupedCard {
        val yamlProfiles = snapshot.profiles.filter { it.type == ProfileType.YAML }
        yamlProfiles.forEach { profile ->
            val selected = profile.id == activeProfileId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectProfile(profile.id) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(profile.name, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text(
                        strings.fmt(strings.sheets.profileRowMetaTemplate, profile.groups.size, profile.overlayRules.size),
                        color = palette.muted,
                        fontSize = 12.sp
                    )
                }
                if (selected) AppleCheckmark(color = palette.accent, size = 15.dp)
            }
            InsetHairline(startIndent = 16.dp)
        }

        val pureActive = activeProfileId == null ||
            snapshot.profiles.firstOrNull { it.id == activeProfileId }?.type == ProfileType.PURE_VAULT
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSwitchPureVault)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.sheets.pureVaultTitle, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(
                    strings.fmt(strings.sheets.pureVaultMetaTemplate, snapshot.vaultNodes.size),
                    color = palette.muted,
                    fontSize = 12.sp
                )
            }
            if (pureActive) AppleCheckmark(color = palette.accent, size = 15.dp)
        }
    }
}

@Composable
private fun AddActionSheetContent(
    onScanQr: () -> Unit,
    onImportClipboard: () -> Unit,
    onNewNode: () -> Unit,
    onImportYaml: () -> Unit,
    onNewRule: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    SheetHeader(strings.sheets.addTitle, onDismiss)
    val items = listOf(
        Triple(strings.sheets.addScanQrTitle, strings.sheets.addScanQrSubtitle, onScanQr),
        Triple(strings.sheets.addClipboardTitle, strings.sheets.addClipboardSubtitle, onImportClipboard),
        Triple(strings.sheets.addNewNodeTitle, strings.sheets.addNewNodeSubtitle, onNewNode),
        Triple(strings.sheets.addImportYamlTitle, strings.sheets.addImportYamlSubtitle, onImportYaml),
        Triple(strings.sheets.addNewRuleTitle, strings.sheets.addNewRuleSubtitle, onNewRule)
    )
    InsetGroupedCard {
        items.forEachIndexed { idx, (title, subtitle, action) ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = action)
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            ) {
                Text(title, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text(subtitle, color = palette.muted, fontSize = 12.sp)
            }
            if (idx < items.lastIndex) InsetHairline(startIndent = 16.dp)
        }
    }
}

@Composable
private fun ImportYamlSheetContent(
    onImport: (String, String, String) -> Boolean,
    onFetchUrl: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    var name by remember { mutableStateOf(strings.sheets.importDefaultName) }
    var url by remember { mutableStateOf("") }
    var content by remember {
        mutableStateOf(
            """
            mode: rule
            proxies:
              - name: "Tokyo Edge"
                type: hysteria2
                server: tyo.example.com
                port: 443
                password: change-me
            proxy-groups:
              - name: "Proxy"
                type: select
                proxies: ["Tokyo Edge"]
            rules:
              - GEOIP,CN,DIRECT
              - MATCH,Proxy
            """.trimIndent()
        )
    }

    SheetHeader(strings.sheets.importYamlTitle, onDismiss)
    InsetGroupedCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.sheets.importNameLabel, color = palette.ink, fontSize = 14.sp)
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier.weight(1f)
            )
        }
        InsetHairline(startIndent = 16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(strings.sheets.importUrlLabel, color = palette.ink, fontSize = 14.sp)
            Box(modifier = Modifier.weight(1f)) {
                if (url.isEmpty()) {
                    Text(strings.sheets.importUrlPlaceholder, color = palette.muted, fontSize = 13.sp)
                }
                BasicTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    textStyle = TextStyle(color = palette.ink, fontSize = 13.sp, fontFamily = FontFamily.Monospace),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        InsetHairline(startIndent = 16.dp)
        BasicTextField(
            value = content,
            onValueChange = { content = it },
            textStyle = TextStyle(
                color = palette.ink,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace
            ),
            cursorBrush = SolidColor(palette.accent),
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (url.trim().startsWith("http://", true) || url.trim().startsWith("https://", true)) {
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        onFetchUrl(name.trim().ifEmpty { strings.sheets.importFallbackName }, url.trim())
                    },
                shape = RoundedCornerShape(14.dp),
                color = palette.accent
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = strings.sheets.importFetchUrl,
                        color = palette.onAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Surface(
            modifier = Modifier
                .weight(1f)
                .clickable { onImport(name.trim().ifEmpty { strings.sheets.importFallbackName }, url.trim(), content) },
            shape = RoundedCornerShape(14.dp),
            color = if (url.trim().startsWith("http://", true) || url.trim().startsWith("https://", true)) {
                palette.secondary
            } else {
                palette.accent
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.sheets.importConfirm,
                    color = if (url.trim().startsWith("http://", true) || url.trim().startsWith("https://", true)) {
                        palette.ink
                    } else {
                        palette.onAccent
                    },
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ConnectionRuleSheetContent(
    connection: eu.w0x7ce.serein.model.LiveConnection,
    activeProfile: eu.w0x7ce.serein.model.YamlProfile?,
    onCopyHost: () -> Unit,
    onCopyIp: () -> Unit,
    onCopyJson: () -> Unit,
    onFilterByHost: () -> Unit,
    onFilterByApp: () -> Unit,
    onSelectTarget: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val targets = remember(activeProfile) {
        buildList {
            add("PROXY")
            activeProfile?.groups?.forEach { add(it.label) }
            add("DIRECT")
            add("REJECT")
        }.distinct()
    }
    val totalFlowBytes = (connection.downloadBytes + connection.uploadBytes).coerceAtLeast(1L)
    val downPct = ((connection.downloadBytes * 100L) / totalFlowBytes).toInt()
    val avgSpeed = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.avgFlowSpeedBps(connection)
    val isSlow = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.isSlowOrStalledFlow(connection)
    val startTime = eu.w0x7ce.serein.core.TrafficAnalyticsTracker.formatTimeOfDay(connection.startedAtMs)

    SheetHeader(connection.host, onDismiss)

    // Quick Copy Pill Bar
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        SheetQuickActionPill(text = strings.sheets.copyHost, onClick = onCopyHost, modifier = Modifier.weight(1f))
        SheetQuickActionPill(text = strings.sheets.copyIp, onClick = onCopyIp, modifier = Modifier.weight(1f))
        SheetQuickActionPill(text = strings.sheets.copyJson, onClick = onCopyJson, modifier = Modifier.weight(1f))
    }

    // Download vs Upload Ratio Bar
    InsetGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent.copy(alpha = 0.25f))
            ) {
                val dlWeight = (connection.downloadBytes.toFloat() / totalFlowBytes.toFloat()).coerceIn(0f, 1f)
                val ulWeight = (1f - dlWeight).coerceAtLeast(0f)
                if (dlWeight > 0f) {
                    Box(modifier = Modifier.weight(dlWeight.coerceAtLeast(0.02f)).height(6.dp).background(palette.success))
                }
                if (ulWeight > 0f) {
                    Box(modifier = Modifier.weight(ulWeight.coerceAtLeast(0.02f)).height(6.dp).background(palette.accent))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "↓ ${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(connection.downloadBytes)} ($downPct%)",
                    color = palette.success,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "↑ ${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(connection.uploadBytes)} (${100 - downPct}%)",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    InsetGroupedCard {
        if (connection.packageName.isNotBlank()) {
            FlowDetailRow(
                label = strings.sheets.flowDetailApp,
                value = "${connection.appName} (${connection.packageName})",
                valueColor = palette.accent
            )
            InsetHairline(startIndent = 16.dp)
        }
        FlowDetailRow(
            label = strings.sheets.flowDetailDestination,
            value = buildString {
                append(connection.destinationIp.ifBlank { connection.host })
                if (connection.port.isNotBlank()) append(":${connection.port}")
            }
        )
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = strings.sheets.flowDetailRoute,
            value = buildString {
                append(connection.protocol)
                if (connection.rule.isNotBlank()) append(" · ${connection.rule}")
                append(" → ${connection.target}")
            }
        )
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = strings.sheets.flowDetailStartTime,
            value = buildString {
                append(startTime)
                if (connection.durationMs > 0L) {
                    append(" · ")
                    append(
                        if (connection.durationMs < 1000L) "${connection.durationMs}ms"
                        else String.format(java.util.Locale.US, "%.1fs", connection.durationMs / 1000.0)
                    )
                }
            }
        )
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = if (connection.isActive && connection.rxBytesPerSec > 0L) strings.sheets.flowDetailSpeed else strings.sheets.flowDetailAvgSpeed,
            value = if (connection.isActive && connection.rxBytesPerSec > 0L) {
                "↓ ${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(connection.rxBytesPerSec)}/s"
            } else {
                "${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(avgSpeed)}/s"
            },
            valueColor = if (connection.isActive) palette.success else palette.ink
        )
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = strings.sheets.flowDetailStatus,
            value = when {
                connection.isActive && isSlow -> "${strings.engine.flowLiveBadge} · ${strings.engine.slowBadge}"
                connection.isActive -> strings.engine.flowLiveBadge
                isSlow -> strings.engine.slowBadge
                else -> strings.engine.flowClosedBadge
            },
            valueColor = when {
                isSlow -> palette.warning
                connection.isActive -> palette.success
                else -> palette.muted
            }
        )
    }

    // Pivot Actions
    InsetGroupedCard {
        Text(
            text = strings.sheets.flowActionFilterHost,
            color = palette.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onFilterByHost)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
        if (connection.packageName.isNotBlank()) {
            InsetHairline(startIndent = 16.dp)
            Text(
                text = strings.sheets.flowActionFilterApp,
                color = palette.accent,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onFilterByApp)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }

    // 1-Tap Routing Rules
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
                    .clickable { onSelectTarget(target) }
                    .padding(horizontal = 16.dp, vertical = 13.dp)
            )
            if (idx < targets.lastIndex) InsetHairline(startIndent = 16.dp)
        }
    }
}

@Composable
private fun SheetQuickActionPill(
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp)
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
private fun AppTrafficDetailSheetContent(
    app: eu.w0x7ce.serein.model.AppTrafficStat,
    isBypassed: Boolean,
    onViewCapturedFlows: () -> Unit,
    onToggleBypass: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    val totalBytes = app.totalBytes.coerceAtLeast(1L)
    val downPct = ((app.downloadBytes * 100L) / totalBytes).toInt()

    SheetHeader(app.appName, onDismiss)
    Text(
        text = app.packageName,
        color = palette.muted,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier.padding(horizontal = 4.dp)
    )

    InsetGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(palette.accent.copy(alpha = 0.25f))
            ) {
                val dlWeight = (app.downloadBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                val ulWeight = (1f - dlWeight).coerceAtLeast(0f)
                if (dlWeight > 0f) Box(modifier = Modifier.weight(dlWeight.coerceAtLeast(0.02f)).height(6.dp).background(palette.success))
                if (ulWeight > 0f) Box(modifier = Modifier.weight(ulWeight.coerceAtLeast(0.02f)).height(6.dp).background(palette.accent))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "↓ ${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(app.downloadBytes)} ($downPct%)",
                    color = palette.success,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "↑ ${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(app.uploadBytes)}",
                    color = palette.accent,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = strings.engine.metricPeakLabel,
            value = "${eu.w0x7ce.serein.core.ClashApiTelemetryClient.formatCompactBytes(app.peakRxBytesPerSec)}/s",
            valueColor = palette.success
        )
        InsetHairline(startIndent = 16.dp)
        FlowDetailRow(
            label = strings.engine.tabCaptureShort,
            value = strings.fmt(strings.engine.siteReqCountTemplate, app.requestCount)
        )
    }

    if (app.topDomains.isNotEmpty()) {
        InsetGroupedCard {
            Text(
                text = strings.sheets.appDetailTopDomains,
                color = palette.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
            )
            app.topDomains.forEachIndexed { idx, domain ->
                Text(
                    text = domain,
                    color = palette.ink,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                )
                if (idx < app.topDomains.lastIndex) InsetHairline(startIndent = 16.dp)
            }
            Spacer(modifier = Modifier.padding(bottom = 4.dp))
        }
    }

    InsetGroupedCard {
        Text(
            text = strings.sheets.appActionViewCapture,
            color = palette.accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onViewCapturedFlows)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
        InsetHairline(startIndent = 16.dp)
        Text(
            text = if (isBypassed) strings.sheets.appActionBypassOn else strings.sheets.appActionBypassOff,
            color = if (isBypassed) palette.warning else palette.ink,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleBypass)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        )
    }
}

@Composable
private fun ExportTrafficReportSheetContent(
    onExportJson: () -> Unit,
    onExportCsv: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSereinPalette.current
    val strings = LocalSereinStrings.current
    SheetHeader(strings.sheets.exportTitle, onDismiss)
    InsetGroupedCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExportJson)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(strings.sheets.exportJsonTitle, color = palette.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(strings.sheets.exportJsonSubtitle, color = palette.muted, fontSize = 12.sp)
        }
        InsetHairline(startIndent = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onExportCsv)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(strings.sheets.exportCsvTitle, color = palette.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(strings.sheets.exportCsvSubtitle, color = palette.muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun FlowDetailRow(
    label: String,
    value: String,
    valueColor: Color = LocalSereinPalette.current.ink
) {
    val palette = LocalSereinPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = palette.muted,
            fontSize = 12.sp
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
