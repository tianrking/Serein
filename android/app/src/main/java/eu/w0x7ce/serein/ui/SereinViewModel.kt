package eu.w0x7ce.serein.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.service.quicksettings.TileService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.w0x7ce.serein.SereinApp
import eu.w0x7ce.serein.core.ProcessEngineManager
import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import eu.w0x7ce.serein.data.SereinRepository
import eu.w0x7ce.serein.data.SubscriptionFetcher
import eu.w0x7ce.serein.data.UriNodeParser
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.i18n.SereinStrings
import eu.w0x7ce.serein.model.AppTrafficStat
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinSettings
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.SereinThemeId
import eu.w0x7ce.serein.vpn.SereinTileService
import eu.w0x7ce.serein.vpn.SereinVpnService
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
import eu.w0x7ce.serein.vpn.TunnelStateBus
import eu.w0x7ce.serein.vpn.TunnelStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class SereinTab {
    HOME,
    PROFILES,
    DATA,
    SETTINGS
}

sealed interface SereinSubPage {
    data class NodeEditor(val nodeId: String?, val isNew: Boolean = nodeId == null) : SereinSubPage
    data class RuleEditor(
        val ruleId: String?,
        val isGlobal: Boolean = false,
        val isNew: Boolean = ruleId == null
    ) : SereinSubPage
    data class YamlEditor(val profileId: String) : SereinSubPage
    data class FlowDetail(val flowId: String, val fallbackFlow: LiveConnection) : SereinSubPage
    data object PerApp : SereinSubPage
    data object QrScanner : SereinSubPage
}

sealed interface SereinSheet {
    data object ProfileSwitcher : SereinSheet
    data object AddAction : SereinSheet
    data object ImportYaml : SereinSheet
    data class NodeQrShare(val node: NodeConfig) : SereinSheet
    data class ConnectionRuleAction(val connection: LiveConnection) : SereinSheet
    data class AppTrafficDetail(val app: AppTrafficStat) : SereinSheet
    data object ExportTrafficReport : SereinSheet
}

data class CapturePivotRequest(
    val appPackage: String? = null,
    val appLabel: String? = null,
    val domainQuery: String? = null,
    val protocolLabel: String? = null,
    val presetFilter: String? = null,
    val nonce: Long = System.nanoTime()
)

data class SereinUiState(
    val activeTab: SereinTab = SereinTab.HOME,
    val activeGroupKey: String? = null,
    val pureProtocolFilter: ProtocolType? = null,
    val toastMessage: String? = null,
    val isProbing: Boolean = false,
    val probingNodeId: String? = null,
    val elapsedSeconds: Long = 0L,
    val rxRateSamples: List<Long> = List(32) { 0L },
    val txRateSamples: List<Long> = List(32) { 0L },
    val subPageStack: List<SereinSubPage> = emptyList(),
    val activeSheet: SereinSheet? = null,
    val showVpnConsentDialog: Boolean = false,
    val capturePivot: CapturePivotRequest? = null
) {
    val topSubPage: SereinSubPage?
        get() = subPageStack.lastOrNull()
}

class SereinViewModel(application: Application) : AndroidViewModel(application) {

    private val app: SereinApp = application as SereinApp
    val repository: SereinRepository = app.repository
    val engineManager: ProcessEngineManager = app.engineManager

    val snapshot: StateFlow<SereinSnapshot> = repository.snapshot
    val tunnelState: StateFlow<TunnelRuntimeState> = repository.tunnelState

    private val _uiState = MutableStateFlow(SereinUiState())
    val uiState: StateFlow<SereinUiState> = _uiState.asStateFlow()

    private var toastJob: Job? = null
    private var pendingStartAfterPermission: Boolean = false

    private fun currentStrings(): SereinStrings =
        SereinStringPackRegistry.resolve(snapshot.value.settings.languageTag)

    init {
        syncDefaultGroupKey()
        startClockAndWaveLoop()
    }

    private fun syncDefaultGroupKey() {
        val active = repository.activeProfile()
        val firstKey = active?.groups?.firstOrNull()?.key
        _uiState.update { it.copy(activeGroupKey = firstKey) }
    }

