package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.safeDrawing
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.DriveUploader
import com.example.ui.EditorEvent
import com.example.ui.EditorViewModel
import com.example.ui.ExplorerEvent
import com.example.ui.ExplorerViewModel
import com.example.ui.KrypticScreenEvent
import com.example.ui.MainViewModel
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ExplorerScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.theme.KrypticDysmantleTheme
import com.example.util.FileHelper
import com.example.explorer.analyzer.AnalyzerScreen
import com.example.explorer.applications.AppsScreen
import com.example.explorer.archives.ArchivesScreen
import com.example.explorer.search.ExplorerCategory
import com.example.explorer.search.SearchScreen
import com.example.explorer.security.VaultScreen
import com.example.explorer.settings.ExplorerSettings
import com.example.explorer.settings.SettingsScreen
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.storage.DirectStorageHelper
import com.example.explorer.transfer.TransferScreen
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.ui.BookmarksListScreen
import com.example.explorer.ui.CategoryItemsScreen
import com.example.explorer.ui.ExplorerFilePropertiesDialog
import com.example.explorer.ui.ExplorerQuickActionsDialog
import com.example.explorer.ui.ExplorerSubRoute
import com.example.explorer.ui.ExplorerToolsHubScreen
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.explorer.ui.InAppFolderPickerDialog
import com.example.explorer.ui.RecentsScreen
import com.example.explorer.ui.TrashScreen
import com.example.explorer.ui.defaultStorageRoot
import com.example.explorer.ui.isFullScreen
import com.example.explorer.utilities.ImageOutputFormat
import com.example.explorer.utilities.ImageProcessOptions
import com.example.explorer.viewers.ApkPreviewScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import com.example.explorer.viewers.AudioPlayerScreen
import com.example.explorer.viewers.DocumentViewerScreen
import com.example.explorer.viewers.ImageEditorScreen
import com.example.explorer.viewers.ImageViewerScreen
import com.example.explorer.viewers.VideoPlayerScreen
import com.example.model.ExplorerFileType
import com.example.model.ExplorerItem
import com.example.model.ExplorerLocation
import com.example.model.ExplorerSourceKind
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

object KrypticRoutes {
    const val EXPLORER = "explorer"
    const val EDITOR = "editor"
    const val DISMANTLE = "dismantle"
    const val INSPECT = "inspect"
    const val PROCESSING = "processing"
    const val RESULT = "result"

    val rootTabs = setOf(EXPLORER, EDITOR, DISMANTLE)
}

private enum class EditorExplorerPickMode {
    NONE,
    CLIPS,
    AUDIO,
    SUBTITLES,
    EXPORT_FOLDER
}

private data class RootTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val rootTabItems = listOf(
    RootTabItem(
        route = KrypticRoutes.EXPLORER,
        labelRes = R.string.nav_explorer,
        selectedIcon = Icons.Rounded.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        testTag = "nav_tab_explorer"
    ),
    RootTabItem(
        route = KrypticRoutes.EDITOR,
        labelRes = R.string.nav_editor,
        selectedIcon = Icons.Rounded.MovieCreation,
        unselectedIcon = Icons.Outlined.MovieCreation,
        testTag = "nav_tab_editor"
    ),
    RootTabItem(
        route = KrypticRoutes.DISMANTLE,
        labelRes = R.string.nav_dismantle,
        selectedIcon = Icons.Rounded.Shield,
        unselectedIcon = Icons.Outlined.Shield,
        testTag = "nav_tab_dismantle"
    )
)

