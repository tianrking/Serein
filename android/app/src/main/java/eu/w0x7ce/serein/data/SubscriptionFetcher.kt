package eu.w0x7ce.serein.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.TimeUnit

data class SubscriptionFetchResult(
    val body: String,
    val usedGb: Double? = null,
    val totalGb: Double? = null,
    val resetDays: Int? = null,
    val profileTitle: String? = null
)

/**
 * Fetches Clash YAML or base64/URI proxy subscriptions over HTTP/HTTPS.
 * Supports routing explicitly through the local loopback mixed/SOCKS proxy port when enabled
 * so subscription updates still work even when Serein excludes its own package from TUN.
 */
object SubscriptionFetcher {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val MAX_BYTES = 10 * 1024 * 1024 // 10 MB safety limit

    suspend fun fetch(
        rawUrl: String,
        useLocalProxyPort: Int? = null
    ): Result<SubscriptionFetchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = rawUrl.trim()
            require(trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                "订阅地址必须以 http:// 或 https:// 开头"
            }
            val url = URL(trimmed)
            val proxy = if (useLocalProxyPort != null && useLocalProxyPort in 1..65535) {
                Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", useLocalProxyPort))
            } else {
                Proxy.NO_PROXY
            }

            val conn = (url.openConnection(proxy) as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Serein/0.1 (Android; ClashMeta)")
                setRequestProperty("Accept", "text/yaml,text/plain,*/*")
            }

            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("订阅服务器返回 HTTP $code")
                }

                val rawBody = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8)).use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(4096)
                    var total = 0
                    while (true) {
                        val n = reader.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_BYTES) {
                            throw IllegalStateException("订阅文件超过 10 MB 上限")
                        }
                        sb.append(buf, 0, n)
                    }
                    sb.toString()
                }

                val body = maybeDecodeBase64Subscription(rawBody)
                val userInfo = conn.getHeaderField("subscription-userinfo")
                    ?: conn.getHeaderField("Subscription-Userinfo")
                val usage = parseSubscriptionUserInfo(userInfo)

                val disposition = conn.getHeaderField("content-disposition")
                    ?: conn.getHeaderField("Content-Disposition")
                val profileTitle = parseProfileTitle(
                    conn.getHeaderField("profile-title"),
                    disposition
                )

                SubscriptionFetchResult(
                    body = body,
                    usedGb = usage?.usedGb,
                    totalGb = usage?.totalGb,
                    resetDays = usage?.resetDays,
                    profileTitle = profileTitle
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    internal data class ParsedUsage(val usedGb: Double?, val totalGb: Double?, val resetDays: Int?)

    internal fun parseSubscriptionUserInfo(header: String?): ParsedUsage? {
        if (header.isNullOrBlank()) return null
        val map = header.split(';')
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx).trim().lowercase() to part.substring(idx + 1).trim()
            }
            .toMap()

        val upload = map["upload"]?.toLongOrNull() ?: 0L
        val download = map["download"]?.toLongOrNull() ?: 0L
        val total = map["total"]?.toLongOrNull()
        val expireSec = map["expire"]?.toLongOrNull()

        val gb = 1024.0 * 1024.0 * 1024.0
        val usedGb = ((upload + download) / gb).takeIf { upload + download > 0L || total != null }
        val totalGb = total?.takeIf { it > 0L }?.let { it / gb }
        val resetDays = expireSec?.takeIf { it > 0L }?.let {
            val diffMs = it * 1000L - System.currentTimeMillis()
            TimeUnit.MILLISECONDS.toDays(diffMs.coerceAtLeast(0L)).toInt()
        }
        return ParsedUsage(usedGb = usedGb, totalGb = totalGb, resetDays = resetDays)
    }

    internal fun parseProfileTitle(profileTitleHeader: String?, contentDisposition: String?): String? {
        if (!profileTitleHeader.isNullOrBlank()) {
            val raw = profileTitleHeader.trim()
            if (raw.startsWith("base64:", ignoreCase = true)) {
                runCatching {
                    return String(Base64.getDecoder().decode(raw.substring(7).trim()), StandardCharsets.UTF_8)
                        .trim()
                        .takeIf { it.isNotEmpty() }
                }
            }
            return raw
        }
        if (!contentDisposition.isNullOrBlank()) {
            val utf8Match = Regex("""filename\*=UTF-8''([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            if (utf8Match != null) {
                return runCatching {
                    java.net.URLDecoder.decode(utf8Match.groupValues[1], StandardCharsets.UTF_8.name())
                }.getOrNull()
            }
            val plainMatch = Regex("""filename="?([^";\r\n]+)"?""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)
            if (plainMatch != null) {
                return plainMatch.groupValues[1].trim()
            }
        }
        return null
    }

    private fun maybeDecodeBase64Subscription(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.contains("proxies:") || trimmed.contains("proxy-groups:") || trimmed.contains("://")) {
            return trimmed
        }
        val compact = trimmed.replace(Regex("\\s+"), "")
        if (compact.length < 16) return trimmed
        val decoded = runCatching {
            val pad = (4 - compact.length % 4) % 4
            String(Base64.getMimeDecoder().decode(compact + "=".repeat(pad)), StandardCharsets.UTF_8)
        }.getOrNull() ?: return trimmed
        return if (decoded.contains("://") || decoded.contains("proxies:")) decoded else trimmed
    }
}
