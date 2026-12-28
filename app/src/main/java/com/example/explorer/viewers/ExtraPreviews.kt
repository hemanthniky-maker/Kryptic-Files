package com.example.explorer.viewers

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.explorer.core.ExplorerFormatters
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private data class ApkPreviewDetails(
    val appName: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int,
    val targetSdk: Int,
    val fileSizeBytes: Long,
    val permissions: List<String>,
    val icon: android.graphics.Bitmap?
)

@Composable
fun ApkPreviewScreen(
    uri: Uri,
    title: String,
    onBack: () -> Unit,
    onShare: (Uri) -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var info by remember { mutableStateOf<ApkPreviewDetails?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            val temp = File(context.cacheDir, "apk_inspect_${System.currentTimeMillis()}.apk")
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(temp).use { out -> input.copyTo(out) }
                } ?: error("Cannot read APK.")
                val pm = context.packageManager
                val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(
                        temp.absolutePath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong())
                    )
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(temp.absolutePath, PackageManager.GET_PERMISSIONS)
                } ?: error("Invalid APK file.")

                val appInfo = pkgInfo.applicationInfo?.apply {
                    sourceDir = temp.absolutePath
                    publicSourceDir = temp.absolutePath
                }
                val label = appInfo?.let { pm.getApplicationLabel(it)?.toString() } ?: title
                val iconBmp = appInfo?.let { runCatching { pm.getApplicationIcon(it).toBitmap(128, 128) }.getOrNull() }
                val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode else {
                    @Suppress("DEPRECATION")
                    pkgInfo.versionCode.toLong()
                }
                ApkPreviewDetails(
                    appName = label,
                    packageName = pkgInfo.packageName,
                    versionName = pkgInfo.versionName ?: "—",
                    versionCode = vCode,
                    minSdk = appInfo?.minSdkVersion ?: 0,
                    targetSdk = appInfo?.targetSdkVersion ?: 0,
                    fileSizeBytes = temp.length(),
                    permissions = pkgInfo.requestedPermissions?.toList().orEmpty(),
                    icon = iconBmp
                )
            }.onSuccess { info = it }.onFailure { error = it.message ?: "APK read failed." }
            runCatching { temp.delete() }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Text("APK Info", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            IconButton(onClick = { onShare(uri) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share APK", tint = MaterialTheme.colorScheme.onBackground)
            }
        }

        when {
            error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
            }
            info == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            else -> {
                val apk = info!!
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (apk.icon != null) {
                                    Image(bitmap = apk.icon.asImageBitmap(), contentDescription = apk.appName, modifier = Modifier.size(54.dp))
                                } else {
                                    Icon(Icons.Rounded.Android, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(48.dp))
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(apk.appName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(apk.packageName, style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                KvLine("Version", "${apk.versionName} (${apk.versionCode})")
                                KvLine("Size", ExplorerFormatters.formatSize(context, apk.fileSizeBytes))
                                KvLine("SDK", "Min ${apk.minSdk} · Target ${apk.targetSdk}")
                                KvLine("Permissions", "${apk.permissions.size}")
                            }
                        }
                    }
                    if (apk.permissions.isNotEmpty()) {
                        items(apk.permissions) { perm ->
                            Text(
                                text = perm.substringAfterLast('.'),
                                style = KrypticMonoStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KvLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = KrypticMonoStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurface)
    }
}
