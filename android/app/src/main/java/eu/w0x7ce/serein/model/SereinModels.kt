package eu.w0x7ce.serein.model

import kotlinx.serialization.Serializable

@Serializable
enum class SereinThemeId(val displayName: String, val isDark: Boolean) {
    DAYLIGHT("Daylight", false),
    MIDNIGHT("Midnight", true),
    ROSE("Rose", false),
    AZURE("Azure", false),
    LAVENDER("Lavender", false),
    SAGE("Sage", false)
}

@Serializable
enum class RoutingMode(val label: String, val subtitle: String) {
    RULE("规则模式", "按 Overlay、全局与订阅规则智能分流"),
    GLOBAL("全局代理", "所有流量均经当前选定节点转发"),
    DIRECT("全局直连", "所有流量直连本机网络，仅保留 DNS 防泄漏")
}

@Serializable
enum class ProtocolType(
    val displayName: String,
    val shortBadge: String,
    val defaultEngineId: String,
    val supportsUdp: Boolean
) {
    ANYTLS("AnyTLS", "ANYTLS", "engine-anytls", true),
    MIERU("Mieru", "MIERU", "engine-mieru", true),
    VLESS_REALITY("VLESS Reality", "VLESS", "core-singbox", true),
    HYSTERIA2("Hysteria2", "HY2", "core-singbox", true),
    NAIVE_PROXY("NaiveProxy", "NAIVE", "engine-naive", false),
    SHADOWSOCKS("Shadowsocks", "SS", "core-singbox", true),
    WIREGUARD("WireGuard", "WG", "core-singbox", true),
    TROJAN("Trojan", "TROJAN", "core-singbox", true)
}

@Serializable
enum class RuleType(
    val clashName: String,
    val label: String,
    val supportsNoResolve: Boolean = false
) {
    DOMAIN_REGEX("DOMAIN-REGEX", "域名正则"),
    DOMAIN_SUFFIX("DOMAIN-SUFFIX", "域名后缀"),
    DOMAIN("DOMAIN", "完整域名"),
    DOMAIN_KEYWORD("DOMAIN-KEYWORD", "域名关键字"),
    IP_CIDR("IP-CIDR", "IP 网段", supportsNoResolve = true),
    GEOSITE("GEOSITE", "GeoSite 集合"),
    GEOIP("GEOIP", "GeoIP 国家", supportsNoResolve = true),
    DST_PORT("DST-PORT", "目标端口"),
    PROCESS_NAME("PROCESS-NAME", "进程名称"),
    NETWORK("NETWORK", "传输层协议");

    companion object {
        fun fromClashName(raw: String): RuleType? {
            val normalized = raw.trim().uppercase()
            return entries.firstOrNull { it.clashName == normalized || it.name == normalized }
                ?: when (normalized) {
                    "IP-CIDR6" -> IP_CIDR
                    "DOMAIN-SET" -> GEOSITE
                    else -> null
                }
        }
    }
}

@Serializable
data class NodeConfig(
    val id: String,
    val countryCode: String = "UN",
    val name: String,
    val protocol: ProtocolType,
    val host: String,
    val port: Int,
    val engineId: String = protocol.defaultEngineId,
    val latencyMs: Int? = null,
    val relayNodeId: String? = null,
    val skipCertVerify: Boolean = false,
    val utlsFingerprint: String = "chrome",
    val tlsPadding: String = "balanced",
    val params: Map<String, String> = emptyMap(),
    val countryManualOverride: Boolean = false,
    val resolvedIp: String = "",
    val regionLabel: String = ""
)

@Serializable
data class PolicyGroup(
    val key: String,
    val label: String,
    val type: String = "select",
    val selectedNodeId: String? = null,
    val candidateNodeIds: List<String> = emptyList()
)

@Serializable
data class RoutingRule(
    val id: String,
    val type: RuleType,
    val pattern: String,
    val target: String,
    val enabled: Boolean = true,
    val noResolve: Boolean = false,
    val isGlobal: Boolean = false,
    val priorityTop: Boolean = true,
    val note: String = ""
)

