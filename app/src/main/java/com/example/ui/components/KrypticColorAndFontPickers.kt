package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EditorFontCategory
import com.example.model.EditorFonts
import com.example.ui.theme.KrypticMonoStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Full-spectrum HSV color picker with quick presets, 2D Saturation/Value square,
 * rainbow Hue bar, optional Opacity slider, and editable #RRGGBB hex input.
 */
@Composable
fun KrypticFullSpectrumColorPicker(
    label: String,
    colorHex: Long,
    presetHexes: List<Long>,
    showAlphaSlider: Boolean,
    alphaValue: Float = 1f,
    onAlphaChange: ((Float) -> Unit)? = null,
    onColorChange: (Long, Boolean) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hsvBuffer = remember(colorHex) {
        val out = FloatArray(3)
        AndroidColor.colorToHSV(colorHex.toInt(), out)
        out
    }
    var hue by remember { mutableFloatStateOf(hsvBuffer[0]) }
    var sat by remember { mutableFloatStateOf(hsvBuffer[1]) }
    var value by remember { mutableFloatStateOf(hsvBuffer[2]) }
    var hexDraft by remember { mutableStateOf(formatRgbHex(colorHex)) }

    // Keep HSV sliders synced when preset or external reset changes colorHex
    LaunchedEffect(colorHex) {
        val check = FloatArray(3)
        AndroidColor.colorToHSV(colorHex.toInt(), check)
        val curRgb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)) and 0x00FFFFFF
        val incomingRgb = colorHex.toInt() and 0x00FFFFFF
        if (curRgb != incomingRgb) {
            hue = check[0]
            sat = check[1]
            value = check[2]
        }
        hexDraft = formatRgbHex(colorHex)
    }

    fun emitHsv(h: Float, s: Float, v: Float, recordUndo: Boolean) {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(h.coerceIn(0f, 360f), s.coerceIn(0f, 1f), v.coerceIn(0f, 1f)))
        val argbLong = (0xFF000000L or (rgb.toLong() and 0x00FFFFFFL))
        hexDraft = formatRgbHex(argbLong)
        onColorChange(argbLong, recordUndo)
    }

    fun applyHexInput() {
        val clean = hexDraft.trim().removePrefix("#")
        if (clean.length == 6 || clean.length == 8) {
            val parsed = runCatching {
                val raw = clean.toLong(16)
                if (clean.length == 6) 0xFF000000L or raw else raw
            }.getOrNull()
            if (parsed != null) {
                val out = FloatArray(3)
                AndroidColor.colorToHSV(parsed.toInt(), out)
                hue = out[0]
                sat = out[1]
                value = out[2]
                onColorChange(0xFF000000L or (parsed and 0x00FFFFFFL), true)
            }
        }
    }

    val currentColor = Color(colorHex).copy(alpha = if (showAlphaSlider) alphaValue.coerceIn(0f, 1f) else 1f)

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Quick Preset Swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presetHexes.forEach { hex ->
                val selected = (colorHex and 0x00FFFFFFL) == (hex and 0x00FFFFFFL)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.28f),
                            shape = CircleShape
                        )
                        .clickable { onColorChange(hex, true) }
                )
            }
        }

        // 2D Saturation / Value Square
        val huePureColor = remember(hue) { Color.hsv(hue.coerceIn(0f, 360f), 1f, 1f) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        sat = (down.position.x / w).coerceIn(0f, 1f)
                        value = (1f - down.position.y / h).coerceIn(0f, 1f)
                        emitHsv(hue, sat, value, false)
                        down.consume()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                onCommit()
                                break
                            }
                            sat = (change.position.x / w).coerceIn(0f, 1f)
                            value = (1f - change.position.y / h).coerceIn(0f, 1f)
                            emitHsv(hue, sat, value, false)
                            change.consume()
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(brush = Brush.horizontalGradient(listOf(Color.White, huePureColor)))
                drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val tx = sat * size.width
                val ty = (1f - value) * size.height
                drawCircle(color = Color.Black.copy(alpha = 0.6f), radius = 10.dp.toPx(), center = Offset(tx, ty), style = Stroke(width = 2.5.dp.toPx()))
                drawCircle(color = Color.White, radius = 8.dp.toPx(), center = Offset(tx, ty), style = Stroke(width = 2.dp.toPx()))
            }
        }

        // Rainbow Hue Slider
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        var totalDx = 0f
                        var totalDy = 0f
                        var lockedHorizontal = false
                        var yieldedToScroll = false
                        var lifted = false

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                lifted = true
                                break
                            }
                            val step = change.position - change.previousPosition
                            totalDx += step.x
                            totalDy += step.y
                            if (kotlin.math.abs(totalDx) >= touchSlop || kotlin.math.abs(totalDy) >= touchSlop) {
                                if (kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) * 1.1f) {
                                    yieldedToScroll = true
                                } else {
                                    lockedHorizontal = true
                                    hue = ((change.position.x / w).coerceIn(0f, 1f) * 360f)
                                    emitHsv(hue, sat, value, false)
                                    change.consume()
                                }
                                break
                            }
                        }

                        if (yieldedToScroll) return@awaitEachGesture

                        if (lifted) {
                            hue = ((down.position.x / w).coerceIn(0f, 1f) * 360f)
                            emitHsv(hue, sat, value, true)
                            return@awaitEachGesture
                        }

                        if (lockedHorizontal) {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    onCommit()
                                    break
                                }
                                hue = ((change.position.x / w).coerceIn(0f, 1f) * 360f)
                                emitHsv(hue, sat, value, false)
                                change.consume()
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(16.dp)
                    .clip(CircleShape)
            ) {
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFF0000L),
                            Color(0xFFFFFF00L),
                            Color(0xFF00FF00L),
                            Color(0xFF00FFFFL),
                            Color(0xFF0000FFL),
                            Color(0xFFFF00FFL),
                            Color(0xFFFF0000L)
                        )
                    ),
                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                )
                val hx = (hue / 360f).coerceIn(0f, 1f) * size.width
                drawCircle(color = Color.White, radius = size.height * 0.58f, center = Offset(hx, size.height / 2f), style = Stroke(width = 2.5.dp.toPx()))
                drawCircle(color = huePureColor, radius = size.height * 0.42f, center = Offset(hx, size.height / 2f))
            }
        }

        // Optional Opacity Slider
        if (showAlphaSlider && onAlphaChange != null) {
            KrypticSheetSlider(
                label = "Opacity",
                valueText = "${(alphaValue * 100f).roundToInt()}%",
                value = alphaValue,
                range = 0f..1f,
                isCenterZero = false,
                onValueChange = onAlphaChange,
                onValueChangeFinished = onCommit,
                onReset = {
                    onAlphaChange(0.75f)
                    onCommit()
                }
            )
        }

        // Live Swatch + Editable Hex Code Field
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(currentColor)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(9.dp))
            )
            OutlinedTextField(
                value = hexDraft,
                onValueChange = { raw ->
                    val cleaned = raw.uppercase(Locale.US).filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                    hexDraft = if (cleaned.startsWith("#")) cleaned else "#$cleaned"
                    if (hexDraft.length == 7) {
                        applyHexInput()
                    }
                },
                label = { Text("Hex color") },
                singleLine = true,
                textStyle = KrypticMonoStyle.copy(fontSize = 13.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { applyHexInput() }),
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun formatRgbHex(argb: Long): String {
    val rgb = argb and 0x00FFFFFFL
    return String.format(Locale.US, "#%06X", rgb)
}

/**
 * Searchable, category-filtered picker for all 206 bundled Google Fonts.
 * Every font row renders its sample text in the font's real typeface.
 */
@Composable
fun KrypticFontPicker(
    selectedFontKey: String,
    onSelectFont: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(EditorFontCategory.ALL) }

    val filteredFonts = remember(searchQuery, selectedCategory) {
        val q = searchQuery.trim().lowercase(Locale.US)
        EditorFonts.ALL.filter { opt ->
            val matchCat = selectedCategory == EditorFontCategory.ALL || opt.category == selectedCategory
            val matchQ = q.isEmpty() || opt.label.lowercase(Locale.US).contains(q)
            matchCat && matchQ
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Compact search bar pill keeps more vertical room for the scrollable font list
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(surfaceHigh.copy(alpha = 0.85f))
                .border(1.dp, outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search ${EditorFonts.ALL.size} fonts…",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("font_picker_search")
                )
            }
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { searchQuery = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorFontCategory.entries.forEach { cat ->
                val isCatSelected = selectedCategory == cat
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { selectedCategory = cat },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = if (isCatSelected) MaterialTheme.colorScheme.primaryContainer else surfaceHigh.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (isCatSelected) primary.copy(alpha = 0.75f) else outlineVariant.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(999.dp)
                        )
                    ) {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.5.sp,
                                fontWeight = if (isCatSelected) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (isCatSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("font_picker_list"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(filteredFonts, key = { it.key }) { opt ->
                val isSelected = opt.key == selectedFontKey
                val ff = remember(opt.key) { EditorFonts.composeFontFamily(opt.key) }
                Surface(
                    color = if (isSelected) primary.copy(alpha = 0.14f) else surfaceHigh.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(
                            width = if (isSelected) 1.5.dp else 0.5.dp,
                            color = if (isSelected) primary else outlineVariant.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectFont(opt.key) }
                        .testTag("font_option_${opt.key}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.label,
                                fontFamily = ff,
                                fontSize = 15.sp,
                                color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = opt.category.label,
                            style = KrypticMonoStyle.copy(fontSize = 9.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        )
                        if (isSelected) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected font",
                                tint = primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
