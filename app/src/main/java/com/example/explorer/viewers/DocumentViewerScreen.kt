package com.example.explorer.viewers

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.explorer.core.ExplorerFormatters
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
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onNotify: (String) -> Unit,
    onInfo: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null
) {
    BackHandler(onBack = onBack)
    val ext = ExplorerFormatters.extensionOf(title)
    val isPdf = ext == "pdf" || mimeType == "application/pdf"
    if (isPdf) {
        PdfViewerContent(
            uri = uri,
            title = title,
            onBack = onBack,
            onShare = onShare,
            onInfo = onInfo,
            onDelete = onDelete
        )
    } else {
        TextCodeViewerEditor(
            uri = uri,
            title = title,
            ext = ext,
            onBack = onBack,
            onShare = onShare,
            onNotify = onNotify,
            onInfo = onInfo,
            onDelete = onDelete
        )
    }
}

@Composable
private fun PdfViewerContent(
    uri: Uri,
    title: String,
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onInfo: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    var pfd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var renderer by remember { mutableStateOf<PdfRenderer?>(null) }
    var pageCount by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageAspect by remember { mutableFloatStateOf(0.707f) }
    var scale by remember { mutableFloatStateOf(1f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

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
                // Uniform scale factor preserves exact aspect ratio (never squashes tall PDFs!)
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

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (pageCount > 0) {
                    Text("Page ${pageIndex + 1} / $pageCount", style = KrypticMonoStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            if (onDelete != null) {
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
                .pointerInput(pageIndex) {
                    detectTransformGestures { _, _, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 4f)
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
                    // Always fit to full width and scroll vertically so tall PDFs stay crisp and never squash!
                    val isTall = pageAspect < 0.68f
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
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
                IconButton(onClick = { if (pageIndex > 0) { pageIndex--; scale = 1f } }, enabled = pageIndex > 0) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Previous page")
                }
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    style = KrypticMonoStyle,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                IconButton(onClick = { if (pageIndex < pageCount - 1) { pageIndex++; scale = 1f } }, enabled = pageIndex < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Next page")
                }
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete file?") },
            text = { Text("\"$title\" will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun TextCodeViewerEditor(
    uri: Uri,
    title: String,
    ext: String,
    onBack: () -> Unit,
    onShare: (Uri) -> Unit,
    onNotify: (String) -> Unit,
    onInfo: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var content by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var editMode by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(uri) {
        isLoading = true
        content = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
                    reader.readText().take(500_000)
                }.orEmpty()
            }.getOrDefault("Unable to read file text.")
        }
        isLoading = false
    }

    val highlighted = remember(content, ext) {
        highlightSyntax(content, ext)
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(ext.uppercase().ifBlank { "TXT" }, style = KrypticMonoStyle.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.primary)
            }
            if (onInfo != null) {
                IconButton(onClick = onInfo) {
                    Icon(Icons.Rounded.Info, contentDescription = "File info", tint = MaterialTheme.colorScheme.onBackground)
                }
            }
            IconButton(onClick = { editMode = !editMode }) {
                Icon(
                    if (editMode) Icons.Rounded.Visibility else Icons.Rounded.Edit,
                    contentDescription = "Toggle edit",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            if (editMode) {
                IconButton(onClick = {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            runCatching {
                                context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                                    out.write(content.toByteArray(Charsets.UTF_8))
                                } ?: error("Read-only file.")
                            }
                        }
                        if (saved.isSuccess) onNotify("Saved") else onNotify(saved.exceptionOrNull()?.message ?: "Save failed")
                    }
                }) {
                    Icon(Icons.Rounded.Save, contentDescription = "Save file", tint = MaterialTheme.colorScheme.primary)
                }
            }
            IconButton(onClick = { onShare(uri) }) {
                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onBackground)
            }
            if (onDelete != null) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete file", tint = MaterialTheme.colorScheme.error)
                }
            }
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
                    fontSize = 12.sp,
                    lineHeight = 19.sp,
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
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = highlighted,
                    style = KrypticMonoStyle.copy(fontSize = 12.sp, lineHeight = 19.sp)
                )
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete file?") },
            text = { Text("\"$title\" will be permanently removed.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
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
