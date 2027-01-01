package eu.w0x7ce.serein.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import eu.w0x7ce.serein.SereinApp
import eu.w0x7ce.serein.core.ProcessEngineManager
import eu.w0x7ce.serein.data.SereinRepository
import eu.w0x7ce.serein.data.SubscriptionFetcher
import eu.w0x7ce.serein.data.UriNodeParser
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
import eu.w0x7ce.serein.vpn.SereinVpnService
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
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
import kotlin.math.sin

enum class SereinTab(val label: String) {
    HOME("连接"),
    PROFILES("配置"),
    ENGINE("引擎")
}

sealed interface SereinSubPage {
    data class NodeEditor(val nodeId: String?, val isNew: Boolean = nodeId == null) : SereinSubPage
    data class RuleEditor(
        val ruleId: String?,
        val isGlobal: Boolean = false,
        val isNew: Boolean = ruleId == null
    ) : SereinSubPage
    data class YamlEditor(val profileId: String) : SereinSubPage
    data object PerApp : SereinSubPage
    data object Settings : SereinSubPage
    data object QrScanner : SereinSubPage
}

sealed interface SereinSheet {
    data object ProfileSwitcher : SereinSheet
    data object AddAction : SereinSheet
    data object ImportYaml : SereinSheet
    data class NodeQrShare(val node: NodeConfig) : SereinSheet
    data class ConnectionRuleAction(val connection: LiveConnection) : SereinSheet
}

