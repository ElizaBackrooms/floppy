package com.example.hardware

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

data class OutboundConnectionEntry(
    val timestamp: String,
    val protocol: String,
    val target: String,
    val summary: String
)

data class OnlineDiagnosticReport(
    val host: String,
    val resolvedIps: List<String>,
    val dnsLatencyMs: Long,
    val httpStatusCode: Int?,
    val httpLatencyMs: Long?,
    val tlsProtocol: String?,
    val tlsCipherSuite: String?,
    val certSubject: String?,
    val certIssuer: String?,
    val certExpires: String?,
    val securityHeaders: Map<String, String>,
    val portResults: List<PortProbeResult>,
    val errorMessage: String? = null
)

/**
 * Clean, 100% user-initiated online DNS, HTTPS/TLS, and public port inspector.
 * Every outbound request is transparently logged to [connectionLog] for live auditing.
 */
class OnlineNetEngine {
    private val _connectionLog = MutableStateFlow<List<OutboundConnectionEntry>>(emptyList())
    val connectionLog: StateFlow<List<OutboundConnectionEntry>> = _connectionLog.asStateFlow()

    private fun formatNowTime(): String =
        SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    private fun recordConnection(protocol: String, target: String, summary: String) {
        val entry = OutboundConnectionEntry(
            timestamp = formatNowTime(),
            protocol = protocol,
            target = target,
            summary = summary
        )
        _connectionLog.update { current -> (listOf(entry) + current).take(40) }
    }

    fun clearLog() {
        _connectionLog.value = emptyList()
    }

    fun sanitizeHostInput(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        val withoutScheme = trimmed
            .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
            .trim()
        // Handle bracketed IPv6 or host:port cleanly
        return if (withoutScheme.startsWith("[")) {
            withoutScheme.substringAfter("[").substringBefore("]")
        } else {
            withoutScheme.substringBefore(":")
        }.trim()
    }

