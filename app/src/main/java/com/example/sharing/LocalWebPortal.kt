package com.example.sharing

import com.example.security.UriSecurityValidator
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

internal object LocalWebPortal {

    private const val STREAM_CHUNK_BYTES = 256 * 1024

    fun renderPinPromptHtml(deviceName: String, invalidPin: Boolean): String {
        val safeName = escapeHtml(deviceName)
        val errBanner = if (invalidPin) {
            """<div class="err">Incorrect PIN. Check the 6-digit PIN shown on the sender screen.</div>"""
        } else ""
        return """<!doctype html>
<html lang="en"><head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>FirstPlay Share • $safeName</title>
<style>
  body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:#0D1C15;color:#EBF7EE;display:flex;min-height:100vh;align-items:center;justify-content:center;padding:20px;box-sizing:border-box}
  .card{width:100%;max-width:390px;background:#13281E;border:1px solid #2A5B40;border-radius:20px;padding:24px;box-shadow:0 16px 40px rgba(0,0,0,.35)}
  h1{margin:0 0 6px;font-size:22px;color:#5CE092}
  p{margin:0 0 18px;font-size:14px;color:#B4D4C0}
  input{width:100%;box-sizing:border-box;font-size:22px;letter-spacing:6px;text-align:center;padding:12px;border-radius:12px;border:1px solid #357050;background:#0D1C15;color:#FFF;margin-bottom:14px}
  button{width:100%;padding:13px;border:0;border-radius:12px;background:#1EA85B;color:#FFF;font-size:16px;font-weight:700;cursor:pointer}
  .err{background:#4A1A1A;border:1px solid #C64545;color:#FFD6D6;padding:10px 12px;border-radius:10px;font-size:13px;margin-bottom:14px}
</style>
</head><body>
<div class="card">
  <h1>FirstPlay Wi-Fi Share</h1>
  <p>Enter the 6-digit PIN shown on <strong>$safeName</strong> to download or send files.</p>
  $errBanner
  <form method="GET" action="/">
    <input type="tel" name="pin" maxlength="6" placeholder="123456" required autofocus/>
    <button type="submit">Connect</button>
  </form>
</div>
</body></html>"""
    }

