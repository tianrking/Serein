package eu.w0x7ce.serein.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import eu.w0x7ce.serein.i18n.packs.EnStrings
import eu.w0x7ce.serein.i18n.packs.ZhCnStrings
import eu.w0x7ce.serein.model.EngineDescriptor
import eu.w0x7ce.serein.model.EngineKind
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinThemeId
import eu.w0x7ce.serein.vpn.TunnelStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Metadata describing a registered Serein language pack.
 * Register additional languages via [SereinStringPackRegistry.register] without touching UI code.
 */
@Immutable
data class LanguageSpec(
    val tag: String,
    val nativeName: String,
    val englishName: String,
    val isRtl: Boolean = false
)

@Immutable
data class CommonStrings(
    val cancel: String,
    val save: String,
    val apply: String,
    val done: String,
    val back: String,
    val refresh: String,
    val delete: String,
    val add: String,
    val show: String,
    val hide: String,
    val none: String,
    val test: String,
    val proxy: String,
    val direct: String,
    val reject: String
)

@Immutable
data class TabStrings(
    val home: String,
    val profiles: String,
    val engine: String,
    val settings: String
)

@Immutable
data class TunnelStatusStrings(
    val disconnected: String,
    val connecting: String,
    val connected: String,
    val reconnecting: String,
    val error: String
) {
    fun labelFor(status: TunnelStatus): String = when (status) {
        TunnelStatus.DISCONNECTED -> disconnected
        TunnelStatus.CONNECTING -> connecting
        TunnelStatus.CONNECTED -> connected
        TunnelStatus.RECONNECTING -> reconnecting
        TunnelStatus.ERROR -> error
    }
}

@Immutable
data class HomeStrings(
    val title: String,
    val notConfigured: String,
    val pureVaultMode: String,
    val noNodeSelected: String,
    val selectNodePrompt: String,
    val routingLabel: String,
    val connectivityTest: String,
    val addServerSection: String,
    val serverCountTemplate: String,
    val modeRule: String,
    val modeGlobal: String,
    val modeDirect: String,
    val emptyTitle: String,
    val emptyBody: String,
    val importYamlCta: String,
    val createNodeCta: String,
    val scanQrCta: String,
    val clipboardImportCta: String,
    val loadDemoCta: String,
    val demoBannerText: String,
    val exitDemoAction: String,
    val allCountTemplate: String,
    val allNodes: String,
    val probing: String,
    val probe: String,
    val noVaultNodesTitle: String,
    val noVaultNodesBody: String,
    val newNodeAction: String,
    val noGroupNodes: String,
    val badgeInjected: String,
    val badgeRelay: String,
    val latencyTimeout: String
)

@Immutable
data class ProfilesStrings(
    val subtitle: String,
    val title: String,
    val importYaml: String,
    val sectionProfiles: String,
    val pureVaultMode: String,
    val pureVaultMetaTemplate: String,
    val activeBadge: String,
    val switchAction: String,
    val remainingGbTemplate: String,
    val profileMetaTemplate: String,
    val actionRefresh: String,
    val actionSource: String,
    val actionDelete: String,
    val deleteConfirmTitle: String,
    val deleteConfirmBodyTemplate: String,
    val sectionTools: String,
    val perAppProxy: String,
    val directCountTemplate: String,
    val domainTester: String,
    val globalRulesLabel: String,
    val domainTesterPlaceholder: String,
    val sectionRules: String,
    val addRule: String,
    val emptyRules: String,
    val scopeGlobal: String,
    val scopeCurrentProfile: String,
    val evalGlobalModeReason: String,
    val evalDirectModeReason: String,
    val evalMatchedReason: String,
    val evalFallbackReason: String
)

