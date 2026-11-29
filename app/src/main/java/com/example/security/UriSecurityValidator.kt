package com.example.security

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

/**
 * Validates URIs, Intent extras, MIME types, and file extensions to prevent
 * path traversal, remote stream injection, and unsafe file:// exposure.
 */
object UriSecurityValidator {

    private val allowedSchemes = setOf(ContentResolver.SCHEME_CONTENT)

    private val allowedVideoExtensions = setOf(
        "mp4", "mkv", "avi", "webm", "mov", "m4v", "3gp", "flv", "ts", "mts", "wmv"
    )

    private val allowedAudioExtensions = setOf(
        "mp3", "m4a", "aac", "flac", "ogg", "opus", "wav", "wma", "amr", "alac"
    )

    private val allowedSubtitleExtensions = setOf("srt", "vtt")

    private val traversalTokens = listOf("..", "%2e%2e", "%2e.", ".%2e", "\u0000")

    fun isSafeContentUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
        if (scheme !in allowedSchemes) return false
        val raw = uri.toString().lowercase(Locale.US)
        if (traversalTokens.any { raw.contains(it) }) return false
        return !uri.authority.isNullOrBlank()
    }

    fun isSupportedVideoUri(context: Context, uri: Uri?): Boolean {
        if (!isSafeContentUri(uri)) return false
        val safeUri = uri ?: return false
        val mime = runCatching { context.contentResolver.getType(safeUri) }.getOrNull()
        if (mime != null && mime.startsWith("video/", ignoreCase = true)) {
            return true
        }
        val name = queryDisplayName(context, safeUri) ?: safeUri.lastPathSegment.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in allowedVideoExtensions
    }

    fun isSupportedAudioUri(context: Context, uri: Uri?): Boolean {
        if (!isSafeContentUri(uri)) return false
        val safeUri = uri ?: return false
        val mime = runCatching { context.contentResolver.getType(safeUri) }.getOrNull()
        if (mime != null && mime.startsWith("audio/", ignoreCase = true)) {
            return true
        }
        val name = queryDisplayName(context, safeUri) ?: safeUri.lastPathSegment.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in allowedAudioExtensions
    }

    fun isSupportedMediaUri(context: Context, uri: Uri?): Boolean {
        return isSupportedVideoUri(context, uri) || isSupportedAudioUri(context, uri)
    }

    fun isSupportedSubtitleUri(context: Context, uri: Uri?): Boolean {
        if (!isSafeContentUri(uri)) return false
        val safeUri = uri ?: return false
        val mime = runCatching { context.contentResolver.getType(safeUri) }.getOrNull().orEmpty()
        if (mime.equals("application/x-subrip", ignoreCase = true) ||
            mime.equals("text/vtt", ignoreCase = true)
        ) {
            return true
        }
        val name = queryDisplayName(context, safeUri) ?: safeUri.lastPathSegment.orEmpty()
        val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in allowedSubtitleExtensions
    }

    fun sanitizeDisplayName(rawName: String?): String {
        val cleaned = rawName.orEmpty()
            .replace("..", "")
            .replace("/", "_")
            .replace("\\", "_")
            .replace("\u0000", "")
            .trim()
        return cleaned.ifEmpty { "Local Media" }
    }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        if (!isSafeContentUri(uri)) return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    fun extractSafePlayableUriFromIntent(context: Context, intent: Intent?): Uri? {
        if (intent == null) return null
        val candidate = intent.data ?: return null
        return if (isSupportedMediaUri(context, candidate)) candidate else null
    }
}
