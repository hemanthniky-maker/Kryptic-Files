package com.example.explorer.viewers

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.explorer.core.ExplorerFormatters
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.DeleteChoiceDialog
import com.example.explorer.utilities.PdfUtilitiesRepository
import com.example.ui.theme.KrypticMonoStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun DocumentViewerScreen(
    uri: Uri,
    title: String,
    mimeType: String,
    docList: List<Triple<Uri, String, String>> = emptyList(),
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onNotify: (String) -> Unit,
    onInfo: ((Uri, String, String) -> Unit)? = null,
    onMoveToTrash: ((Uri, String, String) -> Unit)? = null,
    onDelete: ((Uri, String, String) -> Unit)? = null,
    pdfUtilitiesRepository: PdfUtilitiesRepository? = null,
    onFilesChanged: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val effectiveDocs = remember(docList, uri, title, mimeType) {
        if (docList.isNotEmpty()) docList else listOf(Triple(uri, title, mimeType))
    }
    var activeUri by remember(uri) { mutableStateOf(uri) }
    var activeTitle by remember(uri, title) { mutableStateOf(title) }
    var activeMime by remember(uri, mimeType) { mutableStateOf(mimeType) }
    val activeIdx = remember(effectiveDocs, activeUri) {
        effectiveDocs.indexOfFirst { it.first == activeUri }.coerceAtLeast(0)
    }
    val switchDoc: (Int) -> Unit = { delta ->
        if (effectiveDocs.size > 1) {
            val next = (activeIdx + delta).coerceIn(0, effectiveDocs.lastIndex)
            if (next != activeIdx) {
                val (u, t, m) = effectiveDocs[next]
                activeUri = u
                activeTitle = t
                activeMime = m
            }
        }
    }

    val ext = ExplorerFormatters.extensionOf(activeTitle)
    val isPdf = ext == "pdf" || activeMime == "application/pdf"
    if (isPdf) {
        PdfViewerContent(
            uri = activeUri,
            title = activeTitle,
            docCount = effectiveDocs.size,
            docIndex = activeIdx,
            onSwitchDoc = switchDoc,
            onBack = onBack,
            onShare = onShare,
            onNotify = onNotify,
            onInfo = onInfo?.let { cb -> { cb(activeUri, activeTitle, "application/pdf") } },
            onMoveToTrash = onMoveToTrash?.let { cb -> { cb(activeUri, activeTitle, "application/pdf") } },
            onDelete = onDelete?.let { cb -> { cb(activeUri, activeTitle, "application/pdf") } },
            pdfUtilitiesRepository = pdfUtilitiesRepository,
            onFilesChanged = onFilesChanged
        )
    } else {
        TextCodeViewerEditor(
            uri = activeUri,
            title = activeTitle,
            ext = ext,
            docCount = effectiveDocs.size,
            docIndex = activeIdx,
            onSwitchDoc = switchDoc,
            onBack = onBack,
            onShare = onShare,
            onNotify = onNotify,
            onInfo = onInfo?.let { cb -> { cb(activeUri, activeTitle, activeMime) } },
            onMoveToTrash = onMoveToTrash?.let { cb -> { cb(activeUri, activeTitle, activeMime) } },
            onDelete = onDelete?.let { cb -> { cb(activeUri, activeTitle, activeMime) } }
        )
    }
}

