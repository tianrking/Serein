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

val EnStrings: SereinStrings = SereinStrings(
    languageSpec = LanguageSpec(
        tag = "en",
        nativeName = "English",
        englishName = "English",
        isRtl = false
    ),
    common = CommonStrings(
        cancel = "Cancel",
        save = "Save",
        apply = "Apply",
        done = "Done",
        back = "Back",
        refresh = "Refresh",
        delete = "Delete",
        add = "Add",
        show = "Show",
        hide = "Hide",
        none = "None",
        test = "Test",
        proxy = "Proxy",
        direct = "Direct",
        reject = "Reject"
    ),
    tabs = TabStrings(
        home = "Home",
        profiles = "Config",
        engine = "Data",
        settings = "Settings"
    ),
    tunnel = TunnelStatusStrings(
        disconnected = "Disconnected",
        connecting = "Connecting",
        connected = "Protected",
        reconnecting = "Switching",
        error = "Error"
    ),
    home = HomeStrings(
        title = "Serein",
        notConfigured = "Serein",
        pureVaultMode = "Personal Nodes",
        noNodeSelected = "Not Selected",
        selectNodePrompt = "Tap a server below or add one",
        routingLabel = "Routing",
        connectivityTest = "Connectivity Test",
        addServerSection = "Add Server",
        serverCountTemplate = "{0} servers",
        modeRule = "Rule",
        modeGlobal = "Global",
        modeDirect = "Direct",
        emptyTitle = "No Servers Yet",
        emptyBody = "Scan a QR code, paste from clipboard, or import a subscription to connect.",
        importYamlCta = "Import YAML / Subscription",
        createNodeCta = "Add Node Manually",
        scanQrCta = "Scan QR Code",
        clipboardImportCta = "Import from Clipboard",
        loadDemoCta = "Load Demo Preview",
        demoBannerText = "Demo Preview · Auto-clears when you add real data",
        exitDemoAction = "Exit Demo",
        allCountTemplate = "All ({0})",
        allNodes = "All Nodes",
        probing = "Testing…",
        probe = "Test",
        noVaultNodesTitle = "No Self-Hosted Nodes",
        noVaultNodesBody = "Tap + above or the button below to add a custom node.",
        newNodeAction = "New Node",
        noGroupNodes = "No nodes available in this group",
        badgeInjected = "Vault",
        badgeRelay = "Relay",
        latencyTimeout = "Timeout"
    ),
    profiles = ProfilesStrings(
        subtitle = "Subscriptions & Routing",
        title = "Profiles",
        importYaml = "Import YAML",
        sectionProfiles = "Profiles",
        pureVaultMode = "Personal Nodes",
        pureVaultMetaTemplate = "{0} local nodes · No subscription",
        activeBadge = "Active",
        switchAction = "Switch",
        remainingGbTemplate = "{0} GB left · ",
        profileMetaTemplate = "{0} groups · {1} custom rules",
        actionRefresh = "Refresh",
        actionSource = "Source",
        actionDelete = "Delete",
        deleteConfirmTitle = "Delete Profile",
        deleteConfirmBodyTemplate = "Remove \"{0}\" and its local routing rules?",
        sectionTools = "Routing Tools",
        perAppProxy = "Per-App Split Tunnel",
        directCountTemplate = "{0} direct",
        domainTester = "Domain Rule Tester",
        globalRulesLabel = "Global Rules",
        domainTesterPlaceholder = "Enter a domain to evaluate",
        sectionRules = "Custom Rules",
        addRule = "Add Rule",
        emptyRules = "No custom routing rules yet",
        scopeGlobal = "Global",
        scopeCurrentProfile = "This Profile",
        evalGlobalModeReason = "Global mode forwards directly to {0}",
        evalDirectModeReason = "Direct mode bypasses proxy",
        evalMatchedReason = "Matched {0} ({1}) -> {2}",
        evalFallbackReason = "No explicit match; fallback to {0}"
    ),
    engine = EngineStrings(
        subtitle = "Live Traffic & Connections",
        title = "Data",
        settings = "Settings",
        metricDown = "Download",
        metricUp = "Upload",
        metricMemory = "Core Memory",
        sectionPool = "Protocol Engines",
        poolTrailing = "Auto on-demand",
        statusStandbyTemplate = "Idle · 0 MB",
        statusRunningTemplate = "Active · {0} MB",
        badgeOnDemandPending = "Not installed",
        sectionConnections = "Active Connections",
        connectionsTrailing = "Tap to rule",
        emptyConnectionsActive = "Listening for tunnel traffic…",
        emptyConnectionsIdle = "Connect the tunnel to inspect traffic and create quick rules.",
        tabSites = "Top Sites",
        tabCapture = "Capture",
        tabEngines = "Engines",
        capturePause = "Pause",
        captureResume = "Resume",
        captureClear = "Clear",
        metricTotalLabel = "Session",
        metricPeakLabel = "Peak",
        metricSitesCountTemplate = "{0} sites · {1} reqs",
        searchCapturePlaceholder = "Filter domain, IP, or route",
        filterAll = "All",
        filterActive = "Live",
        filterProxy = "Proxy",
        filterDirect = "Direct",
        siteReqCountTemplate = "{0} reqs",
        sitePeakSpeedTemplate = "Peak {0}",
        flowLiveBadge = "LIVE",
        flowClosedBadge = "DONE",
        emptySitesActive = "Listening for domains — browse any site or app to see rankings…",
        emptySitesIdle = "Connect to track visited domains, data usage, and live speeds.",
        emptyCaptureMatch = "No matching captured flows",
        tabOverview = "Overview",
        tabSitesShort = "Sites",
        tabApps = "Apps",
        tabCaptureShort = "Capture",
        captureExport = "Export",
        metricAvgLabel = "Avg",
        sectionRouteSplit = "Route Split",
        sectionProtocolSplit = "Protocols & Ports",
        sectionTopSites = "Top Sites",
        sectionTopApps = "Top Apps",
        viewAll = "See All",
        groupByRootSite = "Root Domain",
        groupByExactHost = "Exact Host",
        filterReject = "Blocked",
        emptyAppsActive = "Resolving per-app traffic — open any app to see its usage…",
        emptyAppsIdle = "Connect to break down traffic and domains by Android app.",
        activeFilterTemplate = "Filter: {0}",
        routeProxyLabel = "Proxy",
        routeDirectLabel = "Direct",
        routeRejectLabel = "Blocked",
        appTopDomainsEmpty = "Network activity recorded",
        sectionInsights = "Diagnostics",
        insightTopAppTemplate = "{0} accounts for {1}% of traffic ({2})",
        insightTrackersTemplate = "{0} tracker/telemetry flows detected · {1}",
        insightSlowFlowsTemplate = "{0} slow or stalled flows detected",
        tapToInspect = "Inspect",
        filterSlow = "Slow",
        filterTracker = "Trackers",
        sortNewest = "Newest",
        sortLargest = "Largest",
        sortSlowest = "Slowest",
        sortFastest = "Fastest",
        trackerBadge = "TRACKER",
        slowBadge = "SLOW",
        protocolFilterTemplate = "Proto: {0}"
    ),
    nodeEditor = NodeEditorStrings(
        titleNew = "New Node",
        titleEdit = "Node Details",
        sectionProtocolEngine = "Protocol & Engine",
        transportProtocol = "Protocol",
        driverEngine = "Engine Driver",
        sectionServer = "Server",
        regionFlag = "Region Flag",
        nodeName = "Name",
        nodeNamePlaceholder = "e.g. Tokyo Edge 01",
        serverAddress = "Server",
        serverAddressPlaceholder = "edge.example.com or IP",
        port = "Port",
        probeRunning = "Testing TCP reachability…",
        probeAction = "Test Reachability",
        probeStatusTesting = "Testing",
        probeStatusUntested = "Untested",
        probeStatusTimeout = "Timeout",
        sectionParamsTemplate = "{0} Parameters & Security",
        tlsPaddingPolicy = "TLS Length Padding",
        paddingMinimal = "Minimal",
        paddingBalanced = "Balanced",
        paddingAggressive = "Aggressive",
        utlsFingerprint = "uTLS Fingerprint",
        allowInsecure = "Allow Insecure Certificate",
        allowInsecureSubtitle = "Use only with self-signed test certificates",
        sectionRelayYaml = "Relay Chain & Profile Mounts",
        relayNodeLabel = "Upstream Relay",
        relayNone = "No Relay",
        injectIntoTemplate = "Mount in {0}",
        injectSubtitle = "Preserved across subscription refreshes",
        copyShareUri = "Copy Share URI",
        showQrShare = "Share QR Code",
        duplicateNode = "Duplicate Node",
        deleteNode = "Delete Node"
    ),
    ruleEditor = RuleEditorStrings(
        titleNew = "New Rule",
        titleEdit = "Edit Rule",
        sectionType = "Rule Type (10 Native Types)",
        sectionPattern = "Match Expression",
        regexValid = "Valid Regex",
        regexInvalid = "Syntax Error",
        regexEmptyError = "Regular expression cannot be empty",
        regexInvalidFallback = "Invalid regular expression",
        regexPresets = "Common Regex Templates",
        sandboxTitle = "Live Multi-Domain Sandbox",
        sandboxHit = "Match",
        sandboxMiss = "No Match",
        sandboxPlaceholder = "Add domain, e.g. api.openai.com",
        sectionTargetScope = "Target & Scope",
        targetLabel = "Route Target",
        scopeLabel = "Rule Scope",
        scopeCurrent = "This Profile",
        scopeGlobal = "Global",
        priorityLabel = "Priority",
        priorityTop = "Pin Top",
        priorityBottom = "Append",
        noResolveSubtitle = "Skip DNS resolution to reduce latency and leaks",
        noteLabel = "Note",
        notePlaceholder = "Optional, e.g. Route AI APIs via US",
        deleteRule = "Delete Rule"
    ),
    yamlEditor = YamlEditorStrings(
        valid = "YAML structure valid",
        invalidFallback = "Validation failed",
        summaryTemplate = "{0} nodes · {1} groups · {2} rules"
    ),
    settings = SettingsStrings(
        title = "Settings",
        sectionLanguage = "Language",
        languageFollowSystem = "Follow System",
        languageFollowSystemSubtitleTemplate = "Currently {0}",
        sectionAppearance = "Appearance & Atmosphere",
        sectionNetwork = "Network & DNS",
        fakeIpTitle = "FakeIP & DNS Leak Guard",
        fakeIpSubtitle = "Encrypt remote DNS lookup to avoid pollution and leaks",
        lanShareTitle = "LAN Proxy Sharing",
        lanShareSubtitle = "Allow devices on the same Wi-Fi to share the local port",
        ipv6Title = "IPv6 Routing",
        ipv6Subtitle = "Forward IPv6 tunnel traffic on dual-stack networks",
        udpFallbackTitle = "UDP Auto Fallback",
        udpFallbackSubtitle = "Fall back smoothly to TCP when heavy loss is detected",
        proxySubTitle = "Update Subscriptions via Proxy",
        proxySubSubtitle = "Fetch subscription updates securely through the active tunnel",
        watchdogTitle = "Auto Recovery",
        watchdogSubtitle = "Restart background engine automatically if interrupted",
        autoStartTitle = "Connect on Boot",
        autoStartSubtitle = "Resume the last active tunnel after device restart",
        sectionBackupSystem = "Backup & System Integration",
        exportBackupTitle = "Export Profiles & Rules Backup",
        exportBackupSubtitle = "Copy a .serein snapshot to the clipboard",
        alwaysOnTitle = "System Always-on VPN",
        alwaysOnSubtitle = "Open Android VPN settings for kill-switch protection",
        openSystem = "Open",
        sectionMaintenance = "About & Maintenance",
        resetStarter = "Load Demo Preview",
        clearEmpty = "Clear All Profiles & Nodes",
        clearConfirmTitle = "Clear All Data",
        clearConfirmBody = "Remove all imported subscriptions, custom nodes, and routing rules?",
        complianceTitle = "Serein · Open-Source Client",
        complianceSubtitle = "GPL-3.0 · Privacy-first · Local encrypted tunnel"
    ),
    perApp = PerAppStrings(
        title = "Per-App Split Tunnel",
        descriptionTemplate = "Enabled apps bypass the Serein tunnel and connect directly ({0} direct).",
        searchPlaceholder = "Search app name or package",
        allProxy = "Proxy All",
        allDirect = "Direct All",
        sectionInstalledTemplate = "Installed Apps ({0})",
        emptyMatch = "No matching apps"
    ),
    qr = QrStrings(
        scannerTitle = "Scan QR Code",
        galleryError = "No valid QR code found in image",
        permissionTitle = "Camera Permission Required",
        permissionBody = "Or choose a QR code screenshot from your photo library below.",
        grantCamera = "Allow Camera",
        torchOff = "Off",
        torchOn = "Flashlight",
        scannerHint = "Align QR code inside frame · Tap to focus · Pinch to zoom",
        pickFromGallery = "Photos",
        shareTitle = "Share Node QR",
        shareContentDesc = "Node share QR code",
        copyShareUri = "Copy Share URI"
    ),
    sheets = SheetStrings(
        switchProfileTitle = "Switch Profile",
        profileRowMetaTemplate = "{0} groups · {1} custom rules",
        pureVaultTitle = "Personal Nodes",
        pureVaultMetaTemplate = "No YAML groups · {0} local nodes",
        addTitle = "Add",
        addScanQrTitle = "Scan QR Code",
        addScanQrSubtitle = "Use camera or photos to import URIs and subscriptions",
        addClipboardTitle = "Import from Clipboard",
        addClipboardSubtitle = "Auto-detect AnyTLS / Mieru / VLESS / Clash YAML",
        addNewNodeTitle = "New Protocol Node",
        addNewNodeSubtitle = "AnyTLS · Mieru · VLESS-REALITY · Hysteria2 · Naive",
        addImportYamlTitle = "Import Clash YAML",
        addImportYamlSubtitle = "Fetch from subscription URL or paste YAML directly",
        addNewRuleTitle = "New Routing Rule",
        addNewRuleSubtitle = "DOMAIN-REGEX · IP-CIDR · GeoSite · Package name",
        importYamlTitle = "Import Clash YAML",
        importDefaultName = "Subscription.yaml",
        importNameLabel = "Name",
        importUrlLabel = "URL",
        importUrlPlaceholder = "Optional https://...",
        importFetchUrl = "Fetch URL",
        importConfirm = "Import YAML",
        importFallbackName = "Subscription.yaml",
        ruleSetDirect = "Route Direct (DIRECT)",
        ruleSetReject = "Block Traffic (REJECT)",
        ruleSetTargetTemplate = "Route via \"{0}\"",
        ruleSetProxy = "Route via Proxy (PROXY)",
        flowDetailDestination = "Destination",
        flowDetailRoute = "Route",
        flowDetailTraffic = "Traffic",
        flowDetailStatus = "Status",
        flowDetailApp = "App",
        flowDetailDuration = "Duration",
        flowDetailSpeed = "Speed",
        copyHost = "Copy Host",
        copyIp = "Copy IP",
        copyJson = "Copy JSON",
        flowDetailStartTime = "Started",
        flowDetailAvgSpeed = "Avg Speed",
        flowActionFilterHost = "Filter Capture by Host",
        flowActionFilterApp = "Filter Capture by App",
        appDetailTopDomains = "Top Contacted Domains",
        appActionViewCapture = "View App Captured Flows",
        appActionBypassOn = "Direct Bypass Active (Tap to Proxy)",
        appActionBypassOff = "Bypass Tunnel for This App",
        exportTitle = "Export Traffic & Capture",
        exportJsonTitle = "Copy Structured JSON Report",
        exportJsonSubtitle = "Includes speed metrics, splits, top sites, apps, and flows",
        exportCsvTitle = "Copy Captured Flows as CSV",
        exportCsvSubtitle = "Standard spreadsheet format ready for Excel or Numbers",
        consentTitle = "Allow Encrypted Tunnel",
        consentBody = "Serein uses Android VpnService to create a local encrypted tunnel and forward traffic to servers you configure. It is open source, zero-log, ships no built-in public nodes, and never alters ads or third-party traffic.",
        consentDeny = "Not Now",
        consentAccept = "Agree & Continue"
    ),
    vpn = VpnStrings(
        serviceLabel = "Serein Tunnel Service",
        channelName = "Serein VPN Tunnel",
        channelDesc = "Displays active Serein encrypted tunnel status and quick disconnect control.",
        disconnectAction = "Disconnect",
        tileDisconnected = "Disconnected",
        tileConnecting = "Connecting…",
        statusNoNodeError = "No active node. Import a subscription or add a node first.",
        statusHotSwapping = "Switching node…",
        statusEstablishing = "Establishing tunnel…",
        statusTunDenied = "System denied VPN TUN interface. Please confirm VPN permission.",
        statusTunProtectedTemplate = "TUN Protected · {0}",
        statusLocalProxyTemplate = "Local Proxy 127.0.0.1:{0}",
        statusTunGuardingTemplate = "{0} · TUN Active",
        statusStartFailed = "Failed to start VPN"
    ),
    toasts = ToastStrings(
        disconnected = "Tunnel disconnected",
        importOrCreateFirst = "Import a YAML profile or create a node first",
        vpnPermissionDenied = "VPN permission was not granted",
        noConnectableNode = "No connectable node selected",
        connectingTemplate = "Connecting to {0}",
        switchedProfileTemplate = "Switched to {0}",
        hotSwitchedTemplate = "Switched live to {0}",
        switchedModeTemplate = "Mode set to {0}",
        probeDoneTemplate = "Test complete · {0}/{1} reachable",
        nodeSavedTemplate = "Saved node {0}",
        nodeCopySuffix = " Copy",
        nodeDuplicated = "Node duplicated",
        nodeDeleted = "Node deleted",
        qrEmpty = "QR code is empty",
        fetchingSubscription = "Fetching subscription…",
        qrProfileName = "Scanned-Sub.yaml",
        qrYamlName = "Scanned-Config.yaml",
        importedYamlTemplate = "Imported YAML ({0} nodes)",
        yamlImportFailed = "YAML import failed",
        qrNodeImportedTemplate = "Imported {0} ({1})",
        qrUnsupported = "QR decoded, but format is unsupported",
        subscribedTemplate = "Subscribed {0} ({1} nodes)",
        subYamlParseFailed = "Failed to parse subscription YAML",
        subNodesImportedTemplate = "Imported {0} nodes from subscription",
        subNoValidNodes = "No valid nodes found in subscription",
        subFetchFailed = "Failed to fetch subscription",
        clipboardEmpty = "Clipboard is empty",
        clipboardYamlName = "Clipboard-Sub.yaml",
        clipboardImportedTemplate = "Imported {0} nodes from clipboard",
        clipboardUnrecognized = "No valid node URI or Clash YAML found",
        yamlInvalid = "Invalid YAML format",
        refreshedRemoteTemplate = "Refreshed {0}; custom rules kept",
        remoteMergeFailed = "Failed to merge remote YAML",
        refreshFailedTemplate = "Refresh failed: {0}",
        networkError = "Network error",
        refreshedLocalTemplate = "Refreshed {0}; custom rules kept",
        refreshFailed = "Refresh failed",
        yamlApplied = "YAML changes applied",
        yamlValidationFailed = "YAML validation failed",
        ruleSaved = "Rule saved",
        ruleDeleted = "Rule deleted",
        quickRuleNoteTemplate = "Created from active connection ({0})",
        quickRuleAddedTemplate = "Rule added: {0} -> {1}",
        perAppAllDirect = "All apps set to direct",
        perAppAllProxy = "All apps routed via proxy",
        appsRefreshed = "App list refreshed",
        shareUriCopiedTemplate = "Copied {0} share link",
        backupExported = "Exported .serein backup to clipboard",
        starterRestored = "Sample profiles restored",
        demoLoaded = "Demo preview loaded (auto-clears on first real import)",
        demoExited = "Exited demo preview",
        profileDeletedTemplate = "Deleted profile {0}",
        profilesCleared = "All profiles cleared",
        languageChangedTemplate = "Language set to {0}",
        trafficReportCopied = "Traffic & capture report copied to clipboard",
        trafficCsvCopied = "Captured flows CSV copied to clipboard",
        copiedTemplate = "Copied {0}",
        appBypassUpdatedTemplate = "Updated bypass policy for {0} (applies on reconnect)"
    ),
    themes = ThemeLabelStrings(
        daylight = ThemeLabel("Daylight", "Porcelain white with crisp Apple blue"),
        midnight = ThemeLabel("Midnight", "Quiet obsidian dark with translucent ice blue"),
        rose = ThemeLabel("Rose", "Twilight blush mist with warm rose crimson"),
        azure = ThemeLabel("Azure", "Breezy coastal sky with luminous ultramarine"),
        lavender = ThemeLabel("Lavender", "Soft lilac haze with serene iris violet"),
        sage = ThemeLabel("Sage", "After-rain mist with balanced emerald green")
    ),
    models = ModelLabelStrings(
        routingModeRule = "Rule Mode",
        routingModeRuleSub = "Smart routing via custom and profile rules",
        routingModeGlobal = "Global Proxy",
        routingModeGlobalSub = "Forward all traffic through the selected node",
        routingModeDirect = "Direct Mode",
        routingModeDirectSub = "Bypass proxy while keeping DNS leak protection",
        ruleTypeDomainRegex = "Domain Regex",
        ruleTypeDomainSuffix = "Domain Suffix",
        ruleTypeDomain = "Exact Domain",
        ruleTypeDomainKeyword = "Domain Keyword",
        ruleTypeIpCidr = "IP CIDR",
        ruleTypeGeosite = "GeoSite",
        ruleTypeGeoip = "GeoIP Country",
        ruleTypeDstPort = "Dest Port",
        ruleTypeProcessName = "Process Name",
        ruleTypeNetwork = "Transport",
        engineKindInProcess = "Built-in Core",
        engineKindOutOfProcess = "Extension Engine",
        engineKindPlayFeature = "Optional Module",
        engineNameById = mapOf(
            "core-singbox" to "Serein Core Router",
            "engine-anytls" to "AnyTLS Engine",
            "engine-mieru" to "Mieru Engine",
            "engine-naive" to "NaiveProxy Engine"
        ),
        engineMetaById = mapOf(
            "core-singbox" to "Primary routing, DNS & standard protocols",
            "engine-anytls" to "Lightweight TLS padding transport",
            "engine-mieru" to "Multiplexed obfuscated transport",
            "engine-naive" to "Browser-grade HTTPS/2 transport"
        ),
        protocols = mapOf(
            ProtocolType.ANYTLS to ProtocolStrings(
                subtitle = "Modern lightweight proxy tuned for TLS fingerprints and length padding",
                fieldLabels = mapOf(
                    "password" to "Password",
                    "sni" to "TLS SNI",
                    "alpn" to "ALPN",
                    "idleSessionCheckInterval" to "Idle Check (s)",
                    "minIdleSession" to "Min Idle Sessions"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "Enter AnyTLS password"
                )
            ),
            ProtocolType.MIERU to ProtocolStrings(
                subtitle = "Censorship-resistant encrypted transport with multiplexing and obfuscation",
                fieldLabels = mapOf(
                    "username" to "Username",
                    "password" to "Password",
                    "transport" to "Transport",
                    "multiplexing" to "Multiplexing",
                    "mtu" to "MTU"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "Enter Mieru password"
                )
            ),
            ProtocolType.VLESS_REALITY to ProtocolStrings(
                subtitle = "XTLS Vision + REALITY certificate-less disguise for low latency",
                fieldLabels = mapOf(
                    "uuid" to "UUID",
                    "flow" to "Flow",
                    "sni" to "SNI",
                    "publicKey" to "Reality Public Key",
                    "shortId" to "Short ID (sid)",
                    "network" to "Transport"
                ),
                fieldPlaceholders = mapOf(
                    "publicKey" to "Base64Url public key",
                    "shortId" to "e.g. a1b2c3d4"
                )
            ),
            ProtocolType.HYSTERIA2 to ProtocolStrings(
                subtitle = "QUIC Brutal congestion control tuned for lossy networks",
                fieldLabels = mapOf(
                    "password" to "Password",
                    "sni" to "TLS SNI",
                    "obfs" to "Obfuscation",
                    "obfsPassword" to "Obfs Password",
                    "upMbps" to "Upload (Mbps)",
                    "downMbps" to "Download (Mbps)"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "Enter Hysteria2 password",
                    "obfsPassword" to "Required for salamander"
                )
            ),
            ProtocolType.NAIVE_PROXY to ProtocolStrings(
                subtitle = "Reuses the Chromium network stack for authentic browser TLS/HTTP2",
                fieldLabels = mapOf(
                    "username" to "Username",
                    "password" to "Password",
                    "scheme" to "Scheme",
                    "sni" to "TLS SNI",
                    "extraHeaders" to "Extra Headers"
                ),
                fieldPlaceholders = mapOf(
                    "username" to "Enter username",
                    "password" to "Enter password"
                )
            ),
            ProtocolType.SHADOWSOCKS to ProtocolStrings(
                subtitle = "Classic AEAD and 2022-BLAKE3 high-efficiency encrypted proxy",
                fieldLabels = mapOf(
                    "cipher" to "Cipher",
                    "password" to "Password",
                    "plugin" to "SIP003 Plugin",
                    "pluginOpts" to "Plugin Options"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "Enter Shadowsocks password"
                )
            ),
            ProtocolType.WIREGUARD to ProtocolStrings(
                subtitle = "Minimal L3 encrypted tunnel ideal for fixed low-latency links",
                fieldLabels = mapOf(
                    "privateKey" to "Private Key",
                    "peerPublicKey" to "Peer Public Key",
                    "localAddress" to "Local Address",
                    "reserved" to "Reserved Bytes",
                    "mtu" to "MTU"
                )
            ),
            ProtocolType.TROJAN to ProtocolStrings(
                subtitle = "Lightweight proxy disguised as standard HTTPS traffic",
                fieldLabels = mapOf(
                    "password" to "Password",
                    "sni" to "TLS SNI",
                    "alpn" to "ALPN",
                    "network" to "Transport"
                ),
                fieldPlaceholders = mapOf(
                    "password" to "Enter Trojan password"
                )
            )
        ),
        regexPresets = mapOf(
            "preset-ai-apis" to RegexPresetStrings(
                label = "AI Services & APIs",
                description = "Matches OpenAI, Claude, Gemini and subdomains"
            ),
            "preset-streaming-cdn" to RegexPresetStrings(
                label = "Streaming & CDNs",
                description = "Routes major streaming playback and CDN domains"
            ),
            "preset-dev-registries" to RegexPresetStrings(
                label = "Dev Registries",
                description = "Accelerates GitHub, npm, PyPI, Cargo and Go modules"
            ),
            "preset-cn-banks-direct" to RegexPresetStrings(
                label = "Banks & Payments",
                description = "Keeps banking and payment hosts on direct routing"
            ),
            "preset-ad-trackers" to RegexPresetStrings(
                label = "Ads & Telemetry",
                description = "Blocks common ad and telemetry subdomain prefixes"
            ),
            "preset-lan-local" to RegexPresetStrings(
                label = "LAN & mDNS Local",
                description = "Routes local network and internal hostnames direct"
            )
        )
    ),
    starter = StarterStrings(
        auroraProfileName = "Aurora Cloud · Primary",
        auroraUpdatedLabel = "12 min ago",
        auroraAiRuleNote = "Route AI services via dedicated group",
        auroraLanRuleNote = "Direct LAN subnets without DNS lookup",
        workProfileName = "Engineering Mesh · Work",
        workUpdatedLabel = "2 hours ago",
        workInternalRuleNote = "Keep internal corporate domains direct",
        pureVaultProfileName = "Self-Hosted Vault",
        pureVaultUpdatedLabel = "Local node library",
        globalAdRuleNote = "Block common telemetry and ad subdomains globally",
        globalPrivateRuleNote = "Keep private IP ranges direct globally",
        globalQuicRuleNote = "Sample port rule (disabled by default)",
        sampleAlipayName = "Alipay",
        sampleWechatName = "WeChat"
    )
)
