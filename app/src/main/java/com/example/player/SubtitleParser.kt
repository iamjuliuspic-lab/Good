package com.example.player

import android.content.Context
import android.net.Uri
import com.example.security.UriSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

/**
 * Parses local SRT and WebVTT subtitle files safely with a strict 5 MB read cap
 * to prevent memory exhaustion on malformed files.
 */
object SubtitleParser {

    private const val MAX_SUBTITLE_BYTES = 5 * 1024 * 1024

    private val timecodeRegex = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[,.](\d{3})"""
    )

    private val htmlTagRegex = Regex("<[^>]+>")

    suspend fun parse(context: Context, uri: Uri): List<SubtitleCue> = withContext(Dispatchers.IO) {
        if (!UriSecurityValidator.isSupportedSubtitleUri(context, uri)) {
            return@withContext emptyList()
        }

        val rawLines = mutableListOf<String>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var totalChars = 0
                    var line = reader.readLine()
                    while (line != null && totalChars < MAX_SUBTITLE_BYTES) {
                        totalChars += line.length + 1
                        rawLines.add(line)
                        line = reader.readLine()
                    }
                }
            }
        }

        if (rawLines.isEmpty()) return@withContext emptyList()
        parseLines(rawLines)
    }

    fun parseLines(lines: List<String>): List<SubtitleCue> {
        val cues = mutableListOf<SubtitleCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim().removePrefix("\uFEFF")
            val match = timecodeRegex.find(line)
            if (match != null) {
                val startMs = parseTimestampMs(
                    match.groupValues[1],
                    match.groupValues[2],
                    match.groupValues[3],
                    match.groupValues[4]
                )
                val endMs = parseTimestampMs(
                    match.groupValues[5],
                    match.groupValues[6],
                    match.groupValues[7],
                    match.groupValues[8]
                )
                i++
                val textBuilder = StringBuilder()
                while (i < lines.size && lines[i].isNotBlank()) {
                    val cleaned = lines[i].replace(htmlTagRegex, "").trim()
                    if (cleaned.isNotEmpty()) {
                        if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                        textBuilder.append(cleaned)
                    }
                    i++
                }
                val text = textBuilder.toString()
                if (text.isNotEmpty() && endMs >= startMs) {
                    cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = text))
                }
            } else {
                i++
            }
        }
        return cues
    }

    fun findActiveCue(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long): String? {
        if (cues.isEmpty()) return null
        val target = positionMs - offsetMs
        for (cue in cues) {
            if (target in cue.startMs..cue.endMs) {
                return cue.text
            }
        }
        return null
    }

    private fun parseTimestampMs(h: String, m: String, s: String, ms: String): Long {
        val hours = h.toLongOrNull() ?: 0L
        val minutes = m.toLongOrNull() ?: 0L
        val seconds = s.toLongOrNull() ?: 0L
        val millis = ms.toLongOrNull() ?: 0L
        return ((hours * 3600L) + (minutes * 60L) + seconds) * 1000L + millis
    }
}
