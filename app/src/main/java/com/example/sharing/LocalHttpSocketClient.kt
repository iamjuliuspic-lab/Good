package com.example.sharing

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale

internal data class LocalHttpResponseHeader(
    val statusCode: Int,
    val statusReason: String,
    val headers: Map<String, String>
) {
    val contentLength: Long
        get() = headers["content-length"]?.toLongOrNull() ?: -1L

    val isChunked: Boolean
        get() = headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true
}

/**
 * Direct TCP/HTTP-1.1 client over [java.net.Socket] strictly bounded to private LAN / Hotspot /
 * loopback addresses. Completely avoids Android's NetworkSecurityPolicy cleartext block that
 * breaks [java.net.HttpURLConnection] when transferring between two phones over offline Wi-Fi or
 * Mobile Hotspot, while delivering full 256 KB buffered throughput.
 */
internal object LocalHttpSocketClient {

    private const val TRANSFER_BUFFER_BYTES = 256 * 1024
    private const val MAX_HEADER_BYTES = 32 * 1024

    fun getText(
        host: String,
        port: Int,
        pathAndQuery: String,
        connectTimeoutMs: Int = 6000,
        readTimeoutMs: Int = 12000
    ): Pair<Int, String> {
        openConfiguredSocket(host, port, connectTimeoutMs, readTimeoutMs).use { socket ->
            val out = socket.getOutputStream()
            val req = buildString {
                append("GET ").append(pathAndQuery).append(" HTTP/1.1\r\n")
                append("Host: ").append(ShareNetworkUtils.formatHttpHostHeader(host, port)).append("\r\n")
                append("Accept: application/json, */*\r\n")
                append("Accept-Encoding: identity\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(req.toByteArray(Charsets.US_ASCII))
            out.flush()

            val inp = socket.getInputStream()
            val header = readHttpResponseHeader(inp)
            val baos = ByteArrayOutputStream()
            copyResponseBody(inp, header, baos, onBytes = {})
            return header.statusCode to baos.toString(Charsets.UTF_8.name())
        }
    }

    fun downloadToStream(
        host: String,
        port: Int,
        pathAndQuery: String,
        output: OutputStream,
        connectTimeoutMs: Int = 8000,
        readTimeoutMs: Int = 30000,
        isCancelled: () -> Boolean = { false },
        onProgress: (bytesDelta: Long, expectedTotal: Long) -> Unit
    ): Pair<Int, Long> {
        openConfiguredSocket(host, port, connectTimeoutMs, readTimeoutMs).use { socket ->
            val out = socket.getOutputStream()
            val req = buildString {
                append("GET ").append(pathAndQuery).append(" HTTP/1.1\r\n")
                append("Host: ").append(ShareNetworkUtils.formatHttpHostHeader(host, port)).append("\r\n")
                append("Accept: */*\r\n")
                append("Accept-Encoding: identity\r\n")
                append("Connection: close\r\n\r\n")
            }
            out.write(req.toByteArray(Charsets.US_ASCII))
            out.flush()

            val inp = socket.getInputStream()
            val header = readHttpResponseHeader(inp)
            if (header.statusCode !in 200..299) {
                return header.statusCode to 0L
            }
            val expectedLen = header.contentLength
            val received = copyResponseBody(
                inp = inp,
                header = header,
                out = output,
                isCancelled = isCancelled,
                onBytes = { delta -> onProgress(delta, expectedLen) }
            )
            output.flush()
            if (expectedLen >= 0L && received != expectedLen) {
                throw IOException("Incomplete transfer ($received / $expectedLen bytes)")
            }
            return header.statusCode to received
        }
    }

    private fun openConfiguredSocket(
        rawHost: String,
        port: Int,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): Socket {
        val cleanHost = ShareNetworkUtils.normalizeHost(rawHost)
        if (!ShareNetworkUtils.isAllowedLocalPeerHost(cleanHost)) {
            throw SecurityException("Blocked non-local host: $rawHost")
        }
        val inetAddr = InetAddress.getByName(cleanHost)
        val socket = Socket()
        return try {
            socket.tcpNoDelay = true
            socket.receiveBufferSize = TRANSFER_BUFFER_BYTES
            socket.sendBufferSize = TRANSFER_BUFFER_BYTES
            socket.soTimeout = readTimeoutMs
            socket.connect(InetSocketAddress(inetAddr, port), connectTimeoutMs)
            socket
        } catch (e: SocketTimeoutException) {
            runCatching { socket.close() }
            throw IOException("Connection timed out at $cleanHost:$port — keep both phones on the same Wi-Fi or Hotspot", e)
        } catch (e: IOException) {
            runCatching { socket.close() }
            throw IOException("Could not reach $cleanHost:$port (${e.message ?: "connection refused"})", e)
        }
    }

    private fun readHttpResponseHeader(inp: InputStream): LocalHttpResponseHeader {
        val rawHeaderBytes = ByteArrayOutputStream(512)
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (true) {
            val b = inp.read()
            if (b == -1) {
                if (rawHeaderBytes.size() == 0) {
                    throw EOFException("Sender closed connection before replying")
                }
                break
            }
            rawHeaderBytes.write(b)
            if (rawHeaderBytes.size() > MAX_HEADER_BYTES) {
                throw IOException("HTTP response header too large")
            }
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) {
                break
            }
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }

        val headerText = rawHeaderBytes.toString(Charsets.US_ASCII.name())
        val lines = headerText.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) throw IOException("Malformed HTTP response")
        val statusLine = lines.first()
        val parts = statusLine.split(" ", limit = 3)
        val statusCode = parts.getOrNull(1)?.toIntOrNull()
            ?: throw IOException("Invalid HTTP status line: $statusLine")
        val reason = parts.getOrNull(2).orEmpty()

        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase(Locale.US)
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }
        return LocalHttpResponseHeader(statusCode, reason, headers)
    }

    private fun copyResponseBody(
        inp: InputStream,
        header: LocalHttpResponseHeader,
        out: OutputStream,
        isCancelled: () -> Boolean = { false },
        onBytes: (Long) -> Unit
    ): Long {
        if (header.isChunked) {
            return copyChunkedBody(inp, out, isCancelled, onBytes)
        }
        val expected = header.contentLength
        val buf = ByteArray(TRANSFER_BUFFER_BYTES)
        var total = 0L
        while (true) {
            if (isCancelled()) throw InterruptedException("Transfer canceled")
            val maxToRead = if (expected >= 0L) {
                val rem = expected - total
                if (rem <= 0L) break
                minOf(buf.size.toLong(), rem).toInt()
            } else {
                buf.size
            }
            val read = inp.read(buf, 0, maxToRead)
            if (read == -1) break
            out.write(buf, 0, read)
            total += read
            onBytes(read.toLong())
        }
        return total
    }

    private fun copyChunkedBody(
        inp: InputStream,
        out: OutputStream,
        isCancelled: () -> Boolean,
        onBytes: (Long) -> Unit
    ): Long {
        var total = 0L
        val buf = ByteArray(TRANSFER_BUFFER_BYTES)
        while (true) {
            if (isCancelled()) throw InterruptedException("Transfer canceled")
            val sizeLine = readLineAscii(inp) ?: break
            val hexSize = sizeLine.substringBefore(';').trim()
            if (hexSize.isEmpty()) continue
            val chunkSize = hexSize.toLong(16)
            if (chunkSize <= 0L) {
                // Drain optional trailers
                while (true) {
                    val trailer = readLineAscii(inp) ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            var remaining = chunkSize
            while (remaining > 0L) {
                if (isCancelled()) throw InterruptedException("Transfer canceled")
                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                val r = inp.read(buf, 0, toRead)
                if (r == -1) throw EOFException("Unexpected EOF inside chunked transfer")
                out.write(buf, 0, r)
                remaining -= r
                total += r
                onBytes(r.toLong())
            }
            // Consume CRLF after chunk
            readLineAscii(inp)
        }
        return total
    }

    private fun readLineAscii(inp: InputStream): String? {
        val sb = StringBuilder(32)
        var anyRead = false
        while (true) {
            val b = inp.read()
            if (b == -1) {
                return if (anyRead) sb.toString() else null
            }
            anyRead = true
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            if (sb.length > 4096) throw IOException("Line too long in HTTP stream")
        }
        return sb.toString()
    }
}