@Immutable
data class EngineStrings(
    val subtitle: String,
    val title: String,
    val settings: String,
    val metricDown: String,
    val metricUp: String,
    val metricMemory: String,
    val sectionPool: String,
    val poolTrailing: String,
    val statusStandbyTemplate: String,
    val statusRunningTemplate: String,
    val badgeOnDemandPending: String,
    val sectionConnections: String,
    val connectionsTrailing: String,
    val emptyConnectionsActive: String,
    val emptyConnectionsIdle: String,
    val tabSites: String,
    val tabCapture: String,
    val tabEngines: String,
    val capturePause: String,
    val captureResume: String,
    val captureClear: String,
    val metricTotalLabel: String,
    val metricPeakLabel: String,
    val metricSitesCountTemplate: String,
    val searchCapturePlaceholder: String,
    val filterAll: String,
    val filterActive: String,
    val filterProxy: String,
    val filterDirect: String,
    val siteReqCountTemplate: String,
    val sitePeakSpeedTemplate: String,
    val flowLiveBadge: String,
    val flowClosedBadge: String,
    val emptySitesActive: String,
    val emptySitesIdle: String,
    val emptyCaptureMatch: String,
    val tabOverview: String,
    val tabSitesShort: String,
    val tabApps: String,
    val tabCaptureShort: String,
    val captureExport: String,
    val metricAvgLabel: String,
    val sectionRouteSplit: String,
    val sectionProtocolSplit: String,
    val sectionTopSites: String,
    val sectionTopApps: String,
    val viewAll: String,
    val groupByRootSite: String,
    val groupByExactHost: String,
    val filterReject: String,
    val emptyAppsActive: String,
    val emptyAppsIdle: String,
    val activeFilterTemplate: String,
    val routeProxyLabel: String,
    val routeDirectLabel: String,
    val routeRejectLabel: String,
    val appTopDomainsEmpty: String,
    val sectionInsights: String,
    val insightTopAppTemplate: String,
    val insightTrackersTemplate: String,
    val insightSlowFlowsTemplate: String,
    val tapToInspect: String,
    val filterSlow: String,
    val filterTracker: String,
    val sortNewest: String,
    val sortLargest: String,
    val sortSlowest: String,
    val sortFastest: String,
    val trackerBadge: String,
    val slowBadge: String,
    val protocolFilterTemplate: String,
    val captureRibbonActiveTemplate: String,
    val captureRibbonPausedTemplate: String,
    val viewModeList: String,
    val viewModeTree: String,
    val filterStarred: String,
    val flowDetailTitle: String,
    val flowTabSummary: String,
    val flowTabActions: String,
    val flowTabRaw: String,
    val flowSectionTiming: String,
    val flowSectionNetwork: String,
    val flowSectionQuickRules: String,
    val flowSectionPivots: String,
    val ruleScopeExact: String,
    val ruleScopeSuffix: String,
    val copyCsvRow: String,
    val flowSourcePort: String,
    val flowServiceLabel: String
)

@Immutable
data class NodeEditorStrings(
    val titleNew: String,
    val titleEdit: String,
    val sectionProtocolEngine: String,
    val transportProtocol: String,
    val driverEngine: String,
    val sectionServer: String,
    val regionFlag: String,
    val regionAutoBadge: String,
    val regionManualBadge: String,
    val regionDetecting: String,
    val regionDetectAction: String,
    val regionOverrideAction: String,
    val regionResetAuto: String,
    val regionPendingHint: String,
    val nodeName: String,
    val nodeNamePlaceholder: String,
    val serverAddress: String,
    val serverAddressPlaceholder: String,
    val port: String,
    val probeRunning: String,
    val probeAction: String,
    val probeStatusTesting: String,
    val probeStatusUntested: String,
    val probeStatusTimeout: String,
    val sectionParamsTemplate: String,
    val tlsPaddingPolicy: String,
    val paddingMinimal: String,
    val paddingBalanced: String,
    val paddingAggressive: String,
    val utlsFingerprint: String,
    val allowInsecure: String,
    val allowInsecureSubtitle: String,
    val sectionRelayYaml: String,
    val relayNodeLabel: String,
    val relayNone: String,
    val injectIntoTemplate: String,
    val injectSubtitle: String,
    val copyShareUri: String,
    val showQrShare: String,
    val duplicateNode: String,
    val deleteNode: String
)

