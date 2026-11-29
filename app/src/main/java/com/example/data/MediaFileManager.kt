package com.example.data

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.security.SecureFileShareHelper
import com.example.security.UriSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class DeleteMode {
    TRASH,
    PERMANENT
}

sealed class MediaDestination {
    abstract val displayName: String

    data class StandardFolder(
        override val displayName: String,
        val relativePath: String
    ) : MediaDestination()

    data class SafTree(
        override val displayName: String,
        val treeUri: Uri
    ) : MediaDestination()
}

sealed interface PendingMediaConfirmation {
    data class DeleteItems(
        val items: List<VideoEntity>,
        val mode: DeleteMode,
        val postCopySuccessCount: Int = 0,
        val destinationName: String? = null
    ) : PendingMediaConfirmation

    data class RenameItem(
        val item: VideoEntity,
        val newBaseName: String
    ) : PendingMediaConfirmation
}

sealed interface MediaFileOpResult {
    data class Success(val count: Int, val primaryLabel: String = "") : MediaFileOpResult
    data class RequiresConfirmation(
        val intentSender: IntentSender,
        val pending: PendingMediaConfirmation
    ) : MediaFileOpResult
    data class Failure(val reason: String) : MediaFileOpResult
}

class MediaFileManager(private val context: Context) {

    fun standardDestinations(isAudioTab: Boolean): List<MediaDestination.StandardFolder> {
        return if (isAudioTab) {
            listOf(
                MediaDestination.StandardFolder("Music / FirstPlay", "${Environment.DIRECTORY_MUSIC}/FirstPlay"),
                MediaDestination.StandardFolder("Music", Environment.DIRECTORY_MUSIC),
                MediaDestination.StandardFolder("Download", Environment.DIRECTORY_DOWNLOADS)
            )
        } else {
            listOf(
                MediaDestination.StandardFolder("Movies / FirstPlay", "${Environment.DIRECTORY_MOVIES}/FirstPlay"),
                MediaDestination.StandardFolder("Movies", Environment.DIRECTORY_MOVIES),
                MediaDestination.StandardFolder("Download", Environment.DIRECTORY_DOWNLOADS),
                MediaDestination.StandardFolder("DCIM / Camera", "${Environment.DIRECTORY_DCIM}/Camera")
            )
        }
    }

    suspend fun requestDelete(
        items: List<VideoEntity>,
        mode: DeleteMode,
        postCopySuccessCount: Int = 0,
        destinationName: String? = null
    ): MediaFileOpResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext MediaFileOpResult.Success(0)
        val resolver = context.contentResolver
        val mediaStoreUris = items.mapNotNull { item ->
            val uri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: return@mapNotNull null
            if (isMediaStoreUri(uri)) uri else null
        }
        val otherItems = items.filterNot { item ->
            val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
            uri != null && isMediaStoreUri(uri)
        }

        if (mediaStoreUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sender = runCatching {
                if (mode == DeleteMode.TRASH) {
                    MediaStore.createTrashRequest(resolver, mediaStoreUris, true).intentSender
                } else {
                    MediaStore.createDeleteRequest(resolver, mediaStoreUris).intentSender
                }
            }.getOrNull()

            if (sender != null) {
                return@withContext MediaFileOpResult.RequiresConfirmation(
                    intentSender = sender,
                    pending = PendingMediaConfirmation.DeleteItems(
                        items = items,
                        mode = mode,
                        postCopySuccessCount = postCopySuccessCount,
                        destinationName = destinationName
                    )
                )
            }
        }

