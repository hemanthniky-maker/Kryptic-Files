package com.example.explorer.utilities

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.documentfile.provider.DocumentFile
import com.example.explorer.core.ExplorerFormatters
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

private enum class UtilityTab(val label: String) {
    IMAGE("Image"),
    PDF("PDF"),
    MEDIA("Audio / Video")
}

@Composable
fun UtilitiesScreen(
    imageRepo: ImageUtilitiesRepository,
    pdfRepo: PdfUtilitiesRepository,
    mediaRepo: MediaUtilitiesRepository,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(UtilityTab.IMAGE) }
    var isBusy by remember { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }

    // Image state
    var imgUris by remember { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var imgFormat by remember { mutableStateOf(ImageOutputFormat.JPEG) }
    var imgQuality by remember { mutableIntStateOf(82) }
    var imgMaxDim by remember { mutableStateOf("") }
    var imgRotation by remember { mutableIntStateOf(0) }
    var imgCropSquare by remember { mutableStateOf(false) }
    var exifRows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    // PDF state
    var pdfImages by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pdfFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var splitFrom by remember { mutableStateOf("1") }
    var splitTo by remember { mutableStateOf("1") }

    // Media state
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var mediaName by remember { mutableStateOf("") }
    var mediaCrf by remember { mutableIntStateOf(28) }
    var mediaTargetExt by remember { mutableStateOf("mp3") }
    var mediaMetaRows by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    val saveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { destUri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (destUri != null && src != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        FileInputStream(src).use { it.copyTo(out, 64 * 1024) }
                    }
                }
                onShowMessage("Saved ${src.name}")
            }
        }
    }

    val pickImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            imgUris = uris.map { u -> u to (DocumentFile.fromSingleUri(context, u)?.name ?: "image.jpg") }
            scope.launch { exifRows = imageRepo.readExifMetadata(uris.first()) }
        }
    }

    val pickPdfImages = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pdfImages = uris
    }

    val pickPdfFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) pdfFiles = uris
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            mediaUri = uri
            mediaName = DocumentFile.fromSingleUri(context, uri)?.name ?: "media.mp4"
            scope.launch { mediaMetaRows = mediaRepo.inspectMediaMetadata(uri) }
        }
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
            IconButton(onClick = onBack, modifier = Modifier.testTag("utilities_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Utilities",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.weight(1f)
            )
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.padding(end = 12.dp).height(22.dp).width(22.dp))
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UtilityTab.entries.forEach { tab ->
                FilterChip(selected = activeTab == tab, onClick = { activeTab = tab }, label = { Text(tab.label) })
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                UtilityTab.IMAGE -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (imgUris.isEmpty()) "No images selected" else "${imgUris.size} image(s)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                OutlinedButton(onClick = { pickImages.launch(arrayOf("image/*")) }) {
                                    Text("Pick")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ImageOutputFormat.entries.forEach { fmt ->
                                    FilterChip(selected = imgFormat == fmt, onClick = { imgFormat = fmt }, label = { Text(fmt.label) })
                                }
                            }
                            Text("Quality: $imgQuality%", style = MaterialTheme.typography.labelSmall)
                            Slider(value = imgQuality.toFloat(), onValueChange = { imgQuality = it.toInt() }, valueRange = 20f..100f)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = imgMaxDim,
                                    onValueChange = { imgMaxDim = it.filter(Char::isDigit) },
                                    label = { Text("Max px (optional)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(onClick = { imgRotation = (imgRotation + 90) % 360 }) {
                                    Text("Rot ${imgRotation}°")
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Center Square Crop", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = imgCropSquare, onCheckedChange = { imgCropSquare = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = imgUris.isNotEmpty() && !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            val opts = ImageProcessOptions(
                                                format = imgFormat,
                                                quality = imgQuality,
                                                maxDimensionPx = imgMaxDim.toIntOrNull() ?: 0,
                                                rotationDegrees = imgRotation,
                                                cropCenterSquare = imgCropSquare
                                            )
                                            if (imgUris.size == 1) {
                                                val (u, n) = imgUris.first()
                                                imageRepo.processImage(u, n, opts)
                                                    .onSuccess { file ->
                                                        pendingSaveFile = file
                                                        saveLauncher.launch(file.name)
                                                    }
                                                    .onFailure { onShowMessage(it.message ?: "Failed") }
                                            } else {
                                                val results = imageRepo.batchProcess(imgUris, opts)
                                                onShowMessage("Processed ${results.size} image(s) in cache")
                                            }
                                            isBusy = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (imgUris.size > 1) "Batch Process" else "Export") }
                                OutlinedButton(
                                    enabled = imgUris.isNotEmpty() && !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            imageRepo.setWallpaper(imgUris.first().first)
                                                .onSuccess { onShowMessage("Wallpaper updated") }
                                                .onFailure { onShowMessage(it.message ?: "Failed") }
                                            isBusy = false
                                        }
                                    }
                                ) { Text("Wallpaper") }
                            }
                        }
                    }
                    if (exifRows.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("EXIF Metadata", style = MaterialTheme.typography.titleSmall)
                                Spacer(Modifier.height(4.dp))
                                exifRows.forEach { (k, v) ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(v, style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }

                UtilityTab.PDF -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Images to PDF", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pickPdfImages.launch(arrayOf("image/*")) }) {
                                    Text(if (pdfImages.isEmpty()) "Pick Images" else "${pdfImages.size} selected")
                                }
                                Button(
                                    enabled = pdfImages.isNotEmpty() && !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            pdfRepo.imagesToPdf(pdfImages)
                                                .onSuccess { file ->
                                                    pendingSaveFile = file
                                                    saveLauncher.launch(file.name)
                                                }
                                                .onFailure { onShowMessage(it.message ?: "Failed") }
                                            isBusy = false
                                        }
                                    }
                                ) { Text("Convert") }
                            }
                        }
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Merge / Split PDF", style = MaterialTheme.typography.titleSmall)
                            OutlinedButton(onClick = { pickPdfFiles.launch(arrayOf("application/pdf")) }) {
                                Text(if (pdfFiles.isEmpty()) "Pick PDF(s)" else "${pdfFiles.size} PDF(s)")
                            }
                            Button(
                                enabled = pdfFiles.size >= 2 && !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        pdfRepo.mergePdfs(pdfFiles)
                                            .onSuccess { file ->
                                                pendingSaveFile = file
                                                saveLauncher.launch(file.name)
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Merge failed") }
                                        isBusy = false
                                    }
                                }
                            ) { Text("Merge Selected") }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedTextField(splitFrom, { splitFrom = it.filter(Char::isDigit) }, label = { Text("From") }, singleLine = true, modifier = Modifier.width(84.dp))
                                OutlinedTextField(splitTo, { splitTo = it.filter(Char::isDigit) }, label = { Text("To") }, singleLine = true, modifier = Modifier.width(84.dp))
                                Button(
                                    enabled = pdfFiles.isNotEmpty() && !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            pdfRepo.splitPdf(
                                                pdfFiles.first(),
                                                splitFrom.toIntOrNull() ?: 1,
                                                splitTo.toIntOrNull() ?: 1
                                            )
                                                .onSuccess { file ->
                                                    pendingSaveFile = file
                                                    saveLauncher.launch(file.name)
                                                }
                                                .onFailure { onShowMessage(it.message ?: "Split failed") }
                                            isBusy = false
                                        }
                                    }
                                ) { Text("Split") }
                            }
                        }
                    }
                }

                UtilityTab.MEDIA -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(mediaName.ifBlank { "No media selected" }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = { pickMedia.launch(arrayOf("video/*", "audio/*")) }) { Text("Pick") }
                            }
                            Text("Video Compress CRF: $mediaCrf", style = MaterialTheme.typography.labelSmall)
                            Slider(value = mediaCrf.toFloat(), onValueChange = { mediaCrf = it.toInt() }, valueRange = 18f..36f)
                            Button(
                                enabled = mediaUri != null && !isBusy,
                                onClick = {
                                    val u = mediaUri ?: return@Button
                                    scope.launch {
                                        isBusy = true
                                        mediaRepo.compressVideo(u, ExplorerFormatters.extensionOf(mediaName), mediaCrf)
                                            .onSuccess { file ->
                                                pendingSaveFile = file
                                                saveLauncher.launch(file.name)
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Compress failed") }
                                        isBusy = false
                                    }
                                }
                            ) { Text("Compress Video (H.264)") }

                            Text("Convert Format", style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("mp3", "m4a", "wav", "mp4", "mkv").forEach { ext ->
                                    FilterChip(selected = mediaTargetExt == ext, onClick = { mediaTargetExt = ext }, label = { Text(ext.uppercase()) })
                                }
                            }
                            OutlinedButton(
                                enabled = mediaUri != null && !isBusy,
                                onClick = {
                                    val u = mediaUri ?: return@OutlinedButton
                                    scope.launch {
                                        isBusy = true
                                        mediaRepo.convertMedia(u, ExplorerFormatters.extensionOf(mediaName), mediaTargetExt)
                                            .onSuccess { file ->
                                                pendingSaveFile = file
                                                saveLauncher.launch(file.name)
                                            }
                                            .onFailure { onShowMessage(it.message ?: "Convert failed") }
                                        isBusy = false
                                    }
                                }
                            ) { Text("Convert to ${mediaTargetExt.uppercase()}") }
                        }
                    }

                    if (mediaMetaRows.isNotEmpty()) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("Media Metadata", style = MaterialTheme.typography.titleSmall)
                                mediaMetaRows.forEach { (k, v) ->
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(k, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(v, style = KrypticMonoStyle, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
