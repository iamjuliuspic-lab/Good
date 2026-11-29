package com.example.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "videos",
    indices = [Index(value = ["uriString"], unique = true)]
)
data class VideoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uriString: String,
    val title: String,
    val folderName: String,
    val folderUriString: String? = null,
    val mimeType: String = "video/*",
    val mediaType: String = MEDIA_TYPE_VIDEO,
    val artist: String = "",
    val album: String = "",
    val lyrics: String = "",
    val durationMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val resolution: String = "",
    val thumbnailPath: String? = null,
    val addedAtMs: Long = System.currentTimeMillis(),
    val lastPlayedAtMs: Long? = null,
    val isFavorite: Boolean = false,
    val subtitleUriString: String? = null,
    val subtitleLabel: String? = null,
    val subtitleOffsetMs: Long = 0L,
    val profileTag: String = ""
) {
    val isAudio: Boolean
        get() = mediaType == MEDIA_TYPE_AUDIO

    companion object {
        const val MEDIA_TYPE_VIDEO = "VIDEO"
        const val MEDIA_TYPE_AUDIO = "AUDIO"
    }
}
