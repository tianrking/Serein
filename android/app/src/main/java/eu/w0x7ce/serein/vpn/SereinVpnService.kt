package eu.w0x7ce.serein.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import eu.w0x7ce.serein.MainActivity
import eu.w0x7ce.serein.R
import eu.w0x7ce.serein.SereinApp
import eu.w0x7ce.serein.core.AndroidAppAttributionResolver
import eu.w0x7ce.serein.core.ClashApiTelemetryClient
import eu.w0x7ce.serein.core.SingBoxConfigCompiler
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import eu.w0x7ce.serein.i18n.SereinStrings
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.NodeConfig
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.SereinSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Google Play-compliant Android VpnService implementing:
 * - TUN interface (172.19.0.1/30, optional IPv6 fdfe:dcba:9876::1/126, FakeIP DNS 172.19.0.2, MTU 1500)
 * - Zero-source-patch anti-loop isolation via `addDisallowedApplication(packageName)`
 * - Per-App direct bypass via `addDisallowedApplication(...)`
 * - Special-use VPN foreground service notification with live status & Disconnect action
 * - Seamless hot-swap of active node / L5 engine without dropping VPN consent
 */
class SereinVpnService : VpnService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val appAttributionResolver by lazy { AndroidAppAttributionResolver(this) }
    private var tunInterface: ParcelFileDescriptor? = null
    private var telemetryJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTunnelInternal()
                return START_NOT_STICKY
            }
            ACTION_HOT_SWAP -> {
                startOrSwapTunnel(intent, isHotSwap = true)
            }
            ACTION_REFRESH_LOCALE -> {
                ensureNotificationChannel()
                val active = TunnelStateBus.state.value
                if (active.isActive && active.activeProtocol != null) {
                    val strings = currentStrings()
                    val port = active.localSocksPort
                    val label = if (tunInterface != null) {
                        strings.fmt(strings.vpn.statusTunGuardingTemplate, active.activeProtocol.displayName)
                    } else {
                        strings.fmt(strings.vpn.statusLocalProxyTemplate, port)
                    }
                    updateNotification(active.activeNodeName, active.activeProtocol, label)
                }
                return START_STICKY
            }
            ACTION_START, null -> {
                startOrSwapTunnel(intent, isHotSwap = false)
            }
        }
        return START_STICKY
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by system or user.")
        stopTunnelInternal()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnelInternal(stopServiceSelf = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun currentStrings(): SereinStrings {
        val tag = (application as? SereinApp)?.repository?.snapshot?.value?.settings?.languageTag
            ?: SereinStringPackRegistry.SYSTEM_TAG
        return SereinStringPackRegistry.resolve(tag)
    }

    private fun startOrSwapTunnel(intent: Intent?, isHotSwap: Boolean) {
        val app = application as SereinApp
        val repo = app.repository
        val snapshot = repo.snapshot.value
        val strings = SereinStringPackRegistry.resolve(snapshot.settings.languageTag)
        val fallbackNode = repo.activeSelectedNode(snapshot)

        val nodeId = intent?.getStringExtra(EXTRA_NODE_ID) ?: fallbackNode?.id
        val node = repo.allKnownNodes(snapshot).firstOrNull { it.id == nodeId } ?: fallbackNode

        if (node == null) {
            TunnelStateBus.update {
                it.copy(
                    status = TunnelStatus.ERROR,
                    errorMessage = strings.vpn.statusNoNodeError
                )
            }
            stopSelf()
            return
        }

        val ipv6Enabled = intent?.getBooleanExtra(EXTRA_IPV6_ENABLED, snapshot.settings.ipv6Enabled)
            ?: snapshot.settings.ipv6Enabled
        val fakeIpDns = intent?.getBooleanExtra(EXTRA_FAKE_IP_DNS, snapshot.settings.fakeIpDns)
            ?: snapshot.settings.fakeIpDns
        val watchdogEnabled = intent?.getBooleanExtra(EXTRA_WATCHDOG_ENABLED, snapshot.settings.watchdogEnabled)
            ?: snapshot.settings.watchdogEnabled
        val bypassPackages = intent?.getStringArrayListExtra(EXTRA_BYPASS_PACKAGES)
            ?: ArrayList(repo.bypassPackageNames(snapshot))

        val transitionStatus = if (isHotSwap) TunnelStatus.RECONNECTING else TunnelStatus.CONNECTING
        TunnelStateBus.update {
            it.copy(
                status = transitionStatus,
                activeNodeId = node.id,
                activeNodeName = node.name,
                activeProtocol = node.protocol,
                activeEngineId = node.engineId,
                errorMessage = null
            )
        }

        promoteToForeground(
            nodeName = node.name,
            protocol = node.protocol,
            speedLabel = if (isHotSwap) strings.vpn.statusHotSwapping else strings.vpn.statusEstablishing
        )

        serviceScope.launch {
            runCatching {
                val engineManager = app.engineManager
                engineManager.stopAll()

                val effectiveRules = repo.activeEffectiveRules(snapshot)
                val needsSidecar = node.protocol == ProtocolType.MIERU ||
                    node.protocol == ProtocolType.NAIVE_PROXY ||
                    (node.protocol == ProtocolType.ANYTLS && node.engineId.contains("anytls", true))

                val sidecarHandle = if (needsSidecar) {
                    engineManager.startEngine(
                        engineId = node.engineId,
                        node = node,
                        watchdogEnabled = watchdogEnabled,
                        onRestarted = { restartCount ->
                            TunnelStateBus.update { state -> state.copy(watchdogRestarts = restartCount) }
                        }
                    )
                } else null

                var nativeCoreStarted = false
                var clashApiPort = 0
                var exposedPort = sidecarHandle?.localPort ?: 10808

                if (engineManager.goCoreBridge.isAvailable() && engineManager.goCoreBridge.supportsTun()) {
                    // Full native TUN mode via gomobile `libcore.aar` (only when a real sing-box backend is registered)
                    val pfd = establishTunInterface(
                        fakeIpDns = fakeIpDns,
                        ipv6Enabled = ipv6Enabled,
                        bypassPackages = bypassPackages
                    ) ?: error(strings.vpn.statusTunDenied)

                    val previousTun = tunInterface
                    tunInterface = pfd
                    runCatching { previousTun?.close() }

                    clashApiPort = 9099
                    val singboxJson = SingBoxConfigCompiler.compile(
                        SingBoxConfigCompiler.CompileOptions(
                            node = node,
                            settings = snapshot.settings.copy(
                                fakeIpDns = fakeIpDns,
                                ipv6Enabled = ipv6Enabled
                            ),
                            rules = effectiveRules,
                            mixedInboundPort = 10808,
                            clashApiPort = clashApiPort,
                            sidecarSocksPort = sidecarHandle?.localPort,
                            includeTunInbound = true
                        )
                    )
                    val startRes = engineManager.goCoreBridge.startCore(pfd.fd, singboxJson)
                    if (startRes.isSuccess) {
                        nativeCoreStarted = true
                        exposedPort = 10808
                    } else {
                        Log.w(TAG, "Native TUN core failed; falling back to safe local mixed proxy.", startRes.exceptionOrNull())
                        runCatching { tunInterface?.close() }
                        tunInterface = null
                        clashApiPort = 0
                    }
                }

                if (!nativeCoreStarted) {
                    val routerResult = engineManager.startSingBoxRouter(
                        node = node,
                        settings = snapshot.settings.copy(
                            fakeIpDns = fakeIpDns,
                            ipv6Enabled = ipv6Enabled
                        ),
                        rules = effectiveRules,
                        sidecarSocksPort = sidecarHandle?.localPort,
                        mixedInboundPort = 10808,
                        clashApiPort = 9099,
                        watchdogEnabled = watchdogEnabled,
                        onRestarted = { restartCount ->
                            TunnelStateBus.update { state -> state.copy(watchdogRestarts = restartCount) }
                        }
                    )
                    if (routerResult != null) {
                        exposedPort = routerResult.first.localPort
                        clashApiPort = routerResult.second
                        nativeCoreStarted = true

                        val portReady = engineManager.waitForLocalPortReady(exposedPort, timeoutMs = 3500L)
                        if (portReady && engineManager.isTunBridgeAvailable()) {
                            val previousTun = tunInterface
                            val pfd = establishTunInterface(
                                fakeIpDns = fakeIpDns,
                                ipv6Enabled = ipv6Enabled,
                                bypassPackages = bypassPackages
                            )
                            if (pfd != null) {
                                val bridged = engineManager.startTun2SocksBridge(
                                    tunPfd = pfd,
                                    socksPort = exposedPort,
                                    mtu = TUN_MTU,
                                    ipv4Cidr = "$TUN_IPV4_ADDRESS/$TUN_IPV4_PREFIX",
                                    ipv6Cidr = if (ipv6Enabled) "$TUN_IPV6_ADDRESS/$TUN_IPV6_PREFIX" else null,
                                    metaPort = TUN_META_PORT
                                )
                                if (bridged) {
                                    tunInterface = pfd
                                    runCatching { previousTun?.close() }
                                    Log.i(TAG, "Full-device transparent TUN active via libengine_tun2socks.so -> 127.0.0.1:$exposedPort")
                                } else {
                                    Log.w(TAG, "tun2socks bridge failed to acknowledge; keeping safe local mixed proxy mode.")
                                    runCatching { pfd.close() }
                                    tunInterface = null
                                    runCatching { previousTun?.close() }
                                }
                            } else {
                                Log.w(TAG, "VpnService.establish() returned null; keeping safe local mixed proxy mode.")
                                tunInterface = null
                                runCatching { previousTun?.close() }
                            }
                        } else {
                            val previousTun = tunInterface
                            tunInterface = null
                            runCatching { previousTun?.close() }
                        }
                    } else {
                        val previousTun = tunInterface
                        tunInterface = null
                        runCatching { previousTun?.close() }
                    }
                }

                val now = System.currentTimeMillis()
                TunnelStateBus.update {
                    it.copy(
                        status = TunnelStatus.CONNECTED,
                        activeNodeId = node.id,
                        activeNodeName = node.name,
                        activeProtocol = node.protocol,
                        activeEngineId = node.engineId,
                        localSocksPort = exposedPort,
                        connectedSinceMs = if (isHotSwap && it.connectedSinceMs > 0L) it.connectedSinceMs else now,
                        errorMessage = null,
                        usingNativeCore = nativeCoreStarted,
                        tunActive = tunInterface != null
                    )
                }

                val modeHint = if (tunInterface != null) {
                    strings.fmt(strings.vpn.statusTunProtectedTemplate, node.protocol.displayName)
                } else {
                    strings.fmt(strings.vpn.statusLocalProxyTemplate, exposedPort)
                }
                promoteToForeground(
                    nodeName = node.name,
                    protocol = node.protocol,
                    speedLabel = modeHint
                )
                requestTileRefresh()
                startTelemetryLoop(node, clashApiPort)
            }.onFailure { err ->
                Log.e(TAG, "Failed to start Serein VPN tunnel", err)
                TunnelStateBus.update {
                    it.copy(
                        status = TunnelStatus.ERROR,
                        errorMessage = err.message ?: strings.vpn.statusStartFailed
                    )
                }
                requestTileRefresh()
                stopTunnelInternal()
            }
        }
    }

    private fun establishTunInterface(
        fakeIpDns: Boolean,
        ipv6Enabled: Boolean,
        bypassPackages: List<String>
    ): ParcelFileDescriptor? {
        val builder = Builder()
            .setSession(SESSION_NAME)
            .setMtu(TUN_MTU)
            .addAddress(TUN_IPV4_ADDRESS, TUN_IPV4_PREFIX)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(if (fakeIpDns) FAKE_IP_DNS else FALLBACK_PUBLIC_DNS)

        if (ipv6Enabled) {
            builder
                .addAddress(TUN_IPV6_ADDRESS, TUN_IPV6_PREFIX)
                .addRoute("::", 0)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            builder.setMetered(false)
        }

        // Zero-source-patch anti-loop isolation: child L5 protocol engines share our UID/package,
        // so excluding our own package prevents their outbound sockets from looping back into TUN.
        runCatching { builder.addDisallowedApplication(packageName) }

        // Per-App direct bypass
        bypassPackages.distinct().forEach { pkg ->
            if (pkg.isNotBlank() && pkg != packageName) {
                runCatching { builder.addDisallowedApplication(pkg) }
            }
        }

        return builder.establish()
    }

    private fun startTelemetryLoop(node: NodeConfig, clashApiPort: Int) {
        telemetryJob?.cancel()
        TunnelStateBus.analyticsTracker.reset(System.currentTimeMillis())
        telemetryJob = serviceScope.launch {
            var tick = 0
            while (isActive && TunnelStateBus.state.value.status == TunnelStatus.CONNECTED) {
                delay(1000L)
                tick++
                val nowMs = System.currentTimeMillis()
                val snap = if (clashApiPort > 0) ClashApiTelemetryClient.fetchConnections(clashApiPort) else null

                if (snap != null) {
                    val captureEnabled = !TunnelStateBus.state.value.capturePaused
                    val flowTuples = if (captureEnabled && tunInterface != null) {
                        appAttributionResolver.fetchTunFlowMap(TUN_META_PORT)
                    } else {
                        emptyMap()
                    }
                    val summary = TunnelStateBus.analyticsTracker.ingest(
                        snapshot = snap,
                        nowMs = nowMs,
                        captureEnabled = captureEnabled,
                        appOwnerLookup = { conn ->
                            flowTuples[conn.sourcePort]?.let { appAttributionResolver.resolveOwner(it) }
                        }
                    )

                    TunnelStateBus.update {
                        it.copy(
                            rxBytesPerSec = summary.rxBytesPerSec,
                            txBytesPerSec = summary.txBytesPerSec,
                            avgRxBytesPerSec = summary.avgRxBytesPerSec,
                            totalRxBytes = summary.totalRxBytes,
                            totalTxBytes = summary.totalTxBytes,
                            peakRxBytesPerSec = summary.peakRxBytesPerSec,
                            peakTxBytesPerSec = summary.peakTxBytesPerSec,
                            coreMemoryBytes = summary.coreMemoryBytes,
                            activeConnections = summary.activeConnections,
                            capturedFlows = summary.capturedFlows,
                            siteStats = summary.siteStats,
                            rootSiteStats = summary.rootSiteStats,
                            appStats = summary.appStats,
                            routeBreakdown = summary.routeBreakdown,
                            protocolBreakdown = summary.protocolBreakdown,
                            insights = summary.insights,
                            totalRequestsCaptured = summary.totalRequestsCaptured
                        )
                    }
                    if (tick % 3 == 0) {
                        val totalLabel = formatBytes(summary.totalRxBytes + summary.totalTxBytes)
                        updateNotification(
                            node.name,
                            node.protocol,
                            "↓ ${formatBytes(summary.rxBytesPerSec)}/s  ↑ ${formatBytes(summary.txBytesPerSec)}/s · $totalLabel"
                        )
                    }
                } else {
                    if (tick % 4 == 0) {
                        val strings = currentStrings()
                        val port = TunnelStateBus.state.value.localSocksPort
                        val statusText = if (tunInterface != null) {
                            strings.fmt(strings.vpn.statusTunGuardingTemplate, node.protocol.displayName)
                        } else {
                            strings.fmt(strings.vpn.statusLocalProxyTemplate, port)
                        }
                        updateNotification(node.name, node.protocol, statusText)
                    }
                }
            }
        }
    }

    private fun stopTunnelInternal(stopServiceSelf: Boolean = true) {
        telemetryJob?.cancel()
        telemetryJob = null

        val app = application as? SereinApp
        app?.engineManager?.stopAll()

        runCatching { tunInterface?.close() }
        tunInterface = null

        TunnelStateBus.reset()
        requestTileRefresh()

        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (stopServiceSelf) {
            stopSelf()
        }
    }

    private fun promoteToForeground(nodeName: String, protocol: ProtocolType, speedLabel: String) {
        val notification = buildNotification(nodeName, protocol, speedLabel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(nodeName: String, protocol: ProtocolType, speedLabel: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(nodeName, protocol, speedLabel))
    }

    private fun buildNotification(
        nodeName: String,
        protocol: ProtocolType,
        speedLabel: String
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, SereinVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val disconnectPendingIntent = PendingIntent.getService(
            this,
            1,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_serein)
            .setContentTitle("Serein · $nodeName")
            .setContentText("${protocol.shortBadge} · $speedLabel")
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(contentPendingIntent)
            .addAction(
                0,
                currentStrings().vpn.disconnectAction,
                disconnectPendingIntent
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val strings = currentStrings()
        val channel = NotificationChannel(
            CHANNEL_ID,
            strings.vpn.channelName,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = strings.vpn.channelDesc
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun requestTileRefresh() {
        runCatching {
            TileService.requestListeningState(
                this,
                ComponentName(this, SereinTileService::class.java)
            )
        }
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    companion object {
        private const val TAG = "SereinVpnService"
        private const val SESSION_NAME = "Serein"
        private const val CHANNEL_ID = "serein_vpn_channel"
        private const val NOTIFICATION_ID = 4107

        const val TUN_MTU = 1500
        const val TUN_IPV4_ADDRESS = "172.19.0.1"
        const val TUN_IPV4_PREFIX = 30
        const val TUN_IPV6_ADDRESS = "fdfe:dcba:9876::1"
        const val TUN_IPV6_PREFIX = 126
        const val FAKE_IP_DNS = "172.19.0.2"
        const val FALLBACK_PUBLIC_DNS = "1.1.1.1"
        const val TUN_META_PORT = 9100

        const val ACTION_START = "eu.w0x7ce.serein.action.VPN_START"
        const val ACTION_STOP = "eu.w0x7ce.serein.action.VPN_STOP"
        const val ACTION_HOT_SWAP = "eu.w0x7ce.serein.action.VPN_HOT_SWAP"
        const val ACTION_REFRESH_LOCALE = "eu.w0x7ce.serein.action.VPN_REFRESH_LOCALE"

        const val EXTRA_NODE_ID = "extra_node_id"
        const val EXTRA_IPV6_ENABLED = "extra_ipv6_enabled"
        const val EXTRA_FAKE_IP_DNS = "extra_fake_ip_dns"
        const val EXTRA_WATCHDOG_ENABLED = "extra_watchdog_enabled"
        const val EXTRA_BYPASS_PACKAGES = "extra_bypass_packages"

        fun startVpn(
            context: Context,
            node: NodeConfig,
            settings: SereinSettings,
            bypassPackages: List<String>
        ) {
            val intent = buildControlIntent(context, ACTION_START, node, settings, bypassPackages)
            ContextCompat.startForegroundService(context, intent)
        }

        fun hotSwapVpn(
            context: Context,
            node: NodeConfig,
            settings: SereinSettings,
            bypassPackages: List<String>
        ) {
            val intent = buildControlIntent(context, ACTION_HOT_SWAP, node, settings, bypassPackages)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopVpn(context: Context) {
            val intent = Intent(context, SereinVpnService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }

        fun refreshLocale(context: Context) {
            val intent = Intent(context, SereinVpnService::class.java).apply {
                action = ACTION_REFRESH_LOCALE
            }
            runCatching { context.startService(intent) }
        }

        private fun buildControlIntent(
            context: Context,
            action: String,
            node: NodeConfig,
            settings: SereinSettings,
            bypassPackages: List<String>
        ): Intent = Intent(context, SereinVpnService::class.java).apply {
            this.action = action
            putExtra(EXTRA_NODE_ID, node.id)
            putExtra(EXTRA_IPV6_ENABLED, settings.ipv6Enabled)
            putExtra(EXTRA_FAKE_IP_DNS, settings.fakeIpDns)
            putExtra(EXTRA_WATCHDOG_ENABLED, settings.watchdogEnabled)
            putStringArrayListExtra(EXTRA_BYPASS_PACKAGES, ArrayList(bypassPackages))
        }
    }
}
