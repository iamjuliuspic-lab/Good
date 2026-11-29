package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val videoCount: Int = 0,
    val mediaType: String = VideoEntity.MEDIA_TYPE_VIDEO,
    val addedAtMs: Long = System.currentTimeMillis()
)
