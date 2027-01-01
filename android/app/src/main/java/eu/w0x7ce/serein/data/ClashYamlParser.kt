package eu.w0x7ce.serein.data

import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.PolicyGroup
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType
import eu.w0x7ce.serein.model.YamlProfile

data class YamlValidationResult(
    val isValid: Boolean,
    val proxyCount: Int,
    val groupCount: Int,
    val ruleCount: Int,
    val warnings: List<String> = emptyList(),
    val error: String? = null
)

data class ParsedClashProfile(
    val nodes: List<NodeConfig>,
    val groups: List<PolicyGroup>,
    val rules: List<RoutingRule>,
    val warnings: List<String> = emptyList()
)

/**
 * Pure-Kotlin, zero-crash Clash / Mihomo YAML parser.
 * Extracts `proxies`, `proxy-groups`, and `rules` from both block-style and flow-style (`{ ... }`) YAML.
 * Designed to preserve Serein Overlay rules and Vault node injections across refreshes.
 */
object ClashYamlParser {

    fun validateYaml(text: String): YamlValidationResult {
        if (text.isBlank()) {
            return YamlValidationResult(
                isValid = false,
                proxyCount = 0,
                groupCount = 0,
                ruleCount = 0,
                error = "YAML 内容为空"
            )
        }
        val tabLines = text.lineSequence()
            .mapIndexedNotNull { idx, line ->
                if (line.startsWith("\t")) idx + 1 else null
            }
            .take(3)
            .toList()

        val parsed = parse(text)
        val warnings = parsed.warnings.toMutableList()
        if (tabLines.isNotEmpty()) {
            warnings += "检测到 Tab 缩进（行 ${tabLines.joinToString(", ")}），建议使用空格缩进"
        }

        val hasRecognizedSections =
            parsed.nodes.isNotEmpty() || parsed.groups.isNotEmpty() || parsed.rules.isNotEmpty()
        if (!hasRecognizedSections) {
            return YamlValidationResult(
                isValid = false,
                proxyCount = 0,
                groupCount = 0,
                ruleCount = 0,
                warnings = warnings,
                error = "未检测到有效的 proxies、proxy-groups 或 rules 段落"
            )
        }

        return YamlValidationResult(
            isValid = true,
            proxyCount = parsed.nodes.size,
            groupCount = parsed.groups.size,
            ruleCount = parsed.rules.size,
            warnings = warnings,
            error = null
        )
    }

