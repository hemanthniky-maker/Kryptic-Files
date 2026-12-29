package com.example.ui

import android.app.Application
import android.content.Intent
import android.database.ContentObserver
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.FileObserver
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExplorerRepository
import com.example.explorer.core.AppContainer
import com.example.explorer.storage.TrashCleanupWorker
import java.io.File
import com.example.explorer.search.CategoryTotals
import com.example.explorer.storage.ClipboardMode
import com.example.explorer.storage.ConflictResolution
import com.example.explorer.storage.DirectStorageHelper
import com.example.explorer.storage.DirectVolumeRoot
import com.example.explorer.storage.FileClipboard
import com.example.explorer.storage.FileProperties
import com.example.explorer.storage.MovedFileUndoRecord
import com.example.explorer.storage.StorageVolumeInfo
import com.example.explorer.storage.StorageVolumesHelper
import com.example.explorer.ui.ExplorerSubRoute
import com.example.model.BreadcrumbNode
import com.example.model.ExplorerItem
import com.example.model.ExplorerLocation
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerUiState
import com.example.model.ExplorerViewMode
import com.example.model.PinnedFolder
import com.example.util.FileHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ExplorerUndoAction {
    data class DeleteCopied(val createdPaths: List<String>) : ExplorerUndoAction
    data class RevertMove(val pairs: List<MovedFileUndoRecord>) : ExplorerUndoAction
    data class RestoreTrash(
        val entryIds: List<String> = emptyList(),
        val mediaStoreUris: List<Uri> = emptyList()
    ) : ExplorerUndoAction
}

sealed interface ExplorerEvent {
    data class ShowMessage(
        val message: String,
        val undoAction: ExplorerUndoAction? = null
    ) : ExplorerEvent
    data class RequestMediaStoreDelete(
        val intentSender: android.content.IntentSender,
        val targetKeys: List<String>
    ) : ExplorerEvent
}

data class ExplorerDashboardCounts(
    val recents: Int = 0,
    val trash: Int = 0,
    val vault: Int = 0,
    val indexed: Int = 0
)

class ExplorerViewModel(application: Application) : AndroidViewModel(application) {

    val container: AppContainer = AppContainer.getInstance(application)

    private val _uiState = MutableStateFlow(ExplorerUiState())
    val uiState: StateFlow<ExplorerUiState> = _uiState.asStateFlow()

