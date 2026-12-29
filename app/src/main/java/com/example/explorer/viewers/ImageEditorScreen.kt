package com.example.explorer.viewers

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.exifinterface.media.ExifInterface
import com.example.explorer.storage.DirectSaveHelper
import com.example.explorer.ui.InAppFolderPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditorTool(val label: String) {
    FRAMING("Framing"),
    ADJUST("Adjust"),
    FILTER("Filters"),
    DOODLE("Doodle"),
    TEXT("Text"),
    MOSAIC("Mosaic"),
    BORDERS("Borders")
}

private enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Original", null),
    SQUARE("1:1", 1f),
    PORTRAIT_4_5("4:5", 4f / 5f),
    LANDSCAPE_4_3("4:3", 4f / 3f),
    LANDSCAPE_16_9("16:9", 16f / 9f),
    PORTRAIT_9_16("9:16", 9f / 16f)
}

private enum class PhotoFilterPreset(
    val label: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val warmth: Float
) {
    ORIGINAL("Original", 0f, 1f, 1f, 0f),
    VIVID("Vivid", 0.04f, 1.18f, 1.38f, 0.04f),
    WARM("Warm", 0.05f, 1.06f, 1.12f, 0.28f),
    COOL("Cool", 0.02f, 1.06f, 0.96f, -0.28f),
    BW("B&W", 0.0f, 1.15f, 0f, 0f),
    NOIR("Noir", -0.06f, 1.42f, 0f, 0f),
    FADE("Fade", 0.12f, 0.85f, 0.82f, 0.08f)
}

private data class DoodleStroke(
    val points: List<Offset>, // normalized 0..1 relative to displayed image
    val color: Int,
    val widthFraction: Float,
    val isMosaic: Boolean = false
)

private data class TextOverlayItem(
    val text: String,
    val x: Float, // normalized 0..1
    val y: Float,
    val color: Int,
    val sizeFraction: Float
)

private data class PhotoEditState(
    val rotationDeg: Int = 0,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val aspect: CropAspect = CropAspect.FREE,
    val brightness: Float = 0f, // -0.5..0.5
    val contrast: Float = 1f,   // 0.5..1.8
    val saturation: Float = 1f, // 0..2
    val warmth: Float = 0f,     // -0.5..0.5
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val borderWidthFraction: Float = 0f, // 0..0.08
    val borderColor: Int = android.graphics.Color.WHITE,
    val strokes: List<DoodleStroke> = emptyList(),
    val texts: List<TextOverlayItem> = emptyList()
)

private val editorSwatches = listOf(
    Color.White,
    Color(0xFF141416),
    Color(0xFFFDA811),
    Color(0xFFFF5A5F),
    Color(0xFF56D4C2),
    Color(0xFF6EA8FE),
    Color(0xFFC490FF)
)

