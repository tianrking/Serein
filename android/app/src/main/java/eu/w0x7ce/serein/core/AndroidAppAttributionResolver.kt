package eu.w0x7ce.serein.core

import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

data class TunFlowTuple(
    val proto: Int,
    val srcAddr: String,
    val srcPort: Int,
    val dstAddr: String,
    val dstPort: Int
)

data class ResolvedAppOwner(
    val uid: Int,
    val appName: String,
    val packageName: String
)

/**
 * Resolves exact Android app ownership for TUN-proxied connections without root:
 * 1. Fetches loopback-port -> original TUN 4-tuple mappings from `libengine_tun2socks.so` (`/flows`).
 * 2. Joins with `sing-box` Clash API `metadata.sourcePort`.
 * 3. Calls `ConnectivityManager.getConnectionOwnerUid()` (API 29+) and caches app labels by UID.
 */
class AndroidAppAttributionResolver(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }
    private val connectivityManager: ConnectivityManager? by lazy {
        context.getSystemService(ConnectivityManager::class.java)
    }
    private val uidCache = ConcurrentHashMap<Int, ResolvedAppOwner>()

    suspend fun fetchTunFlowMap(metaPort: Int): Map<Int, TunFlowTuple> = withContext(Dispatchers.IO) {
        if (metaPort !in 1..65535) return@withContext emptyMap()
        runCatching {
            val url = URL("http://127.0.0.1:$metaPort/flows")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 400
                readTimeout = 400
                requestMethod = "GET"
            }
            try {
                if (conn.responseCode !in 200..299) return@withContext emptyMap()
                val raw = BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
                val root = json.parseToJsonElement(raw).jsonObject
                buildMap(root.size) {
                    root.forEach { (portStr, value) ->
                        val loopbackPort = portStr.toIntOrNull() ?: return@forEach
                        val obj = runCatching { value.jsonObject }.getOrNull() ?: return@forEach
                        val proto = obj["p"]?.jsonPrimitive?.intOrNull ?: return@forEach
                        val sa = obj["sa"]?.jsonPrimitive?.content.orEmpty()
                        val sp = obj["sp"]?.jsonPrimitive?.intOrNull ?: return@forEach
                        val da = obj["da"]?.jsonPrimitive?.content.orEmpty()
                        val dp = obj["dp"]?.jsonPrimitive?.intOrNull ?: return@forEach
                        if (sa.isNotBlank() && da.isNotBlank()) {
                            put(loopbackPort, TunFlowTuple(proto, sa, sp, da, dp))
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(emptyMap())
    }

    fun resolveOwner(tuple: TunFlowTuple): ResolvedAppOwner? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val cm = connectivityManager ?: return null
        val uid = runCatching {
            cm.getConnectionOwnerUid(
                tuple.proto,
                InetSocketAddress(tuple.srcAddr, tuple.srcPort),
                InetSocketAddress(tuple.dstAddr, tuple.dstPort)
            )
        }.getOrDefault(-1)
        if (uid < 0) return null

        return uidCache.getOrPut(uid) {
            when (uid) {
                0 -> ResolvedAppOwner(uid, "Kernel", "android.kernel")
                1000 -> ResolvedAppOwner(uid, "Android System", "android")
                1051 -> ResolvedAppOwner(uid, "DNS Resolver", "android.netd")
                2000 -> ResolvedAppOwner(uid, "Shell", "com.android.shell")
                else -> {
                    val pm = context.packageManager
                    val pkg = runCatching { pm.getPackagesForUid(uid)?.firstOrNull() }.getOrNull()
                    if (pkg.isNullOrBlank()) {
                        ResolvedAppOwner(uid, "UID $uid", "uid.$uid")
                    } else {
                        val label = runCatching {
                            val appInfo = pm.getApplicationInfo(pkg, 0)
                            pm.getApplicationLabel(appInfo).toString()
                        }.getOrNull()?.takeIf { it.isNotBlank() } ?: pkg
                        ResolvedAppOwner(uid, label, pkg)
                    }
                }
            }
        }
    }
}
