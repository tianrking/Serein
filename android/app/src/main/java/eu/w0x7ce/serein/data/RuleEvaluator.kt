package eu.w0x7ce.serein.data

import eu.w0x7ce.serein.model.RoutingMode
import eu.w0x7ce.serein.model.RoutingRule
import eu.w0x7ce.serein.model.RuleType

data class RuleEvalInput(
    val host: String = "",
    val ip: String = "",
    val dstPort: Int = 443,
    val processName: String = "",
    val network: String = "tcp"
)

data class RuleEvalResult(
    val matched: Boolean,
    val matchedRule: RoutingRule? = null,
    val target: String = "PROXY",
    val reason: String = ""
)

data class RegexValidationResult(
    val isValid: Boolean,
    val error: String? = null
)

/**
 * Deterministic routing rule evaluator supporting all 10 Serein / Clash rule types:
 * DOMAIN-REGEX, DOMAIN-SUFFIX, DOMAIN, DOMAIN-KEYWORD, IP-CIDR, GEOSITE, GEOIP,
 * DST-PORT, PROCESS-NAME, NETWORK.
 */
object RuleEvaluator {

    private val builtInGeoSiteSamples: Map<String, List<String>> = mapOf(
        "CN" to listOf("baidu.com", "qq.com", "taobao.com", "tmall.com", "jd.com", "bilibili.com", "zhihu.com", "weixin.qq.com", "163.com", "cn"),
        "PRIVATE" to listOf("localhost", "local", "lan", "home.arpa", "internal"),
        "OPENAI" to listOf("openai.com", "chatgpt.com", "oaistatic.com", "oaiusercontent.com"),
        "GOOGLE" to listOf("google.com", "googleapis.com", "gstatic.com", "youtube.com", "googlevideo.com", "gmail.com"),
        "GITHUB" to listOf("github.com", "githubusercontent.com", "githubassets.com", "ghcr.io"),
        "APPLE" to listOf("apple.com", "icloud.com", "mzstatic.com", "cdn-apple.com"),
        "NETFLIX" to listOf("netflix.com", "nflxvideo.net", "nflxso.net", "nflximg.net"),
        "CATEGORY-ADS-ALL" to listOf("doubleclick.net", "googlesyndication.com", "adservice.google.com", "analytics.google.com")
    )

    private val builtInGeoIpCidrs: Map<String, List<String>> = mapOf(
        "PRIVATE" to listOf("10.0.0.0/8", "127.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16", "100.64.0.0/10", "169.254.0.0/16"),
        "CN" to listOf("1.2.4.0/24", "114.114.114.0/24", "223.5.5.0/24", "119.29.29.0/24", "180.76.76.0/24", "39.156.0.0/16", "110.242.0.0/16"),
        "US" to listOf("8.8.8.0/24", "8.8.4.0/24", "1.1.1.0/24", "104.16.0.0/12", "172.64.0.0/13"),
        "JP" to listOf("103.4.96.0/22", "133.242.0.0/16", "210.140.0.0/16")
    )

    fun validateRegex(pattern: String): RegexValidationResult {
        if (pattern.isBlank()) {
            return RegexValidationResult(isValid = false, error = "正则表达式不能为空")
        }
        return try {
            Regex(pattern, RegexOption.IGNORE_CASE)
            RegexValidationResult(isValid = true, error = null)
        } catch (ex: Exception) {
            RegexValidationResult(isValid = false, error = ex.message ?: "无效的正则表达式")
        }
    }

    /**
     * Evaluates layered Serein rules strictly respecting precedence:
     * 1. Profile Overlay rules with `priorityTop == true`
     * 2. Global rules with `priorityTop == true`
     * 3. Profile base YAML rules
     * 4. Profile Overlay rules with `priorityTop == false`
     * 5. Global rules with `priorityTop == false`
     */
    fun evaluateWithLayers(
        input: RuleEvalInput,
        profileOverlayRules: List<RoutingRule>,
        globalRules: List<RoutingRule>,
        profileBaseRules: List<RoutingRule> = emptyList(),
        routingMode: RoutingMode = RoutingMode.RULE,
        defaultTarget: String = "PROXY"
    ): RuleEvalResult {
        val ordered = buildList {
            addAll(profileOverlayRules.filter { it.priorityTop })
            addAll(globalRules.filter { it.priorityTop })
            addAll(profileBaseRules)
            addAll(profileOverlayRules.filterNot { it.priorityTop })
            addAll(globalRules.filterNot { it.priorityTop })
        }
        return evaluate(input, ordered, routingMode, defaultTarget)
    }

