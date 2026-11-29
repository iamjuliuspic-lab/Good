package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface GreenPlayDao {

    @Query("SELECT * FROM videos ORDER BY addedAtMs DESC")
    fun observeAllVideos(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE mediaType = :mediaType ORDER BY addedAtMs DESC")
    fun observeAllByType(mediaType: String): Flow<List<VideoEntity>>

    @Query(
        "SELECT * FROM videos WHERE lastPlayedAtMs IS NOT NULL AND lastPositionMs > 0 " +
            "ORDER BY lastPlayedAtMs DESC LIMIT 20"
    )
    fun observeContinueWatching(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos ORDER BY addedAtMs DESC LIMIT 30")
    fun observeRecentlyAdded(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isFavorite = 1 ORDER BY lastPlayedAtMs DESC, addedAtMs DESC")
    fun observeFavorites(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE lastPlayedAtMs IS NOT NULL ORDER BY lastPlayedAtMs DESC")
    fun observeHistory(): Flow<List<VideoEntity>>

    @Query(
        "SELECT * FROM videos WHERE (title LIKE '%' || :query || '%' " +
            "OR folderName LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%') ORDER BY addedAtMs DESC"
    )
    fun searchVideos(query: String): Flow<List<VideoEntity>>

    @Query(
        "SELECT * FROM videos WHERE mediaType = :mediaType AND (title LIKE '%' || :query || '%' " +
            "OR folderName LIKE '%' || :query || '%' " +
            "OR artist LIKE '%' || :query || '%') ORDER BY addedAtMs DESC"
    )
    fun searchMediaByType(mediaType: String, query: String): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE id = :id LIMIT 1")
    suspend fun getVideoById(id: Long): VideoEntity?

    @Query("SELECT * FROM videos WHERE uriString = :uriString LIMIT 1")
    suspend fun getVideoByUri(uriString: String): VideoEntity?

    @Query("SELECT * FROM videos WHERE folderUriString = :folderUriString ORDER BY title ASC")
    fun observeVideosInFolder(folderUriString: String): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE folderUriString = :folderUriString AND mediaType = :mediaType ORDER BY title ASC")
    fun observeMediaInFolder(folderUriString: String, mediaType: String): Flow<List<VideoEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideoIgnore(video: VideoEntity): Long

    @Query(
        "UPDATE videos SET title = :title, folderName = :folderName, folderUriString = :folderUriString, " +
            "mimeType = :mimeType, mediaType = :mediaType, artist = :artist, album = :album, " +
            "durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, " +
            "fileSizeBytes = CASE WHEN :fileSizeBytes > 0 THEN :fileSizeBytes ELSE fileSizeBytes END, " +
            "resolution = CASE WHEN :resolution != '' THEN :resolution ELSE resolution END, " +
            "thumbnailPath = COALESCE(:thumbnailPath, thumbnailPath) " +
            "WHERE uriString = :uriString"
    )
    suspend fun updateVideoMetadataByUri(
        uriString: String,
        title: String,
        folderName: String,
        folderUriString: String?,
        mimeType: String,
        mediaType: String,
        artist: String,
        album: String,
        durationMs: Long,
        fileSizeBytes: Long,
        resolution: String,
        thumbnailPath: String?
    )

    @Query(
        "UPDATE videos SET lastPositionMs = :positionMs, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END, " +
            "lastPlayedAtMs = :playedAtMs WHERE id = :videoId"
    )
    suspend fun updatePlaybackProgress(
        videoId: Long,
        positionMs: Long,
        durationMs: Long,
        playedAtMs: Long
    )

    @Query("UPDATE videos SET isFavorite = :isFavorite WHERE id = :videoId")
    suspend fun setFavorite(videoId: Long, isFavorite: Boolean)

    @Query("UPDATE videos SET subtitleUriString = :subtitleUri, subtitleLabel = :label, subtitleOffsetMs = 0 WHERE id = :videoId")
    suspend fun attachSubtitle(videoId: Long, subtitleUri: String?, label: String?)

    @Query("UPDATE videos SET subtitleOffsetMs = :offsetMs WHERE id = :videoId")
    suspend fun updateSubtitleOffset(videoId: Long, offsetMs: Long)

    @Query("UPDATE videos SET lyrics = :lyrics WHERE id = :videoId")
    suspend fun updateLyrics(videoId: Long, lyrics: String)

    @Query("UPDATE videos SET lastPlayedAtMs = NULL, lastPositionMs = 0")
    suspend fun clearWatchHistory()

    @Query("SELECT * FROM videos WHERE id IN (:ids)")
    suspend fun getVideosByIds(ids: List<Long>): List<VideoEntity>

    @Query("UPDATE videos SET title = :title, uriString = :newUriString, folderName = :folderName, folderUriString = :folderUriString WHERE id = :id")
    suspend fun updateRenamedMedia(
        id: Long,
        title: String,
        newUriString: String,
        folderName: String,
        folderUriString: String?
    )

    @Query("DELETE FROM videos WHERE id = :videoId")
    suspend fun deleteVideoById(videoId: Long)

    @Query("DELETE FROM videos WHERE id IN (:ids)")
    suspend fun deleteVideosByIds(ids: List<Long>)

    @Query("SELECT uriString FROM videos WHERE mediaType = :mediaType AND uriString LIKE 'content://media/%'")
    suspend fun getMediaStoreUrisByType(mediaType: String): List<String>

    @Query("DELETE FROM videos WHERE uriString IN (:uris)")
    suspend fun deleteVideosByUris(uris: List<String>)

    @Query("DELETE FROM folders WHERE uriString LIKE :prefix AND uriString NOT IN (:keepUris)")
    suspend fun pruneStaleMediaStoreFolders(prefix: String, keepUris: List<String>)

    @Query("DELETE FROM folders WHERE uriString LIKE :prefix")
    suspend fun deleteFoldersByPrefix(prefix: String)

    @Query("SELECT * FROM folders ORDER BY addedAtMs DESC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE mediaType = :mediaType ORDER BY displayName ASC")
    fun observeFoldersByType(mediaType: String): Flow<List<FolderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: FolderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolders(folders: List<FolderEntity>)

    @Transaction
    suspend fun upsertVideosBatch(videos: List<VideoEntity>) {
        for (entity in videos) {
            val insertedId = insertVideoIgnore(entity)
            if (insertedId == -1L) {
                updateVideoMetadataByUri(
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
    }

    @Query("DELETE FROM folders WHERE uriString = :uriString")
    suspend fun deleteFolder(uriString: String)

    @Transaction
    @Query("SELECT * FROM playlists ORDER BY createdAtMs DESC")
    fun observePlaylistsWithVideos(): Flow<List<PlaylistWithVideos>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addVideoToPlaylist(crossRef: PlaylistVideoCrossRef)

    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long)
}
