package eu.w0x7ce.serein.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import eu.w0x7ce.serein.SereinApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Restores the Serein VPN tunnel on device boot when `autoStartOnBoot` and explicit user
 * VPN consent have both been granted and system VPN permission is already prepared.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val app = context.applicationContext as? SereinApp ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = app.repository
                if (!repo.shouldAutoStartOnBoot()) return@launch
                if (VpnService.prepare(context) != null) {
                    Log.i(TAG, "Skipping auto-start on boot: VPN permission requires interactive confirmation.")
                    return@launch
                }

                val snapshot = repo.snapshot.value
                val node = repo.activeSelectedNode(snapshot) ?: return@launch
                SereinVpnService.startVpn(
                    context = context,
                    node = node,
                    settings = snapshot.settings,
                    bypassPackages = repo.bypassPackageNames(snapshot)
                )
            } catch (ex: Exception) {
                Log.e(TAG, "Failed to auto-start Serein on boot", ex)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "SereinBootReceiver"
    }
}
