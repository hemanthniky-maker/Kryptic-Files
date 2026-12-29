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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ExplorerEvent {
    data class ShowMessage(val message: String) : ExplorerEvent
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

    private val _events = MutableStateFlow<ExplorerEvent?>(null)
    val events: StateFlow<ExplorerEvent?> = _events.asStateFlow()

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

    fun consumeEvent() {
        _events.value = null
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
        _events.value = ExplorerEvent.ShowMessage("Removed ${folder.displayName} shortcut.")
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
            _events.value = ExplorerEvent.ShowMessage("Storage root unavailable.")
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
        _events.value = ExplorerEvent.ShowMessage("Copied ${items.size} item(s). Open a folder to paste.")
    }

    fun cutItems(items: List<ExplorerItem>) {
        container.storageRepository.setClipboard(ClipboardMode.CUT, items)
        clearSelection()
        dismissItemActions()
        _events.value = ExplorerEvent.ShowMessage("Cut ${items.size} item(s). Open a folder to move.")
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
                    ).onSuccess { count ->
                        if (cutUris.isNotEmpty()) {
                            container.searchRepository.removeUris(cutUris)
                            container.storageRepository.removeRecentUris(cutUris)
                        }
                        _events.value = ExplorerEvent.ShowMessage("Pasted $count item(s).")
                        triggerFullRefreshAfterWrite(null)
                    }.onFailure { err ->
                        _events.value = ExplorerEvent.ShowMessage(err.message ?: "Paste failed.")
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
                    ).onSuccess { count ->
                        if (cutUris.isNotEmpty()) {
                            container.searchRepository.removeUris(cutUris)
                            container.storageRepository.removeRecentUris(cutUris)
                        }
                        _events.value = ExplorerEvent.ShowMessage("Pasted $count item(s).")
                        triggerFullRefreshAfterWrite(null)
                    }.onFailure { err ->
                        _events.value = ExplorerEvent.ShowMessage(err.message ?: "Paste failed.")
                    }
                    _isPasting.value = false
                }
            }
            else -> {
                _events.value = ExplorerEvent.ShowMessage("Open a folder to paste.")
            }
        }
    }

    fun duplicateItem(item: ExplorerItem) {
        dismissItemActions()
        viewModelScope.launch {
            container.storageRepository.duplicateItem(item)
                .onSuccess { createdUri ->
                    val createdFile = createdUri.takeIf { it.scheme == "file" }?.path?.let { File(it) }
                    _events.value = ExplorerEvent.ShowMessage("Duplicated ${item.name}")
                    triggerFullRefreshAfterWrite(createdFile)
                }
                .onFailure {
                    _events.value = ExplorerEvent.ShowMessage(it.message ?: "Duplicate failed.")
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
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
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
                        _events.value = ExplorerEvent.RequestMediaStoreDelete(
                            outcome.intentSender,
                            outcome.targetIds
                        )
                    }
                    is FileHelper.DeleteOutcome.Failed -> {
                        _events.value = ExplorerEvent.ShowMessage(outcome.reason)
                    }
                }
            }
            if (totalDeleted > 0) {
                _events.value = ExplorerEvent.ShowMessage("Deleted $totalDeleted item(s)")
                bumpRefreshSignal()
                refreshCurrentLocation()
            } else if (mediaItems.isEmpty()) {
                _events.value = ExplorerEvent.ShowMessage("Could not delete item(s).")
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
            var failure: Throwable? = null
            if (directItems.isNotEmpty()) {
                container.storageRepository.moveDirectItemsToTrash(directItems)
                    .onSuccess { total += it }
                    .onFailure { failure = it }
            }
            if (safItems.isNotEmpty()) {
                container.storageRepository.moveSafItemsToTrash(safItems)
                    .onSuccess { total += it }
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
                    _events.value = ExplorerEvent.RequestMediaStoreDelete(sender, mediaItems.map { it.key })
                } else {
                    _events.value = ExplorerEvent.ShowMessage("System Trash consent unavailable for MediaStore files.")
                }
                return@launch
            }
            if (total > 0) {
                _events.value = ExplorerEvent.ShowMessage("Moved $total item(s) to Trash.")
            } else {
                _events.value = ExplorerEvent.ShowMessage(failure?.message ?: "Could not move to Trash.")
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
            var lastError: String? = null
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                if (!destDir.exists()) destDir.mkdirs()
                for (item in items) {
                    runCatching {
                        val srcFile = when {
                            item.sourceKind == ExplorerSourceKind.DIRECT -> File(item.documentId)
                            item.uri.scheme == "file" && !item.uri.path.isNullOrBlank() -> File(item.uri.path!!)
                            else -> null
                        }
                        if (srcFile != null && srcFile.exists()) {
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
                                val deleted = runCatching {
                                    android.provider.DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                                }.getOrDefault(false) || runCatching {
                                    context.contentResolver.delete(item.uri, null, null) > 0
                                }.getOrDefault(false)
                                if (deleted) {
                                    removedUris += item.uri
                                } else {
                                    lastError = "Copied ${item.name}, but Android blocked deleting original."
                                }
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
                _events.value = ExplorerEvent.ShowMessage("$verb $count item(s) to ${destDir.name}.")
                if (move) {
                    scheduleBackgroundReindex(delayMs = 800L)
                }
            } else {
                _events.value = ExplorerEvent.ShowMessage(lastError ?: "Operation failed.")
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
            var moved = 0
            val removedUris = mutableListOf<Uri>()
            var lastError: String? = null
            files.forEachIndexed { idx, item ->
                onProgress?.invoke(idx + 1, files.size, item.name)
                val res = container.vaultRepository.importAndEncrypt(
                    sourceUri = item.uri,
                    deleteOriginalSaf = true
                )
                res.onSuccess {
                    moved++
                    removedUris += item.uri
                }.onFailure {
                    lastError = it.message
                }
            }
            if (removedUris.isNotEmpty()) {
                val removedStrs = removedUris.map { it.toString() }
                container.searchRepository.removeUris(removedStrs)
                container.storageRepository.removeRecentUris(removedStrs)
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
            }
            if (moved > 0) {
                _events.value = ExplorerEvent.ShowMessage("Moved $moved item(s) to Vault.")
            } else {
                _events.value = ExplorerEvent.ShowMessage(lastError ?: "Could not move to Vault.")
            }
            onDone?.invoke(moved)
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
                    val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        DirectStorageHelper.createTextFile(loc.currentPath, name, "")
                    }
                    res.onSuccess { createdFile ->
                        _events.value = ExplorerEvent.ShowMessage("Created ${createdFile.name}")
                        triggerFullRefreshAfterWrite(createdFile)
                    }.onFailure {
                        _events.value = ExplorerEvent.ShowMessage(it.message ?: "Failed to create file.")
                    }
                }
            }
            is ExplorerLocation.SafFolder -> {
                viewModelScope.launch {
                    container.storageRepository.createTextFile(loc.treeUri, loc.currentDocumentId, name, "")
                        .onSuccess {
                            _events.value = ExplorerEvent.ShowMessage("Created $name")
                            triggerFullRefreshAfterWrite(null)
                        }
                        .onFailure {
                            _events.value = ExplorerEvent.ShowMessage(it.message ?: "Failed to create file.")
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
        if (succeeded) {
            _events.value = ExplorerEvent.ShowMessage("Completed.")
            viewModelScope.launch {
                container.searchRepository.rebuildIndex()
                refreshCategoryTotals()
                bumpRefreshSignal()
                refreshCurrentLocation()
            }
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
                _events.value = ExplorerEvent.ShowMessage("Renamed to $newName.")
                triggerFullRefreshAfterWrite(newFile)
            } else {
                _events.value = ExplorerEvent.ShowMessage(
                    result.exceptionOrNull()?.message ?: "Rename failed."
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
                    val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        DirectStorageHelper.createFolder(loc.currentPath, name)
                    }
                    if (result.isSuccess) {
                        _events.value = ExplorerEvent.ShowMessage("Folder created.")
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        _events.value = ExplorerEvent.ShowMessage(
                            result.exceptionOrNull()?.message ?: "Could not create folder."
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
                        _events.value = ExplorerEvent.ShowMessage("Folder created.")
                        triggerFullRefreshAfterWrite(null)
                    } else {
                        _events.value = ExplorerEvent.ShowMessage(
                            result.exceptionOrNull()?.message ?: "Could not create folder."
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