    private val _subRouteStack = MutableStateFlow<List<ExplorerSubRoute>>(emptyList())
    val subRoute: StateFlow<ExplorerSubRoute> = _subRouteStack
        .combine(MutableStateFlow(Unit)) { stack, _ -> stack.lastOrNull() ?: ExplorerSubRoute.None }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ExplorerSubRoute.None)

    private val _gridColumns = MutableStateFlow(3)
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _refreshSignal = MutableStateFlow(0)
    val refreshSignal: StateFlow<Int> = _refreshSignal.asStateFlow()

    private val _volumes = MutableStateFlow<List<StorageVolumeInfo>>(emptyList())
    val volumes: StateFlow<List<StorageVolumeInfo>> = _volumes.asStateFlow()

    private val _showHidden = MutableStateFlow(false)
    val showHidden: StateFlow<Boolean> = _showHidden.asStateFlow()

    private val _openInternally = MutableStateFlow(true)
    val openInternally: StateFlow<Boolean> = _openInternally.asStateFlow()

    private val _propertiesTarget = MutableStateFlow<FileProperties?>(null)
    val propertiesTarget: StateFlow<FileProperties?> = _propertiesTarget.asStateFlow()

    private val _showNewTextFileDialog = MutableStateFlow(false)
    val showNewTextFileDialog: StateFlow<Boolean> = _showNewTextFileDialog.asStateFlow()

    private val _isPasting = MutableStateFlow(false)
    val isPasting: StateFlow<Boolean> = _isPasting.asStateFlow()

    private val _hasFullStorageAccess = MutableStateFlow(DirectStorageHelper.hasFullStorageAccess(application))
    val hasFullStorageAccess: StateFlow<Boolean> = _hasFullStorageAccess.asStateFlow()

    private val _directVolumes = MutableStateFlow<List<DirectVolumeRoot>>(emptyList())
    val directVolumes: StateFlow<List<DirectVolumeRoot>> = _directVolumes.asStateFlow()

    private val _categoryTotals = MutableStateFlow(CategoryTotals())
    val categoryTotals: StateFlow<CategoryTotals> = _categoryTotals.asStateFlow()

    private val _recentCarouselItems = MutableStateFlow<List<ExplorerItem>>(emptyList())
    val recentCarouselItems: StateFlow<List<ExplorerItem>> = _recentCarouselItems.asStateFlow()

    private val _recentModifiedUris = MutableStateFlow<Set<String>>(emptySet())
    private var appliedInitialViewPrefs = false

    private var folderLoadJob: Job? = null
    private var reindexJob: Job? = null
    private var folderWatchDebounceJob: Job? = null
    private var activeFileObserver: FileObserver? = null
    private var watchedFolderPath: String? = null
    private var lastReindexMs: Long = 0L

    private val mediaObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean, uri: Uri?) {
            scheduleBackgroundReindex(delayMs = 550L)
        }
    }

    val clipboard: StateFlow<FileClipboard?> = container.storageRepository.clipboard

    val counts: StateFlow<ExplorerDashboardCounts> = combine(
        container.storageRepository.recentsFlow,
        _recentModifiedUris,
        container.storageRepository.trashFlow,
        container.vaultRepository.entriesFlow,
        container.searchRepository.indexedCountFlow
    ) { recents, modUris, trash, vault, indexed ->
        val unionCount = (modUris + recents.map { it.uri }).size
        ExplorerDashboardCounts(
            recents = unionCount,
            trash = trash.size,
            vault = vault.size,
            indexed = indexed
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExplorerDashboardCounts())

    private val _events = Channel<ExplorerEvent>(Channel.BUFFERED)
    val events: Flow<ExplorerEvent> = _events.receiveAsFlow()

    private var pendingTrashDirectSafIds: List<String> = emptyList()
    private var pendingTrashMediaUris: List<Uri> = emptyList()
    private var pendingWasUntrash: Boolean = false

    private fun emitEvent(event: ExplorerEvent) {
        _events.trySend(event)
    }

    init {
        viewModelScope.launch {
            container.settingsRepository.settingsFlow.collect { s ->
                _showHidden.value = s.showHiddenFiles
                _openInternally.value = s.openFilesInternally
                if (!appliedInitialViewPrefs) {
                    appliedInitialViewPrefs = true
                    _uiState.update {
                        it.copy(
                            viewMode = s.defaultViewMode,
                            sortField = s.defaultSortField,
                            sortAscending = s.defaultSortAscending
                        )
                    }
                }
            }
        }
        registerMediaObservers()
        TrashCleanupWorker.schedule(getApplication())
        refreshHome()
        viewModelScope.launch {
            val s = container.settingsRepository.current()
            withContext(Dispatchers.IO) {
                container.vaultRepository.purgeColdStartTempFiles()
            }
            container.storageRepository.purgeExpiredTrash()
            container.searchRepository.rebuildIndex()
            lastReindexMs = System.currentTimeMillis()
            refreshCategoryTotals()
            bumpRefreshSignal()
            container.analyzerRepository.checkAndNotifyLowStorage(
                enabled = s.lowStorageAlertsEnabled,
                thresholdGb = s.lowStorageThresholdGb
            )
        }
    }

    private fun registerMediaObservers() {
        val resolver = getApplication<Application>().contentResolver
        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Files.getContentUri("external")
        )
        uris.forEach { uri ->
            runCatching { resolver.registerContentObserver(uri, true, mediaObserver) }
        }
    }

    private fun updateFolderWatcher(path: String?) {
        if (path == watchedFolderPath) return
        runCatching { activeFileObserver?.stopWatching() }
        activeFileObserver = null
        watchedFolderPath = path
        if (path.isNullOrBlank()) return
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory) return
        val mask = FileObserver.CREATE or
            FileObserver.DELETE or
            FileObserver.MOVED_FROM or
            FileObserver.MOVED_TO or
            FileObserver.CLOSE_WRITE or
            FileObserver.DELETE_SELF
        val observer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            object : FileObserver(dir, mask) {
                override fun onEvent(event: Int, childPath: String?) {
                    onWatchedFolderChanged()
                }
            }
        } else {
            @Suppress("DEPRECATION")
            object : FileObserver(path, mask) {
                override fun onEvent(event: Int, childPath: String?) {
                    onWatchedFolderChanged()
                }
            }
        }
        runCatching { observer.startWatching() }
        activeFileObserver = observer
    }

    private fun onWatchedFolderChanged() {
        folderWatchDebounceJob?.cancel()
        folderWatchDebounceJob = viewModelScope.launch {
            delay(320L)
            refreshCurrentLocation()
            scheduleBackgroundReindex(delayMs = 500L)
        }
    }

    fun scheduleBackgroundReindex(delayMs: Long = 450L) {
        reindexJob?.cancel()
        reindexJob = viewModelScope.launch {
            delay(delayMs)
            container.searchRepository.rebuildIndex()
            lastReindexMs = System.currentTimeMillis()
            refreshCategoryTotals()
            bumpRefreshSignal()
            if (_uiState.value.location !is ExplorerLocation.Home && !_uiState.value.isSelectionMode) {
                refreshCurrentLocation()
            }
        }
    }

    fun triggerFullRefreshAfterWrite(savedFile: File? = null) {
        viewModelScope.launch {
            if (savedFile != null) {
                container.searchRepository.upsertDirectFile(savedFile)
            }
            refreshCategoryTotals()
            bumpRefreshSignal()
            refreshCurrentLocation()
            scheduleBackgroundReindex(delayMs = 600L)
        }
    }

    override fun onCleared() {
        runCatching { getApplication<Application>().contentResolver.unregisterContentObserver(mediaObserver) }
        runCatching { activeFileObserver?.stopWatching() }
        activeFileObserver = null
        super.onCleared()
    }

    private fun clearSubRouteStack() {
        val hadVault = _subRouteStack.value.any { it == ExplorerSubRoute.Vault }
        _subRouteStack.value = emptyList()
        if (hadVault) {
            container.vaultRepository.wipePreviewCache()
        }
    }

    fun openSubRoute(route: ExplorerSubRoute) {
        if (route == ExplorerSubRoute.None) {
            clearSubRouteStack()
            return
        }
        _subRouteStack.update { stack ->
            if (stack.lastOrNull() == route) stack else stack + route
        }
    }

    fun backFromSubRoute() {
        val prev = _subRouteStack.value
        if (prev.isNotEmpty()) {
            val next = prev.dropLast(1)
            _subRouteStack.value = next
            if (prev.any { it == ExplorerSubRoute.Vault } && next.none { it == ExplorerSubRoute.Vault }) {
                container.vaultRepository.wipePreviewCache()
            }
        }
        if (_subRouteStack.value.isEmpty()) {
            refreshCurrentLocation()
        }
    }

    fun setGridColumns(cols: Int) {
        _gridColumns.value = cols.coerceIn(2, 4)
    }

    fun bumpRefreshSignal() {
        _refreshSignal.update { it + 1 }
    }

    fun refreshStorageAccess() {
        val context = getApplication<Application>()
        val granted = DirectStorageHelper.hasFullStorageAccess(context)
        val wasGranted = _hasFullStorageAccess.value
        _hasFullStorageAccess.value = granted
        _directVolumes.value = DirectStorageHelper.listDirectVolumes(context)
        _volumes.value = StorageVolumesHelper.listVolumes(context)
        viewModelScope.launch {
            container.storageRepository.purgeExpiredTrash()
        }
        val stale = System.currentTimeMillis() - lastReindexMs > 2_500L
        if (granted && !wasGranted) {
            scheduleBackgroundReindex(delayMs = 150L)
            refreshCurrentLocation()
        } else if (granted && stale) {
            scheduleBackgroundReindex(delayMs = 350L)
            if (_uiState.value.location !is ExplorerLocation.Home && !_uiState.value.isSelectionMode) {
                refreshCurrentLocation()
            }
        }
    }

    private suspend fun refreshCategoryTotals() {
        val base = container.searchRepository.loadCategoryTotals()
        _categoryTotals.value = base
        val showH = _showHidden.value
        val allRecent = container.searchRepository.loadCategoryItems(
            com.example.explorer.search.ExplorerCategory.RECENT_MOD,
            showHidden = showH
        ).filter { !it.isDirectory }
        _recentModifiedUris.value = allRecent.mapTo(HashSet()) { it.uri.toString() }
        val latest = allRecent
            .sortedByDescending { it.lastModifiedMs }
            .take(15)
        _recentCarouselItems.value = latest
    }

    fun refreshHome() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            _hasFullStorageAccess.value = DirectStorageHelper.hasFullStorageAccess(context)
            _directVolumes.value = DirectStorageHelper.listDirectVolumes(context)
            _volumes.value = StorageVolumesHelper.listVolumes(context)
            val pinned = ExplorerRepository.loadPinnedFolders(context)
            val cleanedCount = ExplorerRepository.countCleanedVideos(context)
            _uiState.update {
                it.copy(
                    pinnedFolders = pinned,
                    cleanedCount = cleanedCount,
                    isLoading = false,
                    errorMessage = null
                )
            }
            refreshCategoryTotals()
        }
    }

    fun refreshCurrentLocation() {
        when (val loc = _uiState.value.location) {
            ExplorerLocation.Home -> {
                updateFolderWatcher(null)
                refreshHome()
            }
            ExplorerLocation.Cleaned -> {
                updateFolderWatcher(null)
                loadCleaned()
            }
            is ExplorerLocation.SafFolder -> {
                updateFolderWatcher(null)
                loadSafFolder(loc)
            }
            is ExplorerLocation.DirectFolder -> {
                updateFolderWatcher(loc.currentPath)
                loadDirectFolder(loc)
            }
        }
    }

    fun openHome() {
        _uiState.update {
            it.copy(
                location = ExplorerLocation.Home,
                items = emptyList(),
                selectedKeys = emptySet(),
                searchQuery = "",
                isSearchOpen = false,
                errorMessage = null
            )
        }
        refreshHome()
    }

    fun openCleaned() {
        _uiState.update {
            it.copy(
                location = ExplorerLocation.Cleaned,
                selectedKeys = emptySet(),
                searchQuery = "",
                isSearchOpen = false,
                isLoading = true,
                errorMessage = null
            )
        }
        loadCleaned()
    }

    private fun loadCleaned() {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val list = ExplorerRepository.loadCleanedVideos(context)
            _uiState.update {
                it.copy(
                    items = sortAndRemember(list, it.sortField, it.sortAscending),
                    cleanedCount = list.size,
                    isLoading = false,
                    errorMessage = null
                )
            }
        }
    }

    fun onSafFolderConnected(treeUri: Uri) {
        val context = getApplication<Application>()
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        }.onFailure {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        val pinned = ExplorerRepository.savePinnedFolder(context, treeUri)
        val allPinned = ExplorerRepository.loadPinnedFolders(context)
        _uiState.update { it.copy(pinnedFolders = allPinned) }
        viewModelScope.launch {
            container.storageRepository.savePinnedRoot(treeUri)
            container.searchRepository.rebuildIndex()
        }
        openSafRoot(pinned)
    }

    fun unpinFolder(folder: PinnedFolder) {
        val context = getApplication<Application>()
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(folder.treeUri, flags)
        }
        val remaining = ExplorerRepository.removePinnedFolder(context, folder.treeUri)
        viewModelScope.launch {
            container.storageRepository.removePinnedRoot(folder.treeUri.toString())
        }
        val shouldReturnHome = (_uiState.value.location as? ExplorerLocation.SafFolder)?.treeUri == folder.treeUri
        _uiState.update { state ->
            state.copy(
                pinnedFolders = remaining,
                location = if (shouldReturnHome) ExplorerLocation.Home else state.location
            )
        }
        emitEvent(ExplorerEvent.ShowMessage("Removed ${folder.displayName} shortcut."))
    }

    fun openSafRoot(folder: PinnedFolder) {
        val loc = ExplorerLocation.SafFolder(
            treeUri = folder.treeUri,
            currentDocumentId = folder.rootDocumentId,
            rootName = folder.displayName,
            breadcrumbs = listOf(BreadcrumbNode(folder.rootDocumentId, folder.displayName))
        )
        _uiState.update {
            it.copy(
                location = loc,
                selectedKeys = emptySet(),
                searchQuery = "",
                isSearchOpen = false,
                isLoading = true,
                errorMessage = null
            )
        }
        loadSafFolder(loc)
    }

    fun openDirectRoot(volume: DirectVolumeRoot) {
        val loc = ExplorerLocation.DirectFolder(
            rootPath = volume.rootPath,
            currentPath = volume.rootPath,
            rootName = volume.label,
            breadcrumbs = listOf(BreadcrumbNode(volume.rootPath, volume.label))
        )
        clearSubRouteStack()
        _uiState.update {
            it.copy(
                location = loc,
                selectedKeys = emptySet(),
                searchQuery = "",
                isSearchOpen = false,
                isLoading = true,
                errorMessage = null
            )
        }
        loadDirectFolder(loc)
    }

    fun openDirectPath(rawPath: String) {
        val target = java.io.File(rawPath)
        val context = getApplication<Application>()
        val vols = _directVolumes.value.ifEmpty { DirectStorageHelper.listDirectVolumes(context) }
        val normalized = runCatching { target.canonicalPath }.getOrDefault(target.absolutePath)
        val matchedVol = vols.firstOrNull { vol ->
            val vRoot = runCatching { java.io.File(vol.rootPath).canonicalPath }.getOrDefault(vol.rootPath)
            normalized == vRoot || normalized.startsWith("$vRoot/")
        } ?: vols.firstOrNull()
        if (matchedVol == null) {
            emitEvent(ExplorerEvent.ShowMessage("Storage root unavailable."))
            return
        }
        val rootNorm = runCatching { java.io.File(matchedVol.rootPath).canonicalPath }.getOrDefault(matchedVol.rootPath)
        val crumbs = mutableListOf(BreadcrumbNode(rootNorm, matchedVol.label))
        if (normalized.startsWith("$rootNorm/")) {
            val rel = normalized.removePrefix("$rootNorm/").split('/').filter { it.isNotBlank() }
            var acc = rootNorm
            for (seg in rel) {
                acc = "$acc/$seg"
                crumbs += BreadcrumbNode(acc, seg)
            }
        }
        val loc = ExplorerLocation.DirectFolder(
            rootPath = rootNorm,
            currentPath = if (crumbs.size > 1) crumbs.last().documentId else rootNorm,
            rootName = matchedVol.label,
            breadcrumbs = crumbs
        )
        clearSubRouteStack()
        _uiState.update {
            it.copy(
                location = loc,
                selectedKeys = emptySet(),
                searchQuery = "",
                isSearchOpen = false,
                isLoading = true,
                errorMessage = null
            )
        }
        loadDirectFolder(loc)
    }

    fun openSubfolder(item: ExplorerItem) {
        if (!item.isDirectory) return
        when (val current = _uiState.value.location) {
            is ExplorerLocation.DirectFolder -> {
                if (item.sourceKind == ExplorerSourceKind.DIRECT) {
                    val next = current.copy(
                        currentPath = item.documentId,
                        breadcrumbs = current.breadcrumbs + BreadcrumbNode(item.documentId, item.name)
                    )
                    _uiState.update {
                        it.copy(
                            location = next,
                            selectedKeys = emptySet(),
                            searchQuery = "",
                            isSearchOpen = false,
                            isLoading = true,
                            errorMessage = null
                        )
                    }
                    loadDirectFolder(next)
                    return
                }
            }
            is ExplorerLocation.SafFolder -> {
                val next = current.copy(
                    currentDocumentId = item.documentId,
                    breadcrumbs = current.breadcrumbs + BreadcrumbNode(item.documentId, item.name)
                )
                _uiState.update {
                    it.copy(
                        location = next,
                        selectedKeys = emptySet(),
                        searchQuery = "",
                        isSearchOpen = false,
                        isLoading = true,
                        errorMessage = null
                    )
                }
                loadSafFolder(next)
                return
            }
            else -> Unit
        }
        if (item.sourceKind == ExplorerSourceKind.DIRECT) {
            openDirectPath(item.documentId)
        } else if (item.parentTreeUri != null) {
            val loc = ExplorerLocation.SafFolder(
                treeUri = item.parentTreeUri,
                currentDocumentId = item.documentId,
                rootName = item.name,
                breadcrumbs = listOf(BreadcrumbNode(item.documentId, item.name))
            )
            clearSubRouteStack()
            _uiState.update { it.copy(location = loc, isLoading = true) }
            loadSafFolder(loc)
        }
    }

    fun navigateToBreadcrumb(index: Int) {
        when (val current = _uiState.value.location) {
            is ExplorerLocation.DirectFolder -> {
                if (index < 0 || index >= current.breadcrumbs.size || index == current.breadcrumbs.lastIndex) return
                val targetCrumbs = current.breadcrumbs.take(index + 1)
                val targetNode = targetCrumbs.last()
                val next = current.copy(
                    currentPath = targetNode.documentId,
                    breadcrumbs = targetCrumbs
                )
                _uiState.update {
                    it.copy(
                        location = next,
                        selectedKeys = emptySet(),
                        isLoading = true,
                        errorMessage = null
                    )
                }
                loadDirectFolder(next)
            }
            is ExplorerLocation.SafFolder -> {
                if (index < 0 || index >= current.breadcrumbs.size || index == current.breadcrumbs.lastIndex) return
                val targetCrumbs = current.breadcrumbs.take(index + 1)
                val targetNode = targetCrumbs.last()
                val next = current.copy(
                    currentDocumentId = targetNode.documentId,
                    breadcrumbs = targetCrumbs
                )
                _uiState.update {
                    it.copy(
                        location = next,
                        selectedKeys = emptySet(),
                        isLoading = true,
                        errorMessage = null
                    )
                }
                loadSafFolder(next)
            }
            else -> return
        }
    }

    fun navigateUp(): Boolean {
        if (_subRouteStack.value.isNotEmpty()) {
            backFromSubRoute()
            return true
        }
        val state = _uiState.value
        if (state.isSelectionMode) {
            clearSelection()
            return true
        }
        if (state.isSearchOpen) {
            setSearchOpen(false)
            return true
        }
        return when (val loc = state.location) {
            ExplorerLocation.Home -> false
            ExplorerLocation.Cleaned -> {
                openHome()
                true
            }
            is ExplorerLocation.DirectFolder -> {
                if (loc.breadcrumbs.size > 1) {
                    navigateToBreadcrumb(loc.breadcrumbs.lastIndex - 1)
                } else {
                    openHome()
                }
                true
            }
            is ExplorerLocation.SafFolder -> {
                if (loc.breadcrumbs.size > 1) {
                    navigateToBreadcrumb(loc.breadcrumbs.lastIndex - 1)
                } else {
                    openHome()
                }
                true
            }
        }
    }

    private fun loadDirectFolder(location: ExplorerLocation.DirectFolder) {
        updateFolderWatcher(location.currentPath)
        val context = getApplication<Application>()
        folderLoadJob?.cancel()
        folderLoadJob = viewModelScope.launch {
            if (!DirectStorageHelper.hasFullStorageAccess(context)) {
                _hasFullStorageAccess.value = false
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = "Storage permission is needed to read this folder."
                    )
                }
                return@launch
            }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                DirectStorageHelper.listDirectory(location.currentPath)
            }
            val currentLoc = _uiState.value.location
            if (currentLoc !is ExplorerLocation.DirectFolder || currentLoc.currentPath != location.currentPath) {
                return@launch
            }
            if (result.isSuccess) {
                val items = result.getOrThrow()
                _uiState.update { state ->
                    val sorted = sortAndRemember(items, state.sortField, state.sortAscending)
                    if (state.items == sorted && !state.isLoading && state.errorMessage == null) {
                        state
                    } else {
                        state.copy(
                            items = sorted,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        items = emptyList(),
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Could not open folder."
                    )
                }
            }
        }
    }

    private fun loadSafFolder(location: ExplorerLocation.SafFolder) {
        val context = getApplication<Application>()
        folderLoadJob?.cancel()
        folderLoadJob = viewModelScope.launch {
            val result = ExplorerRepository.listSafFolder(
                context = context,
                treeUri = location.treeUri,
                parentDocumentId = location.currentDocumentId
            )
            val currentLoc = _uiState.value.location
            if (currentLoc !is ExplorerLocation.SafFolder || currentLoc.currentDocumentId != location.currentDocumentId) {
                return@launch
            }
            if (result.isSuccess) {
                val items = result.getOrThrow()
                _uiState.update { state ->
                    val sorted = sortAndRemember(items, state.sortField, state.sortAscending)
                    if (state.items == sorted && !state.isLoading && state.errorMessage == null) {
                        state
                    } else {
                        state.copy(
                            items = sorted,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
            } else {
                _uiState.update { state ->
                    state.copy(
                        items = emptyList(),
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Could not open folder."
                    )
                }
            }
        }
    }

    fun recordRecentOpen(item: ExplorerItem) {
        viewModelScope.launch {
            container.storageRepository.recordRecentOpen(item)
        }
    }

    fun copyItems(items: List<ExplorerItem>) {
        container.storageRepository.setClipboard(ClipboardMode.COPY, items)
        clearSelection()
        dismissItemActions()
        emitEvent(ExplorerEvent.ShowMessage("Copied ${items.size} item(s). Open a folder to paste."))
    }

    fun cutItems(items: List<ExplorerItem>) {
        container.storageRepository.setClipboard(ClipboardMode.CUT, items)
        clearSelection()
        dismissItemActions()
        emitEvent(ExplorerEvent.ShowMessage("Cut ${items.size} item(s). Open a folder to move."))
    }

    fun clearClipboard() {
        container.storageRepository.clearClipboard()
    }

    fun pasteClipboard(conflict: ConflictResolution = ConflictResolution.KEEP_BOTH) {
        val loc = _uiState.value.location
        val clip = clipboard.value
        val cutUris = if (clip?.mode == ClipboardMode.CUT) clip.items.map { it.uri.toString() } else emptyList()
        when (loc) {
            is ExplorerLocation.DirectFolder -> {
                viewModelScope.launch {
                    _isPasting.value = true
                    container.storageRepository.pasteClipboardToDirect(
                        destDirPath = loc.currentPath,
                        conflict = conflict
                    ).onSuccess { res ->
                        if (cutUris.isNotEmpty()) {
                            container.searchRepository.removeUris(cutUris)
                            container.storageRepository.removeRecentUris(cutUris)
                        }
                        res.copiedPaths.forEach { path ->
                            val f = File(path)
                            if (f.isFile) container.searchRepository.upsertDirectFile(f)
                        }
                        res.movedPairs.forEach { pair ->
                            val f = File(pair.toPath)
                            if (f.isFile) container.searchRepository.upsertDirectFile(f)
                        }
                        val undo = when {
                            res.movedPairs.isNotEmpty() -> ExplorerUndoAction.RevertMove(res.movedPairs)
                            res.copiedPaths.isNotEmpty() -> ExplorerUndoAction.DeleteCopied(res.copiedPaths)
                            else -> null
                        }
                        emitEvent(ExplorerEvent.ShowMessage("Pasted ${res.count} item(s).", undo))
                        if (res.pendingMediaStoreDeleteUris.isNotEmpty()) {
                            val sender = container.storageRepository.prepareMediaStoreTrashOrDelete(
                                res.pendingMediaStoreDeleteUris,
                                permanentlyDelete = true
                            )
                            if (sender != null) {
                                pendingTrashDirectSafIds = emptyList()
                                pendingTrashMediaUris = emptyList()
                                pendingWasUntrash = false
                                emitEvent(
                                    ExplorerEvent.RequestMediaStoreDelete(
                                        sender,
                                        res.pendingMediaStoreDeleteUris.map { it.toString() }
                                    )
                                )
                            }
                        }
                        triggerFullRefreshAfterWrite(null)
                    }.onFailure { err ->
                        emitEvent(ExplorerEvent.ShowMessage(err.message ?: "Paste failed."))
                    }
                    _isPasting.value = false
                }
            }
            is ExplorerLocation.SafFolder -> {
                viewModelScope.launch {
                    _isPasting.value = true
                    container.storageRepository.pasteClipboard(
                        destTreeUri = loc.treeUri,
                        destParentDocId = loc.currentDocumentId,
                        conflict = conflict
                    ).onSuccess { res ->
                        if (cutUris.isNotEmpty()) {
                            container.searchRepository.removeUris(cutUris)
                            container.storageRepository.removeRecentUris(cutUris)
                        }
                        val msg = if (res.failedDeletions > 0) {
                            "Pasted ${res.count} item(s), ${res.failedDeletions} source deletion(s) blocked."
                        } else {
                            "Pasted ${res.count} item(s)."
                        }
                        emitEvent(ExplorerEvent.ShowMessage(msg))
                        triggerFullRefreshAfterWrite(null)
                    }.onFailure { err ->
                        emitEvent(ExplorerEvent.ShowMessage(err.message ?: "Paste failed."))
                    }
                    _isPasting.value = false
                }
            }
            else -> {
                emitEvent(ExplorerEvent.ShowMessage("Open a folder to paste."))
            }
        }
    }

    fun duplicateItem(item: ExplorerItem) {
        dismissItemActions()
        viewModelScope.launch {
            container.storageRepository.duplicateItem(item)
                .onSuccess { createdUri ->
                    val createdFile = createdUri.takeIf { it.scheme == "file" }?.path?.let { File(it) }
                    val undo = createdFile?.let { ExplorerUndoAction.DeleteCopied(listOf(it.absolutePath)) }
                    emitEvent(ExplorerEvent.ShowMessage("Duplicated ${item.name}", undo))
                    triggerFullRefreshAfterWrite(createdFile)
                }
                .onFailure {
                    emitEvent(ExplorerEvent.ShowMessage(it.message ?: "Duplicate failed."))
                }
        }
    }

    fun moveSelectedToTrash() {
        val items = _uiState.value.selectedItems
        if (items.isEmpty()) return
        moveItemsToTrash(items)
    }

    suspend fun deleteItemsSuspended(items: List<ExplorerItem>): Int {
        if (items.isEmpty()) return 0
        val context = getApplication<Application>()
        val directTargets = items.filter { it.sourceKind == ExplorerSourceKind.DIRECT }
        val safTargets = items.filter { it.sourceKind == ExplorerSourceKind.SAF }
        var deleted = 0
        if (directTargets.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                directTargets.forEach { item ->
                    if (DirectStorageHelper.deleteRecursive(item)) deleted++
                }
            }
        }
        if (safTargets.isNotEmpty()) {
            val (d, _) = ExplorerRepository.deleteSafItems(context, safTargets)
            deleted += d
        }
        if (deleted > 0) {
            val removed = items.map { it.uri.toString() }
            container.searchRepository.removeUris(removed)
            container.storageRepository.removeRecentUris(removed)
            refreshCategoryTotals()
        }
        return deleted
    }

    fun deleteSingleItemNow(item: ExplorerItem, onDone: (Boolean) -> Unit = {}) {
        deleteItemsNow(listOf(item)) { count -> onDone(count > 0) }
    }

    fun deleteItemsNow(items: List<ExplorerItem>, onDone: (Int) -> Unit = {}) {
        if (items.isEmpty()) {
            onDone(0)
            return
        }
        viewModelScope.launch {
            val mediaItems = items.filter { it.sourceKind == ExplorerSourceKind.MEDIASTORE }
            val otherItems = items.filter { it.sourceKind != ExplorerSourceKind.MEDIASTORE }
            var totalDeleted = 0
            if (otherItems.isNotEmpty()) {
                totalDeleted += deleteItemsSuspended(otherItems)
            }
            if (mediaItems.isNotEmpty()) {
                val context = getApplication<Application>()
                when (val outcome = ExplorerRepository.prepareMediaStoreDelete(context, mediaItems)) {
                    is FileHelper.DeleteOutcome.DeletedDirectly -> {
                        totalDeleted += outcome.count
                        val removed = mediaItems.map { it.uri.toString() }
                        container.searchRepository.removeUris(removed)
                        container.storageRepository.removeRecentUris(removed)
                        refreshCategoryTotals()
                    }
                    is FileHelper.DeleteOutcome.RequiresUserConsent -> {
                        pendingTrashDirectSafIds = emptyList()
                        pendingTrashMediaUris = emptyList()
                        pendingWasUntrash = false
                        emitEvent(
                            ExplorerEvent.RequestMediaStoreDelete(
                                outcome.intentSender,
                                outcome.targetIds
                            )
                        )
                    }
                    is FileHelper.DeleteOutcome.Failed -> {
                        emitEvent(ExplorerEvent.ShowMessage(outcome.reason))
                    }
                }
            }
            if (totalDeleted > 0) {
                emitEvent(ExplorerEvent.ShowMessage("Deleted $totalDeleted item(s)"))
                bumpRefreshSignal()
                refreshCurrentLocation()
            } else if (mediaItems.isEmpty()) {
                emitEvent(ExplorerEvent.ShowMessage("Could not delete item(s)."))
            }
            onDone(totalDeleted)
        }
    }

    fun moveItemsToTrash(items: List<ExplorerItem>) {
        dismissItemActions()
        clearSelection()
        if (items.isEmpty()) return
        val mediaItems = items.filter { it.sourceKind == ExplorerSourceKind.MEDIASTORE }
        val directItems = items.filter { it.sourceKind == ExplorerSourceKind.DIRECT }
        val safItems = items.filter { it.sourceKind == ExplorerSourceKind.SAF }

        viewModelScope.launch {
            var total = 0
            val trashedIds = mutableListOf<String>()
            var failure: Throwable? = null
            if (directItems.isNotEmpty()) {
                container.storageRepository.moveDirectItemsToTrash(directItems)
                    .onSuccess { res ->
                        total += res.count
                        trashedIds += res.trashedEntryIds
                    }
                    .onFailure { failure = it }
            }
            if (safItems.isNotEmpty()) {
                container.storageRepository.moveSafItemsToTrash(safItems)
                    .onSuccess { res ->
                        total += res.count
                        trashedIds += res.trashedEntryIds
                    }
                    .onFailure { failure = it }
            }
            if (total > 0) {
                val removed = (directItems + safItems).map { it.uri.toString() }
                container.searchRepository.removeUris(removed)
                container.storageRepository.removeRecentUris(removed)
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
            }
            if (mediaItems.isNotEmpty()) {
                val uris = mediaItems.map { it.uri }
                val sender = container.storageRepository.prepareMediaStoreTrashOrDelete(uris, permanentlyDelete = false)
                if (sender != null) {
                    pendingTrashDirectSafIds = trashedIds.toList()
                    pendingTrashMediaUris = uris
                    pendingWasUntrash = false
                    emitEvent(ExplorerEvent.RequestMediaStoreDelete(sender, mediaItems.map { it.key }))
                } else {
                    val undo = trashedIds.takeIf { it.isNotEmpty() }?.let { ExplorerUndoAction.RestoreTrash(entryIds = it) }
                    val msg = if (total > 0) {
                        "Moved $total item(s) to Trash. System Trash unavailable for media."
                    } else {
                        "System Trash consent unavailable for MediaStore files."
                    }
                    emitEvent(ExplorerEvent.ShowMessage(msg, undo))
                }
                return@launch
            }
            if (total > 0) {
                emitEvent(
                    ExplorerEvent.ShowMessage(
                        message = "Moved $total item(s) to Trash.",
                        undoAction = ExplorerUndoAction.RestoreTrash(entryIds = trashedIds)
                    )
                )
            } else {
                emitEvent(ExplorerEvent.ShowMessage(failure?.message ?: "Could not move to Trash."))
            }
        }
    }

    fun moveItemsToDirectory(items: List<ExplorerItem>, destDir: File) {
        transferItemsToDirectory(items, destDir, move = true)
    }

    fun copyItemsToDirectory(items: List<ExplorerItem>, destDir: File) {
        transferItemsToDirectory(items, destDir, move = false)
    }

    private fun transferItemsToDirectory(
        items: List<ExplorerItem>,
        destDir: File,
        move: Boolean
    ) {
        dismissItemActions()
        clearSelection()
        if (items.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            _isPasting.value = true
            var count = 0
            val removedUris = mutableListOf<Uri>()
            val addedFiles = mutableListOf<File>()
            val scanPaths = mutableListOf<String>()
            val copiedPaths = mutableListOf<String>()
            val movedPairs = mutableListOf<MovedFileUndoRecord>()
            val pendingMediaDeletes = mutableListOf<Uri>()
            var lastError: String? = null
            withContext(Dispatchers.IO) {
                if (!destDir.exists()) destDir.mkdirs()
                for (item in items) {
                    runCatching {
                        val srcFile = when {
                            item.sourceKind == ExplorerSourceKind.DIRECT -> File(item.documentId)
                            item.uri.scheme == "file" && !item.uri.path.isNullOrBlank() -> File(item.uri.path!!)
                            else -> null
                        }
                        if (srcFile != null && srcFile.exists()) {
                            val candidateBefore = File(destDir, srcFile.name)
                            val resultFile = DirectStorageHelper.copyOrMoveInto(
                                src = srcFile,
                                destDir = destDir,
                                move = move,
                                conflict = ConflictResolution.KEEP_BOTH
                            )
                            addedFiles += resultFile
                            scanPaths += resultFile.absolutePath
                            if (move) {
                                scanPaths += srcFile.absolutePath
                                removedUris += item.uri
                                if (resultFile.canonicalPath != srcFile.canonicalPath) {
                                    movedPairs += MovedFileUndoRecord(srcFile.absolutePath, resultFile.absolutePath)
                                }
                            } else if (!candidateBefore.exists() || resultFile.canonicalPath != candidateBefore.canonicalPath) {
                                copiedPaths += resultFile.absolutePath
                            }
                            count++
                        } else {
                            val resultFile = DirectStorageHelper.copyFromUriToDirect(
                                context = context,
                                srcUri = item.uri,
                                desiredName = item.name,
                                destDir = destDir,
                                conflict = ConflictResolution.KEEP_BOTH
                            )
                            addedFiles += resultFile
                            scanPaths += resultFile.absolutePath
                            if (move) {
                                val deleted = if (item.sourceKind == ExplorerSourceKind.SAF) {
                                    runCatching {
                                        android.provider.DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                                    }.getOrDefault(false)
                                } else {
                                    runCatching {
                                        context.contentResolver.delete(item.uri, null, null) > 0
                                    }.getOrDefault(false)
                                }
                                if (deleted) {
                                    removedUris += item.uri
                                } else if (item.sourceKind == ExplorerSourceKind.MEDIASTORE) {
                                    pendingMediaDeletes += item.uri
                                } else {
                                    lastError = "Copied ${item.name}, but Android blocked deleting original."
                                }
                            } else {
                                copiedPaths += resultFile.absolutePath
                            }
                            count++
                        }
                    }.onFailure { lastError = it.message }
                }
                if (scanPaths.isNotEmpty()) {
                    runCatching {
                        MediaScannerConnection.scanFile(context, scanPaths.toTypedArray(), null, null)
                    }
                }
            }
            if (removedUris.isNotEmpty()) {
                val removedStrs = removedUris.map { it.toString() }
                container.searchRepository.removeUris(removedStrs)
                container.storageRepository.removeRecentUris(removedStrs)
            }
            addedFiles.forEach { f ->
                if (f.isFile) container.searchRepository.upsertDirectFile(f)
            }
            _isPasting.value = false
            if (count > 0) {
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
                val verb = if (move) "Moved" else "Copied"
                val undo = when {
                    movedPairs.isNotEmpty() -> ExplorerUndoAction.RevertMove(movedPairs)
                    copiedPaths.isNotEmpty() -> ExplorerUndoAction.DeleteCopied(copiedPaths)
                    else -> null
                }
                emitEvent(ExplorerEvent.ShowMessage("$verb $count item(s) to ${destDir.name}.", undo))
                if (pendingMediaDeletes.isNotEmpty()) {
                    val sender = container.storageRepository.prepareMediaStoreTrashOrDelete(
                        pendingMediaDeletes,
                        permanentlyDelete = true
                    )
                    if (sender != null) {
                        pendingTrashDirectSafIds = emptyList()
                        pendingTrashMediaUris = emptyList()
                        pendingWasUntrash = false
                        emitEvent(
                            ExplorerEvent.RequestMediaStoreDelete(
                                sender,
                                pendingMediaDeletes.map { it.toString() }
                            )
                        )
                    }
                }
                if (move) {
                    scheduleBackgroundReindex(delayMs = 800L)
                }
            } else {
                emitEvent(ExplorerEvent.ShowMessage(lastError ?: "Operation failed."))
            }
        }
    }

    fun performUndo(action: ExplorerUndoAction) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            when (action) {
                is ExplorerUndoAction.DeleteCopied -> {
                    val deletedCount = withContext(Dispatchers.IO) {
                        var deleted = 0
                        val removedUris = mutableListOf<String>()
                        val scan = mutableListOf<String>()
                        action.createdPaths.forEach { path ->
                            val f = File(path)
                            if (f.exists() && f.deleteRecursively()) {
                                deleted++
                                removedUris += Uri.fromFile(f).toString()
                                scan += path
                            }
                        }
                        if (scan.isNotEmpty()) {
                            runCatching { MediaScannerConnection.scanFile(context, scan.toTypedArray(), null, null) }
                        }
                        if (removedUris.isNotEmpty()) {
                            container.searchRepository.removeUris(removedUris)
                            container.storageRepository.removeRecentUris(removedUris)
                        }
                        deleted
                    }
                    if (deletedCount > 0) {
                        emitEvent(ExplorerEvent.ShowMessage("Undid copy ($deletedCount removed)."))
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        emitEvent(ExplorerEvent.ShowMessage("Nothing left to undo."))
                    }
                }
                is ExplorerUndoAction.RevertMove -> {
                    val revertedCount = withContext(Dispatchers.IO) {
                        var reverted = 0
                        val removedUris = mutableListOf<String>()
                        val scan = mutableListOf<String>()
                        action.pairs.forEach { pair ->
                            val movedFile = File(pair.toPath)
                            val origTarget = File(pair.fromPath)
                            val origParent = origTarget.parentFile ?: return@forEach
                            if (!movedFile.exists()) return@forEach
                            runCatching {
                                origParent.mkdirs()
                                val restored = DirectStorageHelper.copyOrMoveInto(
                                    src = movedFile,
                                    destDir = origParent,
                                    move = true,
                                    conflict = ConflictResolution.KEEP_BOTH
                                )
                                val finalRestored = if (restored.name != origTarget.name && !origTarget.exists()) {
                                    if (restored.renameTo(origTarget)) origTarget else restored
                                } else restored
                                removedUris += Uri.fromFile(movedFile).toString()
                                scan += movedFile.absolutePath
                                scan += finalRestored.absolutePath
                                if (finalRestored.isFile) {
                                    container.searchRepository.upsertDirectFile(finalRestored)
                                }
                                reverted++
                            }
                        }
                        if (scan.isNotEmpty()) {
                            runCatching { MediaScannerConnection.scanFile(context, scan.toTypedArray(), null, null) }
                        }
                        if (removedUris.isNotEmpty()) {
                            container.searchRepository.removeUris(removedUris)
                            container.storageRepository.removeRecentUris(removedUris)
                        }
                        reverted
                    }
                    if (revertedCount > 0) {
                        emitEvent(ExplorerEvent.ShowMessage("Moved $revertedCount item(s) back."))
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        emitEvent(ExplorerEvent.ShowMessage("Could not move item(s) back."))
                    }
                }
                is ExplorerUndoAction.RestoreTrash -> {
                    var restoredDirectSaf = 0
                    if (action.entryIds.isNotEmpty()) {
                        container.storageRepository.restoreTrashEntriesByIds(action.entryIds)
                            .onSuccess { (count, files) ->
                                restoredDirectSaf = count
                                files.forEach { f ->
                                    if (f.isFile) container.searchRepository.upsertDirectFile(f)
                                }
                            }
                    }
                    if (action.mediaStoreUris.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val sender = runCatching {
                            MediaStore.createTrashRequest(context.contentResolver, action.mediaStoreUris, false).intentSender
                        }.getOrNull()
                        if (sender != null) {
                            pendingTrashDirectSafIds = emptyList()
                            pendingTrashMediaUris = emptyList()
                            pendingWasUntrash = true
                            emitEvent(
                                ExplorerEvent.RequestMediaStoreDelete(
                                    sender,
                                    action.mediaStoreUris.map { it.toString() }
                                )
                            )
                            if (restoredDirectSaf > 0) {
                                triggerFullRefreshAfterWrite(null)
                            }
                            return@launch
                        }
                    }
                    if (restoredDirectSaf > 0) {
                        emitEvent(ExplorerEvent.ShowMessage("Restored $restoredDirectSaf item(s) from Trash."))
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        emitEvent(ExplorerEvent.ShowMessage("Could not restore item(s) from Trash."))
                    }
                }
            }
        }
    }

    fun moveItemsToVault(
        items: List<ExplorerItem>,
        onProgress: ((Int, Int, String) -> Unit)? = null,
        onDone: ((Int) -> Unit)? = null
    ) {
        dismissItemActions()
        clearSelection()
        val files = items.filterNot { it.isDirectory }
        if (files.isEmpty()) {
            onDone?.invoke(0)
            return
        }
        viewModelScope.launch {
            val batch = container.vaultRepository.importBatchToVault(
                sources = files.map { Triple(it.uri, it.parentTreeUri, it.name) },
                onProgress = onProgress
            )
            if (batch.removedSourceUris.isNotEmpty()) {
                val removedStrs = batch.removedSourceUris.map { it.toString() }
                container.searchRepository.removeUris(removedStrs)
                container.storageRepository.removeRecentUris(removedStrs)
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
            }
            if (batch.succeededCount > 0) {
                val suffix = if (batch.failedCount > 0) " (${batch.failedCount} skipped)" else ""
                emitEvent(ExplorerEvent.ShowMessage("Moved ${batch.succeededCount} item(s) to Vault$suffix."))
            } else {
                emitEvent(ExplorerEvent.ShowMessage(batch.lastError ?: "Could not move to Vault."))
            }
            onDone?.invoke(batch.succeededCount)
        }
    }

    fun showProperties(item: ExplorerItem) {
        dismissItemActions()
        viewModelScope.launch {
            _propertiesTarget.value = container.storageRepository.buildProperties(item)
        }
    }

    fun dismissProperties() {
        _propertiesTarget.value = null
    }

    fun openNewTextFileDialog() {
        if (_uiState.value.canCreateFolderHere) _showNewTextFileDialog.value = true
    }

    fun dismissNewTextFileDialog() {
        _showNewTextFileDialog.value = false
    }

    fun confirmCreateTextFile(name: String) {
        val loc = _uiState.value.location
        _showNewTextFileDialog.value = false
        when (loc) {
            is ExplorerLocation.DirectFolder -> {
                viewModelScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        DirectStorageHelper.createTextFile(loc.currentPath, name, "")
                    }
                    res.onSuccess { createdFile ->
                        emitEvent(ExplorerEvent.ShowMessage("Created ${createdFile.name}"))
                        triggerFullRefreshAfterWrite(createdFile)
                    }.onFailure {
                        emitEvent(ExplorerEvent.ShowMessage(it.message ?: "Failed to create file."))
                    }
                }
            }
            is ExplorerLocation.SafFolder -> {
                viewModelScope.launch {
                    container.storageRepository.createTextFile(loc.treeUri, loc.currentDocumentId, name, "")
                        .onSuccess {
                            emitEvent(ExplorerEvent.ShowMessage("Created $name"))
                            triggerFullRefreshAfterWrite(null)
                        }
                        .onFailure {
                            emitEvent(ExplorerEvent.ShowMessage(it.message ?: "Failed to create file."))
                        }
                }
            }
            else -> Unit
        }
    }

    fun toggleViewMode() {
        _uiState.update {
            val next = if (it.viewMode == ExplorerViewMode.LIST) ExplorerViewMode.GRID else ExplorerViewMode.LIST
            viewModelScope.launch { container.settingsRepository.setViewMode(next) }
            it.copy(viewMode = next)
        }
    }

    fun setSearchOpen(open: Boolean) {
        _uiState.update {
            it.copy(
                isSearchOpen = open,
                searchQuery = if (open) it.searchQuery else ""
            )
        }
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setSort(field: ExplorerSortField) {
        _uiState.update { state ->
            val ascending = if (state.sortField == field) !state.sortAscending else field == ExplorerSortField.NAME
            viewModelScope.launch { container.settingsRepository.setSort(field, ascending) }
            state.copy(
                sortField = field,
                sortAscending = ascending,
                items = sortAndRemember(state.items, field, ascending)
            )
        }
    }

    fun toggleSelection(item: ExplorerItem) {
        _uiState.update { state ->
            val next = if (item.key in state.selectedKeys) {
                state.selectedKeys - item.key
            } else {
                state.selectedKeys + item.key
            }
            state.copy(selectedKeys = next)
        }
    }

    fun enterSelection(item: ExplorerItem) {
        _uiState.update { it.copy(selectedKeys = it.selectedKeys + item.key) }
    }

    fun selectAll() {
        _uiState.update { state ->
            val visible = filteredItems(state).map { it.key }.toSet()
            state.copy(selectedKeys = visible)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedKeys = emptySet()) }
    }

    fun setSelectedKeys(keys: Set<String>) {
        _uiState.update { it.copy(selectedKeys = keys) }
    }

    fun openItemActions(item: ExplorerItem) {
        _uiState.update { it.copy(actionTarget = item) }
    }

    fun dismissItemActions() {
        _uiState.update { it.copy(actionTarget = null) }
    }

    fun requestDeleteSingle(item: ExplorerItem) {
        _uiState.update { it.copy(actionTarget = null) }
        initiateDelete(listOf(item))
    }

    fun requestDeleteSelected() {
        val selected = _uiState.value.selectedItems
        if (selected.isEmpty()) return
        initiateDelete(selected)
    }

    private fun initiateDelete(targets: List<ExplorerItem>) {
        _uiState.update {
            it.copy(
                showDeleteDialog = true,
                pendingDeleteItems = targets
            )
        }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialog = false, pendingDeleteItems = emptyList()) }
    }

    fun confirmMovePendingToTrash() {
        val targets = _uiState.value.pendingDeleteItems
        _uiState.update {
            it.copy(
                showDeleteDialog = false,
                pendingDeleteItems = emptyList(),
                selectedKeys = emptySet()
            )
        }
        moveItemsToTrash(targets)
    }

    fun confirmDeleteSaf() {
        val targets = _uiState.value.pendingDeleteItems
        _uiState.update {
            it.copy(
                showDeleteDialog = false,
                pendingDeleteItems = emptyList(),
                selectedKeys = emptySet()
            )
        }
        if (targets.isEmpty()) return
        deleteItemsNow(targets)
    }

    fun onMediaStoreDeleteCompleted(succeeded: Boolean) {
        _uiState.update { it.copy(selectedKeys = emptySet()) }
        val extraTrashIds = pendingTrashDirectSafIds
        val mediaTrashUris = pendingTrashMediaUris
        val wasUntrash = pendingWasUntrash
        pendingTrashDirectSafIds = emptyList()
        pendingTrashMediaUris = emptyList()
        pendingWasUntrash = false

        if (succeeded) {
            when {
                wasUntrash -> {
                    emitEvent(ExplorerEvent.ShowMessage("Restored from Trash."))
                }
                mediaTrashUris.isNotEmpty() || extraTrashIds.isNotEmpty() -> {
                    val total = extraTrashIds.size + mediaTrashUris.size
                    emitEvent(
                        ExplorerEvent.ShowMessage(
                            message = "Moved $total item(s) to Trash.",
                            undoAction = ExplorerUndoAction.RestoreTrash(
                                entryIds = extraTrashIds,
                                mediaStoreUris = mediaTrashUris
                            )
                        )
                    )
                }
                else -> {
                    emitEvent(ExplorerEvent.ShowMessage("Completed."))
                }
            }
            viewModelScope.launch {
                container.searchRepository.rebuildIndex()
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
            }
        } else if (extraTrashIds.isNotEmpty()) {
            emitEvent(
                ExplorerEvent.ShowMessage(
                    message = "Moved ${extraTrashIds.size} item(s) to Trash.",
                    undoAction = ExplorerUndoAction.RestoreTrash(entryIds = extraTrashIds)
                )
            )
        }
    }

    fun requestRename(item: ExplorerItem) {
        _uiState.update { it.copy(actionTarget = null, renameTarget = item) }
    }

    fun dismissRenameDialog() {
        _uiState.update { it.copy(renameTarget = null) }
    }

    fun confirmRename(newName: String) {
        val target = _uiState.value.renameTarget ?: return
        _uiState.update { it.copy(renameTarget = null, selectedKeys = emptySet()) }
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = container.storageRepository.renameItem(target, newName)
            if (result.isSuccess) {
                val oldUri = target.uri.toString()
                container.searchRepository.removeUris(listOf(oldUri))
                container.storageRepository.removeRecentUris(listOf(oldUri))
                val newUri = result.getOrNull()
                val newFile = newUri?.takeIf { it.scheme == "file" }?.path?.let { File(it) }
                if (newFile != null) {
                    runCatching {
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(target.documentId, newFile.absolutePath),
                            null,
                            null
                        )
                    }
                }
                emitEvent(ExplorerEvent.ShowMessage("Renamed to $newName."))
                triggerFullRefreshAfterWrite(newFile)
            } else {
                emitEvent(
                    ExplorerEvent.ShowMessage(
                        result.exceptionOrNull()?.message ?: "Rename failed."
                    )
                )
            }
        }
    }

    fun openNewFolderDialog() {
        if (_uiState.value.canCreateFolderHere) {
            _uiState.update { it.copy(showNewFolderDialog = true) }
        }
    }

    fun dismissNewFolderDialog() {
        _uiState.update { it.copy(showNewFolderDialog = false) }
    }

    fun confirmCreateFolder(name: String) {
        val loc = _uiState.value.location
        _uiState.update { it.copy(showNewFolderDialog = false) }
        val context = getApplication<Application>()
        when (loc) {
            is ExplorerLocation.DirectFolder -> {
                viewModelScope.launch {
                    val result = withContext(Dispatchers.IO) {
                        DirectStorageHelper.createFolder(loc.currentPath, name)
                    }
                    if (result.isSuccess) {
                        emitEvent(ExplorerEvent.ShowMessage("Folder created."))
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        emitEvent(
                            ExplorerEvent.ShowMessage(
                                result.exceptionOrNull()?.message ?: "Could not create folder."
                            )
                        )
                    }
                }
            }
            is ExplorerLocation.SafFolder -> {
                viewModelScope.launch {
                    val result = ExplorerRepository.createSafFolder(
                        context = context,
                        treeUri = loc.treeUri,
                        parentDocumentId = loc.currentDocumentId,
                        folderName = name
                    )
                    if (result.isSuccess) {
                        emitEvent(ExplorerEvent.ShowMessage("Folder created."))
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        emitEvent(
                            ExplorerEvent.ShowMessage(
                                result.exceptionOrNull()?.message ?: "Could not create folder."
                            )
                        )
                    }
                }
            }
            else -> Unit
        }
    }

    fun filteredItems(state: ExplorerUiState = _uiState.value): List<ExplorerItem> {
        val showH = _showHidden.value
        val q = state.searchQuery.trim()
        return state.items.filter { item ->
            (showH || !item.name.startsWith(".")) &&
                (q.isEmpty() || item.name.contains(q, ignoreCase = true))
        }
    }

    private fun sortAndRemember(
        list: List<ExplorerItem>,
        field: ExplorerSortField,
        ascending: Boolean
    ): List<ExplorerItem> {
        val baseComparator: Comparator<ExplorerItem> = when (field) {
            ExplorerSortField.NAME -> compareBy { it.name.lowercase() }
            ExplorerSortField.DATE -> compareBy { it.lastModifiedMs }
            ExplorerSortField.SIZE -> compareBy { it.sizeBytes }
            ExplorerSortField.TYPE -> compareBy<ExplorerItem> { it.extensionBadge }.thenBy { it.name.lowercase() }
        }
        val directed = if (ascending) baseComparator else baseComparator.reversed()
        return list.sortedWith(compareByDescending<ExplorerItem> { it.isDirectory }.then(directed))
    }
}