    fun renderPortalHtml(
        deviceName: String,
        pin: String,
        files: List<ShareableFileItem>
    ): String {
        val safeName = escapeHtml(deviceName)
        val encodedPin = URLEncoder.encode(pin, "UTF-8")
        val rows = if (files.isEmpty()) {
            """<div class="empty">No outgoing files selected on $safeName yet. You can upload files directly to this phone below!</div>"""
        } else {
            files.joinToString("\n") { item ->
                val fName = escapeHtml(item.name)
                val fSize = formatBytes(item.sizeBytes)
                val href = "/file/${item.index}?pin=$encodedPin"
                """<div class="row">
  <div class="meta">
    <div class="fname">$fName</div>
    <div class="fsize">$fSize</div>
  </div>
  <a class="btn" href="$href" download="${escapeHtml(UriSecurityValidator.sanitizeDisplayName(item.name))}">Download</a>
</div>"""
            }
        }
        val downloadAllScriptUrls = files.joinToString(",") { "'/file/${it.index}?pin=$encodedPin'" }
        val downloadAllBtn = if (files.size > 1) {
            """<button class="btn-sec" type="button" onclick="downloadAll()">Download All (${files.size})</button>"""
        } else ""

        return """<!doctype html>
<html lang="en"><head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>FirstPlay Share • $safeName</title>
<style>
  body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:#0D1C15;color:#EBF7EE;padding:18px;box-sizing:border-box}
  .wrap{max-width:720px;margin:0 auto}
  .hdr{background:#13281E;border:1px solid #2A5B40;border-radius:18px;padding:18px;margin-bottom:14px}
  h1{margin:0 0 4px;font-size:21px;color:#5CE092}
  .sub{font-size:13px;color:#B4D4C0}
  .card{background:#13281E;border:1px solid #2A5B40;border-radius:18px;padding:16px;margin-bottom:14px}
  .card-top{display:flex;justify-content:space-between;align-items:center;gap:10px;margin-bottom:10px}
  h2{margin:0;font-size:16px}
  .row{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:11px 0;border-top:1px solid #1F4432}
  .row:first-child{border-top:0}
  .meta{min-width:0;flex:1}
  .fname{font-weight:600;word-break:break-word}
  .fsize{font-size:12px;color:#9FC5B0;margin-top:2px}
  .btn,.btn-sec{display:inline-block;padding:9px 14px;border-radius:10px;text-decoration:none;font-weight:700;font-size:13px;border:0;cursor:pointer;white-space:nowrap}
  .btn{background:#1EA85B;color:#fff}
  .btn-sec{background:#214734;color:#8EF0B8;border:1px solid #357050}
  .empty{font-size:13px;color:#B4D4C0;padding:8px 0}
  .drop{border:2px dashed #357050;border-radius:14px;padding:16px;text-align:center;margin-top:8px;background:#0F2219}
  input[type=file]{width:100%;margin:8px 0 12px;color:#CBE6D6}
  .prog{display:none;margin-top:10px;background:#0D1C15;border-radius:8px;overflow:hidden;height:10px}
  .bar{height:100%;width:0;background:#32D578;transition:width .15s}
  .msg{font-size:13px;margin-top:8px;color:#8EF0B8}
</style>
</head><body>
<div class="wrap">
  <div class="hdr">
    <h1>FirstPlay Fast Share</h1>
    <div class="sub">Connected to $safeName • Offline Wi-Fi / Hotspot Portal</div>
  </div>
  <div class="card">
    <div class="card-top">
      <h2>Files on $safeName (${files.size})</h2>
      $downloadAllBtn
    </div>
    $rows
  </div>
  <div class="card">
    <h2>Send Files to $safeName</h2>
    <div class="drop">
      <form id="upForm" method="POST" action="/upload?pin=$encodedPin" enctype="multipart/form-data">
        <input id="fileInput" type="file" name="files" multiple required/>
        <button class="btn" type="submit" style="width:100%;padding:12px;font-size:15px">Upload Selected Files</button>
      </form>
      <div class="prog" id="progBox"><div class="bar" id="progBar"></div></div>
      <div class="msg" id="upMsg">Supports Videos, Audio, APKs, Photos, and Any Document.</div>
    </div>
  </div>
</div>
<script>
function downloadAll(){
  var urls=[$downloadAllScriptUrls];
  urls.forEach(function(u,idx){
    setTimeout(function(){
      var a=document.createElement('a');
      a.href=u;a.download='';document.body.appendChild(a);a.click();document.body.removeChild(a);
    }, idx*550);
  });
}
(function(){
  var form=document.getElementById('upForm');
  var inp=document.getElementById('fileInput');
  var progBox=document.getElementById('progBox');
  var progBar=document.getElementById('progBar');
  var msg=document.getElementById('upMsg');
  if(!window.XMLHttpRequest||!window.FormData) return;
  form.addEventListener('submit',function(ev){
    if(!inp.files||!inp.files.length) return;
    ev.preventDefault();
    var fd=new FormData();
    for(var i=0;i<inp.files.length;i++){fd.append('files',inp.files[i]);}
    var xhr=new XMLHttpRequest();
    xhr.open('POST', form.action, true);
    progBox.style.display='block';
    xhr.upload.onprogress=function(e){
      if(e.lengthComputable){
        var pct=Math.round((e.loaded*100)/e.total);
        progBar.style.width=pct+'%';
        msg.textContent='Uploading '+pct+'% ('+Math.round(e.loaded/1048576)+' / '+Math.round(e.total/1048576)+' MB)';
      }
    };
    xhr.onload=function(){
      if(xhr.status>=200&&xhr.status<300){
        progBar.style.width='100%';
        msg.textContent='Uploaded '+inp.files.length+' file(s) safely to FirstPlay!';
        form.reset();
      } else {
        msg.textContent='Upload failed (HTTP '+xhr.status+')';
      }
    };
    xhr.onerror=function(){msg.textContent='Connection interrupted during upload.';};
    xhr.send(fd);
  });
})();
</script>
</body></html>"""
    }

