package com.example.explorer.ui

import android.net.Uri
import com.example.explorer.search.ExplorerCategory
import com.example.model.ExplorerItem

/**
 * Internal sub-routes strictly scoped inside Tab 1 (Explorer).
 */
sealed interface ExplorerSubRoute {
    data object None : ExplorerSubRoute
    data object ToolsHub : ExplorerSubRoute
    data object Search : ExplorerSubRoute
    data class Category(val category: ExplorerCategory) : ExplorerSubRoute
    data object Favorites : ExplorerSubRoute
    data object Bookmarks : ExplorerSubRoute
    data object Recents : ExplorerSubRoute
    data object Trash : ExplorerSubRoute
    data object Analyzer : ExplorerSubRoute
    data class Archives(
        val initialUri: Uri? = null,
        val initialName: String = "",
        val createUris: List<Pair<Uri, String>> = emptyList()
    ) : ExplorerSubRoute
    data object Transfer : ExplorerSubRoute
    data object Apps : ExplorerSubRoute
    data object Vault : ExplorerSubRoute
    data object Settings : ExplorerSubRoute
    data class ImageViewer(
        val items: List<ExplorerItem>,
        val initialIndex: Int,
        val readOnly: Boolean = false
    ) : ExplorerSubRoute
    data class ImageEditor(val uri: Uri, val title: String) : ExplorerSubRoute
    data class VideoPlayer(
        val uri: Uri,
        val title: String,
        val videoList: List<Pair<Uri, String>> = emptyList(),
        val readOnly: Boolean = false
    ) : ExplorerSubRoute
    data class AudioPlayer(
        val uri: Uri,
        val title: String,
        val queue: List<Pair<Uri, String>> = emptyList()
    ) : ExplorerSubRoute
    data class DocumentViewer(
        val uri: Uri,
        val title: String,
        val mimeType: String,
        val docList: List<Triple<Uri, String, String>> = emptyList(),
        val readOnly: Boolean = false
    ) : ExplorerSubRoute
    data class ApkPreview(val uri: Uri, val title: String) : ExplorerSubRoute
}

fun ExplorerSubRoute.isFullScreen(): Boolean = this != ExplorerSubRoute.None
