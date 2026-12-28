package com.example.explorer.core

import android.content.Context
import com.example.explorer.analyzer.AnalyzerRepository
import com.example.explorer.applications.AppsRepository
import com.example.explorer.archives.ArchiveRepository
import com.example.explorer.search.SearchRepository
import com.example.explorer.security.VaultRepository
import com.example.explorer.settings.SettingsRepository
import com.example.explorer.storage.StorageRepository
import com.example.explorer.transfer.LanHttpServer
import com.example.explorer.transfer.RemoteClientRepository
import com.example.explorer.utilities.ImageUtilitiesRepository
import com.example.explorer.utilities.MediaUtilitiesRepository
import com.example.explorer.utilities.PdfUtilitiesRepository

/**
 * Manual dependency container scoped exclusively to Tab 1 (Explorer).
 */
class AppContainer private constructor(context: Context) {
    private val appContext = context.applicationContext

    val database: ExplorerDatabase by lazy { ExplorerDatabase.getInstance(appContext) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }

    val storageRepository: StorageRepository by lazy {
        StorageRepository(
            context = appContext,
            pinnedRootDao = database.pinnedRootDao(),
            bookmarkDao = database.bookmarkDao(),
            recentFileDao = database.recentFileDao(),
            trashDao = database.trashDao()
        )
    }

    val searchRepository: SearchRepository by lazy {
        SearchRepository(
            context = appContext,
            indexedFileDao = database.indexedFileDao(),
            searchHistoryDao = database.searchHistoryDao(),
            pinnedRootDao = database.pinnedRootDao(),
            database = database
        )
    }

    val analyzerRepository: AnalyzerRepository by lazy {
        AnalyzerRepository(
            context = appContext,
            indexedFileDao = database.indexedFileDao()
        )
    }

    val archiveRepository: ArchiveRepository by lazy { ArchiveRepository(appContext) }

    val lanHttpServer: LanHttpServer by lazy {
        LanHttpServer(
            context = appContext,
            transferDao = database.transferDao()
        )
    }

    val remoteClientRepository: RemoteClientRepository by lazy {
        RemoteClientRepository(
            context = appContext,
            serverDao = database.networkServerDao(),
            transferDao = database.transferDao()
        )
    }

    val appsRepository: AppsRepository by lazy { AppsRepository(appContext) }

    val vaultRepository: VaultRepository by lazy {
        VaultRepository(
            context = appContext,
            vaultDao = database.vaultDao(),
            settingsRepository = settingsRepository
        )
    }

    val imageUtilitiesRepository: ImageUtilitiesRepository by lazy { ImageUtilitiesRepository(appContext) }
    val pdfUtilitiesRepository: PdfUtilitiesRepository by lazy { PdfUtilitiesRepository(appContext) }
    val mediaUtilitiesRepository: MediaUtilitiesRepository by lazy { MediaUtilitiesRepository(appContext) }

    companion object {
        @Volatile
        private var instance: AppContainer? = null

        fun getInstance(context: Context): AppContainer {
            return instance ?: synchronized(this) {
                instance ?: AppContainer(context).also { instance = it }
            }
        }
    }
}
