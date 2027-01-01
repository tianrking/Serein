package eu.w0x7ce.serein.core

import android.util.Log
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
import java.time.Instant
import java.util.Locale

data class ClashConnectionsSnapshot(
    val downloadTotal: Long,
    val uploadTotal: Long,
    val memoryBytes: Long = 0L,
    val connections: List<LiveConnection>
)

/**
 * Lightweight real HTTP client for `sing-box`'s Clash API (`experimental.clash_api`).
 * Powers real live throughput, total bytes, memory usage, per-site analytics, and live flow capture.
 */
object ClashApiTelemetryClient {

    private const val TAG = "ClashTelemetry"
    private const val MAX_CONNECTIONS = 120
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
                if (conn.responseCode !in 200..299) {
                    Log.w(TAG, "Clash API HTTP ${conn.responseCode} on port $clashApiPort")
                    return@withContext null
                }
                val raw = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                parseConnectionsJson(raw)
            } finally {
                conn.disconnect()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to query Clash API on port $clashApiPort: ${err.message}")
        }.getOrNull()
    }

    fun parseConnectionsJson(raw: String, nowMs: Long = System.currentTimeMillis()): ClashConnectionsSnapshot {
        val root = json.parseToJsonElement(raw).jsonObject
        val downTotal = root["downloadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
        val upTotal = root["uploadTotal"]?.jsonPrimitive?.longOrNull ?: 0L
        val memoryBytes = root["memory"]?.jsonPrimitive?.longOrNull ?: 0L
        val list = root["connections"]?.jsonArray?.take(MAX_CONNECTIONS)?.mapNotNull { elem ->
            val obj = elem.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val meta = obj["metadata"]?.jsonObject ?: return@mapNotNull null
            val destIp = meta["destinationIP"]?.jsonPrimitive?.content.orEmpty()
            val rawHost = meta["host"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: destIp
            if (rawHost.isBlank()) return@mapNotNull null
            val port = meta["destinationPort"]?.jsonPrimitive?.content.orEmpty()
            val sourcePort = meta["sourcePort"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
            val network = meta["network"]?.jsonPrimitive?.content?.uppercase(Locale.US)?.takeIf { it.isNotBlank() }
                ?: meta["type"]?.jsonPrimitive?.content?.uppercase(Locale.US)
                ?: "TCP"
            val procName = meta["processPath"]?.jsonPrimitive?.content
                ?.substringAfterLast("/")
                ?.takeIf { it.isNotBlank() }
            val ruleName = obj["rule"]?.jsonPrimitive?.content.orEmpty().trim()
            val rulePayload = obj["rulePayload"]?.jsonPrimitive?.content.orEmpty().trim()
            val ruleLabel = when {
                ruleName.isNotEmpty() && rulePayload.isNotEmpty() -> "$ruleName($rulePayload)"
                ruleName.isNotEmpty() -> ruleName
                else -> ""
            }
            val chain = obj["chains"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: "proxy"
            val dl = obj["download"]?.jsonPrimitive?.longOrNull ?: 0L
            val ul = obj["upload"]?.jsonPrimitive?.longOrNull ?: 0L
            val startedAtMs = obj["start"]?.jsonPrimitive?.content?.let { parseIsoMillis(it) } ?: nowMs
            val displayHost = if (port.isNotBlank() && !rawHost.endsWith(":$port")) {
                "$rawHost:$port"
            } else {
                rawHost
            }

            LiveConnection(
                id = id,
                appName = procName ?: ruleLabel.ifBlank { network },
                host = displayHost,
                target = chain,
                bytesLabel = formatCompactBytes(dl + ul),
                protocol = network,
                timestampMs = nowMs,
                destinationIp = destIp,
                port = port,
                rule = ruleLabel,
                downloadBytes = dl,
                uploadBytes = ul,
                isActive = true,
                startedAtMs = startedAtMs,
                sourcePort = sourcePort,
                durationMs = (nowMs - startedAtMs).coerceAtLeast(0L)
            )
        }.orEmpty()

        return ClashConnectionsSnapshot(
            downloadTotal = downTotal,
            uploadTotal = upTotal,
            memoryBytes = memoryBytes,
            connections = list
        )
    }

    private fun parseIsoMillis(raw: String): Long? = runCatching {
        Instant.parse(raw).toEpochMilli()
    }.getOrNull()

    fun formatCompactBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
