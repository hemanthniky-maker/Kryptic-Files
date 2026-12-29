package com.example.explorer.utilities

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFilePickerDialog
import com.example.explorer.ui.InAppFolderPickerDialog
import com.example.explorer.ui.defaultStorageRoot
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.launch
import java.io.File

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
    onFilesChanged: (File?) -> Unit = {},
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(UtilityTab.IMAGE) }
    var isBusy by remember { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var pendingBatchFiles by remember { mutableStateOf<List<File>>(emptyList()) }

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

    // In-app picker state: "IMAGES", "PDF_IMAGES", "PDF_FILES", "MEDIA"
    var activeFilePicker by remember { mutableStateOf<String?>(null) }

    fun requestSaveFile(file: File) {
        pendingSaveFile = file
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
                                OutlinedButton(onClick = { activeFilePicker = "IMAGES" }) {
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
                                                        requestSaveFile(file)
                                                    }
                                                    .onFailure { onShowMessage(it.message ?: "Failed") }
                                            } else {
                                                val results = imageRepo.batchProcess(imgUris, opts)
                                                if (results.isEmpty()) {
                                                    onShowMessage("Batch processing failed")
                                                } else {
                                                    pendingBatchFiles = results
                                                }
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
                                OutlinedButton(onClick = { activeFilePicker = "PDF_IMAGES" }) {
                                    Text(if (pdfImages.isEmpty()) "Pick Images" else "${pdfImages.size} selected")
                                }
                                Button(
                                    enabled = pdfImages.isNotEmpty() && !isBusy,
                                    onClick = {
                                        scope.launch {
                                            isBusy = true
                                            pdfRepo.imagesToPdf(pdfImages)
                                                .onSuccess { file ->
                                                    requestSaveFile(file)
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
                            OutlinedButton(onClick = { activeFilePicker = "PDF_FILES" }) {
                                Text(if (pdfFiles.isEmpty()) "Pick PDF(s)" else "${pdfFiles.size} PDF(s)")
                            }
                            Button(
                                enabled = pdfFiles.size >= 2 && !isBusy,
                                onClick = {
                                    scope.launch {
                                        isBusy = true
                                        pdfRepo.mergePdfs(pdfFiles)
                                            .onSuccess { file ->
                                                requestSaveFile(file)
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
                                                    requestSaveFile(file)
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
                                OutlinedButton(onClick = { activeFilePicker = "MEDIA" }) { Text("Pick") }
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
                                                requestSaveFile(file)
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
                                                requestSaveFile(file)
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

    pendingSaveFile?.let { src ->
        InAppFolderPickerDialog(
            title = "Save ${src.name} to folder",
            initialDir = remember { File(defaultStorageRoot(), "Download").takeIf { it.exists() } ?: defaultStorageRoot() },
            confirmLabel = "Save here",
            onDismiss = { pendingSaveFile = null },
            onSelectFolder = { dir ->
                pendingSaveFile = null
                scope.launch {
                    DirectSaveHelper.copyFileToLocalDir(context, src, dir, src.name)
                        .onSuccess { saved ->
                            runCatching { src.delete() }
                            onFilesChanged(saved)
                            onShowMessage("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(dir)}")
                        }
                        .onFailure { onShowMessage(it.message ?: "Save failed") }
                }
            }
        )
    }

    if (pendingBatchFiles.isNotEmpty()) {
        val batch = pendingBatchFiles
        InAppFolderPickerDialog(
            title = "Save ${batch.size} processed image(s)",
            initialDir = remember { File(defaultStorageRoot(), "Download").takeIf { it.exists() } ?: defaultStorageRoot() },
            confirmLabel = "Save here",
            onDismiss = {
                pendingBatchFiles = emptyList()
                batch.forEach { runCatching { it.delete() } }
            },
            onSelectFolder = { dir ->
                pendingBatchFiles = emptyList()
                scope.launch {
                    var savedCount = 0
                    var lastSaved: File? = null
                    batch.forEach { src ->
                        DirectSaveHelper.copyFileToLocalDir(context, src, dir, src.name)
                            .onSuccess { saved ->
                                savedCount++
                                lastSaved = saved
                            }
                        runCatching { src.delete() }
                    }
                    if (savedCount > 0) {
                        onFilesChanged(lastSaved)
                    }
                    onShowMessage("Saved $savedCount image(s) to ${DirectSaveHelper.displayFolderName(dir)}")
                }
            }
        )
    }

    activeFilePicker?.let { mode ->
        val title = when (mode) {
            "IMAGES" -> "Pick images"
            "PDF_IMAGES" -> "Pick images for PDF"
            "PDF_FILES" -> "Pick PDF files"
            else -> "Pick audio or video"
        }
        val allowedExts = when (mode) {
            "IMAGES", "PDF_IMAGES" -> setOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")
            "PDF_FILES" -> setOf("pdf")
            else -> setOf("mp4", "mkv", "mov", "webm", "avi", "mp3", "m4a", "wav", "flac", "ogg", "aac", "opus")
        }
        InAppFilePickerDialog(
            title = title,
            allowMultiple = mode != "MEDIA",
            allowedExtensions = allowedExts,
            onDismiss = { activeFilePicker = null },
            onConfirmFiles = { files ->
                activeFilePicker = null
                if (files.isEmpty()) return@InAppFilePickerDialog
                when (mode) {
                    "IMAGES" -> {
                        imgUris = files.map { f -> Uri.fromFile(f) to f.name }
                        scope.launch { exifRows = imageRepo.readExifMetadata(Uri.fromFile(files.first())) }
                    }
                    "PDF_IMAGES" -> pdfImages = files.map { Uri.fromFile(it) }
                    "PDF_FILES" -> pdfFiles = files.map { Uri.fromFile(it) }
                    "MEDIA" -> {
                        val first = files.first()
                        mediaUri = Uri.fromFile(first)
                        mediaName = first.name
                        scope.launch { mediaMetaRows = mediaRepo.inspectMediaMetadata(Uri.fromFile(first)) }
                    }
                }
            }
        )
    }
}