data class SereinUiState(
    val activeTab: SereinTab = SereinTab.HOME,
    val activeGroupKey: String? = null,
    val pureProtocolFilter: ProtocolType? = null,
    val toastMessage: String? = null,
    val isProbing: Boolean = false,
    val probingNodeId: String? = null,
    val elapsedSeconds: Long = 0L,
    val throughputSamples: List<Float> = List(32) { 0f },
    val subPageStack: List<SereinSubPage> = emptyList(),
    val activeSheet: SereinSheet? = null,
    val showVpnConsentDialog: Boolean = false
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
            var phase = 0
            while (isActive) {
                delay(1000L)
                val tunnel = tunnelState.value
                if (tunnel.status == TunnelStatus.CONNECTED && tunnel.connectedSinceMs > 0L) {
                    val elapsed = ((System.currentTimeMillis() - tunnel.connectedSinceMs) / 1000L).coerceAtLeast(0L)
                    phase++
                    val nextSample = if (tunnel.rxBytesPerSec > 0L) {
                        (tunnel.rxBytesPerSec.toFloat() / (1024f * 1024f)).coerceIn(0.15f, 1.0f)
                    } else {
                        // Subtle alive heartbeat baseline when tunnel is connected & idle
                        (0.18f + 0.08f * ((sin(phase * 0.65) + 1.0) / 2.0)).toFloat()
                    }
                    _uiState.update { state ->
                        state.copy(
                            elapsedSeconds = elapsed,
                            throughputSamples = (state.throughputSamples.drop(1) + nextSample)
                        )
                    }
                } else if (_uiState.value.elapsedSeconds != 0L || _uiState.value.throughputSamples.any { it > 0.01f }) {
                    _uiState.update { state ->
                        state.copy(
                            elapsedSeconds = 0L,
                            throughputSamples = state.throughputSamples.drop(1) + 0f
                        )
                    }
                }
            }
        }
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
        val current = tunnelState.value
        if (current.isActive) {
            SereinVpnService.stopVpn(app)
            showToast("已断开加密隧道")
            return
        }

        val node = repository.activeSelectedNode()
        if (node == null) {
            showToast("请先导入 YAML 或新建节点")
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
            showToast("未授予系统 VPN 权限")
        }
    }

    private fun startVpnNow() {
        val state = snapshot.value
        val node = repository.activeSelectedNode(state)
        if (node == null) {
            showToast("当前无可连接节点")
            return
        }
        SereinVpnService.startVpn(
            context = app,
            node = node,
            settings = state.settings,
            bypassPackages = repository.bypassPackageNames(state)
        )
        showToast("正在连接 ${node.name}")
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
        repository.selectProfile(profileId)
        val profile = repository.activeProfile()
        _uiState.update {
            it.copy(
                activeGroupKey = profile?.groups?.firstOrNull()?.key,
                activeSheet = null
            )
        }
        hotSwapIfConnected()
        profile?.let { showToast("已切换至 ${it.name}") }
    }

    fun switchToPureVaultMode() {
        val existing = snapshot.value.profiles.firstOrNull { it.type == ProfileType.PURE_VAULT }
        val target = existing ?: repository.addPureVaultProfile("纯自建模式")
        selectProfile(target.id)
    }

    fun selectNodeInCurrentWorkspace(nodeId: String) {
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
            showToast("已热切换至 ${selected.name}")
        }
    }

    fun setRoutingMode(mode: RoutingMode) {
        repository.setRoutingMode(mode)
        showToast("已切换至${mode.label}")
    }

    fun probeAllActiveNodes() {
        if (_uiState.value.isProbing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isProbing = true) }
            val results = repository.probeAllActiveNodes()
            val reachable = results.values.count { it > 0 }
            _uiState.update { it.copy(isProbing = false) }
            showToast("测速完成 · $reachable/${results.size} 个节点可达")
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
        showToast("已保存节点 ${node.name}")
    }

    fun duplicateNode(source: NodeConfig) {
        val copy = source.copy(
            id = "vault-copy-${UUID.randomUUID().toString().take(8)}",
            name = "${source.name} 副本",
            latencyMs = null
        )
        repository.upsertVaultNode(copy)
        showToast("已创建节点副本")
    }

    fun deleteNode(nodeId: String) {
        repository.deleteVaultNode(nodeId)
        popSubPage()
        showToast("已删除节点")
    }

    fun importFromDecodedQr(rawText: String) {
        val text = rawText.trim()
        popSubPage()
        if (text.isBlank()) {
            showToast("二维码内容为空")
            return
        }
        if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
            showToast("正在拉取订阅…")
            importSubscriptionFromUrl("扫码订阅.yaml", text)
            return
        }
        if (text.contains("proxies:") || text.contains("proxy-groups:")) {
            val res = repository.addYamlProfile("扫码配置.yaml", "", text)
            res.onSuccess { p ->
                _uiState.update { it.copy(activeGroupKey = p.groups.firstOrNull()?.key) }
                showToast("已导入 YAML 配置 (${p.nodes.size} 节点)")
            }.onFailure { err ->
                showToast(err.message ?: "YAML 导入失败")
            }
            return
        }
        val imported = repository.importNodesFromUriText(text)
        if (imported.isNotEmpty()) {
            showToast("扫码导入成功：${imported.first().name} (${imported.first().protocol.displayName})")
        } else {
            showToast("已识别二维码但不是支持的节点或订阅")
        }
    }

    fun importSubscriptionFromUrl(fallbackName: String, subscriptionUrl: String) {
        viewModelScope.launch {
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
                        repository.addYamlProfile(name, subscriptionUrl, body)
                            .onSuccess { profile ->
                                _uiState.update {
                                    it.copy(
                                        activeGroupKey = profile.groups.firstOrNull()?.key,
                                        activeSheet = null
                                    )
                                }
                                showToast("已订阅 ${profile.name} (${profile.nodes.size} 节点)")
                            }
                            .onFailure { showToast(it.message ?: "订阅 YAML 解析失败") }
                    } else {
                        val nodes = repository.importNodesFromUriText(body)
                        if (nodes.isNotEmpty()) {
                            dismissSheet()
                            showToast("已从订阅导入 ${nodes.size} 个节点")
                        } else {
                            showToast("订阅内容中未找到有效节点")
                        }
                    }
                }
                .onFailure { err ->
                    showToast(err.message ?: "订阅拉取失败")
                }
        }
    }

    fun importFromClipboard() {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val text = cm?.primaryClip?.getItemAt(0)?.coerceToText(app)?.toString()?.trim().orEmpty()
        dismissSheet()
        if (text.isBlank()) {
            showToast("剪贴板为空")
            return
        }
        if (text.contains("proxies:") || text.contains("proxy-groups:")) {
            val res = repository.addYamlProfile("剪贴板订阅.yaml", "", text)
            res.onSuccess { p ->
                _uiState.update { it.copy(activeGroupKey = p.groups.firstOrNull()?.key) }
                showToast("已导入 YAML 配置 (${p.nodes.size} 节点)")
            }.onFailure { err ->
                showToast(err.message ?: "YAML 导入失败")
            }
            return
        }
        val imported = repository.importNodesFromUriText(text)
        if (imported.isNotEmpty()) {
            showToast("已从剪贴板识别导入 ${imported.size} 个节点")
        } else {
            showToast("未识别到有效节点链接或 Clash YAML")
        }
    }

    fun importYamlProfile(name: String, subscriptionUrl: String, yamlContent: String): Boolean {
        val result = repository.addYamlProfile(name, subscriptionUrl, yamlContent)
        return result.fold(
            onSuccess = { profile ->
                _uiState.update {
                    it.copy(
                        activeGroupKey = profile.groups.firstOrNull()?.key,
                        activeSheet = null
                    )
                }
                showToast("已导入 ${profile.name} (${profile.nodes.size} 节点)")
                true
            },
            onFailure = { err ->
                showToast(err.message ?: "YAML 格式无效")
                false
            }
        )
    }

    fun refreshProfile(profileId: String) {
        val target = snapshot.value.profiles.firstOrNull { it.id == profileId }
        val url = target?.subscriptionUrl?.trim().orEmpty()
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            viewModelScope.launch {
                val proxyPort = if (snapshot.value.settings.proxySubUpdate && tunnelState.value.isConnected) {
                    tunnelState.value.localSocksPort.takeIf { it > 0 }
                } else null
                SubscriptionFetcher.fetch(url, proxyPort)
                    .onSuccess { fetched ->
                        repository.refreshProfileSubscription(profileId, fetched.body)
                            .onSuccess { showToast("已从远端刷新 ${it.name}，保留自定义规则") }
                            .onFailure { showToast(it.message ?: "远端 YAML 合并失败") }
                    }
                    .onFailure { err ->
                        showToast("刷新失败：${err.message ?: "网络异常"}")
                    }
            }
            return
        }
        repository.refreshProfileSubscription(profileId)
            .onSuccess { showToast("已刷新 ${it.name}，保留自定义规则") }
            .onFailure { showToast(it.message ?: "刷新失败") }
    }

    fun updateProfileYaml(profileId: String, yamlText: String): Boolean {
        return repository.updateProfileYaml(profileId, yamlText).fold(
            onSuccess = {
                popSubPage()
                showToast("已应用 YAML 变更")
                true
            },
            onFailure = { err ->
                showToast(err.message ?: "YAML 校验失败")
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
        showToast("已保存分流规则")
    }

    fun deleteRule(ruleId: String, isGlobal: Boolean) {
        if (isGlobal) {
            repository.deleteGlobalRule(ruleId)
        } else {
            repository.activeProfile()?.let { repository.deleteOverlayRule(it.id, ruleId) }
        }
        popSubPage()
        showToast("已删除规则")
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
        val rule = RoutingRule(
            id = "ovl-${UUID.randomUUID().toString().take(8)}",
            type = RuleType.DOMAIN_SUFFIX,
            pattern = cleanHost.ifEmpty { connection.host },
            target = target,
            enabled = true,
            isGlobal = false,
            priorityTop = true,
            note = "由活跃连接 ${connection.appName} 快速创建"
        )
        val profile = repository.activeProfile()
        if (profile != null && profile.type == ProfileType.YAML) {
            repository.upsertOverlayRule(profile.id, rule)
        } else {
            repository.upsertGlobalRule(rule.copy(isGlobal = true))
        }
        dismissSheet()
        showToast("已添加规则：$cleanHost → $target")
    }

    // endregion

    // region Settings, Clipboard & Per-App

    fun setTheme(themeId: SereinThemeId) {
        repository.setTheme(themeId)
    }

    fun updateSettings(transform: (SereinSettings) -> SereinSettings) {
        repository.updateSettings(transform)
    }

    fun togglePerAppBypass(packageName: String) {
        repository.togglePerAppDirectBypass(packageName)
    }

    fun setAllPerAppBypass(directBypass: Boolean) {
        repository.setAllPerAppBypass(directBypass)
        showToast(if (directBypass) "已设为全部直连" else "已恢复全部经由代理")
    }

    fun refreshInstalledApps() {
        repository.refreshInstalledApps()
        showToast("已刷新应用列表")
    }

    fun copyNodeShareUri(node: NodeConfig) {
        val uri = UriNodeParser.toShareUri(node)
        copyToClipboard("Serein Node URI", uri)
        showToast("已复制 ${node.protocol.displayName} 分享链接")
    }

    fun exportBackupToClipboard() {
        val payload = repository.exportSereinBackup()
        copyToClipboard("Serein Backup", payload)
        showToast("已导出 .serein 备份至剪贴板")
    }

    fun resetToStarterData() {
        repository.resetToStarterData()
        syncDefaultGroupKey()
        showToast("已恢复默认示例配置")
    }

    fun clearToEmptyState() {
        if (tunnelState.value.isActive) {
            SereinVpnService.stopVpn(app)
        }
        repository.clearAllProfilesToEmptyState()
        _uiState.update { it.copy(activeGroupKey = null) }
        showToast("已清空配置")
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    // endregion
}
