package com.example.data

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.security.SecurePreferencesManager
import com.example.security.UriSecurityValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class VideoRepository(
    private val context: Context,
    private val dao: GreenPlayDao,
    private val securePrefs: SecurePreferencesManager
) {

    val allVideos: Flow<List<VideoEntity>> = dao.observeAllByType(VideoEntity.MEDIA_TYPE_VIDEO)
    val allAudioTracks: Flow<List<VideoEntity>> = dao.observeAllByType(VideoEntity.MEDIA_TYPE_AUDIO)
    val allMedia: Flow<List<VideoEntity>> = dao.observeAllVideos()
    val continueWatching: Flow<List<VideoEntity>> = dao.observeContinueWatching()
    val recentlyAdded: Flow<List<VideoEntity>> = dao.observeRecentlyAdded()
    val favorites: Flow<List<VideoEntity>> = dao.observeFavorites()
    val history: Flow<List<VideoEntity>> = dao.observeHistory()
    val videoFolders: Flow<List<FolderEntity>> = dao.observeFoldersByType(VideoEntity.MEDIA_TYPE_VIDEO)
    val audioFolders: Flow<List<FolderEntity>> = dao.observeFoldersByType(VideoEntity.MEDIA_TYPE_AUDIO)
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()
    val playlists: Flow<List<PlaylistWithVideos>> = dao.observePlaylistsWithVideos()

    fun searchVideos(query: String): Flow<List<VideoEntity>> = dao.searchVideos(query.trim())

    fun searchMediaByType(mediaType: String, query: String): Flow<List<VideoEntity>> =
        dao.searchMediaByType(mediaType, query.trim())

    fun observeVideosInFolder(folderUri: String): Flow<List<VideoEntity>> =
        dao.observeVideosInFolder(folderUri)

    fun observeMediaInFolder(folderUri: String, mediaType: String): Flow<List<VideoEntity>> =
        dao.observeMediaInFolder(folderUri, mediaType)

    suspend fun getVideoById(id: Long): VideoEntity? = dao.getVideoById(id)

    suspend fun getVideoByUri(uriString: String): VideoEntity? = dao.getVideoByUri(uriString)

    suspend fun getVideosByIds(ids: List<Long>): List<VideoEntity> = dao.getVideosByIds(ids)

    suspend fun scanDeviceMedia(): Int = withContext(Dispatchers.IO) {
        val profileTag = securePrefs.settingsState.value.localProfileId
        var total = 0

        if (MediaStoreScanner.hasVideoPermission(context)) {
            val videoBatch = MediaStoreScanner.scanDeviceVideos(context, profileTag)
            val currentVideoUris = videoBatch.items.map { it.uriString }.toHashSet()
            val existingVideoUris = dao.getMediaStoreUrisByType(VideoEntity.MEDIA_TYPE_VIDEO)
            val staleVideoUris = existingVideoUris.filterNot { it in currentVideoUris }
            if (staleVideoUris.isNotEmpty()) {
                staleVideoUris.chunked(400).forEach { dao.deleteVideosByUris(it) }
            }

            if (videoBatch.folders.isNotEmpty()) {
                dao.upsertFolders(videoBatch.folders)
                val keepFolderUris = videoBatch.folders.map { it.uriString }
                dao.pruneStaleMediaStoreFolders("mediastore:video:%", keepFolderUris)
            } else {
                dao.deleteFoldersByPrefix("mediastore:video:%")
            }

            val enrichedVideos = enrichMissingVideoThumbnails(videoBatch.items)
            if (enrichedVideos.isNotEmpty()) {
                dao.upsertVideosBatch(enrichedVideos)
                total += enrichedVideos.size
            }
        }

        if (MediaStoreScanner.hasAudioPermission(context)) {
            val audioBatch = MediaStoreScanner.scanDeviceAudio(context, profileTag)
            val currentAudioUris = audioBatch.items.map { it.uriString }.toHashSet()
            val existingAudioUris = dao.getMediaStoreUrisByType(VideoEntity.MEDIA_TYPE_AUDIO)
            val staleAudioUris = existingAudioUris.filterNot { it in currentAudioUris }
            if (staleAudioUris.isNotEmpty()) {
                staleAudioUris.chunked(400).forEach { dao.deleteVideosByUris(it) }
            }

            if (audioBatch.folders.isNotEmpty()) {
                dao.upsertFolders(audioBatch.folders)
                val keepFolderUris = audioBatch.folders.map { it.uriString }
                dao.pruneStaleMediaStoreFolders("mediastore:audio:%", keepFolderUris)
            } else {
                dao.deleteFoldersByPrefix("mediastore:audio:%")
            }

            if (audioBatch.items.isNotEmpty()) {
                dao.upsertVideosBatch(audioBatch.items)
                total += audioBatch.items.size
            }
        }
        total
    }

    private fun enrichMissingVideoThumbnails(items: List<VideoEntity>): List<VideoEntity> {
        var generated = 0
        return items.map { item ->
            if (item.thumbnailPath != null || generated >= 25) {
                item
            } else {
                val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
                val mediaId = uri?.lastPathSegment?.toLongOrNull()
                if (uri != null && mediaId != null) {
                    val thumb = MediaStoreScanner.loadVideoThumbnailCompat(context, uri, mediaId)
                    if (thumb != null) {
                        generated++
                        item.copy(thumbnailPath = thumb)
                    } else item
                } else item
            }
        }
    }

    suspend fun importVideoUris(uris: List<Uri>): List<VideoEntity> = withContext(Dispatchers.IO) {
        val imported = mutableListOf<VideoEntity>()
        val profileTag = securePrefs.settingsState.value.localProfileId

        for (uri in uris) {
            val isVideo = UriSecurityValidator.isSupportedVideoUri(context, uri)
            val isAudio = !isVideo && UriSecurityValidator.isSupportedAudioUri(context, uri)
            if (!isVideo && !isAudio) continue

            takePersistableReadPermission(uri)
            val mediaType = if (isAudio) VideoEntity.MEDIA_TYPE_AUDIO else VideoEntity.MEDIA_TYPE_VIDEO
            val defaultFolder = if (isAudio) "Imported Audio" else "Imported Videos"
            val entity = buildMediaEntity(
                uri = uri,
                mediaType = mediaType,
                folderName = defaultFolder,
                folderUri = "imported:$mediaType",
                profileTag = profileTag
            )
            upsertMediaEntity(entity)
            dao.getVideoByUri(entity.uriString)?.let { imported += it }
        }
        imported
    }

    suspend fun importFolderTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        if (!UriSecurityValidator.isSafeContentUri(treeUri)) return@withContext 0
        takePersistableReadPermission(treeUri)

        val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        val folderName = UriSecurityValidator.sanitizeDisplayName(rootDoc.name)
        val profileTag = securePrefs.settingsState.value.localProfileId
        var videoCount = 0
        var audioCount = 0

        val queue = ArrayDeque<DocumentFile>()
        queue.add(rootDoc)
        var scannedDocs = 0

        while (queue.isNotEmpty() && scannedDocs < 500) {
            val current = queue.removeFirst()
            for (child in current.listFiles()) {
                scannedDocs++
                if (child.isDirectory) {
                    queue.add(child)
                } else if (child.isFile) {
                    val isVideo = UriSecurityValidator.isSupportedVideoUri(context, child.uri)
                    val isAudio = !isVideo && UriSecurityValidator.isSupportedAudioUri(context, child.uri)
                    if (!isVideo && !isAudio) continue

                    val mediaType = if (isAudio) VideoEntity.MEDIA_TYPE_AUDIO else VideoEntity.MEDIA_TYPE_VIDEO
                    val entity = buildMediaEntity(
                        uri = child.uri,
                        mediaType = mediaType,
                        folderName = folderName,
                        folderUri = treeUri.toString(),
                        profileTag = profileTag,
                        fallbackTitle = child.name,
                        fallbackSize = child.length()
                    )
                    upsertMediaEntity(entity)
                    if (isAudio) audioCount++ else videoCount++
                }
            }
        }

        if (videoCount > 0 || audioCount == 0) {
            dao.upsertFolder(
                FolderEntity(
                    uriString = treeUri.toString(),
                    displayName = folderName,
                    videoCount = videoCount,
                    mediaType = VideoEntity.MEDIA_TYPE_VIDEO
                )
            )
        }
        if (audioCount > 0) {
            dao.upsertFolder(
                FolderEntity(
                    uriString = "${treeUri}_audio",
                    displayName = folderName,
                    videoCount = audioCount,
                    mediaType = VideoEntity.MEDIA_TYPE_AUDIO
                )
            )
        }
        videoCount + audioCount
    }

    private suspend fun upsertMediaEntity(entity: VideoEntity) {
        val insertedId = dao.insertVideoIgnore(entity)
        if (insertedId == -1L) {
            dao.updateVideoMetadataByUri(
                uriString = entity.uriString,
                title = entity.title,
                folderName = entity.folderName,
                folderUriString = entity.folderUriString,
                mimeType = entity.mimeType,
                mediaType = entity.mediaType,
                artist = entity.artist,
                album = entity.album,
                durationMs = entity.durationMs,
                fileSizeBytes = entity.fileSizeBytes,
                resolution = entity.resolution,
                thumbnailPath = entity.thumbnailPath
            )
        }
    }

    suspend fun removeFolder(uriString: String) {
        dao.deleteFolder(uriString)
    }

    suspend fun updatePlaybackProgress(videoId: Long, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.updatePlaybackProgress(videoId, positionMs.coerceAtLeast(0L), durationMs.coerceAtLeast(0L), now)
        syncHistoryMetadataToEncryptedPrefs()
    }

    suspend fun toggleFavorite(videoId: Long) = withContext(Dispatchers.IO) {
        val current = dao.getVideoById(videoId) ?: return@withContext
        dao.setFavorite(videoId, !current.isFavorite)
        syncFavoritesMetadataToEncryptedPrefs()
    }

    suspend fun attachSubtitle(videoId: Long, subtitleUri: Uri): Boolean = withContext(Dispatchers.IO) {
        if (!UriSecurityValidator.isSupportedSubtitleUri(context, subtitleUri)) {
            return@withContext false
        }
        takePersistableReadPermission(subtitleUri)
        val label = UriSecurityValidator.sanitizeDisplayName(
            UriSecurityValidator.queryDisplayName(context, subtitleUri)
        )
        dao.attachSubtitle(videoId, subtitleUri.toString(), label)
        true
    }

    suspend fun clearSubtitle(videoId: Long) {
        dao.attachSubtitle(videoId, null, null)
    }

    suspend fun updateSubtitleOffset(videoId: Long, offsetMs: Long) {
        dao.updateSubtitleOffset(videoId, offsetMs.coerceIn(-15_000L, 15_000L))
    }

    suspend fun updateLyrics(videoId: Long, lyrics: String) {
        dao.updateLyrics(videoId, lyrics)
    }

    suspend fun clearHistory() {
        dao.clearWatchHistory()
        securePrefs.clearEncryptedHistoryMetadata()
    }

    suspend fun deleteVideo(videoId: Long) {
        val existing = dao.getVideoById(videoId)
        dao.deleteVideoById(videoId)
        existing?.thumbnailPath?.let { path ->
            runCatching { File(path).delete() }
        }
        syncFavoritesMetadataToEncryptedPrefs()
        syncHistoryMetadataToEncryptedPrefs()
    }

    suspend fun deleteVideosFromDb(ids: List<Long>) {
        if (ids.isEmpty()) return
        val existing = dao.getVideosByIds(ids)
        dao.deleteVideosByIds(ids)
        existing.forEach { item ->
            item.thumbnailPath?.let { path -> runCatching { File(path).delete() } }
        }
        syncFavoritesMetadataToEncryptedPrefs()
        syncHistoryMetadataToEncryptedPrefs()
    }

    suspend fun applyRenamedMediaInDb(
        videoId: Long,
        newTitle: String,
        newUriString: String,
        folderName: String,
        folderUriString: String?
    ) {
        dao.updateRenamedMedia(videoId, newTitle, newUriString, folderName, folderUriString)
        syncFavoritesMetadataToEncryptedPrefs()
    }

    suspend fun createPlaylist(name: String): Long {
        val sanitized = name.trim().take(60)
        if (sanitized.isEmpty()) return -1L
        val profileTag = securePrefs.settingsState.value.localProfileId
        return dao.insertPlaylist(PlaylistEntity(name = sanitized, profileTag = profileTag))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addVideoToPlaylist(playlistId: Long, videoId: Long) {
        dao.addVideoToPlaylist(PlaylistVideoCrossRef(playlistId = playlistId, videoId = videoId))
    }

    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long) {
        dao.removeVideoFromPlaylist(playlistId, videoId)
    }

    private suspend fun syncFavoritesMetadataToEncryptedPrefs() {
        val favs = dao.observeFavorites().first()
        val csv = favs.joinToString("|") { "${it.id}:${it.title}" }
        securePrefs.saveEncryptedFavoritesMetadata(csv)
    }

    private suspend fun syncHistoryMetadataToEncryptedPrefs() {
        val hist = dao.observeHistory().first().take(20)
        val csv = hist.joinToString("|") { "${it.id}:${it.lastPositionMs}/${it.durationMs}" }
        securePrefs.saveEncryptedHistoryMetadata(csv)
    }

    private fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    private fun buildMediaEntity(
        uri: Uri,
        mediaType: String,
        folderName: String,
        folderUri: String?,
        profileTag: String,
        fallbackTitle: String? = null,
        fallbackSize: Long = 0L
    ): VideoEntity {
        val resolver = context.contentResolver
        var displayName = fallbackTitle
        var sizeBytes = fallbackSize

        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && displayName.isNullOrBlank()) {
                            displayName = cursor.getString(nameIdx)
                        }
                        if (sizeIdx >= 0 && sizeBytes <= 0L) {
                            sizeBytes = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }
        }

        val mimeType = runCatching { resolver.getType(uri) }.getOrNull()
            ?: if (mediaType == VideoEntity.MEDIA_TYPE_AUDIO) "audio/mpeg" else "video/mp4"
        var durationMs = 0L
        var resolution = ""
        var artist = ""
        var album = ""
        var thumbPath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (mediaType == VideoEntity.MEDIA_TYPE_VIDEO) {
                val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                if (!w.isNullOrBlank() && !h.isNullOrBlank()) {
                    resolution = "${w}×${h}"
                }
                val framePosUs = if (durationMs > 4000L) 2_000_000L else 0L
                val bitmap = retriever.getFrameAtTime(framePosUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (bitmap != null) {
                    thumbPath = saveThumbnailSafely(uri.toString(), bitmap)
                    bitmap.recycle()
                }
            } else {
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
                val artBytes = retriever.embeddedPicture
                if (artBytes != null && artBytes.isNotEmpty()) {
                    thumbPath = saveAlbumArtSafely(uri.toString(), artBytes)
                }
            }
        } catch (_: Exception) {
            // Gracefully fallback if codec metadata cannot be read
        } finally {
            runCatching { retriever.release() }
        }

        val cleanTitle = UriSecurityValidator.sanitizeDisplayName(displayName)
            .substringBeforeLast('.')
            .ifBlank { UriSecurityValidator.sanitizeDisplayName(displayName) }

        return VideoEntity(
            uriString = uri.toString(),
            title = cleanTitle,
            folderName = folderName,
            folderUriString = folderUri,
            mimeType = mimeType,
            mediaType = mediaType,
            artist = artist,
            album = album,
            durationMs = durationMs,
            fileSizeBytes = sizeBytes,
            resolution = resolution,
            thumbnailPath = thumbPath,
            profileTag = profileTag
        )
    }

    private fun saveThumbnailSafely(uriString: String, bitmap: Bitmap): String? {
        return runCatching {
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val safeName = "thumb_${uriString.hashCode().toUInt()}.jpg"
            val outFile = File(thumbDir, safeName).canonicalFile
            if (!outFile.path.startsWith(thumbDir.canonicalPath + File.separator)) {
                return null
            }
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 78, fos)
            }
            outFile.absolutePath
        }.getOrNull()
    }

    private fun saveAlbumArtSafely(uriString: String, bytes: ByteArray): String? {
        return runCatching {
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val safeName = "art_${uriString.hashCode().toUInt()}.jpg"
            val outFile = File(thumbDir, safeName).canonicalFile
            if (!outFile.path.startsWith(thumbDir.canonicalPath + File.separator)) {
                return null
            }
            FileOutputStream(outFile).use { fos ->
                fos.write(bytes)
            }
            outFile.absolutePath
        }.getOrNull()
    }
}
