package com.example.downloader

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.security.SecureFileShareHelper
import com.example.security.UriSecurityValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
enum class DownloadItemStatus {
    QUEUED,
    DOWNLOADING,
    CONVERTING_AUDIO,
    MUXING_AV,
    COMPLETED,
    FAILED,
    CANCELED
}

@Serializable
data class DownloadFormatOption(
    val id: String,
    val label: String,
    val qualityBadge: String,
    val streamUrl: String,
    val mimeType: String,
    val fileExtension: String,
    val isAudio: Boolean,
    val extractAudioFromVideo: Boolean = false,
    val isHls: Boolean = false,
    val refererUrl: String? = null,
    val estimatedBytes: Long = -1L,
    val pairedAudioStreamUrl: String? = null,
    val pairedAudioMimeType: String? = null,
    val pairedAudioIsHls: Boolean = false,
    val userAgent: String? = null
)

data class LinkInspectionResult(
    val sourceUrl: String,
    val title: String,
    val hostLabel: String,
    val options: List<DownloadFormatOption>,
    val needsInteractiveDetector: Boolean = false,
    val warningMessage: String? = null
)

@Serializable
data class DownloadTaskItem(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val streamUrl: String,
    val qualityBadge: String,
    val mimeType: String,
    val isAudio: Boolean,
    val extractAudioFromVideo: Boolean = false,
    val isHls: Boolean = false,
    val refererUrl: String? = null,
    val pairedAudioStreamUrl: String? = null,
    val pairedAudioMimeType: String? = null,
    val pairedAudioIsHls: Boolean = false,
    val userAgent: String? = null,
    val savedUriString: String? = null,
    val status: DownloadItemStatus = DownloadItemStatus.QUEUED,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = when {
            status == DownloadItemStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

class MediaDownloadManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val indexFile: File by lazy {
        File(File(context.filesDir, "downloads").apply { mkdirs() }, "downloads_index.json")
    }
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val persistLock = Any()

    private val _downloads = MutableStateFlow<List<DownloadTaskItem>>(emptyList())
    val downloads: StateFlow<List<DownloadTaskItem>> = _downloads.asStateFlow()

    init {
        scope.launch {
            val loaded = loadPersistedDownloads()
            if (loaded.isNotEmpty()) {
                _downloads.update { current ->
                    if (current.isEmpty()) loaded else current
                }
            }
        }
    }

    suspend fun inspectLink(rawUrl: String): Result<LinkInspectionResult> = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeAndValidatePublicUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid https:// or http:// link"))

        runCatching {
            val parsedUrl = URL(normalizedUrl)
            val hostLabel = parsedUrl.host.orEmpty().removePrefix("www.").lowercase(Locale.US)

            // 1. Dedicated extractors for popular platforms (YouTube, Dailymotion, Facebook)
            if (isYouTubeHost(hostLabel)) {
                val ytResult = inspectYouTubeUrl(normalizedUrl, hostLabel)
                if (ytResult != null && ytResult.options.isNotEmpty()) {
                    return@runCatching ytResult
                }
            }

            if (isDailymotionHost(hostLabel)) {
                val dmResult = inspectDailymotionUrl(normalizedUrl, hostLabel)
                if (dmResult != null && dmResult.options.isNotEmpty()) {
                    return@runCatching dmResult
                }
            }

            if (isFacebookHost(hostLabel)) {
                val fbResult = inspectFacebookUrl(normalizedUrl, hostLabel)
                if (fbResult != null && fbResult.options.isNotEmpty()) {
                    return@runCatching fbResult
                }
            }

            // 2. General HTTP inspection
            val conn = openSafeConnectionWithRedirects(parsedUrl, method = "GET")
            try {
                val finalUrl = conn.url?.toString() ?: normalizedUrl
                val finalHost = runCatching { URL(finalUrl).host.orEmpty().removePrefix("www.").lowercase(Locale.US) }
                    .getOrDefault(hostLabel)

                // Re-check dedicated extractors after short-link redirects (e.g. dai.ly, fb.watch, youtu.be)
                if (finalHost != hostLabel) {
                    if (isYouTubeHost(finalHost)) {
                        val ytResult = inspectYouTubeUrl(finalUrl, finalHost)
                        if (ytResult != null && ytResult.options.isNotEmpty()) return@runCatching ytResult
                    }
                    if (isDailymotionHost(finalHost)) {
                        val dmResult = inspectDailymotionUrl(finalUrl, finalHost)
                        if (dmResult != null && dmResult.options.isNotEmpty()) return@runCatching dmResult
                    }
                    if (isFacebookHost(finalHost)) {
                        val fbResult = inspectFacebookUrl(finalUrl, finalHost)
                        if (fbResult != null && fbResult.options.isNotEmpty()) return@runCatching fbResult
                    }
                }

                val contentType = (conn.contentType ?: "").substringBefore(';').trim().lowercase(Locale.US)
                val contentLength = conn.contentLengthLong
                val dispositionName = extractDispositionFileName(conn.getHeaderField("Content-Disposition"))
                val pathName = dispositionName ?: Uri.parse(finalUrl).lastPathSegment.orEmpty()
                val pathExt = pathName.substringAfterLast('.', "").lowercase(Locale.US)

                if (isHlsContent(contentType, pathExt, finalUrl)) {
                    val playlistBody = readLimitedText(conn, 512_000)
                    val cleanTitle = UriSecurityValidator.sanitizeDisplayName(
                        pathName.substringBeforeLast('.').ifBlank { "Video_$finalHost" }
                    )
                    val hlsOptions = expandHlsOptions(
                        playlistUrl = finalUrl,
                        playlistText = playlistBody,
                        refererUrl = normalizedUrl
                    )
                    if (hlsOptions.isNotEmpty()) {
                        return@runCatching LinkInspectionResult(
                            sourceUrl = normalizedUrl,
                            title = cleanTitle,
                            hostLabel = finalHost,
                            options = hlsOptions
                        )
                    }
                }

                if (isDirectMediaContent(contentType, pathExt)) {
                    val isAudio = contentType.startsWith("audio/") || pathExt in audioExtensions
                    val cleanTitle = UriSecurityValidator.sanitizeDisplayName(
                        pathName.substringBeforeLast('.').ifBlank { "FirstPlay_$finalHost" }
                    )
                    val ext = pathExt.takeIf { it in videoExtensions || it in audioExtensions }
                        ?: guessExtension(contentType, isAudio)
                    val options = buildDirectOptions(
                        streamUrl = finalUrl,
                        mimeType = if (contentType.isNotBlank() && contentType != "application/octet-stream") {
                            contentType
                        } else if (isAudio) "audio/mpeg" else "video/mp4",
                        ext = ext,
                        isAudio = isAudio,
                        sizeBytes = contentLength,
                        refererUrl = normalizedUrl
                    )
                    return@runCatching LinkInspectionResult(
                        sourceUrl = normalizedUrl,
                        title = cleanTitle,
                        hostLabel = finalHost,
                        options = options
                    )
                }

                // Stage 2: HTML/JSON/Script stream extraction
                val statusCode = conn.responseCode
                val html = if (statusCode in 200..299) {
                    runCatching { readLimitedText(conn, 1_572_864) }.getOrDefault("")
                } else ""
                val pageTitle = extractHtmlTitle(html) ?: "Media from $finalHost"
                val discovered = if (html.isNotBlank()) discoverStreamsInHtml(html, finalUrl, normalizedUrl) else emptyList()
                val expanded = expandDiscoveredStreams(discovered, normalizedUrl)
                val verified = filterAndEnrichValidStreams(expanded)

                if (verified.isNotEmpty()) {
                    return@runCatching LinkInspectionResult(
                        sourceUrl = normalizedUrl,
                        title = pageTitle,
                        hostLabel = finalHost,
                        options = verified
                    )
                }

                // Stage 3: In-app headless WebView sniffer for JS-rendered players
                val sniffed = sniffStreamsWithWebView(finalUrl, pageTitle)
                if (sniffed.options.isNotEmpty()) {
                    val expandedSniffed = expandDiscoveredStreams(sniffed.options, normalizedUrl)
                    val verifiedSniffed = filterAndEnrichValidStreams(expandedSniffed)
                    if (verifiedSniffed.isNotEmpty()) {
                        return@runCatching LinkInspectionResult(
                            sourceUrl = normalizedUrl,
                            title = sniffed.title.ifBlank { pageTitle },
                            hostLabel = finalHost,
                            options = verifiedSniffed
                        )
                    }
                }

                // Stage 4: Offer interactive In-App Video Detector (stays inside FirstPlay)
                LinkInspectionResult(
                    sourceUrl = finalUrl,
                    title = pageTitle,
                    hostLabel = finalHost,
                    options = emptyList(),
                    needsInteractiveDetector = true,
                    warningMessage = "Tap 'Detect in In-App Player' below to load this video inside FirstPlay and capture all available video & audio resolutions."
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    // ==================== YOUTUBE EXTRACTOR ====================

    private fun isYouTubeHost(host: String): Boolean {
        return host == "youtu.be" ||
            host.endsWith(".youtube.com") ||
            host == "youtube.com" ||
            host.endsWith(".youtube-nocookie.com")
    }

    private fun extractYouTubeVideoId(urlStr: String): String? {
        val uri = runCatching { Uri.parse(urlStr) }.getOrNull() ?: return null
        val host = uri.host.orEmpty().lowercase(Locale.US)
        if (host.contains("youtu.be")) {
            return uri.pathSegments.firstOrNull()?.take(11)?.takeIf { it.length == 11 }
        }
        uri.getQueryParameter("v")?.take(11)?.takeIf { it.length == 11 }?.let { return it }
        val segs = uri.pathSegments
        for (prefix in listOf("shorts", "live", "embed", "v")) {
            val idx = segs.indexOf(prefix)
            if (idx >= 0 && idx + 1 < segs.size) {
                val cand = segs[idx + 1].take(11)
                if (cand.length == 11) return cand
            }
        }
        return Regex("""([A-Za-z0-9_-]{11})""").find(uri.encodedPath.orEmpty())?.groupValues?.getOrNull(1)
    }

    private suspend fun inspectYouTubeUrl(urlStr: String, hostLabel: String): LinkInspectionResult? {
        val videoId = extractYouTubeVideoId(urlStr) ?: return null

        // Try multiple InnerTube clients that return direct streamingData URLs without encrypted ciphers
        val clients = listOf(
            YouTubeClientProfile(
                name = "ANDROID_VR",
                version = "1.60.19",
                userAgent = "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 13; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip",
                extraClientJson = """"androidSdkVersion":33,"deviceMake":"Oculus","deviceModel":"Quest 3"""",
                sendRefererOnStream = false
            ),
            YouTubeClientProfile(
                name = "IOS",
                version = "20.10.4",
                userAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)",
                extraClientJson = """"deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2"""",
                sendRefererOnStream = false
            ),
            YouTubeClientProfile(
                name = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
                version = "2.0",
                userAgent = "Mozilla/5.0 (SMART-TV; LINUX; Tizen 7.0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 TV Safari/537.36",
                extraClientJson = """"clientScreen":"EMBED"""",
                extraContextJson = """"thirdParty":{"embedUrl":"https://www.youtube.com/"}""",
                sendRefererOnStream = true
            ),
            YouTubeClientProfile(
                name = "ANDROID",
                version = "20.10.38",
                userAgent = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
                extraClientJson = """"androidSdkVersion":34""",
                sendRefererOnStream = false
            )
        )

        var fallbackTitle = "YouTube Video ($videoId)"
        for (client in clients) {
            val playerJson = fetchYouTubeInnerTubePlayer(videoId, client) ?: continue
            val parsed = parseYouTubePlayerJson(
                root = playerJson,
                sourceUrl = urlStr,
                hostLabel = hostLabel,
                clientUserAgent = client.userAgent,
                streamReferer = if (client.sendRefererOnStream) "https://www.youtube.com/" else null
            )
            if (parsed != null) {
                fallbackTitle = parsed.title
                if (parsed.options.isNotEmpty()) {
                    return parsed
                }
            }
        }

        // Fallback: parse ytInitialPlayerResponse directly from Watch HTML
        val html = runCatching {
            fetchTextSafe("https://www.youtube.com/watch?v=$videoId&hl=en&bpctr=9999999999", "https://www.youtube.com/")
        }.getOrNull()
        if (!html.isNullOrBlank()) {
            val initialJson = extractJsonObjectAfterToken(html, "ytInitialPlayerResponse = ")
            if (initialJson != null) {
                val parsed = parseYouTubePlayerJson(
                    root = initialJson,
                    sourceUrl = urlStr,
                    hostLabel = hostLabel,
                    clientUserAgent = null,
                    streamReferer = "https://www.youtube.com/"
                )
                if (parsed != null && parsed.options.isNotEmpty()) {
                    return parsed
                }
            }
            val htmlTitle = extractHtmlTitle(html)?.removeSuffix(" - YouTube")?.trim()
            if (!htmlTitle.isNullOrBlank()) fallbackTitle = htmlTitle
        }

        // Headless sniffer / Interactive detector fallback
        val sniffed = sniffStreamsWithWebView("https://m.youtube.com/watch?v=$videoId", fallbackTitle)
        if (sniffed.options.isNotEmpty()) {
            val expanded = expandDiscoveredStreams(sniffed.options, urlStr)
            val verified = filterAndEnrichValidStreams(expanded)
            if (verified.isNotEmpty()) {
                return LinkInspectionResult(
                    sourceUrl = urlStr,
                    title = sniffed.title.ifBlank { fallbackTitle },
                    hostLabel = hostLabel,
                    options = verified
                )
            }
        }

        return LinkInspectionResult(
            sourceUrl = "https://m.youtube.com/watch?v=$videoId",
            title = fallbackTitle,
            hostLabel = hostLabel,
            options = emptyList(),
            needsInteractiveDetector = true,
            warningMessage = "Tap 'Detect in In-App Player' to load this YouTube video inside FirstPlay and capture direct video/audio streams."
        )
    }

    private data class YouTubeClientProfile(
        val name: String,
        val version: String,
        val userAgent: String,
        val extraClientJson: String,
        val extraContextJson: String = "",
        val sendRefererOnStream: Boolean = false
    )

    private fun fetchYouTubeInnerTubePlayer(videoId: String, profile: YouTubeClientProfile): JSONObject? {
        return runCatching {
            val endpoint = URL("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
            assertPublicHostSafe(endpoint.host)
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("User-Agent", profile.userAgent)
                setRequestProperty("Origin", "https://www.youtube.com")
                setRequestProperty("Referer", "https://www.youtube.com/")
            }
            val extraContextBlock = if (profile.extraContextJson.isNotBlank()) {
                ",${profile.extraContextJson}"
            } else ""
            val bodyJson = """
                {
                  "context": {
                    "client": {
                      "hl": "en",
                      "gl": "US",
                      "clientName": "${profile.name}",
                      "clientVersion": "${profile.version}",
                      ${profile.extraClientJson}
                    }$extraContextBlock
                  },
                  "videoId": "$videoId",
                  "contentCheckOk": true,
                  "racyCheckOk": true
                }
            """.trimIndent()
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(bodyJson) }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val responseText = readLimitedText(conn, 2_000_000)
                JSONObject(responseText)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private suspend fun parseYouTubePlayerJson(
        root: JSONObject,
        sourceUrl: String,
        hostLabel: String,
        clientUserAgent: String? = null,
        streamReferer: String? = null
    ): LinkInspectionResult? {
        val rawTitle = root.optJSONObject("videoDetails")?.optString("title").orEmpty()
        val title = UriSecurityValidator.sanitizeDisplayName(rawTitle).ifBlank { "YouTube Video" }
        val streamingData = root.optJSONObject("streamingData") ?: return LinkInspectionResult(
            sourceUrl = sourceUrl,
            title = title,
            hostLabel = hostLabel,
            options = emptyList()
        )

        val directOptions = mutableListOf<DownloadFormatOption>()
        val hlsOptions = mutableListOf<DownloadFormatOption>()
        val seenKeys = hashSetOf<String>()

        // 1. Progressive formats (already contain Video + Audio together)
        val formatsArr = streamingData.optJSONArray("formats")
        if (formatsArr != null) {
            for (i in 0 until formatsArr.length()) {
                val f = formatsArr.optJSONObject(i) ?: continue
                val streamUrl = f.optString("url").takeIf { it.startsWith("http") } ?: continue
                val quality = f.optString("qualityLabel").ifBlank { "${f.optInt("height", 360)}p" }
                val mimeFull = f.optString("mimeType", "video/mp4")
                val mimeBase = mimeFull.substringBefore(';').trim().ifBlank { "video/mp4" }
                val ext = if (mimeBase.contains("webm")) "webm" else "mp4"
                val sizeBytes = f.optString("contentLength").toLongOrNull() ?: -1L
                val key = "prog_${quality}_$ext"
                if (seenKeys.add(key)) {
                    directOptions += DownloadFormatOption(
                        id = "yt_prog_${f.optInt("itag", i)}",
                        label = "Video $quality (${ext.uppercase(Locale.US)} + Sound)",
                        qualityBadge = "$quality ${ext.uppercase(Locale.US)}",
                        streamUrl = streamUrl,
                        mimeType = mimeBase,
                        fileExtension = ext,
                        isAudio = false,
                        refererUrl = streamReferer,
                        estimatedBytes = sizeBytes,
                        userAgent = clientUserAgent
                    )
                }
            }
        }

        // 2. Adaptive formats: pair HD video streams with best M4A audio so video + sound mux cleanly
        val adaptiveArr = streamingData.optJSONArray("adaptiveFormats")
        var bestAudioUrl: String? = null
        var bestAudioMime = "audio/mp4"
        var bestAudioBitrate = -1
        var bestAudioBytes = -1L

        if (adaptiveArr != null) {
            for (i in 0 until adaptiveArr.length()) {
                val f = adaptiveArr.optJSONObject(i) ?: continue
                val url = f.optString("url").takeIf { it.startsWith("http") } ?: continue
                val mimeFull = f.optString("mimeType", "")
                val mimeBase = mimeFull.substringBefore(';').trim().lowercase(Locale.US)
                if (mimeBase.startsWith("audio/mp4")) {
                    val br = f.optInt("bitrate", 0)
                    if (br > bestAudioBitrate) {
                        bestAudioBitrate = br
                        bestAudioUrl = url
                        bestAudioMime = mimeBase
                        bestAudioBytes = f.optString("contentLength").toLongOrNull() ?: -1L
                    }
                }
            }

            // Collect best AVC1/MP4 video per height for crisp hardware playback + MediaMuxer compatibility
            val videoCandidates = mutableListOf<Triple<Int, JSONObject, Boolean>>()
            for (i in 0 until adaptiveArr.length()) {
                val f = adaptiveArr.optJSONObject(i) ?: continue
                val url = f.optString("url").takeIf { it.startsWith("http") } ?: continue
                val mimeFull = f.optString("mimeType", "")
                val mimeBase = mimeFull.substringBefore(';').trim().lowercase(Locale.US)
                if (mimeBase.startsWith("video/mp4")) {
                    val height = f.optInt("height", 0)
                    if (height >= 240 && bestAudioUrl != null) {
                        val isAvc = mimeFull.contains("avc1", ignoreCase = true)
                        videoCandidates += Triple(height, f, isAvc)
                    }
                }
            }

            videoCandidates
                .sortedWith(compareByDescending<Triple<Int, JSONObject, Boolean>> { it.first }.thenByDescending { it.third })
                .distinctBy { it.first }
                .take(5)
                .forEach { (height, f, _) ->
                    val url = f.optString("url")
                    val quality = f.optString("qualityLabel").ifBlank { "${height}p" }
                    val vBytes = f.optString("contentLength").toLongOrNull() ?: -1L
                    val estTotal = if (vBytes > 0L && bestAudioBytes > 0L) vBytes + bestAudioBytes else vBytes
                    val key = "mux_${height}p"
                    if (seenKeys.add(key)) {
                        directOptions += DownloadFormatOption(
                            id = "yt_hd_${f.optInt("itag", height)}",
                            label = "HD Video $quality (MP4 + Sound)",
                            qualityBadge = "$quality HD",
                            streamUrl = url,
                            mimeType = "video/mp4",
                            fileExtension = "mp4",
                            isAudio = false,
                            refererUrl = streamReferer,
                            estimatedBytes = estTotal,
                            pairedAudioStreamUrl = bestAudioUrl,
                            pairedAudioMimeType = bestAudioMime,
                            userAgent = clientUserAgent
                        )
                    }
                }

            if (bestAudioUrl != null) {
                val kbps = (bestAudioBitrate / 1000).coerceAtLeast(128)
                directOptions += DownloadFormatOption(
                    id = "yt_audio_m4a",
                    label = "Audio Only (${kbps} kbps M4A)",
                    qualityBadge = "Audio M4A",
                    streamUrl = bestAudioUrl,
                    mimeType = "audio/mp4",
                    fileExtension = "m4a",
                    isAudio = true,
                    refererUrl = streamReferer,
                    estimatedBytes = bestAudioBytes,
                    userAgent = clientUserAgent
                )
            }
        }

        // Verify direct URLs are actually reachable and non-empty before accepting them
        var workingOptions: List<DownloadFormatOption> = emptyList()
        if (directOptions.isNotEmpty()) {
            val sampleOpt = directOptions.firstOrNull { !it.isAudio } ?: directOptions.first()
            val probeWithClient = probeStreamMetadata(sampleOpt.streamUrl, sampleOpt.refererUrl, sampleOpt.userAgent)
            if (probeWithClient.isReachable && !probeWithClient.isHtmlPage) {
                workingOptions = directOptions
            } else if (sampleOpt.refererUrl != null) {
                val probeNoRef = probeStreamMetadata(sampleOpt.streamUrl, null, sampleOpt.userAgent)
                if (probeNoRef.isReachable && !probeNoRef.isHtmlPage) {
                    workingOptions = directOptions.map { it.copy(refererUrl = null) }
                }
            }
        }

        // 3. HLS manifest fallback (e.g. returned by iOS client when direct googlevideo URLs throttle/403)
        val hlsUrl = streamingData.optString("hlsManifestUrl").takeIf { it.startsWith("http") }
        if (workingOptions.isEmpty() && hlsUrl != null) {
            val hlsText = runCatching { fetchTextSafe(hlsUrl, streamReferer, clientUserAgent) }.getOrNull()
            if (!hlsText.isNullOrBlank()) {
                hlsOptions += expandHlsOptions(hlsUrl, hlsText, streamReferer, clientUserAgent)
                val firstVariant = hlsOptions.firstOrNull()
                if (firstVariant != null) {
                    val mediaCheck = runCatching {
                        fetchTextSafe(firstVariant.streamUrl, firstVariant.refererUrl, firstVariant.userAgent)
                    }.getOrNull()
                    if (!mediaCheck.isNullOrBlank() && mediaCheck.contains("#EXTM3U", ignoreCase = true)) {
                        workingOptions = hlsOptions
                    }
                }
            }
        }

        // Sort highest resolution video first, then audio options
        val sorted = workingOptions.sortedWith(
            compareBy<DownloadFormatOption> { it.isAudio }
                .thenByDescending { extractResolutionNumber(it.qualityBadge) }
        )

        return LinkInspectionResult(
            sourceUrl = sourceUrl,
            title = title,
            hostLabel = hostLabel,
            options = sorted.take(10)
        )
    }

    // ==================== DAILYMOTION EXTRACTOR ====================

    private fun isDailymotionHost(host: String): Boolean {
        return host == "dai.ly" ||
            host == "dailymotion.com" ||
            host.endsWith(".dailymotion.com")
    }

    private fun extractDailymotionVideoId(urlStr: String): String? {
        val uri = runCatching { Uri.parse(urlStr) }.getOrNull() ?: return null
        val host = uri.host.orEmpty().lowercase(Locale.US)
        if (host == "dai.ly") {
            return uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }
        }
        uri.getQueryParameter("video")?.takeIf { it.isNotBlank() }?.let { return it }
        val segs = uri.pathSegments
        val vidIdx = segs.indexOf("video")
        if (vidIdx >= 0 && vidIdx + 1 < segs.size) {
            return segs[vidIdx + 1].substringBefore('_').takeIf { it.isNotBlank() }
        }
        return Regex("""/video/([A-Za-z0-9]+)""").find(urlStr)?.groupValues?.getOrNull(1)
    }

    private suspend fun inspectDailymotionUrl(rawUrl: String, hostLabel: String): LinkInspectionResult? {
        val resolvedUrl = if (hostLabel == "dai.ly") {
            resolveRedirectUrl(rawUrl) ?: rawUrl
        } else rawUrl
        val videoId = extractDailymotionVideoId(resolvedUrl) ?: return null

        val metadataUrl = "https://www.dailymotion.com/player/metadata/video/$videoId"
        val jsonText = runCatching {
            fetchTextSafe(metadataUrl, "https://www.dailymotion.com/")
        }.getOrNull() ?: return null

        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        val title = UriSecurityValidator.sanitizeDisplayName(root.optString("title"))
            .ifBlank { "Dailymotion Video" }
        val qualitiesObj = root.optJSONObject("qualities") ?: return null

        val directOptions = mutableListOf<DownloadFormatOption>()
        var autoM3u8Url: String? = null

        val keys = qualitiesObj.keys()
        while (keys.hasNext()) {
            val qKey = keys.next()
            val arr = qualitiesObj.optJSONArray(qKey) ?: continue
            for (i in 0 until arr.length()) {
                val entry = arr.optJSONObject(i) ?: continue
                val type = entry.optString("type").lowercase(Locale.US)
                val url = entry.optString("url").takeIf { it.startsWith("http") } ?: continue
                if (type.contains("mp4")) {
                    val labelQuality = if (qKey.all { it.isDigit() }) "${qKey}p" else qKey.uppercase(Locale.US)
                    directOptions += DownloadFormatOption(
                        id = "dm_mp4_${qKey}_$i",
                        label = "Dailymotion $labelQuality (MP4 + Sound)",
                        qualityBadge = "$labelQuality MP4",
                        streamUrl = url,
                        mimeType = "video/mp4",
                        fileExtension = "mp4",
                        isAudio = false,
                        refererUrl = "https://www.dailymotion.com/"
                    )
                } else if (type.contains("mpegurl") || url.contains(".m3u8", ignoreCase = true)) {
                    if (qKey == "auto" || autoM3u8Url == null) {
                        autoM3u8Url = url
                    } else {
                        val labelQuality = if (qKey.all { it.isDigit() }) "${qKey}p" else "HD"
                        directOptions += DownloadFormatOption(
                            id = "dm_hls_${qKey}_$i",
                            label = "Dailymotion $labelQuality (HLS)",
                            qualityBadge = "$labelQuality HLS",
                            streamUrl = url,
                            mimeType = "application/vnd.apple.mpegurl",
                            fileExtension = "mp4",
                            isAudio = false,
                            isHls = true,
                            refererUrl = "https://www.dailymotion.com/"
                        )
                    }
                }
            }
        }

        val allOptions = mutableListOf<DownloadFormatOption>()
        allOptions += directOptions
        if (autoM3u8Url != null) {
            val masterText = runCatching {
                fetchTextSafe(autoM3u8Url!!, "https://www.dailymotion.com/")
            }.getOrNull()
            if (!masterText.isNullOrBlank()) {
                val hlsExpanded = expandHlsOptions(autoM3u8Url!!, masterText, "https://www.dailymotion.com/")
                hlsExpanded.forEach { h ->
                    if (allOptions.none { it.qualityBadge.equals(h.qualityBadge, ignoreCase = true) }) {
                        allOptions += h
                    }
                }
            }
        }

        // Also offer audio extraction/download option
        val firstDirectMp4 = allOptions.firstOrNull { !it.isAudio && !it.isHls && it.pairedAudioStreamUrl == null }
        val firstAudioHls = allOptions.firstOrNull { !it.isAudio && !it.pairedAudioStreamUrl.isNullOrBlank() }
        if (firstDirectMp4 != null) {
            allOptions += DownloadFormatOption(
                id = "dm_audio_m4a",
                label = "Audio Track Only (M4A)",
                qualityBadge = "Audio M4A",
                streamUrl = firstDirectMp4.streamUrl,
                mimeType = "audio/mp4",
                fileExtension = "m4a",
                isAudio = true,
                extractAudioFromVideo = true,
                refererUrl = "https://www.dailymotion.com/"
            )
        } else if (firstAudioHls?.pairedAudioStreamUrl != null) {
            allOptions += DownloadFormatOption(
                id = "dm_hls_audio",
                label = "Audio Track Only (M4A)",
                qualityBadge = "Audio M4A",
                streamUrl = firstAudioHls.pairedAudioStreamUrl,
                mimeType = "audio/mp4",
                fileExtension = "m4a",
                isAudio = true,
                isHls = true,
                refererUrl = "https://www.dailymotion.com/"
            )
        }

        val enriched = filterAndEnrichValidStreams(allOptions)
            .sortedWith(
                compareBy<DownloadFormatOption> { it.isAudio }
                    .thenByDescending { extractResolutionNumber(it.qualityBadge) }
            )

        if (enriched.isEmpty()) return null
        return LinkInspectionResult(
            sourceUrl = resolvedUrl,
            title = title,
            hostLabel = "dailymotion.com",
            options = enriched.take(10)
        )
    }

    // ==================== FACEBOOK EXTRACTOR ====================

    private fun isFacebookHost(host: String): Boolean {
        return host == "fb.watch" ||
            host == "fb.com" ||
            host == "facebook.com" ||
            host.endsWith(".facebook.com")
    }

    private suspend fun inspectFacebookUrl(rawUrl: String, hostLabel: String): LinkInspectionResult? {
        val html = runCatching {
            val desktopConn = openSafeConnectionWithRedirects(
                initialUrl = URL(rawUrl),
                method = "GET",
                refererUrl = "https://www.facebook.com/",
                customUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )
            try {
                readLimitedText(desktopConn, 2_000_000)
            } finally {
                desktopConn.disconnect()
            }
        }.getOrNull().orEmpty()

        val title = extractHtmlTitle(html)?.removeSuffix(" | Facebook")?.trim()
            ?.takeIf { it.isNotBlank() } ?: "Facebook Video"
        val options = mutableListOf<DownloadFormatOption>()

        val hdPatterns = listOf(
            """"browser_native_hd_url"\s*:\s*"([^"]+)"""",
            """"playable_url_quality_hd"\s*:\s*"([^"]+)"""",
            """"hd_src_no_ratelimit"\s*:\s*"([^"]+)"""",
            """"hd_src"\s*:\s*"([^"]+)""""
        )
        val sdPatterns = listOf(
            """"browser_native_sd_url"\s*:\s*"([^"]+)"""",
            """"playable_url"\s*:\s*"([^"]+)"""",
            """"sd_src_no_ratelimit"\s*:\s*"([^"]+)"""",
            """"sd_src"\s*:\s*"([^"]+)""""
        )

        fun collectFbMatches(patterns: List<String>, label: String, badge: String) {
            patterns.forEach { pat ->
                Regex(pat).findAll(html).forEach { m ->
                    buildCandidateOption(
                        rawCandidate = m.groupValues[1],
                        baseUrl = rawUrl,
                        refererUrl = rawUrl,
                        label = label,
                        badge = badge,
                        allowWithoutExtension = true
                    )?.let { opt ->
                        if (options.none { it.streamUrl == opt.streamUrl }) {
                            options += opt
                        }
                    }
                }
            }
        }

        collectFbMatches(hdPatterns, "Facebook HD Video (MP4 + Sound)", "HD 720p/1080p")
        collectFbMatches(sdPatterns, "Facebook Standard Video (MP4 + Sound)", "SD 480p")

        // Parse embedded DASH MPD manifests if present in Facebook HTML
        val dashVideoUrls = Regex("""<BaseURL[^>]*>([^<]+)</BaseURL>""")
            .findAll(html.replace("\\/", "/").replace("\\u0026", "&").replace("&amp;", "&"))
            .map { it.groupValues[1].trim() }
            .filter { it.startsWith("http") && (it.contains(".mp4") || it.contains("mime")) }
            .toList()
        if (options.isEmpty() && dashVideoUrls.size >= 2) {
            val videoCand = dashVideoUrls.firstOrNull { !it.contains("audio", true) }
            val audioCand = dashVideoUrls.lastOrNull { it.contains("audio", true) || it != videoCand }
            if (videoCand != null && audioCand != null) {
                options += DownloadFormatOption(
                    id = "fb_dash_hd",
                    label = "Facebook HD Video (MP4 + Sound)",
                    qualityBadge = "HD MP4",
                    streamUrl = videoCand,
                    mimeType = "video/mp4",
                    fileExtension = "mp4",
                    isAudio = false,
                    refererUrl = rawUrl,
                    pairedAudioStreamUrl = audioCand,
                    pairedAudioMimeType = "audio/mp4"
                )
            }
        }

        if (options.isNotEmpty()) {
            val expanded = expandDiscoveredStreams(options, rawUrl)
            val verified = filterAndEnrichValidStreams(expanded)
            if (verified.isNotEmpty()) {
                return LinkInspectionResult(
                    sourceUrl = rawUrl,
                    title = title,
                    hostLabel = hostLabel,
                    options = verified
                )
            }
        }
        return null
    }

    // ==================== INTERACTIVE STREAM ENRICHMENT ====================

    suspend fun enrichSniffedStreams(
        sourceUrl: String,
        title: String,
        detectedUrls: List<String>
    ): LinkInspectionResult = withContext(Dispatchers.IO) {
        val hostLabel = runCatching { URL(sourceUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("web")
        val sanitizedUniqueUrls = detectedUrls.map { sanitizeCapturedMediaUrl(it) }.distinct()
        val rawOptions = sanitizedUniqueUrls.mapIndexedNotNull { idx, raw ->
            buildCandidateOption(
                rawCandidate = raw,
                baseUrl = sourceUrl,
                refererUrl = sourceUrl,
                label = if (raw.contains(".m3u8", ignoreCase = true)) "HD Stream (HLS)" else "Detected Video ${idx + 1}",
                badge = if (raw.contains(".m3u8", ignoreCase = true)) "HLS HD" else "MP4/Video",
                allowWithoutExtension = true
            )
        }
        val expanded = expandDiscoveredStreams(rawOptions, sourceUrl)
        val enriched = filterAndEnrichValidStreams(expanded)
        LinkInspectionResult(
            sourceUrl = sourceUrl,
            title = UriSecurityValidator.sanitizeDisplayName(title).ifBlank { "Media from $hostLabel" },
            hostLabel = hostLabel,
            options = enriched
        )
    }

    fun startDownload(
        title: String,
        sourceUrl: String,
        option: DownloadFormatOption,
        onMediaSaved: suspend (Uri) -> Unit
    ): DownloadTaskItem {
        val taskId = UUID.randomUUID().toString()
        val task = DownloadTaskItem(
            id = taskId,
            title = UriSecurityValidator.sanitizeDisplayName(title),
            sourceUrl = sourceUrl,
            streamUrl = option.streamUrl,
            qualityBadge = option.qualityBadge,
            mimeType = option.mimeType,
            isAudio = option.isAudio,
            extractAudioFromVideo = option.extractAudioFromVideo,
            isHls = option.isHls || option.streamUrl.contains(".m3u8", ignoreCase = true),
            refererUrl = option.refererUrl,
            pairedAudioStreamUrl = option.pairedAudioStreamUrl,
            pairedAudioMimeType = option.pairedAudioMimeType,
            pairedAudioIsHls = option.pairedAudioIsHls,
            userAgent = option.userAgent,
            totalBytes = option.estimatedBytes,
            status = DownloadItemStatus.QUEUED
        )
        updateDownloadsList { listOf(task) + it }

        val job = scope.launch {
            executeDownload(task, option, onMediaSaved)
        }
        activeJobs[taskId] = job
        return task
    }

    fun cancelDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateTask(taskId) {
            it.copy(status = DownloadItemStatus.CANCELED, speedBytesPerSec = 0L)
        }
    }

    fun removeDownload(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        updateDownloadsList { list -> list.filterNot { it.id == taskId } }
    }

    fun retryDownload(
        task: DownloadTaskItem,
        onMediaSaved: suspend (Uri) -> Unit
    ) {
        val option = DownloadFormatOption(
            id = "retry_${task.id}",
            label = task.qualityBadge,
            qualityBadge = task.qualityBadge,
            streamUrl = task.streamUrl,
            mimeType = task.mimeType,
            fileExtension = guessExtension(task.mimeType, task.isAudio),
            isAudio = task.isAudio,
            extractAudioFromVideo = task.extractAudioFromVideo,
            isHls = task.isHls,
            refererUrl = task.refererUrl,
            estimatedBytes = task.totalBytes,
            pairedAudioStreamUrl = task.pairedAudioStreamUrl,
            pairedAudioMimeType = task.pairedAudioMimeType,
            pairedAudioIsHls = task.pairedAudioIsHls,
            userAgent = task.userAgent
        )
        removeDownload(task.id)
        startDownload(task.title, task.sourceUrl, option, onMediaSaved)
    }

    private suspend fun executeDownload(
        initialTask: DownloadTaskItem,
        option: DownloadFormatOption,
        onMediaSaved: suspend (Uri) -> Unit
    ) {
        val downloadDir = File(context.filesDir, "downloads").apply { mkdirs() }
        val safeBase = initialTask.title.replace(Regex("[^A-Za-z0-9._-]"), "_").take(42).ifBlank { "media" }
        val tempFile = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}.tmp")
        val pairedAudioFile = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}_aud.tmp")
        val muxedOutFile = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}_mux.mp4")
        val audioOutFile = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}.m4a")
        val referer = option.refererUrl

        try {
            updateTask(initialTask.id) { it.copy(status = DownloadItemStatus.DOWNLOADING, errorMessage = null) }

            val isHlsDownload = option.isHls ||
                option.streamUrl.contains(".m3u8", ignoreCase = true) ||
                option.mimeType.contains("mpegurl", ignoreCase = true)

            val resolvedExtension: String
            val resolvedMime: String

            if (isHlsDownload) {
                val hlsExt = downloadHlsStreamToFile(
                    taskId = initialTask.id,
                    playlistUrl = option.streamUrl,
                    refererUrl = referer,
                    outFile = tempFile,
                    userAgent = option.userAgent
                )
                resolvedExtension = hlsExt
                resolvedMime = if (option.isAudio) "audio/mp4" else if (hlsExt == "mp4") "video/mp4" else "video/mp2t"
            } else {
                downloadDirectStreamToFile(
                    taskId = initialTask.id,
                    streamUrl = option.streamUrl,
                    refererUrl = referer,
                    estimatedBytes = option.estimatedBytes,
                    outFile = tempFile,
                    userAgent = option.userAgent
                )
                resolvedExtension = option.fileExtension.ifBlank { guessExtension(option.mimeType, option.isAudio) }
                resolvedMime = option.mimeType
            }

            verifyDownloadedMediaFileValid(tempFile)

            // Download paired audio track if this video stream has a separate audio track (YouTube / HLS / DASH)
            var hasPairedAudio = false
            val pairedUrl = option.pairedAudioStreamUrl
            if (!pairedUrl.isNullOrBlank() && !option.isAudio && !option.extractAudioFromVideo) {
                val pairedIsHls = option.pairedAudioIsHls || pairedUrl.contains(".m3u8", ignoreCase = true)
                runCatching {
                    if (pairedIsHls) {
                        downloadHlsStreamToFile(
                            taskId = initialTask.id,
                            playlistUrl = pairedUrl,
                            refererUrl = referer,
                            outFile = pairedAudioFile,
                            userAgent = option.userAgent
                        )
                    } else {
                        downloadDirectStreamToFile(
                            taskId = initialTask.id,
                            streamUrl = pairedUrl,
                            refererUrl = referer,
                            estimatedBytes = -1L,
                            outFile = pairedAudioFile,
                            userAgent = option.userAgent
                        )
                    }
                }
                if (pairedAudioFile.exists() && pairedAudioFile.length() > 512L) {
                    hasPairedAudio = true
                }
            }

            val finalFile: File
            val finalMime: String
            val finalExt: String
            if (option.extractAudioFromVideo) {
                updateTask(initialTask.id) { it.copy(status = DownloadItemStatus.CONVERTING_AUDIO) }
                val extracted = extractAudioTrackWithMuxer(tempFile, audioOutFile)
                if (extracted && audioOutFile.exists() && audioOutFile.length() > 0L) {
                    runCatching { tempFile.delete() }
                    finalFile = audioOutFile
                    finalMime = "audio/mp4"
                    finalExt = "m4a"
                } else {
                    throw IllegalStateException("Audio track extraction is not supported for this container")
                }
            } else if (hasPairedAudio) {
                updateTask(initialTask.id) { it.copy(status = DownloadItemStatus.MUXING_AV) }
                val muxed = muxVideoAndAudioToMp4(tempFile, pairedAudioFile, muxedOutFile)
                runCatching { pairedAudioFile.delete() }
                if (muxed && muxedOutFile.exists() && muxedOutFile.length() > 1024L) {
                    runCatching { tempFile.delete() }
                    finalFile = muxedOutFile
                    finalMime = "video/mp4"
                    finalExt = "mp4"
                } else {
                    // Fallback: keep primary video file if container codec couldn't be re-muxed
                    runCatching { muxedOutFile.delete() }
                    finalExt = resolvedExtension
                    val renamed = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}.$finalExt")
                    if (!tempFile.renameTo(renamed)) {
                        tempFile.copyTo(renamed, overwrite = true)
                        tempFile.delete()
                    }
                    finalFile = renamed
                    finalMime = resolvedMime
                }
            } else {
                finalExt = resolvedExtension
                val renamed = File(downloadDir, "${safeBase}_${initialTask.id.take(6)}.$finalExt")
                if (!tempFile.renameTo(renamed)) {
                    tempFile.copyTo(renamed, overwrite = true)
                    tempFile.delete()
                }
                finalFile = renamed
                finalMime = resolvedMime
            }

            val publishedUri = publishToMediaStoreOrFileProvider(
                file = finalFile,
                title = initialTask.title,
                extension = finalExt,
                mimeType = finalMime,
                isAudio = option.isAudio
            )

            updateTask(initialTask.id) {
                it.copy(
                    status = DownloadItemStatus.COMPLETED,
                    savedUriString = publishedUri.toString(),
                    speedBytesPerSec = 0L
                )
            }
            onMediaSaved(publishedUri)
        } catch (_: CancellationException) {
            runCatching { tempFile.delete() }
            runCatching { pairedAudioFile.delete() }
            runCatching { muxedOutFile.delete() }
            runCatching { audioOutFile.delete() }
            updateTask(initialTask.id) { it.copy(status = DownloadItemStatus.CANCELED, speedBytesPerSec = 0L) }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            runCatching { pairedAudioFile.delete() }
            runCatching { muxedOutFile.delete() }
            runCatching { audioOutFile.delete() }
            updateTask(initialTask.id) {
                it.copy(
                    status = DownloadItemStatus.FAILED,
                    speedBytesPerSec = 0L,
                    errorMessage = e.message ?: "Download failed"
                )
            }
        } finally {
            activeJobs.remove(initialTask.id)
        }
    }

    private fun verifyDownloadedMediaFileValid(file: File) {
        if (!file.exists() || file.length() < 512L) {
            throw IllegalStateException("Downloaded media file is empty")
        }
        val header = ByteArray(128)
        val readCount = file.inputStream().use { it.read(header) }
        if (readCount <= 0) throw IllegalStateException("Downloaded media file is empty")
        val prefix = String(header, 0, readCount, Charsets.UTF_8).trimStart().lowercase(Locale.US)
        if (prefix.startsWith("<!doctype") || prefix.startsWith("<html") || prefix.startsWith("<head") || prefix.startsWith("<script")) {
            throw IllegalStateException("Host returned a web page instead of a playable media file")
        }
    }

    private suspend fun downloadDirectStreamToFile(
        taskId: String,
        streamUrl: String,
        refererUrl: String?,
        estimatedBytes: Long,
        outFile: File,
        userAgent: String? = null
    ) {
        val normalized = normalizeAndValidatePublicUrl(streamUrl)
            ?: throw IllegalArgumentException("Invalid stream URL")
        val strategies = buildList {
            add(userAgent to refererUrl)
            if (refererUrl != null) add(userAgent to null)
            if (userAgent != null) add(null to null)
        }.distinct()

        var lastError: Exception? = null
        for ((attemptUa, attemptRef) in strategies) {
            try {
                runDirectTransferWithResume(
                    taskId = taskId,
                    url = URL(normalized),
                    refererUrl = attemptRef,
                    userAgent = attemptUa,
                    estimatedBytes = estimatedBytes,
                    outFile = outFile
                )
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                runCatching { outFile.delete() }
            }
        }
        throw (lastError ?: IllegalStateException("Unable to download media stream"))
    }

    private fun runDirectTransferWithResume(
        taskId: String,
        url: URL,
        refererUrl: String?,
        userAgent: String?,
        estimatedBytes: Long,
        outFile: File
    ) {
        var downloaded = 0L
        var expectedTotal = estimatedBytes
        var lastSpeedCheckMs = System.currentTimeMillis()
        var bytesSinceSpeedCheck = 0L
        var supportsRanges = false
        var attempt = 0

        while (attempt < 4 && scope.isActive) {
            val extraHeaders = if (downloaded > 0L) {
                mapOf("Range" to "bytes=$downloaded-")
            } else {
                emptyMap()
            }
            val conn = openSafeConnectionWithRedirects(
                initialUrl = url,
                method = "GET",
                refererUrl = refererUrl,
                readTimeoutMs = 25000,
                customUserAgent = userAgent,
                acceptIdentity = true,
                extraHeaders = extraHeaders
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("HTTP $code from media host")
                }
                val ct = conn.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
                if (ct.startsWith("text/html") || ct.startsWith("application/xhtml")) {
                    throw IllegalStateException("Link returned an HTML page instead of video/audio")
                }
                if (downloaded > 0L && code != HttpURLConnection.HTTP_PARTIAL) {
                    break
                }

                supportsRanges = code == HttpURLConnection.HTTP_PARTIAL ||
                    conn.getHeaderField("Accept-Ranges").equals("bytes", ignoreCase = true)

                if (expectedTotal <= 0L) {
                    expectedTotal = parseContentRangeTotal(conn.getHeaderField("Content-Range"))
                        ?: conn.contentLengthLong.takeIf { it > 0L }
                        ?: -1L
                }
                if (expectedTotal > 0L) {
                    updateTask(taskId) { it.copy(totalBytes = expectedTotal) }
                }

                var chunkRead = 0L
                val appendMode = downloaded > 0L && code == HttpURLConnection.HTTP_PARTIAL
                conn.inputStream.use { input ->
                    FileOutputStream(outFile, appendMode).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (scope.isActive) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read == 0) continue
                            output.write(buffer, 0, read)
                            downloaded += read
                            chunkRead += read
                            bytesSinceSpeedCheck += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastSpeedCheckMs
                            if (elapsedMs >= 280L) {
                                val speed = (bytesSinceSpeedCheck * 1000L) / elapsedMs.coerceAtLeast(1L)
                                updateTask(taskId) {
                                    it.copy(
                                        downloadedBytes = downloaded,
                                        speedBytesPerSec = speed
                                    )
                                }
                                lastSpeedCheckMs = now
                                bytesSinceSpeedCheck = 0L
                            }
                        }
                    }
                }

                if (downloaded == 0L) {
                    throw IllegalStateException("Stream returned 0 bytes (HTTP $code)")
                }
                if (expectedTotal > 0L && downloaded < expectedTotal && supportsRanges && chunkRead > 0L) {
                    attempt++
                    continue
                }
                break
            } finally {
                conn.disconnect()
            }
        }

        if (downloaded == 0L) {
            throw IllegalStateException("Stream returned 0 bytes")
        }

        updateTask(taskId) {
            it.copy(
                downloadedBytes = downloaded,
                totalBytes = downloaded.coerceAtLeast(it.totalBytes),
                speedBytesPerSec = 0L
            )
        }
    }

    private suspend fun downloadHlsStreamToFile(
        taskId: String,
        playlistUrl: String,
        refererUrl: String?,
        outFile: File,
        userAgent: String? = null
    ): String {
        var currentUrl = normalizeAndValidatePublicUrl(playlistUrl)
            ?: throw IllegalArgumentException("Invalid HLS stream URL")
        var playlistText = fetchTextSafe(currentUrl, refererUrl, userAgent)

        if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val variants = parseMasterHlsVariants(playlistText, currentUrl)
            val best = variants.firstOrNull()
                ?: throw IllegalStateException("No playable HLS variants found")
            currentUrl = best.url
            playlistText = fetchTextSafe(currentUrl, refererUrl, userAgent)
        }

        if (playlistText.contains("SAMPLE-AES", ignoreCase = true) ||
            playlistText.contains("com.widevine", ignoreCase = true) ||
            playlistText.contains("com.apple.fps", ignoreCase = true)
        ) {
            throw IllegalStateException("DRM-protected streams cannot be saved offline")
        }

        val parsed = parseMediaHlsSegments(playlistText, currentUrl)
        if (parsed.segments.isEmpty()) {
            throw IllegalStateException("No video segments found in HLS playlist")
        }

        val aesKeyBytes = parsed.keyUri?.let { keyUrl ->
            fetchBytesSafe(keyUrl, refererUrl, userAgent)
        }

        var downloadedBytes = 0L
        var lastSpeedCheckMs = System.currentTimeMillis()
        var bytesSinceSpeedCheck = 0L
        val totalSegments = parsed.segments.size.coerceAtLeast(1)

        FileOutputStream(outFile).use { output ->
            parsed.initSegmentUrl?.let { initUrl ->
                val initBytes = fetchBytesSafe(initUrl, refererUrl, userAgent, parsed.initByteRange)
                output.write(initBytes)
                downloadedBytes += initBytes.size
                bytesSinceSpeedCheck += initBytes.size
            }

            parsed.segments.forEachIndexed { idx, seg ->
                if (!scope.isActive) throw CancellationException()
                val rawBytes = fetchBytesSafe(seg.url, refererUrl, userAgent, seg.byteRangeHeader)
                val finalBytes = if (aesKeyBytes != null && aesKeyBytes.size == 16) {
                    decryptAes128Segment(rawBytes, aesKeyBytes, seg.sequenceIndex, parsed.keyIv)
                } else {
                    rawBytes
                }
                output.write(finalBytes)
                downloadedBytes += finalBytes.size
                bytesSinceSpeedCheck += finalBytes.size

                val now = System.currentTimeMillis()
                val elapsedMs = now - lastSpeedCheckMs
                if (elapsedMs >= 250L || idx == totalSegments - 1) {
                    val speed = (bytesSinceSpeedCheck * 1000L) / elapsedMs.coerceAtLeast(1L)
                    val estimatedTotal = ((downloadedBytes.toDouble() / (idx + 1).toDouble()) * totalSegments).toLong()
                    updateTask(taskId) {
                        it.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = estimatedTotal.coerceAtLeast(downloadedBytes),
                            speedBytesPerSec = speed
                        )
                    }
                    lastSpeedCheckMs = now
                    bytesSinceSpeedCheck = 0L
                }
            }
        }

        if (downloadedBytes < 512L) {
            throw IllegalStateException("HLS stream produced empty media data")
        }

        updateTask(taskId) {
            it.copy(downloadedBytes = downloadedBytes, totalBytes = downloadedBytes, speedBytesPerSec = 0L)
        }
        return if (parsed.initSegmentUrl != null) "mp4" else "ts"
    }

    private fun decryptAes128Segment(
        encrypted: ByteArray,
        key: ByteArray,
        mediaSequence: Int,
        explicitIvHex: String?
    ): ByteArray {
        val iv = if (!explicitIvHex.isNullOrBlank()) {
            val clean = explicitIvHex.removePrefix("0x").removePrefix("0X").padStart(32, '0').takeLast(32)
            ByteArray(16) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        } else {
            ByteBuffer.allocate(16).apply {
                putLong(0L)
                putLong(mediaSequence.toLong())
            }.array()
        }
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(encrypted)
    }

    private fun muxVideoAndAudioToMp4(videoFile: File, audioFile: File, outputMp4File: File): Boolean {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            videoExtractor.setDataSource(videoFile.absolutePath)
            audioExtractor.setDataSource(audioFile.absolutePath)

            var videoTrackIndex = -1
            var videoFormat: MediaFormat? = null
            for (i in 0 until videoExtractor.trackCount) {
                val fmt = videoExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    videoTrackIndex = i
                    videoFormat = fmt
                    break
                }
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until audioExtractor.trackCount) {
                val fmt = audioExtractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }

            if (videoTrackIndex < 0 || videoFormat == null || audioTrackIndex < 0 || audioFormat == null) {
                return false
            }

            videoExtractor.selectTrack(videoTrackIndex)
            audioExtractor.selectTrack(audioTrackIndex)

            muxer = MediaMuxer(outputMp4File.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val outVideoTrack = muxer.addTrack(videoFormat)
            val outAudioTrack = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val size = videoExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = videoExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((videoExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outVideoTrack, buffer, info)
                videoExtractor.advance()
            }

            while (true) {
                val size = audioExtractor.readSampleData(buffer, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = audioExtractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((audioExtractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outAudioTrack, buffer, info)
                audioExtractor.advance()
            }

            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun extractAudioTrackWithMuxer(inputVideoFile: File, outputAudioFile: File): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(inputVideoFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outputAudioFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrackIdx = muxer.addTrack(audioFormat)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.flags = if ((extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(muxTrackIdx, buffer, info)
                extractor.advance()
            }
            true
        } catch (_: Exception) {
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun publishToMediaStoreOrFileProvider(
        file: File,
        title: String,
        extension: String,
        mimeType: String,
        isAudio: Boolean
    ): Uri {
        val cleanTitle = UriSecurityValidator.sanitizeDisplayName(title)
            .substringBeforeLast('.')
            .ifBlank { "FirstPlay_Media" }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (isAudio) {
                Environment.DIRECTORY_MUSIC + "/FirstPlay"
            } else {
                Environment.DIRECTORY_MOVIES + "/FirstPlay"
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "$cleanTitle.$extension")
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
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

    private fun buildDirectOptions(
        streamUrl: String,
        mimeType: String,
        ext: String,
        isAudio: Boolean,
        sizeBytes: Long,
        refererUrl: String?
    ): List<DownloadFormatOption> {
        if (isAudio) {
            return listOf(
                DownloadFormatOption(
                    id = "audio_orig",
                    label = "Original Audio (${ext.uppercase(Locale.US)})",
                    qualityBadge = ext.uppercase(Locale.US),
                    streamUrl = streamUrl,
                    mimeType = mimeType,
                    fileExtension = ext,
                    isAudio = true,
                    refererUrl = refererUrl,
                    estimatedBytes = sizeBytes
                )
            )
        }
        val list = mutableListOf(
            DownloadFormatOption(
                id = "video_orig",
                label = "Original Video Quality (${ext.uppercase(Locale.US)})",
                qualityBadge = "HD / Original",
                streamUrl = streamUrl,
                mimeType = mimeType,
                fileExtension = ext,
                isAudio = false,
                refererUrl = refererUrl,
                estimatedBytes = sizeBytes
            )
        )
        if (ext in setOf("mp4", "m4v", "mov")) {
            list += DownloadFormatOption(
                id = "audio_extract",
                label = "Audio Track Only (M4A Offline Extract)",
                qualityBadge = "Audio M4A",
                streamUrl = streamUrl,
                mimeType = "audio/mp4",
                fileExtension = "m4a",
                isAudio = true,
                extractAudioFromVideo = true,
                refererUrl = refererUrl,
                estimatedBytes = if (sizeBytes > 0L) (sizeBytes / 6L).coerceAtLeast(100_000L) else -1L
            )
        }
        return list
    }

    private fun discoverStreamsInHtml(
        html: String,
        baseUrl: String,
        refererUrl: String
    ): List<DownloadFormatOption> {
        val found = linkedMapOf<String, DownloadFormatOption>()

        fun addCandidate(
            rawCandidate: String,
            label: String,
            badge: String,
            isAudioHint: Boolean = false,
            allowWithoutExtension: Boolean = false
        ) {
            val opt = buildCandidateOption(
                rawCandidate = rawCandidate,
                baseUrl = baseUrl,
                refererUrl = refererUrl,
                label = label,
                badge = badge,
                isAudioHint = isAudioHint,
                allowWithoutExtension = allowWithoutExtension
            ) ?: return
            if (opt.streamUrl !in found) {
                found[opt.streamUrl] = opt
            }
        }

        // 1. Meta tags (require explicit video extension or verified non-embed URL)
        val metaTagRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        metaTagRegex.findAll(html).forEach { match ->
            val tag = match.value
            val prop = extractHtmlAttr(tag, "property") ?: extractHtmlAttr(tag, "name") ?: return@forEach
            val content = extractHtmlAttr(tag, "content") ?: return@forEach
            when (prop.lowercase(Locale.US)) {
                "og:video", "og:video:url", "og:video:secure_url", "twitter:player:stream" -> {
                    addCandidate(content, "Video Stream (HD)", "HD Video", allowWithoutExtension = false)
                }
                "og:audio", "og:audio:url", "og:audio:secure_url" -> {
                    addCandidate(content, "Audio Stream", "Audio", isAudioHint = true, allowWithoutExtension = false)
                }
            }
        }

        // 2. HTML5 <video>, <source>, <audio> tags
        val mediaTagRegex = Regex("""<(video|source|audio)\b[^>]*>""", RegexOption.IGNORE_CASE)
        mediaTagRegex.findAll(html).forEach { match ->
            val tagName = match.groupValues[1].lowercase(Locale.US)
            val tag = match.value
            val src = extractHtmlAttr(tag, "src")
                ?: extractHtmlAttr(tag, "data-src")
                ?: extractHtmlAttr(tag, "data-video-src")
                ?: return@forEach
            val typeAttr = extractHtmlAttr(tag, "type")?.lowercase(Locale.US).orEmpty()
            val labelAttr = extractHtmlAttr(tag, "label") ?: extractHtmlAttr(tag, "data-quality")
            val isAudio = tagName == "audio" || typeAttr.startsWith("audio/")
            val badge = labelAttr ?: if (isAudio) "Audio" else "HD Video"
            addCandidate(
                rawCandidate = src,
                label = if (isAudio) "Audio Stream ($badge)" else "HTML5 Video ($badge)",
                badge = badge,
                isAudioHint = isAudio,
                allowWithoutExtension = true
            )
        }

        // 3. Common JSON/JS stream fields in inline scripts
        val jsonFieldSpecs = listOf(
            """"(?:playable_url_quality_hd|hd_src_no_ratelimit|hd_src|browser_native_hd_url|hdUrl|high)"\s*:\s*"([^"]+)"""" to ("HD Video Stream" to "720p/1080p HD"),
            """"(?:playable_url|sd_src_no_ratelimit|sd_src|browser_native_sd_url|sdUrl|low)"\s*:\s*"([^"]+)"""" to ("SD Video Stream" to "360p/480p SD"),
            """"(?:hls_url|hlsUrl|m3u8_url|manifest_url)"\s*:\s*"([^"]+)"""" to ("Adaptive Stream (HLS)" to "HLS Video"),
            """"(?:video_url|videoUrl|media_url|stream_url|download_url|downloadUrl|mp4_url|mp4Url|contentUrl)"\s*:\s*"([^"]+)"""" to ("Direct Video Stream" to "MP4 Video"),
            """"(?:audio_url|audioUrl)"\s*:\s*"([^"]+)"""" to ("Audio Stream" to "Audio"),
            """"(?:url|file|src)"\s*:\s*"(https?:\\?/\\?/[^"]+\.(?:mp4|m3u8|webm|m4v|mov|m4a|mp3)[^"]*)"""" to ("Direct Media Stream" to "Media")
        )
        jsonFieldSpecs.forEach { (pattern, meta) ->
            Regex(pattern, RegexOption.IGNORE_CASE).findAll(html).forEach {
                val isAudioField = meta.second == "Audio"
                addCandidate(it.groupValues[1], meta.first, meta.second, isAudioHint = isAudioField, allowWithoutExtension = true)
            }
        }

        // 4. Fallback scan for explicit direct .mp4 / .m3u8 / .webm / .m4a / .mp3 URLs in script blocks
        Regex("""https?:\\?/\\?/[^\s"'<>\\]+\.(?:mp4|m3u8|webm|m4v|mp3|m4a)(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
            .findAll(html)
            .take(24)
            .forEach { match ->
                addCandidate(match.value, "Media Stream", "Stream", allowWithoutExtension = false)
            }

        return found.values.take(10).toList()
    }

    private fun buildCandidateOption(
        rawCandidate: String,
        baseUrl: String,
        refererUrl: String,
        label: String,
        badge: String,
        isAudioHint: Boolean = false,
        allowWithoutExtension: Boolean = false
    ): DownloadFormatOption? {
        val cleaned = rawCandidate
            .replace("\\/", "/")
            .replace("\\u002F", "/", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\u0025", "%", ignoreCase = true)
            .replace("&amp;", "&")
            .trim()
        if (cleaned.isBlank() || cleaned.startsWith("blob:", ignoreCase = true) || cleaned.startsWith("data:", ignoreCase = true)) {
            return null
        }
        val resolved = runCatching { URL(URL(baseUrl), cleaned).toString() }.getOrNull() ?: return null
        val validated = normalizeAndValidatePublicUrl(resolved) ?: return null
        val lower = validated.lowercase(Locale.US)
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
            lower.endsWith(".webp") || lower.endsWith(".svg") || lower.endsWith(".css") ||
            lower.endsWith(".js") || lower.contains("/embed/") || lower.contains("/player/")
        ) {
            return null
        }

        val pathExt = Uri.parse(validated).lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            .orEmpty()
        val isHls = pathExt == "m3u8" || lower.contains(".m3u8")
        val hasKnownMediaExt = pathExt in videoExtensions || pathExt in audioExtensions || isHls ||
            lower.contains(".mp4") || lower.contains(".webm") || lower.contains(".mp3") || lower.contains(".m4a")

        if (!hasKnownMediaExt && !allowWithoutExtension) return null

        val isAudio = isAudioHint || pathExt in audioExtensions ||
            lower.contains("mime=audio") || lower.contains("mime%3daudio")
        val finalExt = when {
            isHls -> "ts"
            pathExt in videoExtensions || pathExt in audioExtensions -> pathExt
            isAudio -> "m4a"
            else -> "mp4"
        }
        val mime = when {
            isHls -> "application/vnd.apple.mpegurl"
            isAudio -> "audio/$finalExt"
            else -> "video/$finalExt"
        }
        return DownloadFormatOption(
            id = "stream_${validated.hashCode().toUInt()}",
            label = if (isHls && !label.contains("HLS", ignoreCase = true)) "$label (HLS)" else label,
            qualityBadge = badge,
            streamUrl = validated,
            mimeType = mime,
            fileExtension = finalExt,
            isAudio = isAudio,
            isHls = isHls,
            refererUrl = refererUrl
        )
    }

    private suspend fun expandDiscoveredStreams(
        options: List<DownloadFormatOption>,
        refererUrl: String
    ): List<DownloadFormatOption> {
        val result = linkedMapOf<String, DownloadFormatOption>()
        for (opt in options) {
            if (opt.isHls) {
                val hlsExpanded = runCatching {
                    val text = fetchTextSafe(opt.streamUrl, refererUrl)
                    expandHlsOptions(opt.streamUrl, text, refererUrl)
                }.getOrDefault(emptyList())
                if (hlsExpanded.isNotEmpty()) {
                    hlsExpanded.forEach { variant ->
                        result.putIfAbsent(variant.streamUrl, variant)
                    }
                } else {
                    result.putIfAbsent(opt.streamUrl, opt)
                }
            } else {
                result.putIfAbsent(opt.streamUrl, opt)
            }
        }
        val list = result.values.take(8).toMutableList()
        val firstMp4 = list.firstOrNull { !it.isAudio && !it.isHls && it.pairedAudioStreamUrl == null && it.fileExtension in setOf("mp4", "m4v", "mov") }
        if (firstMp4 != null && list.none { it.isAudio }) {
            list += DownloadFormatOption(
                id = "extracted_audio",
                label = "Extract Audio Only (M4A)",
                qualityBadge = "Audio M4A",
                streamUrl = firstMp4.streamUrl,
                mimeType = "audio/mp4",
                fileExtension = "m4a",
                isAudio = true,
                extractAudioFromVideo = true,
                refererUrl = refererUrl
            )
        }
        return list
    }

    private suspend fun filterAndEnrichValidStreams(options: List<DownloadFormatOption>): List<DownloadFormatOption> = coroutineScope {
        options.map { opt ->
            async(Dispatchers.IO) {
                if (opt.extractAudioFromVideo || opt.isHls) {
                    opt
                } else {
                    val primaryProbe = probeStreamMetadata(opt.streamUrl, opt.refererUrl, opt.userAgent)
                    when {
                        primaryProbe.isReachable && !primaryProbe.isHtmlPage -> {
                            opt.copy(
                                estimatedBytes = primaryProbe.length.takeIf { it > 0L } ?: opt.estimatedBytes,
                                mimeType = primaryProbe.mediaMime ?: opt.mimeType
                            )
                        }
                        opt.refererUrl != null -> {
                            val noRefProbe = probeStreamMetadata(opt.streamUrl, null, opt.userAgent)
                            if (noRefProbe.isReachable && !noRefProbe.isHtmlPage) {
                                opt.copy(
                                    refererUrl = null,
                                    estimatedBytes = noRefProbe.length.takeIf { it > 0L } ?: opt.estimatedBytes,
                                    mimeType = noRefProbe.mediaMime ?: opt.mimeType
                                )
                            } else null
                        }
                        else -> null
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private data class SniffResult(val title: String, val options: List<DownloadFormatOption>)

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffStreamsWithWebView(pageUrl: String, fallbackTitle: String): SniffResult {
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            return SniffResult(fallbackTitle, emptyList())
        }
        val deferred = CompletableDeferred<SniffResult>()
        val capturedUrls = CopyOnWriteArrayList<String>()
        var capturedTitle = fallbackTitle
        val mainHandler = Handler(Looper.getMainLooper())
        var webViewRef: WebView? = null

        val result = withTimeoutOrNull(9500L) {
            mainHandler.post {
                runCatching {
                    val webView = WebView(context.applicationContext)
                    webViewRef = webView
                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        mediaPlaybackRequiresUserGesture = false
                        allowFileAccess = false
                        allowContentAccess = false
                        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    }
                    webView.webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (!title.isNullOrBlank()) {
                                capturedTitle = UriSecurityValidator.sanitizeDisplayName(title)
                            }
                        }
                    }
                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val u = request?.url?.toString() ?: return true
                            return normalizeAndValidatePublicUrl(u) == null
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString() ?: return null
                            val cleanUrl = sanitizeCapturedMediaUrl(reqUrl)
                            if (isLikelyMediaNetworkUrl(cleanUrl)) {
                                if (!capturedUrls.contains(cleanUrl)) {
                                    capturedUrls.add(cleanUrl)
                                }
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val js = """
                                (function() {
                                  var out = [];
                                  var els = document.querySelectorAll('video, source, audio');
                                  for (var i = 0; i < els.length; i++) {
                                    var s = els[i].currentSrc || els[i].src || els[i].getAttribute('data-src');
                                    if (s && s.indexOf('http') === 0) out.push(s);
                                  }
                                  return out.join('\n');
                                })();
                            """.trimIndent()
                            view?.evaluateJavascript(js) { raw ->
                                val cleaned = raw.orEmpty()
                                    .trim('"')
                                    .replace("\\n", "\n")
                                    .replace("\\/", "/")
                                cleaned.lines()
                                    .map { it.trim() }
                                    .filter { it.startsWith("http", ignoreCase = true) }
                                    .forEach { if (!capturedUrls.contains(it)) capturedUrls.add(it) }

                                mainHandler.postDelayed({
                                    if (!deferred.isCompleted) {
                                        val opts = capturedUrls.mapIndexedNotNull { idx, u ->
                                            buildCandidateOption(
                                                rawCandidate = u,
                                                baseUrl = pageUrl,
                                                refererUrl = pageUrl,
                                                label = "Detected Stream ${idx + 1}",
                                                badge = if (u.contains(".m3u8", true)) "HLS HD" else "HD Video",
                                                allowWithoutExtension = true
                                            )
                                        }
                                        deferred.complete(SniffResult(capturedTitle, opts))
                                    }
                                }, 2000L)
                            }
                        }
                    }
                    webView.loadUrl(pageUrl)
                }.onFailure {
                    if (!deferred.isCompleted) deferred.complete(SniffResult(fallbackTitle, emptyList()))
                }
            }
            deferred.await()
        }

        mainHandler.post {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
        }

        if (result != null) return result
        val partial = capturedUrls.mapIndexedNotNull { idx, u ->
            buildCandidateOption(
                rawCandidate = u,
                baseUrl = pageUrl,
                refererUrl = pageUrl,
                label = "Detected Stream ${idx + 1}",
                badge = if (u.contains(".m3u8", true)) "HLS HD" else "HD Video",
                allowWithoutExtension = true
            )
        }
        return SniffResult(capturedTitle, partial)
    }

    private fun expandHlsOptions(
        playlistUrl: String,
        playlistText: String,
        refererUrl: String?,
        userAgent: String? = null
    ): List<DownloadFormatOption> {
        if (!playlistText.contains("#EXTM3U", ignoreCase = true)) return emptyList()
        if (playlistText.contains("#EXT-X-STREAM-INF", ignoreCase = true)) {
            val variants = parseMasterHlsVariants(playlistText, playlistUrl)
            return variants.mapIndexed { idx, v ->
                val qualityText = v.resolutionLabel ?: "${(v.bandwidth / 1000).coerceAtLeast(128)} kbps"
                DownloadFormatOption(
                    id = "hls_${idx}_${v.url.hashCode().toUInt()}",
                    label = "Video $qualityText (HLS + Sound)",
                    qualityBadge = qualityText,
                    streamUrl = v.url,
                    mimeType = "application/vnd.apple.mpegurl",
                    fileExtension = "mp4",
                    isAudio = false,
                    isHls = true,
                    refererUrl = refererUrl,
                    pairedAudioStreamUrl = v.audioPlaylistUrl,
                    pairedAudioMimeType = if (v.audioPlaylistUrl != null) "audio/mp4" else null,
                    pairedAudioIsHls = v.audioPlaylistUrl != null,
                    userAgent = userAgent
                )
            }
        }
        return listOf(
            DownloadFormatOption(
                id = "hls_single_${playlistUrl.hashCode().toUInt()}",
                label = "Video Stream (HLS Offline)",
                qualityBadge = "HLS Video",
                streamUrl = playlistUrl,
                mimeType = "application/vnd.apple.mpegurl",
                fileExtension = "ts",
                isAudio = false,
                isHls = true,
                refererUrl = refererUrl,
                userAgent = userAgent
            )
        )
    }

    private data class HlsVariant(
        val url: String,
        val bandwidth: Long,
        val resolutionLabel: String?,
        val audioPlaylistUrl: String?
    )

    private fun parseMasterHlsVariants(playlistText: String, baseUrl: String): List<HlsVariant> {
        val lines = playlistText.lines()
        val audioGroups = mutableMapOf<String, String>()

        // Pass 1: Collect #EXT-X-MEDIA:TYPE=AUDIO URIs per GROUP-ID
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true) &&
                line.contains("TYPE=AUDIO", ignoreCase = true)
            ) {
                val groupId = Regex("""GROUP-ID="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                if (groupId != null && uri != null) {
                    val resolved = runCatching { URL(URL(baseUrl), uri).toString() }.getOrNull()
                    val validated = resolved?.let { normalizeAndValidatePublicUrl(it) }
                    if (validated != null && (line.contains("DEFAULT=YES", true) || groupId !in audioGroups)) {
                        audioGroups[groupId] = validated
                    }
                }
            }
        }

        // Pass 2: Collect stream variants paired with matching audio group
        val variants = mutableListOf<HlsVariant>()
        var pendingBandwidth = 0L
        var pendingResolution: String? = null
        var pendingAudioGroup: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                pendingBandwidth = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val res = Regex("""RESOLUTION=\d+x(\d+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()
                pendingResolution = res?.let { "${it}p" }
                pendingAudioGroup = Regex("""AUDIO="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                val resolved = runCatching { URL(URL(baseUrl), line).toString() }.getOrNull()
                val validated = resolved?.let { normalizeAndValidatePublicUrl(it) }
                if (validated != null) {
                    val audioUrl = pendingAudioGroup?.let { audioGroups[it] } ?: audioGroups.values.firstOrNull()
                    variants += HlsVariant(validated, pendingBandwidth, pendingResolution, audioUrl)
                }
                pendingBandwidth = 0L
                pendingResolution = null
                pendingAudioGroup = null
            }
        }
        return variants.sortedByDescending { it.bandwidth }.distinctBy { it.url }.take(6)
    }

    private data class HlsSegment(
        val url: String,
        val sequenceIndex: Int,
        val byteRangeHeader: String? = null
    )
    private data class ParsedHlsMedia(
        val initSegmentUrl: String?,
        val initByteRange: String?,
        val keyUri: String?,
        val keyIv: String?,
        val segments: List<HlsSegment>
    )

    private fun parseHlsByteRangeHeader(spec: String, lastEndOffset: Long): Pair<String, Long>? {
        val parts = spec.trim().split('@')
        val len = parts.getOrNull(0)?.toLongOrNull() ?: return null
        if (len <= 0L) return null
        val start = parts.getOrNull(1)?.toLongOrNull() ?: lastEndOffset
        val end = start + len - 1L
        return "bytes=$start-$end" to (end + 1L)
    }

    private fun parseMediaHlsSegments(playlistText: String, baseUrl: String): ParsedHlsMedia {
        val lines = playlistText.lines()
        var mediaSequence = 0
        var initUrl: String? = null
        var initByteRange: String? = null
        var keyUri: String? = null
        var keyIv: String? = null
        val segments = mutableListOf<HlsSegment>()
        var currentSeq = 0
        var pendingByteRange: String? = null
        var nextByteRangeOffset = 0L

        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    mediaSequence = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    currentSeq = mediaSequence
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    if (uri != null) {
                        val resolved = runCatching { URL(URL(baseUrl), uri).toString() }.getOrNull()
                        initUrl = resolved?.let { normalizeAndValidatePublicUrl(it) }
                    }
                    val brSpec = Regex("""BYTERANGE="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    if (brSpec != null) {
                        parseHlsByteRangeHeader(brSpec, 0L)?.let { (hdr, _) ->
                            initByteRange = hdr
                        }
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    if (line.contains("METHOD=AES-128", ignoreCase = true)) {
                        val uri = Regex("""URI="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                        if (uri != null) {
                            val resolved = runCatching { URL(URL(baseUrl), uri).toString() }.getOrNull()
                            keyUri = resolved?.let { normalizeAndValidatePublicUrl(it) }
                        }
                        keyIv = Regex("""IV=(0x[0-9a-fA-F]+)""").find(line)?.groupValues?.getOrNull(1)
                    }
                }
                line.startsWith("#EXT-X-BYTERANGE:", ignoreCase = true) -> {
                    val spec = line.substringAfter(':')
                    parseHlsByteRangeHeader(spec, nextByteRangeOffset)?.let { (hdr, nextOffset) ->
                        pendingByteRange = hdr
                        nextByteRangeOffset = nextOffset
                    }
                }
                line.isNotEmpty() && !line.startsWith("#") -> {
                    val resolved = runCatching { URL(URL(baseUrl), line).toString() }.getOrNull()
                    val validated = resolved?.let { normalizeAndValidatePublicUrl(it) }
                    if (validated != null) {
                        segments += HlsSegment(validated, currentSeq++, pendingByteRange)
                    }
                    pendingByteRange = null
                }
            }
        }
        return ParsedHlsMedia(initUrl, initByteRange, keyUri, keyIv, segments)
    }

    private fun extractJsonObjectAfterToken(text: String, token: String): JSONObject? {
        val idx = text.indexOf(token)
        if (idx < 0) return null
        val start = text.indexOf('{', idx + token.length)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until text.length) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\') {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '{') depth++
                else if (ch == '}') {
                    depth--
                    if (depth == 0) {
                        val sub = text.substring(start, i + 1)
                        return runCatching { JSONObject(sub) }.getOrNull()
                    }
                }
            }
        }
        return null
    }

    private fun resolveRedirectUrl(rawUrl: String): String? {
        return runCatching {
            val conn = openSafeConnectionWithRedirects(URL(rawUrl), method = "HEAD", readTimeoutMs = 5000)
            val resolved = conn.url?.toString()
            conn.disconnect()
            resolved
        }.getOrNull()
    }

    private fun extractResolutionNumber(badge: String): Int {
        return Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
            .find(badge)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    private fun extractHtmlAttr(tag: String, attrName: String): String? {
        val regex = Regex("""\b$attrName\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""", RegexOption.IGNORE_CASE)
        val match = regex.find(tag) ?: return null
        return match.groupValues[1].ifEmpty { match.groupValues[2].ifEmpty { match.groupValues[3] } }
            .takeIf { it.isNotBlank() }
    }

    private fun extractHtmlTitle(html: String): String? {
        val metaRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        val ogTitle = metaRegex.findAll(html).firstNotNullOfOrNull { m ->
            val prop = extractHtmlAttr(m.value, "property") ?: extractHtmlAttr(m.value, "name")
            if (prop.equals("og:title", true) || prop.equals("twitter:title", true)) {
                extractHtmlAttr(m.value, "content")
            } else null
        }
        val tagTitle = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)
        val raw = (ogTitle ?: tagTitle)?.replace(Regex("\\s+"), " ")?.trim() ?: return null
        return UriSecurityValidator.sanitizeDisplayName(raw).take(72)
    }

    private fun extractDispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val match = Regex("""filename\*?=(?:UTF-8''|")?([^";\r\n]+)""", RegexOption.IGNORE_CASE).find(header)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun readLimitedText(conn: HttpURLConnection, maxChars: Int): String {
        return conn.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
            val buf = CharArray(16_384)
            val sb = StringBuilder()
            var totalRead = 0
            while (totalRead < maxChars) {
                val read = reader.read(buf)
                if (read <= 0) break
                sb.append(buf, 0, read)
                totalRead += read
            }
            sb.toString()
        }
    }

    private fun fetchTextSafe(urlStr: String, refererUrl: String?, userAgent: String? = null): String {
        val url = URL(normalizeAndValidatePublicUrl(urlStr) ?: throw IllegalArgumentException("Invalid URL"))
        val conn = openSafeConnectionWithRedirects(
            initialUrl = url,
            method = "GET",
            refererUrl = refererUrl,
            customUserAgent = userAgent
        )
        return try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode}")
            }
            readLimitedText(conn, 1_572_864)
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchBytesSafe(
        urlStr: String,
        refererUrl: String?,
        userAgent: String? = null,
        byteRangeHeader: String? = null
    ): ByteArray {
        val url = URL(normalizeAndValidatePublicUrl(urlStr) ?: throw IllegalArgumentException("Invalid URL"))
        val headers = if (!byteRangeHeader.isNullOrBlank()) mapOf("Range" to byteRangeHeader) else emptyMap()
        val conn = openSafeConnectionWithRedirects(
            initialUrl = url,
            method = "GET",
            refererUrl = refererUrl,
            customUserAgent = userAgent,
            acceptIdentity = true,
            extraHeaders = headers
        )
        return try {
            if (conn.responseCode !in 200..299) {
                throw IllegalStateException("HTTP ${conn.responseCode} fetching segment")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private data class ProbeResult(
        val length: Long,
        val mediaMime: String?,
        val isHtmlPage: Boolean,
        val isReachable: Boolean
    )

    private fun parseContentRangeTotal(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        return header.substringAfter('/', "").trim().toLongOrNull()?.takeIf { it > 0L }
    }

    private fun probeStreamMetadata(
        urlStr: String,
        refererUrl: String?,
        userAgent: String? = null
    ): ProbeResult {
        return runCatching {
            val url = URL(urlStr)
            val conn = openSafeConnectionWithRedirects(
                initialUrl = url,
                method = "GET",
                refererUrl = refererUrl,
                connectTimeoutMs = 4500,
                readTimeoutMs = 4500,
                customUserAgent = userAgent,
                acceptIdentity = true,
                extraHeaders = mapOf("Range" to "bytes=0-2047")
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@runCatching ProbeResult(-1L, null, isHtmlPage = false, isReachable = false)
                }
                val ct = conn.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
                if (ct.startsWith("text/html") || ct.startsWith("application/xhtml")) {
                    return@runCatching ProbeResult(-1L, null, isHtmlPage = true, isReachable = false)
                }
                val totalLen = parseContentRangeTotal(conn.getHeaderField("Content-Range"))
                    ?: conn.contentLengthLong.takeIf { it > 0L }
                    ?: -1L
                val sampleBuf = ByteArray(512)
                val bytesRead = conn.inputStream.use { it.read(sampleBuf) }
                if (bytesRead <= 0) {
                    return@runCatching ProbeResult(totalLen, null, isHtmlPage = false, isReachable = false)
                }
                val prefix = String(sampleBuf, 0, bytesRead, Charsets.UTF_8).trimStart().lowercase(Locale.US)
                val looksLikeHtml = prefix.startsWith("<!doctype") ||
                    prefix.startsWith("<html") ||
                    prefix.startsWith("<head") ||
                    prefix.startsWith("<script")
                val mediaMime = ct.takeIf { it.startsWith("video/") || it.startsWith("audio/") }
                ProbeResult(
                    length = totalLen,
                    mediaMime = mediaMime,
                    isHtmlPage = looksLikeHtml,
                    isReachable = !looksLikeHtml
                )
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(ProbeResult(-1L, null, isHtmlPage = false, isReachable = false))
    }

    private fun openSafeConnectionWithRedirects(
        initialUrl: URL,
        method: String,
        refererUrl: String? = null,
        connectTimeoutMs: Int = 8000,
        readTimeoutMs: Int = 15000,
        customUserAgent: String? = null,
        acceptIdentity: Boolean = false,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpURLConnection {
        var current = initialUrl
        val isRobolectric = Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        repeat(6) {
            assertPublicHostSafe(current.host)
            val conn = (current.openConnection() as HttpURLConnection).apply {
                requestMethod = method
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                setRequestProperty(
                    "User-Agent",
                    customUserAgent ?: "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "*/*")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                if (acceptIdentity) {
                    setRequestProperty("Accept-Encoding", "identity")
                }
                if (!refererUrl.isNullOrBlank()) {
                    setRequestProperty("Referer", refererUrl)
                }
                if (customUserAgent == null && !isRobolectric) {
                    runCatching {
                        android.webkit.CookieManager.getInstance().getCookie(current.toString())
                    }.getOrNull()?.takeIf { it.isNotBlank() }?.let { cookie ->
                        setRequestProperty("Cookie", cookie)
                    }
                }
                extraHeaders.forEach { (k, v) ->
                    setRequestProperty(k, v)
                }
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                val nextStr = location?.let { runCatching { URL(current, it).toString() }.getOrNull() }
                    ?.let { normalizeAndValidatePublicUrl(it) }
                    ?: throw IllegalStateException("Blocked unsafe redirect")
                current = URL(nextStr)
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun assertPublicHostSafe(host: String) {
        val addresses = InetAddress.getAllByName(host)
        for (address in addresses) {
            require(
                !address.isLoopbackAddress &&
                    !address.isSiteLocalAddress &&
                    !address.isLinkLocalAddress &&
                    !address.isAnyLocalAddress &&
                    !address.isMulticastAddress
            ) {
                "Private or loopback network hosts are blocked for URL downloads"
            }
        }
    }

    private fun isHlsContent(contentType: String, ext: String, url: String): Boolean {
        return ext == "m3u8" ||
            url.lowercase(Locale.US).contains(".m3u8") ||
            contentType.contains("mpegurl")
    }

    private fun isDirectMediaContent(contentType: String, ext: String): Boolean {
        return contentType.startsWith("video/") ||
            contentType.startsWith("audio/") ||
            ext in videoExtensions ||
            ext in audioExtensions
    }

    private fun guessExtension(mime: String, isAudio: Boolean): String {
        return when {
            mime.contains("webm") -> "webm"
            mime.contains("matroska") -> "mkv"
            mime.contains("mp2t") -> "ts"
            mime.contains("mpeg") -> "mp3"
            mime.contains("ogg") -> "ogg"
            mime.contains("flac") -> "flac"
            isAudio -> "m4a"
            else -> "mp4"
        }
    }

    private fun updateTask(taskId: String, transform: (DownloadTaskItem) -> DownloadTaskItem) {
        updateDownloadsList { list ->
            list.map { if (it.id == taskId) transform(it) else it }
        }
    }

    private fun updateDownloadsList(transform: (List<DownloadTaskItem>) -> List<DownloadTaskItem>) {
        var snapshot: List<DownloadTaskItem> = emptyList()
        _downloads.update { current ->
            val updated = transform(current)
            snapshot = updated
            updated
        }
        scope.launch {
            persistDownloads(snapshot)
        }
    }

    private fun persistDownloads(items: List<DownloadTaskItem>) {
        synchronized(persistLock) {
            runCatching {
                val normalized = items.take(60)
                indexFile.writeText(json.encodeToString(normalized))
            }
        }
    }

    private fun loadPersistedDownloads(): List<DownloadTaskItem> {
        return runCatching {
            if (!indexFile.exists()) return emptyList()
            json.decodeFromString<List<DownloadTaskItem>>(indexFile.readText()).map { item ->
                if (item.status == DownloadItemStatus.DOWNLOADING ||
                    item.status == DownloadItemStatus.QUEUED ||
                    item.status == DownloadItemStatus.CONVERTING_AUDIO ||
                    item.status == DownloadItemStatus.MUXING_AV
                ) {
                    item.copy(status = DownloadItemStatus.FAILED, speedBytesPerSec = 0L)
                } else item
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private val videoExtensions = setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts")
        private val audioExtensions = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav")

        fun normalizeAndValidatePublicUrl(raw: String): String? {
            val trimmed = raw.trim()
            val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                if (trimmed.contains('.') && !trimmed.contains(' ')) "https://$trimmed" else return null
            } else trimmed
            val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "http" && scheme != "https") return null
            if (uri.host.isNullOrBlank()) return null
            return withScheme
        }

        fun sanitizeCapturedMediaUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            val lower = trimmed.lowercase(Locale.US)
            if (!lower.contains("videoplayback") && !lower.contains("bytestart=") && !lower.contains("range=")) {
                return trimmed
            }
            return runCatching {
                val uri = Uri.parse(trimmed)
                val volatileKeys = setOf("range", "rn", "rbuf", "bytestart", "byteend")
                val names = uri.queryParameterNames
                if (names.none { it.lowercase(Locale.US) in volatileKeys }) {
                    return trimmed
                }
                val builder = uri.buildUpon().clearQuery()
                names.forEach { key ->
                    if (key.lowercase(Locale.US) !in volatileKeys) {
                        uri.getQueryParameters(key).forEach { value ->
                            builder.appendQueryParameter(key, value)
                        }
                    }
                }
                builder.build().toString()
            }.getOrDefault(trimmed)
        }

        fun isLikelyMediaNetworkUrl(rawUrl: String): Boolean {
            val lower = rawUrl.lowercase(Locale.US)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            if (lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".png") ||
                lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") ||
                lower.endsWith(".svg") || lower.endsWith(".woff2") ||
                lower.endsWith(".vtt") || lower.endsWith(".srt")
            ) return false
            val path = Uri.parse(lower).lastPathSegment.orEmpty()
            val ext = path.substringAfterLast('.', "")
            return ext in videoExtensions ||
                ext in audioExtensions ||
                ext == "m3u8" ||
                lower.contains(".mp4") ||
                lower.contains(".m3u8") ||
                lower.contains(".webm") ||
                lower.contains(".m4a") ||
                lower.contains(".mp3") ||
                lower.contains("mime=video") ||
                lower.contains("mime=audio") ||
                lower.contains("mime_type=video") ||
                lower.contains("videoplayback")
        }
    }
}