    fun renderUploadSuccessHtml(uploadedCount: Int, pin: String): String {
        val backHref = "/?pin=${URLEncoder.encode(pin, "UTF-8")}"
        return """<!doctype html>
<html><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>Upload Complete</title>
<style>body{font-family:system-ui,sans-serif;background:#0D1C15;color:#EBF7EE;padding:24px;text-align:center}a{color:#5CE092;font-weight:700}</style>
</head><body>
<h2>Uploaded $uploadedCount file(s) to FirstPlay!</h2>
<p><a href="$backHref">Back to FirstPlay Share Portal</a></p>
</body></html>"""
    }

    /**
     * Streams a `multipart/form-data` request body without loading files into memory.
     * Supports arbitrary number of file parts and splits boundaries safely across buffer reads.
     */
    fun streamMultipartUploads(
        rawInput: InputStream,
        contentLength: Long,
        boundary: String,
        onOpenPartTarget: (fileName: String, mimeType: String) -> Pair<OutputStream, (Long) -> Unit>,
        onCleanupFailedPart: () -> Unit
    ): Int {
        val bounded = if (contentLength >= 0L) BoundedInputStream(rawInput, contentLength) else rawInput
        val stream = BufferedWindowStream(bounded)
        val initialBoundary = "--$boundary".toByteArray(Charsets.US_ASCII)
        val partDelimiter = "\r\n--$boundary".toByteArray(Charsets.US_ASCII)

        // Advance past preamble to the first "--boundary"
        val foundStart = stream.discardUntilMarker(initialBoundary)
        if (!foundStart) return 0

        var savedCount = 0
        while (true) {
            val nextTwo = stream.peekExact(2) ?: break
            if (nextTwo[0] == '-'.code.toByte() && nextTwo[1] == '-'.code.toByte()) {
                break // Closing "--boundary--"
            }
            if (nextTwo[0] == '\r'.code.toByte() && nextTwo[1] == '\n'.code.toByte()) {
                stream.consume(2)
            } else if (nextTwo[0] == '\n'.code.toByte()) {
                stream.consume(1)
            }

            val partHeadersRaw = stream.readHeadersBlock() ?: break
            val dispositionLine = partHeadersRaw.lines().firstOrNull {
                it.startsWith("Content-Disposition:", ignoreCase = true)
            }.orEmpty()
            val partMime = partHeadersRaw.lines().firstOrNull {
                it.startsWith("Content-Type:", ignoreCase = true)
            }?.substringAfter(':')?.trim().orEmpty().ifBlank { "application/octet-stream" }

            val rawFileName = extractMultipartFilename(dispositionLine)
            if (rawFileName.isNullOrBlank()) {
                val skipped = stream.discardUntilMarker(partDelimiter)
                if (!skipped) break
                continue
            }

            val cleanName = UriSecurityValidator.sanitizeDisplayName(rawFileName)
            var outStream: OutputStream? = null
            var bytesWritten = 0L
            try {
                val (os, commit) = onOpenPartTarget(cleanName, partMime)
                outStream = os
                val completed = stream.copyUntilMarker(partDelimiter) { chunk, offset, len ->
                    os.write(chunk, offset, len)
                    bytesWritten += len
                }
                os.flush()
                os.close()
                outStream = null
                if (!completed) {
                    onCleanupFailedPart()
                    throw IOException("Incomplete upload for $cleanName")
                }
                commit(bytesWritten)
                savedCount++
            } catch (e: Exception) {
                runCatching { outStream?.close() }
                onCleanupFailedPart()
                throw e
            }
        }
        return savedCount
    }

