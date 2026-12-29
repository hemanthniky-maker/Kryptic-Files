package com.example.explorer.core

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PinnedRootDao {
    @Query("SELECT * FROM pinned_roots ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<PinnedRootEntity>>

    @Query("SELECT * FROM pinned_roots ORDER BY addedAtMs DESC")
    suspend fun getAll(): List<PinnedRootEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PinnedRootEntity)

    @Query("DELETE FROM pinned_roots WHERE treeUri = :treeUri")
    suspend fun deleteByUri(treeUri: String)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE kind = :kind ORDER BY addedAtMs DESC")
    fun observeByKind(kind: String): Flow<List<BookmarkEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM bookmarks WHERE uri = :uri AND kind = 'FAVORITE')")
    fun observeIsFavorite(uri: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE uri = :uri AND kind = :kind")
    suspend fun delete(uri: String, kind: String)
}

@Dao
interface RecentFileDao {
    @Query("SELECT * FROM recent_files ORDER BY openedAtMs DESC LIMIT 80")
    fun observeAll(): Flow<List<RecentFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecentFileEntity)

    @Query("DELETE FROM recent_files WHERE uri = :uri")
    suspend fun delete(uri: String)

    @Query("DELETE FROM recent_files WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("DELETE FROM recent_files")
    suspend fun clearAll()
}

@Dao
interface IndexedFileDao {
    @Query("SELECT * FROM indexed_files ORDER BY lastModifiedMs DESC")
    suspend fun getAll(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE category = :category ORDER BY lastModifiedMs DESC")
    suspend fun getByCategory(category: String): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE sizeBytes >= :minBytes AND isDirectory = 0 ORDER BY sizeBytes DESC")
    suspend fun getLargeFiles(minBytes: Long): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE lastModifiedMs >= :sinceMs AND isDirectory = 0 ORDER BY lastModifiedMs DESC LIMIT 500")
    suspend fun getRecentModified(sinceMs: Long): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND extension = '' ORDER BY lastModifiedMs DESC")
    suspend fun getUnknownFormats(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category IN ('IMAGES','SCREENSHOTS','CAMERA') OR lower(mimeType) LIKE 'image/%') ORDER BY lastModifiedMs DESC")
    suspend fun getImages(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category IN ('VIDEOS','SCREEN_REC') OR lower(mimeType) LIKE 'video/%') ORDER BY lastModifiedMs DESC")
    suspend fun getVideos(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category = 'AUDIO' OR lower(mimeType) LIKE 'audio/%') ORDER BY lastModifiedMs DESC")
    suspend fun getAudio(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category IN ('DOCUMENTS','PDF','TEXT') OR lower(mimeType) LIKE 'text/%' OR lower(mimeType) = 'application/pdf') ORDER BY lastModifiedMs DESC")
    suspend fun getDocuments(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category = 'APKS' OR lower(extension) = 'apk' OR lower(mimeType) = 'application/vnd.android.package-archive') ORDER BY lastModifiedMs DESC")
    suspend fun getApks(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category = 'DOWNLOADS' OR lower(folderPath) LIKE '%download%') ORDER BY lastModifiedMs DESC")
    suspend fun getDownloads(): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE isDirectory = 0 AND (category = :cat OR lower(folderPath) LIKE '%' || lower(:folderToken) || '%') ORDER BY lastModifiedMs DESC")
    suspend fun getByCategoryOrFolder(cat: String, folderToken: String): List<IndexedFileEntity>

    @Query("SELECT * FROM indexed_files WHERE lower(name) LIKE '%' || lower(:term) || '%' OR lower(extension) LIKE '%' || lower(:term) || '%' ORDER BY lastModifiedMs DESC LIMIT 250")
    suspend fun searchByNameOrExt(term: String): List<IndexedFileEntity>

    @Query("SELECT DISTINCT name FROM indexed_files WHERE lower(name) LIKE lower(:prefix) || '%' LIMIT 8")
    suspend fun suggestNames(prefix: String): List<String>

    @Query("SELECT COUNT(*) FROM indexed_files")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<IndexedFileEntity>)

    @Query("DELETE FROM indexed_files WHERE rootTreeUri = :rootTreeUri")
    suspend fun deleteByRoot(rootTreeUri: String)

    @Query("DELETE FROM indexed_files WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM indexed_files WHERE uri IN (:uris)")
    suspend fun deleteByUris(uris: List<String>)

    @Query("DELETE FROM indexed_files")
    suspend fun clearAll()
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history ORDER BY searchedAtMs DESC LIMIT 20")
    fun observeAll(): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query")
    suspend fun delete(query: String)

    @Query("DELETE FROM search_history")
    suspend fun clearAll()
}

@Dao
interface TrashDao {
    @Query("SELECT * FROM trash_entries ORDER BY deletedAtMs DESC")
    fun observeAll(): Flow<List<TrashEntryEntity>>

    @Query("SELECT * FROM trash_entries")
    suspend fun getAll(): List<TrashEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: TrashEntryEntity)

    @Query("DELETE FROM trash_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM trash_entries")
    suspend fun clearAll()
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM audio_playlists ORDER BY createdAtMs DESC")
    fun observePlaylists(): Flow<List<AudioPlaylistEntity>>

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY position ASC")
    fun observeItems(playlistId: String): Flow<List<PlaylistItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: AudioPlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: PlaylistItemEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND trackUri = :trackUri")
    suspend fun removeItem(playlistId: String, trackUri: String)

    @Query("DELETE FROM audio_playlists WHERE id = :id")
    suspend fun deletePlaylist(id: String)

    @Query("DELETE FROM playlist_items WHERE playlistId = :id")
    suspend fun clearPlaylistItems(id: String)
}

@Dao
interface TransferDao {
    @Query("SELECT * FROM transfer_records ORDER BY timestampMs DESC LIMIT 100")
    fun observeAll(): Flow<List<TransferRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: TransferRecordEntity)

    @Query("DELETE FROM transfer_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transfer_records")
    suspend fun clearAll()
}

@Dao
interface NetworkServerDao {
    @Query("SELECT * FROM network_servers ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<NetworkServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: NetworkServerEntity)

    @Query("DELETE FROM network_servers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_entries ORDER BY addedAtMs DESC")
    fun observeAll(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries")
    suspend fun getAll(): List<VaultEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: VaultEntryEntity)

    @Query("DELETE FROM vault_entries WHERE id = :id")
    suspend fun deleteById(id: String)
}