class MainActivity : FragmentActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val explorerViewModel: ExplorerViewModel by viewModels()
    private val editorViewModel: EditorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )

        setContent {
            KrypticDysmantleTheme(darkTheme = true) {
                KrypticApp(
                    viewModel = viewModel,
                    explorerViewModel = explorerViewModel,
                    editorViewModel = editorViewModel
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KrypticApp(
    viewModel: MainViewModel,
    explorerViewModel: ExplorerViewModel,
    editorViewModel: EditorViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val screenEvent by viewModel.events.collectAsStateWithLifecycle()

    val explorerState by explorerViewModel.uiState.collectAsStateWithLifecycle()
    val explorerSubRoute by explorerViewModel.subRoute.collectAsStateWithLifecycle()
    val explorerHasFullAccess by explorerViewModel.hasFullStorageAccess.collectAsStateWithLifecycle()
    val explorerDirectVolumes by explorerViewModel.directVolumes.collectAsStateWithLifecycle()
    val explorerCategoryTotals by explorerViewModel.categoryTotals.collectAsStateWithLifecycle()
    val explorerRecentCarousel by explorerViewModel.recentCarouselItems.collectAsStateWithLifecycle()
    val explorerCounts by explorerViewModel.counts.collectAsStateWithLifecycle()
    val explorerClipboard by explorerViewModel.clipboard.collectAsStateWithLifecycle()
    val explorerIsPasting by explorerViewModel.isPasting.collectAsStateWithLifecycle()
    val explorerProperties by explorerViewModel.propertiesTarget.collectAsStateWithLifecycle()
    val explorerShowNewText by explorerViewModel.showNewTextFileDialog.collectAsStateWithLifecycle()
    val explorerShowHidden by explorerViewModel.showHidden.collectAsStateWithLifecycle()
    val explorerOpenInternally by explorerViewModel.openInternally.collectAsStateWithLifecycle()
    val explorerGridColumns by explorerViewModel.gridColumns.collectAsStateWithLifecycle()
    val explorerRefreshSignal by explorerViewModel.refreshSignal.collectAsStateWithLifecycle()
    var overlayActionItem by remember { mutableStateOf<ExplorerItem?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                explorerViewModel.refreshStorageAccess()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()
    val editorFilmstrips by editorViewModel.filmstrips.collectAsStateWithLifecycle()
    val editorWaveforms by editorViewModel.waveforms.collectAsStateWithLifecycle()
    val editorDraftThumbnails by editorViewModel.draftThumbnails.collectAsStateWithLifecycle()
    val editorEvent by editorViewModel.event.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: KrypticRoutes.EXPLORER
    val isEditorActiveWorkspace = currentRoute == KrypticRoutes.EDITOR && editorState.project != null
    val isExplorerFullScreen = currentRoute == KrypticRoutes.EXPLORER && explorerSubRoute.isFullScreen()
    val showBottomBar = currentRoute in KrypticRoutes.rootTabs && !isEditorActiveWorkspace && !isExplorerFullScreen

    var pendingStartAfterPermission by remember { mutableStateOf(false) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDriveTargetIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var editorPickMode by remember { mutableStateOf(EditorExplorerPickMode.NONE) }
    var reopenExportAfterFolderPick by remember { mutableStateOf(false) }

    fun navigateToRootTab(route: String) {
        if (currentRoute == route) return
        if (route == KrypticRoutes.EDITOR) {
            editorPickMode = EditorExplorerPickMode.NONE
            if (reopenExportAfterFolderPick) {
                reopenExportAfterFolderPick = false
                editorViewModel.openExportSheet()
            }
        }
        if (route == KrypticRoutes.EXPLORER) {
            explorerViewModel.refreshCurrentLocation()
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun sendMediaUrisToEditor(uris: List<Uri>) {
        if (uris.isEmpty()) return
        editorPickMode = EditorExplorerPickMode.NONE
        reopenExportAfterFolderPick = false
        explorerViewModel.openSubRoute(ExplorerSubRoute.None)
        editorViewModel.openOrAddClips(uris)
        navigateToRootTab(KrypticRoutes.EDITOR)
    }

    fun openExplorerForEditorPick(mode: EditorExplorerPickMode) {
        editorPickMode = mode
        when (mode) {
            EditorExplorerPickMode.CLIPS -> {
                if (explorerHasFullAccess) {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.VIDEOS))
                } else {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                }
            }
            EditorExplorerPickMode.AUDIO -> {
                if (explorerHasFullAccess) {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.AUDIO))
                } else {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                }
            }
            EditorExplorerPickMode.SUBTITLES -> {
                if (explorerHasFullAccess) {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.DOCUMENTS))
                } else {
                    explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                }
            }
            EditorExplorerPickMode.EXPORT_FOLDER -> {
                reopenExportAfterFolderPick = true
                editorViewModel.dismissExportSheet()
                explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                if (explorerHasFullAccess) {
                    val savedPath = editorState.exportSettings.exportFolderPath
                    val targetDir = when {
                        !savedPath.isNullOrBlank() && java.io.File(savedPath).isDirectory -> savedPath
                        else -> {
                            val moviesDir = android.os.Environment.getExternalStoragePublicDirectory(
                                android.os.Environment.DIRECTORY_MOVIES
                            )
                            val krypticDir = java.io.File(moviesDir, "Kryptic Files")
                            if (krypticDir.isDirectory) krypticDir.absolutePath else moviesDir.absolutePath
                        }
                    }
                    explorerViewModel.openDirectPath(targetDir)
                }
            }
            EditorExplorerPickMode.NONE -> return
        }
        navigateToRootTab(KrypticRoutes.EXPLORER)
    }

    // Full storage access launchers (Android 11+ All Files Access / Android 10- R/W)
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        explorerViewModel.refreshStorageAccess()
    }

    val legacyStoragePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        explorerViewModel.refreshStorageAccess()
    }

    fun requestFullStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                allFilesAccessLauncher.launch(DirectStorageHelper.buildAllFilesAccessIntent(context))
            }.onFailure {
                runCatching {
                    allFilesAccessLauncher.launch(DirectStorageHelper.buildFallbackAllFilesAccessIntent())
                }.onFailure {
                    viewModel.notifyMessage("Open App Settings to grant All files access.")
                }
            }
        } else {
            legacyStoragePermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    // SAF folder picker (kept as optional fallback)
    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            explorerViewModel.onSafFolderConnected(treeUri)
        }
    }

    // MediaStore delete consent launcher for Explorer
    val explorerMediaStoreDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        explorerViewModel.onMediaStoreDeleteCompleted(result.resultCode == Activity.RESULT_OK)
    }

    // Editor multi-clip picker (zero-permission Photo Picker for videos & images)
    val editorPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            sendMediaUrisToEditor(uris)
        }
    }

    // Zero-permission system audio fallback when All Files Access isn't granted
    val editorAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            editorViewModel.addAudioTrack(uri)
        }
    }

    // Zero-permission system SRT/VTT subtitle fallback when All Files Access isn't granted
    val editorSrtPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            editorViewModel.importSrt(uri)
        }
    }

    // Editor in-app clip, audio & subtitle pickers
    var showEditorClipPicker by remember { mutableStateOf(false) }
    var showEditorAudioPicker by remember { mutableStateOf(false) }
    var showEditorSrtPicker by remember { mutableStateOf(false) }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = Identity.getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank() && pendingDriveTargetIds.isNotEmpty()) {
                    viewModel.uploadResultsToDrive(pendingDriveTargetIds, token)
                } else {
                    viewModel.notifyMessage("Google Drive authorization returned no access token.")
                }
            }.onFailure { err ->
                viewModel.notifyMessage(err.message ?: "Google Drive authorization failed.")
            }
        } else {
            viewModel.notifyMessage("Google Drive upload cancelled.")
        }
        pendingDriveTargetIds = emptyList()
    }

    fun requestDriveUpload(targetIds: List<String>) {
        if (targetIds.isEmpty()) return
        val authRequest = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveUploader.DRIVE_FILE_SCOPE)))
            .build()

        Identity.getAuthorizationClient(context)
            .authorize(authRequest)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val intentSender = authResult.pendingIntent?.intentSender
                    if (intentSender != null) {
                        pendingDriveTargetIds = targetIds
                        driveAuthLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                    } else {
                        viewModel.notifyMessage("Unable to open Google Drive sign-in.")
                    }
                } else {
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        viewModel.uploadResultsToDrive(targetIds, token)
                    } else {
                        viewModel.notifyMessage("Google Drive did not return an access token.")
                    }
                }
            }
            .addOnFailureListener { err ->
                viewModel.notifyMessage(
                    err.message ?: "Google Drive authorization unavailable on this device."
                )
            }
    }

    val deleteOriginalLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingDeleteIds.isNotEmpty()) {
            viewModel.markOriginalsDeleted(pendingDeleteIds)
            explorerViewModel.refreshCurrentLocation()
        } else if (result.resultCode != Activity.RESULT_OK) {
            viewModel.dismissDeleteOriginalPopup()
        }
        pendingDeleteIds = emptyList()
    }

    fun triggerDeleteOriginals() {
        val targets = uiState.deletableResults.mapNotNull { res ->
            res.sourceUri?.let { uri ->
                Triple(res.id, uri, res.sourceName to res.beforeInfo.fileSizeBytes)
            }
        }
        when (val outcome = FileHelper.prepareDeleteOriginals(context, targets)) {
            is FileHelper.DeleteOutcome.DeletedDirectly -> {
                viewModel.markOriginalsDeleted(targets.map { it.first })
                explorerViewModel.refreshCurrentLocation()
            }

            is FileHelper.DeleteOutcome.RequiresUserConsent -> {
                pendingDeleteIds = outcome.targetIds
                deleteOriginalLauncher.launch(
                    IntentSenderRequest.Builder(outcome.intentSender).build()
                )
            }

            is FileHelper.DeleteOutcome.Failed -> {
                viewModel.notifyMessage(outcome.reason)
            }
        }
    }

    // Android 13+ notification permission launcher (only requested when user starts cleaning)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        if (pendingStartAfterPermission) {
            pendingStartAfterPermission = false
            viewModel.startCleaning()
        }
    }

    // Zero-permission Android Photo Picker launchers (single & multiple MP4/MOV videos)
    val multiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 10)
    ) { uris ->
        if (uris.isNotEmpty()) {
            val append = navController.currentDestination?.route == KrypticRoutes.INSPECT
            viewModel.onVideosPicked(uris, append = append)
        }
    }

    val singlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val append = navController.currentDestination?.route == KrypticRoutes.INSPECT
            viewModel.onVideosPicked(listOf(uri), append = append)
        }
    }

    fun launchMultiPicker() {
        multiPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    fun launchSinglePicker() {
        singlePickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
        )
    }

    fun requestCleanWithNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startCleaning()
            } else {
                pendingStartAfterPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.startCleaning()
        }
    }

    LaunchedEffect(screenEvent) {
        val event = screenEvent ?: return@LaunchedEffect
        when (event) {
            KrypticScreenEvent.NavigateToInspect -> {
                if (navController.currentDestination?.route != KrypticRoutes.INSPECT) {
                    navController.navigate(KrypticRoutes.INSPECT) {
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToProcessing -> {
                if (navController.currentDestination?.route != KrypticRoutes.PROCESSING) {
                    navController.navigate(KrypticRoutes.PROCESSING) {
                        popUpTo(KrypticRoutes.DISMANTLE) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToResult -> {
                explorerViewModel.refreshHome()
                if (navController.currentDestination?.route != KrypticRoutes.RESULT) {
                    navController.navigate(KrypticRoutes.RESULT) {
                        popUpTo(KrypticRoutes.DISMANTLE) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToHome -> {
                explorerViewModel.refreshHome()
                val popped = navController.popBackStack(KrypticRoutes.DISMANTLE, inclusive = false)
                if (!popped) {
                    navigateToRootTab(KrypticRoutes.DISMANTLE)
                }
            }

            is KrypticScreenEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
            }
        }
        viewModel.consumeEvent()
    }

    LaunchedEffect(explorerViewModel) {
        var snackbarJob: Job? = null
        explorerViewModel.events.collect { event ->
            when (event) {
                is ExplorerEvent.ShowMessage -> {
                    snackbarJob?.cancel()
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarJob = launch {
                        val res = snackbarHostState.showSnackbar(
                            message = event.message,
                            actionLabel = if (event.undoAction != null) "Undo" else null,
                            withDismissAction = event.undoAction != null,
                            duration = if (event.undoAction != null) SnackbarDuration.Long else SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed && event.undoAction != null) {
                            explorerViewModel.performUndo(event.undoAction)
                        }
                    }
                }

                is ExplorerEvent.RequestMediaStoreDelete -> {
                    explorerMediaStoreDeleteLauncher.launch(
                        IntentSenderRequest.Builder(event.intentSender).build()
                    )
                }
            }
        }
    }

    LaunchedEffect(editorEvent) {
        val event = editorEvent ?: return@LaunchedEffect
        when (event) {
            is EditorEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
            }

            is EditorEvent.ExportCompletedRefreshExplorer -> {
                explorerViewModel.triggerFullRefreshAfterWrite()
            }

            is EditorEvent.HandOffToDismantle -> {
                explorerViewModel.triggerFullRefreshAfterWrite()
                viewModel.onVideosPicked(listOf(event.uri), append = false)
            }
        }
        editorViewModel.consumeEvent()
    }

    val slideSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = if (isEditorActiveWorkspace) Modifier.padding(bottom = 64.dp) else Modifier
            )
        },
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut()
            ) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.96f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 0.dp
                ) {
                    rootTabItems.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToRootTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(id = tab.labelRes)
                                )
                            },
                            label = {
                                Text(
                                    text = stringResource(id = tab.labelRes),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        val displayedExplorerItems = remember(
            explorerState.items,
            explorerState.searchQuery
        ) {
            explorerViewModel.filteredItems(explorerState)
        }

        NavHost(
            navController = navController,
            startDestination = KrypticRoutes.EXPLORER,
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding()
                )
                .consumeWindowInsets(innerPadding),
            enterTransition = {
                if (targetState.destination.route in KrypticRoutes.rootTabs &&
                    initialState.destination.route in KrypticRoutes.rootTabs
                ) {
                    fadeIn()
                } else {
                    slideInHorizontally(animationSpec = slideSpring) { it / 4 } + fadeIn()
                }
            },
            exitTransition = {
                if (targetState.destination.route in KrypticRoutes.rootTabs &&
                    initialState.destination.route in KrypticRoutes.rootTabs
                ) {
                    fadeOut()
                } else {
                    slideOutHorizontally(animationSpec = slideSpring) { -it / 5 } + fadeOut()
                }
            },
            popEnterTransition = {
                if (targetState.destination.route in KrypticRoutes.rootTabs &&
                    initialState.destination.route in KrypticRoutes.rootTabs
                ) {
                    fadeIn()
                } else {
                    slideInHorizontally(animationSpec = slideSpring) { -it / 5 } + fadeIn()
                }
            },
            popExitTransition = {
                if (targetState.destination.route in KrypticRoutes.rootTabs &&
                    initialState.destination.route in KrypticRoutes.rootTabs
                ) {
                    fadeOut()
                } else {
                    slideOutHorizontally(animationSpec = slideSpring) { it / 4 } + fadeOut()
                }
            }
        ) {
            composable(KrypticRoutes.EXPLORER) {
                fun shareableUriFor(uri: Uri): Uri {
                    if (uri.scheme != "file") return uri
                    val match = displayedExplorerItems.firstOrNull { it.uri == uri }
                    if (match != null) return DirectStorageHelper.toShareableUri(context, match)
                    val path = uri.path ?: return uri
                    return runCatching {
                        androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            java.io.File(path)
                        )
                    }.getOrDefault(uri)
                }

                fun openExternally(uri: Uri, mime: String) {
                    runCatching {
                        val safeUri = shareableUriFor(uri)
                        val openIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(safeUri, mime.ifBlank { "*/*" })
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(openIntent)
                    }.onFailure {
                        viewModel.notifyMessage("No app available to open this file.")
                    }
                }

                fun shareUrisHelper(uris: List<Uri>) {
                    runCatching {
                        val safeUris = uris.map(::shareableUriFor)
                        val shareIntent = if (safeUris.size == 1) {
                            val first = displayedExplorerItems.firstOrNull { it.uri == uris.first() }
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND).apply {
                                    type = first?.mimeType?.ifBlank { "*/*" } ?: "*/*"
                                    putExtra(Intent.EXTRA_STREAM, safeUris.first())
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                                "Share file"
                            )
                        } else {
                            Intent.createChooser(
                                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                    type = "*/*"
                                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(safeUris))
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                },
                                "Share files"
                            )
                        }
                        context.startActivity(shareIntent)
                    }
                }

                fun buildItemForUri(uri: Uri, title: String, mime: String = "*/*"): ExplorerItem {
                    displayedExplorerItems.firstOrNull { it.uri == uri }?.let { return it }
                    val isDirect = uri.scheme == "file" && uri.path != null
                    val file = if (isDirect) java.io.File(uri.path!!) else null
                    val isSaf = uri.toString().contains("/tree/")
                    val safTreeUri = if (isSaf) {
                        runCatching {
                            val treeId = android.provider.DocumentsContract.getTreeDocumentId(uri)
                            android.provider.DocumentsContract.buildTreeDocumentUri(uri.authority, treeId)
                        }.getOrNull()
                    } else null
                    val resolvedDocId = when {
                        isDirect -> file?.absolutePath ?: uri.path.orEmpty()
                        isSaf -> runCatching { android.provider.DocumentsContract.getDocumentId(uri) }.getOrNull()
                            ?: uri.lastPathSegment ?: title
                        else -> uri.lastPathSegment ?: title
                    }
                    val type = ExplorerFileType.resolve(false, title, mime)
                    return ExplorerItem(
                        uri = uri,
                        documentId = resolvedDocId,
                        name = title,
                        isDirectory = false,
                        mimeType = mime,
                        sizeBytes = file?.takeIf { it.exists() }?.length() ?: 0L,
                        lastModifiedMs = file?.takeIf { it.exists() }?.lastModified() ?: 0L,
                        fileType = type,
                        extensionBadge = ExplorerFormatters.badgeOf(false, title, type.defaultBadge),
                        sourceKind = when {
                            isDirect -> ExplorerSourceKind.DIRECT
                            isSaf -> ExplorerSourceKind.SAF
                            else -> ExplorerSourceKind.MEDIASTORE
                        },
                        parentTreeUri = safTreeUri
                    )
                }

                fun editExplorerItem(item: ExplorerItem) {
                    if (item.isVideo) {
                        editorViewModel.openOrAddClips(listOf(item.uri))
                        navigateToRootTab(KrypticRoutes.EDITOR)
                    } else if (item.isImage) {
                        explorerViewModel.openSubRoute(ExplorerSubRoute.ImageEditor(item.uri, item.name))
                    }
                }

                fun openExplorerItemFromList(item: ExplorerItem, contextList: List<ExplorerItem>) {
                    if (item.isDirectory) {
                        explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                        explorerViewModel.openSubfolder(item)
                        return
                    }
                    when (editorPickMode) {
                        EditorExplorerPickMode.CLIPS -> {
                            if (item.isVideo || item.isImage) {
                                sendMediaUrisToEditor(listOf(item.uri))
                                return
                            }
                        }
                        EditorExplorerPickMode.AUDIO -> {
                            if (item.fileType == ExplorerFileType.AUDIO) {
                                editorPickMode = EditorExplorerPickMode.NONE
                                explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                                editorViewModel.addAudioTrack(item.uri)
                                navigateToRootTab(KrypticRoutes.EDITOR)
                                return
                            }
                        }
                        EditorExplorerPickMode.SUBTITLES -> {
                            val ext = item.name.substringAfterLast('.', "").lowercase()
                            if (ext == "srt" || ext == "vtt") {
                                editorPickMode = EditorExplorerPickMode.NONE
                                explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                                editorViewModel.importSrt(item.uri)
                                navigateToRootTab(KrypticRoutes.EDITOR)
                                return
                            }
                        }
                        EditorExplorerPickMode.EXPORT_FOLDER,
                        EditorExplorerPickMode.NONE -> Unit
                    }
                    explorerViewModel.recordRecentOpen(item)
                    if (!explorerOpenInternally) {
                        openExternally(item.uri, item.mimeType)
                        return
                    }
                    when (item.fileType) {
                        ExplorerFileType.IMAGE -> {
                            val imgs = contextList.filter { it.isImage }.ifEmpty { listOf(item) }
                            val idx = imgs.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                            explorerViewModel.openSubRoute(ExplorerSubRoute.ImageViewer(imgs, idx))
                        }
                        ExplorerFileType.VIDEO -> {
                            val videos = contextList.filter { it.isVideo }
                                .map { it.uri to it.name }
                                .ifEmpty { listOf(item.uri to item.name) }
                            explorerViewModel.openSubRoute(ExplorerSubRoute.VideoPlayer(item.uri, item.name, videos))
                        }
                        ExplorerFileType.AUDIO -> {
                            val audioQueue = contextList.filter { it.fileType == ExplorerFileType.AUDIO }
                                .map { it.uri to it.name }
                                .ifEmpty { listOf(item.uri to item.name) }
                            explorerViewModel.openSubRoute(ExplorerSubRoute.AudioPlayer(item.uri, item.name, audioQueue))
                        }
                        ExplorerFileType.DOCUMENT -> {
                            val docs = contextList.filter { it.fileType == ExplorerFileType.DOCUMENT }
                                .map { Triple(it.uri, it.name, it.mimeType) }
                                .ifEmpty { listOf(Triple(item.uri, item.name, item.mimeType)) }
                            explorerViewModel.openSubRoute(ExplorerSubRoute.DocumentViewer(item.uri, item.name, item.mimeType, docs))
                        }
                        ExplorerFileType.APK -> {
                            explorerViewModel.openSubRoute(ExplorerSubRoute.ApkPreview(item.uri, item.name))
                        }
                        ExplorerFileType.ARCHIVE -> {
                            explorerViewModel.openSubRoute(ExplorerSubRoute.Archives(initialUri = item.uri, initialName = item.name))
                        }
                        else -> openExternally(item.uri, item.mimeType)
                    }
                }

                fun openExplorerItem(item: ExplorerItem) {
                    openExplorerItemFromList(item, displayedExplorerItems)
                }

                val c = explorerViewModel.container
                val explorerScope = rememberCoroutineScope()
                val explorerSettings by c.settingsRepository.settingsFlow
                    .collectAsStateWithLifecycle(initialValue = ExplorerSettings())
                // Hoisted above sub-route switch so Explorer scroll position survives opening Trash, Recents, viewers, etc.
                val explorerHomeListState = rememberLazyListState()
                val explorerFolderListState = rememberLazyListState()
                val explorerFolderGridState = rememberLazyGridState()
                var batchConvertTargets by remember { mutableStateOf<List<ExplorerItem>?>(null) }
                var batchWorkLabel by remember { mutableStateOf<String?>(null) }
                var pendingFolderTransfer by remember { mutableStateOf<Pair<Boolean, List<ExplorerItem>>?>(null) } // move? to items

                fun refreshExplorerFiles(savedFile: java.io.File? = null) {
                    explorerViewModel.triggerFullRefreshAfterWrite(savedFile)
                }

                fun handleMoveToVault(items: List<ExplorerItem>, onComplete: ((Int) -> Unit)? = null) {
                    val files = items.filterNot { it.isDirectory }
                    if (files.isEmpty()) {
                        onComplete?.invoke(0)
                        return
                    }
                    explorerScope.launch {
                        if (!c.vaultRepository.hasPin()) {
                            explorerViewModel.openSubRoute(ExplorerSubRoute.Vault)
                            viewModel.notifyMessage("Set a Vault PIN first, then tap + to add files.")
                            onComplete?.invoke(0)
                            return@launch
                        }
                        batchWorkLabel = if (files.size == 1) "Moving to Vault…" else "Moving 1/${files.size} to Vault…"
                        explorerViewModel.moveItemsToVault(
                            items = files,
                            onProgress = { idx, total, _ ->
                                batchWorkLabel = "Moving $idx/$total to Vault…"
                            },
                            onDone = { moved ->
                                batchWorkLabel = null
                                onComplete?.invoke(moved)
                            }
                        )
                    }
                }

                fun runImagesToPdf(images: List<ExplorerItem>) {
                    if (images.isEmpty()) return
                    batchWorkLabel = "Creating PDF from ${images.size} image(s)…"
                    explorerScope.launch {
                        val uris = images.map { it.uri }
                        val res = c.pdfUtilitiesRepository.imagesToPdf(
                            uris,
                            images.first().name.substringBeforeLast('.').ifBlank { "images" } + ".pdf"
                        )
                        res.onSuccess { tmpFile ->
                            val dir = DirectSaveHelper.resolveTargetDir(context, uris)
                            val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                context = context,
                                sourceFile = tmpFile,
                                targetDir = dir,
                                desiredName = tmpFile.name
                            )
                            tmpFile.delete()
                            savedRes.onSuccess { saved ->
                                refreshExplorerFiles(saved)
                                viewModel.notifyMessage("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                            }.onFailure { err ->
                                viewModel.notifyMessage(err.message ?: "Save failed")
                            }
                        }.onFailure { err ->
                            viewModel.notifyMessage(err.message ?: "Images to PDF failed")
                        }
                        batchWorkLabel = null
                    }
                }

                fun runMergePdfs(pdfs: List<ExplorerItem>) {
                    if (pdfs.size < 2) return
                    batchWorkLabel = "Merging ${pdfs.size} PDFs…"
                    explorerScope.launch {
                        val uris = pdfs.map { it.uri }
                        val res = c.pdfUtilitiesRepository.mergePdfs(uris, "merged.pdf")
                        res.onSuccess { tmpFile ->
                            val dir = DirectSaveHelper.resolveTargetDir(context, uris)
                            val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                context = context,
                                sourceFile = tmpFile,
                                targetDir = dir,
                                desiredName = "merged.pdf"
                            )
                            tmpFile.delete()
                            savedRes.onSuccess { saved ->
                                refreshExplorerFiles(saved)
                                viewModel.notifyMessage("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                            }.onFailure { err ->
                                viewModel.notifyMessage(err.message ?: "Save failed")
                            }
                        }.onFailure { err ->
                            viewModel.notifyMessage(err.message ?: "Merge PDF failed")
                        }
                        batchWorkLabel = null
                    }
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(visible = editorPickMode != EditorExplorerPickMode.NONE) {
                        val activeDirectPath = (explorerState.location as? ExplorerLocation.DirectFolder)?.currentPath
                        val bannerIcon = when (editorPickMode) {
                            EditorExplorerPickMode.CLIPS -> Icons.Rounded.MovieCreation
                            EditorExplorerPickMode.AUDIO -> Icons.Rounded.AudioFile
                            EditorExplorerPickMode.SUBTITLES -> Icons.Rounded.Subtitles
                            EditorExplorerPickMode.EXPORT_FOLDER -> Icons.Rounded.FolderOpen
                            EditorExplorerPickMode.NONE -> Icons.Rounded.MovieCreation
                        }
                        val bannerTitle = when (editorPickMode) {
                            EditorExplorerPickMode.CLIPS -> "Select clips for Video Editor"
                            EditorExplorerPickMode.AUDIO -> "Select audio for Video Editor"
                            EditorExplorerPickMode.SUBTITLES -> "Select subtitles (.srt / .vtt)"
                            EditorExplorerPickMode.EXPORT_FOLDER -> "Choose folder for video exports"
                            EditorExplorerPickMode.NONE -> ""
                        }
                        val bannerSubtitle = when (editorPickMode) {
                            EditorExplorerPickMode.CLIPS -> "Tap any video/photo to add, or long-press for multi-select"
                            EditorExplorerPickMode.AUDIO -> "Tap any audio file to add it to the timeline"
                            EditorExplorerPickMode.SUBTITLES -> "Tap any .srt or .vtt file to import captions"
                            EditorExplorerPickMode.EXPORT_FOLDER -> activeDirectPath ?: "Open a folder below, then tap Use this folder"
                            EditorExplorerPickMode.NONE -> ""
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                    RoundedCornerShape(14.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = bannerIcon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bannerTitle,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = bannerSubtitle,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val wasExportFolder = editorPickMode == EditorExplorerPickMode.EXPORT_FOLDER
                                            editorPickMode = EditorExplorerPickMode.NONE
                                            if (wasExportFolder) {
                                                navigateToRootTab(KrypticRoutes.EDITOR)
                                            }
                                        },
                                        modifier = Modifier.testTag("editor_explorer_pick_cancel")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Cancel editor selection",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (editorPickMode == EditorExplorerPickMode.EXPORT_FOLDER) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            enabled = !activeDirectPath.isNullOrBlank(),
                                            onClick = {
                                                val chosen = activeDirectPath ?: return@Button
                                                editorViewModel.updateExportSettings {
                                                    it.copy(exportFolderPath = chosen)
                                                }
                                                editorPickMode = EditorExplorerPickMode.NONE
                                                navigateToRootTab(KrypticRoutes.EDITOR)
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("editor_use_export_folder_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Use this folder")
                                        }
                                        TextButton(
                                            onClick = {
                                                editorViewModel.updateExportSettings {
                                                    it.copy(exportFolderPath = null)
                                                }
                                                editorPickMode = EditorExplorerPickMode.NONE
                                                navigateToRootTab(KrypticRoutes.EDITOR)
                                            },
                                            modifier = Modifier.testTag("editor_reset_export_folder_button")
                                        ) {
                                            Text("Default")
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (explorerHasFullAccess) {
                                            when (editorPickMode) {
                                                EditorExplorerPickMode.CLIPS -> {
                                                    FilterChip(
                                                        selected = (explorerSubRoute as? ExplorerSubRoute.Category)?.category == ExplorerCategory.VIDEOS,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.VIDEOS))
                                                        },
                                                        label = { Text("Videos") }
                                                    )
                                                    FilterChip(
                                                        selected = (explorerSubRoute as? ExplorerSubRoute.Category)?.category == ExplorerCategory.IMAGES,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.IMAGES))
                                                        },
                                                        label = { Text("Photos") }
                                                    )
                                                    FilterChip(
                                                        selected = explorerSubRoute == ExplorerSubRoute.None,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                                                        },
                                                        label = { Text("Folders") }
                                                    )
                                                }
                                                EditorExplorerPickMode.AUDIO -> {
                                                    FilterChip(
                                                        selected = (explorerSubRoute as? ExplorerSubRoute.Category)?.category == ExplorerCategory.AUDIO,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.AUDIO))
                                                        },
                                                        label = { Text("Audio") }
                                                    )
                                                    FilterChip(
                                                        selected = explorerSubRoute == ExplorerSubRoute.None,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                                                        },
                                                        label = { Text("Folders") }
                                                    )
                                                }
                                                EditorExplorerPickMode.SUBTITLES -> {
                                                    FilterChip(
                                                        selected = (explorerSubRoute as? ExplorerSubRoute.Category)?.category == ExplorerCategory.DOCUMENTS,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.Category(ExplorerCategory.DOCUMENTS))
                                                        },
                                                        label = { Text("Docs") }
                                                    )
                                                    FilterChip(
                                                        selected = explorerSubRoute == ExplorerSubRoute.None,
                                                        onClick = {
                                                            explorerViewModel.openSubRoute(ExplorerSubRoute.None)
                                                        },
                                                        label = { Text("Folders") }
                                                    )
                                                }
                                                else -> Unit
                                            }
                                        }
                                        FilterChip(
                                            selected = false,
                                            onClick = {
                                                when (editorPickMode) {
                                                    EditorExplorerPickMode.CLIPS -> {
                                                        editorPickerLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                        )
                                                    }
                                                    EditorExplorerPickMode.AUDIO -> {
                                                        editorAudioPickerLauncher.launch(arrayOf("audio/*"))
                                                    }
                                                    EditorExplorerPickMode.SUBTITLES -> {
                                                        editorSrtPickerLauncher.launch(
                                                            arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")
                                                        )
                                                    }
                                                    else -> Unit
                                                }
                                            },
                                            label = { Text("Device Picker") }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        when (val sub = explorerSubRoute) {
                    ExplorerSubRoute.None -> {
                        ExplorerScreen(
                            uiState = explorerState,
                            displayedItems = displayedExplorerItems,
                            onConnectFolder = { safFolderLauncher.launch(null) },
                            onOpenHome = explorerViewModel::openHome,
                            onOpenCleaned = explorerViewModel::openCleaned,
                            onOpenSafRoot = explorerViewModel::openSafRoot,
                            onUnpinFolder = explorerViewModel::unpinFolder,
                            onOpenSubfolder = explorerViewModel::openSubfolder,
                            onNavigateToBreadcrumb = explorerViewModel::navigateToBreadcrumb,
                            onNavigateUp = explorerViewModel::navigateUp,
                            onToggleViewMode = explorerViewModel::toggleViewMode,
                            onSetSearchOpen = explorerViewModel::setSearchOpen,
                            onSearchQueryChange = explorerViewModel::onSearchQueryChange,
                            onSetSort = explorerViewModel::setSort,
                            onToggleSelect = explorerViewModel::toggleSelection,
                            onEnterSelection = explorerViewModel::enterSelection,
                            onSelectAll = explorerViewModel::selectAll,
                            onClearSelection = explorerViewModel::clearSelection,
                            onOpenItem = ::openExplorerItem,
                            onOpenItemActions = explorerViewModel::openItemActions,
                            onDismissItemActions = explorerViewModel::dismissItemActions,
                            onSendToEditor = { uri ->
                                sendMediaUrisToEditor(listOf(uri))
                            },
                            onSendMultipleToEditor = ::sendMediaUrisToEditor,
                            onSendToDismantle = { uris ->
                                viewModel.onVideosPicked(uris, append = false)
                            },
                            onShareUris = ::shareUrisHelper,
                            onRequestDeleteSingle = explorerViewModel::requestDeleteSingle,
                            onRequestDeleteSelected = explorerViewModel::requestDeleteSelected,
                            onDismissDeleteDialog = explorerViewModel::dismissDeleteDialog,
                            onConfirmDeleteSaf = explorerViewModel::confirmDeleteSaf,
                            onRequestRename = explorerViewModel::requestRename,
                            onDismissRenameDialog = explorerViewModel::dismissRenameDialog,
                            onConfirmRename = explorerViewModel::confirmRename,
                            onOpenNewFolder = explorerViewModel::openNewFolderDialog,
                            onDismissNewFolder = explorerViewModel::dismissNewFolderDialog,
                            onConfirmNewFolder = explorerViewModel::confirmCreateFolder,
                            hasFullStorageAccess = explorerHasFullAccess,
                            directVolumes = explorerDirectVolumes,
                            categoryTotals = explorerCategoryTotals,
                            recentCarouselItems = explorerRecentCarousel,
                            onOpenRecentMenu = { overlayActionItem = it },
                            counts = explorerCounts,
                            clipboard = explorerClipboard,
                            isPasting = explorerIsPasting,
                            propertiesTarget = null,
                            showNewTextFileDialog = explorerShowNewText,
                            onOpenSubRoute = explorerViewModel::openSubRoute,
                            onRequestFullStorageAccess = ::requestFullStorageAccess,
                            onOpenDirectRoot = explorerViewModel::openDirectRoot,
                            onCopyItems = { list ->
                                if (list.isNotEmpty()) pendingFolderTransfer = false to list
                            },
                            onCutItems = { list ->
                                if (list.isNotEmpty()) pendingFolderTransfer = true to list
                            },
                            onPasteClipboard = explorerViewModel::pasteClipboard,
                            onClearClipboard = explorerViewModel::clearClipboard,
                            onDuplicateItem = explorerViewModel::duplicateItem,
                            onMoveToTrash = explorerViewModel::moveItemsToTrash,
                            onConfirmMovePendingToTrash = explorerViewModel::confirmMovePendingToTrash,
                            onCreateArchiveFromItems = { items ->
                                explorerViewModel.openSubRoute(
                                    ExplorerSubRoute.Archives(createUris = items.map { it.uri to it.name })
                                )
                            },
                            onShowProperties = explorerViewModel::showProperties,
                            onDismissProperties = explorerViewModel::dismissProperties,
                            onOpenExternally = { openExternally(it.uri, it.mimeType) },
                            onOpenNewTextFile = explorerViewModel::openNewTextFileDialog,
                            onDismissNewTextFile = explorerViewModel::dismissNewTextFileDialog,
                            onConfirmNewTextFile = explorerViewModel::confirmCreateTextFile,
                            hideSafeFolder = explorerSettings.hideSafeFolder,
                            onToggleHideSafeFolder = { hidden ->
                                explorerScope.launch { c.settingsRepository.setHideSafeFolder(hidden) }
                            },
                            homeListState = explorerHomeListState,
                            folderListState = explorerFolderListState,
                            folderGridState = explorerFolderGridState,
                            onSetSelectedKeys = explorerViewModel::setSelectedKeys,
                            onImagesToPdf = ::runImagesToPdf,
                            onMergePdfs = ::runMergePdfs,
                            onBatchConvertImages = { batchConvertTargets = it },
                            onMoveToVault = ::handleMoveToVault
                        )
                    }

                    ExplorerSubRoute.ToolsHub -> ExplorerToolsHubScreen(
                        hideSafeFolder = explorerSettings.hideSafeFolder,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenRoute = explorerViewModel::openSubRoute
                    )

                    ExplorerSubRoute.Search -> SearchScreen(
                        searchRepository = c.searchRepository,
                        gridColumns = explorerGridColumns,
                        onSetGridColumns = explorerViewModel::setGridColumns,
                        refreshSignal = explorerRefreshSignal,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem,
                        onOpenItemInList = ::openExplorerItemFromList,
                        onOpenItemActions = { overlayActionItem = it },
                        onShowProperties = explorerViewModel::showProperties,
                        onEditItem = ::editExplorerItem,
                        onSendMultipleToEditor = ::sendMediaUrisToEditor,
                        onCopyItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = false to list
                        },
                        onCutItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = true to list
                        },
                        onZipItems = { list ->
                            explorerViewModel.openSubRoute(
                                ExplorerSubRoute.Archives(createUris = list.map { it.uri to it.name })
                            )
                        },
                        onShareUris = ::shareUrisHelper,
                        onMoveToTrash = explorerViewModel::moveItemsToTrash,
                        onDeleteItems = { list -> explorerViewModel.deleteItemsNow(list) },
                        onImagesToPdf = ::runImagesToPdf,
                        onMergePdfs = ::runMergePdfs,
                        onBatchConvertImages = { batchConvertTargets = it },
                        onMoveToVault = ::handleMoveToVault,
                        onShowMessage = viewModel::notifyMessage
                    )

                    is ExplorerSubRoute.Category -> CategoryItemsScreen(
                        category = sub.category,
                        searchRepository = c.searchRepository,
                        showHidden = explorerShowHidden,
                        gridColumns = explorerGridColumns,
                        onSetGridColumns = explorerViewModel::setGridColumns,
                        refreshSignal = explorerRefreshSignal,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem,
                        onOpenItemInList = ::openExplorerItemFromList,
                        onOpenItemActions = { overlayActionItem = it },
                        onEditItem = ::editExplorerItem,
                        onSendMultipleToEditor = ::sendMediaUrisToEditor,
                        onCopyItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = false to list
                        },
                        onCutItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = true to list
                        },
                        onZipItems = { list ->
                            explorerViewModel.openSubRoute(
                                ExplorerSubRoute.Archives(createUris = list.map { it.uri to it.name })
                            )
                        },
                        onShareUris = ::shareUrisHelper,
                        onMoveToTrash = explorerViewModel::moveItemsToTrash,
                        onDeleteItems = { list -> explorerViewModel.deleteItemsNow(list) },
                        onOpenSearch = { explorerViewModel.openSubRoute(ExplorerSubRoute.Search) },
                        onShowProperties = explorerViewModel::showProperties,
                        onInstallApk = { apk -> openExternally(apk.uri, "application/vnd.android.package-archive") },
                        onImagesToPdf = ::runImagesToPdf,
                        onMergePdfs = ::runMergePdfs,
                        onBatchConvertImages = { batchConvertTargets = it },
                        onMoveToVault = ::handleMoveToVault
                    )

                    ExplorerSubRoute.Favorites -> BookmarksListScreen(
                        title = "Favorites",
                        kind = "FAVORITE",
                        storageRepository = c.storageRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem
                    )

                    ExplorerSubRoute.Bookmarks -> BookmarksListScreen(
                        title = "Bookmarks",
                        kind = "BOOKMARK",
                        storageRepository = c.storageRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem
                    )

                    ExplorerSubRoute.Recents -> RecentsScreen(
                        storageRepository = c.storageRepository,
                        searchRepository = c.searchRepository,
                        showHidden = explorerShowHidden,
                        refreshSignal = explorerRefreshSignal,
                        gridColumns = explorerGridColumns,
                        onSetGridColumns = explorerViewModel::setGridColumns,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem,
                        onOpenItemInList = ::openExplorerItemFromList,
                        onOpenItemActions = { overlayActionItem = it },
                        onShowProperties = explorerViewModel::showProperties,
                        onEditItem = ::editExplorerItem,
                        onSendMultipleToEditor = ::sendMediaUrisToEditor,
                        onCopyItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = false to list
                        },
                        onCutItems = { list ->
                            if (list.isNotEmpty()) pendingFolderTransfer = true to list
                        },
                        onZipItems = { list ->
                            explorerViewModel.openSubRoute(
                                ExplorerSubRoute.Archives(createUris = list.map { it.uri to it.name })
                            )
                        },
                        onShareUris = ::shareUrisHelper,
                        onMoveToTrash = explorerViewModel::moveItemsToTrash,
                        onDeleteItems = { list -> explorerViewModel.deleteItemsNow(list) },
                        onImagesToPdf = ::runImagesToPdf,
                        onMergePdfs = ::runMergePdfs,
                        onBatchConvertImages = { batchConvertTargets = it },
                        onMoveToVault = ::handleMoveToVault
                    )

                    ExplorerSubRoute.Trash -> TrashScreen(
                        storageRepository = c.storageRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onTrashChanged = { refreshExplorerFiles(null) },
                        onShowMessage = viewModel::notifyMessage
                    )

                    ExplorerSubRoute.Analyzer -> AnalyzerScreen(
                        analyzerRepository = c.analyzerRepository,
                        searchRepository = c.searchRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onOpenItem = ::openExplorerItem,
                        onOpenFolderPath = explorerViewModel::openDirectPath,
                        onMoveToTrash = explorerViewModel::moveItemsToTrash,
                        onDeleteItems = { list -> explorerViewModel.deleteItemsNow(list) },
                        onShowMessage = viewModel::notifyMessage
                    )

                    is ExplorerSubRoute.Archives -> ArchivesScreen(
                        archiveRepository = c.archiveRepository,
                        initialArchiveUri = sub.initialUri,
                        initialArchiveName = sub.initialName,
                        initialCreateUris = sub.createUris,
                        onBack = explorerViewModel::backFromSubRoute,
                        onFilesChanged = ::refreshExplorerFiles,
                        onShowMessage = viewModel::notifyMessage
                    )

                    ExplorerSubRoute.Transfer -> TransferScreen(
                        lanHttpServer = c.lanHttpServer,
                        remoteClientRepository = c.remoteClientRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onFilesChanged = ::refreshExplorerFiles,
                        onShowMessage = viewModel::notifyMessage
                    )

                    ExplorerSubRoute.Apps -> AppsScreen(
                        appsRepository = c.appsRepository,
                        searchRepository = c.searchRepository,
                        showHidden = explorerShowHidden,
                        refreshSignal = explorerRefreshSignal,
                        onBack = explorerViewModel::backFromSubRoute,
                        onInspectApkUri = { uri, name ->
                            explorerViewModel.openSubRoute(ExplorerSubRoute.ApkPreview(uri, name))
                        },
                        onInstallApk = { apk -> openExternally(apk.uri, "application/vnd.android.package-archive") },
                        onZipItems = { list ->
                            explorerViewModel.openSubRoute(
                                ExplorerSubRoute.Archives(createUris = list.map { it.uri to it.name })
                            )
                        },
                        onMoveToTrash = explorerViewModel::moveItemsToTrash,
                        onDeleteItems = { list -> explorerViewModel.deleteItemsNow(list) },
                        onShowProperties = explorerViewModel::showProperties,
                        onShowMessage = viewModel::notifyMessage
                    )

                    ExplorerSubRoute.Vault -> VaultScreen(
                        vaultRepository = c.vaultRepository,
                        settingsRepository = c.settingsRepository,
                        searchRepository = c.searchRepository,
                        onFilesChanged = { refreshExplorerFiles(null) },
                        onBack = explorerViewModel::backFromSubRoute,
                        onPreviewDecrypted = { uri, name, mime ->
                            val type = ExplorerFileType.resolve(false, name, mime)
                            when (type) {
                                ExplorerFileType.IMAGE -> explorerViewModel.openSubRoute(
                                    ExplorerSubRoute.ImageViewer(
                                        items = listOf(
                                            ExplorerItem(
                                                uri = uri,
                                                documentId = name,
                                                name = name,
                                                isDirectory = false,
                                                mimeType = mime,
                                                sizeBytes = 0L,
                                                lastModifiedMs = 0L,
                                                fileType = type,
                                                extensionBadge = "IMG",
                                                sourceKind = com.example.model.ExplorerSourceKind.SAF
                                            )
                                        ),
                                        initialIndex = 0,
                                        readOnly = true
                                    )
                                )
                                ExplorerFileType.VIDEO -> explorerViewModel.openSubRoute(
                                    ExplorerSubRoute.VideoPlayer(uri, name, readOnly = true)
                                )
                                ExplorerFileType.AUDIO -> explorerViewModel.openSubRoute(ExplorerSubRoute.AudioPlayer(uri, name))
                                ExplorerFileType.DOCUMENT -> explorerViewModel.openSubRoute(
                                    ExplorerSubRoute.DocumentViewer(uri, name, mime, readOnly = true)
                                )
                                else -> openExternally(uri, mime)
                            }
                        },
                        onShowMessage = viewModel::notifyMessage
                    )

                    ExplorerSubRoute.Settings -> SettingsScreen(
                        settingsRepository = c.settingsRepository,
                        onBack = explorerViewModel::backFromSubRoute,
                        onFilesChanged = ::refreshExplorerFiles,
                        onShowMessage = viewModel::notifyMessage
                    )

                    is ExplorerSubRoute.ImageViewer -> ImageViewerScreen(
                        items = sub.items,
                        initialIndex = sub.initialIndex,
                        onBack = explorerViewModel::backFromSubRoute,
                        onShare = { shareUrisHelper(listOf(it)) },
                        onEditImage = { img ->
                            explorerViewModel.openSubRoute(ExplorerSubRoute.ImageEditor(img.uri, img.name))
                        },
                        onInfo = explorerViewModel::showProperties,
                        onDelete = if (sub.readOnly) null else ({ img -> explorerViewModel.deleteSingleItemNow(img) }),
                        onOpenExternally = if (sub.readOnly) null else ({ img -> openExternally(img.uri, img.mimeType) }),
                        onMoveToTrash = if (sub.readOnly) null else ({ img -> explorerViewModel.moveItemsToTrash(listOf(img)) }),
                        imageUtilitiesRepository = c.imageUtilitiesRepository,
                        onFilesChanged = ::refreshExplorerFiles,
                        onNotify = viewModel::notifyMessage,
                        readOnlyPreview = sub.readOnly
                    )

                    is ExplorerSubRoute.ImageEditor -> ImageEditorScreen(
                        uri = sub.uri,
                        title = sub.title,
                        onBack = explorerViewModel::backFromSubRoute,
                        onSavedFile = { file ->
                            explorerViewModel.triggerFullRefreshAfterWrite(file)
                        },
                        onSaved = { msg ->
                            viewModel.notifyMessage(msg)
                            explorerViewModel.backFromSubRoute()
                        }
                    )

                    is ExplorerSubRoute.VideoPlayer -> {
                        VideoPlayerScreen(
                            uri = sub.uri,
                            title = sub.title,
                            videoList = sub.videoList,
                            onBack = explorerViewModel::backFromSubRoute,
                            onEditInTab2 = { vUri ->
                                editorViewModel.openOrAddClips(listOf(vUri))
                                navigateToRootTab(KrypticRoutes.EDITOR)
                            },
                            onOpenWith = if (sub.readOnly) null else ({ activeUri -> openExternally(activeUri, "video/*") }),
                            onMoveToTrash = if (sub.readOnly) null else ({ activeUri, activeTitle ->
                                val item = buildItemForUri(activeUri, activeTitle, "video/*")
                                explorerViewModel.moveItemsToTrash(listOf(item))
                                explorerViewModel.backFromSubRoute()
                            }),
                            onCopyTo = if (sub.readOnly) null else ({ activeUri, activeTitle ->
                                pendingFolderTransfer = false to listOf(buildItemForUri(activeUri, activeTitle, "video/*"))
                            }),
                            onMoveTo = if (sub.readOnly) null else ({ activeUri, activeTitle ->
                                pendingFolderTransfer = true to listOf(buildItemForUri(activeUri, activeTitle, "video/*"))
                            }),
                            onMoveToVault = if (sub.readOnly) null else ({ activeUri, activeTitle ->
                                val item = buildItemForUri(activeUri, activeTitle, "video/*")
                                handleMoveToVault(listOf(item)) { moved ->
                                    if (moved > 0) explorerViewModel.backFromSubRoute()
                                }
                            }),
                            onDeletePermanently = if (sub.readOnly) null else ({ activeUri, activeTitle ->
                                val item = buildItemForUri(activeUri, activeTitle, "video/*")
                                explorerViewModel.deleteSingleItemNow(item) { deleted ->
                                    if (deleted) explorerViewModel.backFromSubRoute()
                                }
                            }),
                            onFileInfo = { activeUri, activeTitle ->
                                explorerViewModel.showProperties(buildItemForUri(activeUri, activeTitle, "video/*"))
                            },
                            mediaUtilitiesRepository = c.mediaUtilitiesRepository,
                            onFilesChanged = ::refreshExplorerFiles,
                            onNotify = viewModel::notifyMessage
                        )
                    }

                    is ExplorerSubRoute.AudioPlayer -> AudioPlayerScreen(
                        uri = sub.uri,
                        fallbackTitle = sub.title,
                        playlistDao = c.database.playlistDao(),
                        onBack = explorerViewModel::backFromSubRoute,
                        audioBackBehavior = explorerSettings.audioBackBehavior,
                        onSaveAudioBackBehavior = { mode ->
                            explorerScope.launch { c.settingsRepository.setAudioBackBehavior(mode) }
                        },
                        queue = sub.queue,
                        mediaUtilitiesRepository = c.mediaUtilitiesRepository,
                        onFilesChanged = ::refreshExplorerFiles,
                        onNotify = viewModel::notifyMessage
                    )

                    is ExplorerSubRoute.DocumentViewer -> {
                        DocumentViewerScreen(
                            uri = sub.uri,
                            title = sub.title,
                            mimeType = sub.mimeType,
                            docList = sub.docList,
                            onBack = explorerViewModel::backFromSubRoute,
                            onShare = { shareUrisHelper(listOf(it)) },
                            onNotify = viewModel::notifyMessage,
                            onInfo = { activeUri, activeTitle, activeMime ->
                                explorerViewModel.showProperties(buildItemForUri(activeUri, activeTitle, activeMime))
                            },
                            onMoveToTrash = if (sub.readOnly) null else ({ activeUri, activeTitle, activeMime ->
                                explorerViewModel.moveItemsToTrash(listOf(buildItemForUri(activeUri, activeTitle, activeMime)))
                                explorerViewModel.backFromSubRoute()
                            }),
                            onDelete = if (sub.readOnly) null else ({ activeUri, activeTitle, activeMime ->
                                explorerViewModel.deleteSingleItemNow(buildItemForUri(activeUri, activeTitle, activeMime)) { deleted ->
                                    if (deleted) explorerViewModel.backFromSubRoute()
                                }
                            }),
                            pdfUtilitiesRepository = c.pdfUtilitiesRepository,
                            onFilesChanged = ::refreshExplorerFiles
                        )
                    }

                    is ExplorerSubRoute.ApkPreview -> ApkPreviewScreen(
                        uri = sub.uri,
                        title = sub.title,
                        onBack = explorerViewModel::backFromSubRoute,
                        onShare = { shareUrisHelper(listOf(it)) }
                    )
                }

                // Global File Info dialog usable inside viewers and all Explorer sub-routes
                explorerProperties?.let { props ->
                    ExplorerFilePropertiesDialog(
                        props = props,
                        onDismiss = explorerViewModel::dismissProperties
                    )
                }

                // Quick actions menu for Category / Recents / Search without leaving screen
                overlayActionItem?.let { target ->
                    ExplorerQuickActionsDialog(
                        item = target,
                        onDismiss = { overlayActionItem = null },
                        onOpen = {
                            val list = if (explorerState.location is ExplorerLocation.Home) {
                                explorerRecentCarousel
                            } else {
                                displayedExplorerItems
                            }
                            openExplorerItemFromList(target, list)
                        },
                        onEdit = if (target.isImage || target.isVideo) {
                            { editExplorerItem(target) }
                        } else null,
                        onShare = { shareUrisHelper(listOf(target.uri)) },
                        onCopy = {
                            pendingFolderTransfer = false to listOf(target)
                        },
                        onCut = {
                            pendingFolderTransfer = true to listOf(target)
                        },
                        onMoveToVault = if (!target.isDirectory) {
                            { handleMoveToVault(listOf(target)) }
                        } else null,
                        onZip = {
                            explorerViewModel.openSubRoute(
                                ExplorerSubRoute.Archives(createUris = listOf(target.uri to target.name))
                            )
                        },
                        onInfo = { explorerViewModel.showProperties(target) },
                        onTrash = { explorerViewModel.moveItemsToTrash(listOf(target)) },
                        onDelete = { explorerViewModel.deleteSingleItemNow(target) }
                    )
                }

                // In-app folder picker for Move to / Copy to everywhere in the app
                pendingFolderTransfer?.let { (isMove, targets) ->
                    val initial = remember(targets) {
                        val firstPath = targets.firstOrNull()?.uri?.path
                        firstPath?.let { java.io.File(it).parentFile }
                            ?.takeIf { it.exists() && it.isDirectory }
                            ?: defaultStorageRoot()
                    }
                    InAppFolderPickerDialog(
                        title = if (isMove) "Move ${targets.size} item(s) to…" else "Copy ${targets.size} item(s) to…",
                        initialDir = initial,
                        confirmLabel = if (isMove) "Move here" else "Copy here",
                        onDismiss = { pendingFolderTransfer = null },
                        onSelectFolder = { destDir ->
                            pendingFolderTransfer = null
                            if (isMove) {
                                explorerViewModel.moveItemsToDirectory(targets, destDir)
                            } else {
                                explorerViewModel.copyItemsToDirectory(targets, destDir)
                            }
                        }
                    )
                }

                // Batch convert images dialog saving directly into source folder
                batchConvertTargets?.let { images ->
                    var format by remember { mutableStateOf(ImageOutputFormat.JPEG) }
                    AlertDialog(
                        onDismissRequest = { batchConvertTargets = null },
                        title = { Text("Convert ${images.size} images") },
                        text = {
                            androidx.compose.foundation.layout.Column(
                                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Converted images are saved directly into the same folder.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                androidx.compose.foundation.layout.Row(
                                    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                                ) {
                                    ImageOutputFormat.entries.forEach { fmt ->
                                        FilterChip(
                                            selected = format == fmt,
                                            onClick = { format = fmt },
                                            label = { Text(fmt.label) }
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val chosen = format
                                batchConvertTargets = null
                                batchWorkLabel = "Converting ${images.size} image(s)…"
                                explorerScope.launch {
                                    val pairs = images.map { it.uri to it.name }
                                    val uris = images.map { it.uri }
                                    val files = c.imageUtilitiesRepository.batchProcess(
                                        pairs,
                                        ImageProcessOptions(format = chosen, quality = 85)
                                    )
                                    if (files.isEmpty()) {
                                        viewModel.notifyMessage("Batch convert failed")
                                    } else {
                                        val dir = DirectSaveHelper.resolveTargetDir(context, uris)
                                        var savedCount = 0
                                        files.forEach { tmpFile ->
                                            val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                                context = context,
                                                sourceFile = tmpFile,
                                                targetDir = dir,
                                                desiredName = tmpFile.name
                                            )
                                            if (savedRes.isSuccess) savedCount++
                                            tmpFile.delete()
                                        }
                                        refreshExplorerFiles()
                                        viewModel.notifyMessage("Converted $savedCount image(s) to ${DirectSaveHelper.displayFolderName(dir)}")
                                    }
                                    batchWorkLabel = null
                                }
                            }) { Text("Convert") }
                        },
                        dismissButton = {
                            TextButton(onClick = { batchConvertTargets = null }) { Text("Cancel") }
                        }
                    )
                }

                        if (batchWorkLabel != null) {
                            AlertDialog(
                                onDismissRequest = {},
                                title = { Text("Working…") },
                                text = {
                                    androidx.compose.foundation.layout.Row(
                                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = androidx.compose.ui.Modifier.padding(2.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        Text(batchWorkLabel.orEmpty())
                                    }
                                },
                                confirmButton = {}
                            )
                        }
                    }
                }
            }

            composable(KrypticRoutes.EDITOR) {
                EditorScreen(
                    uiState = editorState,
                    filmstrips = editorFilmstrips,
                    waveforms = editorWaveforms,
                    draftThumbnails = editorDraftThumbnails,
                    onPickClips = { openExplorerForEditorPick(EditorExplorerPickMode.CLIPS) },
                    onPickAudioTrack = {
                        if (explorerHasFullAccess) {
                            openExplorerForEditorPick(EditorExplorerPickMode.AUDIO)
                        } else {
                            editorAudioPickerLauncher.launch(arrayOf("audio/*"))
                        }
                    },
                    onPickSrt = {
                        if (explorerHasFullAccess) {
                            openExplorerForEditorPick(EditorExplorerPickMode.SUBTITLES)
                        } else {
                            editorSrtPickerLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*"))
                        }
                    },
                    onSetPendingNewProjectConfig = editorViewModel::setPendingNewProjectConfig,
                    onOpenDraft = editorViewModel::openDraft,
                    onDeleteDraft = editorViewModel::deleteDraft,
                    onSaveDraft = { editorViewModel.saveDraft(showToast = true) },
                    onSaveAndCloseProject = editorViewModel::saveAndCloseProject,
                    onDiscardAndCloseProject = editorViewModel::discardAndCloseProject,
                    onRenameProject = editorViewModel::renameProject,
                    onCommitContinuousEdit = editorViewModel::commitContinuousEdit,
                    onUndo = editorViewModel::undo,
                    onRedo = editorViewModel::redo,
                    onSelectClip = editorViewModel::selectClip,
                    onSelectAudioClip = editorViewModel::selectAudioClip,
                    onSelectText = editorViewModel::selectTextOverlay,
                    onClearSubSelection = editorViewModel::clearSubSelection,
                    onClearAllSelection = editorViewModel::clearSelection,
                    onSetActiveTool = editorViewModel::setActiveTool,
                    onOpenSheet = editorViewModel::openSheet,
                    onNotifyTrackLocked = editorViewModel::notifyTrackLocked,
                    onSetToolSheetExpanded = editorViewModel::setToolSheetExpanded,
                    onToggleSnap = editorViewModel::toggleSnapEnabled,
                    onSetPlayheadMs = editorViewModel::setPlayheadMs,
                    onStepPlayhead = editorViewModel::stepPlayhead,
                    onTogglePlaying = editorViewModel::togglePlaying,
                    onSetPlaying = editorViewModel::setPlaying,
                    onTogglePreviewMuted = editorViewModel::togglePreviewMuted,
                    onSetZoom = editorViewModel::setTimelineZoom,
                    onTrimClipByDelta = editorViewModel::trimClipByDelta,
                    onResetClipTrim = editorViewModel::resetClipTrim,
                    onTrimActive = { start, end -> editorViewModel.trimActiveClip(start, end, false) },
                    onMoveVideoClip = { id, trId, startMs -> editorViewModel.moveClip(id, trId, startMs, false) },
                    onSetImageDuration = editorViewModel::setImageDuration,
                    onSplit = editorViewModel::splitAtPlayhead,
                    onDuplicate = editorViewModel::duplicateActiveClip,
                    onDuplicateClipById = editorViewModel::duplicateClipById,
                    onDeleteClip = editorViewModel::deleteActiveClip,
                    onDeleteClipById = editorViewModel::deleteClipById,
                    onMoveClip = editorViewModel::moveActiveClip,
                    onNudgeTimelineItem = editorViewModel::nudgeActiveTimelineItem,
                    onSetSpeed = editorViewModel::setClipSpeed,
                    onToggleReverse = editorViewModel::toggleReverseActiveClip,
                    onSetFades = { fIn, fOut -> editorViewModel.setClipFades(fIn, fOut, false) },
                    onUnlinkClip = editorViewModel::unlinkClip,
                    onUnlinkAudio = editorViewModel::unlinkAudioClip,
                    onApplyPreset = editorViewModel::applyColorPreset,
                    onUpdateGrade = { fn -> editorViewModel.updateActiveColorGrade(fn, false) },
                    onApplyGradeToAllClips = editorViewModel::applyColorGradeToAllClips,
                    onSetAspectRatio = editorViewModel::setAspectRatio,
                    onUpdateActiveClipTransform = editorViewModel::updateActiveClipTransform,
                    onResetActiveClipTransform = editorViewModel::resetActiveClipTransform,
                    onResetActiveTextTransform = editorViewModel::resetActiveTextTransform,
                    onRotate90 = editorViewModel::rotateActiveClip90,
                    onFlipH = editorViewModel::toggleActiveFlipH,
                    onFlipV = editorViewModel::toggleActiveFlipV,
                    onSetOpacity = { op -> editorViewModel.setActiveOpacity(op, false) },
                    onAddText = { txt -> editorViewModel.addTextOverlay(txt) },
                    onApplyStyleToAllSubtitles = editorViewModel::applyStyleToAllSubtitles,
                    onDuplicateText = editorViewModel::duplicateTextOverlay,
                    onUpdateText = editorViewModel::updateTextOverlay,
                    onTrimTextByDelta = editorViewModel::trimTextByDelta,
                    onMoveTextOverlay = { id, trId, startMs, dur ->
                        editorViewModel.moveTextOverlay(id, trId, startMs, dur, false)
                    },
                    onDeleteText = editorViewModel::deleteTextOverlay,
                    onSetClipVolume = { vol -> editorViewModel.setClipVolume(vol, false) },
                    onToggleClipMute = editorViewModel::toggleClipMuted,
                    onToggleClipMuteById = editorViewModel::toggleClipMutedById,
                    onTrimAudioClip = { id, s, e -> editorViewModel.trimAudioClip(id, s, e, false) },
                    onTrimAudioClipByDelta = editorViewModel::trimAudioClipByDelta,
                    onResetAudioClipTrim = editorViewModel::resetAudioClipTrim,
                    onMoveAudioClip = { id, trId, startMs -> editorViewModel.moveAudioClip(id, trId, startMs, false) },
                    onDuplicateAudioClip = editorViewModel::duplicateAudioClip,
                    onUpdateAudioTrack = editorViewModel::updateAudioTrack,
                    onToggleAudioTrackMute = editorViewModel::toggleAudioTrackMuted,
                    onDeleteAudioTrack = editorViewModel::deleteAudioTrack,
                    onAddTrack = editorViewModel::addTrack,
                    onRemoveTrack = editorViewModel::removeTrack,
                    onToggleTrackVisibility = editorViewModel::toggleTrackVisibility,
                    onToggleTrackMute = editorViewModel::toggleTrackMute,
                    onToggleTrackLock = editorViewModel::toggleTrackLock,
                    onOpenExportSheet = editorViewModel::openExportSheet,
                    onDismissExportSheet = editorViewModel::dismissExportSheet,
                    onUpdateExportSettings = editorViewModel::updateExportSettings,
                    onStartExport = editorViewModel::startExport,
                    onCancelExport = editorViewModel::cancelExport,
                    onOpenUri = { uri ->
                        runCatching {
                            context.startActivity(FileHelper.buildViewIntent(uri))
                        }
                    },
                    onShareUri = { uri ->
                        runCatching {
                            context.startActivity(FileHelper.buildShareIntent(context, uri, "Share edited video"))
                        }
                    },
                    onSendToDismantle = { uri ->
                        editorViewModel.dismissExportSheet()
                        viewModel.onVideosPicked(listOf(uri), append = false)
                    },
                    onSetAudioSpeed = editorViewModel::setAudioSpeed,
                    onSetClipFadesById = { id, fIn, fOut -> editorViewModel.setClipFadesById(id, fIn, fOut, false) },
                    onSetAudioFadesById = { id, fIn, fOut -> editorViewModel.setAudioFadesById(id, fIn, fOut, false) },
                    onCloseGap = editorViewModel::closeGap,
                    onSetClipTransition = editorViewModel::setClipTransition,
                    onResetClipSpeed = editorViewModel::resetActiveClipSpeed,
                    onResetClipColor = editorViewModel::resetActiveClipColor,
                    onResetClipAudio = editorViewModel::resetActiveClipAudio,
                    onResetClipFades = editorViewModel::resetActiveClipFades,
                    onResetAudioSpeed = editorViewModel::resetActiveAudioSpeed,
                    onResetAudioVolume = editorViewModel::resetActiveAudioVolume,
                    onResetAudioFades = editorViewModel::resetActiveAudioFades,
                    onResetTextStyle = editorViewModel::resetActiveTextStyle,
                    onChooseExportFolder = { openExplorerForEditorPick(EditorExplorerPickMode.EXPORT_FOLDER) }
                )
            }

            composable(KrypticRoutes.DISMANTLE) {
                HomeScreen(
                    onPickMultipleVideos = ::launchMultiPicker,
                    onPickSingleVideo = ::launchSinglePicker
                )
            }

            composable(KrypticRoutes.INSPECT) {
                InspectorScreen(
                    uiState = uiState,
                    onBack = { viewModel.resetToHome() },
                    onAddMoreVideos = ::launchMultiPicker,
                    onSelectVideo = viewModel::selectVideo,
                    onRemoveVideo = viewModel::removeVideo,
                    onSelectMode = viewModel::setMode,
                    onToggleRemoveAudio = viewModel::setRemoveAudio,
                    onToggleHardwareEncoder = viewModel::setUseHardwareEncoder,
                    onToggleCommandPreview = viewModel::toggleCommandPreview,
                    onStartCleaning = ::requestCleanWithNotificationPermission
                )
            }

            composable(KrypticRoutes.PROCESSING) {
                ProcessingScreen(
                    progress = uiState.progress,
                    options = uiState.options,
                    onCancel = viewModel::cancelProcessing
                )
            }

            composable(KrypticRoutes.RESULT) {
                ResultScreen(
                    results = uiState.results,
                    showDeletePopup = uiState.showDeleteOriginalPopup,
                    deletableCount = uiState.deletableResults.size,
                    drivePendingCount = uiState.drivePendingResults.size,
                    isUploadingToDrive = uiState.isUploadingToDrive,
                    onAutoPromptDelete = viewModel::autoPromptDeleteOriginalIfNeeded,
                    onOpenDeletePopup = viewModel::openDeleteOriginalPopup,
                    onDismissDeletePopup = viewModel::dismissDeleteOriginalPopup,
                    onConfirmDeleteOriginals = ::triggerDeleteOriginals,
                    onUploadAllToDrive = {
                        requestDriveUpload(uiState.drivePendingResults.map { it.id })
                    },
                    onUploadSingleToDrive = { id ->
                        requestDriveUpload(listOf(id))
                    },
                    onOpenDriveLink = { url ->
                        if (url.startsWith("https://")) {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            }
                        }
                    },
                    onShareUri = { uri ->
                        runCatching {
                            context.startActivity(FileHelper.buildShareIntent(context, uri))
                        }
                    },
                    onShareAll = { uris ->
                        runCatching {
                            context.startActivity(FileHelper.buildShareMultipleIntent(uris))
                        }
                    },
                    onOpenUri = { uri ->
                        runCatching {
                            context.startActivity(FileHelper.buildViewIntent(uri))
                        }
                    },
                    onCleanAnother = viewModel::resetToHome
                )
            }
        }

        if (showEditorClipPicker) {
            InAppFilePickerDialog(
                title = "Select video or photo clips",
                allowMultiple = true,
                allowedExtensions = setOf("mp4", "mov", "m4v", "mkv", "webm", "3gp", "jpg", "jpeg", "png", "webp"),
                onDismiss = { showEditorClipPicker = false },
                onConfirmFiles = { files ->
                    showEditorClipPicker = false
                    if (files.isNotEmpty()) {
                        sendMediaUrisToEditor(files.map { Uri.fromFile(it) })
                    }
                }
            )
        }

        if (showEditorAudioPicker) {
            InAppFilePickerDialog(
                title = "Select audio track",
                allowMultiple = false,
                allowedExtensions = setOf("mp3", "m4a", "wav", "aac", "ogg", "flac", "opus"),
                onDismiss = { showEditorAudioPicker = false },
                onConfirmFiles = { files ->
                    showEditorAudioPicker = false
                    files.firstOrNull()?.let { f ->
                        editorViewModel.addAudioTrack(Uri.fromFile(f))
                    }
                }
            )
        }

        if (showEditorSrtPicker) {
            InAppFilePickerDialog(
                title = "Select subtitles (.srt / .vtt)",
                allowMultiple = false,
                allowedExtensions = setOf("srt", "vtt"),
                onDismiss = { showEditorSrtPicker = false },
                onConfirmFiles = { files ->
                    showEditorSrtPicker = false
                    files.firstOrNull()?.let { f ->
                        editorViewModel.importSrt(Uri.fromFile(f))
                    }
                }
            )
        }
    }
}