@Serializable
enum class ProfileType {
    YAML,
    PURE_VAULT
}

@Serializable
data class YamlProfile(
    val id: String,
    val type: ProfileType = ProfileType.YAML,
    val name: String,
    val subscriptionUrl: String = "",
    val usedGb: Double = 0.0,
    val totalGb: Double = 0.0,
    val resetDays: Int = 0,
    val lastUpdatedLabel: String = "",
    val groups: List<PolicyGroup> = emptyList(),
    val nodes: List<NodeConfig> = emptyList(),
    val injectedVaultIds: List<String> = emptyList(),
    val overlayRules: List<RoutingRule> = emptyList(),
    val yamlSource: String = ""
)

@Serializable
enum class EngineKind(val label: String) {
    IN_PROCESS("Track A · 进程内核心"),
    OUT_OF_PROCESS("Track B · 独立按需子进程"),
    PLAY_FEATURE("Track B · Play Feature 按需模块")
}

@Serializable
data class EngineDescriptor(
    val id: String,
    val name: String,
    val meta: String,
    val kind: EngineKind,
    val memoryMb: Int,
    val supportsUdp: Boolean,
    val protocols: List<ProtocolType>
)

@Serializable
data class LiveConnection(
    val id: String,
    val appName: String,
    val host: String,
    val target: String,
    val bytesLabel: String,
    val protocol: String,
    val timestampMs: Long,
    val destinationIp: String = "",
    val port: String = "",
    val rule: String = "",
    val downloadBytes: Long = 0L,
    val uploadBytes: Long = 0L,
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val isActive: Boolean = true,
    val startedAtMs: Long = timestampMs,
    val packageName: String = "",
    val sourcePort: Int = 0,
    val durationMs: Long = 0L
)

@Serializable
data class SiteTrafficStat(
    val domain: String,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val peakRxBytesPerSec: Long,
    val requestCount: Int,
    val activeCount: Int,
    val primaryRoute: String,
    val lastSeenMs: Long
) {
    val totalBytes: Long
        get() = downloadBytes + uploadBytes
}

@Serializable
data class AppTrafficStat(
    val packageName: String,
    val appName: String,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val rxBytesPerSec: Long,
    val txBytesPerSec: Long,
    val peakRxBytesPerSec: Long,
    val requestCount: Int,
    val activeCount: Int,
    val topDomains: List<String>,
    val lastSeenMs: Long
) {
    val totalBytes: Long
        get() = downloadBytes + uploadBytes
}

@Serializable
data class RouteBreakdownStat(
    val route: String,
    val downloadBytes: Long,
    val uploadBytes: Long,
    val requestCount: Int
) {
    val totalBytes: Long
        get() = downloadBytes + uploadBytes
}

@Serializable
data class ProtocolBreakdownStat(
    val label: String,
    val totalBytes: Long,
    val requestCount: Int
)

@Serializable
data class TrafficInsights(
    val slowFlowCount: Int = 0,
    val trackerFlowCount: Int = 0,
    val trackerBytes: Long = 0L,
    val topAppName: String = "",
    val topAppPackage: String = "",
    val topAppBytes: Long = 0L,
    val topAppSharePercent: Int = 0,
    val topSiteDomain: String = "",
    val topSiteBytes: Long = 0L,
    val topSiteSharePercent: Int = 0
)

@Serializable
data class PerAppItem(
    val packageName: String,
    val appName: String,
    val directBypass: Boolean = false
)

@Serializable
data class SereinSettings(
    val themeId: SereinThemeId = SereinThemeId.DAYLIGHT,
    val languageTag: String = "system",
    val vpnConsentAccepted: Boolean = false,
    val routingMode: RoutingMode = RoutingMode.RULE,
    val fakeIpDns: Boolean = true,
    val lanShare: Boolean = false,
    val ipv6Enabled: Boolean = false,
    val udpAutoFallback: Boolean = true,
    val proxySubUpdate: Boolean = true,
    val watchdogEnabled: Boolean = true,
    val autoStartOnBoot: Boolean = false
)