        // Fallback for API <= 29 or non-MediaStore URIs
        var deletedCount = 0
        for (item in mediaStoreUris) {
            try {
                val rows = resolver.delete(item, null, null)
                if (rows > 0) deletedCount++
            } catch (sec: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                    return@withContext MediaFileOpResult.RequiresConfirmation(
                        intentSender = sec.userAction.actionIntent.intentSender,
                        pending = PendingMediaConfirmation.DeleteItems(
                            items = items,
                            mode = mode,
                            postCopySuccessCount = postCopySuccessCount,
                            destinationName = destinationName
                        )
                    )
                }
            }
        }

        deletedCount += deleteNonMediaStoreItems(otherItems, mode)
        MediaFileOpResult.Success(deletedCount.coerceAtLeast(items.size))
    }

    suspend fun deleteNonMediaStoreItems(items: List<VideoEntity>, mode: DeleteMode): Int =
        withContext(Dispatchers.IO) {
            if (mode != DeleteMode.PERMANENT) {
                // Standard delete for SAF/external documents removes from app library without erasing source
                return@withContext items.size
            }
            val resolver = context.contentResolver
            var count = 0
            for (item in items) {
                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: continue
                val internalFile = resolveInternalFileProviderFile(uri)
                if (internalFile != null) {
                    if (internalFile.delete()) count++
                } else {
                    val docDeleted = runCatching {
                        DocumentFile.fromSingleUri(context, uri)?.delete() == true
                    }.getOrDefault(false)
                    if (docDeleted) {
                        count++
                    } else {
                        val rows = runCatching { resolver.delete(uri, null, null) }.getOrDefault(0)
                        if (rows > 0) count++
                    }
                }
            }
            count
        }

    suspend fun renameMedia(
        video: VideoEntity,
        rawNewBaseName: String,
        allowConfirmationPrompt: Boolean = true
    ): MediaFileOpResult = withContext(Dispatchers.IO) {
        val cleanBase = UriSecurityValidator.sanitizeDisplayName(rawNewBaseName)
            .substringBeforeLast('.')
            .ifBlank { UriSecurityValidator.sanitizeDisplayName(rawNewBaseName) }
        val uri = runCatching { Uri.parse(video.uriString) }.getOrNull()
            ?: return@withContext MediaFileOpResult.Failure("Invalid URI")
        val ext = resolveFileExtension(uri, video.mimeType, video.isAudio)
        val newDisplayName = "$cleanBase.$ext"

        if (isMediaStoreUri(uri)) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.TITLE, cleanBase)
                }
            }
            try {
                val updated = resolver.update(uri, values, null, null)
                if (updated > 0) {
                    return@withContext MediaFileOpResult.Success(1, cleanBase)
                }
            } catch (sec: SecurityException) {
                if (allowConfirmationPrompt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sender = runCatching {
                        MediaStore.createWriteRequest(resolver, listOf(uri)).intentSender
                    }.getOrNull()
                    if (sender != null) {
                        return@withContext MediaFileOpResult.RequiresConfirmation(
                            intentSender = sender,
                            pending = PendingMediaConfirmation.RenameItem(video, cleanBase)
                        )
                    }
                } else if (allowConfirmationPrompt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    sec is RecoverableSecurityException
                ) {
                    return@withContext MediaFileOpResult.RequiresConfirmation(
                        intentSender = sec.userAction.actionIntent.intentSender,
                        pending = PendingMediaConfirmation.RenameItem(video, cleanBase)
                    )
                }
            }
        } else {
            val internalFile = resolveInternalFileProviderFile(uri)
            if (internalFile != null && internalFile.exists()) {
                val target = File(internalFile.parentFile, newDisplayName)
                if (internalFile.renameTo(target)) {
                    val newUri = SecureFileShareHelper.getFileProviderUri(context, target)
                    return@withContext MediaFileOpResult.Success(1, "$cleanBase||${newUri}")
                }
            } else {
                val doc = DocumentFile.fromSingleUri(context, uri)
                if (doc != null && doc.renameTo(newDisplayName)) {
                    return@withContext MediaFileOpResult.Success(1, "$cleanBase||${doc.uri}")
                }
            }
        }

        // Always allow updating library display title even if underlying provider is read-only
        MediaFileOpResult.Success(1, cleanBase)
    }

    suspend fun copyMediaToDestination(
        items: List<VideoEntity>,
        destination: MediaDestination
    ): List<Pair<VideoEntity, Uri>> = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val copied = mutableListOf<Pair<VideoEntity, Uri>>()

        for (item in items) {
            val srcUri = runCatching { Uri.parse(item.uriString) }.getOrNull() ?: continue
            val ext = resolveFileExtension(srcUri, item.mimeType, item.isAudio)
            val cleanBase = UriSecurityValidator.sanitizeDisplayName(item.title)
                .substringBeforeLast('.')
                .ifBlank { UriSecurityValidator.sanitizeDisplayName(item.title) }
            val uniqueSuffix = System.currentTimeMillis().toString().takeLast(4)
            val fileName = "${cleanBase}_${uniqueSuffix}.$ext"
            val mime = item.mimeType.takeIf { it.contains("/") && !it.endsWith("/*") }
                ?: if (item.isAudio) "audio/$ext" else "video/$ext"

            val destUri: Uri? = when (destination) {
                is MediaDestination.StandardFolder -> {
                    copyToMediaStoreFolder(srcUri, fileName, mime, item.isAudio, destination.relativePath)
                }
                is MediaDestination.SafTree -> {
                    copyToSafTree(srcUri, fileName, mime, destination.treeUri)
                }
            }
            if (destUri != null) {
                copied += item to destUri
            }
        }
        copied
    }

    private fun copyToMediaStoreFolder(
        srcUri: Uri,
        fileName: String,
        mimeType: String,
        isAudio: Boolean,
        relativePath: String
    ): Uri? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val collection = if (isAudio) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            return runCatching {
                val destUri = resolver.insert(collection, values) ?: return null
                val copiedOk = resolver.openInputStream(srcUri)?.use { inp ->
                    resolver.openOutputStream(destUri)?.use { out ->
                        inp.copyTo(out)
                    } != null
                } ?: false
                if (!copiedOk) {
                    resolver.delete(destUri, null, null)
                    return null
                }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(destUri, values, null, null)
                destUri
            }.getOrNull()
        } else {
            val baseDir = Environment.getExternalStoragePublicDirectory(
                if (relativePath.startsWith(Environment.DIRECTORY_DOWNLOADS)) Environment.DIRECTORY_DOWNLOADS
                else if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
            )
            val subDir = if (relativePath.contains("/")) {
                File(baseDir, relativePath.substringAfter("/"))
            } else baseDir
            subDir.mkdirs()
            val outFile = File(subDir, fileName)
            val ok = runCatching {
                resolver.openInputStream(srcUri)?.use { inp ->
                    outFile.outputStream().use { out -> inp.copyTo(out) }
                    true
                } ?: false
            }.getOrDefault(false)
            return if (ok) SecureFileShareHelper.getFileProviderUri(context, outFile) else null
        }
    }

    private fun copyToSafTree(
        srcUri: Uri,
        fileName: String,
        mimeType: String,
        treeUri: Uri
    ): Uri? {
        val resolver = context.contentResolver
        val treeDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        val created = treeDoc.createFile(mimeType, fileName) ?: return null
        val ok = runCatching {
            resolver.openInputStream(srcUri)?.use { inp ->
                resolver.openOutputStream(created.uri)?.use { out ->
                    inp.copyTo(out)
                    true
                } ?: false
            } ?: false
        }.getOrDefault(false)
        if (!ok) {
            runCatching { created.delete() }
            return null
        }
        return created.uri
    }

    private fun resolveInternalFileProviderFile(uri: Uri): File? {
        if (uri.authority != "${context.packageName}.fileprovider") return null
        val segs = uri.pathSegments ?: return null
        if (segs.size < 2) return null
        val subPath = segs.drop(1).joinToString(File.separator)
        val base = context.filesDir.canonicalFile
        val candidate = File(base, subPath).canonicalFile
        return if (candidate.path.startsWith(base.path + File.separator)) candidate else null
    }

    private fun resolveFileExtension(uri: Uri, mimeType: String, isAudio: Boolean): String {
        val name = UriSecurityValidator.queryDisplayName(context, uri) ?: uri.lastPathSegment.orEmpty()
        val extFromName = name.substringAfterLast('.', "").lowercase(Locale.US)
        if (extFromName.length in 2..5 && extFromName.all { it.isLetterOrDigit() }) {
            return extFromName
        }
        val lowerMime = mimeType.lowercase(Locale.US)
        return when {
            lowerMime.contains("webm") -> "webm"
            lowerMime.contains("matroska") -> "mkv"
            lowerMime.contains("mpeg") && isAudio -> "mp3"
            lowerMime.contains("flac") -> "flac"
            lowerMime.contains("ogg") -> "ogg"
            isAudio -> "m4a"
            else -> "mp4"
        }
    }

    private fun isMediaStoreUri(uri: Uri): Boolean {
        return uri.scheme == "content" && uri.authority == MediaStore.AUTHORITY
    }
}
