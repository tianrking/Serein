package eu.w0x7ce.serein

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.w0x7ce.serein.data.SereinRepository

/**
 * Minimal compiling Compose shell placeholder.
 * The full Serein Compose Material 3 UI lives in `eu.w0x7ce.serein.ui`.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as SereinApp).repository
        setContent {
            MaterialTheme {
                SereinPlaceholderScreen(repository = repository)
            }
        }
    }
}

@Composable
private fun SereinPlaceholderScreen(repository: SereinRepository) {
    val snapshot by repository.snapshot.collectAsStateWithLifecycle()
    val tunnel by repository.tunnelState.collectAsStateWithLifecycle()

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Serein · 暮雨",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Status: ${tunnel.status.label} · Profiles: ${snapshot.profiles.size} · Vault Nodes: ${snapshot.vaultNodes.size}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}
