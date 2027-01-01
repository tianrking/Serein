package eu.w0x7ce.serein.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class GeoIpResult(
    val ip: String,
    val countryCode: String,
    val regionLabel: String
)

/**
 * Resolves a node's server host/IP into its real ISO country code and concise region label
 * via HTTPS (`ipwho.is` primary, `api.country.is` fallback) with an in-memory IP cache.
 */
object NodeGeoIpResolver {

    private val json = Json { ignoreUnknownKeys = true }
    private val cache = ConcurrentHashMap<String, GeoIpResult>()

    suspend fun resolveHost(rawHost: String): GeoIpResult? = withContext(Dispatchers.IO) {
        val host = rawHost.trim()
        if (host.isEmpty()) return@withContext null

        val ip = runCatching {
            val addr = InetAddress.getByName(host)
            if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress) {
                return@withContext null
            }
            addr.hostAddress.orEmpty()
        }.getOrDefault("")
        if (ip.isBlank()) return@withContext null

        cache[ip]?.let { return@withContext it }

        val primary = fetchText("https://ipwho.is/$ip")?.let { parseIpWhoIsJson(it, ip) }
        val result = primary ?: fetchText("https://api.country.is/$ip")?.let { parseCountryIsJson(it, ip) }
        if (result != null && result.countryCode.isNotBlank() && result.countryCode != "UN") {
            cache[ip] = result
        }
        result
    }

    fun parseIpWhoIsJson(raw: String, fallbackIp: String): GeoIpResult? = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        val success = obj["success"]?.jsonPrimitive?.booleanOrNull ?: true
        if (!success) return@runCatching null
        val ip = obj["ip"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallbackIp
        val code = normalizeIsoCode(obj["country_code"]?.jsonPrimitive?.content.orEmpty())
        if (code == "UN") return@runCatching null
        val city = obj["city"]?.jsonPrimitive?.content.orEmpty().trim()
        val label = if (city.isNotEmpty()) "$city, $code" else code
        GeoIpResult(ip = ip, countryCode = code, regionLabel = label)
    }.getOrNull()

    fun parseCountryIsJson(raw: String, fallbackIp: String): GeoIpResult? = runCatching {
        val obj = json.parseToJsonElement(raw).jsonObject
        val ip = obj["ip"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: fallbackIp
        val code = normalizeIsoCode(obj["country"]?.jsonPrimitive?.content.orEmpty())
        if (code == "UN") return@runCatching null
        GeoIpResult(ip = ip, countryCode = code, regionLabel = code)
    }.getOrNull()

    fun normalizeIsoCode(raw: String): String {
        val upper = raw.trim().uppercase(Locale.US)
        return when {
            upper == "UK" -> "GB"
            upper.length == 2 && upper.all { it in 'A'..'Z' } -> upper
            else -> "UN"
        }
    }

    private fun fetchText(urlString: String): String? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3000
            readTimeout = 3500
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Serein-Android/1.0")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            BufferedReader(InputStreamReader(conn.inputStream)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
