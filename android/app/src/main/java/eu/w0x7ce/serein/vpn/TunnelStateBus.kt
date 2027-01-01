package eu.w0x7ce.serein.vpn

import eu.w0x7ce.serein.model.LiveConnection
import eu.w0x7ce.serein.model.ProtocolType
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
    val activeConnections: List<LiveConnection> = emptyList(),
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
    private val _state = MutableStateFlow(TunnelRuntimeState())
    val state: StateFlow<TunnelRuntimeState> = _state.asStateFlow()

    fun update(transform: (TunnelRuntimeState) -> TunnelRuntimeState) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = TunnelRuntimeState()
    }
}
