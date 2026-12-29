package com.example.explorer.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.ExplorerSortField
import com.example.model.ExplorerViewMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private val Context.explorerDataStore: DataStore<Preferences> by preferencesDataStore(name = "kryptic_explorer_settings")

data class ExplorerSettings(
    val defaultViewMode: ExplorerViewMode = ExplorerViewMode.LIST,
    val defaultSortField: ExplorerSortField = ExplorerSortField.DATE,
    val defaultSortAscending: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val openFilesInternally: Boolean = true,
    val generateThumbnails: Boolean = true,
    val lowStorageAlertsEnabled: Boolean = true,
    val lowStorageThresholdGb: Int = 2,
    val backgroundOpsNotifications: Boolean = true,
    val vaultBiometricEnabled: Boolean = true,
    val vaultAutoLockMinutes: Int = 2,
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val vaultPortableEnabled: Boolean = false,
    val vaultRecoveryCode: String = "",
    val languageCode: String = "system",
    val hideSafeFolder: Boolean = false,
    val audioBackBehavior: String = "ASK" // ASK, ALWAYS_STOP, KEEP_PLAYING
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val VIEW_MODE = stringPreferencesKey("view_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASC = booleanPreferencesKey("sort_asc")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val OPEN_INTERNALLY = booleanPreferencesKey("open_internally")
        val GEN_THUMBS = booleanPreferencesKey("gen_thumbs")
        val LOW_STORAGE_ALERT = booleanPreferencesKey("low_storage_alert")
        val LOW_STORAGE_GB = intPreferencesKey("low_storage_gb")
        val BG_NOTIFS = booleanPreferencesKey("bg_notifs")
        val VAULT_BIO = booleanPreferencesKey("vault_bio")
        val VAULT_LOCK_MIN = intPreferencesKey("vault_lock_min")
        val VAULT_PIN_HASH = stringPreferencesKey("vault_pin_hash")
        val VAULT_PIN_SALT = stringPreferencesKey("vault_pin_salt")
        val VAULT_PORTABLE_ENABLED = booleanPreferencesKey("vault_portable_enabled")
        val VAULT_RECOVERY_CODE = stringPreferencesKey("vault_recovery_code")
        val LANGUAGE = stringPreferencesKey("language_code")
        val HIDE_SAFE_FOLDER = booleanPreferencesKey("hide_safe_folder")
        val AUDIO_BACK_BEHAVIOR = stringPreferencesKey("audio_back_behavior")
    }

    val settingsFlow: Flow<ExplorerSettings> = context.explorerDataStore.data.map { p ->
        ExplorerSettings(
            defaultViewMode = runCatching {
                ExplorerViewMode.valueOf(p[Keys.VIEW_MODE] ?: ExplorerViewMode.LIST.name)
            }.getOrDefault(ExplorerViewMode.LIST),
            defaultSortField = runCatching {
                ExplorerSortField.valueOf(p[Keys.SORT_FIELD] ?: ExplorerSortField.DATE.name)
            }.getOrDefault(ExplorerSortField.DATE),
            defaultSortAscending = p[Keys.SORT_ASC] ?: false,
            showHiddenFiles = p[Keys.SHOW_HIDDEN] ?: false,
            openFilesInternally = p[Keys.OPEN_INTERNALLY] ?: true,
            generateThumbnails = p[Keys.GEN_THUMBS] ?: true,
            lowStorageAlertsEnabled = p[Keys.LOW_STORAGE_ALERT] ?: true,
            lowStorageThresholdGb = p[Keys.LOW_STORAGE_GB] ?: 2,
            backgroundOpsNotifications = p[Keys.BG_NOTIFS] ?: true,
            vaultBiometricEnabled = p[Keys.VAULT_BIO] ?: true,
            vaultAutoLockMinutes = p[Keys.VAULT_LOCK_MIN] ?: 2,
            vaultPinHash = p[Keys.VAULT_PIN_HASH] ?: "",
            vaultPinSalt = p[Keys.VAULT_PIN_SALT] ?: "",
            vaultPortableEnabled = p[Keys.VAULT_PORTABLE_ENABLED] ?: false,
            vaultRecoveryCode = p[Keys.VAULT_RECOVERY_CODE] ?: "",
            languageCode = p[Keys.LANGUAGE] ?: "system",
            hideSafeFolder = p[Keys.HIDE_SAFE_FOLDER] ?: false,
            audioBackBehavior = p[Keys.AUDIO_BACK_BEHAVIOR] ?: "ASK"
        )
    }

    suspend fun current(): ExplorerSettings = settingsFlow.first()

    suspend fun setViewMode(mode: ExplorerViewMode) = context.explorerDataStore.edit { it[Keys.VIEW_MODE] = mode.name }
    suspend fun setSort(field: ExplorerSortField, asc: Boolean) = context.explorerDataStore.edit {
        it[Keys.SORT_FIELD] = field.name
        it[Keys.SORT_ASC] = asc
    }
    suspend fun setShowHidden(show: Boolean) = context.explorerDataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    suspend fun setOpenInternally(internal: Boolean) = context.explorerDataStore.edit { it[Keys.OPEN_INTERNALLY] = internal }
    suspend fun setGenerateThumbnails(enabled: Boolean) = context.explorerDataStore.edit { it[Keys.GEN_THUMBS] = enabled }
    suspend fun setLowStorageAlerts(enabled: Boolean) = context.explorerDataStore.edit { it[Keys.LOW_STORAGE_ALERT] = enabled }
    suspend fun setLowStorageThresholdGb(gb: Int) = context.explorerDataStore.edit { it[Keys.LOW_STORAGE_GB] = gb.coerceIn(1, 20) }
    suspend fun setBackgroundNotifications(enabled: Boolean) = context.explorerDataStore.edit { it[Keys.BG_NOTIFS] = enabled }
    suspend fun setVaultBiometric(enabled: Boolean) = context.explorerDataStore.edit { it[Keys.VAULT_BIO] = enabled }
    suspend fun setVaultAutoLockMinutes(min: Int) = context.explorerDataStore.edit { it[Keys.VAULT_LOCK_MIN] = min.coerceIn(0, 60) }
    suspend fun setVaultPin(hash: String, salt: String) = context.explorerDataStore.edit {
        it[Keys.VAULT_PIN_HASH] = hash
        it[Keys.VAULT_PIN_SALT] = salt
    }
    suspend fun setVaultPortableEnabled(enabled: Boolean) = context.explorerDataStore.edit {
        it[Keys.VAULT_PORTABLE_ENABLED] = enabled
    }
    suspend fun setVaultRecoveryCode(code: String) = context.explorerDataStore.edit {
        it[Keys.VAULT_RECOVERY_CODE] = code
    }
    suspend fun setLanguage(code: String) = context.explorerDataStore.edit { it[Keys.LANGUAGE] = code }
    suspend fun setHideSafeFolder(hide: Boolean) = context.explorerDataStore.edit { it[Keys.HIDE_SAFE_FOLDER] = hide }
    suspend fun setAudioBackBehavior(mode: String) = context.explorerDataStore.edit { it[Keys.AUDIO_BACK_BEHAVIOR] = mode }

    suspend fun exportSettingsJson(): String {
        val s = current()
        return JSONObject().apply {
            put("viewMode", s.defaultViewMode.name)
            put("sortField", s.defaultSortField.name)
            put("sortAsc", s.defaultSortAscending)
            put("showHidden", s.showHiddenFiles)
            put("openInternally", s.openFilesInternally)
            put("genThumbs", s.generateThumbnails)
            put("lowStorageAlert", s.lowStorageAlertsEnabled)
            put("lowStorageGb", s.lowStorageThresholdGb)
            put("bgNotifs", s.backgroundOpsNotifications)
            put("vaultBio", s.vaultBiometricEnabled)
            put("vaultLockMin", s.vaultAutoLockMinutes)
            put("language", s.languageCode)
            put("hideSafeFolder", s.hideSafeFolder)
            put("audioBackBehavior", s.audioBackBehavior)
        }.toString(2)
    }

    suspend fun importSettingsJson(rawJson: String): Result<Unit> = runCatching {
        val o = JSONObject(rawJson)
        context.explorerDataStore.edit { p ->
            o.optString("viewMode").takeIf { it.isNotBlank() }?.let { p[Keys.VIEW_MODE] = it }
            o.optString("sortField").takeIf { it.isNotBlank() }?.let { p[Keys.SORT_FIELD] = it }
            if (o.has("sortAsc")) p[Keys.SORT_ASC] = o.optBoolean("sortAsc")
            if (o.has("showHidden")) p[Keys.SHOW_HIDDEN] = o.optBoolean("showHidden")
            if (o.has("openInternally")) p[Keys.OPEN_INTERNALLY] = o.optBoolean("openInternally")
            if (o.has("genThumbs")) p[Keys.GEN_THUMBS] = o.optBoolean("genThumbs")
            if (o.has("lowStorageAlert")) p[Keys.LOW_STORAGE_ALERT] = o.optBoolean("lowStorageAlert")
            if (o.has("lowStorageGb")) p[Keys.LOW_STORAGE_GB] = o.optInt("lowStorageGb", 2).coerceIn(1, 20)
            if (o.has("bgNotifs")) p[Keys.BG_NOTIFS] = o.optBoolean("bgNotifs")
            if (o.has("vaultBio")) p[Keys.VAULT_BIO] = o.optBoolean("vaultBio")
            if (o.has("vaultLockMin")) p[Keys.VAULT_LOCK_MIN] = o.optInt("vaultLockMin", 2).coerceIn(0, 60)
            o.optString("language").takeIf { it.isNotBlank() }?.let { p[Keys.LANGUAGE] = it }
            if (o.has("hideSafeFolder")) p[Keys.HIDE_SAFE_FOLDER] = o.optBoolean("hideSafeFolder")
            o.optString("audioBackBehavior").takeIf { it.isNotBlank() }?.let { p[Keys.AUDIO_BACK_BEHAVIOR] = it }
        }
    }

    suspend fun calculateCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        dirSize(context.cacheDir)
    }

    suspend fun clearExplorerCache(): Long = withContext(Dispatchers.IO) {
        val before = dirSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { child ->
            // Avoid deleting active Editor video drafts cache if present
            if (child.name != "kryptic" && child.name != "editor_audio") {
                runCatching { child.deleteRecursively() }
            }
        }
        val after = dirSize(context.cacheDir)
        (before - after).coerceAtLeast(0L)
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
