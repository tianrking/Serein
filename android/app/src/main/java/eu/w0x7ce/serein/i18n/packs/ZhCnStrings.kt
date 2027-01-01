package eu.w0x7ce.serein.i18n.packs

import eu.w0x7ce.serein.i18n.CommonStrings
import eu.w0x7ce.serein.i18n.EngineStrings
import eu.w0x7ce.serein.i18n.HomeStrings
import eu.w0x7ce.serein.i18n.LanguageSpec
import eu.w0x7ce.serein.i18n.ModelLabelStrings
import eu.w0x7ce.serein.i18n.NodeEditorStrings
import eu.w0x7ce.serein.i18n.PerAppStrings
import eu.w0x7ce.serein.i18n.ProfilesStrings
import eu.w0x7ce.serein.i18n.ProtocolStrings
import eu.w0x7ce.serein.i18n.QrStrings
import eu.w0x7ce.serein.i18n.RegexPresetStrings
import eu.w0x7ce.serein.i18n.RuleEditorStrings
import eu.w0x7ce.serein.i18n.SereinStrings
import eu.w0x7ce.serein.i18n.SettingsStrings
import eu.w0x7ce.serein.i18n.SheetStrings
import eu.w0x7ce.serein.i18n.StarterStrings
import eu.w0x7ce.serein.i18n.TabStrings
import eu.w0x7ce.serein.i18n.ThemeLabel
import eu.w0x7ce.serein.i18n.ThemeLabelStrings
import eu.w0x7ce.serein.i18n.ToastStrings
import eu.w0x7ce.serein.i18n.TunnelStatusStrings
import eu.w0x7ce.serein.i18n.VpnStrings
import eu.w0x7ce.serein.i18n.YamlEditorStrings
import eu.w0x7ce.serein.model.ProtocolType