    private fun startClockAndWaveLoop() {
        viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                val tunnel = tunnelState.value
                if (tunnel.status == TunnelStatus.CONNECTED && tunnel.connectedSinceMs > 0L) {
                    val elapsed = ((System.currentTimeMillis() - tunnel.connectedSinceMs) / 1000L).coerceAtLeast(0L)
                    _uiState.update { state ->
                        state.copy(
                            elapsedSeconds = elapsed,
                            rxRateSamples = state.rxRateSamples.drop(1) + tunnel.rxBytesPerSec.coerceAtLeast(0L),
                            txRateSamples = state.txRateSamples.drop(1) + tunnel.txBytesPerSec.coerceAtLeast(0L)
                        )
                    }
                } else if (
                    _uiState.value.elapsedSeconds != 0L ||
                    _uiState.value.rxRateSamples.any { it > 0L } ||
                    _uiState.value.txRateSamples.any { it > 0L }
                ) {
                    _uiState.update { state ->
                        state.copy(
                            elapsedSeconds = 0L,
                            rxRateSamples = state.rxRateSamples.drop(1) + 0L,
                            txRateSamples = state.txRateSamples.drop(1) + 0L
                        )
                    }
                }
            }
        }
    }

    fun toggleCapturePaused() {
        TunnelStateBus.toggleCapturePaused()
    }

    fun toggleFlowStar(flowId: String) {
        TunnelStateBus.toggleFlowStar(flowId)
    }

    suspend fun detectNodeRegion(host: String): eu.w0x7ce.serein.data.GeoIpResult? =
        repository.detectRegionForHost(host)

    fun clearCapturedTraffic() {
        TunnelStateBus.clearCapturedTraffic()
    }

    fun exportTrafficReportToClipboard() {
        val state = tunnelState.value
        val report = TrafficAnalyticsTracker.exportReportJson(
            nodeName = state.activeNodeName,
            totalRxBytes = state.totalRxBytes,
            totalTxBytes = state.totalTxBytes,
            peakRxBytesPerSec = state.peakRxBytesPerSec,
            avgRxBytesPerSec = state.avgRxBytesPerSec,
            routeBreakdown = state.routeBreakdown,
            protocolBreakdown = state.protocolBreakdown,
            rootSites = state.rootSiteStats,
            apps = state.appStats,
            flows = state.capturedFlows
        )
        copyToClipboard("Serein Traffic Report JSON", report)
        dismissSheet()
        showToast(currentStrings().toasts.trafficReportCopied)
    }

    fun exportTrafficCsvToClipboard() {
        val csv = TrafficAnalyticsTracker.exportReportCsv(tunnelState.value.capturedFlows)
        copyToClipboard("Serein Capture CSV", csv)
        dismissSheet()
        showToast(currentStrings().toasts.trafficCsvCopied)
    }

    fun copyTextWithToast(label: String, text: String, toastValue: String = label) {
        copyToClipboard(label, text)
        showToast(currentStrings().fmt(currentStrings().toasts.copiedTemplate, toastValue))
    }

    fun togglePerAppBypassFromInspector(packageName: String, appName: String) {
        repository.togglePerAppDirectBypass(packageName)
        showToast(currentStrings().fmt(currentStrings().toasts.appBypassUpdatedTemplate, appName))
    }

    fun pivotToCapture(
        appPackage: String? = null,
        appLabel: String? = null,
        domainQuery: String? = null,
        protocolLabel: String? = null,
        presetFilter: String? = null
    ) {
        dismissSheet()
        _uiState.update {
            it.copy(
                activeTab = SereinTab.DATA,
                capturePivot = CapturePivotRequest(
                    appPackage = appPackage,
                    appLabel = appLabel,
                    domainQuery = domainQuery,
                    protocolLabel = protocolLabel,
                    presetFilter = presetFilter
                )
            )
        }
    }

    fun consumeCapturePivot() {
        _uiState.update { it.copy(capturePivot = null) }
    }

    // region Navigation & Overlays

    fun selectTab(tab: SereinTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectGroupKey(key: String) {
        _uiState.update { it.copy(activeGroupKey = key) }
    }

    fun selectPureProtocolFilter(protocol: ProtocolType?) {
        _uiState.update { it.copy(pureProtocolFilter = protocol) }
    }

    fun pushSubPage(page: SereinSubPage) {
        _uiState.update { it.copy(activeSheet = null, subPageStack = it.subPageStack + page) }
    }

    fun popSubPage() {
        _uiState.update { state ->
            if (state.subPageStack.isEmpty()) state
            else state.copy(subPageStack = state.subPageStack.dropLast(1))
        }
    }

    fun openSheet(sheet: SereinSheet) {
        _uiState.update { it.copy(activeSheet = sheet) }
    }

    fun dismissSheet() {
        _uiState.update { it.copy(activeSheet = null) }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.update { it.copy(toastMessage = message) }
        toastJob = viewModelScope.launch {
            delay(2300L)
            _uiState.update { it.copy(toastMessage = null) }
        }
    }

    // endregion

    // region VPN Tunnel Lifecycle & Google Play Consent

    fun toggleTunnel(onNeedVpnPermission: (Intent) -> Unit) {
        val strings = currentStrings()
        val current = tunnelState.value
        if (current.isActive) {
            SereinVpnService.stopVpn(app)
            showToast(strings.toasts.disconnected)
            return
        }

        val node = repository.activeSelectedNode()
        if (node == null) {
            showToast(strings.toasts.importOrCreateFirst)
            return
        }

        if (!snapshot.value.settings.vpnConsentAccepted) {
            _uiState.update { it.copy(showVpnConsentDialog = true) }
            return
        }

        proceedToPrepareAndStartVpn(onNeedVpnPermission)
    }

    fun dismissVpnConsent() {
        _uiState.update { it.copy(showVpnConsentDialog = false) }
    }

    fun acceptVpnConsentAndStart(onNeedVpnPermission: (Intent) -> Unit) {
        repository.acceptVpnConsent()
        _uiState.update { it.copy(showVpnConsentDialog = false) }
        proceedToPrepareAndStartVpn(onNeedVpnPermission)
    }

    private fun proceedToPrepareAndStartVpn(onNeedVpnPermission: (Intent) -> Unit) {
        val prepareIntent = VpnService.prepare(app)
        if (prepareIntent != null) {
            pendingStartAfterPermission = true
            onNeedVpnPermission(prepareIntent)
        } else {
            startVpnNow()
        }
    }

    fun onVpnPermissionResult(granted: Boolean) {
        if (!pendingStartAfterPermission) return
        pendingStartAfterPermission = false
        if (granted) {
            startVpnNow()
        } else {
            showToast(currentStrings().toasts.vpnPermissionDenied)
        }
    }

    private fun startVpnNow() {
        val strings = currentStrings()
        val state = snapshot.value
        val node = repository.activeSelectedNode(state)
        if (node == null) {
            showToast(strings.toasts.noConnectableNode)
            return
        }
        SereinVpnService.startVpn(
            context = app,
            node = node,
            settings = state.settings,
            bypassPackages = repository.bypassPackageNames(state)
        )
        showToast(strings.fmt(strings.toasts.connectingTemplate, node.name))
    }

    private fun hotSwapIfConnected(node: NodeConfig? = repository.activeSelectedNode()) {
        if (!tunnelState.value.isActive || node == null) return
        val state = snapshot.value
        SereinVpnService.hotSwapVpn(
            context = app,
            node = node,
            settings = state.settings,
            bypassPackages = repository.bypassPackageNames(state)
        )
    }

    // endregion

    // region Profile & Node Actions

    fun selectProfile(profileId: String) {
        val strings = currentStrings()
        repository.selectProfile(profileId)
        val profile = repository.activeProfile()
        _uiState.update {
            it.copy(
                activeGroupKey = profile?.groups?.firstOrNull()?.key,
                activeSheet = null
            )
        }
        hotSwapIfConnected()
        profile?.let { showToast(strings.fmt(strings.toasts.switchedProfileTemplate, it.name)) }
    }

    fun deleteProfile(profileId: String) {
        val strings = currentStrings()
        val target = snapshot.value.profiles.firstOrNull { it.id == profileId } ?: return
        val wasActive = snapshot.value.activeProfileId == profileId
        repository.deleteProfile(profileId)
        syncDefaultGroupKey()
        val nextNode = repository.activeSelectedNode()
        if (tunnelState.value.isActive) {
            if (nextNode == null) {
                SereinVpnService.stopVpn(app)
            } else if (wasActive) {
                hotSwapIfConnected(nextNode)
            }
        }
        showToast(strings.fmt(strings.toasts.profileDeletedTemplate, target.name))
    }

    fun exitDemoMode() {
        if (tunnelState.value.isActive) {
            SereinVpnService.stopVpn(app)
        }
        repository.clearAllProfilesToEmptyState()
        _uiState.update { it.copy(activeGroupKey = null) }
        showToast(currentStrings().toasts.demoExited)
    }

    fun switchToPureVaultMode() {
        val existing = snapshot.value.profiles.firstOrNull { it.type == ProfileType.PURE_VAULT }
        val target = existing ?: repository.addPureVaultProfile(currentStrings().home.pureVaultMode)
        selectProfile(target.id)
    }

    fun selectNodeInCurrentWorkspace(nodeId: String) {
        val strings = currentStrings()
        val state = snapshot.value
        val profile = repository.activeProfile(state)
        if (profile == null || profile.type == ProfileType.PURE_VAULT) {
            repository.selectVaultNode(nodeId)
        } else {
            val groupKey = _uiState.value.activeGroupKey
                ?.takeIf { key -> profile.groups.any { it.key == key } }
                ?: profile.groups.firstOrNull()?.key
            if (groupKey != null) {
                repository.selectGroupNode(profile.id, groupKey, nodeId)
            }
        }
        val selected = repository.allKnownNodes().firstOrNull { it.id == nodeId }
        if (tunnelState.value.isActive && selected != null) {
            hotSwapIfConnected(selected)
            showToast(strings.fmt(strings.toasts.hotSwitchedTemplate, selected.name))
        }
    }

    fun setRoutingMode(mode: RoutingMode) {
        val strings = currentStrings()
        repository.setRoutingMode(mode)
        hotSwapIfConnected()
        showToast(strings.fmt(strings.toasts.switchedModeTemplate, strings.models.routingModeLabel(mode)))
    }

    fun probeAllActiveNodes() {
        if (_uiState.value.isProbing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProbing = true) }
            repository.refreshMissingNodeGeoIpAsync()
            val results = repository.probeAllActiveNodes()
            val reachable = results.values.count { it > 0 }
            _uiState.update { it.copy(isProbing = false) }
            val strings = currentStrings()
            showToast(strings.fmt(strings.toasts.probeDoneTemplate, reachable, results.size))
        }
    }

    suspend fun probeSingleNode(draft: NodeConfig): Int {
        _uiState.update { it.copy(probingNodeId = draft.id) }
        val rtt = repository.probeNodeLatency(draft)
        _uiState.update { it.copy(probingNodeId = null) }
        return rtt
    }

    fun saveNode(
        node: NodeConfig,
        mountedYamlProfileIds: Set<String>
    ) {
        repository.upsertVaultNode(node)
        val currentProfiles = snapshot.value.profiles.filter { it.type == ProfileType.YAML }
        currentProfiles.forEach { profile ->
            val wasMounted = node.id in profile.injectedVaultIds
            val shouldMount = profile.id in mountedYamlProfileIds
            if (wasMounted != shouldMount) {
                repository.toggleInjectVaultNode(profile.id, node.id)
            }
        }
        popSubPage()
        val strings = currentStrings()
        showToast(strings.fmt(strings.toasts.nodeSavedTemplate, node.name))
    }

    fun duplicateNode(source: NodeConfig) {
        val strings = currentStrings()
        val copy = source.copy(
            id = "vault-copy-${UUID.randomUUID().toString().take(8)}",
            name = "${source.name}${strings.toasts.nodeCopySuffix}",
            latencyMs = null
        )
        repository.upsertVaultNode(copy)
        showToast(strings.toasts.nodeDuplicated)
    }

    fun deleteNode(nodeId: String) {
        repository.deleteVaultNode(nodeId)
        popSubPage()
        showToast(currentStrings().toasts.nodeDeleted)
    }

    fun importFromDecodedQr(rawText: String) {
        val strings = currentStrings()
        val text = rawText.trim()
        popSubPage()
        if (text.isBlank()) {
            showToast(strings.toasts.qrEmpty)
            return
        }
        if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
            showToast(strings.toasts.fetchingSubscription)
            importSubscriptionFromUrl(strings.toasts.qrProfileName, text)
            return
        }
        if (text.contains("proxies:") || text.contains("proxy-groups:")) {
            val res = repository.addYamlProfile(strings.toasts.qrYamlName, "", text)
            res.onSuccess { p ->
                _uiState.update { it.copy(activeGroupKey = p.groups.firstOrNull()?.key) }
                showToast(strings.fmt(strings.toasts.importedYamlTemplate, p.nodes.size))
            }.onFailure { err ->
                showToast(err.message ?: strings.toasts.yamlImportFailed)
            }
            return
        }
        val imported = repository.importNodesFromUriText(text)
        if (imported.isNotEmpty()) {
            showToast(
                strings.fmt(
                    strings.toasts.qrNodeImportedTemplate,
                    imported.first().name,
                    imported.first().protocol.displayName
                )
            )
        } else {
            showToast(strings.toasts.qrUnsupported)
        }
    }

    fun importSubscriptionFromUrl(fallbackName: String, subscriptionUrl: String) {
        viewModelScope.launch {
            val strings = currentStrings()
            val proxyPort = if (snapshot.value.settings.proxySubUpdate && tunnelState.value.isConnected) {
                tunnelState.value.localSocksPort.takeIf { it > 0 }
            } else null

            SubscriptionFetcher.fetch(subscriptionUrl, proxyPort)
                .onSuccess { fetched ->
                    val name = fetched.profileTitle
                        ?.let { if (it.endsWith(".yaml", true) || it.endsWith(".yml", true)) it else "$it.yaml" }
                        ?: fallbackName
                    val body = fetched.body
                    if (body.contains("proxies:") || body.contains("proxy-groups:")) {
                        repository.addYamlProfile(
                            name = name,
                            subscriptionUrl = subscriptionUrl,
                            yamlContent = body,
                            usedGb = fetched.usedGb ?: 0.0,
                            totalGb = fetched.totalGb ?: 0.0,
                            resetDays = fetched.resetDays ?: 0
                        )
                            .onSuccess { profile ->
                                _uiState.update {
                                    it.copy(
                                        activeGroupKey = profile.groups.firstOrNull()?.key,
                                        activeSheet = null
                                    )
                                }
                                showToast(strings.fmt(strings.toasts.subscribedTemplate, profile.name, profile.nodes.size))
                            }
                            .onFailure { showToast(it.message ?: strings.toasts.subYamlParseFailed) }
                    } else {
                        val nodes = repository.importNodesFromUriText(body)
                        if (nodes.isNotEmpty()) {
                            dismissSheet()
                            showToast(strings.fmt(strings.toasts.subNodesImportedTemplate, nodes.size))
                        } else {
                            showToast(strings.toasts.subNoValidNodes)
                        }
                    }
                }
                .onFailure { err ->
                    showToast(err.message ?: strings.toasts.subFetchFailed)
                }
        }
    }

    fun importFromClipboard() {
        val strings = currentStrings()
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
        dismissSheet()
        if (text.isBlank()) {
            showToast(strings.toasts.clipboardEmpty)
            return
        }
        if (text.contains("proxies:") || text.contains("proxy-groups:")) {
            val res = repository.addYamlProfile(strings.toasts.clipboardYamlName, "", text)
            res.onSuccess { p ->
                _uiState.update { it.copy(activeGroupKey = p.groups.firstOrNull()?.key) }
                showToast(strings.fmt(strings.toasts.importedYamlTemplate, p.nodes.size))
            }.onFailure { err ->
                showToast(err.message ?: strings.toasts.yamlImportFailed)
            }
            return
        }
        val imported = repository.importNodesFromUriText(text)
        if (imported.isNotEmpty()) {
            showToast(strings.fmt(strings.toasts.clipboardImportedTemplate, imported.size))
        } else {
            showToast(strings.toasts.clipboardUnrecognized)
        }
    }

    fun importYamlProfile(name: String, subscriptionUrl: String, yamlContent: String): Boolean {
        val strings = currentStrings()
        val result = repository.addYamlProfile(name, subscriptionUrl, yamlContent)
        return result.fold(
            onSuccess = { profile ->
                _uiState.update {
                    it.copy(
                        activeGroupKey = profile.groups.firstOrNull()?.key,
                        activeSheet = null
                    )
                }
                showToast(strings.fmt(strings.toasts.subscribedTemplate, profile.name, profile.nodes.size))
                true
            },
            onFailure = { err ->
                showToast(err.message ?: strings.toasts.yamlInvalid)
                false
            }
        )
    }

    fun refreshProfile(profileId: String) {
        val strings = currentStrings()
        val target = snapshot.value.profiles.firstOrNull { it.id == profileId }
        val url = target?.subscriptionUrl?.trim().orEmpty()
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            viewModelScope.launch {
                val proxyPort = if (snapshot.value.settings.proxySubUpdate && tunnelState.value.isConnected) {
                    tunnelState.value.localSocksPort.takeIf { it > 0 }
                } else null
                SubscriptionFetcher.fetch(url, proxyPort)
                    .onSuccess { fetched ->
                        repository.refreshProfileSubscription(
                            profileId = profileId,
                            freshYamlContent = fetched.body,
                            usedGb = fetched.usedGb,
                            totalGb = fetched.totalGb,
                            resetDays = fetched.resetDays
                        )
                            .onSuccess { showToast(strings.fmt(strings.toasts.refreshedRemoteTemplate, it.name)) }
                            .onFailure { showToast(it.message ?: strings.toasts.remoteMergeFailed) }
                    }
                    .onFailure { err ->
                        showToast(
                            strings.fmt(
                                strings.toasts.refreshFailedTemplate,
                                err.message ?: strings.toasts.networkError
                            )
                        )
                    }
            }
            return
        }
        repository.refreshProfileSubscription(profileId)
            .onSuccess { showToast(strings.fmt(strings.toasts.refreshedLocalTemplate, it.name)) }
            .onFailure { showToast(it.message ?: strings.toasts.refreshFailed) }
    }

    fun updateProfileYaml(profileId: String, yamlText: String): Boolean {
        val strings = currentStrings()
        return repository.updateProfileYaml(profileId, yamlText).fold(
            onSuccess = {
                popSubPage()
                showToast(strings.toasts.yamlApplied)
                true
            },
            onFailure = { err ->
                showToast(err.message ?: strings.toasts.yamlValidationFailed)
                false
            }
        )
    }

    // endregion

    // region Rules Actions

    fun saveRule(rule: RoutingRule, saveAsGlobal: Boolean) {
        val activeProfileId = repository.activeProfile()?.id
        if (saveAsGlobal || activeProfileId == null) {
            if (activeProfileId != null) {
                repository.deleteOverlayRule(activeProfileId, rule.id)
            }
            repository.upsertGlobalRule(rule.copy(isGlobal = true))
        } else {
            repository.deleteGlobalRule(rule.id)
            repository.upsertOverlayRule(activeProfileId, rule.copy(isGlobal = false))
        }
        popSubPage()
        showToast(currentStrings().toasts.ruleSaved)
    }

    fun deleteRule(ruleId: String, isGlobal: Boolean) {
        if (isGlobal) {
            repository.deleteGlobalRule(ruleId)
        } else {
            repository.activeProfile()?.let { repository.deleteOverlayRule(it.id, ruleId) }
        }
        popSubPage()
        showToast(currentStrings().toasts.ruleDeleted)
    }

    fun toggleRuleEnabled(rule: RoutingRule) {
        if (rule.isGlobal) {
            repository.toggleGlobalRule(rule.id)
        } else {
            repository.activeProfile()?.let { repository.toggleOverlayRule(it.id, rule.id) }
        }
    }

    fun saveQuickRuleForConnection(connection: LiveConnection, target: String) {
        val cleanHost = connection.host.substringBefore(":").trim()
        saveQuickRuleForHost(
            host = cleanHost.ifEmpty { connection.host },
            ruleType = RuleType.DOMAIN_SUFFIX,
            target = target,
            noteSource = connection.appName
        )
        dismissSheet()
    }

    fun saveQuickRuleForHost(
        host: String,
        ruleType: RuleType,
        target: String,
        noteSource: String
    ) {
        val strings = currentStrings()
        val cleanHost = host.substringBefore(":").trim()
        val rule = RoutingRule(
            id = "ovl-${UUID.randomUUID().toString().take(8)}",
            type = ruleType,
            pattern = cleanHost.ifEmpty { host },
            target = target,
            enabled = true,
            isGlobal = false,
            priorityTop = true,
            note = strings.fmt(strings.toasts.quickRuleNoteTemplate, noteSource)
        )
        val profile = repository.activeProfile()
        if (profile != null && profile.type == ProfileType.YAML) {
            repository.upsertOverlayRule(profile.id, rule)
        } else {
            repository.upsertGlobalRule(rule.copy(isGlobal = true))
        }
        showToast(strings.fmt(strings.toasts.quickRuleAddedTemplate, cleanHost, target))
    }

    // endregion

    // region Settings, Clipboard & Per-App

    fun setTheme(themeId: SereinThemeId) {
        repository.setTheme(themeId)
    }

    fun setLanguage(languageTag: String) {
        repository.setLanguage(languageTag)
        val resolved = SereinStringPackRegistry.resolve(languageTag)
        runCatching {
            TileService.requestListeningState(
                app,
                ComponentName(app, SereinTileService::class.java)
            )
        }
        if (tunnelState.value.isActive) {
            SereinVpnService.refreshLocale(app)
        }
        showToast(resolved.fmt(resolved.toasts.languageChangedTemplate, resolved.languageSpec.nativeName))
    }

    fun updateSettings(transform: (SereinSettings) -> SereinSettings) {
        repository.updateSettings(transform)
    }

    fun togglePerAppBypass(packageName: String) {
        repository.togglePerAppDirectBypass(packageName)
    }

    fun setAllPerAppBypass(directBypass: Boolean) {
        val strings = currentStrings()
        repository.setAllPerAppBypass(directBypass)
        showToast(if (directBypass) strings.toasts.perAppAllDirect else strings.toasts.perAppAllProxy)
    }

    fun refreshInstalledApps() {
        repository.refreshInstalledApps()
        showToast(currentStrings().toasts.appsRefreshed)
    }

    fun copyNodeShareUri(node: NodeConfig) {
        val strings = currentStrings()
        val uri = UriNodeParser.toShareUri(node)
        copyToClipboard("Serein Node URI", uri)
        showToast(strings.fmt(strings.toasts.shareUriCopiedTemplate, node.protocol.displayName))
    }

    fun exportBackupToClipboard() {
        val payload = repository.exportSereinBackup()
        copyToClipboard("Serein Backup", payload)
        showToast(currentStrings().toasts.backupExported)
    }

    fun resetToStarterData() {
        repository.resetToStarterData()
        syncDefaultGroupKey()
        showToast(currentStrings().toasts.demoLoaded)
    }

    fun clearToEmptyState() {
        if (tunnelState.value.isActive) {
            SereinVpnService.stopVpn(app)
        }
        repository.clearAllProfilesToEmptyState()
        _uiState.update { it.copy(activeGroupKey = null) }
        showToast(currentStrings().toasts.profilesCleared)
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    // endregion
}