@Immutable
data class RuleEditorStrings(
    val titleNew: String,
    val titleEdit: String,
    val sectionType: String,
    val sectionPattern: String,
    val regexValid: String,
    val regexInvalid: String,
    val regexEmptyError: String,
    val regexInvalidFallback: String,
    val regexPresets: String,
    val sandboxTitle: String,
    val sandboxHit: String,
    val sandboxMiss: String,
    val sandboxPlaceholder: String,
    val sectionTargetScope: String,
    val targetLabel: String,
    val scopeLabel: String,
    val scopeCurrent: String,
    val scopeGlobal: String,
    val priorityLabel: String,
    val priorityTop: String,
    val priorityBottom: String,
    val noResolveSubtitle: String,
    val noteLabel: String,
    val notePlaceholder: String,
    val deleteRule: String
)

@Immutable
data class YamlEditorStrings(
    val valid: String,
    val invalidFallback: String,
    val summaryTemplate: String
)

@Immutable
data class SettingsStrings(
    val title: String,
    val sectionLanguage: String,
    val languageFollowSystem: String,
    val languageFollowSystemSubtitleTemplate: String,
    val sectionAppearance: String,
    val sectionNetwork: String,
    val fakeIpTitle: String,
    val fakeIpSubtitle: String,
    val lanShareTitle: String,
    val lanShareSubtitle: String,
    val ipv6Title: String,
    val ipv6Subtitle: String,
    val udpFallbackTitle: String,
    val udpFallbackSubtitle: String,
    val proxySubTitle: String,
    val proxySubSubtitle: String,
    val watchdogTitle: String,
    val watchdogSubtitle: String,
    val autoStartTitle: String,
    val autoStartSubtitle: String,
    val sectionBackupSystem: String,
    val exportBackupTitle: String,
    val exportBackupSubtitle: String,
    val alwaysOnTitle: String,
    val alwaysOnSubtitle: String,
    val openSystem: String,
    val sectionMaintenance: String,
    val resetStarter: String,
    val clearEmpty: String,
    val clearConfirmTitle: String,
    val clearConfirmBody: String,
    val complianceTitle: String,
    val complianceSubtitle: String
)

@Immutable
data class PerAppStrings(
    val title: String,
    val descriptionTemplate: String,
    val searchPlaceholder: String,
    val allProxy: String,
    val allDirect: String,
    val sectionInstalledTemplate: String,
    val emptyMatch: String
)

@Immutable
data class QrStrings(
    val scannerTitle: String,
    val galleryError: String,
    val permissionTitle: String,
    val permissionBody: String,
    val grantCamera: String,
    val torchOff: String,
    val torchOn: String,
    val scannerHint: String,
    val pickFromGallery: String,
    val shareTitle: String,
    val shareContentDesc: String,
    val copyShareUri: String
)

