package eu.w0x7ce.serein.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.PerAppItem
import eu.w0x7ce.serein.model.PolicyGroup
import eu.w0x7ce.serein.model.ProfileType
import eu.w0x7ce.serein.model.ProtocolSchemaCatalog
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.SereinSettings
import eu.w0x7ce.serein.model.SereinSnapshot
import eu.w0x7ce.serein.model.SereinThemeId
import eu.w0x7ce.serein.model.YamlProfile
import eu.w0x7ce.serein.vpn.TunnelRuntimeState
import eu.w0x7ce.serein.vpn.TunnelStateBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

private val Context.sereinPrefs: DataStore<Preferences> by preferencesDataStore(name = "serein_prefs")

/**
 * Single source of truth for Serein Android application state.
 * Persists `SereinSnapshot` atomically to JSON on disk and mirrors fast boot/UI preferences
 * in Jetpack DataStore Preferences.
 */
class SereinRepository(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val snapshotFile = File(context.filesDir, "serein_snapshot.json")

    private val _snapshot = MutableStateFlow(loadOrSeedSnapshot())
    val snapshot: StateFlow<SereinSnapshot> = _snapshot.asStateFlow()

    val tunnelState: StateFlow<TunnelRuntimeState> = TunnelStateBus.state

    init {
        scope.launch {
            resolveAndUpdateNodeGeoIp()
        }
        scope.launch {
            syncPreferencesFromSnapshot(_snapshot.value)
            refreshInstalledAppsInternal()
        }
    }

    // region Query Helpers

    fun activeProfile(state: SereinSnapshot = _snapshot.value): YamlProfile? {
        val id = state.activeProfileId ?: return state.profiles.firstOrNull()
        return state.profiles.firstOrNull { it.id == id } ?: state.profiles.firstOrNull()
    }

    fun allKnownNodes(state: SereinSnapshot = _snapshot.value): List<NodeConfig> {
        val map = linkedMapOf<String, NodeConfig>()
        state.vaultNodes.forEach { map[it.id] = it }
        state.profiles.forEach { profile ->
            profile.nodes.forEach { map[it.id] = it }
        }
        return map.values.toList()
    }

    fun activeEffectiveNodes(state: SereinSnapshot = _snapshot.value): List<NodeConfig> {
        val profile = activeProfile(state) ?: return state.vaultNodes
        return when (profile.type) {
            ProfileType.PURE_VAULT -> state.vaultNodes
            ProfileType.YAML -> {
                val injected = state.vaultNodes.filter { it.id in profile.injectedVaultIds }
                (profile.nodes + injected).distinctBy { it.id }
            }
        }
    }

    fun activeSelectedNode(state: SereinSnapshot = _snapshot.value): NodeConfig? {
        val profile = activeProfile(state)
        if (profile == null || profile.type == ProfileType.PURE_VAULT) {
            return state.vaultNodes.firstOrNull { it.id == state.activeVaultNodeId }
                ?: state.vaultNodes.firstOrNull()
        }
        val effective = activeEffectiveNodes(state)
        val firstSelectedId = profile.groups.firstOrNull()?.selectedNodeId
        return effective.firstOrNull { it.id == firstSelectedId }
            ?: effective.firstOrNull()
            ?: state.vaultNodes.firstOrNull()
    }

    fun activeEffectiveRules(state: SereinSnapshot = _snapshot.value): List<RoutingRule> {
        val profile = activeProfile(state)
        val overlay = profile?.overlayRules.orEmpty()
        val parsedBase = profile?.yamlSource?.takeIf { it.isNotBlank() }?.let {
            ClashYamlParser.parse(it, profile.id).rules
        }.orEmpty()
        return buildList {
            addAll(overlay.filter { it.priorityTop })
            addAll(state.globalRules.filter { it.priorityTop })
            addAll(parsedBase)
            addAll(overlay.filterNot { it.priorityTop })
            addAll(state.globalRules.filterNot { it.priorityTop })
        }
    }

    fun bypassPackageNames(state: SereinSnapshot = _snapshot.value): List<String> =
        state.perAppItems.filter { it.directBypass }.map { it.packageName }

    // endregion

    // region Profile CRUD

    fun selectProfile(profileId: String) {
        mutate { current ->
            if (current.profiles.none { it.id == profileId }) current
            else current.copy(activeProfileId = profileId)
        }
    }

    fun addYamlProfile(
        name: String,
        subscriptionUrl: String,
        yamlContent: String,
        usedGb: Double = 0.0,
        totalGb: Double = 0.0,
        resetDays: Int = 0
    ): Result<YamlProfile> {
        val validation = ClashYamlParser.validateYaml(yamlContent)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.error ?: "YAML 格式无效"))
        }
        val id = "prof-${UUID.randomUUID().toString().take(8)}"
        val parsed = ClashYamlParser.parse(yamlContent, profileIdPrefix = id)
        val profile = YamlProfile(
            id = id,
            type = ProfileType.YAML,
            name = name.trim().ifEmpty { "YAML Profile" },
            subscriptionUrl = subscriptionUrl.trim(),
            usedGb = usedGb.coerceAtLeast(0.0),
            totalGb = totalGb.coerceAtLeast(0.0),
            resetDays = resetDays.coerceAtLeast(0),
            lastUpdatedLabel = "Just now",
            groups = parsed.groups,
            nodes = parsed.nodes,
            injectedVaultIds = emptyList(),
            overlayRules = emptyList(),
            yamlSource = yamlContent
        )
        mutate { rawCurrent ->
            val current = stripDemoIfNeeded(rawCurrent)
            current.copy(
                activeProfileId = profile.id,
                profiles = current.profiles + profile
            )
        }
        refreshMissingNodeGeoIpAsync(profile.nodes.map { it.id })
        return Result.success(profile)
    }

    fun addPureVaultProfile(name: String = "Self-Hosted Vault"): YamlProfile {
        val profile = YamlProfile(
            id = "prof-vault-${UUID.randomUUID().toString().take(6)}",
            type = ProfileType.PURE_VAULT,
            name = name.trim().ifEmpty { "Self-Hosted Vault" },
            lastUpdatedLabel = "Local"
        )
        mutate { rawCurrent ->
            val current = stripDemoIfNeeded(rawCurrent)
            current.copy(
                activeProfileId = profile.id,
                profiles = current.profiles + profile
            )
        }
        return profile
    }

    fun updateProfileYaml(profileId: String, yamlContent: String): Result<YamlProfile> {
        val validation = ClashYamlParser.validateYaml(yamlContent)
        if (!validation.isValid) {
            return Result.failure(IllegalArgumentException(validation.error ?: "YAML 校验失败"))
        }
        var updatedProfile: YamlProfile? = null
        mutate { current ->
            val newProfiles = current.profiles.map { profile ->
                if (profile.id == profileId && profile.type == ProfileType.YAML) {
                    ClashYamlParser.mergeRefresh(profile, yamlContent, updatedLabel = "刚刚编辑")
                        .also { updatedProfile = it }
                } else {
                    profile
                }
            }
            current.copy(profiles = newProfiles)
        }
        return updatedProfile?.let { Result.success(it) }
            ?: Result.failure(NoSuchElementException("未找到指定的 YAML 订阅"))
    }

    fun refreshProfileSubscription(
        profileId: String,
        freshYamlContent: String? = null,
        usedGb: Double? = null,
        totalGb: Double? = null,
        resetDays: Int? = null
    ): Result<YamlProfile> {
        val target = _snapshot.value.profiles.firstOrNull { it.id == profileId }
            ?: return Result.failure(NoSuchElementException("未找到指定订阅"))
        val source = freshYamlContent?.takeIf { it.isNotBlank() } ?: target.yamlSource
        if (target.type != ProfileType.YAML || source.isBlank()) {
            return Result.success(target)
        }
        val baseMerged = ClashYamlParser.mergeRefresh(target, source, updatedLabel = "Just now")
        val merged = baseMerged.copy(
            usedGb = usedGb?.coerceAtLeast(0.0) ?: baseMerged.usedGb,
            totalGb = totalGb?.coerceAtLeast(0.0) ?: baseMerged.totalGb,
            resetDays = resetDays?.coerceAtLeast(0) ?: baseMerged.resetDays
        )
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { if (it.id == profileId) merged else it }
            )
        }
        return Result.success(merged)
    }

    fun deleteProfile(profileId: String) {
        mutate { current ->
            val remaining = current.profiles.filterNot { it.id == profileId }
            val nextActive = if (current.activeProfileId == profileId) {
                remaining.firstOrNull()?.id
            } else {
                current.activeProfileId
            }
            current.copy(
                activeProfileId = nextActive,
                profiles = remaining
            )
        }
    }

    fun selectGroupNode(profileId: String, groupKey: String, nodeId: String) {
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { profile ->
                    if (profile.id != profileId) profile
                    else profile.copy(
                        groups = profile.groups.map { group ->
                            if (group.key == groupKey) group.copy(selectedNodeId = nodeId) else group
                        }
                    )
                }
            )
        }
    }

    // endregion

    // region Vault Nodes & Per-YAML Injection

    fun upsertVaultNode(node: NodeConfig) {
        mutate { rawCurrent ->
            val current = stripDemoIfNeeded(rawCurrent)
            val exists = current.vaultNodes.any { it.id == node.id }
            val updatedList = if (exists) {
                current.vaultNodes.map { if (it.id == node.id) node else it }
            } else {
                current.vaultNodes + node
            }
            val nextVaultSelected = current.activeVaultNodeId ?: node.id
            current.copy(
                vaultNodes = updatedList,
                activeVaultNodeId = nextVaultSelected
            )
        }
        if (!node.countryManualOverride && (node.countryCode.equals("UN", true) || node.resolvedIp.isBlank())) {
            refreshMissingNodeGeoIpAsync(listOf(node.id))
        }
    }

    fun importNodesFromUriText(rawText: String): List<NodeConfig> {
        val parsed = UriNodeParser.parseBatch(rawText)
        if (parsed.isEmpty()) return emptyList()
        mutate { rawCurrent ->
            val current = stripDemoIfNeeded(rawCurrent)
            current.copy(
                vaultNodes = current.vaultNodes + parsed,
                activeVaultNodeId = current.activeVaultNodeId ?: parsed.first().id
            )
        }
        refreshMissingNodeGeoIpAsync(parsed.map { it.id })
        return parsed
    }

    fun deleteVaultNode(nodeId: String) {
        mutate { current ->
            val remainingVault = current.vaultNodes.filterNot { it.id == nodeId }
            val cleanedProfiles = current.profiles.map { profile ->
                profile.copy(
                    injectedVaultIds = profile.injectedVaultIds.filterNot { it == nodeId },
                    groups = profile.groups.map { group ->
                        val candidates = group.candidateNodeIds.filterNot { it == nodeId }
                        val selected = if (group.selectedNodeId == nodeId) candidates.firstOrNull() else group.selectedNodeId
                        group.copy(selectedNodeId = selected, candidateNodeIds = candidates)
                    }
                )
            }
            val nextActiveVault = if (current.activeVaultNodeId == nodeId) {
                remainingVault.firstOrNull()?.id
            } else {
                current.activeVaultNodeId
            }
            current.copy(
                vaultNodes = remainingVault,
                activeVaultNodeId = nextActiveVault,
                profiles = cleanedProfiles
            )
        }
    }

    fun selectVaultNode(nodeId: String) {
        mutate { current ->
            if (current.vaultNodes.none { it.id == nodeId }) current
            else current.copy(activeVaultNodeId = nodeId)
        }
    }

    fun toggleInjectVaultNode(profileId: String, vaultNodeId: String) {
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { profile ->
                    if (profile.id != profileId || profile.type != ProfileType.YAML) {
                        profile
                    } else {
                        val isInjected = vaultNodeId in profile.injectedVaultIds
                        val nextInjected = if (isInjected) {
                            profile.injectedVaultIds - vaultNodeId
                        } else {
                            profile.injectedVaultIds + vaultNodeId
                        }
                        val nextGroups = profile.groups.map { group ->
                            val nextCandidates = if (isInjected) {
                                group.candidateNodeIds.filterNot { it == vaultNodeId }
                            } else {
                                (listOf(vaultNodeId) + group.candidateNodeIds).distinct()
                            }
                            val nextSelected = if (isInjected && group.selectedNodeId == vaultNodeId) {
                                nextCandidates.firstOrNull()
                            } else {
                                group.selectedNodeId
                            }
                            group.copy(
                                selectedNodeId = nextSelected,
                                candidateNodeIds = nextCandidates
                            )
                        }
                        profile.copy(
                            injectedVaultIds = nextInjected,
                            groups = nextGroups
                        )
                    }
                }
            )
        }
    }

    // endregion

    // region Overlay & Global Rules

    fun upsertOverlayRule(profileId: String, rule: RoutingRule) {
        val cleanRule = rule.copy(isGlobal = false)
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { profile ->
                    if (profile.id != profileId) profile
                    else {
                        val exists = profile.overlayRules.any { it.id == cleanRule.id }
                        val nextRules = if (exists) {
                            profile.overlayRules.map { if (it.id == cleanRule.id) cleanRule else it }
                        } else {
                            listOf(cleanRule) + profile.overlayRules
                        }
                        profile.copy(overlayRules = nextRules)
                    }
                }
            )
        }
    }

    fun deleteOverlayRule(profileId: String, ruleId: String) {
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { profile ->
                    if (profile.id != profileId) profile
                    else profile.copy(overlayRules = profile.overlayRules.filterNot { it.id == ruleId })
                }
            )
        }
    }

    fun toggleOverlayRule(profileId: String, ruleId: String) {
        mutate { current ->
            current.copy(
                profiles = current.profiles.map { profile ->
                    if (profile.id != profileId) profile
                    else profile.copy(
                        overlayRules = profile.overlayRules.map { rule ->
                            if (rule.id == ruleId) rule.copy(enabled = !rule.enabled) else rule
                        }
                    )
                }
            )
        }
    }

    fun upsertGlobalRule(rule: RoutingRule) {
        val cleanRule = rule.copy(isGlobal = true)
        mutate { rawCurrent ->
            val current = stripDemoIfNeeded(rawCurrent)
            val exists = current.globalRules.any { it.id == cleanRule.id }
            val next = if (exists) {
                current.globalRules.map { if (it.id == cleanRule.id) cleanRule else it }
            } else {
                listOf(cleanRule) + current.globalRules
            }
            current.copy(globalRules = next)
        }
    }

    fun deleteGlobalRule(ruleId: String) {
        mutate { current ->
            current.copy(globalRules = current.globalRules.filterNot { it.id == ruleId })
        }
    }

    fun toggleGlobalRule(ruleId: String) {
        mutate { current ->
            current.copy(
                globalRules = current.globalRules.map { rule ->
                    if (rule.id == ruleId) rule.copy(enabled = !rule.enabled) else rule
                }
            )
        }
    }

    // endregion

    // region Per-App VPN Discovery & Toggle

    fun refreshInstalledApps() {
        scope.launch {
            refreshInstalledAppsInternal()
        }
    }

    private fun refreshInstalledAppsInternal() {
        val discovered = runCatching {
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            resolved.mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                pkg to label
            }.distinctBy { it.first }.sortedBy { it.second.lowercase() }
        }.getOrDefault(emptyList())

        if (discovered.isEmpty()) return

        mutate { current ->
            val existingBypassMap = current.perAppItems.associate { it.packageName to it.directBypass }
            val merged = discovered.map { (pkg, label) ->
                PerAppItem(
                    packageName = pkg,
                    appName = label,
                    directBypass = existingBypassMap[pkg] ?: isDefaultDirectBypassApp(pkg)
                )
            }
            current.copy(perAppItems = merged)
        }
    }

    fun togglePerAppDirectBypass(packageName: String) {
        mutate { current ->
            current.copy(
                perAppItems = current.perAppItems.map { item ->
                    if (item.packageName == packageName) item.copy(directBypass = !item.directBypass)
                    else item
                }
            )
        }
    }

    fun setAllPerAppBypass(directBypass: Boolean) {
        mutate { current ->
            current.copy(
                perAppItems = current.perAppItems.map { it.copy(directBypass = directBypass) }
            )
        }
    }

    // endregion

    // region Settings

    fun updateSettings(transform: (SereinSettings) -> SereinSettings) {
        mutate { current ->
            current.copy(settings = transform(current.settings))
        }
    }

    fun setTheme(themeId: SereinThemeId) = updateSettings { it.copy(themeId = themeId) }

    fun setLanguage(languageTag: String) = updateSettings { it.copy(languageTag = languageTag) }

    fun setRoutingMode(mode: RoutingMode) = updateSettings { it.copy(routingMode = mode) }

    fun acceptVpnConsent() = updateSettings { it.copy(vpnConsentAccepted = true) }

    // endregion

    // region GeoIP Auto Flag Detection

    suspend fun detectRegionForHost(host: String): GeoIpResult? =
        NodeGeoIpResolver.resolveHost(host)

    fun refreshMissingNodeGeoIpAsync(targetIds: Collection<String>? = null) {
        scope.launch {
            resolveAndUpdateNodeGeoIp(targetIds)
        }
    }

    suspend fun resolveAndUpdateNodeGeoIp(targetIds: Collection<String>? = null) = coroutineScope {
        val filterSet = targetIds?.toSet()
        val candidates = allKnownNodes(_snapshot.value).filter { node ->
            !node.countryManualOverride &&
                node.host.isNotBlank() &&
                (filterSet == null || node.id in filterSet) &&
                (node.countryCode.equals("UN", true) || node.resolvedIp.isBlank())
        }.take(12)
        if (candidates.isEmpty()) return@coroutineScope

        val resolvedMap = candidates.map { node ->
            async(Dispatchers.IO) {
                NodeGeoIpResolver.resolveHost(node.host)?.let { node.id to it }
            }
        }.awaitAll().filterNotNull().toMap()

        if (resolvedMap.isEmpty()) return@coroutineScope

        mutate { current ->
            val applyGeo: (NodeConfig) -> NodeConfig = { node ->
                val geo = resolvedMap[node.id]
                if (geo != null && !node.countryManualOverride) {
                    node.copy(
                        countryCode = geo.countryCode,
                        resolvedIp = geo.ip,
                        regionLabel = geo.regionLabel
                    )
                } else {
                    node
                }
            }
            current.copy(
                vaultNodes = current.vaultNodes.map(applyGeo),
                profiles = current.profiles.map { profile ->
                    profile.copy(nodes = profile.nodes.map(applyGeo))
                }
            )
        }
    }

    // endregion

    // region Latency Probing (Real TCP Socket on Dispatchers.IO)

    suspend fun probeNodeLatency(node: NodeConfig, timeoutMs: Int = 2500): Int = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        val latency = runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(node.host, node.port), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - startNanos) / 1_000_000L).toInt()
            elapsedMs.coerceAtLeast(1)
        }.getOrDefault(-1)

        updateNodeLatency(node.id, latency)
        latency
    }

    suspend fun probeAllActiveNodes(timeoutMs: Int = 2500): Map<String, Int> = coroutineScope {
        val nodes = activeEffectiveNodes()
        nodes.map { node ->
            async(Dispatchers.IO) {
                node.id to probeNodeLatency(node, timeoutMs)
            }
        }.awaitAll().toMap()
    }

    private fun updateNodeLatency(nodeId: String, latencyMs: Int) {
        mutate { current ->
            val updatedVault = current.vaultNodes.map {
                if (it.id == nodeId) it.copy(latencyMs = latencyMs) else it
            }
            val updatedProfiles = current.profiles.map { profile ->
                profile.copy(
                    nodes = profile.nodes.map {
                        if (it.id == nodeId) it.copy(latencyMs = latencyMs) else it
                    }
                )
            }
            current.copy(vaultNodes = updatedVault, profiles = updatedProfiles)
        }
    }

    // endregion

    // region .serein Backup Export & Import

    fun exportSereinBackup(passphrase: String = ""): String {
        val rawJson = json.encodeToString(_snapshot.value).toByteArray(StandardCharsets.UTF_8)
        return if (passphrase.isBlank()) {
            val b64 = Base64.getEncoder().encodeToString(rawJson)
            "$BACKUP_PREFIX_PLAIN$b64"
        } else {
            val key = deriveAesKey(passphrase)
            val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val ciphertext = cipher.doFinal(rawJson)
            val combined = iv + ciphertext
            val b64 = Base64.getEncoder().encodeToString(combined)
            "$BACKUP_PREFIX_ENC$b64"
        }
    }

    fun importSereinBackup(payload: String, passphrase: String = ""): Result<SereinSnapshot> = runCatching {
        val trimmed = payload.trim()
        val jsonBytes = when {
            trimmed.startsWith(BACKUP_PREFIX_ENC) -> {
                require(passphrase.isNotBlank()) { "该 .serein 备份已加密，请输入解密口令" }
                val combined = Base64.getDecoder().decode(trimmed.removePrefix(BACKUP_PREFIX_ENC))
                require(combined.size > 12) { "加密备份数据损坏" }
                val iv = combined.copyOfRange(0, 12)
                val ciphertext = combined.copyOfRange(12, combined.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(passphrase), GCMParameterSpec(128, iv))
                cipher.doFinal(ciphertext)
            }

            trimmed.startsWith(BACKUP_PREFIX_PLAIN) -> {
                Base64.getDecoder().decode(trimmed.removePrefix(BACKUP_PREFIX_PLAIN))
            }

            trimmed.startsWith("{") -> {
                trimmed.toByteArray(StandardCharsets.UTF_8)
            }

            else -> error("无法识别的 .serein 备份格式")
        }

        val restored = json.decodeFromString<SereinSnapshot>(String(jsonBytes, StandardCharsets.UTF_8))
        _snapshot.value = restored
        persistSnapshotAsync(restored)
        restored
    }

    // endregion

    // region Reset & Empty State

    fun resetToStarterData() {
        val current = _snapshot.value
        val seeded = StarterDataFactory.createStarterSnapshot(current.settings.languageTag).let { demo ->
            demo.copy(
                settings = current.settings,
                perAppItems = current.perAppItems.ifEmpty { demo.perAppItems },
                isDemoData = true
            )
        }
        _snapshot.value = seeded
        persistSnapshotAsync(seeded)
    }

    fun clearAllProfilesToEmptyState() {
        mutate { current ->
            current.copy(
                activeProfileId = null,
                activeVaultNodeId = null,
                profiles = emptyList(),
                vaultNodes = emptyList(),
                globalRules = emptyList(),
                isDemoData = false
            )
        }
    }

    private fun stripDemoIfNeeded(current: SereinSnapshot): SereinSnapshot {
        if (!current.isDemoData) return current
        return current.copy(
            activeProfileId = null,
            activeVaultNodeId = null,
            profiles = emptyList(),
            vaultNodes = emptyList(),
            globalRules = emptyList(),
            isDemoData = false
        )
    }

    // endregion

    // region Boot Preference Helper

    suspend fun shouldAutoStartOnBoot(): Boolean {
        val prefs = context.sereinPrefs.data.first()
        val autoStart = prefs[KEY_AUTO_START] ?: _snapshot.value.settings.autoStartOnBoot
        val consented = prefs[KEY_VPN_CONSENT] ?: _snapshot.value.settings.vpnConsentAccepted
        return autoStart && consented
    }

    // endregion

    // region Internal Persistence

    private fun mutate(transform: (SereinSnapshot) -> SereinSnapshot) {
        val updated = transform(_snapshot.value)
        _snapshot.value = updated
        persistSnapshotAsync(updated)
    }

    private fun persistSnapshotAsync(snapshot: SereinSnapshot) {
        scope.launch {
            writeSnapshotAtomically(snapshot)
            syncPreferencesFromSnapshot(snapshot)
        }
    }

    private fun writeSnapshotAtomically(snapshot: SereinSnapshot) {
        runCatching {
            val encoded = json.encodeToString(snapshot)
            val tmpFile = File(context.filesDir, "serein_snapshot.json.tmp")
            tmpFile.writeText(encoded, StandardCharsets.UTF_8)
            if (!tmpFile.renameTo(snapshotFile)) {
                snapshotFile.writeText(encoded, StandardCharsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private suspend fun syncPreferencesFromSnapshot(snapshot: SereinSnapshot) {
        runCatching {
            context.sereinPrefs.edit { prefs ->
                prefs[KEY_AUTO_START] = snapshot.settings.autoStartOnBoot
                prefs[KEY_VPN_CONSENT] = snapshot.settings.vpnConsentAccepted
                prefs[KEY_THEME_ID] = snapshot.settings.themeId.name
                prefs[KEY_LANGUAGE_TAG] = snapshot.settings.languageTag
                snapshot.activeProfileId?.let { prefs[KEY_ACTIVE_PROFILE] = it }
                    ?: prefs.remove(KEY_ACTIVE_PROFILE)
            }
        }
    }

    private fun loadOrSeedSnapshot(): SereinSnapshot {
        if (snapshotFile.exists()) {
            val loaded = runCatching {
                json.decodeFromString<SereinSnapshot>(snapshotFile.readText(StandardCharsets.UTF_8))
            }.getOrNull()
            if (loaded != null) {
                if (StarterDataFactory.isLegacyUnmodifiedDemo(loaded)) {
                    val cleaned = loaded.copy(
                        activeProfileId = null,
                        activeVaultNodeId = null,
                        profiles = emptyList(),
                        vaultNodes = emptyList(),
                        globalRules = emptyList(),
                        engines = loaded.engines.ifEmpty { ProtocolSchemaCatalog.defaultEngines },
                        isDemoData = false
                    )
                    writeSnapshotAtomically(cleaned)
                    return cleaned
                }
                return loaded.copy(
                    engines = loaded.engines.ifEmpty { ProtocolSchemaCatalog.defaultEngines }
                )
            }
        }
        return SereinSnapshot(
            version = SereinSnapshot.CURRENT_SCHEMA_VERSION,
            engines = ProtocolSchemaCatalog.defaultEngines,
            isDemoData = false
        )
    }

    private fun deriveAesKey(passphrase: String): SecretKeySpec {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(passphrase.toByteArray(StandardCharsets.UTF_8))
        return SecretKeySpec(hash, "AES")
    }

    private fun isDefaultDirectBypassApp(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return lower.contains("bank") ||
            lower.contains("alipay") ||
            lower.contains("tencent.mm") ||
            lower.contains("unionpay")
    }

    companion object {
        private const val BACKUP_PREFIX_PLAIN = "SEREIN1:PLAIN:"
        private const val BACKUP_PREFIX_ENC = "SEREIN1:AESGCM:"

        private val KEY_AUTO_START = booleanPreferencesKey("auto_start_on_boot")
        private val KEY_VPN_CONSENT = booleanPreferencesKey("vpn_consent_accepted")
        private val KEY_THEME_ID = stringPreferencesKey("theme_id")
        private val KEY_LANGUAGE_TAG = stringPreferencesKey("language_tag")
        private val KEY_ACTIVE_PROFILE = stringPreferencesKey("active_profile_id")
    }
}

internal object StarterDataFactory {

    private const val STARTER_YAML_AURORA = """
proxies:
  - name: "🇯🇵 Tokyo IPLC 01"
    type: vless
    server: jp-iplc-01.aurora.example
    port: 443
    uuid: 11111111-2222-3333-4444-555555555555
    flow: xtls-rprx-vision
    servername: www.apple.com
    client-fingerprint: chrome
  - name: "🇸🇬 Singapore Edge 02"
    type: hysteria2
    server: sg-edge-02.aurora.example
    port: 443
    password: demo-hy2-password
    sni: cdn.aurora.example
  - name: "🇭🇰 Hong Kong BGP 03"
    type: trojan
    server: hk-bgp-03.aurora.example
    port: 443
    password: demo-trojan-password
    sni: hk.aurora.example
  - name: "🇺🇸 Silicon Valley AI 04"
    type: vless
    server: us-sjc-04.aurora.example
    port: 443
    uuid: 66666666-7777-8888-9999-aaaaaaaaaaaa
    flow: xtls-rprx-vision
    servername: www.icloud.com

proxy-groups:
  - name: "Proxy"
    type: select
    proxies:
      - "🇯🇵 Tokyo IPLC 01"
      - "🇸🇬 Singapore Edge 02"
      - "🇭🇰 Hong Kong BGP 03"
      - "🇺🇸 Silicon Valley AI 04"
  - name: "AI Services"
    type: select
    proxies:
      - "🇺🇸 Silicon Valley AI 04"
      - "🇯🇵 Tokyo IPLC 01"
      - "🇸🇬 Singapore Edge 02"
  - name: "Streaming"
    type: select
    proxies:
      - "🇯🇵 Tokyo IPLC 01"
      - "🇭🇰 Hong Kong BGP 03"
      - "🇸🇬 Singapore Edge 02"

rules:
  - GEOSITE,OPENAI,AI Services
  - GEOSITE,NETFLIX,Streaming
  - GEOSITE,CN,DIRECT
  - GEOIP,PRIVATE,DIRECT,no-resolve
  - GEOIP,CN,DIRECT,no-resolve
  - MATCH,Proxy
"""

    private const val STARTER_YAML_WORK = """
proxies:
  - name: "🇩🇪 Frankfurt Corp WG"
    type: wireguard
    server: de-corp.work.example
    port: 51820
    public-key: DemoPeerPublicKey1234567890
  - name: "🇬🇧 London Dev Relay"
    type: ss
    server: uk-dev.work.example
    port: 8388
    cipher: 2022-blake3-aes-128-gcm
    password: demo-ss-password

proxy-groups:
  - name: "Work Route"
    type: select
    proxies:
      - "🇩🇪 Frankfurt Corp WG"
      - "🇬🇧 London Dev Relay"

rules:
  - DOMAIN-SUFFIX,github.com,Work Route
  - DOMAIN-SUFFIX,corp.internal,DIRECT
  - IP-CIDR,10.0.0.0/8,DIRECT,no-resolve
  - MATCH,Work Route
"""

    private val DEMO_PROFILE_IDS = setOf("prof-aurora", "prof-work", "prof-pure-vault")
    private val DEMO_VAULT_IDS = setOf("vault-jp-anytls", "vault-sg-mieru", "vault-us-reality", "vault-de-naive")
    private val DEMO_GLOBAL_RULE_IDS = setOf("glb-ad-regex", "glb-private-geoip", "glb-quic-port")

    /**
     * Detects an unmodified legacy auto-seeded demo snapshot so upgrading users
     * land cleanly in a zero-built-in-node production state without touching real data.
     */
    internal fun isLegacyUnmodifiedDemo(snapshot: SereinSnapshot): Boolean {
        if (snapshot.profiles.isEmpty()) return false
        val onlyDemoProfiles = snapshot.profiles.all { it.id in DEMO_PROFILE_IDS }
        val onlyDemoVault = snapshot.vaultNodes.all { it.id in DEMO_VAULT_IDS }
        val onlyDemoGlobalRules = snapshot.globalRules.all { it.id in DEMO_GLOBAL_RULE_IDS }
        return onlyDemoProfiles && onlyDemoVault && onlyDemoGlobalRules
    }

    fun createStarterSnapshot(languageTag: String = SereinStringPackRegistry.SYSTEM_TAG): SereinSnapshot {
        val vaultNodes = listOf(
            NodeConfig(
                id = "vault-jp-anytls",
                countryCode = "JP",
                name = "🇯🇵 Tokyo AnyTLS Self-Host",
                protocol = ProtocolType.ANYTLS,
                host = "tokyo-anytls.serein.example",
                port = 443,
                engineId = "engine-anytls",
                latencyMs = 42,
                utlsFingerprint = "chrome",
                tlsPadding = "balanced",
                params = mapOf(
                    "password" to "serein-anytls-demo",
                    "sni" to "cdn.serein.example",
                    "alpn" to "h2,http/1.1"
                )
            ),
            NodeConfig(
                id = "vault-sg-mieru",
                countryCode = "SG",
                name = "🇸🇬 Singapore Mieru Stealth",
                protocol = ProtocolType.MIERU,
                host = "sg-mieru.serein.example",
                port = 8443,
                engineId = "engine-mieru",
                latencyMs = 58,
                params = mapOf(
                    "username" to "serein",
                    "password" to "mieru-secret-demo",
                    "transport" to "TCP",
                    "multiplexing" to "MULTIPLEXING_MIDDLE",
                    "mtu" to "1400"
                )
            ),
            NodeConfig(
                id = "vault-us-reality",
                countryCode = "US",
                name = "🇺🇸 Oregon VLESS Reality",
                protocol = ProtocolType.VLESS_REALITY,
                host = "us-reality.serein.example",
                port = 443,
                engineId = "core-singbox",
                latencyMs = 128,
                utlsFingerprint = "safari",
                params = mapOf(
                    "uuid" to "e7a2b520-1c4f-4a8e-9b2d-8f12c9a0e411",
                    "flow" to "xtls-rprx-vision",
                    "sni" to "www.apple.com",
                    "publicKey" to "DemoRealityPublicKeyBase64Url",
                    "shortId" to "a1b2c3d4",
                    "network" to "tcp"
                )
            ),
            NodeConfig(
                id = "vault-de-naive",
                countryCode = "DE",
                name = "🇩🇪 Frankfurt NaiveProxy",
                protocol = ProtocolType.NAIVE_PROXY,
                host = "de-naive.serein.example",
                port = 443,
                engineId = "engine-naive",
                latencyMs = 164,
                tlsPadding = "aggressive",
                params = mapOf(
                    "username" to "naive-user",
                    "password" to "naive-pass-demo",
                    "scheme" to "https",
                    "sni" to "de-naive.serein.example"
                )
            )
        )

        val auroraParsed = ClashYamlParser.parse(STARTER_YAML_AURORA, profileIdPrefix = "prof-aurora")
        val auroraNodes = auroraParsed.nodes.mapIndexed { idx, node ->
            node.copy(latencyMs = listOf(46, 63, 29, 134).getOrElse(idx) { 80 })
        }
        val auroraGroups = auroraParsed.groups.mapIndexed { idx, group ->
            if (idx == 0) {
                group.copy(
                    candidateNodeIds = (listOf("vault-jp-anytls") + group.candidateNodeIds).distinct()
                )
            } else {
                group
            }
        }

        val starter = SereinStringPackRegistry.resolve(languageTag).starter
        val auroraProfile = YamlProfile(
            id = "prof-aurora",
            type = ProfileType.YAML,
            name = starter.auroraProfileName,
            subscriptionUrl = "https://sub.aurora.example/clash/v2?token=demo",
            usedGb = 68.4,
            totalGb = 300.0,
            resetDays = 14,
            lastUpdatedLabel = starter.auroraUpdatedLabel,
            groups = auroraGroups,
            nodes = auroraNodes,
            injectedVaultIds = listOf("vault-jp-anytls"),
            overlayRules = listOf(
                RoutingRule(
                    id = "ovl-ai-regex",
                    type = RuleType.DOMAIN_REGEX,
                    pattern = """^(.+\.)?(openai|anthropic|claude|gemini)\.com$""",
                    target = "AI Services",
                    enabled = true,
                    isGlobal = false,
                    priorityTop = true,
                    note = starter.auroraAiRuleNote
                ),
                RoutingRule(
                    id = "ovl-lan-cidr",
                    type = RuleType.IP_CIDR,
                    pattern = "192.168.0.0/16",
                    target = "DIRECT",
                    enabled = true,
                    noResolve = true,
                    isGlobal = false,
                    priorityTop = true,
                    note = starter.auroraLanRuleNote
                )
            ),
            yamlSource = STARTER_YAML_AURORA.trim()
        )

        val workParsed = ClashYamlParser.parse(STARTER_YAML_WORK, profileIdPrefix = "prof-work")
        val workProfile = YamlProfile(
            id = "prof-work",
            type = ProfileType.YAML,
            name = starter.workProfileName,
            subscriptionUrl = "https://mesh.work.example/profile.yaml",
            usedGb = 19.2,
            totalGb = 100.0,
            resetDays = 22,
            lastUpdatedLabel = starter.workUpdatedLabel,
            groups = workParsed.groups,
            nodes = workParsed.nodes.mapIndexed { idx, n -> n.copy(latencyMs = if (idx == 0) 152 else 171) },
            injectedVaultIds = emptyList(),
            overlayRules = listOf(
                RoutingRule(
                    id = "ovl-work-internal",
                    type = RuleType.DOMAIN_SUFFIX,
                    pattern = "internal.work.example",
                    target = "DIRECT",
                    enabled = true,
                    isGlobal = false,
                    priorityTop = true,
                    note = starter.workInternalRuleNote
                )
            ),
            yamlSource = STARTER_YAML_WORK.trim()
        )

        val pureVaultProfile = YamlProfile(
            id = "prof-pure-vault",
            type = ProfileType.PURE_VAULT,
            name = starter.pureVaultProfileName,
            lastUpdatedLabel = starter.pureVaultUpdatedLabel
        )

        val globalRules = listOf(
            RoutingRule(
                id = "glb-ad-regex",
                type = RuleType.DOMAIN_REGEX,
                pattern = """^(ad|ads|telemetry|metrics)\d*\..+$""",
                target = "REJECT",
                enabled = true,
                isGlobal = true,
                priorityTop = true,
                note = starter.globalAdRuleNote
            ),
            RoutingRule(
                id = "glb-private-geoip",
                type = RuleType.GEOIP,
                pattern = "PRIVATE",
                target = "DIRECT",
                enabled = true,
                noResolve = true,
                isGlobal = true,
                priorityTop = true,
                note = starter.globalPrivateRuleNote
            ),
            RoutingRule(
                id = "glb-quic-port",
                type = RuleType.DST_PORT,
                pattern = "443",
                target = "PROXY",
                enabled = false,
                isGlobal = true,
                priorityTop = false,
                note = starter.globalQuicRuleNote
            )
        )

        val starterPerApp = listOf(
            PerAppItem("com.eg.android.AlipayGphone", starter.sampleAlipayName, directBypass = true),
            PerAppItem("com.tencent.mm", starter.sampleWechatName, directBypass = true),
            PerAppItem("com.android.chrome", "Chrome", directBypass = false),
            PerAppItem("org.telegram.messenger", "Telegram", directBypass = false),
            PerAppItem("com.github.android", "GitHub", directBypass = false)
        )

        return SereinSnapshot(
            version = SereinSnapshot.CURRENT_SCHEMA_VERSION,
            activeProfileId = auroraProfile.id,
            activeVaultNodeId = vaultNodes.first().id,
            profiles = listOf(auroraProfile, workProfile, pureVaultProfile),
            vaultNodes = vaultNodes,
            globalRules = globalRules,
            perAppItems = starterPerApp,
            engines = ProtocolSchemaCatalog.defaultEngines,
            settings = SereinSettings(languageTag = languageTag),
            isDemoData = true
        )
    }
}