@Serializable
data class SereinSnapshot(
    val version: Int = CURRENT_SCHEMA_VERSION,
    val activeProfileId: String? = null,
    val activeVaultNodeId: String? = null,
    val profiles: List<YamlProfile> = emptyList(),
    val vaultNodes: List<NodeConfig> = emptyList(),
    val globalRules: List<RoutingRule> = emptyList(),
    val perAppItems: List<PerAppItem> = emptyList(),
    val engines: List<EngineDescriptor> = ProtocolSchemaCatalog.defaultEngines,
    val settings: SereinSettings = SereinSettings(),
    val isDemoData: Boolean = false
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

@Serializable
enum class SchemaFieldInputType {
    TEXT,
    PASSWORD,
    NUMBER,
    SELECT,
    BOOLEAN
}

@Serializable
data class ProtocolFieldSchema(
    val key: String,
    val label: String,
    val placeholder: String = "",
    val required: Boolean = false,
    val isSecret: Boolean = false,
    val defaultValue: String = "",
    val inputType: SchemaFieldInputType = SchemaFieldInputType.TEXT,
    val options: List<String> = emptyList(),
    val helperText: String = ""
)

@Serializable
data class ProtocolSchema(
    val protocol: ProtocolType,
    val title: String,
    val subtitle: String,
    val defaultPort: Int,
    val engineChoices: List<String>,
    val supportsUtls: Boolean = true,
    val supportsTlsPadding: Boolean = false,
    val fields: List<ProtocolFieldSchema>
)

@Serializable
data class RegexPreset(
    val id: String,
    val label: String,
    val pattern: String,
    val recommendedTarget: String,
    val description: String
)

object ProtocolSchemaCatalog {

    val utlsFingerprints: List<String> = listOf(
        "chrome",
        "firefox",
        "safari",
        "ios",
        "android",
        "edge",
        "random",
        "randomized"
    )

    val tlsPaddingProfiles: List<String> = listOf(
        "none",
        "minimal",
        "balanced",
        "aggressive",
        "custom"
    )

    val defaultEngines: List<EngineDescriptor> = listOf(
        EngineDescriptor(
            id = "core-singbox",
            name = "Serein In-Process Core",
            meta = "Track A · Go 进程内多协议引擎 · 16 KB 对齐",
            kind = EngineKind.IN_PROCESS,
            memoryMb = 18,
            supportsUdp = true,
            protocols = listOf(
                ProtocolType.VLESS_REALITY,
                ProtocolType.HYSTERIA2,
                ProtocolType.SHADOWSOCKS,
                ProtocolType.WIREGUARD,
                ProtocolType.TROJAN,
                ProtocolType.ANYTLS
            )
        ),
        EngineDescriptor(
            id = "engine-anytls",
            name = "AnyTLS Sidecar",
            meta = "Track B · libengine_anytls.so · 空闲 0 MB",
            kind = EngineKind.OUT_OF_PROCESS,
            memoryMb = 0,
            supportsUdp = true,
            protocols = listOf(ProtocolType.ANYTLS)
        ),
        EngineDescriptor(
            id = "engine-mieru",
            name = "Mieru Sidecar",
            meta = "Track B · libengine_mieru.so · 多路复用防探测",
            kind = EngineKind.OUT_OF_PROCESS,
            memoryMb = 0,
            supportsUdp = true,
            protocols = listOf(ProtocolType.MIERU)
        ),
        EngineDescriptor(
            id = "engine-naive",
            name = "NaiveProxy Chromium Stack",
            meta = "Track B · Play Feature 按需加载 · 真实 Chrome TLS",
            kind = EngineKind.PLAY_FEATURE,
            memoryMb = 0,
            supportsUdp = false,
            protocols = listOf(ProtocolType.NAIVE_PROXY)
        )
    )

    val regexPresets: List<RegexPreset> = listOf(
        RegexPreset(
            id = "preset-ai-apis",
            label = "主流 AI 服务与 API",
            pattern = """^(.+\.)?(openai|anthropic|claude|perplexity|gemini|googleapis)\.com$""",
            recommendedTarget = "AI Services",
            description = "匹配 OpenAI、Claude、Gemini 等主域名及全部子域名"
        ),
        RegexPreset(
            id = "preset-streaming-cdn",
            label = "流媒体与 CDN 节点",
            pattern = """^(.+\.)?(netflix|nflxvideo|disneyplus|hulu|spotify|ttvnw)\.net$""",
            recommendedTarget = "Streaming",
            description = "精准分流主流流媒体播放与 CDN 域名"
        ),
        RegexPreset(
            id = "preset-dev-registries",
            label = "开发者包管理与镜像",
            pattern = """^(registry\.npmjs\.org|pypi\.org|crates\.io|pkg\.go\.dev|github\.com|ghcr\.io)$""",
            recommendedTarget = "PROXY",
            description = "加速 GitHub、npm、PyPI、Cargo 与 Go 模块拉取"
        ),
        RegexPreset(
            id = "preset-cn-banks-direct",
            label = "国内银行与金融直连",
            pattern = """^(.+\.)?(cmbchina|icbc|ccb|boc|abchina|alipay|tenpay)\.com(\.cn)?$""",
            recommendedTarget = "DIRECT",
            description = "避免风控触发，银行与支付域名强制直连"
        ),
        RegexPreset(
            id = "preset-ad-trackers",
            label = "常见遥测与广告追踪",
            pattern = """^(ad|ads|tracker|telemetry|metrics|log)\d*\..+$""",
            recommendedTarget = "REJECT",
            description = "拦截以常见广告/埋点前缀开头的追踪域名"
        ),
        RegexPreset(
            id = "preset-lan-local",
            label = "内网与 mDNS 本地域名",
            pattern = """^(.+\.)?(local|lan|home\.arpa|internal|corp)$""",
            recommendedTarget = "DIRECT",
            description = "确保局域网与企业内网主机名直接解析访问"
        )
    )

    val schemas: Map<ProtocolType, ProtocolSchema> = mapOf(
        ProtocolType.ANYTLS to ProtocolSchema(
            protocol = ProtocolType.ANYTLS,
            title = "AnyTLS",
            subtitle = "面向 TLS 指纹与长度填充优化的现代轻量代理协议",
            defaultPort = 443,
            engineChoices = listOf("engine-anytls", "core-singbox"),
            supportsUtls = true,
            supportsTlsPadding = true,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "password",
                    label = "认证密码",
                    placeholder = "输入 AnyTLS Password",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "sni",
                    label = "TLS SNI",
                    placeholder = "edge.example.com"
                ),
                ProtocolFieldSchema(
                    key = "alpn",
                    label = "ALPN 协商",
                    placeholder = "h2,http/1.1",
                    defaultValue = "h2,http/1.1"
                ),
                ProtocolFieldSchema(
                    key = "idleSessionCheckInterval",
                    label = "空闲会话检测 (秒)",
                    placeholder = "30",
                    defaultValue = "30",
                    inputType = SchemaFieldInputType.NUMBER
                ),
                ProtocolFieldSchema(
                    key = "minIdleSession",
                    label = "最小保活会话数",
                    placeholder = "1",
                    defaultValue = "1",
                    inputType = SchemaFieldInputType.NUMBER
                )
            )
        ),
        ProtocolType.MIERU to ProtocolSchema(
            protocol = ProtocolType.MIERU,
            title = "Mieru",
            subtitle = "具备强混淆与多路复用的高抗审查加密传输协议",
            defaultPort = 8443,
            engineChoices = listOf("engine-mieru"),
            supportsUtls = false,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "username",
                    label = "用户名",
                    placeholder = "serein-user",
                    required = true
                ),
                ProtocolFieldSchema(
                    key = "password",
                    label = "密钥",
                    placeholder = "输入 Mieru 密钥",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "transport",
                    label = "底层传输",
                    defaultValue = "TCP",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("TCP", "UDP")
                ),
                ProtocolFieldSchema(
                    key = "multiplexing",
                    label = "多路复用强度",
                    defaultValue = "MULTIPLEXING_LOW",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf(
                        "MULTIPLEXING_OFF",
                        "MULTIPLEXING_LOW",
                        "MULTIPLEXING_MIDDLE",
                        "MULTIPLEXING_HIGH"
                    )
                ),
                ProtocolFieldSchema(
                    key = "mtu",
                    label = "MTU",
                    placeholder = "1400",
                    defaultValue = "1400",
                    inputType = SchemaFieldInputType.NUMBER
                )
            )
        ),
        ProtocolType.VLESS_REALITY to ProtocolSchema(
            protocol = ProtocolType.VLESS_REALITY,
            title = "VLESS Reality",
            subtitle = "XTLS Vision + REALITY 无证书盗用伪装，低延迟高性能",
            defaultPort = 443,
            engineChoices = listOf("core-singbox"),
            supportsUtls = true,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "uuid",
                    label = "UUID",
                    placeholder = "xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "flow",
                    label = "流控 (Flow)",
                    defaultValue = "xtls-rprx-vision",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("xtls-rprx-vision", "")
                ),
                ProtocolFieldSchema(
                    key = "sni",
                    label = "伪装域名 (SNI)",
                    placeholder = "www.apple.com",
                    required = true
                ),
                ProtocolFieldSchema(
                    key = "publicKey",
                    label = "Reality Public Key (pbk)",
                    placeholder = "Base64Url 公钥",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "shortId",
                    label = "Short ID (sid)",
                    placeholder = "例如 a1b2c3d4"
                ),
                ProtocolFieldSchema(
                    key = "network",
                    label = "传输层",
                    defaultValue = "tcp",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("tcp", "grpc", "ws", "httpupgrade")
                )
            )
        ),
        ProtocolType.HYSTERIA2 to ProtocolSchema(
            protocol = ProtocolType.HYSTERIA2,
            title = "Hysteria2",
            subtitle = "基于 QUIC Brutal 拥塞控制的高吞吐弱网加速协议",
            defaultPort = 443,
            engineChoices = listOf("core-singbox"),
            supportsUtls = false,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "password",
                    label = "认证密钥",
                    placeholder = "输入 Hysteria2 Password",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "sni",
                    label = "TLS SNI",
                    placeholder = "cdn.example.com"
                ),
                ProtocolFieldSchema(
                    key = "obfs",
                    label = "混淆模式",
                    defaultValue = "none",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("none", "salamander")
                ),
                ProtocolFieldSchema(
                    key = "obfsPassword",
                    label = "混淆密钥",
                    placeholder = "仅 salamander 模式填写",
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "upMbps",
                    label = "上行带宽 (Mbps)",
                    placeholder = "50",
                    defaultValue = "50",
                    inputType = SchemaFieldInputType.NUMBER
                ),
                ProtocolFieldSchema(
                    key = "downMbps",
                    label = "下行带宽 (Mbps)",
                    placeholder = "200",
                    defaultValue = "200",
                    inputType = SchemaFieldInputType.NUMBER
                )
            )
        ),
        ProtocolType.NAIVE_PROXY to ProtocolSchema(
            protocol = ProtocolType.NAIVE_PROXY,
            title = "NaiveProxy",
            subtitle = "复用 Chromium 网络栈实现真实浏览器 TLS/HTTP2 流量特征",
            defaultPort = 443,
            engineChoices = listOf("engine-naive"),
            supportsUtls = false,
            supportsTlsPadding = true,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "username",
                    label = "用户名",
                    placeholder = "输入认证用户名",
                    required = true
                ),
                ProtocolFieldSchema(
                    key = "password",
                    label = "密码",
                    placeholder = "输入认证密码",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "scheme",
                    label = "传输协议",
                    defaultValue = "https",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("https", "quic")
                ),
                ProtocolFieldSchema(
                    key = "sni",
                    label = "TLS SNI",
                    placeholder = "proxy.example.com"
                ),
                ProtocolFieldSchema(
                    key = "extraHeaders",
                    label = "附加 HTTP 头",
                    placeholder = "User-Agent: Mozilla/5.0..."
                )
            )
        ),
        ProtocolType.SHADOWSOCKS to ProtocolSchema(
            protocol = ProtocolType.SHADOWSOCKS,
            title = "Shadowsocks",
            subtitle = "经典 AEAD / 2022-BLAKE3 高效加密代理协议",
            defaultPort = 8388,
            engineChoices = listOf("core-singbox"),
            supportsUtls = false,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "cipher",
                    label = "加密套件",
                    required = true,
                    defaultValue = "2022-blake3-aes-128-gcm",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf(
                        "2022-blake3-aes-128-gcm",
                        "2022-blake3-aes-256-gcm",
                        "2022-blake3-chacha20-poly1305",
                        "aes-256-gcm",
                        "aes-128-gcm",
                        "chacha20-ietf-poly1305"
                    )
                ),
                ProtocolFieldSchema(
                    key = "password",
                    label = "密钥",
                    placeholder = "输入 Shadowsocks 密钥",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "plugin",
                    label = "SIP003 插件 (可选)",
                    placeholder = "obfs-local / v2ray-plugin"
                ),
                ProtocolFieldSchema(
                    key = "pluginOpts",
                    label = "插件参数",
                    placeholder = "obfs=tls;obfs-host=example.com"
                )
            )
        ),
        ProtocolType.WIREGUARD to ProtocolSchema(
            protocol = ProtocolType.WIREGUARD,
            title = "WireGuard",
            subtitle = "极简内核级风格 L3 加密隧道，适合固定低延迟专线",
            defaultPort = 51820,
            engineChoices = listOf("core-singbox"),
            supportsUtls = false,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "privateKey",
                    label = "本机私钥",
                    placeholder = "Base64 PrivateKey",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "peerPublicKey",
                    label = "对端公钥",
                    placeholder = "Base64 Peer PublicKey",
                    required = true
                ),
                ProtocolFieldSchema(
                    key = "localAddress",
                    label = "本机隧道地址",
                    placeholder = "10.66.66.2/32",
                    defaultValue = "10.66.66.2/32",
                    required = true
                ),
                ProtocolFieldSchema(
                    key = "reserved",
                    label = "Reserved 字节 (可选)",
                    placeholder = "0,0,0"
                ),
                ProtocolFieldSchema(
                    key = "mtu",
                    label = "MTU",
                    placeholder = "1280",
                    defaultValue = "1280",
                    inputType = SchemaFieldInputType.NUMBER
                )
            )
        ),
        ProtocolType.TROJAN to ProtocolSchema(
            protocol = ProtocolType.TROJAN,
            title = "Trojan",
            subtitle = "伪装为标准 HTTPS 流量的轻量安全代理协议",
            defaultPort = 443,
            engineChoices = listOf("core-singbox"),
            supportsUtls = true,
            supportsTlsPadding = false,
            fields = listOf(
                ProtocolFieldSchema(
                    key = "password",
                    label = "认证密码",
                    placeholder = "输入 Trojan Password",
                    required = true,
                    isSecret = true,
                    inputType = SchemaFieldInputType.PASSWORD
                ),
                ProtocolFieldSchema(
                    key = "sni",
                    label = "TLS SNI",
                    placeholder = "trojan.example.com"
                ),
                ProtocolFieldSchema(
                    key = "alpn",
                    label = "ALPN",
                    placeholder = "h2,http/1.1",
                    defaultValue = "h2,http/1.1"
                ),
                ProtocolFieldSchema(
                    key = "network",
                    label = "传输方式",
                    defaultValue = "tcp",
                    inputType = SchemaFieldInputType.SELECT,
                    options = listOf("tcp", "ws", "grpc")
                )
            )
        )
    )

    fun schemaFor(protocol: ProtocolType): ProtocolSchema =
        schemas.getValue(protocol)

    fun engineFor(engineId: String): EngineDescriptor? =
        defaultEngines.firstOrNull { it.id == engineId }
}
