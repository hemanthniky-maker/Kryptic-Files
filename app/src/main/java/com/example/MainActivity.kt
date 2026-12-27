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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.data.DriveUploader
import com.example.ui.KrypticScreenEvent
import com.example.ui.MainViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.ResultScreen
import androidx.compose.material3.MaterialTheme
import com.example.ui.theme.KrypticDysmantleTheme
import com.example.util.FileHelper
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

object KrypticRoutes {
    const val HOME = "home"
    const val INSPECT = "inspect"
    const val PROCESSING = "processing"
    const val RESULT = "result"
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb())
        )

        setContent {
            KrypticDysmantleTheme(darkTheme = true) {
                KrypticApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun KrypticApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val screenEvent by viewModel.events.collectAsStateWithLifecycle()

    var pendingStartAfterPermission by remember { mutableStateOf(false) }
    var pendingDeleteIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var pendingDriveTargetIds by remember { mutableStateOf<List<String>>(emptyList()) }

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
                        popUpTo(KrypticRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToProcessing -> {
                if (navController.currentDestination?.route != KrypticRoutes.PROCESSING) {
                    navController.navigate(KrypticRoutes.PROCESSING) {
                        popUpTo(KrypticRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToResult -> {
                if (navController.currentDestination?.route != KrypticRoutes.RESULT) {
                    navController.navigate(KrypticRoutes.RESULT) {
                        popUpTo(KrypticRoutes.HOME) { inclusive = false }
                        launchSingleTop = true
                    }
                }
            }

            KrypticScreenEvent.NavigateToHome -> {
                navController.popBackStack(KrypticRoutes.HOME, inclusive = false)
            }

            is KrypticScreenEvent.ShowMessage -> {
                snackbarHostState.showSnackbar(event.message)
            }
        }
        viewModel.consumeEvent()
    }

    val slideSpring = spring<IntOffset>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) { _ ->
        NavHost(
            navController = navController,
            startDestination = KrypticRoutes.HOME,
            modifier = Modifier
                .fillMaxSize()
                .padding(),
            enterTransition = {
                slideInHorizontally(animationSpec = slideSpring) { it / 4 } + fadeIn()
            },
            exitTransition = {
                slideOutHorizontally(animationSpec = slideSpring) { -it / 5 } + fadeOut()
            },
            popEnterTransition = {
                slideInHorizontally(animationSpec = slideSpring) { -it / 5 } + fadeIn()
            },
            popExitTransition = {
                slideOutHorizontally(animationSpec = slideSpring) { it / 4 } + fadeOut()
            }
        ) {
            composable(KrypticRoutes.HOME) {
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
