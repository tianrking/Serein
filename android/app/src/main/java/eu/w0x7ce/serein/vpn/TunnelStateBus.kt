package eu.w0x7ce.serein.vpn

import eu.w0x7ce.serein.core.TrafficAnalyticsTracker
import eu.w0x7ce.serein.model.AppTrafficStat
import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.ProtocolBreakdownStat
import eu.w0x7ce.serein.model.ProtocolType
import eu.w0x7ce.serein.model.RouteBreakdownStat
import eu.w0x7ce.serein.model.SiteTrafficStat
import eu.w0x7ce.serein.model.TrafficInsights
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class TunnelStatus(val label: String) {
    DISCONNECTED("未连接"),
    CONNECTING("正在建立隧道"),
    CONNECTED("已安全连接"),
    RECONNECTING("正在热切换"),
    ERROR("连接异常")
}

data class TunnelRuntimeState(
    val status: TunnelStatus = TunnelStatus.DISCONNECTED,
    val activeNodeId: String? = null,
    val activeNodeName: String = "",
    val activeProtocol: ProtocolType? = null,
    val activeEngineId: String = "",
    val localSocksPort: Int = 0,
    val connectedSinceMs: Long = 0L,
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val totalRxBytes: Long = 0L,
    val totalTxBytes: Long = 0L,
    val peakRxBytesPerSec: Long = 0L,
    val peakTxBytesPerSec: Long = 0L,
    val avgRxBytesPerSec: Long = 0L,
    val coreMemoryBytes: Long = 0L,
    val activeConnections: List<LiveConnection> = emptyList(),
    val capturedFlows: List<LiveConnection> = emptyList(),
    val siteStats: List<SiteTrafficStat> = emptyList(),
    val rootSiteStats: List<SiteTrafficStat> = emptyList(),
    val appStats: List<AppTrafficStat> = emptyList(),
    val routeBreakdown: List<RouteBreakdownStat> = emptyList(),
    val protocolBreakdown: List<ProtocolBreakdownStat> = emptyList(),
    val insights: TrafficInsights = TrafficInsights(),
    val totalRequestsCaptured: Int = 0,
    val capturePaused: Boolean = false,
    val starredFlowIds: Set<String> = emptySet(),
    val watchdogRestarts: Int = 0,
    val errorMessage: String? = null,
    val usingNativeCore: Boolean = false,
    val tunActive: Boolean = false
) {
    val isConnected: Boolean
        get() = status == TunnelStatus.CONNECTED

    val isActive: Boolean
        get() = status == TunnelStatus.CONNECTED ||
            status == TunnelStatus.CONNECTING ||
            status == TunnelStatus.RECONNECTING
}

/**
 * Process-wide reactive bus connecting SereinVpnService, SereinTileService, ProcessEngineManager,
 * and Compose UI screens without binding leaks.
 */
object TunnelStateBus {
    val analyticsTracker: TrafficAnalyticsTracker = TrafficAnalyticsTracker()

    private val _state = MutableStateFlow(TunnelRuntimeState())
    val state: StateFlow<TunnelRuntimeState> = _state.asStateFlow()

    fun update(transform: (TunnelRuntimeState) -> TunnelRuntimeState) {
        _state.update(transform)
    }

    fun toggleCapturePaused() {
        _state.update { it.copy(capturePaused = !it.capturePaused) }
    }

    fun toggleFlowStar(flowId: String) {
        _state.update { current ->
            val next = if (flowId in current.starredFlowIds) {
                current.starredFlowIds - flowId
            } else {
                current.starredFlowIds + flowId
            }
            current.copy(starredFlowIds = next)
        }
    }

    fun clearCapturedTraffic() {
        analyticsTracker.clear()
        _state.update {
            it.copy(
                peakRxBytesPerSec = 0L,
                peakTxBytesPerSec = 0L,
                avgRxBytesPerSec = 0L,
                capturedFlows = emptyList(),
                siteStats = emptyList(),
                rootSiteStats = emptyList(),
                appStats = emptyList(),
                routeBreakdown = emptyList(),
                protocolBreakdown = emptyList(),
                insights = TrafficInsights(),
                totalRequestsCaptured = 0,
                starredFlowIds = emptySet()
            )
        }
    }

    fun reset() {
        analyticsTracker.reset()
        _state.value = TunnelRuntimeState()
    }
}