    fun parse(yamlText: String, profileIdPrefix: String = "yaml"): ParsedClashProfile {
        if (yamlText.isBlank()) {
            return ParsedClashProfile(emptyList(), emptyList(), emptyList())
        }

        val warnings = mutableListOf<String>()
        val lines = yamlText.replace("\r\n", "\n").replace("\r", "\n").split("\n")

        val proxyBlocks = extractSectionItems(lines, "proxies")
        val groupBlocks = extractSectionItems(lines, "proxy-groups")
        val ruleLines = extractScalarListSection(lines, "rules")

        val nodes = mutableListOf<NodeConfig>()
        val nodeNameToId = linkedMapOf<String, String>()

        proxyBlocks.forEachIndexed { index, rawMap ->
            val name = rawMap["name"]?.takeIf { it.isNotBlank() } ?: "Node-${index + 1}"
            val host = rawMap["server"]?.takeIf { it.isNotBlank() }
            val port = rawMap["port"]?.toIntOrNull()
            val rawType = rawMap["type"]?.lowercase().orEmpty()

            if (host == null || port == null || port !in 1..65535) {
                warnings += "跳过节点 '$name'：缺少有效 server 或 port"
                return@forEachIndexed
            }

            val protocol = mapProtocolType(rawType, rawMap)
            val id = "${profileIdPrefix}-node-${index + 1}-${slugify(name)}"
            val params = buildMap {
                rawMap.forEach { (k, v) ->
                    if (k !in setOf("name", "type", "server", "port", "skip-cert-verify", "client-fingerprint")) {
                        put(k, v)
                    }
                }
                // Normalize common Clash / Mihomo kebab-case keys to Serein Canonical IR keys
                if (get("sni").isNullOrBlank()) {
                    rawMap["servername"]?.takeIf { it.isNotBlank() }?.let { put("sni", it) }
                }
                when (protocol) {
                    ProtocolType.VLESS_REALITY -> {
                        if (get("publicKey").isNullOrBlank()) {
                            (rawMap["reality-opts.public-key"] ?: rawMap["public-key"])
                                ?.takeIf { it.isNotBlank() }?.let { put("publicKey", it) }
                        }
                        if (get("shortId").isNullOrBlank()) {
                            (rawMap["reality-opts.short-id"] ?: rawMap["short-id"])
                                ?.takeIf { it.isNotBlank() }?.let { put("shortId", it) }
                        }
                    }
                    ProtocolType.WIREGUARD -> {
                        if (get("peerPublicKey").isNullOrBlank()) {
                            (rawMap["peer-public-key"] ?: rawMap["public-key"])
                                ?.takeIf { it.isNotBlank() }?.let { put("peerPublicKey", it) }
                        }
                        if (get("privateKey").isNullOrBlank()) {
                            rawMap["private-key"]?.takeIf { it.isNotBlank() }?.let { put("privateKey", it) }
                        }
                        if (get("localAddress").isNullOrBlank()) {
                            (rawMap["ip"] ?: rawMap["address"])
                                ?.takeIf { it.isNotBlank() }?.let { put("localAddress", it) }
                        }
                        if (get("preSharedKey").isNullOrBlank()) {
                            rawMap["pre-shared-key"]?.takeIf { it.isNotBlank() }?.let { put("preSharedKey", it) }
                        }
                    }
                    else -> Unit
                }
                if (get("obfsPassword").isNullOrBlank()) {
                    rawMap["obfs-password"]?.takeIf { it.isNotBlank() }?.let { put("obfsPassword", it) }
                }
                if (get("path").isNullOrBlank()) {
                    rawMap["ws-opts.path"]?.takeIf { it.isNotBlank() }?.let { put("path", it) }
                }
                if (get("wsHost").isNullOrBlank()) {
                    (rawMap["ws-opts.headers.Host"] ?: rawMap["ws-opts.headers.host"] ?: rawMap["ws-opts.Host"] ?: rawMap["host"])
                        ?.takeIf { it.isNotBlank() }?.let { put("wsHost", it) }
                }
                if (get("serviceName").isNullOrBlank()) {
                    (rawMap["grpc-opts.grpc-service-name"] ?: rawMap["grpc-service-name"])
                        ?.takeIf { it.isNotBlank() }?.let { put("serviceName", it) }
                }
                if (get("upMbps").isNullOrBlank()) {
                    rawMap["up"]?.filter { it.isDigit() }?.takeIf { it.isNotBlank() }?.let { put("upMbps", it) }
                }
                if (get("downMbps").isNullOrBlank()) {
                    rawMap["down"]?.filter { it.isDigit() }?.takeIf { it.isNotBlank() }?.let { put("downMbps", it) }
                }
            }

            val node = NodeConfig(
                id = id,
                countryCode = inferCountryCode(name),
                name = name,
                protocol = protocol,
                host = host,
                port = port,
                engineId = protocol.defaultEngineId,
                skipCertVerify = rawMap["skip-cert-verify"]?.equals("true", ignoreCase = true) == true,
                utlsFingerprint = rawMap["client-fingerprint"]?.takeIf { it.isNotBlank() } ?: "chrome",
                tlsPadding = rawMap["tls-padding"]?.takeIf { it.isNotBlank() } ?: "balanced",
                params = params
            )
            nodes += node
            nodeNameToId[name] = id
        }

        val groups = mutableListOf<PolicyGroup>()
        groupBlocks.forEachIndexed { index, rawMap ->
            val label = rawMap["name"]?.takeIf { it.isNotBlank() } ?: "Group-${index + 1}"
            val type = rawMap["type"]?.takeIf { it.isNotBlank() } ?: "select"
            val rawProxies = splitInlineList(rawMap["proxies"].orEmpty())
            val candidateIds = rawProxies.map { entry ->
                nodeNameToId[entry] ?: entry
            }
            val selectedId = candidateIds.firstOrNull { id ->
                nodes.any { it.id == id }
            } ?: candidateIds.firstOrNull()

            groups += PolicyGroup(
                key = "${profileIdPrefix}-grp-${index + 1}-${slugify(label)}",
                label = label,
                type = type,
                selectedNodeId = selectedId,
                candidateNodeIds = candidateIds
            )
        }

        val rules = mutableListOf<RoutingRule>()
        ruleLines.forEachIndexed { index, rawRule ->
            val parsedRule = parseRuleLine(rawRule, "${profileIdPrefix}-rule-${index + 1}")
            if (parsedRule != null) {
                rules += parsedRule
            } else if (!rawRule.trim().uppercase().startsWith("MATCH,")) {
                warnings += "忽略无法识别的规则：$rawRule"
            }
        }

        return ParsedClashProfile(
            nodes = nodes,
            groups = groups,
            rules = rules,
            warnings = warnings
        )
    }

