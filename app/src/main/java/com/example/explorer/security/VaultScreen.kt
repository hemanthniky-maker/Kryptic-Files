package com.example.explorer.security

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.VaultEntryEntity
import com.example.explorer.search.SearchRepository
import com.example.explorer.settings.SettingsRepository
import com.example.explorer.ui.GridColumnsMenuButton
import com.example.explorer.ui.InAppFolderPickerDialog
import com.example.explorer.ui.KrypticConfirmDeleteDialog
import com.example.explorer.ui.dragSelectGridOnLongPress
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.model.ExplorerViewMode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VaultScreen(
    vaultRepository: VaultRepository,
    settingsRepository: SettingsRepository,
    searchRepository: SearchRepository? = null,
    onBack: () -> Unit,
    onPreviewDecrypted: (Uri, String, String) -> Unit,
    onFilesChanged: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val entries by vaultRepository.entriesFlow.collectAsStateWithLifecycle(emptyList())
    val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(null)

    var hasPin by remember { mutableStateOf<Boolean?>(null) }
    var isUnlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirmFirst by remember { mutableStateOf<String?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSecondsLeft by remember { mutableIntStateOf(0) }

    var busyLabel by remember { mutableStateOf<String?>(null) }
    var showEmbeddedBrowser by remember { mutableStateOf(false) }
    var pendingRestoreToFolder by remember { mutableStateOf<List<VaultEntryEntity>?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<VaultEntryEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    var confirmRestoreAll by remember { mutableStateOf(false) }
    var showEnablePortableDialog by remember { mutableStateOf(false) }
    var portablePinInput by remember { mutableStateOf("") }
    var portableEnableError by remember { mutableStateOf<String?>(null) }
    var confirmDisablePortable by remember { mutableStateOf(false) }
    var shownRecoveryCode by remember { mutableStateOf<String?>(null) }
    var showRecoveryUnlockDialog by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    var recoveryError by remember { mutableStateOf<String?>(null) }
    var recoveryNewPin by remember { mutableStateOf("") }
    var portableBackupDetected by remember { mutableStateOf(false) }
    var portableBackupCount by remember { mutableIntStateOf(0) }

    var topMenuOpen by remember { mutableStateOf(false) }
    var headerMenuOpen by remember { mutableStateOf(false) }
    var viewMode by remember { mutableStateOf(ExplorerViewMode.GRID) }
    var gridCols by remember { mutableIntStateOf(3) }
    var isCheckingPin by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()
    val lifecycleOwner = LocalLifecycleOwner.current

    BackHandler {
        when {
            showEmbeddedBrowser -> showEmbeddedBrowser = false
            isSelectionMode -> selectedIds = emptySet()
            else -> onBack()
        }
    }

    LaunchedEffect(Unit) {
        hasPin = vaultRepository.hasPin()
        portableBackupDetected = vaultRepository.hasPortableBackupOnStorage()
        if (portableBackupDetected) {
            portableBackupCount = vaultRepository.getPortableBackupEntryCount()
        }
        if (hasPin == true && !vaultRepository.shouldAutoLock()) {
            isUnlocked = true
        }
    }

    LaunchedEffect(lockoutSecondsLeft) {
        if (lockoutSecondsLeft > 0) {
            delay(1_000L)
            lockoutSecondsLeft--
            if (lockoutSecondsLeft == 0) {
                pinError = null
            }
        }
    }

    LaunchedEffect(entries) {
        if (selectedIds.isNotEmpty()) {
            selectedIds = selectedIds.intersect(entries.mapTo(HashSet()) { it.id })
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (isUnlocked && (settings?.vaultAutoLockMinutes ?: 2) == 0) {
                        vaultRepository.wipePreviewCache()
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (hasPin == true && isUnlocked) {
                        scope.launch {
                            if (vaultRepository.shouldAutoLock()) {
                                isUnlocked = false
                                pinInput = ""
                                vaultRepository.wipePreviewCache()
                            }
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        val bm = BiometricManager.from(activity)
        val canAuth = bm.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onShowMessage("Biometric authentication unavailable on this device.")
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    vaultRepository.lastUnlockedAtMs = System.currentTimeMillis()
                    isUnlocked = true
                    failedAttempts = 0
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    pinError = errString.toString()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Vault")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    fun recordFailedPin() {
        failedAttempts++
        if (failedAttempts >= 5) {
            lockoutSecondsLeft = 30
            pinError = "Too many wrong attempts. Locked for 30s."
        } else {
            pinError = "Incorrect PIN (${5 - failedAttempts} tries left)"
        }
        pinInput = ""
    }

    fun attemptPinUnlock(attempt: String, isFullLengthCheck: Boolean) {
        if (lockoutSecondsLeft > 0 || isCheckingPin) return
        isCheckingPin = true
        scope.launch {
            val ok = if (hasPin == false && portableBackupDetected) {
                vaultRepository.recoverPortableVaultAfterReinstall(attempt, useRecoveryCode = false).isSuccess
            } else {
                vaultRepository.verifyPin(attempt)
            }
            isCheckingPin = false
            if (ok) {
                hasPin = true
                isUnlocked = true
                failedAttempts = 0
                pinError = null
                pinInput = ""
                if (portableBackupDetected) {
                    portableBackupDetected = false
                    onShowMessage("Portable Vault unlocked & restored.")
                }
            } else if (isFullLengthCheck || attempt.length == 6) {
                if (pinInput == attempt || isFullLengthCheck) {
                    recordFailedPin()
                }
            }
        }
    }

    fun onDigit(digit: String) {
        if (lockoutSecondsLeft > 0 || pinInput.length >= 6 || isCheckingPin) return
        pinError = null
        val nextPin = pinInput + digit
        pinInput = nextPin
        if ((hasPin == true || portableBackupDetected) && nextPin.length in 4..6) {
            attemptPinUnlock(nextPin, isFullLengthCheck = false)
        }
    }

    fun onSubmitPinSetup() {
        if (pinInput.length < 4) {
            pinError = "Enter at least 4 digits"
            return
        }
        if (pinConfirmFirst == null) {
            pinConfirmFirst = pinInput
            pinInput = ""
        } else if (pinConfirmFirst == pinInput) {
            val chosen = pinInput
            scope.launch {
                vaultRepository.setupPin(chosen)
                hasPin = true
                isUnlocked = true
                pinInput = ""
                pinConfirmFirst = null
            }
        } else {
            pinError = "PINs did not match"
            pinConfirmFirst = null
            pinInput = ""
        }
    }

    fun openEntry(entry: VaultEntryEntity) {
        scope.launch {
            busyLabel = "Opening…"
            vaultRepository.decryptToTempPreview(entry)
                .onSuccess { file ->
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                    onPreviewDecrypted(uri, entry.originalName, entry.mimeType)
                }
                .onFailure { onShowMessage(it.message ?: "Decrypt failed") }
            busyLabel = null
        }
    }

    fun restoreToOriginal(targets: List<VaultEntryEntity>) {
        if (targets.isEmpty()) return
        scope.launch {
            var restored = 0
            var fallbackUsed = 0
            var lastFolder = ""
            targets.forEachIndexed { idx, entry ->
                busyLabel = if (targets.size > 1) "Restoring ${idx + 1}/${targets.size}…" else "Restoring…"
                vaultRepository.restoreToOriginalFolder(entry, deferManifestSync = true)
                    .onSuccess { outcome ->
                        restored++
                        if (outcome.usedFallbackFolder) fallbackUsed++
                        lastFolder = outcome.folderLabel
                    }
            }
            vaultRepository.refreshPortableManifest()
            busyLabel = null
            onFilesChanged?.invoke()
            onShowMessage(
                when {
                    restored == 0 -> "Could not restore selected items."
                    restored == 1 && targets.isNotEmpty() -> {
                        if (fallbackUsed > 0) "Original folder unavailable; restored to $lastFolder"
                        else "Restored to $lastFolder"
                    }
                    fallbackUsed > 0 -> "Restored $restored items ($fallbackUsed to Downloads/Restored)"
                    else -> "Restored $restored items to original folders"
                }
            )
        }
    }

    if (showEmbeddedBrowser && isUnlocked && busyLabel == null) {
        VaultEmbeddedExplorerBrowser(
            searchRepository = searchRepository,
            onBack = { showEmbeddedBrowser = false },
            onMoveSelectedToVault = { selectedItems ->
                showEmbeddedBrowser = false
                if (selectedItems.isNotEmpty()) {
                    scope.launch {
                        val batch = vaultRepository.importBatchToVault(
                            sources = selectedItems.map { Triple(it.uri, it.parentTreeUri, it.name) },
                            onProgress = { idx, total, _ ->
                                busyLabel = if (total > 1) "Moving $idx/$total to Vault…" else "Moving to Vault…"
                            }
                        )
                        if (batch.removedSourceUris.isNotEmpty()) {
                            searchRepository?.removeUris(batch.removedSourceUris.map { it.toString() })
                        }
                        busyLabel = null
                        if (batch.succeededCount > 0) onFilesChanged?.invoke()
                        onShowMessage(
                            when {
                                batch.succeededCount == 0 -> batch.lastError ?: "Could not move selected files to Vault"
                                batch.failedCount > 0 -> "Moved ${batch.succeededCount} item(s); ${batch.failedCount} failed"
                                batch.succeededCount == 1 -> "Moved 1 file to Vault"
                                else -> "Moved ${batch.succeededCount} files to Vault"
                            }
                        )
                    }
                }
            }
        )
        return
    }

    val isPortableEnabled = settings?.vaultPortableEnabled == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        if (isUnlocked && isSelectionMode) {
            val allSelected = entries.isNotEmpty() && selectedIds.size >= entries.size
            val targets = entries.filter { it.id in selectedIds }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { selectedIds = emptySet() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Cancel selection")
                }
                Text(
                    text = "${selectedIds.size} selected",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        selectedIds = emptySet()
                        restoreToOriginal(targets)
                    }
                ) {
                    Icon(
                        Icons.Rounded.Restore,
                        contentDescription = "Restore selected to original folders",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = { confirmBulkDelete = true }) {
                    Icon(
                        Icons.Rounded.DeleteForever,
                        contentDescription = "Delete selected permanently",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                Box {
                    IconButton(onClick = { topMenuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = topMenuOpen,
                        onDismissRequest = { topMenuOpen = false },
                        offset = DpOffset(x = (-10).dp, y = 4.dp)
                    ) {
                        DropdownMenuItem(
                            text = { Text(if (allSelected) "Clear selection" else "Select all") },
                            onClick = {
                                topMenuOpen = false
                                selectedIds = if (allSelected) emptySet() else entries.mapTo(HashSet()) { it.id }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Restore to custom folder…") },
                            onClick = {
                                topMenuOpen = false
                                selectedIds = emptySet()
                                pendingRestoreToFolder = targets
                            }
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("vault_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = if (isUnlocked && entries.isNotEmpty()) "Vault (${entries.size})" else "Vault",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (isUnlocked) {
                    GridColumnsMenuButton(
                        viewMode = viewMode,
                        gridColumns = gridCols,
                        onSetViewMode = { viewMode = it },
                        onSetGridColumns = { gridCols = it }
                    )
                    IconButton(onClick = {
                        isUnlocked = false
                        pinInput = ""
                        vaultRepository.lastUnlockedAtMs = 0L
                        vaultRepository.wipePreviewCache()
                    }) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock Vault")
                    }
                    IconButton(
                        onClick = { showEmbeddedBrowser = true },
                        modifier = Modifier.testTag("vault_import_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add files")
                    }
                    Box {
                        IconButton(onClick = { headerMenuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Vault settings")
                        }
                        DropdownMenu(
                            expanded = headerMenuOpen,
                            onDismissRequest = { headerMenuOpen = false },
                            offset = DpOffset(x = (-10).dp, y = 4.dp)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPortableEnabled) "Disable Uninstall-Safe Mode"
                                        else "Enable Uninstall-Safe Portable Vault"
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Shield, contentDescription = null)
                                },
                                onClick = {
                                    headerMenuOpen = false
                                    if (isPortableEnabled) {
                                        confirmDisablePortable = true
                                    } else {
                                        portablePinInput = ""
                                        portableEnableError = null
                                        showEnablePortableDialog = true
                                    }
                                }
                            )
                            if (isPortableEnabled) {
                                DropdownMenuItem(
                                    text = { Text("View Recovery Key") },
                                    leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                                    onClick = {
                                        headerMenuOpen = false
                                        val code = settings?.vaultRecoveryCode.orEmpty()
                                        if (code.isNotBlank()) {
                                            shownRecoveryCode = code
                                        } else {
                                            onShowMessage("Re-enable Portable Vault to generate a recovery key.")
                                        }
                                    }
                                )
                            }
                            if (entries.isNotEmpty()) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Restore all before uninstall",
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Restore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        headerMenuOpen = false
                                        confirmRestoreAll = true
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (hasPin == null || busyLabel != null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    busyLabel?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (!isUnlocked) {
            // Lock / Setup / Reinstall-Recovery PIN screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (hasPin == false && portableBackupDetected) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Previous Vault Found ($portableBackupCount items)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Enter your previous PIN or Recovery Key to restore your files.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        hasPin == false && portableBackupDetected -> "Enter Previous Vault PIN"
                        hasPin == false && pinConfirmFirst == null -> "Create Vault PIN"
                        hasPin == false -> "Confirm PIN"
                        else -> "Enter Vault PIN"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                if (hasPin == false && !portableBackupDetected) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Android deletes private app Vault files on uninstall unless Uninstall-Safe mode is enabled or you restore files first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val dots = maxOf(4, pinInput.length)
                    repeat(dots) { idx ->
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx < pinInput.length) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHighest
                                )
                        )
                    }
                }
                val displayedError = if (lockoutSecondsLeft > 0) {
                    "Too many wrong attempts. Try again in ${lockoutSecondsLeft}s"
                } else pinError
                displayedError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(20.dp))
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        row.forEach { key ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(76.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = lockoutSecondsLeft <= 0 || key == "BIO") {
                                        when (key) {
                                            "DEL" -> if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                                            "BIO" -> if (hasPin == true && settings?.vaultBiometricEnabled != false) triggerBiometric()
                                            else -> onDigit(key)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when (key) {
                                        "DEL" -> Icon(
                                            Icons.AutoMirrored.Rounded.Backspace,
                                            contentDescription = "Backspace",
                                            modifier = Modifier.size(24.dp)
                                        )
                                        "BIO" -> Icon(
                                            Icons.Rounded.Fingerprint,
                                            contentDescription = "Biometric unlock",
                                            tint = if (hasPin == true) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        else -> Text(
                                            text = key,
                                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasPin == false && !portableBackupDetected) {
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = ::onSubmitPinSetup) {
                        Text(if (pinConfirmFirst == null) "Next" else "Set PIN")
                    }
                } else if (pinInput.length >= 4) {
                    Spacer(Modifier.height(12.dp))
                    Button(
                        enabled = !isCheckingPin && lockoutSecondsLeft <= 0,
                        onClick = { attemptPinUnlock(pinInput, isFullLengthCheck = true) }
                    ) {
                        Text("Unlock")
                    }
                }
                if (portableBackupDetected || settings?.vaultRecoveryCode?.isNotBlank() == true) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = {
                            recoveryInput = ""
                            recoveryNewPin = ""
                            recoveryError = null
                            showRecoveryUnlockDialog = true
                        }
                    ) {
                        Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Recovery Key")
                    }
                }
            }
        } else {
            // Status / Uninstall Protection Banner
            if (isPortableEnabled) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Uninstall-Safe Vault active · Survives uninstall with PIN or Recovery Key",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                val code = settings?.vaultRecoveryCode.orEmpty()
                                if (code.isNotBlank()) shownRecoveryCode = code
                            }
                        ) {
                            Text("Key")
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Uninstalling wipes private Vault files. Enable Uninstall-Safe mode or restore before uninstalling.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                portablePinInput = ""
                                portableEnableError = null
                                showEnablePortableDialog = true
                            }
                        ) {
                            Text("Protect")
                        }
                    }
                }
            }

            // Unlocked Vault contents
            if (entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(48.dp)
                        )
                        Button(
                            onClick = { showEmbeddedBrowser = true },
                            shape = CircleShape,
                            modifier = Modifier.testTag("vault_add_files_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add files")
                        }
                    }
                }
            } else if (viewMode == ExplorerViewMode.GRID) {
                val gridState = rememberLazyGridState()
                val entryKeys = remember(entries) { entries.map { it.id } }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(gridCols.coerceIn(2, 4)),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .dragSelectGridOnLongPress(
                            gridState = gridState,
                            itemKeysByIndex = entryKeys,
                            selectedKeys = selectedIds,
                            onSelectionChange = { selectedIds = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gridItems(entries, key = { it.id }) { entry ->
                        val selected = entry.id in selectedIds
                        VaultGridTile(
                            entry = entry,
                            vaultRepository = vaultRepository,
                            selected = selected,
                            isSelectionMode = isSelectionMode,
                            onClick = {
                                if (isSelectionMode) {
                                    selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                                } else {
                                    openEntry(entry)
                                }
                            },
                            onLongClick = {},
                            onRestore = { restoreToOriginal(listOf(entry)) },
                            onRestoreToFolder = { pendingRestoreToFolder = listOf(entry) },
                            onDelete = { pendingDeleteEntry = entry }
                        )
                    }
                }
            } else {
                val listState = rememberLazyListState()
                val entryKeys = remember(entries) { entries.map { it.id } }
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .dragSelectOnLongPress(
                            listState = listState,
                            itemKeysByIndex = entryKeys,
                            selectedKeys = selectedIds,
                            onSelectionChange = { selectedIds = it },
                            haptics = haptics
                        ),
                    contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(entries, key = { it.id }) { entry ->
                        val selected = entry.id in selectedIds
                        VaultListRow(
                            entry = entry,
                            vaultRepository = vaultRepository,
                            selected = selected,
                            isSelectionMode = isSelectionMode,
                            onClick = {
                                if (isSelectionMode) {
                                    selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                                } else {
                                    openEntry(entry)
                                }
                            },
                            onLongClick = {},
                            onRestore = { restoreToOriginal(listOf(entry)) },
                            onRestoreToFolder = { pendingRestoreToFolder = listOf(entry) },
                            onDelete = { pendingDeleteEntry = entry }
                        )
                    }
                }
            }
        }
    }

    if (showEnablePortableDialog) {
        AlertDialog(
            onDismissRequest = { showEnablePortableDialog = false },
            title = { Text("Enable Uninstall-Safe Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Stores encrypted files in a hidden backup folder protected by PBKDF2 with your PIN and a Recovery Key. Even if you uninstall Kryptic Files, reinstalling and entering your PIN/Key recovers your files and original folders.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = portablePinInput,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) {
                                portablePinInput = it
                                portableEnableError = null
                            }
                        },
                        label = { Text("Confirm current Vault PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    portableEnableError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = portablePinInput.length >= 4,
                    onClick = {
                        val pin = portablePinInput
                        scope.launch {
                            busyLabel = "Migrating Vault to Uninstall-Safe storage…"
                            showEnablePortableDialog = false
                            vaultRepository.enablePortableMode(pin)
                                .onSuccess { code ->
                                    shownRecoveryCode = code
                                    onShowMessage("Uninstall-Safe Portable Vault enabled")
                                }
                                .onFailure { err ->
                                    onShowMessage(err.message ?: "Could not enable Portable Vault.")
                                }
                            busyLabel = null
                        }
                    }
                ) { Text("Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showEnablePortableDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmDisablePortable) {
        AlertDialog(
            onDismissRequest = { confirmDisablePortable = false },
            title = { Text("Switch back to Private Mode?") },
            text = {
                Text("Encrypted files will move back inside app-private storage and will be permanently erased if you uninstall the app.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDisablePortable = false
                        scope.launch {
                            busyLabel = "Moving files to app-private Vault…"
                            vaultRepository.disablePortableMode()
                                .onSuccess { onShowMessage("Switched to app-private Vault") }
                                .onFailure { onShowMessage(it.message ?: "Failed to switch mode.") }
                            busyLabel = null
                        }
                    }
                ) { Text("Switch") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDisablePortable = false }) { Text("Cancel") }
            }
        )
    }

    shownRecoveryCode?.let { code ->
        AlertDialog(
            onDismissRequest = { shownRecoveryCode = null },
            title = { Text("Save Your Recovery Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Keep this key in a safe place outside your phone. You can use it after reinstalling (or if you forget your PIN) to recover your Vault:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = code,
                                style = KrypticMonoStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("Vault Recovery Key", code))
                                    onShowMessage("Recovery Key copied")
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Recovery Key")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { shownRecoveryCode = null }) { Text("I saved it") }
            }
        )
    }

    if (showRecoveryUnlockDialog) {
        AlertDialog(
            onDismissRequest = { showRecoveryUnlockDialog = false },
            title = { Text("Recover Vault") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Enter your Recovery Key (e.g. XXXX-XXXX-XXXX-XXXX) to unlock and optionally set a new PIN.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = recoveryInput,
                        onValueChange = {
                            recoveryInput = it.uppercase()
                            recoveryError = null
                        },
                        label = { Text("Recovery Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = recoveryNewPin,
                        onValueChange = {
                            if (it.length <= 6 && it.all(Char::isDigit)) recoveryNewPin = it
                        },
                        label = { Text("New PIN (4–6 digits, optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    recoveryError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = recoveryInput.isNotBlank(),
                    onClick = {
                        val key = recoveryInput.trim()
                        val newPin = recoveryNewPin.trim()
                        scope.launch {
                            val recovered = if (portableBackupDetected) {
                                vaultRepository.recoverPortableVaultAfterReinstall(key, useRecoveryCode = true)
                            } else {
                                if (vaultRepository.verifyRecoveryCode(key)) Result.success(0)
                                else Result.failure(IllegalArgumentException("Invalid recovery key."))
                            }
                            if (recovered.isSuccess) {
                                if (newPin.length >= 4) {
                                    vaultRepository.resetPinWithRecoveryCode(key, newPin)
                                }
                                showRecoveryUnlockDialog = false
                                hasPin = true
                                portableBackupDetected = false
                                isUnlocked = true
                                failedAttempts = 0
                                pinError = null
                                onShowMessage("Vault unlocked with Recovery Key")
                            } else {
                                recoveryError = recovered.exceptionOrNull()?.message ?: "Invalid recovery key."
                            }
                        }
                    }
                ) { Text("Recover") }
            },
            dismissButton = {
                TextButton(onClick = { showRecoveryUnlockDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmRestoreAll) {
        AlertDialog(
            onDismissRequest = { confirmRestoreAll = false },
            title = { Text("Restore all ${entries.size} files?") },
            text = {
                Text("Decrypts and restores every Vault file back to its original folder so nothing is lost if you uninstall Kryptic Files.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRestoreAll = false
                        scope.launch {
                            val (restored, fallback, failed) = vaultRepository.restoreAllToOriginalFolders { done, total, _ ->
                                busyLabel = "Restoring $done/$total…"
                            }
                            busyLabel = null
                            onFilesChanged?.invoke()
                            onShowMessage(
                                buildString {
                                    append("Restored $restored item(s)")
                                    if (fallback > 0) append(" ($fallback to Downloads/Restored)")
                                    if (failed > 0) append(" · $failed failed")
                                }
                            )
                        }
                    }
                ) { Text("Restore All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestoreAll = false }) { Text("Cancel") }
            }
        )
    }

    pendingRestoreToFolder?.let { targets ->
        @Suppress("DEPRECATION")
        val initialDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        InAppFolderPickerDialog(
            title = if (targets.size == 1) "Restore to folder" else "Restore ${targets.size} items",
            initialDir = initialDir,
            confirmLabel = "Restore here",
            onDismiss = { pendingRestoreToFolder = null },
            onSelectFolder = { dir ->
                pendingRestoreToFolder = null
                scope.launch {
                    var restored = 0
                    targets.forEachIndexed { idx, entry ->
                        busyLabel = if (targets.size > 1) "Restoring ${idx + 1}/${targets.size}…" else "Restoring…"
                        if (vaultRepository.restoreToDirectory(entry, dir, removeFromVault = true).isSuccess) restored++
                    }
                    busyLabel = null
                    onFilesChanged?.invoke()
                    onShowMessage(if (restored == 1) "Restored to ${dir.name}" else "Restored $restored items to ${dir.name}")
                }
            }
        )
    }

    if (confirmBulkDelete) {
        val targets = entries.filter { it.id in selectedIds }
        KrypticConfirmDeleteDialog(
            title = if (targets.size == 1) "Delete \"${targets.first().originalName}\" permanently?"
            else "Delete ${targets.size} items permanently?",
            confirmLabel = "Delete permanently",
            onDismiss = { confirmBulkDelete = false },
            onConfirm = {
                confirmBulkDelete = false
                selectedIds = emptySet()
                scope.launch {
                    var removed = 0
                    targets.forEachIndexed { idx, entry ->
                        vaultRepository.secureDeleteEntry(entry, deferManifestSync = idx < targets.lastIndex)
                        removed++
                    }
                    onShowMessage("Deleted $removed item(s)")
                }
            }
        )
    }

    pendingDeleteEntry?.let { entry ->
        KrypticConfirmDeleteDialog(
            title = "Delete \"${entry.originalName}\" permanently?",
            confirmLabel = "Delete permanently",
            onDismiss = { pendingDeleteEntry = null },
            onConfirm = {
                pendingDeleteEntry = null
                scope.launch {
                    vaultRepository.secureDeleteEntry(entry)
                    onShowMessage("Deleted permanently")
                }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultGridTile(
    entry: VaultEntryEntity,
    vaultRepository: VaultRepository,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onRestoreToFolder: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val isVideo = entry.mimeType.startsWith("video/", true) ||
        ExplorerFormatters.extensionOf(entry.originalName) in ExplorerFormatters.videoExts

    LaunchedEffect(entry.id) {
        thumb = vaultRepository.getOrLoadThumbnail(entry)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        val bmp = thumb
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = entry.originalName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(
                    imageVector = vaultFallbackIcon(entry),
                    contentDescription = entry.originalName,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = entry.originalName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.58f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        ) {
            Text(
                text = ExplorerFormatters.formatSize(context, entry.sizeBytes),
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        if (isSelectionMode || selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Box(modifier = Modifier.align(Alignment.BottomEnd)) {
                IconButton(onClick = { menuOpen = true }) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Options",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    offset = DpOffset(x = (-10).dp, y = 4.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Restore to original folder") },
                        onClick = { menuOpen = false; onRestore() }
                    )
                    DropdownMenuItem(
                        text = { Text("Restore to custom folder…") },
                        onClick = { menuOpen = false; onRestoreToFolder() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultListRow(
    entry: VaultEntryEntity,
    vaultRepository: VaultRepository,
    selected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onRestore: () -> Unit,
    onRestoreToFolder: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var thumb by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(entry.id) {
        thumb = vaultRepository.getOrLoadThumbnail(entry)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                else Color.Transparent
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Not selected",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp).size(22.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null && !bmp.isRecycled) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = entry.originalName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = vaultFallbackIcon(entry),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.originalName,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = ExplorerFormatters.formatSize(context, entry.sizeBytes),
                style = KrypticMonoStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!isSelectionMode) {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    offset = DpOffset(x = (-10).dp, y = 4.dp)
                ) {
                    DropdownMenuItem(
                        text = { Text("Restore to original folder") },
                        onClick = { menuOpen = false; onRestore() }
                    )
                    DropdownMenuItem(
                        text = { Text("Restore to custom folder…") },
                        onClick = { menuOpen = false; onRestoreToFolder() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete permanently", color = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}

private fun vaultFallbackIcon(entry: VaultEntryEntity) = when {
    entry.mimeType.startsWith("audio/", true) || ExplorerFormatters.extensionOf(entry.originalName) in ExplorerFormatters.audioExts -> Icons.Rounded.AudioFile
    entry.mimeType == "application/pdf" || ExplorerFormatters.extensionOf(entry.originalName) in ExplorerFormatters.docExts -> Icons.Rounded.Description
    ExplorerFormatters.extensionOf(entry.originalName) in ExplorerFormatters.archiveExts -> Icons.Rounded.FolderZip
    else -> Icons.Rounded.InsertDriveFile
}
