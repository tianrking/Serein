package eu.w0x7ce.serein.vpn

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import eu.w0x7ce.serein.MainActivity
import eu.w0x7ce.serein.R
import eu.w0x7ce.serein.SereinApp
import eu.w0x7ce.serein.i18n.SereinStringPackRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Android Quick Settings Tile synchronized reactively with [TunnelStateBus].
 * Supports 1-tap connect/disconnect and displays the active node as tile subtitle on API 29+.
 */
class SereinTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        observerJob?.cancel()
        observerJob = tileScope.launch {
            TunnelStateBus.state.collectLatest { runtimeState ->
                renderTile(runtimeState)
            }
        }
    }

    override fun onStopListening() {
        observerJob?.cancel()
        observerJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val current = TunnelStateBus.state.value
        if (current.isActive) {
            SereinVpnService.stopVpn(this)
            return
        }

        val app = application as? SereinApp ?: return
        val repo = app.repository
        val snapshot = repo.snapshot.value
        val activeNode = repo.activeSelectedNode(snapshot)

        // Google Play Prominent Disclosure & Android VpnService.prepare check
        val needsConsentOrPermission = !snapshot.settings.vpnConsentAccepted ||
            VpnService.prepare(this) != null ||
            activeNode == null

        if (needsConsentOrPermission) {
            openMainActivityFromTile()
        } else {
            SereinVpnService.startVpn(
                context = this,
                node = activeNode,
                settings = snapshot.settings,
                bypassPackages = repo.bypassPackageNames(snapshot)
            )
        }
    }

    private fun renderTile(runtimeState: TunnelRuntimeState) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.app_name)
        tile.state = when (runtimeState.status) {
            TunnelStatus.CONNECTED,
            TunnelStatus.CONNECTING,
            TunnelStatus.RECONNECTING -> Tile.STATE_ACTIVE
            TunnelStatus.DISCONNECTED,
            TunnelStatus.ERROR -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val tag = (application as? SereinApp)?.repository?.snapshot?.value?.settings?.languageTag
                ?: SereinStringPackRegistry.SYSTEM_TAG
            val strings = SereinStringPackRegistry.resolve(tag)
            tile.subtitle = when (runtimeState.status) {
                TunnelStatus.CONNECTED -> runtimeState.activeNodeName.ifBlank { strings.tunnel.connected }
                TunnelStatus.CONNECTING,
                TunnelStatus.RECONNECTING -> strings.vpn.tileConnecting
                TunnelStatus.DISCONNECTED,
                TunnelStatus.ERROR -> strings.vpn.tileDisconnected
            }
        }
        tile.updateTile()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openMainActivityFromTile() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4108,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