    /**
     * Refreshes an existing YAML profile from updated YAML content while strictly preserving:
     * - User's `overlayRules`
     * - User's `injectedVaultIds`
     * - User's previously selected node per PolicyGroup when still valid (either in refreshed YAML or injected Vault).
     */
    fun mergeRefresh(
        existing: YamlProfile,
        freshYamlText: String,
        updatedLabel: String = "刚刚刷新"
    ): YamlProfile {
        val parsed = parse(freshYamlText, profileIdPrefix = existing.id)
        val freshNodeIdByName = parsed.nodes.associate { it.name to it.id }
        val existingNodeNameById = existing.nodes.associate { it.id to it.name }
        val existingGroupByLabel = existing.groups.associateBy { it.label }
        val injectedSet = existing.injectedVaultIds.toSet()

        val mergedGroups = parsed.groups.map { freshGroup ->
            val oldGroup = existingGroupByLabel[freshGroup.label]
            val mergedCandidates = (freshGroup.candidateNodeIds + existing.injectedVaultIds).distinct()
            val preservedSelected = oldGroup?.selectedNodeId?.let { oldId ->
                when {
                    oldId in injectedSet -> oldId
                    oldId in mergedCandidates -> oldId
                    else -> {
                        val oldName = existingNodeNameById[oldId]
                        if (oldName != null) freshNodeIdByName[oldName] else null
                    }
                }
            }
            freshGroup.copy(
                selectedNodeId = preservedSelected ?: freshGroup.selectedNodeId,
                candidateNodeIds = mergedCandidates
            )
        }

        return existing.copy(
            nodes = parsed.nodes,
            groups = mergedGroups,
            injectedVaultIds = existing.injectedVaultIds,
            overlayRules = existing.overlayRules,
            yamlSource = freshYamlText,
            lastUpdatedLabel = updatedLabel
        )
    }

    private fun parseRuleLine(raw: String, id: String): RoutingRule? {
        val cleaned = stripQuotes(raw.trim())
        if (cleaned.isEmpty()) return null

        val parts = cleaned.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size < 3) return null

        val ruleType = RuleType.fromClashName(parts[0]) ?: return null
        val pattern = parts[1]
        val target = parts[2]
        val noResolve = parts.drop(3).any { it.equals("no-resolve", ignoreCase = true) }