@Composable
fun ImageEditorScreen(
    uri: Uri,
    title: String,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
    onSavedFile: ((File) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var activeTool by remember { mutableStateOf(EditorTool.FRAMING) }
    var editState by remember { mutableStateOf(PhotoEditState()) }
    var lastSavedState by remember { mutableStateOf(PhotoEditState()) }
    var sliderDragStartState by remember { mutableStateOf<PhotoEditState?>(null) }
    val undoStack = remember { mutableStateListOf<PhotoEditState>() }
    val redoStack = remember { mutableStateListOf<PhotoEditState>() }
    var showOriginalCompare by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    var resolutionLabel by remember { mutableStateOf("Original") }
    var resolutionMaxPx by remember { mutableIntStateOf(0) }
    var resMenuOpen by remember { mutableStateOf(false) }

    var brushColor by remember { mutableStateOf(Color(0xFFFDA811)) }
    var brushSize by remember { mutableFloatStateOf(0.012f) }
    var liveStrokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }

    var showTextDialog by remember { mutableStateOf(false) }
    var pendingText by remember { mutableStateOf("") }
    var adjustSubTab by remember { mutableIntStateOf(0) } // 0=Bright, 1=Contrast, 2=Sat, 3=Warmth
    var showFolderPicker by remember { mutableStateOf(false) }
    val defaultSaveDir = remember(uri) {
        val resolved = DirectSaveHelper.resolveTargetDir(context, uri)
        if (resolved.exists() && resolved.isDirectory && resolved.canWrite()) resolved
        else File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Kryptic Edits"
        ).apply { mkdirs() }
    }

    val hasUnsavedChanges = editState != lastSavedState

    BackHandler(enabled = !isSaving) {
        if (hasUnsavedChanges) showDiscardDialog = true else onBack()
    }

    fun performSave(targetDir: File) {
        if (isSaving) return
        isSaving = true
        val snapshotToSave = editState
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fullSrc = decodeEditableBitmap(
                        context.contentResolver,
                        uri,
                        maxSide = if (resolutionMaxPx > 0) resolutionMaxPx else 8192
                    )
                    val rendered = renderEditedBitmap(fullSrc, snapshotToSave, maxOutputSide = resolutionMaxPx)
                    targetDir.mkdirs()
                    val srcExt = title.substringAfterLast('.', "").lowercase()
                    val usePng = srcExt == "png" || (rendered.hasAlpha() && srcExt != "webp")
                    val useWebp = srcExt == "webp"
                    val outExt = when {
                        usePng -> "png"
                        useWebp -> "webp"
                        else -> "jpg"
                    }
                    val outMime = when (outExt) {
                        "png" -> "image/png"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val baseName = title.substringBeforeLast('.').ifBlank { "photo" }
                    val outFile = DirectSaveHelper.uniqueFile(targetDir, "${baseName}_edit.$outExt")
                    FileOutputStream(outFile).use { out ->
                        val fmt = when (outExt) {
                            "png" -> Bitmap.CompressFormat.PNG
                            "webp" -> if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                Bitmap.CompressFormat.WEBP_LOSSY
                            } else {
                                @Suppress("DEPRECATION")
                                Bitmap.CompressFormat.WEBP
                            }
                            else -> Bitmap.CompressFormat.JPEG
                        }
                        rendered.compress(fmt, 92, out)
                    }
                    if (outExt == "jpg") {
                        copyEditorExif(context.contentResolver, uri, outFile)
                    }
                    android.media.MediaScannerConnection.scanFile(
                        context,
                        arrayOf(outFile.absolutePath),
                        arrayOf(outMime),
                        null
                    )
                    outFile
                }
            }
            isSaving = false
            result.onSuccess { outFile ->
                lastSavedState = snapshotToSave
                onSavedFile?.invoke(outFile)
                val folderName = DirectSaveHelper.displayFolderName(targetDir)
                onSaved("Saved ${outFile.name} to $folderName")
            }.onFailure { err ->
                onSaved(err.message ?: "Save failed.")
            }
        }
    }

    fun commit(next: PhotoEditState) {
        if (next == editState) return
        undoStack.add(editState)
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
        editState = next
    }

    LaunchedEffect(uri) {
        withContext(Dispatchers.IO) {
            runCatching {
                decodeEditableBitmap(context.contentResolver, uri, maxSide = 1600)
            }.onSuccess { bmp ->
                sourceBitmap = bmp
            }.onFailure { err ->
                loadError = err.message ?: "Unable to load image."
            }
        }
    }

    // Recompute preview bitmap on edits (fast on background thread)
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(sourceBitmap, editState) {
        val src = sourceBitmap ?: return@LaunchedEffect
        previewBitmap = withContext(Dispatchers.Default) {
            renderEditedBitmap(src, editState, maxOutputSide = 1400)
        }
    }

    val hasChanges = undoStack.isNotEmpty() || editState != PhotoEditState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top bar matching reference (X, Resolution dropdown, Save)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (hasUnsavedChanges) showDiscardDialog = true else onBack()
                },
                modifier = Modifier.testTag("image_editor_close")
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close editor", tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.weight(1f))
            Box {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF1F1F24),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { resMenuOpen = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = resolutionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Output resolution",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                DropdownMenu(expanded = resMenuOpen, onDismissRequest = { resMenuOpen = false }) {
                    listOf(
                        "Original" to 0,
                        "High (2048px)" to 2048,
                        "Medium (1440px)" to 1440,
                        "Compact (1080px)" to 1080
                    ).forEach { (label, maxPx) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                resolutionLabel = label.substringBefore(" ")
                                resolutionMaxPx = maxPx
                                resMenuOpen = false
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { if (!isSaving) showFolderPicker = true },
                enabled = hasChanges && !isSaving && sourceBitmap != null,
                modifier = Modifier.testTag("image_editor_save_folder")
            ) {
                Icon(
                    Icons.Rounded.FolderOpen,
                    contentDescription = "Save to another folder",
                    tint = if (hasChanges && !isSaving && sourceBitmap != null) Color.White else Color.White.copy(alpha = 0.35f)
                )
            }
            Button(
                onClick = {
                    if (!isSaving) performSave(defaultSaveDir)
                },
                enabled = hasChanges && !isSaving && sourceBitmap != null,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = Color(0xFF232328),
                    disabledContentColor = Color.White.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("image_editor_save")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                } else {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Main photo preview canvas
        var canvasSize by remember { mutableStateOf(IntSize.Zero) }
        val activeBmp = if (showOriginalCompare) sourceBitmap else (previewBitmap ?: sourceBitmap)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color.Black)
                .onSizeChanged { canvasSize = it }
                .pointerInput(activeTool, brushColor, brushSize, editState) {
                    if (activeTool == EditorTool.DOODLE || activeTool == EditorTool.MOSAIC) {
                        detectDragGestures(
                            onDragStart = { start ->
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                liveStrokePoints = listOf(Offset(start.x / w, start.y / h))
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                liveStrokePoints = liveStrokePoints + Offset(
                                    (change.position.x / w).coerceIn(0f, 1f),
                                    (change.position.y / h).coerceIn(0f, 1f)
                                )
                            },
                            onDragEnd = {
                                if (liveStrokePoints.size >= 2) {
                                    val newStroke = DoodleStroke(
                                        points = liveStrokePoints,
                                        color = brushColor.toArgb(),
                                        widthFraction = if (activeTool == EditorTool.MOSAIC) brushSize * 2.2f else brushSize,
                                        isMosaic = activeTool == EditorTool.MOSAIC
                                    )
                                    commit(editState.copy(strokes = editState.strokes + newStroke))
                                }
                                liveStrokePoints = emptyList()
                            },
                            onDragCancel = { liveStrokePoints = emptyList() }
                        )
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                loadError != null -> Text(loadError.orEmpty(), color = MaterialTheme.colorScheme.error)
                activeBmp == null -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                else -> {
                    Image(
                        bitmap = activeBmp.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (liveStrokePoints.size >= 2 && canvasSize.width > 0 && canvasSize.height > 0) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val composePath = androidx.compose.ui.graphics.Path()
                            liveStrokePoints.forEachIndexed { idx, p ->
                                val px = p.x * size.width
                                val py = p.y * size.height
                                if (idx == 0) composePath.moveTo(px, py) else composePath.lineTo(px, py)
                            }
                            drawPath(
                                path = composePath,
                                color = if (activeTool == EditorTool.MOSAIC) Color.White.copy(alpha = 0.55f) else brushColor,
                                style = Stroke(
                                    width = (if (activeTool == EditorTool.MOSAIC) brushSize * 2.2f else brushSize) * min(size.width, size.height),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                }
            }
        }

        // Undo / Redo / Compare row matching reference
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0B0B0D))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (undoStack.isNotEmpty()) {
                        redoStack.add(editState)
                        editState = undoStack.removeAt(undoStack.lastIndex)
                    }
                },
                enabled = undoStack.isNotEmpty()
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Undo",
                    tint = if (undoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f)
                )
            }
            IconButton(
                onClick = {
                    if (redoStack.isNotEmpty()) {
                        undoStack.add(editState)
                        editState = redoStack.removeAt(redoStack.lastIndex)
                    }
                },
                enabled = redoStack.isNotEmpty()
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Redo",
                    tint = if (redoStack.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f)
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = { showOriginalCompare = !showOriginalCompare },
                enabled = hasChanges
            ) {
                Icon(
                    Icons.Rounded.Compare,
                    contentDescription = "Compare original",
                    tint = when {
                        showOriginalCompare -> MaterialTheme.colorScheme.primary
                        hasChanges -> Color.White
                        else -> Color.White.copy(alpha = 0.3f)
                    }
                )
            }
        }

        // Active tool parameter strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF101013))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            when (activeTool) {
                EditorTool.FRAMING -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = false,
                            onClick = { commit(editState.copy(rotationDeg = (editState.rotationDeg + 90) % 360)) },
                            leadingIcon = { Icon(Icons.Rounded.Rotate90DegreesCw, null, Modifier.size(16.dp)) },
                            label = { Text("Rotate") }
                        )
                        FilterChip(
                            selected = editState.flipH,
                            onClick = { commit(editState.copy(flipH = !editState.flipH)) },
                            leadingIcon = { Icon(Icons.Rounded.Flip, null, Modifier.size(16.dp)) },
                            label = { Text("Flip H") }
                        )
                        CropAspect.entries.forEach { aspect ->
                            FilterChip(
                                selected = editState.aspect == aspect,
                                onClick = { commit(editState.copy(aspect = aspect)) },
                                label = { Text(aspect.label) }
                            )
                        }
                    }
                }

                EditorTool.ADJUST -> {
                    val labels = listOf("Brightness", "Contrast", "Saturation", "Warmth")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        labels.forEachIndexed { idx, lbl ->
                            FilterChip(
                                selected = adjustSubTab == idx,
                                onClick = { adjustSubTab = idx },
                                label = { Text(lbl) }
                            )
                        }
                    }
                    fun finishSliderDrag() {
                        sliderDragStartState?.let { prev ->
                            if (prev != editState) {
                                undoStack.add(prev)
                                if (undoStack.size > 30) undoStack.removeAt(0)
                                redoStack.clear()
                            }
                        }
                        sliderDragStartState = null
                    }
                    when (adjustSubTab) {
                        0 -> Slider(
                            value = editState.brightness,
                            onValueChange = {
                                if (sliderDragStartState == null) sliderDragStartState = editState
                                editState = editState.copy(brightness = it)
                            },
                            onValueChangeFinished = { finishSliderDrag() },
                            valueRange = -0.4f..0.4f
                        )
                        1 -> Slider(
                            value = editState.contrast,
                            onValueChange = {
                                if (sliderDragStartState == null) sliderDragStartState = editState
                                editState = editState.copy(contrast = it)
                            },
                            onValueChangeFinished = { finishSliderDrag() },
                            valueRange = 0.6f..1.8f
                        )
                        2 -> Slider(
                            value = editState.saturation,
                            onValueChange = {
                                if (sliderDragStartState == null) sliderDragStartState = editState
                                editState = editState.copy(saturation = it)
                            },
                            onValueChangeFinished = { finishSliderDrag() },
                            valueRange = 0f..2f
                        )
                        else -> Slider(
                            value = editState.warmth,
                            onValueChange = {
                                if (sliderDragStartState == null) sliderDragStartState = editState
                                editState = editState.copy(warmth = it)
                            },
                            onValueChangeFinished = { finishSliderDrag() },
                            valueRange = -0.45f..0.45f
                        )
                    }
                }

                EditorTool.FILTER -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhotoFilterPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = editState.filterPreset == preset,
                                onClick = {
                                    commit(
                                        editState.copy(
                                            filterPreset = preset,
                                            brightness = preset.brightness,
                                            contrast = preset.contrast,
                                            saturation = preset.saturation,
                                            warmth = preset.warmth
                                        )
                                    )
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }
                }

                EditorTool.DOODLE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        editorSwatches.forEach { swatch ->
                            val selected = brushColor == swatch
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (selected) 2.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable { brushColor = swatch }
                            )
                        }
                    }
                    Slider(
                        value = brushSize,
                        onValueChange = { brushSize = it },
                        valueRange = 0.005f..0.03f
                    )
                }

                EditorTool.MOSAIC -> {
                    Text(
                        text = "Drag across image to blur/pixelate details",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = brushSize,
                        onValueChange = { brushSize = it },
                        valueRange = 0.01f..0.045f
                    )
                }

                EditorTool.TEXT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { pendingText = ""; showTextDialog = true },
                            shape = CircleShape
                        ) {
                            Text("Add text")
                        }
                        editorSwatches.take(5).forEach { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (brushColor == swatch) 2.dp else 1.dp,
                                        color = if (brushColor == swatch) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable { brushColor = swatch }
                            )
                        }
                    }
                }

                EditorTool.BORDERS -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        editorSwatches.take(6).forEach { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (editState.borderColor == swatch.toArgb()) 2.dp else 1.dp,
                                        color = if (editState.borderColor == swatch.toArgb()) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                                    .clickable { commit(editState.copy(borderColor = swatch.toArgb())) }
                            )
                        }
                    }
                    Slider(
                        value = editState.borderWidthFraction,
                        onValueChange = {
                            if (sliderDragStartState == null) sliderDragStartState = editState
                            editState = editState.copy(borderWidthFraction = it)
                        },
                        onValueChangeFinished = {
                            sliderDragStartState?.let { prev ->
                                if (prev != editState) {
                                    undoStack.add(prev)
                                    if (undoStack.size > 30) undoStack.removeAt(0)
                                    redoStack.clear()
                                }
                            }
                            sliderDragStartState = null
                        },
                        valueRange = 0f..0.08f
                    )
                }
            }
        }

        // Bottom tool icon strip matching reference screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0A0C))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorTool.entries.forEach { tool ->
                val active = activeTool == tool
                val icon = when (tool) {
                    EditorTool.FRAMING -> Icons.Rounded.Crop
                    EditorTool.ADJUST -> Icons.Rounded.Tune
                    EditorTool.FILTER -> Icons.Rounded.AutoAwesome
                    EditorTool.DOODLE -> Icons.Rounded.Draw
                    EditorTool.TEXT -> Icons.Rounded.TextFields
                    EditorTool.MOSAIC -> Icons.Rounded.GridOn
                    EditorTool.BORDERS -> Icons.Rounded.BorderAll
                }
                Column(
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { activeTool = tool }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tool.label,
                        tint = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }

    if (showFolderPicker) {
        InAppFolderPickerDialog(
            title = "Save edited image",
            initialDir = defaultSaveDir,
            confirmLabel = "Save here",
            onDismiss = { showFolderPicker = false },
            onSelectFolder = { chosenDir ->
                showFolderPicker = false
                performSave(chosenDir)
            }
        )
    }

    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add text") },
            text = {
                OutlinedTextField(
                    value = pendingText,
                    onValueChange = { pendingText = it },
                    singleLine = true,
                    placeholder = { Text("Enter caption") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = pendingText.isNotBlank(),
                    onClick = {
                        val t = pendingText.trim()
                        showTextDialog = false
                        val y = (0.5f + editState.texts.size * 0.08f).coerceAtMost(0.88f)
                        commit(
                            editState.copy(
                                texts = editState.texts + TextOverlayItem(
                                    text = t,
                                    x = 0.5f,
                                    y = y,
                                    color = brushColor.toArgb(),
                                    sizeFraction = 0.065f
                                )
                            )
                        )
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard unsaved edits?") },
            text = { Text("Your image changes haven't been saved yet.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBack()
                    }
                ) { Text("Discard", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") }
                    Button(
                        onClick = {
                            showDiscardDialog = false
                            performSave(defaultSaveDir)
                        }
                    ) { Text("Save copy") }
                }
            }
        )
    }
}

private fun copyEditorExif(resolver: ContentResolver, sourceUri: Uri, destFile: File) {
    runCatching {
        val tags = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF
        )
        val srcValues = resolver.openInputStream(sourceUri)?.use { inp ->
            val srcExif = ExifInterface(inp)
            tags.mapNotNull { t -> srcExif.getAttribute(t)?.let { t to it } }
        }.orEmpty()
        if (srcValues.isNotEmpty()) {
            val dstExif = ExifInterface(destFile.absolutePath)
            srcValues.forEach { (tag, valStr) -> dstExif.setAttribute(tag, valStr) }
            dstExif.saveAttributes()
        }
    }
}

