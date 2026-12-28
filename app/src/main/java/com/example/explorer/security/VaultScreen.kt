package com.example.explorer.security

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.core.MicroTypeBadge
import com.example.explorer.core.VaultEntryEntity
import com.example.explorer.settings.SettingsRepository
import com.example.explorer.ui.CollectionSelectionTopBar
import com.example.explorer.ui.dragSelectOnLongPress
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)

@Composable
fun VaultScreen(
    vaultRepository: VaultRepository,
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onPreviewDecrypted: (Uri, String, String) -> Unit,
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
    var isBusy by remember { mutableStateOf(false) }
    var pendingRestoreEntry by remember { mutableStateOf<VaultEntryEntity?>(null) }
    var pendingDeleteEntry by remember { mutableStateOf<VaultEntryEntity?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirmBulkDelete by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty()

    BackHandler {
        if (isSelectionMode) selectedIds = emptySet() else onBack()
    }

    LaunchedEffect(Unit) {
        hasPin = vaultRepository.hasPin()
        if (hasPin == true && !vaultRepository.shouldAutoLock()) {
            isUnlocked = true
        }
    }

    DisposableEffect(Unit) {
        onDispose { vaultRepository.wipePreviewCache() }
    }

    fun triggerBiometric() {
        val activity = context as? FragmentActivity ?: return
        val bm = BiometricManager.from(activity)
        val canAuth = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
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
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    pinError = errString.toString()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Private Vault")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            .build()
        prompt.authenticate(info)
    }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                vaultRepository.importAndEncrypt(uri)
                    .onSuccess { onShowMessage("Encrypted ${it.originalName}") }
                    .onFailure { onShowMessage(it.message ?: "Import failed") }
                isBusy = false
            }
        }
    }

    val exportRestoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val entry = pendingRestoreEntry
        pendingRestoreEntry = null
        if (uri != null && entry != null) {
            scope.launch {
                isBusy = true
                vaultRepository.exportToSafUri(entry, uri)
                    .onSuccess { onShowMessage("Exported ${entry.originalName}") }
                    .onFailure { onShowMessage(it.message ?: "Export failed") }
                isBusy = false
            }
        }
    }

    fun onDigit(digit: String) {
        if (pinInput.length >= 6) return
        pinError = null
        pinInput += digit
        if (pinInput.length == 4 && hasPin == true) {
            val attempt = pinInput
            scope.launch {
                if (vaultRepository.verifyPin(attempt)) {
                    isUnlocked = true
                    pinInput = ""
                } else {
                    pinError = "Incorrect PIN"
                    pinInput = ""
                }
            }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        if (isUnlocked && isSelectionMode) {
            CollectionSelectionTopBar(
                selectedCount = selectedIds.size,
                totalCount = entries.size,
                onClose = { selectedIds = emptySet() },
                onToggleSelectAll = {
                    selectedIds = if (selectedIds.size >= entries.size) emptySet()
                    else entries.mapTo(HashSet()) { it.id }
                }
            )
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
                    text = "Private Vault",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f)
                )
                if (isUnlocked) {
                    IconButton(onClick = { isUnlocked = false; vaultRepository.lastUnlockedAtMs = 0L }) {
                        Icon(Icons.Rounded.LockOpen, contentDescription = "Lock vault")
                    }
                    IconButton(
                        onClick = { importFileLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.testTag("vault_import_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add to vault")
                    }
                }
            }
        }

        if (hasPin == null || isBusy) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (!isUnlocked) {
            // Lock / Setup PIN screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = when {
                        hasPin == false && pinConfirmFirst == null -> "Create Vault PIN"
                        hasPin == false -> "Confirm PIN"
                        else -> "Enter PIN"
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                )
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val dots = if (hasPin == true) 4 else pinInput.length.coerceAtLeast(4)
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
                pinError?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(24.dp))
                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("BIO", "0", "DEL")
                )
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        row.forEach { key ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        when (key) {
                                            "DEL" -> if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                                            "BIO" -> if (hasPin == true && settings?.vaultBiometricEnabled != false) triggerBiometric()
                                            else -> onDigit(key)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    when (key) {
                                        "DEL" -> Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Backspace")
                                        "BIO" -> Icon(
                                            Icons.Rounded.Fingerprint,
                                            contentDescription = "Biometric unlock",
                                            tint = if (hasPin == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
                                        )
                                        else -> Text(key, style = MaterialTheme.typography.titleLarge)
                                    }
                                }
                            }
                        }
                    }
                }
                if (hasPin == false) {
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = ::onSubmitPinSetup) {
                        Text(if (pinConfirmFirst == null) "Next" else "Set PIN")
                    }
                }
            }
        } else {
            // Unlocked vault contents
            if (entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Button(onClick = { importFileLauncher.launch(arrayOf("*/*")) }) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Encrypt File")
                    }
                }
            } else {
                val listState = rememberLazyListState()
                val entryKeys = remember(entries) { entries.map { it.id } }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .dragSelectOnLongPress(
                                listState = listState,
                                itemKeysByIndex = entryKeys,
                                selectedKeys = selectedIds,
                                onSelectionChange = { selectedIds = it },
                                haptics = haptics
                            ),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = if (isSelectionMode) 88.dp else 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(entries, key = { it.id }) { entry ->
                            val selected = entry.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                        else MaterialTheme.colorScheme.surfaceContainerLow
                                    )
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) {
                                                selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                                            } else {
                                                scope.launch {
                                                    isBusy = true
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
                                                    isBusy = false
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            selectedIds = if (selected) selectedIds - entry.id else selectedIds + entry.id
                                        }
                                    )
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isSelectionMode) {
                                    Icon(
                                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                        contentDescription = if (selected) "Selected" else "Not selected",
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.originalName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        ExplorerFormatters.formatSize(context, entry.sizeBytes),
                                        style = KrypticMonoStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                MicroTypeBadge(ExplorerFormatters.badgeOf(false, entry.originalName))
                                if (!isSelectionMode) {
                                    IconButton(onClick = {
                                        pendingRestoreEntry = entry
                                        exportRestoreLauncher.launch(entry.originalName)
                                    }) {
                                        Icon(Icons.Rounded.Download, contentDescription = "Restore copy", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { pendingDeleteEntry = entry }) {
                                        Icon(Icons.Rounded.DeleteForever, contentDescription = "Secure delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    if (isSelectionMode) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            tonalElevation = 4.dp,
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedIds.size} selected",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Button(
                                    onClick = { confirmBulkDelete = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmBulkDelete) {
        val targets = entries.filter { it.id in selectedIds }
        AlertDialog(
            onDismissRequest = { confirmBulkDelete = false },
            title = { Text("Securely delete ${targets.size} item(s)?") },
            text = { Text("Overwrites selected vault files with random bytes and removes them permanently.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmBulkDelete = false
                        selectedIds = emptySet()
                        scope.launch {
                            var removed = 0
                            targets.forEach {
                                vaultRepository.secureDeleteEntry(it)
                                removed++
                            }
                            onShowMessage("Securely deleted $removed item(s)")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmBulkDelete = false }) { Text("Cancel") }
            }
        )
    }

    pendingDeleteEntry?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text("Securely delete?") },
            text = { Text("Overwrites ${entry.originalName} with random bytes and removes it permanently.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteEntry = null
                        scope.launch {
                            vaultRepository.secureDeleteEntry(entry)
                            onShowMessage("Securely deleted")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) { Text("Cancel") }
            }
        )
    }
}
