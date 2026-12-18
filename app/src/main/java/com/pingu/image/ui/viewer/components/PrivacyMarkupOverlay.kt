package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.MarkupElement
import com.pingu.image.data.repository.MarkupStroke
import com.pingu.image.data.repository.MarkupTextNote
import com.pingu.image.data.repository.MarkupTool
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

private data class MarkupToolChoice(
    val tool: MarkupTool,
    val label: String,
    val icon: ImageVector
)

private val MARKUP_TOOL_CHOICES = listOf(
    MarkupToolChoice(MarkupTool.PEN, "Pen", Icons.Default.Edit),
    MarkupToolChoice(MarkupTool.HIGHLIGHTER, "Mark", Icons.Default.Brush),
    MarkupToolChoice(MarkupTool.TEXT, "Text", Icons.Default.Title),
    MarkupToolChoice(MarkupTool.ARROW, "Arrow", Icons.AutoMirrored.Filled.ArrowForward),
    MarkupToolChoice(MarkupTool.BOX, "Box", Icons.Default.CropSquare),
    MarkupToolChoice(MarkupTool.BLUR, "Blur", Icons.Default.BlurOn),
    MarkupToolChoice(MarkupTool.PIXELATE, "Pixel", Icons.Default.GridOn)
)

@Composable
fun PrivacyMarkupOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onMarkupApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var selectedTool by remember { mutableStateOf(MarkupTool.PEN) }
    var selectedColorArgb by remember { mutableIntStateOf(Color(0xFFE53935).toArgb()) }
    var strokeSizeRatio by remember { mutableFloatStateOf(0.055f) }
    var isApplying by remember { mutableStateOf(false) }

    var blurredBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }
    var pixelatedBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(bitmap, selectedTool) {
        if (selectedTool == MarkupTool.BLUR && blurredBitmap == null) {
            blurredBitmap = repository.createBlurredBitmap(bitmap)
        } else if (selectedTool == MarkupTool.PIXELATE && pixelatedBitmap == null) {
            pixelatedBitmap = repository.createPixelatedBitmap(bitmap)
        }
    }

    val blurShader = remember(blurredBitmap) {
        blurredBitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val pixelShader = remember(pixelatedBitmap) {
        pixelatedBitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    val elements = remember(bitmap) { mutableStateListOf<MarkupElement>() }
    val activePoints = remember { mutableStateListOf<Offset>() }
    var nextTextId by remember(bitmap) { mutableLongStateOf(1L) }
    var selectedTextId by remember(bitmap) { mutableStateOf<Long?>(null) }

    // Text editor dialog state
    var pendingNewAnchor by remember { mutableStateOf<Offset?>(null) }
    var editingNoteId by remember { mutableStateOf<Long?>(null) }
    var draftText by remember { mutableStateOf("") }
    var draftHasBg by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }

    val currentToolState by rememberUpdatedState(selectedTool)
    val currentColorState by rememberUpdatedState(selectedColorArgb)
    val currentSizeState by rememberUpdatedState(strokeSizeRatio)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val updateSelectedTextNote: ((MarkupTextNote) -> MarkupTextNote) -> Unit = { transform ->
        val id = selectedTextId
        if (id != null) {
            val idx = elements.indexOfFirst { it is MarkupElement.Text && it.note.id == id }
            if (idx >= 0) {
                val note = (elements[idx] as MarkupElement.Text).note
                elements[idx] = MarkupElement.Text(transform(note))
            }
        }
    }

    val openNewTextDialog: (Offset) -> Unit = { anchor ->
        pendingNewAnchor = anchor
        editingNoteId = null
        draftText = ""
        draftHasBg = false
        showTextDialog = true
    }

    val openEditTextDialog: (MarkupTextNote) -> Unit = { note ->
        pendingNewAnchor = null
        editingNoteId = note.id
        draftText = note.text
        draftHasBg = note.hasBackground
        showTextDialog = true
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(bitmap) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val w = canvasSize.width.toFloat()
                            val h = canvasSize.height.toFloat()
                            if (w <= 0f || h <= 0f) return@awaitEachGesture

                            val imgW = bitmap.width.toFloat()
                            val imgH = bitmap.height.toFloat()
                            val bounds = calculateImageFitBounds(w, h, imgW, imgH)
                            if (!bounds.contains(down.position)) return@awaitEachGesture

                            down.consume()

                            if (currentToolState == MarkupTool.TEXT) {
                                val downImgX = (down.position.x - bounds.offsetX) / bounds.scale
                                val downImgY = (down.position.y - bounds.offsetY) / bounds.scale
                                val hitPad = 24f / bounds.scale

                                var hitIndex = -1
                                for (i in elements.lastIndex downTo 0) {
                                    val elem = elements[i]
                                    if (elem is MarkupElement.Text) {
                                        val rect = ImageProcessingRepository.measureTextNoteBounds(
                                            elem.note,
                                            imgW,
                                            imgH
                                        )
                                        if (downImgX in (rect.left - hitPad)..(rect.right + hitPad) &&
                                            downImgY in (rect.top - hitPad)..(rect.bottom + hitPad)
                                        ) {
                                            hitIndex = i
                                            break
                                        }
                                    }
                                }

                                if (hitIndex >= 0) {
                                    val hitNote = (elements[hitIndex] as MarkupElement.Text).note
                                    selectedTextId = hitNote.id
                                    selectedColorArgb = hitNote.colorArgb
                                    strokeSizeRatio = hitNote.sizeRatio
                                    var dragged = false

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        change.consume()
                                        val dist = hypot(
                                            change.position.x - down.position.x,
                                            change.position.y - down.position.y
                                        )
                                        if (dist > 8f) dragged = true
                                        if (dragged) {
                                            val norm = bounds.toNormalizedImagePoint(change.position)
                                            val idx = elements.indexOfFirst {
                                                it is MarkupElement.Text && it.note.id == hitNote.id
                                            }
                                            if (idx >= 0) {
                                                val latest = (elements[idx] as MarkupElement.Text).note
                                                elements[idx] = MarkupElement.Text(
                                                    latest.copy(
                                                        normalizedX = norm.x.coerceIn(0.03f, 0.97f),
                                                        normalizedY = norm.y.coerceIn(0.03f, 0.97f)
                                                    )
                                                )
                                            }
                                        }
                                    }
                                    if (!dragged) {
                                        openEditTextDialog(hitNote)
                                    }
                                } else {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null || !change.pressed) break
                                        change.consume()
                                    }
                                    selectedTextId = null
                                    openNewTextDialog(bounds.toNormalizedImagePoint(down.position))
                                }
                                return@awaitEachGesture
                            }

                            selectedTextId = null
                            activePoints.clear()
                            var lastScreenPos = down.position
                            val startNorm = bounds.toNormalizedImagePoint(down.position)
                            activePoints.add(startNorm)

                            val isShapeTool = currentToolState == MarkupTool.BOX || currentToolState == MarkupTool.ARROW
                            if (isShapeTool) {
                                activePoints.add(startNorm)
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                change.consume()

                                val nextNorm = bounds.toNormalizedImagePoint(change.position)
                                if (isShapeTool) {
                                    activePoints[activePoints.lastIndex] = nextNorm
                                } else {
                                    val dist = hypot(
                                        change.position.x - lastScreenPos.x,
                                        change.position.y - lastScreenPos.y
                                    )
                                    if (dist >= 3f) {
                                        activePoints.add(nextNorm)
                                        lastScreenPos = change.position
                                    }
                                }
                            }

                            val hasValidStroke = if (isShapeTool) {
                                activePoints.size >= 2 && hypot(
                                    activePoints.last().x - activePoints.first().x,
                                    activePoints.last().y - activePoints.first().y
                                ) > 0.01f
                            } else {
                                activePoints.isNotEmpty()
                            }

                            if (hasValidStroke) {
                                elements.add(
                                    MarkupElement.Stroke(
                                        MarkupStroke(
                                            tool = currentToolState,
                                            points = activePoints.toList(),
                                            colorArgb = currentColorState,
                                            strokeWidthRatio = currentSizeState
                                        )
                                    )
                                )
                            }
                            activePoints.clear()
                        }
                    }
            ) {
                val imgW = bitmap.width.toFloat()
                val imgH = bitmap.height.toFloat()
                val bounds = calculateImageFitBounds(size.width, size.height, imgW, imgH)

                val committed = elements.toList()
                val live = if (activePoints.isNotEmpty()) {
                    listOf(
                        MarkupElement.Stroke(
                            MarkupStroke(
                                tool = selectedTool,
                                points = activePoints.toList(),
                                colorArgb = selectedColorArgb,
                                strokeWidthRatio = strokeSizeRatio
                            )
                        )
                    )
                } else {
                    emptyList()
                }

                val nativeCanvas = drawContext.canvas.nativeCanvas
                nativeCanvas.save()
                nativeCanvas.translate(bounds.offsetX, bounds.offsetY)
                nativeCanvas.scale(bounds.scale, bounds.scale)
                nativeCanvas.clipRect(0f, 0f, imgW, imgH)
                nativeCanvas.drawBitmap(bitmap, 0f, 0f, bitmapPaint)

                ImageProcessingRepository.drawMarkupElements(
                    canvas = nativeCanvas,
                    width = imgW,
                    height = imgH,
                    elements = committed + live,
                    blurShader = blurShader,
                    pixelShader = pixelShader,
                    selectedTextId = if (selectedTool == MarkupTool.TEXT) selectedTextId else null
                )
                nativeCanvas.restore()
            }

            // Top Floating Title & Undo/Clear Bar
            ViewerOverlaySurface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp),
                alpha = 0.75f
            ) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedTool == MarkupTool.TEXT) "Tap to write • Drag to move" else "Mark, Write & Blur",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ViewerIconButton(
                        icon = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Undo Markup",
                        onClick = {
                            if (elements.isNotEmpty()) {
                                val removed = elements.removeAt(elements.lastIndex)
                                if (removed is MarkupElement.Text && removed.note.id == selectedTextId) {
                                    selectedTextId = null
                                }
                            }
                        },
                        enabled = elements.isNotEmpty()
                    )
                    ViewerIconButton(
                        icon = Icons.Default.DeleteOutline,
                        contentDescription = "Clear Markup",
                        onClick = {
                            elements.clear()
                            selectedTextId = null
                        },
                        enabled = elements.isNotEmpty()
                    )
                }
            }
        }

        // Bottom Tool Controls
        ViewerOverlaySurface(
            modifier = Modifier
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            alpha = 0.84f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(MARKUP_TOOL_CHOICES, key = { it.tool.name }) { choice ->
                        ToolModeChip(
                            label = choice.label,
                            icon = choice.icon,
                            selected = selectedTool == choice.tool,
                            onClick = {
                                selectedTool = choice.tool
                                if (choice.tool != MarkupTool.TEXT) {
                                    selectedTextId = null
                                }
                            }
                        )
                    }
                }

                if (selectedTool != MarkupTool.BLUR && selectedTool != MarkupTool.PIXELATE) {
                    ColorSwatchRow(
                        selectedColorArgb = selectedColorArgb,
                        onColorSelected = { argb ->
                            selectedColorArgb = argb
                            if (selectedTool == MarkupTool.TEXT) {
                                updateSelectedTextNote { it.copy(colorArgb = argb) }
                            }
                        }
                    )
                }

                CompactSliderRow(
                    label = "Size",
                    valueText = "${(strokeSizeRatio * 100f).roundToInt()}%",
                    value = strokeSizeRatio,
                    valueRange = 0.015f..0.12f,
                    onValueChange = { ratio ->
                        strokeSizeRatio = ratio
                        if (selectedTool == MarkupTool.TEXT) {
                            updateSelectedTextNote { it.copy(sizeRatio = ratio) }
                        }
                    }
                )

                OverlayActionBar(
                    confirmText = if (isApplying) "Applying..." else "Apply",
                    cancelEnabled = !isApplying,
                    confirmEnabled = elements.isNotEmpty() && !isApplying,
                    onCancel = onCancel,
                    onConfirm = {
                        if (elements.isEmpty() || isApplying) return@OverlayActionBar
                        isApplying = true
                        scope.launch {
                            val updated = repository.applyMarkup(
                                source = bitmap,
                                elements = elements.toList(),
                                cachedBlurred = blurredBitmap,
                                cachedPixelated = pixelatedBitmap
                            )
                            isApplying = false
                            onMarkupApplied(updated)
                        }
                    }
                )
            }
        }
    }

    if (showTextDialog) {
        val editingId = editingNoteId
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text(if (editingId != null) "Edit Text" else "Write on Image") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { draftText = it },
                        placeholder = { Text("Enter text...") },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Label Background", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = draftHasBg,
                            onCheckedChange = { draftHasBg = it }
                        )
                    }
                }
            },
            dismissButton = {
                Row {
                    if (editingId != null) {
                        TextButton(
                            onClick = {
                                elements.removeAll { it is MarkupElement.Text && it.note.id == editingId }
                                if (selectedTextId == editingId) selectedTextId = null
                                showTextDialog = false
                            }
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { showTextDialog = false }) {
                        Text("Cancel")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = draftText.isNotBlank(),
                    onClick = {
                        val trimmed = draftText.trim()
                        if (editingId != null) {
                            val idx = elements.indexOfFirst { it is MarkupElement.Text && it.note.id == editingId }
                            if (idx >= 0) {
                                val current = (elements[idx] as MarkupElement.Text).note
                                elements[idx] = MarkupElement.Text(
                                    current.copy(text = trimmed, hasBackground = draftHasBg)
                                )
                            }
                        } else {
                            val anchor = pendingNewAnchor ?: Offset(0.5f, 0.5f)
                            val noteId = nextTextId++
                            elements.add(
                                MarkupElement.Text(
                                    MarkupTextNote(
                                        id = noteId,
                                        text = trimmed,
                                        normalizedX = anchor.x.coerceIn(0.05f, 0.95f),
                                        normalizedY = anchor.y.coerceIn(0.05f, 0.95f),
                                        colorArgb = selectedColorArgb,
                                        sizeRatio = strokeSizeRatio.coerceAtLeast(0.025f),
                                        hasBackground = draftHasBg
                                    )
                                )
                            )
                            selectedTextId = noteId
                        }
                        showTextDialog = false
                    }
                ) {
                    Text(if (editingId != null) "Save" else "Add")
                }
            }
        )
    }
}

@Composable
private fun ToolModeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.White.copy(alpha = 0.10f)
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            Color.White
        }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
        }
    }
}
