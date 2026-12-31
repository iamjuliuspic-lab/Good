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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean

class NearbyShareEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val nsdManager: NsdManager? =
        runCatching { context.getSystemService(Context.NSD_SERVICE) as? NsdManager }.getOrNull()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var udpResponderJob: Job? = null
    private var discoveryJob: Job? = null
    private var transferJob: Job? = null
    private val transferCancelled = AtomicBoolean(false)

    private var regListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var activeServiceInfoCallbacks: MutableList<Any> = mutableListOf()

    private val pendingResolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val isResolvingNsd = AtomicBoolean(false)
    private var onIncomingMediaCallback: (suspend (List<Uri>) -> Unit)? = null

    private val receivedIndexFile: File by lazy {
        File(File(context.filesDir, "share").apply { mkdirs() }, "received_index.json")
    }
    private val persistLock = Any()

    private val _state = MutableStateFlow(ShareSessionState())
    val state: StateFlow<ShareSessionState> = _state.asStateFlow()

    init {
        scope.launch {
            val loaded = loadPersistedReceivedFiles()
            if (loaded.isNotEmpty()) {
                _state.update { s ->
                    val merged = (s.receivedFiles + loaded).distinctBy { it.uriString }
                    s.copy(receivedFiles = merged)
                }
            }
        }
    }

    fun addFilesFromUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val current = _state.value.selectedFiles.toMutableList()
            val existingUris = current.mapTo(HashSet()) { it.uriString }
            var addedCount = 0
            var rejectedCount = 0
            for (uri in uris) {
                if (!UriSecurityValidator.isSafeContentUri(uri)) {
                    rejectedCount++
                    continue
                }
                val key = uri.toString()
                if (key in existingUris) {
                    addedCount++
                    continue
                }
                val meta = resolveUriMetadata(uri)
                current += ShareableFileItem(
                    index = current.size,
                    name = meta.first,
                    mimeType = meta.second,
                    sizeBytes = meta.third,
                    uriString = key
                )
                existingUris += key
                addedCount++
            }
            val reindexed = current.mapIndexed { idx, item -> item.copy(index = idx) }
            val errorMsg = if (addedCount == 0 && rejectedCount > 0) {
                context.getString(com.example.R.string.share_no_files_added)
            } else null
            _state.update {
                it.copy(
                    selectedFiles = reindexed,
                    hostingForReceiveOnly = false,
                    sendError = errorMsg
                )
            }
        }
    }

    fun removeReceivedFile(uriString: String) {
        var snapshot: List<ShareableFileItem> = emptyList()
        _state.update { s ->
            val updated = s.receivedFiles
                .filterNot { it.uriString == uriString }
                .mapIndexed { idx, item -> item.copy(index = idx) }
            snapshot = updated
            s.copy(receivedFiles = updated)
        }
        scope.launch { persistReceivedFiles(snapshot) }
    }

    fun clearReceivedFiles() {
        _state.update { it.copy(receivedFiles = emptyList()) }
        scope.launch { persistReceivedFiles(emptyList()) }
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
        _state.update { it.copy(selectedFiles = emptyList(), sendError = null, sendStatusText = "") }
    }

    fun selectHostIp(ip: String) {
        val current = _state.value
        if (!current.isHosting || ip !in current.availableHostIps || ip == current.hostIp) return
        val port = current.hostPort
        val pin = current.pinCode
        val portalUrl = buildPortalUrl(ip, port, pin)
        val qrBmp = generateQrBitmap(portalUrl, 512)
        _state.update {
            it.copy(
                hostIp = ip,
                qrPayload = portalUrl,
                webPortalUrl = portalUrl,
                qrBitmap = qrBmp,
                sendStatusText = "Ready on $ip:$port"
            )
        }
    }

    fun startHosting(
        allowEmptySelection: Boolean = false,
        preferredPort: Int = 0,
        fixedPin: String? = null,
        hostIpOverride: String? = null,
        onMediaReceived: (suspend (List<Uri>) -> Unit)? = null
    ) {
        val files = _state.value.selectedFiles
        if (files.isEmpty() && !allowEmptySelection) {
            _state.update { it.copy(sendError = "Select at least one file to share") }
            return
        }
        stopHosting()
        onIncomingMediaCallback = onMediaReceived

        scope.launch {
            runCatching {
                val allIps = if (!hostIpOverride.isNullOrBlank()) {
                    listOf(hostIpOverride)
                } else {
                    resolveAllLocalIpv4Addresses()
                }
                val primaryIp = allIps.firstOrNull()
                    ?: throw IllegalStateException("Connect to Wi-Fi or enable Mobile Hotspot to share files")

                val socket = ServerSocket(preferredPort).apply {
                    reuseAddress = true
                    receiveBufferSize = BUFFER_SIZE
                }
                val port = socket.localPort
                val pin = fixedPin?.takeIf { it.isNotBlank() } ?: generateSixDigitPin()
                val deviceLabel = sanitizeDeviceLabel(Build.MODEL)
                val portalUrl = buildPortalUrl(primaryIp, port, pin)
                val qrBmp = generateQrBitmap(portalUrl, 512)

                serverSocket = socket
                _state.update {
                    it.copy(
                        isHosting = true,
                        hostingForReceiveOnly = files.isEmpty(),
                        hostIp = primaryIp,
                        availableHostIps = allIps,
                        hostPort = port,
                        pinCode = pin,
                        qrPayload = portalUrl,
                        webPortalUrl = portalUrl,
                        qrBitmap = qrBmp,
                        sendStatusText = "Ready on $primaryIp:$port",
                        sendError = null
                    )
                }

                registerNsdService(deviceLabel, port)
                startUdpBeaconResponder(deviceLabel, port)

                serverJob = scope.launch {
                    while (isActive && !socket.isClosed) {
                        val client = runCatching { socket.accept() }.getOrNull() ?: break
                        launch { handleClientSocket(client, pin, deviceLabel) }
                    }
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        isHosting = false,
                        hostingForReceiveOnly = false,
                        sendError = err.message ?: "Unable to start local share server"
                    )
                }
            }
        }
    }

    fun stopHosting() {
        serverJob?.cancel()
        serverJob = null
        udpResponderJob?.cancel()
        udpResponderJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        regListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        regListener = null
        onIncomingMediaCallback = null
        _state.update {
            it.copy(
                isHosting = false,
                hostingForReceiveOnly = false,
                hostIp = "",
                availableHostIps = emptyList(),
                hostPort = 0,
                pinCode = "",
                qrPayload = "",
                webPortalUrl = "",
                qrBitmap = null,
                sendStatusText = ""
            )
        }
    }

    fun startDiscovery() {
        stopDiscovery()
        _state.update { it.copy(isDiscovering = true, receiveError = null, discoveryNotice = null) }

        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("FirstPlayShareLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }

        startNsdDiscovery()
        startUdpDiscoveryLoop()
    }

    fun refreshDiscovery() {
        startDiscovery()
    }

    fun stopDiscovery() {
        discoveryJob?.cancel()
        discoveryJob = null
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
        pendingResolveQueue.clear()
        isResolvingNsd.set(false)
        unregisterServiceInfoCallbacks()
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
        _state.update { it.copy(isDiscovering = false) }
    }

    fun cancelTransfer() {
        transferCancelled.set(true)
        transferJob?.cancel()
        transferJob = null
        _state.update {
            it.copy(
                isTransferring = false,
                transferSpeedBytesPerSec = 0L,
                transferStatusText = "Transfer canceled",
                receiveError = null
            )
        }
    }

    fun connectAndReceiveFromQrPayload(
        payload: String,
        onMediaReceived: suspend (List<Uri>) -> Unit
    ) {
        val target = ShareNetworkUtils.parseShareTarget(payload)
        if (target == null) {
            _state.update { it.copy(receiveError = "Invalid FirstPlay QR code or unsupported host address") }
            return
        }
        if (target.pin.isBlank()) {
            _state.update { it.copy(receiveError = "QR code has no PIN — enter the 6-digit PIN manually for ${target.host}:${target.port}") }
            return
        }
        receiveFromPeer(target.host, target.port, target.pin, onMediaReceived)
    }

    fun receiveFromPeer(
        hostIp: String,
        port: Int,
        pin: String,
        onMediaReceived: suspend (List<Uri>) -> Unit
    ) {
        val cleanHost = ShareNetworkUtils.normalizeHost(hostIp)
        val cleanPin = pin.trim()
        if (cleanHost.isBlank() || port !in 1..65535 || cleanPin.isBlank()) {
            _state.update { it.copy(receiveError = "Enter a valid local IP, port, and 6-digit PIN") }
            return
        }
        if (!ShareNetworkUtils.isAllowedLocalPeerHost(cleanHost)) {
            _state.update { it.copy(receiveError = "Blocked non-local host: $cleanHost") }
            return
        }

        transferJob?.cancel()
        transferCancelled.set(false)
        transferJob = scope.launch {
            _state.update {
                it.copy(
                    isTransferring = true,
                    transferProgress = 0f,
                    transferSpeedBytesPerSec = 0L,
                    transferredBytes = 0L,
                    totalBytes = 0L,
                    currentFileName = "",
                    currentFileIndex = 0,
                    totalFileCount = 0,
                    transferStatusText = "Connecting to $cleanHost:$port…",
                    receiveError = null
                )
            }
            try {
                val encodedPin = URLEncoder.encode(cleanPin, "UTF-8")
                val (code, manifestJson) = LocalHttpSocketClient.getText(
                    host = cleanHost,
                    port = port,
                    pathAndQuery = "/manifest?pin=$encodedPin"
                )
                if (code == 403 || code == 401) {
                    throw IllegalStateException("Pairing denied — check the 6-digit PIN and try again")
                }
                if (code != 200) {
                    throw IllegalStateException("Sender error (HTTP $code)")
                }

                val items = json.decodeFromString<List<ShareManifestItem>>(manifestJson)
                if (items.isEmpty()) {
                    throw IllegalStateException("Sender has no files selected to download")
                }

                val savedMediaUris = mutableListOf<Uri>()
                val newlyReceived = mutableListOf<ShareableFileItem>()
                val totalBytesAll = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }.coerceAtLeast(1L)
                var cumulativeBytes = 0L
                val transferStartNs = System.nanoTime()
                var lastUiUpdateNs = 0L

                _state.update {
                    it.copy(
                        totalBytes = totalBytesAll,
                        totalFileCount = items.size
                    )
                }

                for ((indexPos, item) in items.withIndex()) {
                    if (transferCancelled.get() || !isActive) throw CancellationException("Transfer canceled")
                    val cleanName = UriSecurityValidator.sanitizeDisplayName(item.name)
                    _state.update {
                        it.copy(
                            currentFileName = cleanName,
                            currentFileIndex = indexPos + 1,
                            transferStatusText = "Receiving (${indexPos + 1}/${items.size}) $cleanName…"
                        )
                    }

                    val target = openSaveTarget(cleanName, item.mimeType)
                    val savedUri = try {
                        val (dlStatus, bytesRead) = target.outputStream.use { os ->
                            LocalHttpSocketClient.downloadToStream(
                                host = cleanHost,
                                port = port,
                                pathAndQuery = "/file/${item.index}?pin=$encodedPin",
                                output = os,
                                isCancelled = { transferCancelled.get() || !isActive },
                                onProgress = { delta, _ ->
                                    cumulativeBytes += delta
                                    val nowNs = System.nanoTime()
                                    if (nowNs - lastUiUpdateNs >= 160_000_000L) {
                                        lastUiUpdateNs = nowNs
                                        val elapsedSec = ((nowNs - transferStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                        val speed = (cumulativeBytes / elapsedSec).toLong()
                                        val frac = (cumulativeBytes.toFloat() / totalBytesAll.toFloat()).coerceIn(0f, 1f)
                                        _state.update { s ->
                                            s.copy(
                                                transferredBytes = cumulativeBytes,
                                                transferProgress = frac,
                                                transferSpeedBytesPerSec = speed
                                            )
                                        }
                                    }
                                }
                            )
                        }
                        if (dlStatus != 200) {
                            throw IllegalStateException("Failed downloading $cleanName (HTTP $dlStatus)")
                        }
                        target.commit(bytesRead)
                    } catch (t: Throwable) {
                        target.abort()
                        throw t
                    }

                    val actualSize = item.sizeBytes.takeIf { it > 0L } ?: target.writtenBytes
                    val receivedItem = ShareableFileItem(
                        index = newlyReceived.size,
                        name = cleanName,
                        mimeType = item.mimeType,
                        sizeBytes = actualSize,
                        uriString = savedUri.toString()
                    )
                    newlyReceived += receivedItem
                    if (UriSecurityValidator.isSupportedMediaUri(context, savedUri)) {
                        savedMediaUris += savedUri
                    }
                }

                if (savedMediaUris.isNotEmpty()) {
                    onMediaReceived(savedMediaUris)
                }
                val totalElapsedSec = ((System.nanoTime() - transferStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                val finalSpeed = (cumulativeBytes / totalElapsedSec).toLong()
                val speedText = ShareNetworkUtils.formatSpeed(finalSpeed)
                val doneMsg = if (speedText.isNotEmpty()) {
                    "Received ${newlyReceived.size} file(s) ($speedText)"
                } else {
                    "Received ${newlyReceived.size} file(s) safely!"
                }

                var updatedReceivedSnapshot: List<ShareableFileItem> = emptyList()
                _state.update { s ->
                    val merged = (newlyReceived + s.receivedFiles)
                        .distinctBy { it.uriString }
                        .take(100)
                        .mapIndexed { idx, item -> item.copy(index = idx) }
                    updatedReceivedSnapshot = merged
                    s.copy(
                        isTransferring = false,
                        transferProgress = 1f,
                        transferredBytes = totalBytesAll,
                        transferSpeedBytesPerSec = finalSpeed,
                        transferStatusText = doneMsg,
                        receivedFiles = merged,
                        receiveError = null
                    )
                }
                persistReceivedFiles(updatedReceivedSnapshot)
            } catch (_: CancellationException) {
                _state.update {
                    it.copy(
                        isTransferring = false,
                        transferSpeedBytesPerSec = 0L,
                        transferStatusText = "Transfer canceled",
                        receiveError = null
                    )
                }
            } catch (err: Throwable) {
                _state.update {
                    it.copy(
                        isTransferring = false,
                        transferSpeedBytesPerSec = 0L,
                        transferStatusText = "",
                        receiveError = err.message ?: "Connection failed"
                    )
                }
            }
        }
    }

    private fun handleClientSocket(client: Socket, expectedPin: String, deviceLabel: String) {
        client.use { socket ->
            var headersSent = false
            runCatching {
                socket.tcpNoDelay = true
                socket.soTimeout = 45_000
                socket.sendBufferSize = BUFFER_SIZE
                socket.receiveBufferSize = BUFFER_SIZE

                val rawIn = socket.getInputStream()
                val req = readHttpRequestHeaders(rawIn) ?: return
                val out = BufferedOutputStream(socket.getOutputStream(), BUFFER_SIZE)

                val queryParams = parseQueryParams(req.query)
                val headerPin = req.headers["x-firstplay-pin"].orEmpty()
                val cookiePin = parseCookieValue(req.headers["cookie"], "fp_pin").orEmpty()
                val suppliedPin = queryParams["pin"]
                    ?.takeIf { it.isNotBlank() }
                    ?: headerPin.takeIf { it.isNotBlank() }
                    ?: cookiePin
                val pinValid = suppliedPin.isNotBlank() && constantTimeEquals(suppliedPin, expectedPin)

                if (req.path == "/" || req.path == "/index.html") {
                    headersSent = true
                    if (!pinValid) {
                        val html = LocalWebPortal.renderPinPromptHtml(
                            deviceName = deviceLabel,
                            invalidPin = suppliedPin.isNotBlank()
                        )
                        writeHtmlResponse(out, 200, "OK", html)
                    } else {
                        val html = LocalWebPortal.renderPortalHtml(
                            deviceName = deviceLabel,
                            pin = expectedPin,
                            files = _state.value.selectedFiles
                        )
                        val cookie = "fp_pin=${URLEncoder.encode(expectedPin, "UTF-8")}; Path=/; SameSite=Lax"
                        writeHtmlResponse(out, 200, "OK", html, extraHeader = "Set-Cookie: $cookie\r\n")
                    }
                    return
                }

                if (!pinValid) {
                    headersSent = true
                    writeTextError(out, 403, "Forbidden", "Invalid or missing 6-digit PIN")
                    return
                }

                val files = _state.value.selectedFiles
                when {
                    req.path == "/manifest" -> {
                        headersSent = true
                        val manifest = files.map {
                            ShareManifestItem(it.index, it.name, it.mimeType, it.sizeBytes)
                        }
                        val body = json.encodeToString(manifest).toByteArray(Charsets.UTF_8)
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/json; charset=utf-8\r\n")
                            append("Cache-Control: no-store\r\n")
                            append("Content-Length: ").append(body.size).append("\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        out.write(headers.toByteArray(Charsets.US_ASCII))
                        out.write(body)
                        out.flush()
                    }

                    req.path.startsWith("/file/") -> {
                        val idx = req.path.removePrefix("/file/").toIntOrNull()
                        val item = idx?.let { files.getOrNull(it) }
                        if (item == null) {
                            headersSent = true
                            writeTextError(out, 404, "Not Found", "File not found")
                            return
                        }
                        headersSent = true
                        serveSingleFile(
                            uri = Uri.parse(item.uriString),
                            item = item,
                            rangeHeader = req.headers["range"],
                            isHeadOnly = req.method.equals("HEAD", ignoreCase = true),
                            out = out
                        )
                    }

                    req.path == "/upload" && req.method.equals("POST", ignoreCase = true) -> {
                        if (req.headers["expect"]?.contains("100-continue", ignoreCase = true) == true) {
                            out.write("HTTP/1.1 100 Continue\r\n\r\n".toByteArray(Charsets.US_ASCII))
                            out.flush()
                        }
                        headersSent = true
                        handleIncomingUpload(req, rawIn, expectedPin, out)
                    }

                    else -> {
                        headersSent = true
                        writeTextError(out, 404, "Not Found", "Endpoint not found")
                    }
                }
            }.onFailure { err ->
                if (!headersSent) {
                    runCatching {
                        val out = BufferedOutputStream(socket.getOutputStream())
                        writeTextError(out, 500, "Internal Server Error", err.message ?: "Server error")
                    }
                }
            }
        }
    }

    private fun serveSingleFile(
        uri: Uri,
        item: ShareableFileItem,
        rangeHeader: String?,
        isHeadOnly: Boolean,
        out: BufferedOutputStream
    ) {
        val totalSize = resolveFileSize(uri, item.sizeBytes)
        val asciiName = ShareNetworkUtils.sanitizeAsciiFilename(item.name)
        val rfc5987Name = URLEncoder.encode(item.name, "UTF-8").replace("+", "%20")
        val contentDisposition = "attachment; filename=\"$asciiName\"; filename*=UTF-8''$rfc5987Name"

        val parsedRange = if (totalSize > 0L) parseByteRange(rangeHeader, totalSize) else null
        val startOffset = parsedRange?.first ?: 0L
        val endOffset = parsedRange?.second ?: (totalSize - 1L)
        val contentLength = if (totalSize >= 0L) (endOffset - startOffset + 1L).coerceAtLeast(0L) else -1L

        val statusLine = if (parsedRange != null) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
        val headers = buildString {
            append(statusLine).append("\r\n")
            append("Content-Type: ").append(item.mimeType.ifBlank { "application/octet-stream" }).append("\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (parsedRange != null && totalSize > 0L) {
                append("Content-Range: bytes $startOffset-$endOffset/$totalSize\r\n")
            }
            if (contentLength >= 0L) {
                append("Content-Length: ").append(contentLength).append("\r\n")
            }
            append("Content-Disposition: ").append(contentDisposition).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
        if (isHeadOnly) {
            out.flush()
            return
        }

        var sentBytes = 0L
        val startNs = System.nanoTime()
        context.contentResolver.openInputStream(uri)?.use { input ->
            if (startOffset > 0L) {
                skipExactly(input, startOffset)
            }
            val buf = ByteArray(BUFFER_SIZE)
            var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
            while (remaining > 0L) {
                val maxRead = minOf(buf.size.toLong(), remaining).toInt()
                val r = input.read(buf, 0, maxRead)
                if (r == -1) break
                out.write(buf, 0, r)
                sentBytes += r
                if (contentLength >= 0L) remaining -= r
            }
        } ?: throw IOException("Unable to read source file ${item.name}")
        out.flush()

        val sec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.05)
        val speed = ShareNetworkUtils.formatSpeed((sentBytes / sec).toLong())
        _state.update {
            it.copy(sendStatusText = "Sent ${item.name}" + if (speed.isNotEmpty()) " ($speed)" else "")
        }
    }

    private fun handleIncomingUpload(
        req: ParsedHttpRequest,
        rawIn: InputStream,
        pin: String,
        out: BufferedOutputStream
    ) {
        val contentType = req.headers["content-type"].orEmpty()
        val contentLength = req.headers["content-length"]?.toLongOrNull() ?: -1L
        val createdTargets = mutableListOf<ShareableFileItem>()
        val createdMediaUris = mutableListOf<Uri>()

        val boundary = extractMultipartBoundary(contentType)
        if (!boundary.isNullOrBlank()) {
            var currentOpenTarget: SaveTarget? = null
            LocalWebPortal.streamMultipartUploads(
                rawInput = rawIn,
                contentLength = contentLength,
                boundary = boundary,
                onOpenPartTarget = { fileName, mimeType ->
                    _state.update { it.copy(sendStatusText = "Receiving upload: $fileName…") }
                    val target = openSaveTarget(fileName, mimeType)
                    currentOpenTarget = target
                    target.outputStream to { bytesWritten ->
                        val savedUri = target.commit(bytesWritten)
                        createdTargets += ShareableFileItem(
                            index = createdTargets.size,
                            name = fileName,
                            mimeType = mimeType,
                            sizeBytes = bytesWritten,
                            uriString = savedUri.toString()
                        )
                        if (UriSecurityValidator.isSupportedMediaUri(context, savedUri)) {
                            createdMediaUris += savedUri
                        }
                        currentOpenTarget = null
                    }
                },
                onCleanupFailedPart = {
                    currentOpenTarget?.abort()
                    currentOpenTarget = null
                }
            )
        } else {
            // Raw binary upload (e.g., curl or custom client)
            val queryParams = parseQueryParams(req.query)
            val cleanName = UriSecurityValidator.sanitizeDisplayName(queryParams["name"] ?: "uploaded_file")
            val target = openSaveTarget(cleanName, contentType.ifBlank { "application/octet-stream" })
            try {
                var written = 0L
                val buf = ByteArray(BUFFER_SIZE)
                var remaining = if (contentLength >= 0L) contentLength else Long.MAX_VALUE
                target.outputStream.use { os ->
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val r = rawIn.read(buf, 0, toRead)
                        if (r == -1) break
                        os.write(buf, 0, r)
                        written += r
                        if (contentLength >= 0L) remaining -= r
                    }
                    os.flush()
                }
                val savedUri = target.commit(written)
                createdTargets += ShareableFileItem(
                    index = 0,
                    name = cleanName,
                    mimeType = contentType.ifBlank { "application/octet-stream" },
                    sizeBytes = written,
                    uriString = savedUri.toString()
                )
                if (UriSecurityValidator.isSupportedMediaUri(context, savedUri)) {
                    createdMediaUris += savedUri
                }
            } catch (t: Throwable) {
                target.abort()
                throw t
            }
        }

        if (createdMediaUris.isNotEmpty()) {
            val cb = onIncomingMediaCallback
            if (cb != null) {
                scope.launch { runCatching { cb(createdMediaUris) } }
            }
        }
        if (createdTargets.isNotEmpty()) {
            var updatedReceivedSnapshot: List<ShareableFileItem> = emptyList()
            _state.update { s ->
                val merged = (createdTargets + s.receivedFiles)
                    .distinctBy { it.uriString }
                    .take(100)
                    .mapIndexed { idx, item -> item.copy(index = idx) }
                updatedReceivedSnapshot = merged
                s.copy(
                    receivedFiles = merged,
                    sendStatusText = "Received ${createdTargets.size} file(s) from browser"
                )
            }
            scope.launch { persistReceivedFiles(updatedReceivedSnapshot) }
        }
        val html = LocalWebPortal.renderUploadSuccessHtml(createdTargets.size, pin)
        writeHtmlResponse(out, 200, "OK", html)
    }

    private fun startNsdDiscovery() {
        val manager = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceType != SERVICE_TYPE && !service.serviceType.contains("_firstplay._tcp")) return
                if (Build.VERSION.SDK_INT >= 34) {
                    registerNsdServiceInfoCallbackV34(manager, service)
                } else {
                    pendingResolveQueue.offer(service)
                    drainNextNsdResolve(manager)
                }
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                _state.update { s ->
                    s.copy(discoveredPeers = s.discoveredPeers.filterNot { it.serviceName == service.serviceName })
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _state.update { s ->
                    if (s.discoveredPeers.isEmpty()) {
                        s.copy(discoveryNotice = "Local auto-discovery unavailable (code $errorCode). Use QR scan or manual IP & PIN.")
                    } else s
                }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _state.update { s ->
                if (s.discoveredPeers.isEmpty()) {
                    s.copy(discoveryNotice = "Local auto-discovery unavailable. Use QR scan or manual IP & PIN.")
                } else s
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun drainNextNsdResolve(manager: NsdManager) {
        if (!isResolvingNsd.compareAndSet(false, true)) return
        val next = pendingResolveQueue.poll()
        if (next == null) {
            isResolvingNsd.set(false)
            return
        }
        runCatching {
            manager.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    isResolvingNsd.set(false)
                    drainNextNsdResolve(manager)
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    val hostAddr = pickBestResolvedIp(resolved)
                    if (hostAddr != null) {
                        upsertDiscoveredPeer(
                            DiscoveredPeer(
                                serviceName = resolved.serviceName,
                                host = hostAddr,
                                port = resolved.port
                            )
                        )
                    }
                    isResolvingNsd.set(false)
                    drainNextNsdResolve(manager)
                }
            })
        }.onFailure {
            isResolvingNsd.set(false)
            drainNextNsdResolve(manager)
        }
    }

    private fun registerNsdServiceInfoCallbackV34(manager: NsdManager, service: NsdServiceInfo) {
        if (Build.VERSION.SDK_INT < 34) return
        val executor = Executor { cmd -> scope.launch { cmd.run() } }
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}
            override fun onServiceUpdated(info: NsdServiceInfo) {
                val ipv4 = info.hostAddresses
                    .filterIsInstance<Inet4Address>()
                    .firstOrNull { !it.isLoopbackAddress }
                    ?.hostAddress
                val fallback = ipv4 ?: info.hostAddresses.firstOrNull { !it.isLoopbackAddress }?.hostAddress
                val cleanHost = fallback?.let { ShareNetworkUtils.normalizeHost(it) } ?: return
                upsertDiscoveredPeer(
                    DiscoveredPeer(
                        serviceName = info.serviceName,
                        host = cleanHost,
                        port = info.port
                    )
                )
            }

            override fun onServiceLost() {
                _state.update { s ->
                    s.copy(discoveredPeers = s.discoveredPeers.filterNot { it.serviceName == service.serviceName })
                }
            }

            override fun onServiceInfoCallbackUnregistered() {}
        }
        runCatching {
            manager.registerServiceInfoCallback(service, executor, callback)
            activeServiceInfoCallbacks.add(callback)
        }
    }

    private fun unregisterServiceInfoCallbacks() {
        if (Build.VERSION.SDK_INT >= 34) {
            val manager = nsdManager
            for (cb in activeServiceInfoCallbacks) {
                runCatching {
                    manager?.unregisterServiceInfoCallback(cb as NsdManager.ServiceInfoCallback)
                }
            }
        }
        activeServiceInfoCallbacks.clear()
    }

    @Suppress("DEPRECATION")
    private fun pickBestResolvedIp(resolved: NsdServiceInfo): String? {
        val raw = resolved.host ?: return null
        if (raw is Inet4Address && !raw.isLoopbackAddress) {
            return raw.hostAddress
        }
        val clean = ShareNetworkUtils.normalizeHost(raw.hostAddress.orEmpty())
        if (ShareNetworkUtils.isIpv4Literal(clean)) return clean
        return clean.takeIf { ShareNetworkUtils.isAllowedLocalPeerHost(it) }
    }

    private fun startUdpBeaconResponder(deviceLabel: String, httpPort: Int) {
        udpResponderJob?.cancel()
        udpResponderJob = scope.launch {
            runCatching {
                DatagramSocket(null).use { sock ->
                    sock.reuseAddress = true
                    sock.broadcast = true
                    sock.soTimeout = 1600
                    sock.bind(InetSocketAddress(UDP_DISCOVERY_PORT))

                    val recvBuf = ByteArray(1024)
                    var lastBroadcastMs = 0L
                    while (isActive && _state.value.isHosting) {
                        val packet = DatagramPacket(recvBuf, recvBuf.size)
                        val receivedProbe = runCatching {
                            sock.receive(packet)
                            String(packet.data, 0, packet.length, Charsets.UTF_8)
                        }.getOrNull()

                        val current = _state.value
                        val beaconJson = json.encodeToString(
                            UdpPeerBeacon(
                                name = "FirstPlay-$deviceLabel",
                                ip = current.hostIp,
                                port = httpPort,
                                fileCount = current.selectedFiles.size,
                                totalBytes = current.selectedFiles.sumOf { it.sizeBytes }
                            )
                        ).toByteArray(Charsets.UTF_8)

                        if (receivedProbe == UDP_PROBE_MAGIC && packet.address != null) {
                            runCatching {
                                sock.send(DatagramPacket(beaconJson, beaconJson.size, packet.address, packet.port))
                            }
                        }

                        val now = System.currentTimeMillis()
                        if (now - lastBroadcastMs >= 1800L) {
                            lastBroadcastMs = now
                            for (bAddr in resolveSubnetBroadcastAddresses()) {
                                runCatching {
                                    sock.send(DatagramPacket(beaconJson, beaconJson.size, bAddr, UDP_DISCOVERY_PORT))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun startUdpDiscoveryLoop() {
        discoveryJob?.cancel()
        discoveryJob = scope.launch {
            runCatching {
                DatagramSocket().use { sock ->
                    sock.broadcast = true
                    sock.soTimeout = 700
                    val probeBytes = UDP_PROBE_MAGIC.toByteArray(Charsets.UTF_8)
                    val recvBuf = ByteArray(2048)
                    var lastProbeMs = 0L

                    while (isActive && _state.value.isDiscovering) {
                        val now = System.currentTimeMillis()
                        if (now - lastProbeMs >= 1600L) {
                            lastProbeMs = now
                            val targets = linkedSetOf<InetAddress>()
                            targets.addAll(resolveSubnetBroadcastAddresses())
                            targets.addAll(resolveHotspotGatewayCandidates())
                            for (addr in targets) {
                                runCatching {
                                    sock.send(DatagramPacket(probeBytes, probeBytes.size, addr, UDP_DISCOVERY_PORT))
                                }
                            }
                        }

                        val replyPacket = DatagramPacket(recvBuf, recvBuf.size)
                        val raw = runCatching {
                            sock.receive(replyPacket)
                            String(replyPacket.data, 0, replyPacket.length, Charsets.UTF_8)
                        }.getOrNull()

                        if (raw != null && raw.startsWith("{")) {
                            val beacon = runCatching { json.decodeFromString<UdpPeerBeacon>(raw) }.getOrNull()
                            val senderIp = ShareNetworkUtils.normalizeHost(
                                beacon?.ip?.takeIf { it.isNotBlank() }
                                    ?: replyPacket.address?.hostAddress.orEmpty()
                            )
                            if (beacon != null && beacon.port in 1..65535 && ShareNetworkUtils.isAllowedLocalPeerHost(senderIp)) {
                                upsertDiscoveredPeer(
                                    DiscoveredPeer(
                                        serviceName = beacon.name,
                                        host = senderIp,
                                        port = beacon.port,
                                        fileCount = beacon.fileCount,
                                        totalBytes = beacon.totalBytes
                                    )
                                )
                            }
                        } else {
                            delay(250L)
                        }
                    }
                }
            }
        }
    }

    private fun upsertDiscoveredPeer(peer: DiscoveredPeer) {
        val selfState = _state.value
        if (selfState.isHosting && peer.port == selfState.hostPort && peer.host in selfState.availableHostIps) {
            return
        }
        _state.update { s ->
            val updated = s.discoveredPeers
                .filterNot { it.host == peer.host && it.port == peer.port } + peer
            s.copy(discoveredPeers = updated)
        }
    }

    private fun openSaveTarget(cleanName: String, mimeType: String): SaveTarget {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/FirstPlay")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val insertedUri = runCatching { resolver.insert(collection, values) }.getOrNull()
            val mediaOut = if (insertedUri != null) {
                runCatching { resolver.openOutputStream(insertedUri) }.getOrNull()
            } else null

            if (insertedUri != null && mediaOut != null) {
                val buffered = BufferedOutputStream(mediaOut, BUFFER_SIZE)
                return object : SaveTarget {
                    override val outputStream: OutputStream = buffered
                    override var writtenBytes: Long = 0L
                        private set

                    override fun commit(bytesCount: Long): Uri {
                        writtenBytes = bytesCount
                        val doneValues = ContentValues().apply {
                            put(MediaStore.MediaColumns.IS_PENDING, 0)
                        }
                        runCatching { resolver.update(insertedUri, doneValues, null, null) }
                        return insertedUri
                    }

                    override fun abort() {
                        runCatching { resolver.delete(insertedUri, null, null) }
                    }
                }
            } else if (insertedUri != null) {
                runCatching { resolver.delete(insertedUri, null, null) }
            }
        }

        val recvDir = File(context.filesDir, "received").apply { mkdirs() }
        val uniqueFile = resolveUniqueFile(recvDir, cleanName)
        if (!uniqueFile.canonicalPath.startsWith(recvDir.canonicalPath + File.separator)) {
            throw SecurityException("Unsafe target path")
        }
        val buffered = BufferedOutputStream(FileOutputStream(uniqueFile), BUFFER_SIZE)
        return object : SaveTarget {
            override val outputStream: OutputStream = buffered
            override var writtenBytes: Long = 0L
                private set

            override fun commit(bytesCount: Long): Uri {
                writtenBytes = bytesCount
                return SecureFileShareHelper.getFileProviderUri(context, uniqueFile)
            }

            override fun abort() {
                runCatching { uniqueFile.delete() }
            }
        }
    }

    private fun resolveUniqueFile(dir: File, cleanName: String): File {
        val base = cleanName.substringBeforeLast('.', cleanName)
        val ext = cleanName.substringAfterLast('.', "").takeIf { cleanName.contains('.') && it.isNotBlank() }
        var candidate = File(dir, cleanName).canonicalFile
        var counter = 1
        while (candidate.exists()) {
            val nextName = if (ext != null) "$base ($counter).$ext" else "$base ($counter)"
            candidate = File(dir, nextName).canonicalFile
            counter++
        }
        return candidate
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
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                _state.update { s ->
                    if (s.isHosting && s.sendStatusText.startsWith("Ready on")) {
                        s.copy(sendStatusText = "${s.sendStatusText} • QR & manual IP ready")
                    } else s
                }
            }
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        regListener = listener
        runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
    }

    private fun persistReceivedFiles(items: List<ShareableFileItem>) {
        synchronized(persistLock) {
            runCatching {
                val normalized = items.take(100)
                receivedIndexFile.writeText(json.encodeToString(normalized))
            }
        }
    }

    private fun loadPersistedReceivedFiles(): List<ShareableFileItem> {
        return runCatching {
            if (!receivedIndexFile.exists()) return emptyList()
            val decoded = json.decodeFromString<List<ShareableFileItem>>(receivedIndexFile.readText())
            decoded.filter { item ->
                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: return@filter false
                UriSecurityValidator.isSafeContentUri(uri)
            }.mapIndexed { idx, item -> item.copy(index = idx) }
        }.getOrDefault(emptyList())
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
                    if (sIdx >= 0 && !c.isNull(sIdx)) {
                        size = c.getLong(sIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        if (size <= 0L) {
            size = resolveFileSize(uri, 0L).coerceAtLeast(0L)
        }
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            ?: "application/octet-stream"
        return Triple(name, mime, size)
    }

    private fun resolveFileSize(uri: Uri, hintSize: Long): Long {
        if (hintSize > 0L) return hintSize
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull()?.takeIf { it >= 0L } ?: -1L
    }

    private fun resolveAllLocalIpv4Addresses(): List<String> {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            val candidates = mutableListOf<Pair<Int, String>>()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val n = intf.name.lowercase(Locale.US)
                if (n.startsWith("tun") || n.startsWith("tap") || n.startsWith("ppp") ||
                    n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("dummy")
                ) {
                    continue
                }
                val priority = when {
                    n.startsWith("wlan") -> 1
                    n.startsWith("ap") || n.startsWith("swlan") || n.startsWith("softap") -> 2
                    n.startsWith("p2p") -> 3
                    n.startsWith("rndis") || n.startsWith("eth") -> 4
                    else -> 5
                }
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress && (addr.isSiteLocalAddress || addr.isLinkLocalAddress)) {
                        val ip = addr.hostAddress ?: continue
                        candidates += priority to ip
                    }
                }
            }
            candidates.sortedBy { it.first }.map { it.second }.distinct()
        }.getOrDefault(emptyList())
    }

    private fun resolveSubnetBroadcastAddresses(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        runCatching { result += InetAddress.getByName("255.255.255.255") }
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (ifAddr in intf.interfaceAddresses) {
                    if (ifAddr.address is Inet4Address && ifAddr.broadcast != null) {
                        result += ifAddr.broadcast
                    }
                }
            }
        }
        return result.toList()
    }

    private fun resolveHotspotGatewayCandidates(): List<InetAddress> {
        val result = linkedSetOf<InetAddress>()
        @Suppress("DEPRECATION")
        runCatching {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val gw = wifi?.dhcpInfo?.gateway ?: 0
            if (gw != 0) {
                val gwIp = String.format(
                    Locale.US,
                    "%d.%d.%d.%d",
                    gw and 0xff,
                    gw shr 8 and 0xff,
                    gw shr 16 and 0xff,
                    gw shr 24 and 0xff
                )
                if (ShareNetworkUtils.isAllowedLocalPeerHost(gwIp)) {
                    result += InetAddress.getByName(gwIp)
                }
            }
        }
        for (localIp in resolveAllLocalIpv4Addresses()) {
            val prefix = localIp.substringBeforeLast('.', "")
            if (prefix.isNotBlank()) {
                runCatching { result += InetAddress.getByName("$prefix.1") }
            }
        }
        return result.toList()
    }

    private fun buildPortalUrl(ip: String, port: Int, pin: String): String {
        return "http://$ip:$port/?pin=$pin"
    }

    private fun sanitizeDeviceLabel(rawModel: String?): String {
        val clean = rawModel.orEmpty()
            .replace(Regex("[^A-Za-z0-9._ -]"), "")
            .trim()
            .take(18)
        return clean.ifBlank { "Device" }
    }

    private fun writeHtmlResponse(
        out: BufferedOutputStream,
        code: Int,
        reason: String,
        html: String,
        extraHeader: String = ""
    ) {
        val body = html.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Cache-Control: no-store\r\n")
            if (extraHeader.isNotEmpty()) append(extraHeader)
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun writeTextError(out: BufferedOutputStream, code: Int, reason: String, message: String) {
        val body = message.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: text/plain; charset=utf-8\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.US_ASCII))
        out.write(body)
        out.flush()
    }

    private fun readHttpRequestHeaders(inp: InputStream): ParsedHttpRequest? {
        val raw = ByteArrayOutputStream(512)
        var p3 = 0
        var p2 = 0
        var p1 = 0
        while (true) {
            val b = inp.read()
            if (b == -1) return null
            raw.write(b)
            if (raw.size() > 32 * 1024) throw IOException("Request headers too large")
            if (p3 == '\r'.code && p2 == '\n'.code && p1 == '\r'.code && b == '\n'.code) break
            p3 = p2
            p2 = p1
            p1 = b
        }
        val text = raw.toString(Charsets.UTF_8.name())
        val lines = text.split("\r\n").filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        val reqParts = lines.first().split(" ")
        if (reqParts.size < 2) return null
        val method = reqParts[0].trim()
        val fullTarget = reqParts[1].trim()
        val path = fullTarget.substringBefore('?')
        val query = fullTarget.substringAfter('?', "")
        val headers = HashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase(Locale.US)] = line.substring(idx + 1).trim()
            }
        }
        return ParsedHttpRequest(method, path, query, headers)
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = HashMap<String, String>()
        for (kv in query.split('&')) {
            val pair = kv.split('=', limit = 2)
            if (pair.size == 2) {
                val key = runCatching { URLDecoder.decode(pair[0], "UTF-8") }.getOrDefault(pair[0])
                val value = runCatching { URLDecoder.decode(pair[1], "UTF-8") }.getOrDefault(pair[1])
                map[key] = value
            }
        }
        return map
    }

    private fun parseCookieValue(cookieHeader: String?, name: String): String? {
        if (cookieHeader.isNullOrBlank()) return null
        return cookieHeader.split(';')
            .map { it.trim().split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0] == name }
            ?.getOrNull(1)
            ?.let { raw -> runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
    }

    private fun extractMultipartBoundary(contentType: String): String? {
        if (!contentType.contains("multipart/form-data", ignoreCase = true)) return null
        val match = Regex("""boundary\s*=\s*"?([^";\s]+)"?""", RegexOption.IGNORE_CASE).find(contentType)
        return match?.groupValues?.getOrNull(1)
    }

    private fun parseByteRange(rangeHeader: String?, totalSize: Long): Pair<Long, Long>? {
        if (rangeHeader.isNullOrBlank() || totalSize <= 0L) return null
        val m = Regex("""^bytes=(\d*)-(\d*)""", RegexOption.IGNORE_CASE).find(rangeHeader.trim()) ?: return null
        val sStr = m.groupValues[1]
        val eStr = m.groupValues[2]
        if (sStr.isEmpty() && eStr.isEmpty()) return null
        return if (sStr.isEmpty()) {
            val suffix = eStr.toLongOrNull()?.coerceAtMost(totalSize) ?: return null
            (totalSize - suffix).coerceAtLeast(0L) to (totalSize - 1L)
        } else {
            val start = sStr.toLongOrNull()?.coerceIn(0L, totalSize - 1L) ?: return null
            val end = eStr.toLongOrNull()?.coerceIn(start, totalSize - 1L) ?: (totalSize - 1L)
            start to end
        }
    }

    private fun skipExactly(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (r == -1) break
                remaining -= r
            }
        }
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
        cancelTransfer()
        stopHosting()
        stopDiscovery()
    }

    private interface SaveTarget {
        val outputStream: OutputStream
        val writtenBytes: Long
        fun commit(bytesCount: Long): Uri
        fun abort()
    }

    private data class ParsedHttpRequest(
        val method: String,
        val path: String,
        val query: String,
        val headers: Map<String, String>
    )

    companion object {
        private const val SERVICE_TYPE = "_firstplay._tcp."
        private const val BUFFER_SIZE = 256 * 1024
        private const val UDP_DISCOVERY_PORT = 41380
        private const val UDP_PROBE_MAGIC = "FIRSTPLAY_DISCOVER_V1"
    }
}
