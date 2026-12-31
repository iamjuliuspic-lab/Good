package com.example.sharing

import android.graphics.Bitmap
import android.net.Uri
import kotlinx.serialization.Serializable
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Locale

@Serializable
data class ShareableFileItem(
    val index: Int,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val uriString: String
)

@Serializable
data class ShareManifestItem(
    val index: Int,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long
)

@Serializable
data class UdpPeerBeacon(
    val name: String,
    val ip: String,
    val port: Int,
    val fileCount: Int = 0,
    val totalBytes: Long = 0L
)

data class DiscoveredPeer(
    val serviceName: String,
    val host: String,
    val port: Int,
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class QrShareTarget(
    val host: String,
    val port: Int,
    val pin: String,
    val deviceName: String? = null
)

data class ShareSessionState(
    val isHosting: Boolean = false,
    val hostingForReceiveOnly: Boolean = false,
    val hostIp: String = "",
    val availableHostIps: List<String> = emptyList(),
    val hostPort: Int = 0,
    val pinCode: String = "",
    val qrPayload: String = "",
    val webPortalUrl: String = "",
    val qrBitmap: Bitmap? = null,
    val selectedFiles: List<ShareableFileItem> = emptyList(),
    val isDiscovering: Boolean = false,
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val isTransferring: Boolean = false,
    val transferStatusText: String = "",
    val transferProgress: Float = 0f,
    val transferSpeedBytesPerSec: Long = 0L,
    val transferredBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val currentFileName: String = "",
    val currentFileIndex: Int = 0,
    val totalFileCount: Int = 0,
    val sendStatusText: String = "",
    val sendError: String? = null,
    val receiveError: String? = null,
    val discoveryNotice: String? = null,
    val receivedFiles: List<ShareableFileItem> = emptyList()
)

object ShareNetworkUtils {

    private val ipv4LiteralRegex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    fun isIpv4Literal(host: String): Boolean {
        val m = ipv4LiteralRegex.matchEntire(host.trim()) ?: return false
        return (1..4).all { idx -> m.groupValues[idx].toIntOrNull() in 0..255 }
    }

    /**
     * Allows private LAN / Wi-Fi / Mobile Hotspot / Wi-Fi Direct / Loopback addresses only.
     * Prevents the P2P transfer client from ever talking to public internet hosts over cleartext TCP.
     */
    fun isAllowedLocalPeerHost(rawHost: String): Boolean {
        val cleaned = normalizeHost(rawHost)
        if (cleaned.isBlank()) return false
        if (cleaned.equals("localhost", ignoreCase = true)) return true

        val ipv4Match = ipv4LiteralRegex.matchEntire(cleaned)
        if (ipv4Match != null) {
            val a = ipv4Match.groupValues[1].toIntOrNull() ?: return false
            val b = ipv4Match.groupValues[2].toIntOrNull() ?: return false
            val c = ipv4Match.groupValues[3].toIntOrNull() ?: return false
            val d = ipv4Match.groupValues[4].toIntOrNull() ?: return false
            if (listOf(a, b, c, d).any { it !in 0..255 }) return false
            return isPrivateOrLocalIpv4(a, b)
        }

        // Only literal IPv6 local addresses (do not resolve arbitrary DNS names)
        if (!cleaned.contains(':')) return false
        return runCatching {
            val addr = InetAddress.getByName(cleaned)
            when (addr) {
                is Inet4Address -> addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
                is Inet6Address -> addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || isUniqueLocalIpv6(addr)
                else -> false
            }
        }.getOrDefault(false)
    }

    private fun isPrivateOrLocalIpv4(a: Int, b: Int): Boolean {
        return a == 10 || // RFC 1918 10.0.0.0/8 (some hotspots/corporate Wi-Fi)
            (a == 172 && b in 16..31) || // RFC 1918 172.16.0.0/12 (Wi-Fi tethering)
            (a == 192 && b == 168) || // RFC 1918 192.168.0.0/16 (Wi-Fi & Hotspot)
            (a == 169 && b == 254) || // Link-local
            a == 127 // Loopback
    }

    private fun isUniqueLocalIpv6(addr: Inet6Address): Boolean {
        val bytes = addr.address
        if (bytes.isEmpty()) return false
        // fc00::/7 Unique Local IPv6
        return (bytes[0].toInt() and 0xFE) == 0xFC
    }

    fun normalizeHost(rawHost: String): String {
        return rawHost.trim()
            .removePrefix("[")
            .substringBefore(']')
            .substringBefore('%')
            .trim()
    }

    fun formatHttpHostHeader(host: String, port: Int): String {
        val clean = normalizeHost(host)
        return if (clean.contains(':')) "[$clean]:$port" else "$clean:$port"
    }

    /**
     * Parses QR payloads in any supported format:
     * - http://<ip>:<port>/?pin=123456
     * - firstplay://share?ip=<ip>&port=<port>&pin=123456&name=...
     * - firstplay://share?host=<ip>&port=<port>&pin=123456
     * - JSON {"ip":"...","port":1234,"pin":"123456"}
     */
    fun parseShareTarget(rawPayload: String): QrShareTarget? {
        val trimmed = rawPayload.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith("{")) {
            return runCatching {
                val obj = JSONObject(trimmed)
                val ip = normalizeHost(obj.optString("ip").ifBlank { obj.optString("host") })
                val port = obj.optInt("port", 0)
                val pin = obj.optString("pin").filter { it.isDigit() }
                val name = obj.optString("name").takeIf { it.isNotBlank() }
                if (ip.isNotBlank() && port in 1..65535 && isAllowedLocalPeerHost(ip)) {
                    QrShareTarget(host = ip, port = port, pin = pin, deviceName = name)
                } else {
                    null
                }
            }.getOrNull()
        }

        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()

        if (scheme == "firstplay") {
            val ip = normalizeHost(
                uri.getQueryParameter("ip")
                    ?: uri.getQueryParameter("host")
                    ?: ""
            )
            val port = uri.getQueryParameter("port")?.toIntOrNull() ?: 0
            val pin = (uri.getQueryParameter("pin") ?: uri.getQueryParameter("token"))
                .orEmpty()
                .filter { it.isLetterOrDigit() }
            val name = uri.getQueryParameter("name")?.takeIf { it.isNotBlank() }
            if (ip.isNotBlank() && port in 1..65535 && isAllowedLocalPeerHost(ip)) {
                return QrShareTarget(host = ip, port = port, pin = pin, deviceName = name)
            }
            return null
        }

        if (scheme == "http" || scheme == "https") {
            val ip = normalizeHost(uri.host.orEmpty())
            val port = uri.port
            val pin = uri.getQueryParameter("pin").orEmpty().filter { it.isDigit() }
            val name = uri.getQueryParameter("name")?.takeIf { it.isNotBlank() }
            if (ip.isNotBlank() && port in 1..65535 && isAllowedLocalPeerHost(ip)) {
                return QrShareTarget(host = ip, port = port, pin = pin, deviceName = name)
            }
            return null
        }

        return null
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return ""
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB/s", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB/s", kb)
            else -> "$bytesPerSec B/s"
        }
    }

    fun sanitizeAsciiFilename(name: String): String {
        val cleaned = name.replace("\"", "_")
            .replace("\r", "")
            .replace("\n", "")
            .replace("\\", "_")
            .replace("/", "_")
        val asciiOnly = buildString(cleaned.length) {
            for (ch in cleaned) {
                append(if (ch.code in 32..126) ch else '_')
            }
        }.trim().trim('.')
        return asciiOnly.ifBlank { "shared_file" }
    }
}
