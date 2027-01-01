package eu.w0x7ce.serein

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import eu.w0x7ce.serein.ui.SereinRoot
import eu.w0x7ce.serein.ui.SereinViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: SereinViewModel by viewModels()

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onVpnPermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SereinRoot(
                viewModel = viewModel,
                onRequestVpnPermission = { prepareIntent ->
                    vpnPermissionLauncher.launch(prepareIntent)
                }
            )
        }
    }
}