@Composable
private fun PdfViewerContent(
    uri: Uri,
    title: String,
    docCount: Int = 1,
    docIndex: Int = 0,
    onSwitchDoc: (Int) -> Unit = {},
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onNotify: (String) -> Unit,
    onInfo: (() -> Unit)?,
    onMoveToTrash: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    pdfUtilitiesRepository: PdfUtilitiesRepository?,
    onFilesChanged: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pfd by remember(uri) { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember(uri) { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember(uri) { mutableIntStateOf(0) }
    var pageIndex by remember(uri) { mutableIntStateOf(0) }
    var pageBitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    var pageAspect by remember(uri) { mutableFloatStateOf(0.707f) }
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var errorMsg by remember(uri) { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    var isSplitting by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    fun clampOffset(raw: Offset, s: Float): Offset {
        if (s <= 1f || containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
        val maxX = ((s - 1f) * containerSize.width) / 2f
        val maxY = ((s - 1f) * containerSize.height) / 2f
        return Offset(
            raw.x.coerceIn(-maxX, maxX),
            raw.y.coerceIn(-maxY, maxY)
        )
    }

    DisposableEffect(uri) {
        runCatching {
            val descriptor = context.contentResolver.openFileDescriptor(uri, "r")
                ?: error("Cannot open PDF descriptor.")
            val r = PdfRenderer(descriptor)
            pfd = descriptor
            renderer = r
            pageCount = r.pageCount
        }.onFailure { err ->
            errorMsg = err.message ?: "Unable to render PDF."
        }
        onDispose {
            runCatching { renderer?.close() }
            runCatching { pfd?.close() }
        }
    }

    LaunchedEffect(renderer, pageIndex) {
        val r = renderer ?: return@LaunchedEffect
        if (pageCount <= 0) return@LaunchedEffect
        val rendered = withContext(Dispatchers.IO) {
            runCatching {
                val page = r.openPage(pageIndex.coerceIn(0, pageCount - 1))
                val pw = page.width.coerceAtLeast(1)
                val ph = page.height.coerceAtLeast(1)
                val uniformScale = minOf(2.5f, 1800f / pw.toFloat(), 4096f / ph.toFloat())
                val bmpW = (pw * uniformScale).roundToInt().coerceAtLeast(1)
                val bmpH = (ph * uniformScale).roundToInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(android.graphics.Color.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val aspect = pw.toFloat() / ph.toFloat()
                page.close()
                bmp to aspect
            }.getOrNull()
        }
        if (rendered != null) {
            pageBitmap = rendered.first
            pageAspect = rendered.second
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildString {
                    if (pageCount > 0) append("Page ${pageIndex + 1} / $pageCount")
                    if (docCount > 1) {
                        if (isNotEmpty()) append(" · ")
                        append("Doc ${docIndex + 1} / $docCount")
                    }
                }
                if (sub.isNotBlank()) {
                    Text(sub, style = KrypticMonoStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (pdfUtilitiesRepository != null && pageCount > 1) {
                IconButton(onClick = { showSplitDialog = true }) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = "Split PDF", tint = MaterialTheme.colorScheme.primary)
                }
            }
            if (onInfo != null) {
                IconButton(onClick = onInfo) {
                    Icon(Icons.Rounded.Info, contentDescription = "File info", tint = MaterialTheme.colorScheme.onBackground)
                }
            }
            IconButton(onClick = { onShare(uri) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share PDF", tint = MaterialTheme.colorScheme.onBackground)
            }
            if (onMoveToTrash != null || onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete PDF", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF1A1A1D))
                .onSizeChanged { containerSize = it }
                // Double-tap toggles 1x <-> 2.5x zoom cleanly around the tapped area
                .pointerInput(pageIndex) {
                    detectTapGestures(
                        onDoubleTap = { tapOffset ->
                            if (scale > 1.05f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                val target = 2.5f
                                val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                val delta = (center - tapOffset) * (target - 1f) * 0.5f
                                scale = target
                                offset = clampOffset(delta, target)
                            }
                        }
                    )
                }
                // Any-angle pinch zoom + pan + swipe between docs at 1x
                .pointerInput(uri, pageIndex, docCount) {
                    var accumDx = 0f
                    var swiped = false
                    awaitEachGesture {
                        accumDx = 0f
                        swiped = false
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                                val nextOffset = if (nextScale > 1.01f) {
                                    clampOffset(offset + panChange, nextScale)
                                } else {
                                    Offset.Zero
                                }
                                scale = nextScale
                                offset = nextOffset
                                event.changes.forEach { it.consume() }
                            } else if (scale > 1.02f && pressedCount == 1) {
                                val panChange = event.calculatePan()
                                if (panChange != Offset.Zero) {
                                    offset = clampOffset(offset + panChange, scale)
                                    event.changes.forEach { it.consume() }
                                }
                            } else if (pressedCount == 1 && docCount > 1 && !swiped) {
                                val p = event.calculatePan()
                                accumDx += p.x
                                if (kotlin.math.abs(accumDx) > 120f && kotlin.math.abs(p.x) > kotlin.math.abs(p.y)) {
                                    swiped = true
                                    onSwitchDoc(if (accumDx < 0f) 1 else -1)
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
            contentAlignment = Alignment.TopCenter
        ) {
            when {
                errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(errorMsg.orEmpty(), color = MaterialTheme.colorScheme.error)
                }
                pageBitmap == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                else -> {
                    val isTall = pageAspect < 0.68f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState, enabled = scale <= 1.02f)
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalArrangement = if (isTall) Arrangement.Top else Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            bitmap = pageBitmap!!.asImageBitmap(),
                            contentDescription = "PDF page ${pageIndex + 1}",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(pageAspect)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                        )
                    }
                }
            }
        }

        if (pageCount > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (pageIndex > 0) { pageIndex--; scale = 1f; offset = Offset.Zero } },
                    enabled = pageIndex > 0
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous page")
                }
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    style = KrypticMonoStyle,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                IconButton(
                    onClick = { if (pageIndex < pageCount - 1) { pageIndex++; scale = 1f; offset = Offset.Zero } },
                    enabled = pageIndex < pageCount - 1
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next page")
                }
            }
        }
    }

    if (showSplitDialog && pdfUtilitiesRepository != null) {
        var fromText by remember { mutableStateOf("1") }
        var toText by remember { mutableStateOf(pageCount.toString()) }
        AlertDialog(
            onDismissRequest = { if (!isSplitting) showSplitDialog = false },
            title = { Text("Split PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Extract a page range (1 to $pageCount) into a new PDF in the same folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = fromText,
                            onValueChange = { fromText = it.filter(Char::isDigit).take(4) },
                            label = { Text("From") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = toText,
                            onValueChange = { toText = it.filter(Char::isDigit).take(4) },
                            label = { Text("To") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (isSplitting) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.height(18.dp), strokeWidth = 2.dp)
                            Text("Splitting PDF…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSplitting,
                    onClick = {
                        val from = fromText.toIntOrNull()?.coerceIn(1, pageCount) ?: 1
                        val to = toText.toIntOrNull()?.coerceIn(from, pageCount) ?: pageCount
                        isSplitting = true
                        scope.launch {
                            val res = pdfUtilitiesRepository.splitPdf(uri, from, to)
                            res.onSuccess { tmpFile ->
                                val base = title.substringBeforeLast('.').ifBlank { "document" }
                                val targetDir = DirectSaveHelper.resolveTargetDir(context, listOf(uri))
                                val savedRes = DirectSaveHelper.copyFileToLocalDir(
                                    context = context,
                                    sourceFile = tmpFile,
                                    targetDir = targetDir,
                                    desiredName = "${base}_p${from}-${to}.pdf"
                                )
                                tmpFile.delete()
                                showSplitDialog = false
                                savedRes.onSuccess { saved ->
                                    onFilesChanged?.invoke()
                                    onNotify("Saved ${saved.name} to ${DirectSaveHelper.displayFolderName(targetDir)}")
                                }.onFailure { err ->
                                    onNotify(err.message ?: "Save failed")
                                }
                            }.onFailure { err ->
                                onNotify(err.message ?: "Split PDF failed")
                            }
                            isSplitting = false
                        }
                    }
                ) { Text("Save Split PDF") }
            },
            dismissButton = {
                TextButton(enabled = !isSplitting, onClick = { showSplitDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (confirmDelete && (onMoveToTrash != null || onDelete != null)) {
        DeleteChoiceDialog(
            title = "Delete \"$title\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                { confirmDelete = false; cb() }
            },
            onDeletePermanently = onDelete?.let { cb ->
                { confirmDelete = false; cb() }
            }
        )
    }
}

@Composable
private fun TextCodeViewerEditor(
    uri: Uri,
    title: String,
    ext: String,
    docCount: Int = 1,
    docIndex: Int = 0,
    onSwitchDoc: (Int) -> Unit = {},
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onNotify: (String) -> Unit,
    onInfo: (() -> Unit)?,
    onMoveToTrash: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember(uri) { mutableStateOf("") }
    var savedContent by remember(uri) { mutableStateOf("") }
    var isTruncated by remember(uri) { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var editMode by remember { mutableStateOf(false) }
    var fontScale by remember { mutableFloatStateOf(1f) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val hasUnsavedChanges = editMode && !isTruncated && content != savedContent

    fun guardedAction(action: () -> Unit) {
        if (hasUnsavedChanges) pendingDiscardAction = action else action()
    }

    BackHandler(enabled = hasUnsavedChanges) {
        pendingDiscardAction = onBack
    }

    LaunchedEffect(uri) {
        isLoading = true
        editMode = false
        val maxChars = 500_000
        val (loaded, truncated) = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    val sb = StringBuilder()
                    val buf = CharArray(8192)
                    var hitLimit = false
                    while (sb.length < maxChars) {
                        val toRead = minOf(buf.size, maxChars - sb.length)
                        val r = reader.read(buf, 0, toRead)
                        if (r <= 0) break
                        sb.append(buf, 0, r)
                    }
                    if (sb.length >= maxChars && reader.read() != -1) {
                        hitLimit = true
                    }
                    sb.toString() to hitLimit
                } ?: ("" to false)
            }.getOrDefault("Unable to read file text." to false)
        }
        content = loaded
        savedContent = loaded
        isTruncated = truncated
        isLoading = false
    }

    val highlighted = remember(content, ext) {
        highlightSyntax(content, ext)
    }

    val effectiveFontSp = (12f * fontScale).coerceIn(9f, 30f).sp
    val effectiveLineSp = (19f * fontScale).coerceIn(14f, 44f).sp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { guardedAction(onBack) }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = buildString {
                        append(ext.uppercase().ifBlank { "TXT" })
                        if (kotlin.math.abs(fontScale - 1f) > 0.05f) append(" · ${(fontScale * 100).roundToInt()}%")
                        if (docCount > 1) append(" · ${docIndex + 1}/$docCount")
                    },
                    style = KrypticMonoStyle.copy(fontSize = 9.sp),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (onInfo != null) {
                IconButton(onClick = onInfo) {
                    Icon(Icons.Rounded.Info, contentDescription = "File info", tint = MaterialTheme.colorScheme.onBackground)
                }
            }
            if (!isTruncated) {
                IconButton(onClick = {
                    if (editMode && hasUnsavedChanges) {
                        pendingDiscardAction = { editMode = false }
                    } else {
                        editMode = !editMode
                    }
                }) {
                    Icon(
                        if (editMode) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                        contentDescription = "Toggle edit",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            if (editMode && !isTruncated) {
                IconButton(onClick = {
                    scope.launch {
                        val snapshot = content
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                    out.write(snapshot.toByteArray(Charsets.UTF_8))
                                    out.flush()
                                } ?: error("Read-only file.")
                            }
                        }
                        if (saved.isSuccess) {
                            savedContent = snapshot
                            onNotify("Saved")
                        } else {
                            onNotify(saved.exceptionOrNull()?.message ?: "Save failed")
                        }
                    }
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save file", tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = { onShare(uri) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onBackground)
            }
            if (onMoveToTrash != null || onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        if (isTruncated) {
            Text(
                text = "File exceeds 500 KB — opened read-only to prevent truncating tail data.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else if (editMode) {
            BasicTextField(
                value = content,
                onValueChange = { content = it },
                textStyle = KrypticMonoStyle.copy(
                    fontSize = effectiveFontSp,
                    lineHeight = effectiveLineSp,
                    color = MaterialTheme.colorScheme.onBackground
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    // Double-tap toggles 1x <-> 1.6x text size
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                fontScale = if (fontScale > 1.2f) 1f else 1.6f
                            }
                        )
                    }
                    // Any-angle pinch zoom scales text smoothly; swipe switches docs when not zoomed
                    .pointerInput(uri, docCount) {
                        var accumDx = 0f
                        var swiped = false
                        awaitEachGesture {
                            accumDx = 0f
                            swiped = false
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val count = event.changes.count { it.pressed }
                                if (count >= 2) {
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f) {
                                        fontScale = (fontScale * zoom).coerceIn(0.75f, 2.5f)
                                        event.changes.forEach { it.consume() }
                                    }
                                } else if (count == 1 && docCount > 1 && fontScale <= 1.05f && !swiped) {
                                    val p = event.calculatePan()
                                    accumDx += p.x
                                    if (kotlin.math.abs(accumDx) > 140f && kotlin.math.abs(p.x) > kotlin.math.abs(p.y) * 1.4f) {
                                        swiped = true
                                        guardedAction { onSwitchDoc(if (accumDx < 0f) 1 else -1) }
                                        event.changes.forEach { it.consume() }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = highlighted,
                    style = KrypticMonoStyle.copy(fontSize = effectiveFontSp, lineHeight = effectiveLineSp)
                )
            }
        }
    }

    pendingDiscardAction?.let { proceed ->
        AlertDialog(
            onDismissRequest = { pendingDiscardAction = null },
            title = { Text("Save changes to $title?") },
            text = { Text("You have unsaved text edits.") },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDiscardAction = null
                        scope.launch {
                            val snapshot = content
                            val saved = withContext(Dispatchers.IO) {
                                runCatching {
                                    context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                        out.write(snapshot.toByteArray(Charsets.UTF_8))
                                        out.flush()
                                    } ?: error("Read-only file.")
                                }
                            }
                            if (saved.isSuccess) {
                                savedContent = snapshot
                                onNotify("Saved")
                                proceed()
                            } else {
                                onNotify(saved.exceptionOrNull()?.message ?: "Save failed")
                            }
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { pendingDiscardAction = null }) { Text("Cancel") }
                    TextButton(
                        onClick = {
                            pendingDiscardAction = null
                            content = savedContent
                            proceed()
                        }
                    ) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                }
            }
        )
    }

    if (confirmDelete && (onMoveToTrash != null || onDelete != null)) {
        DeleteChoiceDialog(
            title = "Delete \"$title\"?",
            onDismiss = { confirmDelete = false },
            onMoveToTrash = onMoveToTrash?.let { cb ->
                { confirmDelete = false; cb() }
            },
            onDeletePermanently = onDelete?.let { cb ->
                { confirmDelete = false; cb() }
            }
        )
    }
}

private fun highlightSyntax(text: String, ext: String): AnnotatedString {
    val amber = Color(0xFFFDA811)
    val teal = Color(0xFF56D4C2)
    val coral = Color(0xFFFF8F7A)
    val muted = Color(0xFF8A857C)
    val base = Color(0xFFF5F1EB)

    return buildAnnotatedString {
        append(text)
        addStyle(SpanStyle(color = base), 0, text.length)
        when (ext) {
            "json" -> {
                Regex(""""[^"\\]*(?:\\.[^"\\]*)*"\s*:""").findAll(text).forEach {
                    addStyle(SpanStyle(color = amber), it.range.first, it.range.last + 1)
                }
                Regex(""":\s*"[^"\\]*(?:\\.[^"\\]*)*"""").findAll(text).forEach {
                    addStyle(SpanStyle(color = teal), it.range.first + 1, it.range.last + 1)
                }
                Regex("""\b(true|false|null)\b""").findAll(text).forEach {
                    addStyle(SpanStyle(color = coral), it.range.first, it.range.last + 1)
                }
            }
            "xml", "html", "htm" -> {
                Regex("""</?[A-Za-z0-9:_-]+""").findAll(text).forEach {
                    addStyle(SpanStyle(color = amber), it.range.first, it.range.last + 1)
                }
                Regex(""""[^"]*"""").findAll(text).forEach {
                    addStyle(SpanStyle(color = teal), it.range.first, it.range.last + 1)
                }
                Regex("""<!--[\s\S]*?-->""").findAll(text).forEach {
                    addStyle(SpanStyle(color = muted), it.range.first, it.range.last + 1)
                }
            }
            "md" -> {
                Regex("""(?m)^#{1,6}.*$""").findAll(text).forEach {
                    addStyle(SpanStyle(color = amber), it.range.first, it.range.last + 1)
                }
                Regex("""`[^`]+`""").findAll(text).forEach {
                    addStyle(SpanStyle(color = teal), it.range.first, it.range.last + 1)
                }
            }
            else -> {
                Regex("""\b(fun|val|var|class|object|if|else|return|for|while|def|import|package|const|let|function)\b""").findAll(text).forEach {
                    addStyle(SpanStyle(color = amber), it.range.first, it.range.last + 1)
                }
                Regex("""//.*$""").findAll(text).forEach {
                    addStyle(SpanStyle(color = muted), it.range.first, it.range.last + 1)
                }
            }
        }
    }
}