@Immutable
data class SheetStrings(
    val switchProfileTitle: String,
    val profileRowMetaTemplate: String,
    val pureVaultTitle: String,
    val pureVaultMetaTemplate: String,
    val addTitle: String,
    val addScanQrTitle: String,
    val addScanQrSubtitle: String,
    val addClipboardTitle: String,
    val addClipboardSubtitle: String,
    val addNewNodeTitle: String,
    val addNewNodeSubtitle: String,
    val addImportYamlTitle: String,
    val addImportYamlSubtitle: String,
    val addNewRuleTitle: String,
    val addNewRuleSubtitle: String,
    val importYamlTitle: String,
    val importDefaultName: String,
    val importNameLabel: String,
    val importUrlLabel: String,
    val importUrlPlaceholder: String,
    val importFetchUrl: String,
    val importConfirm: String,
    val importFallbackName: String,
    val ruleSetDirect: String,
    val ruleSetReject: String,
    val ruleSetTargetTemplate: String,
    val ruleSetProxy: String,
    val flowDetailDestination: String,
    val flowDetailRoute: String,
    val flowDetailTraffic: String,
    val flowDetailStatus: String,
    val flowDetailApp: String,
    val flowDetailDuration: String,
    val flowDetailSpeed: String,
    val copyHost: String,
    val copyIp: String,
    val copyJson: String,
    val flowDetailStartTime: String,
    val flowDetailAvgSpeed: String,
    val flowActionFilterHost: String,
    val flowActionFilterApp: String,
    val appDetailTopDomains: String,
    val appActionViewCapture: String,
    val appActionBypassOn: String,
    val appActionBypassOff: String,
    val exportTitle: String,
    val exportJsonTitle: String,
    val exportJsonSubtitle: String,
    val exportCsvTitle: String,
    val exportCsvSubtitle: String,
    val consentTitle: String,
    val consentBody: String,
    val consentDeny: String,
    val consentAccept: String
)

@Immutable
data class VpnStrings(
    val serviceLabel: String,
    val channelName: String,
    val channelDesc: String,
    val disconnectAction: String,
    val tileDisconnected: String,
    val tileConnecting: String,
    val statusNoNodeError: String,
    val statusHotSwapping: String,
    val statusEstablishing: String,
    val statusTunDenied: String,
    val statusTunProtectedTemplate: String,
    val statusLocalProxyTemplate: String,
    val statusTunGuardingTemplate: String,
    val statusStartFailed: String
)

@Immutable
data class ToastStrings(
    val disconnected: String,
    val importOrCreateFirst: String,
    val vpnPermissionDenied: String,
    val noConnectableNode: String,
    val connectingTemplate: String,
    val switchedProfileTemplate: String,
    val hotSwitchedTemplate: String,
    val switchedModeTemplate: String,
    val probeDoneTemplate: String,
    val nodeSavedTemplate: String,
    val nodeCopySuffix: String,
    val nodeDuplicated: String,
    val nodeDeleted: String,
    val qrEmpty: String,
    val fetchingSubscription: String,
    val qrProfileName: String,
    val qrYamlName: String,
    val importedYamlTemplate: String,
    val yamlImportFailed: String,
    val qrNodeImportedTemplate: String,
    val qrUnsupported: String,
    val subscribedTemplate: String,
    val subYamlParseFailed: String,
    val subNodesImportedTemplate: String,
    val subNoValidNodes: String,
    val subFetchFailed: String,
    val clipboardEmpty: String,
    val clipboardYamlName: String,
    val clipboardImportedTemplate: String,
    val clipboardUnrecognized: String,
    val yamlInvalid: String,
    val refreshedRemoteTemplate: String,
    val remoteMergeFailed: String,
    val refreshFailedTemplate: String,
    val networkError: String,
    val refreshedLocalTemplate: String,
    val refreshFailed: String,
    val yamlApplied: String,
    val yamlValidationFailed: String,
    val ruleSaved: String,
    val ruleDeleted: String,
    val quickRuleNoteTemplate: String,
    val quickRuleAddedTemplate: String,
    val perAppAllDirect: String,
    val perAppAllProxy: String,
    val appsRefreshed: String,
    val shareUriCopiedTemplate: String,
    val backupExported: String,
    val starterRestored: String,
    val demoLoaded: String,
    val demoExited: String,
    val profileDeletedTemplate: String,
    val profilesCleared: String,
    val languageChangedTemplate: String,
    val trafficReportCopied: String,
    val trafficCsvCopied: String,
    val copiedTemplate: String,
    val appBypassUpdatedTemplate: String
)

@Immutable
data class ThemeLabel(
    val name: String,
    val subtitle: String
)

