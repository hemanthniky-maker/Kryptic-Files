package com.example.explorer.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.explorer.ui.InAppFolderPickerDialog
import com.example.explorer.ui.defaultStorageRoot
import com.example.model.ExplorerSortField
import com.example.model.ExplorerViewMode
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(
    settingsRepository: SettingsRepository,
    onBack: () -> Unit,
    onFilesChanged: (File?) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settingsFlow.collectAsStateWithLifecycle(ExplorerSettings())
    var cacheBytes by remember { mutableLongStateOf(0L) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showBackupFolderPicker by remember { mutableStateOf(false) }
    var showRestoreFilePicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        cacheBytes = settingsRepository.calculateCacheSizeBytes()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SettingCard(title = "Browsing") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExplorerViewMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.defaultViewMode == mode,
                                onClick = { scope.launch { settingsRepository.setViewMode(mode) } },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExplorerSortField.entries.forEach { field ->
                            FilterChip(
                                selected = settings.defaultSortField == field,
                                onClick = { scope.launch { settingsRepository.setSort(field, settings.defaultSortAscending) } },
                                label = { Text(field.label) }
                            )
                        }
                    }
                    ToggleRow("Show hidden files", settings.showHiddenFiles) {
                        scope.launch { settingsRepository.setShowHidden(it) }
                    }
                    ToggleRow("Open files in built-in viewers", settings.openFilesInternally) {
                        scope.launch { settingsRepository.setOpenInternally(it) }
                    }
                    ToggleRow("Generate thumbnails", settings.generateThumbnails) {
                        scope.launch { settingsRepository.setGenerateThumbnails(it) }
                    }
                }
            }

            item {
                SettingCard(title = "Alerts & Background") {
                    ToggleRow("Low-storage notifications", settings.lowStorageAlertsEnabled) {
                        scope.launch { settingsRepository.setLowStorageAlerts(it) }
                    }
                    Text("Alert threshold: ${settings.lowStorageThresholdGb} GB", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = settings.lowStorageThresholdGb.toFloat(),
                        onValueChange = { scope.launch { settingsRepository.setLowStorageThresholdGb(it.toInt()) } },
                        valueRange = 1f..10f,
                        steps = 8
                    )
                    ToggleRow("Background operation notifications", settings.backgroundOpsNotifications) {
                        scope.launch { settingsRepository.setBackgroundNotifications(it) }
                    }
                }
            }

            item {
                SettingCard(title = "Private Vault") {
                    ToggleRow("Biometric unlock", settings.vaultBiometricEnabled) {
                        scope.launch { settingsRepository.setVaultBiometric(it) }
                    }
                    Text("Auto-lock after ${settings.vaultAutoLockMinutes} min", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = settings.vaultAutoLockMinutes.toFloat(),
                        onValueChange = { scope.launch { settingsRepository.setVaultAutoLockMinutes(it.toInt()) } },
                        valueRange = 0f..15f,
                        steps = 14
                    )
                    ToggleRow("Hide Vault from Explorer", settings.hideSafeFolder) {
                        scope.launch { settingsRepository.setHideSafeFolder(it) }
                    }
                }
            }

            item {
                SettingCard(title = "Audio Playback") {
                    Text("When pressing Back while audio plays:", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "ASK" to "Ask",
                            "ALWAYS_STOP" to "Stop",
                            "KEEP_PLAYING" to "Keep playing"
                        ).forEach { (code, label) ->
                            FilterChip(
                                selected = settings.audioBackBehavior == code,
                                onClick = { scope.launch { settingsRepository.setAudioBackBehavior(code) } },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            item {
                SettingCard(title = "Storage & Backup") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Explorer Cache", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                ExplorerFormatters.formatSize(context, cacheBytes),
                                style = KrypticMonoStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(onClick = {
                            scope.launch {
                                val freed = settingsRepository.clearExplorerCache()
                                cacheBytes = settingsRepository.calculateCacheSizeBytes()
                                onShowMessage("Cleared ${ExplorerFormatters.formatSize(context, freed)}")
                            }
                        }) { Text("Clear") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showBackupFolderPicker = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Backup JSON") }
                        OutlinedButton(
                            onClick = { showRestoreFilePicker = true },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restore JSON") }
                    }
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                })
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("App Permissions") }
                }
            }

            item {
                SettingCard(title = "Language & Info") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("system" to "System", "en" to "EN", "es" to "ES", "de" to "DE").forEach { (code, label) ->
                            FilterChip(
                                selected = settings.languageCode == code,
                                onClick = { scope.launch { settingsRepository.setLanguage(code) } },
                                label = { Text(label) }
                            )
                        }
                    }
                    ActionRow("Privacy Policy") { showPrivacyDialog = true }
                    ActionRow("About") { showAboutDialog = true }
                    ActionRow("Check for Updates") {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${context.packageName}"))
                            )
                        }.onFailure { onShowMessage("Store unavailable") }
                    }
                    ActionRow("Feedback / Bug Report") {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_SENDTO).apply {
                                    data = Uri.parse("mailto:")
                                    putExtra(Intent.EXTRA_SUBJECT, "Kryptic Files Feedback")
                                }
                            )
                        }.onFailure { onShowMessage("No email app found") }
                    }
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text("All files, search history, and Private Vault data stay strictly on this device. Zero cloud uploads or analytics.")
            },
            confirmButton = { Button(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showAboutDialog) {
        val pkgInfo = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Kryptic Files") },
            text = {
                Text("Version ${pkgInfo?.versionName ?: "1.0"}\nFast local file manager with direct storage access.")
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("OK") } }
        )
    }

    if (showBackupFolderPicker) {
        InAppFolderPickerDialog(
            title = "Save backup JSON to folder",
            initialDir = remember { File(defaultStorageRoot(), "Download").takeIf { it.exists() } ?: defaultStorageRoot() },
            confirmLabel = "Save here",
            onDismiss = { showBackupFolderPicker = false },
            onSelectFolder = { dir ->
                showBackupFolderPicker = false
                scope.launch {
                    val json = settingsRepository.exportSettingsJson()
                    runCatching {
                        withContext(Dispatchers.IO) {
                            if (!dir.exists()) dir.mkdirs()
                            val outFile = File(dir, "kryptic_explorer_settings.json")
                            outFile.writeText(json, Charsets.UTF_8)
                            DirectSaveHelper.scanFiles(context, listOf(outFile))
                            outFile
                        }
                    }.onSuccess { out ->
                        onFilesChanged(out)
                        onShowMessage("Saved ${out.name} to ${dir.name}")
                    }.onFailure { onShowMessage(it.message ?: "Export failed") }
                }
            }
        )
    }

    if (showRestoreFilePicker) {
        InAppFilePickerDialog(
            title = "Select backup JSON",
            allowMultiple = false,
            allowedExtensions = setOf("json"),
            onDismiss = { showRestoreFilePicker = false },
            onConfirmFiles = { files ->
                showRestoreFilePicker = false
                val picked = files.firstOrNull() ?: return@InAppFilePickerDialog
                scope.launch {
                    val text = runCatching {
                        withContext(Dispatchers.IO) { picked.readText(Charsets.UTF_8) }
                    }.getOrNull()
                    if (text != null) {
                        settingsRepository.importSettingsJson(text)
                            .onSuccess { onShowMessage("Settings restored") }
                            .onFailure { onShowMessage("Invalid backup file") }
                    } else {
                        onShowMessage("Could not read file")
                    }
                }
            }
        )
    }
}

@Composable
private fun SettingCard(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.primary
        )
        content()
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
