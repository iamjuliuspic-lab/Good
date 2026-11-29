package com.example.sharing

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.security.SecureFileShareHelper
import com.example.security.UriSecurityValidator
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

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

data class DiscoveredPeer(
    val serviceName: String,
    val host: String,
    val port: Int
)

data class ShareSessionState(
    val isHosting: Boolean = false,
    val hostIp: String = "",
    val hostPort: Int = 0,
    val pinCode: String = "",
    val qrPayload: String = "",
    val qrBitmap: Bitmap? = null,
    val selectedFiles: List<ShareableFileItem> = emptyList(),
    val isDiscovering: Boolean = false,
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val isTransferring: Boolean = false,
    val transferStatusText: String = "",
    val transferProgress: Float = 0f,
    val receivedFiles: List<ShareableFileItem> = emptyList(),
    val errorText: String? = null
)

class NearbyShareEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val nsdManager: NsdManager? =
        runCatching { context.getSystemService(Context.NSD_SERVICE) as? NsdManager }.getOrNull()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var regListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    private val _state = MutableStateFlow(ShareSessionState())
    val state: StateFlow<ShareSessionState> = _state.asStateFlow()

    fun addFilesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val current = _state.value.selectedFiles.toMutableList()
            val existingUris = current.mapTo(HashSet()) { it.uriString }
            for (uri in uris) {
                if (!UriSecurityValidator.isSafeContentUri(uri)) continue
                val key = uri.toString()
                if (key in existingUris) continue
                val meta = resolveUriMetadata(uri)
                current += ShareableFileItem(
                    index = current.size,
                    name = meta.first,
                    mimeType = meta.second,
                    sizeBytes = meta.third,
                    uriString = key
                )
                existingUris += key
            }
            val reindexed = current.mapIndexed { idx, item -> item.copy(index = idx) }
            _state.update { it.copy(selectedFiles = reindexed, errorText = null) }
        }
    }

    fun removeSelectedFile(uriString: String) {
        _state.update { s ->
            val updated = s.selectedFiles
                .filterNot { it.uriString == uriString }
                .mapIndexed { idx, item -> item.copy(index = idx) }
            s.copy(selectedFiles = updated)
        }
    }

    fun clearSelectedFiles() {
        stopHosting()
        _state.update { it.copy(selectedFiles = emptyList()) }
    }

    fun startHosting() {
        val files = _state.value.selectedFiles
        if (files.isEmpty()) {
            _state.update { it.copy(errorText = "Select at least one file to share") }
            return
        }
        stopHosting()

        scope.launch {
            runCatching {
                val localIp = resolveLocalIpv4Address()
                    ?: throw IllegalStateException("Connect to Wi-Fi or enable Mobile Hotspot to share over fast Wi-Fi")
                val socket = ServerSocket(0)
                val port = socket.localPort
                val pin = generateSixDigitPin()
                val deviceLabel = Build.MODEL?.take(20) ?: "FirstPlay"
                val qrPayload = "firstplay://share?ip=$localIp&port=$port&pin=$pin&name=${
                    URLEncoder.encode(deviceLabel, "UTF-8")
                }"
                val qrBmp = generateQrBitmap(qrPayload, 512)

                serverSocket = socket
                _state.update {
                    it.copy(
                        isHosting = true,
                        hostIp = localIp,
                        hostPort = port,
                        pinCode = pin,
                        qrPayload = qrPayload,
                        qrBitmap = qrBmp,
                        transferStatusText = "Ready on $localIp:$port",
                        errorText = null
                    )
                }

                registerNsdService(deviceLabel, port)

                serverJob = scope.launch {
                    while (isActive && !socket.isClosed) {
                        val client = runCatching { socket.accept() }.getOrNull() ?: break
                        launch { handleClientSocket(client, pin) }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isHosting = false,
                        errorText = err.message ?: "Unable to start local share server"
                    )
                }
            }
        }
    }

    fun stopHosting() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        regListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        regListener = null
        _state.update {
            it.copy(
                isHosting = false,
                hostIp = "",
                hostPort = 0,
                pinCode = "",
                qrPayload = "",
                qrBitmap = null
            )
        }
    }

    fun startDiscovery() {
        stopDiscovery()
        val manager = nsdManager ?: return
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("FirstPlayShareLock")?.apply {
                setReferenceCounted(true)
                acquire()
            }
        }
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _state.update { it.copy(isDiscovering = true, errorText = null) }
            }

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE && !service.serviceType.contains("_firstplay._tcp")) return
                @Suppress("DEPRECATION")
                manager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val hostAddr = resolved.host?.hostAddress ?: return
                        val peer = DiscoveredPeer(
                            serviceName = resolved.serviceName,
                            host = hostAddr,
                            port = resolved.port
                        )
                        _state.update { s ->
                            val dedup = (s.discoveredPeers.filterNot { it.host == peer.host && it.port == peer.port } + peer)
                            s.copy(discoveredPeers = dedup)
                        }
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _state.update { s ->
                    s.copy(discoveredPeers = s.discoveredPeers.filterNot { it.serviceName == service.serviceName })
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                _state.update { it.copy(isDiscovering = false) }
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _state.update { it.copy(isDiscovering = false) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                _state.update { it.copy(isDiscovering = false) }
            }
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _state.update { it.copy(isDiscovering = false) }
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
        _state.update { it.copy(isDiscovering = false) }
    }

    fun connectAndReceiveFromQrPayload(
        payload: String,
        onMediaReceived: suspend (List<Uri>) -> Unit
    ) {
        val uri = runCatching { Uri.parse(payload.trim()) }.getOrNull()
        val ip = uri?.getQueryParameter("ip").orEmpty()
        val port = uri?.getQueryParameter("port")?.toIntOrNull() ?: 0
        val pin = uri?.getQueryParameter("pin").orEmpty()
        if (ip.isBlank() || port <= 0 || pin.isBlank()) {
            _state.update { it.copy(errorText = "Invalid FirstPlay QR share code") }
            return
        }
        receiveFromPeer(ip, port, pin, onMediaReceived)
    }

    fun receiveFromPeer(
        hostIp: String,
        port: Int,
        pin: String,
        onMediaReceived: suspend (List<Uri>) -> Unit
    ) {
        if (hostIp.isBlank() || port <= 0 || pin.isBlank()) {
            _state.update { it.copy(errorText = "Enter valid device IP, port, and 6-digit PIN") }
            return
        }
        scope.launch {
            _state.update {
                it.copy(
                    isTransferring = true,
                    transferProgress = 0f,
                    transferStatusText = "Connecting to $hostIp:$port…",
                    errorText = null
                )
            }
            runCatching {
                val manifestUrl = URL("http://$hostIp:$port/manifest?pin=${URLEncoder.encode(pin.trim(), "UTF-8")}")
                val manifestConn = (manifestUrl.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 6000
                    readTimeout = 10000
                }
                val manifestJson = try {
                    if (manifestConn.responseCode != HttpURLConnection.HTTP_OK) {
                        throw IllegalStateException("Pairing denied or wrong PIN (HTTP ${manifestConn.responseCode})")
                    }
                    manifestConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    manifestConn.disconnect()
                }

                val items = json.decodeFromString<List<ShareManifestItem>>(manifestJson)
                if (items.isEmpty()) throw IllegalStateException("No files offered by sender")

                val savedMediaUris = mutableListOf<Uri>()
                val newlyReceived = mutableListOf<ShareableFileItem>()
                val totalBytesAll = items.sumOf { it.sizeBytes.coerceAtLeast(1L) }.coerceAtLeast(1L)
                var cumulativeBytes = 0L

                for (item in items) {
                    _state.update {
                        it.copy(transferStatusText = "Receiving ${item.name}…")
                    }
                    val fileUrl = URL("http://$hostIp:$port/file/${item.index}?pin=${URLEncoder.encode(pin.trim(), "UTF-8")}")
                    val fileConn = (fileUrl.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 30000
                    }
                    val savedUri = try {
                        if (fileConn.responseCode != HttpURLConnection.HTTP_OK) {
                            throw IllegalStateException("Failed downloading ${item.name}")
                        }
                        val tempDir = File(context.filesDir, "received").apply { mkdirs() }
                        val cleanName = UriSecurityValidator.sanitizeDisplayName(item.name)
                        val outFile = File(tempDir, cleanName).canonicalFile
                        if (!outFile.path.startsWith(tempDir.canonicalPath + File.separator)) {
                            throw SecurityException("Unsafe filename")
                        }
                        fileConn.inputStream.use { inp ->
                            FileOutputStream(outFile).use { out ->
                                val buf = ByteArray(32 * 1024)
                                while (true) {
                                    val r = inp.read(buf)
                                    if (r == -1) break
                                    out.write(buf, 0, r)
                                    cumulativeBytes += r
                                    val frac = (cumulativeBytes.toFloat() / totalBytesAll.toFloat()).coerceIn(0f, 1f)
                                    _state.update { it.copy(transferProgress = frac) }
                                }
                            }
                        }
                        publishReceivedFile(outFile, cleanName, item.mimeType)
                    } finally {
                        fileConn.disconnect()
                    }

                    newlyReceived += ShareableFileItem(
                        index = newlyReceived.size,
                        name = item.name,
                        mimeType = item.mimeType,
                        sizeBytes = item.sizeBytes,
                        uriString = savedUri.toString()
                    )
                    if (UriSecurityValidator.isSupportedMediaUri(context, savedUri)) {
                        savedMediaUris += savedUri
                    }
                }

                if (savedMediaUris.isNotEmpty()) {
                    onMediaReceived(savedMediaUris)
                }
                _state.update { s ->
                    s.copy(
                        isTransferring = false,
                        transferProgress = 1f,
                        transferStatusText = "Received ${newlyReceived.size} file(s) safely!",
                        receivedFiles = newlyReceived + s.receivedFiles
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isTransferring = false,
                        transferStatusText = "",
                        errorText = err.message ?: "Receive failed"
                    )
                }
            }
        }
    }

    private fun handleClientSocket(client: Socket, expectedPin: String) {
        client.use { socket ->
            runCatching {
                val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val fullPath = parts[1]
                val path = fullPath.substringBefore('?')
                val query = fullPath.substringAfter('?', "")
                val pinParam = query.split('&')
                    .mapNotNull { kv ->
                        val pair = kv.split('=', limit = 2)
                        if (pair.size == 2 && pair[0] == "pin") pair[1] else null
                    }
                    .firstOrNull()
                    .orEmpty()

                val out = BufferedOutputStream(socket.getOutputStream())
                if (!constantTimeEquals(pinParam, expectedPin)) {
                    writeHttpError(out, 403, "Forbidden")
                    return
                }

                val files = _state.value.selectedFiles
                when {
                    path == "/manifest" -> {
                        val manifest = files.map {
                            ShareManifestItem(it.index, it.name, it.mimeType, it.sizeBytes)
                        }
                        val body = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/json; charset=utf-8\r\n")
                            append("Content-Length: ${body.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.US_ASCII))
                        out.write(body)
                        out.flush()
                    }

                    path.startsWith("/file/") -> {
                        val idx = path.removePrefix("/file/").toIntOrNull()
                        val item = idx?.let { files.getOrNull(it) }
                        if (item == null) {
                            writeHttpError(out, 404, "Not Found")
                            return
                        }
                        val uri = Uri.parse(item.uriString)
                        val size = item.sizeBytes.takeIf { it > 0L }
                            ?: runCatching {
                                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                            }.getOrNull()
                            ?: -1L

                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: ${item.mimeType}\r\n")
                            if (size >= 0L) append("Content-Length: $size\r\n")
                            append("Content-Disposition: attachment; filename=\"${item.name}\"\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.US_ASCII))

                        context.contentResolver.openInputStream(uri)?.use { input ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val r = input.read(buf)
                                if (r == -1) break
                                out.write(buf, 0, r)
                            }
                        }
                        out.flush()
                        _state.update { it.copy(transferStatusText = "Sent ${item.name}") }
                    }

                    else -> writeHttpError(out, 404, "Not Found")
                }
            }
        }
    }

    private fun writeHttpError(out: BufferedOutputStream, code: Int, reason: String) {
        val body = reason.toByteArray(Charsets.UTF_8)
        val headers = "HTTP/1.1 $code $reason\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n"
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun publishReceivedFile(file: File, cleanName: String, mimeType: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FirstPlay")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val inserted = runCatching {
                val resolver = context.contentResolver
                val destUri = resolver.insert(collection, values) ?: return@runCatching null
                resolver.openOutputStream(destUri)?.use { out ->
                    file.inputStream().use { inp -> inp.copyTo(out) }
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                file.delete()
                destUri
            }.getOrNull()
            if (inserted != null) return inserted
        }
        return SecureFileShareHelper.getFileProviderUri(context, file)
    }

    private fun registerNsdService(deviceLabel: String, port: Int) {
        val manager = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = "FirstPlay-$deviceLabel"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        regListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun resolveUriMetadata(uri: Uri): Triple<String, String, Long> {
        var name = UriSecurityValidator.sanitizeDisplayName(uri.lastPathSegment)
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val nIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nIdx >= 0) {
                        val raw = c.getString(nIdx)
                        if (!raw.isNullOrBlank()) name = UriSecurityValidator.sanitizeDisplayName(raw)
                    }
                    if (sIdx >= 0) size = c.getLong(sIdx).coerceAtLeast(0L)
                }
            }
        }
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?: "application/octet-stream"
        return Triple(name, mime, size)
    }

    private fun resolveLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val priority = when {
                    intf.name.startsWith("wlan") -> 1
                    intf.name.startsWith("ap") || intf.name.startsWith("swlan") -> 2
                    else -> 3
                }
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        candidates += priority to (addr.hostAddress ?: continue)
                    }
                }
            }
            candidates.minByOrNull { it.first }?.second
        }.getOrNull()
    }

    private fun generateQrBitmap(payload: String, sizePx: Int): Bitmap? {
        return runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    pixels[y * sizePx + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
            }
        }.getOrNull()
    }

    private fun generateSixDigitPin(): String {
        val rnd = SecureRandom().nextInt(900_000) + 100_000
        return rnd.toString()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    fun release() {
        stopHosting()
        stopDiscovery()
    }

    companion object {
        private const val SERVICE_TYPE = "_firstplay._tcp."
    }
}
