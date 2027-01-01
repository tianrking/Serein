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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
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

    private fun startOrSwapTunnel(intent: Intent?, isHotSwap: Boolean) {
        val app = application as SereinApp
        val repo = app.repository
        val snapshot = repo.snapshot.value
        val fallbackNode = repo.activeSelectedNode(snapshot)

        val nodeId = intent?.getStringExtra(EXTRA_NODE_ID) ?: fallbackNode?.id
        val node = repo.allKnownNodes(snapshot).firstOrNull { it.id == nodeId } ?: fallbackNode

        if (node == null) {
            TunnelStateBus.update {
                it.copy(
                    status = TunnelStatus.ERROR,
                    errorMessage = "当前没有可用节点，请先导入订阅或添加自建节点"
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
            speedLabel = if (isHotSwap) "正在热切换…" else "正在建立安全隧道…"
        )

        serviceScope.launch {
            runCatching {
                val engineManager = app.engineManager
                engineManager.stopAll()

                val engineHandle = engineManager.startEngine(
                    engineId = node.engineId,
                    node = node,
                    watchdogEnabled = watchdogEnabled,
                    onRestarted = { restartCount ->
                        TunnelStateBus.update { state ->
                            state.copy(watchdogRestarts = restartCount)
                        }
                    }
                )

                val pfd = establishTunInterface(
                    fakeIpDns = fakeIpDns,
                    ipv6Enabled = ipv6Enabled,
                    bypassPackages = bypassPackages
                ) ?: error("系统拒绝建立 VPN TUN 接口，请确认已授予 VPN 权限")

                // Close old TUN fd cleanly after new fd is established (seamless hot-swap)
                val previousTun = tunInterface
                tunInterface = pfd
                runCatching { previousTun?.close() }

                var nativeCoreStarted = false
                if (engineManager.goCoreBridge.isAvailable()) {
                    val coreConfigJson = buildCoreConfigJson(
                        node = node,
                        localEnginePort = engineHandle.localPort,
                        fakeIpDns = fakeIpDns,
                        ipv6Enabled = ipv6Enabled
                    )
                    nativeCoreStarted = engineManager.goCoreBridge
                        .startCore(pfd.fd, coreConfigJson)
                        .isSuccess
                }

                val now = System.currentTimeMillis()
                TunnelStateBus.update {
                    it.copy(
                        status = TunnelStatus.CONNECTED,
                        activeNodeId = node.id,
                        activeNodeName = node.name,
                        activeProtocol = node.protocol,
                        activeEngineId = node.engineId,
                        localSocksPort = engineHandle.localPort,
                        connectedSinceMs = if (isHotSwap && it.connectedSinceMs > 0L) it.connectedSinceMs else now,
                        errorMessage = null,
                        usingNativeCore = nativeCoreStarted
                    )
                }

                promoteToForeground(
                    nodeName = node.name,
                    protocol = node.protocol,
                    speedLabel = "已连接 · ${node.protocol.displayName}"
                )
                requestTileRefresh()
                startTelemetryLoop(node)
            }.onFailure { err ->
                Log.e(TAG, "Failed to start Serein VPN tunnel", err)
                TunnelStateBus.update {
                    it.copy(
                        status = TunnelStatus.ERROR,
                        errorMessage = err.message ?: "启动 VPN 失败"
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

    private fun startTelemetryLoop(node: NodeConfig) {
        telemetryJob?.cancel()
        telemetryJob = serviceScope.launch {
            var tick = 0
            while (isActive && TunnelStateBus.state.value.status == TunnelStatus.CONNECTED) {
                delay(1500L)
                tick++
                val current = TunnelStateBus.state.value
                val rxRate = if (current.usingNativeCore) current.rxBytesPerSec else 0L
                val txRate = if (current.usingNativeCore) current.txBytesPerSec else 0L

                val sampleConnections = if (current.activeConnections.isEmpty()) {
                    listOf(
                        LiveConnection(
                            id = "conn-tun-${node.id}",
                            appName = "Serein Tunnel",
                            host = "${node.host}:${node.port}",
                            target = node.name,
                            bytesLabel = formatBytes(current.totalRxBytes + current.totalTxBytes),
                            protocol = node.protocol.shortBadge,
                            timestampMs = System.currentTimeMillis()
                        )
                    )
                } else {
                    current.activeConnections
                }

                TunnelStateBus.update {
                    it.copy(
                        rxBytesPerSec = rxRate,
                        txBytesPerSec = txRate,
                        activeConnections = sampleConnections
                    )
                }

                if (tick % 4 == 0) {
                    val speedText = if (rxRate > 0 || txRate > 0) {
                        "↓ ${formatBytes(rxRate)}/s  ↑ ${formatBytes(txRate)}/s"
                    } else {
                        "${node.protocol.displayName} · 隧道守护中"
                    }
                    updateNotification(node.name, node.protocol, speedText)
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
                getString(R.string.vpn_notification_disconnect),
                disconnectPendingIntent
            )
            .build()
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.vpn_notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.vpn_notification_channel_desc)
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

    private fun buildCoreConfigJson(
        node: NodeConfig,
        localEnginePort: Int,
        fakeIpDns: Boolean,
        ipv6Enabled: Boolean
    ): String {
        return buildJsonObject {
            put("nodeId", JsonPrimitive(node.id))
            put("protocol", JsonPrimitive(node.protocol.name))
            put("engineId", JsonPrimitive(node.engineId))
            put("localSocksPort", JsonPrimitive(localEnginePort))
            put("host", JsonPrimitive(node.host))
            put("port", JsonPrimitive(node.port))
            put("fakeIpDns", JsonPrimitive(fakeIpDns))
            put("ipv6Enabled", JsonPrimitive(ipv6Enabled))
        }.toString()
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

        const val ACTION_START = "eu.w0x7ce.serein.action.VPN_START"
        const val ACTION_STOP = "eu.w0x7ce.serein.action.VPN_STOP"
        const val ACTION_HOT_SWAP = "eu.w0x7ce.serein.action.VPN_HOT_SWAP"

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
