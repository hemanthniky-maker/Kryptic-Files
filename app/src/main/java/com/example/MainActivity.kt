package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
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

class MainActivity : ComponentActivity() {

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
    val explorerEvent by explorerViewModel.events.collectAsStateWithLifecycle()

    val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()
    val editorFilmstrips by editorViewModel.filmstrips.collectAsStateWithLifecycle()
    val editorWaveforms by editorViewModel.waveforms.collectAsStateWithLifecycle()
    val editorEvent by editorViewModel.event.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: KrypticRoutes.EXPLORER
    val isEditorActiveWorkspace = currentRoute == KrypticRoutes.EDITOR && editorState.project != null
    val showBottomBar = currentRoute in KrypticRoutes.rootTabs && !isEditorActiveWorkspace

    var pendingStartAfterPermission by remember { mutableStateOf(false) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDriveTargetIds by remember { mutableStateOf<List<String>>(emptyList()) }

    fun navigateToRootTab(route: String) {
        if (currentRoute == route) return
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

    // SAF folder picker (zero broad storage permissions)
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

    // Editor multi-clip picker (zero-permission Photo Picker)
    val editorPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            editorViewModel.openOrAddClips(uris)
        }
    }

    // Editor extra audio track picker (zero-permission OpenDocument)
    val editorAudioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            editorViewModel.addAudioTrack(uri)
        }
    }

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

    LaunchedEffect(explorerEvent) {
        val event = explorerEvent ?: return@LaunchedEffect
        when (event) {
            is ExplorerEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
            }

            is ExplorerEvent.RequestMediaStoreDelete -> {
                explorerMediaStoreDeleteLauncher.launch(
                    IntentSenderRequest.Builder(event.intentSender).build()
                )
            }
        }
        explorerViewModel.consumeEvent()
    }

    LaunchedEffect(editorEvent) {
        val event = editorEvent ?: return@LaunchedEffect
        when (event) {
            is EditorEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
            }

            is EditorEvent.ExportCompletedRefreshExplorer -> {
                explorerViewModel.refreshHome()
            }

            is EditorEvent.HandOffToDismantle -> {
                explorerViewModel.refreshHome()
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
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                    onOpenItem = { item ->
                        runCatching {
                            val openIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(item.uri, item.mimeType.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(openIntent)
                        }.onFailure {
                            explorerViewModel.openItemActions(item)
                        }
                    },
                    onOpenItemActions = explorerViewModel::openItemActions,
                    onDismissItemActions = explorerViewModel::dismissItemActions,
                    onSendToEditor = { uri ->
                        editorViewModel.openOrAddClips(listOf(uri))
                        navigateToRootTab(KrypticRoutes.EDITOR)
                    },
                    onSendToDismantle = { uris ->
                        viewModel.onVideosPicked(uris, append = false)
                    },
                    onShareUris = { uris ->
                        runCatching {
                            val shareIntent = if (uris.size == 1) {
                                val first = displayedExplorerItems.firstOrNull { it.uri == uris.first() }
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = first?.mimeType?.ifBlank { "*/*" } ?: "*/*"
                                        putExtra(Intent.EXTRA_STREAM, uris.first())
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    },
                                    "Share file"
                                )
                            } else {
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = "*/*"
                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    },
                                    "Share files"
                                )
                            }
                            context.startActivity(shareIntent)
                        }
                    },
                    onRequestDeleteSingle = explorerViewModel::requestDeleteSingle,
                    onRequestDeleteSelected = explorerViewModel::requestDeleteSelected,
                    onDismissDeleteDialog = explorerViewModel::dismissDeleteDialog,
                    onConfirmDeleteSaf = explorerViewModel::confirmDeleteSaf,
                    onRequestRename = explorerViewModel::requestRename,
                    onDismissRenameDialog = explorerViewModel::dismissRenameDialog,
                    onConfirmRename = explorerViewModel::confirmRename,
                    onOpenNewFolder = explorerViewModel::openNewFolderDialog,
                    onDismissNewFolder = explorerViewModel::dismissNewFolderDialog,
                    onConfirmNewFolder = explorerViewModel::confirmCreateFolder
                )
            }

            composable(KrypticRoutes.EDITOR) {
                EditorScreen(
                    uiState = editorState,
                    filmstrips = editorFilmstrips,
                    waveforms = editorWaveforms,
                    onPickClips = {
                        editorPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    onPickAudioTrack = {
                        editorAudioPickerLauncher.launch(arrayOf("audio/*"))
                    },
                    onOpenDraft = editorViewModel::openDraft,
                    onDeleteDraft = editorViewModel::deleteDraft,
                    onSaveDraft = { editorViewModel.saveDraft(showToast = true) },
                    onCloseProject = editorViewModel::closeProject,
                    onRenameProject = editorViewModel::renameProject,
                    onUndo = editorViewModel::undo,
                    onRedo = editorViewModel::redo,
                    onSelectClip = editorViewModel::selectClip,
                    onSelectText = editorViewModel::selectTextOverlay,
                    onSetActiveTool = editorViewModel::setActiveTool,
                    onSetPlayheadMs = editorViewModel::setPlayheadMs,
                    onStepPlayhead = editorViewModel::stepPlayhead,
                    onTogglePlaying = editorViewModel::togglePlaying,
                    onSetPlaying = editorViewModel::setPlaying,
                    onTogglePreviewMuted = editorViewModel::togglePreviewMuted,
                    onSetZoom = editorViewModel::setTimelineZoom,
                    onTrimClip = editorViewModel::trimClipById,
                    onTrimActive = { start, end -> editorViewModel.trimActiveClip(start, end, false) },
                    onSplit = editorViewModel::splitAtPlayhead,
                    onDuplicate = editorViewModel::duplicateActiveClip,
                    onDeleteClip = editorViewModel::deleteActiveClip,
                    onMoveClip = editorViewModel::moveActiveClip,
                    onSetSpeed = editorViewModel::setClipSpeed,
                    onSetFades = editorViewModel::setClipFades,
                    onApplyPreset = editorViewModel::applyColorPreset,
                    onUpdateGrade = { fn -> editorViewModel.updateActiveColorGrade(fn, false) },
                    onSetAspectRatio = editorViewModel::setAspectRatio,
                    onRotate90 = editorViewModel::rotateActiveClip90,
                    onFlipH = editorViewModel::toggleActiveFlipH,
                    onFlipV = editorViewModel::toggleActiveFlipV,
                    onSetOpacity = editorViewModel::setActiveOpacity,
                    onAddText = editorViewModel::addTextOverlay,
                    onUpdateText = { id, fn -> editorViewModel.updateTextOverlay(id, false, fn) },
                    onDeleteText = editorViewModel::deleteTextOverlay,
                    onSetClipVolume = editorViewModel::setClipVolume,
                    onToggleClipMute = editorViewModel::toggleClipMuted,
                    onUpdateAudioTrack = editorViewModel::updateAudioTrack,
                    onDeleteAudioTrack = editorViewModel::deleteAudioTrack,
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
                    }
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
    }
}
