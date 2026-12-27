package com.example.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExplorerRepository
import com.example.model.BreadcrumbNode
import com.example.model.ExplorerItem
import com.example.model.ExplorerLocation
import com.example.model.ExplorerSortField
import com.example.model.ExplorerSourceKind
import com.example.model.ExplorerUiState
import com.example.model.ExplorerViewMode
import com.example.model.PinnedFolder
import com.example.util.FileHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ExplorerEvent {
    data class ShowMessage(val message: String) : ExplorerEvent
    data class RequestMediaStoreDelete(
        val intentSender: android.content.IntentSender,
        val targetKeys: List<String>
    ) : ExplorerEvent
}

class ExplorerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ExplorerUiState())
    val uiState: StateFlow<ExplorerUiState> = _uiState.asStateFlow()

    private val _events = MutableStateFlow<ExplorerEvent?>(null)
    val events: StateFlow<ExplorerEvent?> = _events.asStateFlow()

    init {
        refreshHome()
    }

    fun consumeEvent() {
        _events.value = null
    }

    fun refreshHome() {
        val context = getApplication<Application>()
        viewModelScope.launch {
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
        }
    }

    fun refreshCurrentLocation() {
        when (val loc = _uiState.value.location) {
            ExplorerLocation.Home -> refreshHome()
            ExplorerLocation.Cleaned -> loadCleaned()
            is ExplorerLocation.SafFolder -> loadSafFolder(loc)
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
        openSafRoot(pinned)
    }

    fun unpinFolder(folder: PinnedFolder) {
        val context = getApplication<Application>()
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.releasePersistableUriPermission(folder.treeUri, flags)
        }
        val remaining = ExplorerRepository.removePinnedFolder(context, folder.treeUri)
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

    fun openSubfolder(item: ExplorerItem) {
        if (!item.isDirectory) return
        val current = _uiState.value.location as? ExplorerLocation.SafFolder ?: return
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
    }

    fun navigateToBreadcrumb(index: Int) {
        val current = _uiState.value.location as? ExplorerLocation.SafFolder ?: return
        if (index < 0 || index >= current.breadcrumbs.size) return
        if (index == current.breadcrumbs.lastIndex) return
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

    /**
     * Handles system back inside Explorer. Returns true if consumed internally.
     */
    fun navigateUp(): Boolean {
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

    private fun loadSafFolder(location: ExplorerLocation.SafFolder) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = ExplorerRepository.listSafFolder(
                context = context,
                treeUri = location.treeUri,
                parentDocumentId = location.currentDocumentId
            )
            if (result.isSuccess) {
                val items = result.getOrThrow()
                _uiState.update { state ->
                    state.copy(
                        items = sortAndRemember(items, state.sortField, state.sortAscending),
                        isLoading = false,
                        errorMessage = null
                    )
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

    fun toggleViewMode() {
        _uiState.update {
            val next = if (it.viewMode == ExplorerViewMode.LIST) ExplorerViewMode.GRID else ExplorerViewMode.LIST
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
        val hasMediaStore = targets.any { it.sourceKind == ExplorerSourceKind.MEDIASTORE }
        if (hasMediaStore) {
            // System MediaStore confirmation popup handles user consent cleanly on API 30+
            val context = getApplication<Application>()
            when (val outcome = ExplorerRepository.prepareMediaStoreDelete(context, targets)) {
                is FileHelper.DeleteOutcome.DeletedDirectly -> {
                    _uiState.update { it.copy(selectedKeys = emptySet()) }
                    _events.value = ExplorerEvent.ShowMessage("Deleted ${outcome.count} item(s).")
                    refreshCurrentLocation()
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
        } else {
            _uiState.update {
                it.copy(
                    showDeleteDialog = true,
                    pendingDeleteItems = targets
                )
            }
        }
    }

    fun dismissDeleteDialog() {
        _uiState.update { it.copy(showDeleteDialog = false, pendingDeleteItems = emptyList()) }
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
        val context = getApplication<Application>()
        viewModelScope.launch {
            val (deleted, failed) = ExplorerRepository.deleteSafItems(context, targets)
            val msg = when {
                deleted > 0 && failed == 0 ->
                    if (deleted == 1) "Deleted item." else "Deleted $deleted items."
                deleted > 0 && failed > 0 ->
                    "Deleted $deleted item(s), $failed could not be deleted."
                else -> "Could not delete selected item(s)."
            }
            _events.value = ExplorerEvent.ShowMessage(msg)
            refreshCurrentLocation()
        }
    }

    fun onMediaStoreDeleteCompleted(succeeded: Boolean) {
        _uiState.update { it.copy(selectedKeys = emptySet()) }
        if (succeeded) {
            _events.value = ExplorerEvent.ShowMessage("Deleted from device.")
            refreshCurrentLocation()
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
            val result = ExplorerRepository.renameSafItem(context, target, newName)
            if (result.isSuccess) {
                _events.value = ExplorerEvent.ShowMessage("Renamed to $newName.")
                refreshCurrentLocation()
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
        val loc = _uiState.value.location as? ExplorerLocation.SafFolder ?: return
        _uiState.update { it.copy(showNewFolderDialog = false) }
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = ExplorerRepository.createSafFolder(
                context = context,
                treeUri = loc.treeUri,
                parentDocumentId = loc.currentDocumentId,
                folderName = name
            )
            if (result.isSuccess) {
                _events.value = ExplorerEvent.ShowMessage("Folder created.")
                refreshCurrentLocation()
            } else {
                _events.value = ExplorerEvent.ShowMessage(
                    result.exceptionOrNull()?.message ?: "Could not create folder."
                )
            }
        }
    }

    fun filteredItems(state: ExplorerUiState = _uiState.value): List<ExplorerItem> {
        val q = state.searchQuery.trim()
        return if (q.isEmpty()) state.items
        else state.items.filter { it.name.contains(q, ignoreCase = true) }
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
        // Always keep folders grouped cleanly above files
        return list.sortedWith(compareByDescending<ExplorerItem> { it.isDirectory }.then(directed))
    }
}
