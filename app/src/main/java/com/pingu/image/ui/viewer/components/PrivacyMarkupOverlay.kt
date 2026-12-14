package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.MarkupStroke
import com.pingu.image.data.repository.MarkupTool
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun PrivacyMarkupOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onMarkupApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var selectedTool by remember { mutableStateOf(MarkupTool.BLUR) }
    var selectedColorArgb by remember { mutableIntStateOf(Color.Black.toArgb()) }
    var brushSizeRatio by remember { mutableFloatStateOf(0.055f) }
    var isApplying by remember { mutableStateOf(false) }

    var blurredBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }
    var pixelatedBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(bitmap) {
        blurredBitmap = repository.createBlurredBitmap(bitmap)
        pixelatedBitmap = repository.createPixelatedBitmap(bitmap)
    }

    val blurShader = remember(blurredBitmap) {
        blurredBitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val pixelShader = remember(pixelatedBitmap) {
        pixelatedBitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    val strokes = remember(bitmap) { mutableStateListOf<MarkupStroke>() }
    val activePoints = remember { mutableStateListOf<Offset>() }

    val currentToolState by rememberUpdatedState(selectedTool)
    val currentColorState by rememberUpdatedState(selectedColorArgb)
    val currentSizeState by rememberUpdatedState(brushSizeRatio)

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val paletteColors = remember {
        listOf(
            Color.Black,
            Color.White,
            Color(0xFFE53935),
            Color(0xFFFDD835),
            Color(0xFF1E88E5),
            Color(0xFF43A047)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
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

                        val bounds = calculateImageFitBounds(
                            containerWidth = w,
                            containerHeight = h,
                            imageWidth = bitmap.width.toFloat(),
                            imageHeight = bitmap.height.toFloat()
                        )

                        fun toNorm(pos: Offset): Offset {
                            return Offset(
                                x = ((pos.x - bounds.offsetX) / bounds.drawWidth).coerceIn(0f, 1f),
                                y = ((pos.y - bounds.offsetY) / bounds.drawHeight).coerceIn(0f, 1f)
                            )
                        }

                        if (down.position.x < bounds.offsetX || down.position.x > bounds.offsetX + bounds.drawWidth ||
                            down.position.y < bounds.offsetY || down.position.y > bounds.offsetY + bounds.drawHeight
                        ) {
                            return@awaitEachGesture
                        }

                        down.consume()
                        activePoints.clear()
                        var lastScreenPos = down.position
                        activePoints.add(toNorm(down.position))

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                break
                            }
                            change.consume()
                            val dist = hypot(
                                change.position.x - lastScreenPos.x,
                                change.position.y - lastScreenPos.y
                            )
                            if (dist >= 3f) {
                                activePoints.add(toNorm(change.position))
                                lastScreenPos = change.position
                            }
                        }

                        if (activePoints.isNotEmpty()) {
                            strokes.add(
                                MarkupStroke(
                                    tool = currentToolState,
                                    points = activePoints.toList(),
                                    colorArgb = currentColorState,
                                    strokeWidthRatio = currentSizeState
                                )
                            )
                            activePoints.clear()
                        }
                    }
                }
        ) {
            val imgW = bitmap.width.toFloat()
            val imgH = bitmap.height.toFloat()
            val bounds = calculateImageFitBounds(size.width, size.height, imgW, imgH)

            val committed = strokes.toList()
            val live = if (activePoints.isNotEmpty()) {
                listOf(
                    MarkupStroke(
                        tool = selectedTool,
                        points = activePoints.toList(),
                        colorArgb = selectedColorArgb,
                        strokeWidthRatio = brushSizeRatio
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

            ImageProcessingRepository.drawMarkupStrokes(
                canvas = nativeCanvas,
                width = imgW,
                height = imgH,
                strokes = committed + live,
                blurShader = blurShader,
                pixelShader = pixelShader
            )
            nativeCanvas.restore()
        }

        // Top Floating Instruction & Stroke Undo/Clear Bar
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
                    text = "Privacy Blur & Markup",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.width(8.dp))
                ViewerIconButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = "Undo Stroke",
                    onClick = {
                        if (strokes.isNotEmpty()) {
                            strokes.removeAt(strokes.lastIndex)
                        }
                    },
                    enabled = strokes.isNotEmpty()
                )
                ViewerIconButton(
                    icon = Icons.Default.DeleteOutline,
                    contentDescription = "Clear Strokes",
                    onClick = { strokes.clear() },
                    enabled = strokes.isNotEmpty()
                )
            }
        }

        // Bottom Tool Controls
        ViewerOverlaySurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(16.dp),
            alpha = 0.82f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolModeChip(
                        label = "Blur",
                        icon = Icons.Default.BlurOn,
                        selected = selectedTool == MarkupTool.BLUR,
                        onClick = { selectedTool = MarkupTool.BLUR },
                        modifier = Modifier.weight(1f)
                    )
                    ToolModeChip(
                        label = "Pixel",
                        icon = Icons.Default.GridOn,
                        selected = selectedTool == MarkupTool.PIXELATE,
                        onClick = { selectedTool = MarkupTool.PIXELATE },
                        modifier = Modifier.weight(1f)
                    )
                    ToolModeChip(
                        label = "Pen",
                        icon = Icons.Default.Edit,
                        selected = selectedTool == MarkupTool.PEN,
                        onClick = { selectedTool = MarkupTool.PEN },
                        modifier = Modifier.weight(1f)
                    )
                    ToolModeChip(
                        label = "Mark",
                        icon = Icons.Default.Brush,
                        selected = selectedTool == MarkupTool.HIGHLIGHTER,
                        onClick = { selectedTool = MarkupTool.HIGHLIGHTER },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (selectedTool == MarkupTool.PEN || selectedTool == MarkupTool.HIGHLIGHTER) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        paletteColors.forEach { color ->
                            val argb = color.toArgb()
                            val isSelected = selectedColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 30.dp else 24.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.6f),
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColorArgb = argb }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Size",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                    Slider(
                        value = brushSizeRatio,
                        onValueChange = { brushSizeRatio = it },
                        valueRange = 0.015f..0.12f,
                        modifier = Modifier.weight(1f)
                    )
                }

                OverlayActionBar(
                    confirmText = if (isApplying) "Applying..." else "Apply",
                    cancelEnabled = !isApplying,
                    confirmEnabled = strokes.isNotEmpty() && !isApplying,
                    onCancel = onCancel,
                    onConfirm = {
                        if (strokes.isEmpty() || isApplying) return@OverlayActionBar
                        isApplying = true
                        scope.launch {
                            val updated = repository.applyMarkup(
                                source = bitmap,
                                strokes = strokes.toList(),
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
}

@Composable
private fun ToolModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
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
