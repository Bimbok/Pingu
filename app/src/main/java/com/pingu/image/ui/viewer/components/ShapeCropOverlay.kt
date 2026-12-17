package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.computeRoundedCornerRadius
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ShapeCropOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onCropApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val imageAspect = remember(bitmap) {
        if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height.toFloat() else 1f
    }

    var selectedPreset by remember { mutableStateOf(CropAspectPreset.FREE) }
    var cropRect by remember(bitmap) { mutableStateOf(Rect(0.1f, 0.1f, 0.9f, 0.9f)) }
    var cornerRadiusFraction by remember(bitmap) { mutableFloatStateOf(0.25f) }

    val currentPreset by rememberUpdatedState(selectedPreset)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(bitmap) {
                        val hitRadiusPx = 28.dp.toPx()
                        val minHandlePx = 44.dp.toPx()

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val bounds = calculateImageFitBounds(
                                containerWidth = size.width.toFloat(),
                                containerHeight = size.height.toFloat(),
                                imageWidth = imageBitmap.width.toFloat(),
                                imageHeight = imageBitmap.height.toFloat()
                            )
                            if (bounds.drawWidth <= 0f || bounds.drawHeight <= 0f) return@awaitEachGesture

                            val handle = detectDragHandle(
                                touch = down.position,
                                leftPx = bounds.offsetX + cropRect.left * bounds.drawWidth,
                                topPx = bounds.offsetY + cropRect.top * bounds.drawHeight,
                                rightPx = bounds.offsetX + cropRect.right * bounds.drawWidth,
                                bottomPx = bounds.offsetY + cropRect.bottom * bounds.drawHeight,
                                hitRadiusPx = hitRadiusPx
                            )
                            if (handle == CropDragHandle.NONE) return@awaitEachGesture

                            down.consume()
                            val minW = (minHandlePx / bounds.drawWidth).coerceIn(0.04f, 0.5f)
                            val minH = (minHandlePx / bounds.drawHeight).coerceIn(0.04f, 0.5f)
                            val normRatio = currentPreset.aspectRatio?.let { it / imageAspect }

                            drag(down.id) { change ->
                                val delta = change.positionChange()
                                change.consume()
                                if (delta == Offset.Zero) return@drag

                                cropRect = updateCropRect(
                                    current = cropRect,
                                    handle = handle,
                                    dx = delta.x / bounds.drawWidth,
                                    dy = delta.y / bounds.drawHeight,
                                    dxPx = delta.x,
                                    dyPx = delta.y,
                                    normRatio = normRatio,
                                    minW = minW,
                                    minH = minH
                                )
                            }
                        }
                    }
            ) {
                val bounds = calculateImageFitBounds(
                    containerWidth = size.width,
                    containerHeight = size.height,
                    imageWidth = imageBitmap.width.toFloat(),
                    imageHeight = imageBitmap.height.toFloat()
                )
                drawFittedImage(imageBitmap, bounds)

                val leftPx = bounds.offsetX + cropRect.left * bounds.drawWidth
                val topPx = bounds.offsetY + cropRect.top * bounds.drawHeight
                val rightPx = bounds.offsetX + cropRect.right * bounds.drawWidth
                val bottomPx = bounds.offsetY + cropRect.bottom * bounds.drawHeight
                val rectWidth = rightPx - leftPx
                val rectHeight = bottomPx - topPx
                val cornerRadiusPx = if (selectedPreset.isRounded) {
                    computeRoundedCornerRadius(rectWidth, rectHeight, cornerRadiusFraction)
                } else {
                    0f
                }

                val scrimPath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(
                        Rect(
                            left = bounds.offsetX,
                            top = bounds.offsetY,
                            right = bounds.offsetX + bounds.drawWidth,
                            bottom = bounds.offsetY + bounds.drawHeight
                        )
                    )
                    val cropBox = Rect(leftPx, topPx, rightPx, bottomPx)
                    when {
                        selectedPreset.isCircle -> addOval(cropBox)
                        selectedPreset.isRounded && cornerRadiusPx > 0f -> addRoundRect(
                            RoundRect(cropBox, CornerRadius(cornerRadiusPx, cornerRadiusPx))
                        )
                        else -> addRect(cropBox)
                    }
                }
                drawPath(path = scrimPath, color = Color.Black.copy(alpha = 0.55f))

                // Rule-of-thirds grid lines
                val gridColor = Color.White.copy(alpha = 0.35f)
                val gridStroke = 1.dp.toPx()
                for (i in 1..2) {
                    val x = leftPx + (rectWidth * i / 3f)
                    drawLine(gridColor, Offset(x, topPx), Offset(x, bottomPx), strokeWidth = gridStroke)
                    val y = topPx + (rectHeight * i / 3f)
                    drawLine(gridColor, Offset(leftPx, y), Offset(rightPx, y), strokeWidth = gridStroke)
                }

                // Crop border
                val borderStroke = Stroke(width = 1.5.dp.toPx())
                when {
                    selectedPreset.isCircle -> {
                        drawOval(Color.White, Offset(leftPx, topPx), Size(rectWidth, rectHeight), style = borderStroke)
                        drawRect(gridColor, Offset(leftPx, topPx), Size(rectWidth, rectHeight), style = Stroke(gridStroke))
                    }
                    selectedPreset.isRounded && cornerRadiusPx > 0f -> {
                        drawRoundRect(
                            color = Color.White,
                            topLeft = Offset(leftPx, topPx),
                            size = Size(rectWidth, rectHeight),
                            cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                            style = borderStroke
                        )
                        drawRect(gridColor, Offset(leftPx, topPx), Size(rectWidth, rectHeight), style = Stroke(gridStroke))
                    }
                    else -> {
                        drawRect(Color.White, Offset(leftPx, topPx), Size(rectWidth, rectHeight), style = borderStroke)
                    }
                }

                // Corner & edge resize handles
                val handleLen = minOf(20.dp.toPx(), rectWidth / 3f, rectHeight / 3f)
                val handleStroke = 3.5.dp.toPx()
                val handleColor = Color.Yellow

                listOf(
                    Triple(Offset(leftPx, topPx), 1f, 1f),
                    Triple(Offset(rightPx, topPx), -1f, 1f),
                    Triple(Offset(leftPx, bottomPx), 1f, -1f),
                    Triple(Offset(rightPx, bottomPx), -1f, -1f)
                ).forEach { (corner, dirX, dirY) ->
                    drawLine(handleColor, corner, corner + Offset(dirX * handleLen, 0f), handleStroke, StrokeCap.Round)
                    drawLine(handleColor, corner, corner + Offset(0f, dirY * handleLen), handleStroke, StrokeCap.Round)
                }

                val edgeBarHalf = minOf(12.dp.toPx(), rectWidth / 6f, rectHeight / 6f)
                val cx = (leftPx + rightPx) / 2f
                val cy = (topPx + bottomPx) / 2f
                drawLine(handleColor, Offset(cx - edgeBarHalf, topPx), Offset(cx + edgeBarHalf, topPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(cx - edgeBarHalf, bottomPx), Offset(cx + edgeBarHalf, bottomPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(leftPx, cy - edgeBarHalf), Offset(leftPx, cy + edgeBarHalf), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(rightPx, cy - edgeBarHalf), Offset(rightPx, cy + edgeBarHalf), handleStroke, StrokeCap.Round)
            }
        }

        ViewerOverlaySurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            alpha = 0.80f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    items(CropAspectPreset.entries) { preset ->
                        FilterChip(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                cropRect = fitAspectCropBox(cropRect, preset, imageAspect)
                            },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (selectedPreset.isRounded) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Border Radius ${(cornerRadiusFraction * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Slider(
                            value = cornerRadiusFraction,
                            onValueChange = { cornerRadiusFraction = it },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OverlayActionBar(
                    confirmText = "Apply Crop",
                    onCancel = onCancel,
                    onConfirm = {
                        scope.launch {
                            val rectF = RectF(cropRect.left, cropRect.top, cropRect.right, cropRect.bottom)
                            val cropped = repository.cropShape(
                                bitmap,
                                rectF,
                                isCircle = selectedPreset.isCircle,
                                cornerRadiusFraction = if (selectedPreset.isRounded) cornerRadiusFraction else 0f
                            )
                            onCropApplied(cropped)
                        }
                    }
                )
            }
        }
    }
}
