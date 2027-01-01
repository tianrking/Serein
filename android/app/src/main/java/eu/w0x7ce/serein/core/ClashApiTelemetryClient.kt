package eu.w0x7ce.serein.core

import eu.w0x7ce.serein.model.LiveConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ClashConnectionsSnapshot(
    val downloadTotal: Long,
    val uploadTotal: Long,
    val connections: List<LiveConnection>
)

/**
 * Lightweight real HTTP client for `sing-box`'s Clash API (`experimental.clash_api`).
 * Powers real live throughput, total bytes, and real active connection lists in `EngineMonitorScreen`.
 */
object ClashApiTelemetryClient {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchConnections(clashApiPort: Int): ClashConnectionsSnapshot? = withContext(Dispatchers.IO) {
        if (clashApiPort !in 1..65535) return@withContext null
        runCatching {
            val url = URL("http://127.0.0.1:$clashApiPort/connections")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 800
                readTimeout = 1000
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext null
                val raw = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val root = json.parseToJsonElement(raw).jsonObject
                val downTotal = root["downloadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
                val upTotal = root["uploadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
                val list = root["connections"]?.jsonArray?.take(40)?.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val meta = obj["metadata"]?.jsonObject ?: return@mapNotNull null
                    val host = meta["host"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                        ?: meta["destinationIP"]?.jsonPrimitive?.content.orEmpty()
                    val port = meta["destinationPort"]?.jsonPrimitive?.content.orEmpty()
                    val proc = meta["processPath"]?.jsonPrimitive?.content
                        ?.substringAfterLast("/")
                        ?.takeIf { it.isNotBlank() }
                        ?: meta["network"]?.jsonPrimitive?.content?.uppercase()
                        ?: "App"
                    val chain = obj["chains"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.content ?: "proxy"
                    val dl = obj["download"]?.jsonPrimitive?.longOrNull ?: 0L
                    val ul = obj["upload"]?.jsonPrimitive?.longOrNull ?: 0L
                    LiveConnection(
                        id = id,
                        appName = proc,
                        host = if (port.isNotBlank()) "$host:$port" else host,
                        target = chain,
                        bytesLabel = formatCompactBytes(dl + ul),
                        protocol = meta["type"]?.jsonPrimitive?.content?.uppercase() ?: "TCP",
                        timestampMs = System.currentTimeMillis()
                    )
                }.orEmpty()
                ClashConnectionsSnapshot(
                    downloadTotal = downTotal,
                    uploadTotal = upTotal,
                    connections = list
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun formatCompactBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }
}
