package com.example.security

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Shares app-generated playlist summaries and local media files exclusively through
 * scoped content:// URIs — never exposing raw file:// paths.
 */
object SecureFileShareHelper {

    fun sharePlaylistSummary(
        context: Context,
        playlistName: String,
        videoTitles: List<String>
    ): Intent {
        val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeFileName = playlistName
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .take(32)
            .ifBlank { "playlist" } + "_summary.txt"

        val exportFile = File(exportDir, safeFileName).canonicalFile
        require(exportFile.path.startsWith(exportDir.canonicalPath + File.separator)) {
            "Blocked path traversal in export file"
        }

        val content = buildString {
            appendLine("FirstPlay Offline Playlist: $playlistName")
            appendLine("Items: ${videoTitles.size}")
            appendLine("---")
            videoTitles.forEachIndexed { index, title ->
                appendLine("${index + 1}. $title")
            }
        }
        exportFile.writeText(content)

        val authority = "${context.packageName}.fileprovider"
        val contentUri = FileProvider.getUriForFile(context, authority, exportFile)

        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, playlistName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun getFileProviderUri(context: Context, file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun buildMultipleFilesShareIntent(context: Context, uris: List<Uri>): Intent {
        val safeUris = ArrayList(uris.filter { UriSecurityValidator.isSafeContentUri(it) })
        return if (safeUris.size <= 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                safeUris.firstOrNull()?.let { uri ->
                    putExtra(Intent.EXTRA_STREAM, uri)
                    val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
                    if (!mime.isNullOrBlank()) type = mime
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, safeUris)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun buildSafeMediaShareIntent(context: Context, uris: List<Uri>): Intent? {
        val filesRoot = runCatching { context.filesDir.canonicalPath + File.separator }.getOrNull()
        val resolved = ArrayList<Uri>()
        uris.forEach { uri ->
            when {
                UriSecurityValidator.isSafeContentUri(uri) -> resolved.add(uri)
                uri.scheme.equals("file", ignoreCase = true) && filesRoot != null -> {
                    val path = uri.path ?: return@forEach
                    val candidate = runCatching { File(path).canonicalFile }.getOrNull() ?: return@forEach
                    if (candidate.exists() && candidate.path.startsWith(filesRoot)) {
                        runCatching { getFileProviderUri(context, candidate) }.getOrNull()?.let { resolved.add(it) }
                    }
                }
            }
        }
        if (resolved.isEmpty()) return null
        return buildMultipleFilesShareIntent(context, resolved)
    }
}