    fun evaluate(
        input: RuleEvalInput,
        rules: List<RoutingRule>,
        routingMode: RoutingMode = RoutingMode.RULE,
        defaultTarget: String = "PROXY"
    ): RuleEvalResult {
        when (routingMode) {
            RoutingMode.GLOBAL -> {
                return RuleEvalResult(
                    matched = true,
                    matchedRule = null,
                    target = defaultTarget,
                    reason = "全局代理模式直接转发至 $defaultTarget"
                )
            }
            RoutingMode.DIRECT -> {
                return RuleEvalResult(
                    matched = true,
                    matchedRule = null,
                    target = "DIRECT",
                    reason = "全局直连模式直接放行"
                )
            }
            RoutingMode.RULE -> Unit
        }

        val normalizedHost = input.host.trim().lowercase().removeSuffix(".")
        val normalizedIp = input.ip.trim().ifEmpty {
            if (isIpv4Literal(normalizedHost)) normalizedHost else ""
        }
        val normalizedProcess = input.processName.trim().lowercase()
        val normalizedNetwork = input.network.trim().lowercase()

        for (rule in rules) {
            if (!rule.enabled) continue
            val isMatch = matchesRule(
                rule = rule,
                host = normalizedHost,
                ip = normalizedIp,
                dstPort = input.dstPort,
                processName = normalizedProcess,
                network = normalizedNetwork
            )
            if (isMatch) {
                return RuleEvalResult(
                    matched = true,
                    matchedRule = rule,
                    target = rule.target,
                    reason = "命中 ${rule.type.clashName} (${rule.pattern}) → ${rule.target}"
                )
            }
        }

        return RuleEvalResult(
            matched = false,
            matchedRule = null,
            target = defaultTarget,
            reason = "未命中显式规则，回落默认策略 $defaultTarget"
        )
    }

    fun matchesIpv4Cidr(ip: String, cidr: String): Boolean {
        val ipInt = parseIpv4ToInt(ip.trim()) ?: return false
        val slashIdx = cidr.indexOf('/')
        val networkPart = if (slashIdx >= 0) cidr.substring(0, slashIdx).trim() else cidr.trim()
        val prefixLen = if (slashIdx >= 0) {
            cidr.substring(slashIdx + 1).trim().toIntOrNull() ?: return false
        } else {
            32
        }
        if (prefixLen !in 0..32) return false
        val networkInt = parseIpv4ToInt(networkPart) ?: return false
        if (prefixLen == 0) return true
        val mask = (-1) shl (32 - prefixLen)
        return (ipInt and mask) == (networkInt and mask)
    }

    private fun matchesRule(
        rule: RoutingRule,
        host: String,
        ip: String,
        dstPort: Int,
        processName: String,
        network: String
    ): Boolean {
        val pattern = rule.pattern.trim()
        if (pattern.isEmpty()) return false

        return when (rule.type) {
            RuleType.DOMAIN_REGEX -> {
                if (host.isEmpty()) return false
                runCatching {
                    Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(host)
                }.getOrDefault(false)
            }

            RuleType.DOMAIN_SUFFIX -> {
                if (host.isEmpty()) return false
                val suffix = pattern.lowercase().removePrefix(".")
                host == suffix || host.endsWith(".$suffix")
            }

            RuleType.DOMAIN -> {
                host.isNotEmpty() && host == pattern.lowercase()
            }

            RuleType.DOMAIN_KEYWORD -> {
                host.isNotEmpty() && host.contains(pattern.lowercase())
            }

            RuleType.IP_CIDR -> {
                if (ip.isEmpty()) return false
                matchesIpv4Cidr(ip, pattern)
            }

            RuleType.GEOSITE -> {
                if (host.isEmpty()) return false
                val key = pattern.uppercase()
                val suffixes = builtInGeoSiteSamples[key] ?: return false
                suffixes.any { suffix ->
                    host == suffix || host.endsWith(".$suffix")
                }
            }

            RuleType.GEOIP -> {
                if (ip.isEmpty()) return false
                val key = pattern.uppercase()
                val cidrs = builtInGeoIpCidrs[key] ?: return false
                cidrs.any { cidr -> matchesIpv4Cidr(ip, cidr) }
            }

            RuleType.DST_PORT -> {
                matchesPortSpec(dstPort, pattern)
            }

            RuleType.PROCESS_NAME -> {
                processName.isNotEmpty() &&
                    (processName == pattern.lowercase() || processName.endsWith(".${pattern.lowercase()}"))
            }

            RuleType.NETWORK -> {
                network.isNotEmpty() && network == pattern.lowercase()
            }
        }
    }

    private fun matchesPortSpec(port: Int, spec: String): Boolean {
        if (port !in 1..65535) return false
        return spec.split(",", "/").any { token ->
            val trimmed = token.trim()
            if (trimmed.contains("-")) {
                val start = trimmed.substringBefore("-").trim().toIntOrNull()
                val end = trimmed.substringAfter("-").trim().toIntOrNull()
                start != null && end != null && port in start..end
            } else {
                trimmed.toIntOrNull() == port
            }
        }
    }

    private fun isIpv4Literal(candidate: String): Boolean = parseIpv4ToInt(candidate) != null

    private fun parseIpv4ToInt(ip: String): Int? {
        val parts = ip.split('.')
        if (parts.size != 4) return null
        var acc = 0
        for (part in parts) {
            if (part.isEmpty() || part.length > 3) return null
            val octet = part.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            acc = (acc shl 8) or octet
        }
        return acc
    }
}