private fun decodeEditableBitmap(
    resolver: ContentResolver,
    uri: Uri,
    maxSide: Int
): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val longest = max(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
    var sample = 1
    while (longest / sample > maxSide) sample *= 2

    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        ?: error("Unable to decode image.")

    val exifRot = runCatching {
        resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    }.getOrDefault(0f)

    return if (exifRot != 0f) {
        val m = Matrix().apply { postRotate(exifRot) }
        Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, m, true)
    } else decoded
}

private fun renderEditedBitmap(
    src: Bitmap,
    state: PhotoEditState,
    maxOutputSide: Int
): Bitmap {
    // 1. Rotate / flip
    val transform = Matrix().apply {
        if (state.rotationDeg != 0) postRotate(state.rotationDeg.toFloat())
        postScale(if (state.flipH) -1f else 1f, if (state.flipV) -1f else 1f)
    }
    val oriented = if (state.rotationDeg != 0 || state.flipH || state.flipV) {
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, transform, true)
    } else src

    // 2. Center crop to target aspect ratio
    val ratio = state.aspect.ratio
    val cropped = if (ratio != null) {
        val curRatio = oriented.width.toFloat() / oriented.height.toFloat()
        val cropW: Int
        val cropH: Int
        if (curRatio > ratio) {
            cropH = oriented.height
            cropW = (cropH * ratio).roundToInt().coerceIn(1, oriented.width)
        } else {
            cropW = oriented.width
            cropH = (cropW / ratio).roundToInt().coerceIn(1, oriented.height)
        }
        val left = (oriented.width - cropW) / 2
        val top = (oriented.height - cropH) / 2
        Bitmap.createBitmap(oriented, left, top, cropW, cropH)
    } else oriented

    // 3. Resize if needed
    val targetW: Int
    val targetH: Int
    val longest = max(cropped.width, cropped.height)
    if (maxOutputSide > 0 && longest > maxOutputSide) {
        val s = maxOutputSide.toFloat() / longest.toFloat()
        targetW = (cropped.width * s).roundToInt().coerceAtLeast(1)
        targetH = (cropped.height * s).roundToInt().coerceAtLeast(1)
    } else {
        targetW = cropped.width
        targetH = cropped.height
    }

    val borderPx = (min(targetW, targetH) * state.borderWidthFraction).roundToInt()
    val out = Bitmap.createBitmap(targetW + borderPx * 2, targetH + borderPx * 2, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    if (borderPx > 0) {
        canvas.drawColor(state.borderColor)
    }

    // 4. ColorMatrix adjust
    val cm = ColorMatrix()
    cm.setSaturation(state.saturation)
    val c = state.contrast
    val t = (-0.5f * c + 0.5f) * 255f + state.brightness * 255f
    val warmR = (state.warmth * 38f)
    val warmB = (-state.warmth * 38f)
    val adjustMatrix = ColorMatrix(
        floatArrayOf(
            c, 0f, 0f, 0f, t + warmR,
            0f, c, 0f, 0f, t,
            0f, 0f, c, 0f, t + warmB,
            0f, 0f, 0f, 1f, 0f
        )
    )
    cm.postConcat(adjustMatrix)

    val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(cm)
    }
    val imgRect = RectF(
        borderPx.toFloat(),
        borderPx.toFloat(),
        (borderPx + targetW).toFloat(),
        (borderPx + targetH).toFloat()
    )
    canvas.drawBitmap(cropped, null, imgRect, imgPaint)

    // 5. Mosaic & doodle strokes
    val baseDim = min(targetW, targetH).toFloat()
    state.strokes.forEach { stroke ->
        if (stroke.isMosaic) {
            val block = (baseDim * 0.032f).roundToInt().coerceAtLeast(8)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            stroke.points.forEach { p ->
                val cx = (borderPx + p.x * targetW).roundToInt()
                val cy = (borderPx + p.y * targetH).roundToInt()
                val sampleX = (cx - borderPx).coerceIn(0, out.width - 1)
                val sampleY = (cy - borderPx).coerceIn(0, out.height - 1)
                val color = out.getPixel(sampleX.coerceIn(0, out.width - 1), sampleY.coerceIn(0, out.height - 1))
                paint.color = color
                val half = block / 2
                canvas.drawRect(
                    Rect(cx - half, cy - half, cx + half, cy + half),
                    paint
                )
            }
        } else {
            val path = Path()
            stroke.points.forEachIndexed { i, p ->
                val px = borderPx + p.x * targetW
                val py = borderPx + p.y * targetH
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = stroke.color
                style = Paint.Style.STROKE
                strokeWidth = stroke.widthFraction * baseDim
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, p)
        }
    }

    // 6. Text overlays
    state.texts.forEach { item ->
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = item.color
            textSize = baseDim * item.sizeFraction
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(6f, 0f, 2f, android.graphics.Color.argb(170, 0, 0, 0))
        }
        canvas.drawText(
            item.text,
            borderPx + item.x * targetW,
            borderPx + item.y * targetH,
            p
        )
    }

    return out
}