        return RoutingRule(
            id = id,
            type = ruleType,
            pattern = pattern,
            target = target,
            enabled = true,
            noResolve = noResolve,
            isGlobal = false,
            priorityTop = false,
            note = "YAML 订阅规则"
        )
    }

    private fun extractSectionItems(lines: List<String>, sectionName: String): List<Map<String, String>> {
        val sectionLines = sliceTopLevelSection(lines, sectionName)
        if (sectionLines.isEmpty()) return emptyList()

        val items = mutableListOf<Map<String, String>>()
        var current: MutableMap<String, String>? = null
        var currentListKey: String? = null
        val currentListBuffer = mutableListOf<String>()

        fun flushListIntoCurrent() {
            val map = current
            val key = currentListKey
            if (map != null && key != null) {
                map[key] = currentListBuffer.joinToString(",")
            }
            currentListKey = null
            currentListBuffer.clear()
        }

        fun flushCurrent() {
            flushListIntoCurrent()
            current?.takeIf { it.isNotEmpty() }?.let { items += it }
            current = null
        }

        var itemBaseIndent: Int? = null
        var currentListKeyIndent: Int? = null
        var nestedSubKey: String? = null
        var nestedSubKeyIndent: Int? = null

        for (rawLine in sectionLines) {
            val lineNoComment = stripInlineComment(rawLine)
            if (lineNoComment.isBlank()) continue

            val indent = leadingSpaces(lineNoComment)
            val trimmed = lineNoComment.trim()

            if (trimmed.startsWith("-")) {
                val afterDash = trimmed.removePrefix("-").trim()
                val isNewItem = itemBaseIndent == null || indent <= itemBaseIndent

                if (isNewItem) {
                    flushCurrent()
                    itemBaseIndent = indent
                    currentListKeyIndent = null
                    nestedSubKey = null
                    nestedSubKeyIndent = null

                    if (afterDash.startsWith("{") && afterDash.endsWith("}")) {
                        items += parseFlowMap(afterDash)
                    } else if (afterDash.startsWith("{")) {
                        // Tolerate slightly malformed flow map without closing brace
                        items += parseFlowMap(afterDash)
                    } else {
                        current = linkedMapOf()
                        if (afterDash.isNotEmpty()) {
                            parseKeyValueInto(afterDash, current!!)?.let { listKey ->
                                currentListKey = listKey
                                currentListKeyIndent = indent
                            }
                        }
                    }
                } else {
                    // Nested list item (e.g. proxy-groups -> proxies -> - NodeA)
                    if (currentListKey != null && afterDash.isNotEmpty()) {
                        currentListBuffer += stripQuotes(afterDash)
                    }
                }
            } else if (current != null) {
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx > 0) {
                    val key = stripQuotes(trimmed.substring(0, colonIdx).trim())
                    val rawVal = trimmed.substring(colonIdx + 1).trim()
                    val parentIndent = currentListKeyIndent
                    if (currentListKey != null && parentIndent != null && indent > parentIndent) {
                        if (rawVal.isEmpty()) {
                            // e.g. ws-opts: -> headers:
                            nestedSubKey = key
                            nestedSubKeyIndent = indent
                        } else if (nestedSubKey != null && nestedSubKeyIndent != null && indent > nestedSubKeyIndent) {
                            // e.g. ws-opts.headers.Host
                            val cleanVal = stripQuotes(rawVal)
                            current!!["$currentListKey.$nestedSubKey.$key"] = cleanVal
                            current!![key] = cleanVal
                        } else {
                            // e.g. reality-opts.public-key, reality-opts.short-id, ws-opts.path
                            nestedSubKey = null
                            nestedSubKeyIndent = null
                            val cleanVal = if (rawVal.startsWith("[") && rawVal.endsWith("]")) {
                                splitInlineList(rawVal).joinToString(",")
                            } else {
                                stripQuotes(rawVal)
                            }
                            current!!["$currentListKey.$key"] = cleanVal
                            current!![key] = cleanVal
                        }
                    } else {
                        flushListIntoCurrent()
                        nestedSubKey = null
                        nestedSubKeyIndent = null
                        currentListKeyIndent = null
                        parseKeyValueInto(trimmed, current!!)?.let { listKey ->
                            currentListKey = listKey
                            currentListKeyIndent = indent
                        }
                    }
                }
            }
        }

        flushCurrent()
        return items
    }

    private fun extractScalarListSection(lines: List<String>, sectionName: String): List<String> {
        val sectionLines = sliceTopLevelSection(lines, sectionName)
        if (sectionLines.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        for (rawLine in sectionLines) {
            val cleaned = stripInlineComment(rawLine).trim()
            if (cleaned.startsWith("-")) {
                val item = stripQuotes(cleaned.removePrefix("-").trim())
                if (item.isNotEmpty()) {
                    result += item
                }
            }
        }
        return result
    }

    private fun sliceTopLevelSection(lines: List<String>, sectionName: String): List<String> {
        val result = mutableListOf<String>()
        var inSection = false

        for (rawLine in lines) {
            val noComment = stripInlineComment(rawLine)
            if (noComment.isBlank()) continue
            val indent = leadingSpaces(noComment)
            val trimmed = noComment.trim()

            if (indent == 0 && trimmed.endsWith(":") && !trimmed.startsWith("-")) {
                val key = trimmed.removeSuffix(":").trim()
                if (key == sectionName) {
                    inSection = true
                    continue
                } else if (inSection) {
                    break
                }
            } else if (indent == 0 && !trimmed.startsWith("-") && trimmed.contains(":")) {
                val key = trimmed.substringBefore(":").trim()
                if (key == sectionName) {
                    inSection = true
                    val inlineVal = trimmed.substringAfter(":").trim()
                    if (inlineVal.startsWith("[") && inlineVal.endsWith("]")) {
                        splitInlineList(inlineVal).forEach { result += "  - $it" }
                        break
                    }
                    continue
                } else if (inSection) {
                    break
                }
            }

            if (inSection) {
                result += rawLine
            }
        }
        return result
    }

    private fun parseKeyValueInto(expr: String, target: MutableMap<String, String>): String? {
        val colonIdx = expr.indexOf(':')
        if (colonIdx <= 0) return null
        val key = expr.substring(0, colonIdx).trim()
        val value = expr.substring(colonIdx + 1).trim()
        return if (value.isEmpty()) {
            // Possibly a nested list or nested map on subsequent lines
            key
        } else {
            val cleanVal = if (value.startsWith("[") && value.endsWith("]")) {
                splitInlineList(value).joinToString(",")
            } else {
                stripQuotes(value)
            }
            target[key] = cleanVal
            null
        }
    }

    private fun parseFlowMap(raw: String): Map<String, String> {
        val inner = raw.trim().removePrefix("{").removeSuffix("}").trim()
        val result = linkedMapOf<String, String>()
        if (inner.isEmpty()) return result

        val tokens = splitTopLevel(inner, ',')
        for (token in tokens) {
            val colonIdx = findTopLevelColon(token)
            if (colonIdx <= 0) continue
            val key = stripQuotes(token.substring(0, colonIdx).trim())
            val rawVal = token.substring(colonIdx + 1).trim()
            if (rawVal.startsWith("{") && rawVal.endsWith("}")) {
                // Flatten simple nested map (e.g., reality-opts: { public-key: ..., short-id: ... })
                val nested = parseFlowMap(rawVal)
                nested.forEach { (nk, nv) ->
                    result[nk] = nv
                    result["$key.$nk"] = nv
                }
            } else if (rawVal.startsWith("[") && rawVal.endsWith("]")) {
                result[key] = splitInlineList(rawVal).joinToString(",")
            } else {
                result[key] = stripQuotes(rawVal)
            }
        }
        return result
    }

    private fun splitInlineList(raw: String): List<String> {
        val trimmed = raw.trim().removePrefix("[").removeSuffix("]").trim()
        if (trimmed.isEmpty()) return emptyList()
        return splitTopLevel(trimmed, ',')
            .map { stripQuotes(it.trim()) }
            .filter { it.isNotEmpty() }
    }

    private fun splitTopLevel(input: String, delimiter: Char): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        var braceDepth = 0
        var bracketDepth = 0
        var inSingle = false
        var inDouble = false

        for (i in input.indices) {
            val c = input[i]
            val prev = if (i > 0) input[i - 1] else '\u0000'
            when {
                c == '\'' && !inDouble && prev != '\\' -> {
                    inSingle = !inSingle
                    sb.append(c)
                }
                c == '"' && !inSingle && prev != '\\' -> {
                    inDouble = !inDouble
                    sb.append(c)
                }
                !inSingle && !inDouble && c == '{' -> {
                    braceDepth++
                    sb.append(c)
                }
                !inSingle && !inDouble && c == '}' -> {
                    braceDepth = (braceDepth - 1).coerceAtLeast(0)
                    sb.append(c)
                }
                !inSingle && !inDouble && c == '[' -> {
                    bracketDepth++
                    sb.append(c)
                }
                !inSingle && !inDouble && c == ']' -> {
                    bracketDepth = (bracketDepth - 1).coerceAtLeast(0)
                    sb.append(c)
                }
                c == delimiter && !inSingle && !inDouble && braceDepth == 0 && bracketDepth == 0 -> {
                    out += sb.toString()
                    sb.clear()
                }
                else -> sb.append(c)
            }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    private fun findTopLevelColon(input: String): Int {
        var inSingle = false
        var inDouble = false
        for (i in input.indices) {
            val c = input[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == ':' && !inSingle && !inDouble -> return i
            }
        }
        return -1
    }

    private fun stripInlineComment(line: String): String {
        var inSingle = false
        var inDouble = false
        for (i in line.indices) {
            val c = line[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                c == '#' && !inSingle && !inDouble -> {
                    if (i == 0 || line[i - 1].isWhitespace()) {
                        return line.substring(0, i)
                    }
                }
            }
        }
        return line
    }

    private fun leadingSpaces(line: String): Int {
        var count = 0
        for (c in line) {
            when (c) {
                ' ' -> count++
                '\t' -> count += 2
                else -> break
            }
        }
        return count
    }

    private fun stripQuotes(s: String): String {
        val t = s.trim()
        return if ((t.startsWith("\"") && t.endsWith("\"") && t.length >= 2) ||
            (t.startsWith("'") && t.endsWith("'") && t.length >= 2)
        ) {
            t.substring(1, t.length - 1)
        } else {
            t
        }
    }

    private fun mapProtocolType(rawType: String, map: Map<String, String>): ProtocolType {
        return when (rawType) {
            "anytls" -> ProtocolType.ANYTLS
            "mieru" -> ProtocolType.MIERU
            "vless" -> ProtocolType.VLESS_REALITY
            "hysteria2", "hy2" -> ProtocolType.HYSTERIA2
            "naive", "naiveproxy" -> ProtocolType.NAIVE_PROXY
            "ss", "shadowsocks" -> ProtocolType.SHADOWSOCKS
            "wireguard", "wg" -> ProtocolType.WIREGUARD
            "trojan" -> ProtocolType.TROJAN
            else -> {
                if (map.containsKey("public-key") || map.containsKey("reality-opts.public-key")) {
                    ProtocolType.VLESS_REALITY
                } else {
                    ProtocolType.TROJAN
                }
            }
        }
    }

    private fun slugify(raw: String): String {
        val slug = raw.lowercase()
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(18)
        return slug.ifEmpty { "item" }
    }

    internal fun inferCountryCode(name: String): String {
        val upper = name.uppercase()
        val pairs = listOf(
            "JP" to listOf("JP", "JAPAN", "TOKYO", "OSAKA", "日本", "东京", "大阪", "🇯🇵"),
            "SG" to listOf("SG", "SINGAPORE", "新加坡", "狮城", "🇸🇬"),
            "HK" to listOf("HK", "HONG KONG", "HONGKONG", "香港", "🇭🇰"),
            "TW" to listOf("TW", "TAIWAN", "TAIPEI", "台湾", "台北", "🇹🇼"),
            "US" to listOf("US", "USA", "UNITED STATES", "LA", "SJC", "NYC", "美国", "洛杉矶", "硅谷", "🇺🇸"),
            "GB" to listOf("UK", "GB", "LONDON", "英国", "伦敦", "🇬🇧"),
            "DE" to listOf("DE", "GERMANY", "FRANKFURT", "德国", "法兰克福", "🇩🇪"),
            "NL" to listOf("NL", "NETHERLANDS", "AMSTERDAM", "荷兰", "🇳🇱"),
            "KR" to listOf("KR", "KOREA", "SEOUL", "韩国", "首尔", "🇰🇷"),
            "FR" to listOf("FR", "FRANCE", "PARIS", "法国", "巴黎", "🇫🇷"),
            "CA" to listOf("CA", "CANADA", "加拿大", "🇨🇦"),
            "AU" to listOf("AU", "AUSTRALIA", "SYDNEY", "澳大利亚", "悉尼", "🇦🇺")
        )
        for ((code, keywords) in pairs) {
            if (keywords.any { upper.contains(it) }) return code
        }
        return "UN"
    }
}