    suspend fun inspectOnlineTarget(rawInput: String): OnlineDiagnosticReport = withContext(Dispatchers.IO) {
        val cleaned = sanitizeHostInput(rawInput)

        if (cleaned.isEmpty() || cleaned.any { it.isWhitespace() } || !HOST_REGEX.matches(cleaned)) {
            return@withContext OnlineDiagnosticReport(
                host = rawInput,
                resolvedIps = emptyList(),
                dnsLatencyMs = 0,
                httpStatusCode = null,
                httpLatencyMs = null,
                tlsProtocol = null,
                tlsCipherSuite = null,
                certSubject = null,
                certIssuer = null,
                certExpires = null,
                securityHeaders = emptyMap(),
                portResults = emptyList(),
                errorMessage = "Enter a valid domain or IP (e.g. cloudflare.com or 1.1.1.1)."
            )
        }

        // 1. DNS Resolution
        val dnsStart = System.currentTimeMillis()
        val addresses = runCatching { InetAddress.getAllByName(cleaned).toList() }.getOrElse { err ->
            recordConnection("DNS", cleaned, "Lookup failed: ${err.localizedMessage ?: "unknown"}")
            return@withContext OnlineDiagnosticReport(
                host = cleaned,
                resolvedIps = emptyList(),
                dnsLatencyMs = (System.currentTimeMillis() - dnsStart).coerceAtLeast(1),
                httpStatusCode = null,
                httpLatencyMs = null,
                tlsProtocol = null,
                tlsCipherSuite = null,
                certSubject = null,
                certIssuer = null,
                certExpires = null,
                securityHeaders = emptyMap(),
                portResults = emptyList(),
                errorMessage = "DNS resolution failed for $cleaned: ${err.localizedMessage ?: "host not found"}"
            )
        }
        val dnsMs = (System.currentTimeMillis() - dnsStart).coerceAtLeast(1)
        val ipList = addresses.mapNotNull { it.hostAddress }.distinct()
        recordConnection("DNS", cleaned, "Resolved ${ipList.size} IP(s) in ${dnsMs} ms")

        // 2. HTTPS / TLS & Security Headers Probe (HEAD request)
        var httpCode: Int? = null
        var httpMs: Long? = null
        var tlsProto: String? = null
        var cipher: String? = null
        var subject: String? = null
        var issuer: String? = null
        var expires: String? = null
        val headers = LinkedHashMap<String, String>()

        val httpStart = System.currentTimeMillis()
        val urlHost = if (cleaned.contains(":")) "[$cleaned]" else cleaned
        runCatching {
            val url = URI.create("https://$urlHost/").toURL()
            val conn = (url.openConnection() as HttpsURLConnection).apply {
                requestMethod = "HEAD"
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Floppy-Diagnostic/1.0")
            }
            try {
                conn.connect()
                httpCode = conn.responseCode
                httpMs = (System.currentTimeMillis() - httpStart).coerceAtLeast(1)
                cipher = conn.cipherSuite
                val certs = runCatching { conn.serverCertificates }.getOrNull()
                val leaf = certs?.firstOrNull() as? X509Certificate
                if (leaf != null) {
                    subject = leaf.subjectX500Principal.name
                    issuer = leaf.issuerX500Principal.name
                    expires = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(leaf.notAfter)
                    tlsProto = "X.509 v${leaf.version}"
                }
                listOf(
                    "Server",
                    "Strict-Transport-Security",
                    "Content-Security-Policy",
                    "X-Frame-Options",
                    "X-Content-Type-Options"
                ).forEach { key ->
                    conn.getHeaderField(key)?.let { value ->
                        headers[key] = value.take(90)
                    }
                }
                recordConnection("HTTPS", "https://$urlHost/", "HTTP $httpCode • ${httpMs} ms")
            } finally {
                conn.disconnect()
            }
        }.onFailure {
            // Try plain HTTP HEAD fallback if HTTPS not served
            runCatching {
                val url = URI.create("http://$urlHost/").toURL()
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = 2500
                    readTimeout = 2500
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Floppy-Diagnostic/1.0")
                }
                try {
                    httpCode = conn.responseCode
                    httpMs = (System.currentTimeMillis() - httpStart).coerceAtLeast(1)
                    conn.getHeaderField("Server")?.let { headers["Server"] = it.take(90) }
                    recordConnection("HTTP", "http://$cleaned/", "HTTP $httpCode • ${httpMs} ms")
                } finally {
                    conn.disconnect()
                }
            }.onFailure { err ->
                recordConnection("HTTPS", cleaned, "No HTTP/HTTPS response (${err.javaClass.simpleName})")
            }
        }

        // 3. Standard Web/Service Port Reachability
        val targetIp = ipList.firstOrNull() ?: cleaned
        val webPorts = listOf(
            80 to "HTTP",
            443 to "HTTPS",
            53 to "DNS",
            22 to "SSH",
            8080 to "HTTP-Alt",
            8443 to "HTTPS-Alt"
        )
        val portResults = coroutineScope {
            webPorts.map { (port, label) ->
                async {
                    val t0 = System.currentTimeMillis()
                    val open = try {
                        Socket().use { s ->
                            s.connect(InetSocketAddress(targetIp, port), 550)
                            true
                        }
                    } catch (_: Exception) {
                        false
                    }
                    val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1)
                    PortProbeResult(port, label, open, ms)
                }
            }.awaitAll()
        }
        val openSummary = portResults.filter { it.isOpen }.joinToString(",") { "${it.port}" }.ifEmpty { "none" }
        recordConnection("TCP", targetIp, "Probed ${webPorts.size} ports (open: $openSummary)")

        OnlineDiagnosticReport(
            host = cleaned,
            resolvedIps = ipList,
            dnsLatencyMs = dnsMs,
            httpStatusCode = httpCode,
            httpLatencyMs = httpMs,
            tlsProtocol = tlsProto,
            tlsCipherSuite = cipher,
            certSubject = subject,
            certIssuer = issuer,
            certExpires = expires,
            securityHeaders = headers,
            portResults = portResults
        )
    }

    companion object {
        private val HOST_REGEX = Regex("^[a-zA-Z0-9._:\\-]+$")
    }
}