val ZhCnStrings: SereinStrings = SereinStrings(
    languageSpec = LanguageSpec(
        tag = "zh-CN",
        nativeName = "简体中文",
        englishName = "Simplified Chinese",
        isRtl = false
    ),
    common = CommonStrings(
        cancel = "取消",
        save = "保存",
        apply = "应用",
        done = "完成",
        back = "返回",
        refresh = "刷新",
        delete = "删除",
        add = "添加",
        show = "显示",
        hide = "隐藏",
        none = "无",
        test = "测试",
        proxy = "代理",
        direct = "直连",
        reject = "拦截"
    ),
    tabs = TabStrings(
        home = "首页",
        profiles = "配置",
        engine = "数据",
        settings = "设置"
    ),
    tunnel = TunnelStatusStrings(
        disconnected = "未连接",
        connecting = "正在建立隧道",
        connected = "已安全连接",
        reconnecting = "正在热切换",
        error = "连接异常"
    ),
    home = HomeStrings(
        title = "Serein",
        notConfigured = "Serein",
        pureVaultMode = "自建节点",
        noNodeSelected = "未选择节点",
        selectNodePrompt = "点击下方节点或右上角添加",
        routingLabel = "全局路由",
        connectivityTest = "连通性测试",
        addServerSection = "添加节点",
        serverCountTemplate = "{0} 个节点",
        modeRule = "规则",
        modeGlobal = "全局",
        modeDirect = "直连",
        emptyTitle = "暂无节点",
        emptyBody = "扫一扫二维码、粘贴剪贴板链接或导入订阅即可连接。",
        importYamlCta = "导入 YAML / 订阅",
        createNodeCta = "手动添加节点",
        scanQrCta = "扫一扫二维码",
        clipboardImportCta = "从剪贴板导入",
        loadDemoCta = "载入示例预览",
        demoBannerText = "示例预览模式 · 添加真实节点或订阅后自动清空",
        exitDemoAction = "退出示例",
        allCountTemplate = "全部 ({0})",
        allNodes = "全部节点",
        probing = "测速中…",
        probe = "测速",
        noVaultNodesTitle = "暂无自建节点",
        noVaultNodesBody = "点击右上角 + 或下方按钮新建专属协议节点",
        newNodeAction = "新建节点",
        noGroupNodes = "当前策略组暂无可用节点",
        badgeInjected = "自建注入",
        badgeRelay = "链式",
        latencyTimeout = "超时"
    ),
    profiles = ProfilesStrings(
        subtitle = "订阅与分流管理",
        title = "配置",
        importYaml = "导入 YAML",
        sectionProfiles = "配置文件",
        pureVaultMode = "自建节点",
        pureVaultMetaTemplate = "{0} 个本地协议节点 · 无订阅依赖",
        activeBadge = "当前使用",
        switchAction = "切换",
        remainingGbTemplate = "剩余 {0} GB · ",
        profileMetaTemplate = "{0} 策略组 · {1} 条自定义规则",
        actionRefresh = "刷新",
        actionSource = "源码",
        actionDelete = "删除",
        deleteConfirmTitle = "删除配置",
        deleteConfirmBodyTemplate = "确定删除「{0}」及其专属分流规则吗？",
        sectionTools = "分流工具",
        perAppProxy = "分应用代理",
        directCountTemplate = "{0} 个直连",
        domainTester = "域名命中测试",
        globalRulesLabel = "全局规则",
        domainTesterPlaceholder = "输入域名验证分流规则",
        sectionRules = "自定义规则",
        addRule = "新增规则",
        emptyRules = "尚未添加自定义分流规则",
        scopeGlobal = "全局",
        scopeCurrentProfile = "当前配置",
        evalGlobalModeReason = "全局代理模式直接转发至 {0}",
        evalDirectModeReason = "全局直连模式直接放行",
        evalMatchedReason = "命中 {0} ({1}) → {2}",
        evalFallbackReason = "未命中显式规则，回落默认策略 {0}"
    ),
    engine = EngineStrings(
        subtitle = "实时流量与连接",
        title = "数据",
        settings = "系统设置",
        metricDown = "实时下行",
        metricUp = "实时上行",
        metricMemory = "核心内存",
        sectionPool = "协议引擎",
        poolTrailing = "自动按需启停",
        statusStandbyTemplate = "待机 · 0 MB",
        statusRunningTemplate = "运行 · {0} MB",
        badgeOnDemandPending = "未安装",
        sectionConnections = "活跃连接",
        connectionsTrailing = "点选改写规则",
        emptyConnectionsActive = "正在监听隧道流量…",
        emptyConnectionsIdle = "连接加密隧道后可实时查看并一键改写分流规则",
        tabSites = "网站统计",
        tabCapture = "实时抓包",
        tabEngines = "引擎",
        capturePause = "暂停",
        captureResume = "继续",
        captureClear = "清空",
        metricTotalLabel = "本次流量",
        metricPeakLabel = "峰值下载",
        metricSitesCountTemplate = "{0} 个网站 · {1} 次请求",
        searchCapturePlaceholder = "搜索域名、IP 或策略",
        filterAll = "全部",
        filterActive = "活跃",
        filterProxy = "代理",
        filterDirect = "直连",
        siteReqCountTemplate = "{0} 次请求",
        sitePeakSpeedTemplate = "峰值 {0}",
        flowLiveBadge = "活跃",
        flowClosedBadge = "已结束",
        emptySitesActive = "正在统计访问网站，打开网页或应用即可看到实时排行…",
        emptySitesIdle = "开启连接后自动统计访问过的网站、流量占比与实时网速",
        emptyCaptureMatch = "没有匹配的抓包记录",
        tabOverview = "概览",
        tabSitesShort = "网站",
        tabApps = "应用",
        tabCaptureShort = "抓包",
        captureExport = "导出",
        metricAvgLabel = "平均下载",
        sectionRouteSplit = "分流占比",
        sectionProtocolSplit = "协议与端口",
        sectionTopSites = "热门网站",
        sectionTopApps = "应用流量",
        viewAll = "查看全部",
        groupByRootSite = "主站聚合",
        groupByExactHost = "精确主机",
        filterReject = "拦截",
        emptyAppsActive = "正在识别各应用流量，切换或打开其他应用即可实时归类…",
        emptyAppsIdle = "开启连接后自动按应用统计流量排行与访问域名",
        activeFilterTemplate = "筛选：{0}",
        routeProxyLabel = "代理",
        routeDirectLabel = "直连",
        routeRejectLabel = "拦截",
        appTopDomainsEmpty = "已建立网络连接",
        sectionInsights = "智能诊断",
        insightTopAppTemplate = "{0} 占当前总流量 {1}% ({2})",
        insightTrackersTemplate = "发现 {0} 条追踪/遥测连接 · {1}",
        insightSlowFlowsTemplate = "检测到 {0} 条慢速/等待连接",
        tapToInspect = "点击透视",
        filterSlow = "慢连接",
        filterTracker = "追踪",
        sortNewest = "最新",
        sortLargest = "大流量",
        sortSlowest = "耗时",
        sortFastest = "速率",
        trackerBadge = "追踪",
        slowBadge = "慢速",
        protocolFilterTemplate = "协议：{0}"
    ),
    nodeEditor = NodeEditorStrings(
        titleNew = "新建节点",
        titleEdit = "节点详情",
        sectionProtocolEngine = "协议与引擎",
        transportProtocol = "传输协议",
        driverEngine = "驱动引擎",
        sectionServer = "服务器",
        regionFlag = "地区标识",
        nodeName = "节点名称",
        nodeNamePlaceholder = "例如 Tokyo Edge 01",
        serverAddress = "服务器地址",
        serverAddressPlaceholder = "edge.example.com 或 IP",
        port = "端口",
        probeRunning = "正在测试 TCP 连通性…",
        probeAction = "测试连通性",
        probeStatusTesting = "探测中",
        probeStatusUntested = "未测速",
        probeStatusTimeout = "连接超时",
        sectionParamsTemplate = "{0} 参数与安全",
        tlsPaddingPolicy = "TLS 长度填充策略",
        paddingMinimal = "轻量",
        paddingBalanced = "均衡",
        paddingAggressive = "激进",
        utlsFingerprint = "uTLS 指纹伪装",
        allowInsecure = "允许不安全证书",
        allowInsecureSubtitle = "仅在自签证书测试环境开启",
        sectionRelayYaml = "中转链与订阅挂载",
        relayNodeLabel = "前置中转节点 (Relay)",
        relayNone = "无前置中转",
        injectIntoTemplate = "注入至 {0}",
        injectSubtitle = "订阅刷新时自动保留该自建节点挂载",
        copyShareUri = "复制分享链接",
        showQrShare = "显示二维码分享",
        duplicateNode = "创建节点副本",
        deleteNode = "删除此节点"
    ),
    ruleEditor = RuleEditorStrings(
        titleNew = "新建规则",
        titleEdit = "编辑规则",
        sectionType = "规则类型（支持全部 10 种原生类型）",
        sectionPattern = "匹配表达式",
        regexValid = "正则有效",
        regexInvalid = "语法错误",
        regexEmptyError = "正则表达式不能为空",
        regexInvalidFallback = "无效正则表达式",
        regexPresets = "常用正则模板",
        sandboxTitle = "多域名实时匹配沙盒",
        sandboxHit = "命中",
        sandboxMiss = "未命中",
        sandboxPlaceholder = "添加测试域名，例如 api.openai.com",
        sectionTargetScope = "目标策略与生效范围",
        targetLabel = "命中后转发目标",
        scopeLabel = "规则作用域",
        scopeCurrent = "仅当前配置",
        scopeGlobal = "全局共享",
        priorityLabel = "匹配优先级",
        priorityTop = "置顶优先",
        priorityBottom = "尾部匹配",
        noResolveSubtitle = "跳过域名 DNS 解析，避免额外延迟与泄露",
        noteLabel = "备注",
        notePlaceholder = "可选，例如 AI 接口强制走美国节点",
        deleteRule = "删除此规则"
    ),
    yamlEditor = YamlEditorStrings(
        valid = "YAML 结构有效",
        invalidFallback = "校验失败",
        summaryTemplate = "{0} 节点 · {1} 组 · {2} 规则"
    ),
    settings = SettingsStrings(
        title = "系统设置",
        sectionLanguage = "语言",
        languageFollowSystem = "跟随系统",
        languageFollowSystemSubtitleTemplate = "当前为{0}",
        sectionAppearance = "外观与氛围主题",
        sectionNetwork = "网络与安全",
        fakeIpTitle = "FakeIP 与 DNS 防泄露",
        fakeIpSubtitle = "加密远程解析，避免本地 DNS 污染与泄露",
        lanShareTitle = "允许局域网共享代理",
        lanShareSubtitle = "同一 Wi-Fi 下其他设备可共享本地代理端口",
        ipv6Title = "启用 IPv6 路由",
        ipv6Subtitle = "在双栈网络下转发 IPv6 隧道流量",
        udpFallbackTitle = "UDP 干扰自动降级",
        udpFallbackSubtitle = "检测到高丢包时平滑回退至备用 TCP 线路",
        proxySubTitle = "通过代理更新订阅",
        proxySubSubtitle = "通过当前加密隧道安全拉取远端订阅更新",
        watchdogTitle = "异常自动恢复",
        watchdogSubtitle = "后台连接服务意外中断时自动快速恢复",
        autoStartTitle = "开机自动连接",
        autoStartSubtitle = "设备重启完成后恢复上次激活的加密隧道",
        sectionBackupSystem = "数据备份与系统集成",
        exportBackupTitle = "导出全部配置备份",
        exportBackupSubtitle = "生成 .serein 快照并复制至剪贴板",
        alwaysOnTitle = "系统级断网保护 (Always-on VPN)",
        alwaysOnSubtitle = "前往 Android 系统 VPN 设置开启常开保护",
        openSystem = "前往系统",
        sectionMaintenance = "关于与维护",
        resetStarter = "载入示例预览 (Demo)",
        clearEmpty = "清空全部配置与节点",
        clearConfirmTitle = "清空全部配置",
        clearConfirmBody = "确定清空所有订阅、自建节点与自定义规则吗？此操作不可撤销。",
        complianceTitle = "Serein · 开源零日志客户端",
        complianceSubtitle = "GPL-3.0 · 坚持零日志 · 纯本地加密运行"
    ),
    perApp = PerAppStrings(
        title = "分应用代理",
        descriptionTemplate = "开启开关后，对应应用流量将直接绕过 Serein 加密隧道直连物理网络（当前 {0} 个应用直连）。",
        searchPlaceholder = "搜索应用名称或包名",
        allProxy = "全部经由代理",
        allDirect = "全部设为直连",
        sectionInstalledTemplate = "已安装应用 ({0})",
        emptyMatch = "没有匹配的应用"
    ),
    qr = QrStrings(
        scannerTitle = "扫一扫导入",
        galleryError = "未在图片中识别到有效二维码",
        permissionTitle = "需要相机权限以扫描二维码",
        permissionBody = "也可以直接点击下方「从相册识别」导入二维码截图",
        grantCamera = "授予相机权限",
        torchOff = "关闭",
        torchOn = "手电筒",
        scannerHint = "将二维码置于框内 · 点按对焦 · 双指缩放",
        pickFromGallery = "相册",
        shareTitle = "节点二维码分享",
        shareContentDesc = "节点分享二维码",
        copyShareUri = "复制分享链接"
    ),
    sheets = SheetStrings(
        switchProfileTitle = "切换配置",
        profileRowMetaTemplate = "{0} 策略组 · {1} 自定义规则",
        pureVaultTitle = "自建节点",
        pureVaultMetaTemplate = "无 YAML 策略组 · {0} 个自建节点",
        addTitle = "添加",
        addScanQrTitle = "扫一扫二维码导入",
        addScanQrSubtitle = "相机扫码或从相册识别节点 URI 与订阅链接",
        addClipboardTitle = "从剪贴板识别导入",
        addClipboardSubtitle = "自动解析 AnyTLS / Mieru / VLESS / Clash YAML",
        addNewNodeTitle = "新建协议节点",
        addNewNodeSubtitle = "AnyTLS · Mieru · VLESS-REALITY · Hysteria2 · Naive",
        addImportYamlTitle = "导入独立 Clash YAML",
        addImportYamlSubtitle = "支持远端订阅 URL 拉取或直接粘贴 YAML",
        addNewRuleTitle = "新建分流规则（支持正则）",
        addNewRuleSubtitle = "DOMAIN-REGEX · IP-CIDR · GeoSite · 应用包名",
        importYamlTitle = "导入独立 Clash YAML",
        importDefaultName = "新订阅配置.yaml",
        importNameLabel = "名称",
        importUrlLabel = "订阅地址",
        importUrlPlaceholder = "可选 https://...",
        importFetchUrl = "从 URL 拉取",
        importConfirm = "导入 YAML",
        importFallbackName = "订阅配置.yaml",
        ruleSetDirect = "设为直连 (DIRECT)",
        ruleSetReject = "设为拦截 (REJECT)",
        ruleSetTargetTemplate = "设为「{0}」",
        ruleSetProxy = "设为代理 (PROXY)",
        flowDetailDestination = "目标地址",
        flowDetailRoute = "路由策略",
        flowDetailTraffic = "流量统计",
        flowDetailStatus = "状态",
        flowDetailApp = "来源应用",
        flowDetailDuration = "持续时长",
        flowDetailSpeed = "当前速率",
        copyHost = "复制域名",
        copyIp = "复制 IP",
        copyJson = "复制 JSON",
        flowDetailStartTime = "发起时间",
        flowDetailAvgSpeed = "平均速率",
        flowActionFilterHost = "筛选同域名全部抓包",
        flowActionFilterApp = "筛选同应用全部抓包",
        appDetailTopDomains = "高频访问域名",
        appActionViewCapture = "查看该应用全部抓包",
        appActionBypassOn = "已设为直连绕过（点此恢复代理）",
        appActionBypassOff = "设为分应用直连绕过",
        exportTitle = "导出流量与抓包报告",
        exportJsonTitle = "复制 JSON 综合分析报告",
        exportJsonSubtitle = "含速率统计、分流占比、热门网站、应用归属与抓包记录",
        exportCsvTitle = "复制 CSV 抓包明细表",
        exportCsvSubtitle = "标准表格格式，可直接粘贴到 Excel / Numbers 分析",
        consentTitle = "允许建立加密隧道",
        consentBody = "Serein 使用 Android 系统 VpnService 创建本地加密通道，将网络流量加密转发至您自行配置的服务器。项目完全开源、坚持零日志原则，不内置公共代理节点，亦不篡改任何广告或第三方流量。",
        consentDeny = "暂不允许",
        consentAccept = "同意并继续"
    ),
    vpn = VpnStrings(
        serviceLabel = "Serein 隧道服务",
        channelName = "Serein 加密隧道",
        channelDesc = "显示当前 Serein 加密隧道状态与快捷断开控制。",
        disconnectAction = "断开连接",
        tileDisconnected = "未连接",
        tileConnecting = "正在连接…",
        statusNoNodeError = "当前没有可用节点，请先导入订阅或添加自建节点",
        statusHotSwapping = "正在热切换…",
        statusEstablishing = "正在建立安全隧道…",
        statusTunDenied = "系统拒绝建立 VPN TUN 接口，请确认已授予 VPN 权限",
        statusTunProtectedTemplate = "TUN 已保护 · {0}",
        statusLocalProxyTemplate = "本地代理 127.0.0.1:{0}",
        statusTunGuardingTemplate = "{0} · TUN 守护中",
        statusStartFailed = "启动 VPN 失败"
    ),
    toasts = ToastStrings(
        disconnected = "已断开加密隧道",
        importOrCreateFirst = "请先导入 YAML 或新建节点",
        vpnPermissionDenied = "未授予系统 VPN 权限",
        noConnectableNode = "当前无可连接节点",
        connectingTemplate = "正在连接 {0}",
        switchedProfileTemplate = "已切换至 {0}",
        hotSwitchedTemplate = "已热切换至 {0}",
        switchedModeTemplate = "已切换至{0}",
        probeDoneTemplate = "测速完成 · {0}/{1} 个节点可达",
        nodeSavedTemplate = "已保存节点 {0}",
        nodeCopySuffix = " 副本",
        nodeDuplicated = "已创建节点副本",
        nodeDeleted = "已删除节点",
        qrEmpty = "二维码内容为空",
        fetchingSubscription = "正在拉取订阅…",
        qrProfileName = "扫码订阅.yaml",
        qrYamlName = "扫码配置.yaml",
        importedYamlTemplate = "已导入 YAML 配置 ({0} 节点)",
        yamlImportFailed = "YAML 导入失败",
        qrNodeImportedTemplate = "扫码导入成功：{0} ({1})",
        qrUnsupported = "已识别二维码但不是支持的节点或订阅",
        subscribedTemplate = "已订阅 {0} ({1} 节点)",
        subYamlParseFailed = "订阅 YAML 解析失败",
        subNodesImportedTemplate = "已从订阅导入 {0} 个节点",
        subNoValidNodes = "订阅内容中未找到有效节点",
        subFetchFailed = "订阅拉取失败",
        clipboardEmpty = "剪贴板为空",
        clipboardYamlName = "剪贴板订阅.yaml",
        clipboardImportedTemplate = "已从剪贴板识别导入 {0} 个节点",
        clipboardUnrecognized = "未识别到有效节点链接或 Clash YAML",
        yamlInvalid = "YAML 格式无效",
        refreshedRemoteTemplate = "已从远端刷新 {0}，保留自定义规则",
        remoteMergeFailed = "远端 YAML 合并失败",
        refreshFailedTemplate = "刷新失败：{0}",
        networkError = "网络异常",
        refreshedLocalTemplate = "已刷新 {0}，保留自定义规则",
        refreshFailed = "刷新失败",
        yamlApplied = "已应用 YAML 变更",
        yamlValidationFailed = "YAML 校验失败",
        ruleSaved = "已保存分流规则",
        ruleDeleted = "已删除规则",
        quickRuleNoteTemplate = "由活跃连接 {0} 快速创建",
        quickRuleAddedTemplate = "已添加规则：{0} → {1}",
        perAppAllDirect = "已设为全部直连",
        perAppAllProxy = "已恢复全部经由代理",
        appsRefreshed = "已刷新应用列表",
        shareUriCopiedTemplate = "已复制 {0} 分享链接",
        backupExported = "已导出 .serein 备份至剪贴板",
        starterRestored = "已恢复默认示例配置",
        demoLoaded = "已载入示例预览，添加真实数据时会自动清空",
        demoExited = "已退出示例预览",
        profileDeletedTemplate = "已删除配置 {0}",
        profilesCleared = "已清空配置",
        languageChangedTemplate = "已切换语言为{0}",
        trafficReportCopied = "流量分析与抓包报告已复制到剪贴板",
        trafficCsvCopied = "CSV 抓包明细已复制到剪贴板",
        copiedTemplate = "已复制 {0}",
        appBypassUpdatedTemplate = "已更新 {0} 的分应用直连策略（重连生效）"
    ),
    themes = ThemeLabelStrings(
        daylight = ThemeLabel("晨白", "纯净柔和的高级瓷白与苹果蓝"),
        midnight = ThemeLabel("午夜", "深邃静谧的曜黑与清透冰蓝"),
        rose = ThemeLabel("玫瑰云霞", "暮色薄雾粉与温润玫瑰绯"),
        azure = ThemeLabel("蔚蓝海风", "微晴海天蓝与澄澈群青"),
        lavender = ThemeLabel("暮色薰衣草", "优雅紫丁香与柔和鸢尾紫"),
        sage = ThemeLabel("青玉森雾", "雨后青岚与温润翡翠绿")
    ),
    models = ModelLabelStrings(
        routingModeRule = "规则模式",
        routingModeRuleSub = "按自定义与订阅规则智能分流",
        routingModeGlobal = "全局代理",
        routingModeGlobalSub = "所有流量均经当前选定节点转发",
        routingModeDirect = "全局直连",
        routingModeDirectSub = "所有流量直连本机网络，仅保留 DNS 防泄漏",
        ruleTypeDomainRegex = "域名正则",
        ruleTypeDomainSuffix = "域名后缀",
        ruleTypeDomain = "完整域名",
        ruleTypeDomainKeyword = "域名关键字",
        ruleTypeIpCidr = "IP 网段",
        ruleTypeGeosite = "GeoSite 集合",
        ruleTypeGeoip = "GeoIP 国家",
        ruleTypeDstPort = "目标端口",
        ruleTypeProcessName = "进程名称",
        ruleTypeNetwork = "传输层协议",
        engineKindInProcess = "内置核心",
        engineKindOutOfProcess = "扩展引擎",
        engineKindPlayFeature = "可选模块",
        engineNameById = mapOf(
            "core-singbox" to "Serein 核心路由",
            "engine-anytls" to "AnyTLS 引擎",
            "engine-mieru" to "Mieru 引擎",
            "engine-naive" to "NaiveProxy 引擎"
        ),
        engineMetaById = mapOf(
            "core-singbox" to "主路由、DNS 与主流加密协议",
            "engine-anytls" to "轻量 TLS 长度填充传输",
            "engine-mieru" to "多路复用高抗干扰传输",
            "engine-naive" to "浏览器级 HTTPS/2 传输"
        ),
        protocols = mapOf(
            ProtocolType.ANYTLS to ProtocolStrings(
                subtitle = "面向 TLS 指纹与长度填充优化的现代轻量代理协议",
                fieldLabels = mapOf(
                    "password" to "认证密码",
                    "sni" to "TLS SNI",
                    "alpn" to "ALPN 协商",
                    "idleSessionCheckInterval" to "空闲会话检测 (秒)",
                    "minIdleSession" to "最小保活会话数"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "输入 AnyTLS Password"
                )
            ),
            ProtocolType.MIERU to ProtocolStrings(
                subtitle = "具备强混淆与多路复用的高抗审查加密传输协议",
                fieldLabels = mapOf(
                    "username" to "用户名",
                    "password" to "密钥",
                    "transport" to "底层传输",
                    "multiplexing" to "多路复用强度",
                    "mtu" to "MTU"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "输入 Mieru 密钥"
                )
            ),
            ProtocolType.VLESS_REALITY to ProtocolStrings(
                subtitle = "XTLS Vision + REALITY 无证书盗用伪装，低延迟高性能",
                fieldLabels = mapOf(
                    "uuid" to "UUID",
                    "flow" to "流控 (Flow)",
                    "sni" to "伪装域名 (SNI)",
                    "publicKey" to "Reality Public Key (pbk)",
                    "shortId" to "Short ID (sid)",
                    "network" to "传输层"
                ),
                fieldPlaceholders = mapOf(
                    "publicKey" to "Base64Url 公钥",
                    "shortId" to "例如 a1b2c3d4"
                )
            ),
            ProtocolType.HYSTERIA2 to ProtocolStrings(
                subtitle = "基于 QUIC Brutal 拥塞控制的高吞吐弱网加速协议",
                fieldLabels = mapOf(
                    "password" to "认证密钥",
                    "sni" to "TLS SNI",
                    "obfs" to "混淆模式",
                    "obfsPassword" to "混淆密钥",
                    "upMbps" to "上行带宽 (Mbps)",
                    "downMbps" to "下行带宽 (Mbps)"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "输入 Hysteria2 Password",
                    "obfsPassword" to "仅 salamander 模式填写"
                )
            ),
            ProtocolType.NAIVE_PROXY to ProtocolStrings(
                subtitle = "复用 Chromium 网络栈实现真实浏览器 TLS/HTTP2 流量特征",
                fieldLabels = mapOf(
                    "username" to "用户名",
                    "password" to "密码",
                    "scheme" to "传输协议",
                    "sni" to "TLS SNI",
                    "extraHeaders" to "附加 HTTP 头"
                ),
                fieldPlaceholders = mapOf(
                    "username" to "输入认证用户名",
                    "password" to "输入认证密码"
                )
            ),
            ProtocolType.SHADOWSOCKS to ProtocolStrings(
                subtitle = "经典 AEAD / 2022-BLAKE3 高效加密代理协议",
                fieldLabels = mapOf(
                    "cipher" to "加密套件",
                    "password" to "密钥",
                    "plugin" to "SIP003 插件 (可选)",
                    "pluginOpts" to "插件参数"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "输入 Shadowsocks 密钥"
                )
            ),
            ProtocolType.WIREGUARD to ProtocolStrings(
                subtitle = "极简内核级风格 L3 加密隧道，适合固定低延迟专线",
                fieldLabels = mapOf(
                    "privateKey" to "本机私钥",
                    "peerPublicKey" to "对端公钥",
                    "localAddress" to "本机隧道地址",
                    "reserved" to "Reserved 字节 (可选)",
                    "mtu" to "MTU"
                )
            ),
            ProtocolType.TROJAN to ProtocolStrings(
                subtitle = "伪装为标准 HTTPS 流量的轻量安全代理协议",
                fieldLabels = mapOf(
                    "password" to "认证密码",
                    "sni" to "TLS SNI",
                    "alpn" to "ALPN",
                    "network" to "传输方式"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "输入 Trojan Password"
                )
            )
        ),
        regexPresets = mapOf(
            "preset-ai-apis" to RegexPresetStrings(
                label = "主流 AI 服务与 API",
                description = "匹配 OpenAI、Claude、Gemini 等主域名及全部子域名"
            ),
            "preset-streaming-cdn" to RegexPresetStrings(
                label = "流媒体与 CDN 节点",
                description = "精准分流主流流媒体播放与 CDN 域名"
            ),
            "preset-dev-registries" to RegexPresetStrings(
                label = "开发者包管理与镜像",
                description = "加速 GitHub、npm、PyPI、Cargo 与 Go 模块拉取"
            ),
            "preset-cn-banks-direct" to RegexPresetStrings(
                label = "国内银行与金融直连",
                description = "避免风控触发，银行与支付域名强制直连"
            ),
            "preset-ad-trackers" to RegexPresetStrings(
                label = "常见遥测与广告追踪",
                description = "拦截以常见广告/埋点前缀开头的追踪域名"
            ),
            "preset-lan-local" to RegexPresetStrings(
                label = "内网与 mDNS 本地域名",
                description = "确保局域网与企业内网主机名直接解析访问"
            )
        )
    ),
    starter = StarterStrings(
        auroraProfileName = "Aurora Cloud · 主力订阅",
        auroraUpdatedLabel = "12 分钟前",
        auroraAiRuleNote = "优先走 AI 专用分组",
        auroraLanRuleNote = "局域网段免 DNS 解析直连",
        workProfileName = "Engineering Mesh · 办公订阅",
        workUpdatedLabel = "2 小时前",
        workInternalRuleNote = "公司内网域名直连",
        pureVaultProfileName = "自建节点 · 纯净模式",
        pureVaultUpdatedLabel = "本地节点库",
        globalAdRuleNote = "全局拦截常见遥测与广告子域",
        globalPrivateRuleNote = "私有地址全局直连",
        globalQuicRuleNote = "示例端口规则（默认关闭）",
        sampleAlipayName = "支付宝",
        sampleWechatName = "微信"
    )
)
