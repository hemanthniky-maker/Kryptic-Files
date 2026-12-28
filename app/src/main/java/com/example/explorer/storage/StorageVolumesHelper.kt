package com.example.explorer.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import java.io.File

data class StorageVolumeInfo(
    val id: String,
    val label: String,
    val type: String, // INTERNAL, SD_CARD, USB_OTG
    val totalBytes: Long,
    val availableBytes: Long,
    val isRemovable: Boolean,
    val openIntent: Intent?
) {
    val usedBytes: Long get() = (totalBytes - availableBytes).coerceAtLeast(0L)
    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object StorageVolumesHelper {

    fun listVolumes(context: Context): List<StorageVolumeInfo> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            ?: return listOf(fallbackInternal())
        val result = mutableListOf<StorageVolumeInfo>()
        runCatching {
            sm.storageVolumes.forEachIndexed { idx, vol ->
                val isPrimary = vol.isPrimary
                val isRemovable = vol.isRemovable
                val desc = vol.getDescription(context).orEmpty().ifBlank {
                    when {
                        isPrimary -> "Internal Storage"
                        isRemovable -> "External Storage ${idx + 1}"
                        else -> "Volume ${idx + 1}"
                    }
                }
                val lowerDesc = desc.lowercase()
                val type = when {
                    isPrimary -> "INTERNAL"
                    lowerDesc.contains("usb") || lowerDesc.contains("otg") -> "USB_OTG"
                    else -> "SD_CARD"
                }

                val dir: File? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vol.directory
                } else if (isPrimary) {
                    @Suppress("DEPRECATION")
                    Environment.getExternalStorageDirectory()
                } else null

                val (total, avail) = if (dir != null && dir.exists()) {
                    statPath(dir.absolutePath)
                } else if (isPrimary) {
                    statPath(Environment.getDataDirectory().absolutePath)
                } else {
                    0L to 0L
                }

                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { vol.createOpenDocumentTreeIntent() }.getOrNull()
                } else {
                    Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                }

                result += StorageVolumeInfo(
                    id = vol.uuid ?: if (isPrimary) "primary" else "vol_$idx",
                    label = desc,
                    type = type,
                    totalBytes = total,
                    availableBytes = avail,
                    isRemovable = isRemovable,
                    openIntent = intent
                )
            }
        }
        return if (result.isEmpty()) listOf(fallbackInternal()) else result
    }

    fun internalStats(): Pair<Long, Long> {
        return statPath(Environment.getDataDirectory().absolutePath)
    }

    private fun fallbackInternal(): StorageVolumeInfo {
        val (total, avail) = internalStats()
        return StorageVolumeInfo(
            id = "primary",
            label = "Internal Storage",
            type = "INTERNAL",
            totalBytes = total,
            availableBytes = avail,
            isRemovable = false,
            openIntent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        )
    }

    private fun statPath(path: String): Pair<Long, Long> = runCatching {
        val stat = StatFs(path)
        stat.totalBytes to stat.availableBytes
    }.getOrDefault(0L to 0L)

    /**
     * Play-Store-safe SAF shortcut intent pre-targeted at Android/media folders
     * (e.g., WhatsApp / Telegram) where Android 11–13 allows user consent.
     */
    fun buildSafFolderShortcutIntent(relativePath: String): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val encoded = Uri.encode("primary:$relativePath")
            val initialUri = Uri.parse("content://com.android.externalstorage.documents/document/$encoded")
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
        return intent
    }
}
