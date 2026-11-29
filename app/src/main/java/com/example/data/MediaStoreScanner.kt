package com.example.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.content.ContextCompat
import com.example.security.UriSecurityValidator
import java.io.File
import java.io.FileOutputStream

data class ScannedMediaBatch(
    val items: List<VideoEntity>,
    val folders: List<FolderEntity>
)

object MediaStoreScanner {

    fun hasVideoPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasAudioPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun requiredMediaPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun scanDeviceVideos(context: Context, profileTag: String): ScannedMediaBatch {
        if (!hasVideoPermission(context)) return ScannedMediaBatch(emptyList(), emptyList())
        val items = mutableListOf<VideoEntity>()
        val folderCounts = linkedMapOf<String, Pair<String, Int>>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.WIDTH,
            MediaStore.Video.Media.HEIGHT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.BUCKET_ID)
                add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndex(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Video.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Video.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
                val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
                val bucketIdCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                } else -1
                val bucketNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext() && items.size < 5000) {
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val rawName = if (nameCol >= 0) cursor.getString(nameCol) else null
                    val cleanTitle = UriSecurityValidator.sanitizeDisplayName(rawName)
                        .substringBeforeLast('.')
                        .ifBlank { UriSecurityValidator.sanitizeDisplayName(rawName) }
                    val durMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val addedSec = if (dateCol >= 0) cursor.getLong(dateCol).coerceAtLeast(0L) else 0L
                    val addedMs = if (addedSec > 0L) addedSec * 1000L else System.currentTimeMillis()
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "video/mp4"
                    val w = if (widthCol >= 0) cursor.getInt(widthCol) else 0
                    val h = if (heightCol >= 0) cursor.getInt(heightCol) else 0
                    val resolution = if (w > 0 && h > 0) "${w}×${h}" else ""
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) else null
                    val folderName = UriSecurityValidator.sanitizeDisplayName(
                        if (bucketNameCol >= 0) cursor.getString(bucketNameCol) else "Device Videos"
                    ).ifBlank { "Device Videos" }
                    val folderKey = "mediastore:video:${bucketId ?: folderName}"

                    val existingCount = folderCounts[folderKey]?.second ?: 0
                    folderCounts[folderKey] = folderName to (existingCount + 1)

                    val thumbPath = existingCachedThumbPath(context, id)

                    items += VideoEntity(
                        uriString = contentUri.toString(),
                        title = cleanTitle,
                        folderName = folderName,
                        folderUriString = folderKey,
                        mimeType = mime,
                        mediaType = VideoEntity.MEDIA_TYPE_VIDEO,
                        durationMs = durMs,
                        fileSizeBytes = sizeBytes,
                        resolution = resolution,
                        thumbnailPath = thumbPath,
                        addedAtMs = addedMs,
                        profileTag = profileTag
                    )
                }
            }
        }

        val folders = folderCounts.map { (key, pair) ->
            FolderEntity(
                uriString = key,
                displayName = pair.first,
                videoCount = pair.second,
                mediaType = VideoEntity.MEDIA_TYPE_VIDEO
            )
        }
        return ScannedMediaBatch(items, folders)
    }

    fun scanDeviceAudio(context: Context, profileTag: String): ScannedMediaBatch {
        if (!hasAudioPermission(context)) return ScannedMediaBatch(emptyList(), emptyList())
        val items = mutableListOf<VideoEntity>()
        val folderCounts = linkedMapOf<String, Pair<String, Int>>()

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.IS_MUSIC
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.BUCKET_ID)
                add(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
            }
        }.toTypedArray()

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val displayCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val bucketIdCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_ID)
                } else -1
                val bucketNameCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                } else -1

                while (cursor.moveToNext() && items.size < 5000) {
                    val durMs = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val rawTitle = (if (titleCol >= 0) cursor.getString(titleCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: (if (displayCol >= 0) cursor.getString(displayCol) else null)
                    val cleanTitle = UriSecurityValidator.sanitizeDisplayName(rawTitle)
                        .substringBeforeLast('.')
                        .ifBlank { UriSecurityValidator.sanitizeDisplayName(rawTitle) }
                    val artist = (if (artistCol >= 0) cursor.getString(artistCol) else null)
                        ?.takeIf { !it.equals("<unknown>", ignoreCase = true) }
                        ?.trim()
                        .orEmpty()
                    val album = (if (albumCol >= 0) cursor.getString(albumCol) else null)
                        ?.takeIf { !it.equals("<unknown>", ignoreCase = true) }
                        ?.trim()
                        .orEmpty()
                    val sizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                    val addedSec = if (dateCol >= 0) cursor.getLong(dateCol).coerceAtLeast(0L) else 0L
                    val addedMs = if (addedSec > 0L) addedSec * 1000L else System.currentTimeMillis()
                    val mime = (if (mimeCol >= 0) cursor.getString(mimeCol) else null) ?: "audio/mpeg"
                    val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) else null
                    val rawFolder = (if (bucketNameCol >= 0) cursor.getString(bucketNameCol) else null)
                        ?: album.takeIf { it.isNotBlank() }
                        ?: "Device Audio"
                    val folderName = UriSecurityValidator.sanitizeDisplayName(rawFolder)
                    val folderKey = "mediastore:audio:${bucketId ?: folderName}"

                    val existingCount = folderCounts[folderKey]?.second ?: 0
                    folderCounts[folderKey] = folderName to (existingCount + 1)

                    items += VideoEntity(
                        uriString = contentUri.toString(),
                        title = cleanTitle,
                        folderName = folderName,
                        folderUriString = folderKey,
                        mimeType = mime,
                        mediaType = VideoEntity.MEDIA_TYPE_AUDIO,
                        artist = artist,
                        album = album,
                        durationMs = durMs,
                        fileSizeBytes = sizeBytes,
                        addedAtMs = addedMs,
                        profileTag = profileTag
                    )
                }
            }
        }

        val folders = folderCounts.map { (key, pair) ->
            FolderEntity(
                uriString = key,
                displayName = pair.first,
                videoCount = pair.second,
                mediaType = VideoEntity.MEDIA_TYPE_AUDIO
            )
        }
        return ScannedMediaBatch(items, folders)
    }

    fun existingCachedThumbPath(context: Context, mediaId: Long): String? {
        return runCatching {
            val thumbDir = File(context.filesDir, "thumbs")
            val outFile = File(thumbDir, "ms_thumb_${mediaId}.jpg").canonicalFile
            if (!outFile.path.startsWith(thumbDir.canonicalPath + File.separator)) return null
            if (outFile.exists() && outFile.length() > 0L) outFile.absolutePath else null
        }.getOrNull()
    }

    fun loadVideoThumbnailCompat(context: Context, uri: Uri, mediaId: Long): String? {
        return runCatching {
            val thumbDir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val safeName = "ms_thumb_${mediaId}.jpg"
            val outFile = File(thumbDir, safeName).canonicalFile
            if (!outFile.path.startsWith(thumbDir.canonicalPath + File.separator)) return null
            if (outFile.exists() && outFile.length() > 0L) return outFile.absolutePath

            val bmp: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(480, 270), null)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver,
                    mediaId,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            }
            if (bmp != null) {
                FileOutputStream(outFile).use { fos ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 76, fos)
                }
                bmp.recycle()
                outFile.absolutePath
            } else null
        }.getOrNull()
    }
}