@Immutable
data class ThemeLabelStrings(
    val daylight: ThemeLabel,
    val midnight: ThemeLabel,
    val rose: ThemeLabel,
    val azure: ThemeLabel,
    val lavender: ThemeLabel,
    val sage: ThemeLabel
) {
    fun forId(themeId: SereinThemeId): ThemeLabel = when (themeId) {
        SereinThemeId.DAYLIGHT -> daylight
        SereinThemeId.MIDNIGHT -> midnight
        SereinThemeId.ROSE -> rose
        SereinThemeId.AZURE -> azure
        SereinThemeId.LAVENDER -> lavender
        SereinThemeId.SAGE -> sage
    }
}

@Immutable
data class ProtocolStrings(
    val subtitle: String,
    val fieldLabels: Map<String, String> = emptyMap(),
    val fieldPlaceholders: Map<String, String> = emptyMap()
)

@Immutable
data class RegexPresetStrings(
    val label: String,
    val description: String
)

@Immutable
data class ModelLabelStrings(
    val routingModeRule: String,
    val routingModeRuleSub: String,
    val routingModeGlobal: String,
    val routingModeGlobalSub: String,
    val routingModeDirect: String,
    val routingModeDirectSub: String,
    val ruleTypeDomainRegex: String,
    val ruleTypeDomainSuffix: String,
    val ruleTypeDomain: String,
    val ruleTypeDomainKeyword: String,
    val ruleTypeIpCidr: String,
    val ruleTypeGeosite: String,
    val ruleTypeGeoip: String,
    val ruleTypeDstPort: String,
    val ruleTypeProcessName: String,
    val ruleTypeNetwork: String,
    val engineKindInProcess: String,
    val engineKindOutOfProcess: String,
    val engineKindPlayFeature: String,
    val engineNameById: Map<String, String> = emptyMap(),
    val engineMetaById: Map<String, String> = emptyMap(),
    val protocols: Map<ProtocolType, ProtocolStrings> = emptyMap(),
    val regexPresets: Map<String, RegexPresetStrings> = emptyMap()
) {
    fun routingModeLabel(mode: RoutingMode): String = when (mode) {
        RoutingMode.RULE -> routingModeRule
        RoutingMode.GLOBAL -> routingModeGlobal
        RoutingMode.DIRECT -> routingModeDirect
    }

    fun routingModeSubtitle(mode: RoutingMode): String = when (mode) {
        RoutingMode.RULE -> routingModeRuleSub
        RoutingMode.GLOBAL -> routingModeGlobalSub
        RoutingMode.DIRECT -> routingModeDirectSub
    }

    fun ruleTypeLabel(type: RuleType): String = when (type) {
        RuleType.DOMAIN_REGEX -> ruleTypeDomainRegex
        RuleType.DOMAIN_SUFFIX -> ruleTypeDomainSuffix
        RuleType.DOMAIN -> ruleTypeDomain
        RuleType.DOMAIN_KEYWORD -> ruleTypeDomainKeyword
        RuleType.IP_CIDR -> ruleTypeIpCidr
        RuleType.GEOSITE -> ruleTypeGeosite
        RuleType.GEOIP -> ruleTypeGeoip
        RuleType.DST_PORT -> ruleTypeDstPort
        RuleType.PROCESS_NAME -> ruleTypeProcessName
        RuleType.NETWORK -> ruleTypeNetwork
    }

    fun engineKindLabel(kind: EngineKind): String = when (kind) {
        EngineKind.IN_PROCESS -> engineKindInProcess
        EngineKind.OUT_OF_PROCESS -> engineKindOutOfProcess
        EngineKind.PLAY_FEATURE -> engineKindPlayFeature
    }

    fun engineName(engine: EngineDescriptor): String = engineNameById[engine.id] ?: engine.name

    fun engineNameById(engineId: String): String = engineNameById[engineId] ?: engineId

    fun engineMeta(engine: EngineDescriptor): String = engineMetaById[engine.id] ?: engine.meta

    fun protocolSubtitle(protocol: ProtocolType, fallback: String): String =
        protocols[protocol]?.subtitle ?: fallback

    fun fieldLabel(protocol: ProtocolType, key: String, fallback: String): String =
        protocols[protocol]?.fieldLabels?.get(key) ?: fallback

    fun fieldPlaceholder(protocol: ProtocolType, key: String, fallback: String): String =
        protocols[protocol]?.fieldPlaceholders?.get(key) ?: fallback

    fun presetLabel(presetId: String, fallback: String): String =
        regexPresets[presetId]?.label ?: fallback
}

