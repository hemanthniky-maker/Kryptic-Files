package com.example.explorer.core

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "pinned_roots")
data class PinnedRootEntity(
    @PrimaryKey val treeUri: String,
    val rootDocumentId: String,
    val displayName: String,
    val storageType: String, // INTERNAL, SD_CARD, USB_OTG, SHORTCUT
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey val uri: String,
    val parentTreeUri: String?,
    val documentId: String,
    val label: String,
    val isDirectory: Boolean,
    val kind: String, // FAVORITE, BOOKMARK, SHORTCUT
    val mimeType: String,
    val extensionBadge: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "recent_files")
data class RecentFileEntity(
    @PrimaryKey val uri: String,
    val displayName: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val parentTreeUri: String?,
    val documentId: String,
    val openedAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "indexed_files",
    indices = [
        Index("name"),
        Index("extension"),
        Index("category"),
        Index("rootTreeUri")
    ]
)
data class IndexedFileEntity(
    @PrimaryKey val uri: String,
    val documentId: String,
    val rootTreeUri: String,
    val folderPath: String,
    val name: String,
    val extension: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val isHidden: Boolean,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val lastModifiedMs: Long,
    val category: String, // IMAGES, VIDEOS, AUDIO, DOCUMENTS, DOWNLOADS, APKS, ARCHIVES, PDF, TEXT, SCREENSHOTS, CAMERA, SCREEN_REC, WHATSAPP, TELEGRAM, BLUETOOTH, OTHER
    val sourceKind: String, // SAF, MEDIASTORE
    val indexedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "search_history")
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    val filterSummary: String,
    val searchedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "trash_entries")
data class TrashEntryEntity(
    @PrimaryKey val id: String,
    val originalUri: String,
    val originalParentTreeUri: String?,
    val originalParentDocumentId: String?,
    val originalName: String,
    val mimeType: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val storageKind: String, // SAF_VAULT, MEDIASTORE_TRASH
    val blobPath: String?,
    val deletedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "audio_playlists")
data class AudioPlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "trackUri"]
)
data class PlaylistItemEntity(
    val playlistId: String,
    val trackUri: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val position: Int
)

@Entity(tableName = "transfer_records")
data class TransferRecordEntity(
    @PrimaryKey val id: String,
    val protocol: String, // WIFI, FTP, SFTP, SMB
    val direction: String, // UPLOAD, DOWNLOAD
    val fileName: String,
    val localUri: String,
    val remotePath: String,
    val bytesTotal: Long,
    val bytesTransferred: Long,
    val status: String, // COMPLETED, FAILED, PAUSED, CANCELLED
    val errorMessage: String?,
    val timestampMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "network_servers")
data class NetworkServerEntity(
    @PrimaryKey val id: String,
    val alias: String,
    val protocol: String, // FTP, SFTP, SMB
    val host: String,
    val port: Int,
    val username: String,
    val encryptedPassword: String, // AndroidKeyStore AES-GCM Base64
    val basePath: String,
    val shareName: String = "", // For SMB
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_entries")
data class VaultEntryEntity(
    @PrimaryKey val id: String,
    val originalName: String,
    val extension: String,
    val mimeType: String,
    val sizeBytes: Long,
    val originalUri: String?,
    val originalParentTreeUri: String?,
    val originalParentDocumentId: String?,
    val encryptedBlobPath: String,
    val addedAtMs: Long = System.currentTimeMillis()
)
