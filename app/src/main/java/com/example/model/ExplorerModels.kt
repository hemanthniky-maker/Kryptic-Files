package com.example.model

import android.net.Uri
import java.util.Locale

enum class ExplorerFileType(val defaultBadge: String) {
    FOLDER(""),
    VIDEO("VID"),
    IMAGE("IMG"),
    AUDIO("AUD"),
    DOCUMENT("DOC"),
    ARCHIVE("ZIP"),
    APK("APK"),
    OTHER("FILE");

    companion object {
        private val videoExts = setOf("mp4", "mov", "m4v", "mkv", "webm", "avi", "3gp", "ts", "flv", "wmv")
        private val imageExts = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw")
        private val audioExts = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma")
        private val archiveExts = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz")
        private val docExts = setOf("pdf", "txt", "md", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "json", "xml", "srt", "vtt", "cube")

        fun resolve(isDirectory: Boolean, name: String, mimeType: String?): ExplorerFileType {
            if (isDirectory) return FOLDER
            val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = mimeType?.lowercase(Locale.US).orEmpty()
            return when {
                mime.startsWith("video/") || ext in videoExts -> VIDEO
                mime.startsWith("image/") || ext in imageExts -> IMAGE
                mime.startsWith("audio/") || ext in audioExts -> AUDIO
                ext == "apk" || mime == "application/vnd.android.package-archive" -> APK
                ext in archiveExts || mime.contains("zip") || mime.contains("compressed") || mime.contains("tar") -> ARCHIVE
                mime == "application/pdf" || mime.startsWith("text/") || ext in docExts -> DOCUMENT
                else -> OTHER
            }
        }

        fun resolveBadge(isDirectory: Boolean, name: String, type: ExplorerFileType): String {
            if (isDirectory) return ""
            val ext = name.substringAfterLast('.', "").uppercase(Locale.US)
            return if (ext.isNotBlank() && ext.length <= 4) ext else type.defaultBadge
        }
    }
}

enum class ExplorerSourceKind {
    MEDIASTORE,
    SAF,
    DIRECT
}

enum class ExplorerSortField(val label: String) {
    NAME("Name"),
    DATE("Date"),
    SIZE("Size"),
    TYPE("Type")
}

enum class ExplorerViewMode {
    LIST,
    GRID
}

data class BreadcrumbNode(
    val documentId: String,
    val label: String
)

data class PinnedFolder(
    val treeUri: Uri,
    val rootDocumentId: String,
    val displayName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

sealed interface ExplorerLocation {
    data object Home : ExplorerLocation
    data object Cleaned : ExplorerLocation
    data class SafFolder(
        val treeUri: Uri,
        val currentDocumentId: String,
        val rootName: String,
        val breadcrumbs: List<BreadcrumbNode>
    ) : ExplorerLocation
    data class DirectFolder(
        val rootPath: String,
        val currentPath: String,
        val rootName: String,
        val breadcrumbs: List<BreadcrumbNode>
    ) : ExplorerLocation
}

data class ExplorerItem(
    val uri: Uri,
    val documentId: String,
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val fileType: ExplorerFileType,
    val extensionBadge: String,
    val sourceKind: ExplorerSourceKind,
    val parentTreeUri: Uri? = null,
    val durationMs: Long = 0L,
    val folderPath: String = ""
) {
    val key: String get() = uri.toString()
    val isVideo: Boolean get() = fileType == ExplorerFileType.VIDEO
    val isImage: Boolean get() = fileType == ExplorerFileType.IMAGE
}

data class ExplorerUiState(
    val location: ExplorerLocation = ExplorerLocation.Home,
    val pinnedFolders: List<PinnedFolder> = emptyList(),
    val cleanedCount: Int = 0,
    val items: List<ExplorerItem> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val searchQuery: String = "",
    val isSearchOpen: Boolean = false,
    val sortField: ExplorerSortField = ExplorerSortField.DATE,
    val sortAscending: Boolean = false,
    val viewMode: ExplorerViewMode = ExplorerViewMode.LIST,
    val selectedKeys: Set<String> = emptySet(),
    val actionTarget: ExplorerItem? = null,
    val showDeleteDialog: Boolean = false,
    val pendingDeleteItems: List<ExplorerItem> = emptyList(),
    val renameTarget: ExplorerItem? = null,
    val showNewFolderDialog: Boolean = false
) {
    val isSelectionMode: Boolean get() = selectedKeys.isNotEmpty()
    val selectedItems: List<ExplorerItem> get() = items.filter { it.key in selectedKeys }
    val selectedVideoItems: List<ExplorerItem> get() = selectedItems.filter { it.isVideo }
    val canCreateFolderHere: Boolean
        get() = location is ExplorerLocation.SafFolder || location is ExplorerLocation.DirectFolder
}