    private fun extractMultipartFilename(headerLine: String): String? {
        val utf8Match = Regex("""filename\*\s*=\s*UTF-8''([^;\r\n]+)""", RegexOption.IGNORE_CASE)
            .find(headerLine)
            ?.groupValues
            ?.getOrNull(1)
        if (!utf8Match.isNullOrBlank()) {
            return runCatching { URLDecoder.decode(utf8Match.trim(), "UTF-8") }.getOrNull()
        }
        val standardMatch = Regex("""filename\s*=\s*"([^"]*)"""", RegexOption.IGNORE_CASE)
            .find(headerLine)
            ?.groupValues
            ?.getOrNull(1)
            ?: Regex("""filename\s*=\s*([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(headerLine)
                ?.groupValues
                ?.getOrNull(1)
                ?.trim()
        return standardMatch?.takeIf { it.isNotBlank() }?.substringAfterLast('/')?.substringAfterLast('\\')
    }

    private fun escapeHtml(text: String): String {
        return buildString(text.length) {
            for (ch in text) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }
    }

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private var remaining: Long
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b != -1) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val maxRead = minOf(len.toLong(), remaining).toInt()
            val r = delegate.read(b, off, maxRead)
            if (r > 0) remaining -= r
            return r
        }
    }

    private class BufferedWindowStream(private val inp: InputStream) {
        private var buf = ByteArray(STREAM_CHUNK_BYTES + 256)
        private var len = 0
        private var eof = false

        private fun fillMore(): Boolean {
            if (eof) return false
            if (len == buf.size) return true
            val read = inp.read(buf, len, buf.size - len)
            if (read == -1) {
                eof = true
                return false
            }
            len += read
            return true
        }

        private fun consumeFront(count: Int) {
            if (count <= 0) return
            val keep = (len - count).coerceAtLeast(0)
            if (keep > 0) {
                System.arraycopy(buf, count, buf, 0, keep)
            }
            len = keep
        }

        fun peekExact(count: Int): ByteArray? {
            while (len < count && !eof) {
                fillMore()
            }
            if (len < count) return null
            return buf.copyOfRange(0, count)
        }

        fun consume(count: Int) {
            var remaining = count
            while (remaining > 0) {
                if (len == 0 && !fillMore()) break
                val step = minOf(remaining, len)
                consumeFront(step)
                remaining -= step
            }
        }

        fun readHeadersBlock(): String? {
            val out = ByteArrayOutputStream(512)
            var p3 = 0
            var p2 = 0
            var p1 = 0
            while (true) {
                if (len == 0 && !fillMore()) return null
                if (len == 0) return null
                val b = buf[0].toInt() and 0xFF
                consumeFront(1)
                out.write(b)
                if (out.size() > 16 * 1024) throw IOException("Multipart part header too large")
                if (p3 == '\r'.code && p2 == '\n'.code && p1 == '\r'.code && b == '\n'.code) {
                    return out.toString(Charsets.UTF_8.name())
                }
                p3 = p2
                p2 = p1
                p1 = b
            }
        }

        fun discardUntilMarker(marker: ByteArray): Boolean {
            return copyUntilMarker(marker) { _, _, _ -> }
        }

        fun copyUntilMarker(
            marker: ByteArray,
            onChunk: (ByteArray, Int, Int) -> Unit
        ): Boolean {
            while (true) {
                val matchIdx = indexOfBytes(buf, len, marker)
                if (matchIdx >= 0) {
                    if (matchIdx > 0) {
                        onChunk(buf, 0, matchIdx)
                    }
                    consumeFront(matchIdx + marker.size)
                    return true
                }
                val safeFlush = (len - (marker.size - 1)).coerceAtLeast(0)
                if (safeFlush > 0) {
                    onChunk(buf, 0, safeFlush)
                    consumeFront(safeFlush)
                }
                if (!fillMore()) {
                    return false
                }
            }
        }

        private fun indexOfBytes(haystack: ByteArray, haystackLen: Int, needle: ByteArray): Int {
            if (needle.isEmpty() || haystackLen < needle.size) return -1
            val first = needle[0]
            val maxStart = haystackLen - needle.size
            var i = 0
            while (i <= maxStart) {
                if (haystack[i] == first) {
                    var matched = true
                    for (j in 1 until needle.size) {
                        if (haystack[i + j] != needle[j]) {
                            matched = false
                            break
                        }
                    }
                    if (matched) return i
                }
                i++
            }
            return -1
        }
    }
}
