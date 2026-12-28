package com.example.explorer.applications

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val versionName: String,
    val isSystemApp: Boolean,
    val apkPath: String,
    val apkSizeBytes: Long,
    val installedAtMs: Long,
    val icon: Drawable?,
    val permissions: List<String>
)

class AppsRepository(private val context: Context) {

    val backupDir: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "ApkBackups").apply { mkdirs() }

    /**
     * Play-Store-safe query using targeted <queries> (MAIN/LAUNCHER) instead of QUERY_ALL_PACKAGES.
     */
    suspend fun listVisibleApps(): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val uniquePackages = resolved.mapNotNull { it.activityInfo?.packageName }.distinct()
        uniquePackages.mapNotNull { pkg ->
            runCatching {
                val pInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(
                        pkg,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS)
                }
                val appInfo = pInfo.applicationInfo ?: return@runCatching null
                val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                val apkFile = File(appInfo.sourceDir)
                val size = if (apkFile.exists()) apkFile.length() else 0L
                InstalledAppInfo(
                    packageName = pkg,
                    appName = pm.getApplicationLabel(appInfo).toString(),
                    versionName = pInfo.versionName ?: "—",
                    isSystemApp = isSys,
                    apkPath = appInfo.sourceDir,
                    apkSizeBytes = size,
                    installedAtMs = pInfo.firstInstallTime,
                    icon = runCatching { pm.getApplicationIcon(appInfo) }.getOrNull(),
                    permissions = pInfo.requestedPermissions?.toList().orEmpty()
                )
            }.getOrNull()
        }.sortedBy { it.appName.lowercase() }
    }

    fun launchApp(packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    fun openAppSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun uninstallApp(packageName: String) {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = Uri.fromParts("package", packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    suspend fun extractApkBackup(app: InstalledAppInfo): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(app.apkPath)
            require(src.exists()) { "APK source not accessible." }
            val safeName = "${app.appName.replace(Regex("[^a-zA-Z0-9._-]"), "_")}_${app.versionName}.apk"
            val dest = File(backupDir, safeName)
            FileInputStream(src).use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            dest
        }
    }

    suspend fun shareApk(app: InstalledAppInfo): Result<Intent> = extractApkBackup(app).map { file ->
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            "Share ${app.appName}"
        )
    }
}