@Immutable
data class StarterStrings(
    val auroraProfileName: String,
    val auroraUpdatedLabel: String,
    val auroraAiRuleNote: String,
    val auroraLanRuleNote: String,
    val workProfileName: String,
    val workUpdatedLabel: String,
    val workInternalRuleNote: String,
    val pureVaultProfileName: String,
    val pureVaultUpdatedLabel: String,
    val globalAdRuleNote: String,
    val globalPrivateRuleNote: String,
    val globalQuicRuleNote: String,
    val sampleAlipayName: String,
    val sampleWechatName: String
)

@Immutable
data class SereinStrings(
    val languageSpec: LanguageSpec,
    val common: CommonStrings,
    val tabs: TabStrings,
    val tunnel: TunnelStatusStrings,
    val home: HomeStrings,
    val profiles: ProfilesStrings,
    val engine: EngineStrings,
    val nodeEditor: NodeEditorStrings,
    val ruleEditor: RuleEditorStrings,
    val yamlEditor: YamlEditorStrings,
    val settings: SettingsStrings,
    val perApp: PerAppStrings,
    val qr: QrStrings,
    val sheets: SheetStrings,
    val vpn: VpnStrings,
    val toasts: ToastStrings,
    val themes: ThemeLabelStrings,
    val models: ModelLabelStrings,
    val starter: StarterStrings
) {
    fun fmt(template: String, vararg args: Any?): String {
        var result = template
        args.forEachIndexed { index, value ->
            result = result.replace("{$index}", value?.toString().orEmpty())
        }
        return result
    }
}

private class RegisteredPack(
    val spec: LanguageSpec,
    private val provider: () -> SereinStrings
) {
    @Volatile
    private var cached: SereinStrings? = null

    fun get(): SereinStrings = cached ?: synchronized(this) {
        cached ?: provider().also { cached = it }
    }
}

/**
 * Central, thread-safe, extensible Language Pack Registry for Serein.
 *
 * Adding a new language (e.g. Japanese, Korean, Persian, Russian, Spanish) requires only:
 * 1. Providing a [SereinStrings] instance (or `EnStrings.copy(...)` for partial packs).
 * 2. Calling [register] with its BCP-47 [LanguageSpec].
 */
object SereinStringPackRegistry {
    const val SYSTEM_TAG = "system"
    const val DEFAULT_TAG = "en"

    private val lock = Any()
    private val insertionOrder = mutableListOf<String>()
    private val packs = ConcurrentHashMap<String, RegisteredPack>()
    private val _registryVersion = MutableStateFlow(0)
    val registryVersion: StateFlow<Int> = _registryVersion.asStateFlow()

    init {
        registerBuiltInPacks()
    }

    private fun registerBuiltInPacks() {
        register(EnStrings.languageSpec) { EnStrings }
        register(ZhCnStrings.languageSpec) { ZhCnStrings }
    }

    fun register(spec: LanguageSpec, provider: () -> SereinStrings) {
        val key = normalizeTag(spec.tag)
        require(key.isNotEmpty() && key != SYSTEM_TAG) {
            "Invalid language pack tag: ${spec.tag}"
        }
        synchronized(lock) {
            if (!packs.containsKey(key)) {
                insertionOrder.add(key)
            }
            packs[key] = RegisteredPack(spec, provider)
            _registryVersion.value += 1
        }
    }

