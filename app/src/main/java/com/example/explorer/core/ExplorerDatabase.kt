package com.example.explorer.core

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PinnedRootEntity::class,
        BookmarkEntity::class,
        RecentFileEntity::class,
        IndexedFileEntity::class,
        SearchHistoryEntity::class,
        TrashEntryEntity::class,
        AudioPlaylistEntity::class,
        PlaylistItemEntity::class,
        TransferRecordEntity::class,
        NetworkServerEntity::class,
        VaultEntryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ExplorerDatabase : RoomDatabase() {
    abstract fun pinnedRootDao(): PinnedRootDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun recentFileDao(): RecentFileDao
    abstract fun indexedFileDao(): IndexedFileDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun trashDao(): TrashDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun transferDao(): TransferDao
    abstract fun networkServerDao(): NetworkServerDao
    abstract fun vaultDao(): VaultDao

    companion object {
        @Volatile
        private var instance: ExplorerDatabase? = null

        fun getInstance(context: Context): ExplorerDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ExplorerDatabase::class.java,
                    "kryptic_explorer.db"
                ).fallbackToDestructiveMigration(dropAllTables = false).build().also { instance = it }
            }
        }
    }
}