    fun unregister(tag: String): Boolean {
        val key = normalizeTag(tag)
        if (key == DEFAULT_TAG) return false
        synchronized(lock) {
            insertionOrder.remove(key)
            val removed = packs.remove(key) != null
            if (removed) {
                _registryVersion.value += 1
            }
            return removed
        }
    }

    fun registeredLanguages(): List<LanguageSpec> = synchronized(lock) {
        insertionOrder.mapNotNull { packs[it]?.spec }
    }

    fun isRegistered(tag: String): Boolean = packs.containsKey(normalizeTag(tag))

    fun resolveSpec(
        requestedTag: String = SYSTEM_TAG,
        systemLocale: Locale = Locale.getDefault()
    ): LanguageSpec = resolvePack(requestedTag, systemLocale).spec

    fun resolve(
        requestedTag: String = SYSTEM_TAG,
        systemLocale: Locale = Locale.getDefault()
    ): SereinStrings = resolvePack(requestedTag, systemLocale).get()

    private fun resolvePack(requestedTag: String, systemLocale: Locale): RegisteredPack {
        val normalizedRequest = normalizeTag(requestedTag)
        val candidates = if (normalizedRequest.isEmpty() || normalizedRequest == SYSTEM_TAG) {
            buildLocaleCandidates(systemLocale)
        } else {
            buildTagCandidates(normalizedRequest)
        }

        for (candidate in candidates) {
            packs[candidate]?.let { return it }
        }
        return packs[DEFAULT_TAG]
            ?: error("Default language pack '$DEFAULT_TAG' is not registered.")
    }

    private fun buildLocaleCandidates(locale: Locale): List<String> {
        val out = linkedSetOf<String>()
        val language = normalizeTag(locale.language)
        val script = normalizeTag(locale.script)
        val country = normalizeTag(locale.country)

        if (language.isNotEmpty() && script.isNotEmpty() && country.isNotEmpty()) {
            out += "$language-$script-$country"
        }
        if (language.isNotEmpty() && country.isNotEmpty()) {
            out += "$language-$country"
        }
        if (language.isNotEmpty() && script.isNotEmpty()) {
            out += "$language-$script"
        }
        // Smart Chinese script mapping
        if (language == "zh") {
            if (script == "hant" || country in setOf("tw", "hk", "mo")) {
                out += "zh-tw"
                out += "zh-hk"
            }
            out += "zh-cn"
        }
        if (language.isNotEmpty()) {
            out += language
            // Fallback to first registered variant of same base language
            synchronized(lock) {
                insertionOrder.firstOrNull { it.startsWith("$language-") }?.let { out += it }
            }
        }
        out += DEFAULT_TAG
        return out.toList()
    }

    private fun buildTagCandidates(normalizedTag: String): List<String> {
        val out = linkedSetOf<String>()
        out += normalizedTag
        val parts = normalizedTag.split('-')
        if (parts.size >= 2) {
            val base = parts[0]
            if (base == "zh") {
                if (parts.any { it == "hant" || it == "tw" || it == "hk" || it == "mo" }) {
                    out += "zh-tw"
                    out += "zh-hk"
                }
                out += "zh-cn"
            }
            out += base
            synchronized(lock) {
                insertionOrder.firstOrNull { it.startsWith("$base-") }?.let { out += it }
            }
        } else if (normalizedTag == "zh") {
            out += "zh-cn"
        }
        out += DEFAULT_TAG
        return out.toList()
    }

    private fun normalizeTag(raw: String): String =
        raw.trim().replace('_', '-').lowercase(Locale.ROOT)
}

val LocalSereinStrings = staticCompositionLocalOf<SereinStrings> {
    SereinStringPackRegistry.resolve(SereinStringPackRegistry.DEFAULT_TAG)
}

val LocalSereinLanguageTag = staticCompositionLocalOf { SereinStringPackRegistry.DEFAULT_TAG }

@Composable
@ReadOnlyComposable
fun rememberSereinStrings(): SereinStrings = LocalSereinStrings.current
