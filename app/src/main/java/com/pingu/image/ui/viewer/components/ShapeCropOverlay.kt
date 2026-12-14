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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

private enum class CropAspectPreset(
    val label: String,
    val aspectRatio: Float?,
    val isCircle: Boolean = false
) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    CIRCLE("Circle", 1f, isCircle = true),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_3_2("3:2", 3f / 2f),
    RATIO_2_3("2:3", 2f / 3f)
}

private enum class CropDragHandle {
    NONE,
    MOVE,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    LEFT,
    TOP,
    RIGHT,
    BOTTOM
}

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
    var cropLeft by remember(bitmap) { mutableFloatStateOf(0.1f) }
    var cropTop by remember(bitmap) { mutableFloatStateOf(0.1f) }
    var cropRight by remember(bitmap) { mutableFloatStateOf(0.9f) }
    var cropBottom by remember(bitmap) { mutableFloatStateOf(0.9f) }

    val currentPreset by rememberUpdatedState(selectedPreset)

    fun applyAspectPreset(preset: CropAspectPreset) {
        selectedPreset = preset
        val targetAspect = preset.aspectRatio ?: return
        val normRatio = targetAspect / imageAspect

        val maxW = minOf(1f, normRatio)
        val maxH = minOf(1f, 1f / normRatio)
        val w = (maxW * 0.8f).coerceIn(0.01f, maxW)
        val h = (w / normRatio).coerceIn(0.01f, maxH)

        val cx = ((cropLeft + cropRight) / 2f).coerceIn(w / 2f, 1f - w / 2f)
        val cy = ((cropTop + cropBottom) / 2f).coerceIn(h / 2f, 1f - h / 2f)

        cropLeft = cx - w / 2f
        cropRight = cx + w / 2f
        cropTop = cy - h / 2f
        cropBottom = cy + h / 2f
    }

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
                                leftPx = bounds.offsetX + cropLeft * bounds.drawWidth,
                                topPx = bounds.offsetY + cropTop * bounds.drawHeight,
                                rightPx = bounds.offsetX + cropRight * bounds.drawWidth,
                                bottomPx = bounds.offsetY + cropBottom * bounds.drawHeight,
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

                                val dx = delta.x / bounds.drawWidth
                                val dy = delta.y / bounds.drawHeight

                                if (handle == CropDragHandle.MOVE) {
                                    val w = cropRight - cropLeft
                                    val h = cropBottom - cropTop
                                    val newLeft = (cropLeft + dx).coerceIn(0f, 1f - w)
                                    val newTop = (cropTop + dy).coerceIn(0f, 1f - h)
                                    cropLeft = newLeft
                                    cropRight = newLeft + w
                                    cropTop = newTop
                                    cropBottom = newTop + h
                                } else if (normRatio == null) {
                                    when (handle) {
                                        CropDragHandle.LEFT -> {
                                            cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minW)
                                        }
                                        CropDragHandle.RIGHT -> {
                                            cropRight = (cropRight + dx).coerceIn(cropLeft + minW, 1f)
                                        }
                                        CropDragHandle.TOP -> {
                                            cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minH)
                                        }
                                        CropDragHandle.BOTTOM -> {
                                            cropBottom = (cropBottom + dy).coerceIn(cropTop + minH, 1f)
                                        }
                                        CropDragHandle.TOP_LEFT -> {
                                            cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minW)
                                            cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minH)
                                        }
                                        CropDragHandle.TOP_RIGHT -> {
                                            cropRight = (cropRight + dx).coerceIn(cropLeft + minW, 1f)
                                            cropTop = (cropTop + dy).coerceIn(0f, cropBottom - minH)
                                        }
                                        CropDragHandle.BOTTOM_LEFT -> {
                                            cropLeft = (cropLeft + dx).coerceIn(0f, cropRight - minW)
                                            cropBottom = (cropBottom + dy).coerceIn(cropTop + minH, 1f)
                                        }
                                        CropDragHandle.BOTTOM_RIGHT -> {
                                            cropRight = (cropRight + dx).coerceIn(cropLeft + minW, 1f)
                                            cropBottom = (cropBottom + dy).coerceIn(cropTop + minH, 1f)
                                        }
                                        else -> Unit
                                    }
                                } else {
                                    val updated = resizeWithAspectRatio(
                                        handle = handle,
                                        left = cropLeft,
                                        top = cropTop,
                                        right = cropRight,
                                        bottom = cropBottom,
                                        dx = dx,
                                        dy = dy,
                                        dxPx = delta.x,
                                        dyPx = delta.y,
                                        normRatio = normRatio,
                                        minW = minW,
                                        minH = minH
                                    )
                                    cropLeft = updated.left
                                    cropTop = updated.top
                                    cropRight = updated.right
                                    cropBottom = updated.bottom
                                }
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

                drawImage(
                    image = imageBitmap,
                    dstOffset = IntOffset(bounds.offsetX.toInt(), bounds.offsetY.toInt()),
                    dstSize = IntSize(bounds.drawWidth.toInt(), bounds.drawHeight.toInt())
                )

                val leftPx = bounds.offsetX + (cropLeft * bounds.drawWidth)
                val topPx = bounds.offsetY + (cropTop * bounds.drawHeight)
                val rightPx = bounds.offsetX + (cropRight * bounds.drawWidth)
                val bottomPx = bounds.offsetY + (cropBottom * bounds.drawHeight)
                val rectWidth = rightPx - leftPx
                val rectHeight = bottomPx - topPx

                // Dim outside the crop shape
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
                    if (selectedPreset.isCircle) {
                        addOval(Rect(leftPx, topPx, rightPx, bottomPx))
                    } else {
                        addRect(Rect(leftPx, topPx, rightPx, bottomPx))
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
                if (selectedPreset.isCircle) {
                    drawOval(
                        color = Color.White,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(rectWidth, rectHeight),
                        style = borderStroke
                    )
                    drawRect(
                        color = Color.White.copy(alpha = 0.35f),
                        topLeft = Offset(leftPx, topPx),
                        size = Size(rectWidth, rectHeight),
                        style = Stroke(width = 1.dp.toPx())
                    )
                } else {
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(rectWidth, rectHeight),
                        style = borderStroke
                    )
                }

                // Corner & edge resize handles
                val handleLen = minOf(20.dp.toPx(), rectWidth / 3f, rectHeight / 3f)
                val handleStroke = 3.5.dp.toPx()
                val handleColor = Color.Yellow

                // Top-Left
                drawLine(handleColor, Offset(leftPx, topPx), Offset(leftPx + handleLen, topPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(leftPx, topPx), Offset(leftPx, topPx + handleLen), handleStroke, StrokeCap.Round)
                // Top-Right
                drawLine(handleColor, Offset(rightPx - handleLen, topPx), Offset(rightPx, topPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(rightPx, topPx), Offset(rightPx, topPx + handleLen), handleStroke, StrokeCap.Round)
                // Bottom-Left
                drawLine(handleColor, Offset(leftPx, bottomPx), Offset(leftPx + handleLen, bottomPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(leftPx, bottomPx - handleLen), Offset(leftPx, bottomPx), handleStroke, StrokeCap.Round)
                // Bottom-Right
                drawLine(handleColor, Offset(rightPx - handleLen, bottomPx), Offset(rightPx, bottomPx), handleStroke, StrokeCap.Round)
                drawLine(handleColor, Offset(rightPx, bottomPx - handleLen), Offset(rightPx, bottomPx), handleStroke, StrokeCap.Round)

                // Mid-edge handles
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
                            onClick = { applyAspectPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }

                OverlayActionBar(
                    confirmText = "Apply Crop",
                    onCancel = onCancel,
                    onConfirm = {
                        scope.launch {
                            val rectF = RectF(cropLeft, cropTop, cropRight, cropBottom)
                            val cropped = repository.cropShape(
                                bitmap,
                                rectF,
                                isCircle = selectedPreset.isCircle
                            )
                            onCropApplied(cropped)
                        }
                    }
                )
            }
        }
    }
}

private fun detectDragHandle(
    touch: Offset,
    leftPx: Float,
    topPx: Float,
    rightPx: Float,
    bottomPx: Float,
    hitRadiusPx: Float
): CropDragHandle {
    val corners = listOf(
        CropDragHandle.TOP_LEFT to Offset(leftPx, topPx),
        CropDragHandle.TOP_RIGHT to Offset(rightPx, topPx),
        CropDragHandle.BOTTOM_LEFT to Offset(leftPx, bottomPx),
        CropDragHandle.BOTTOM_RIGHT to Offset(rightPx, bottomPx)
    )

    val closestCorner = corners
        .map { (handle, pt) -> handle to hypot(touch.x - pt.x, touch.y - pt.y) }
        .filter { (_, dist) -> dist <= hitRadiusPx }
        .minByOrNull { (_, dist) -> dist }
    if (closestCorner != null) return closestCorner.first

    val inVerticalRange = touch.y in (topPx - hitRadiusPx)..(bottomPx + hitRadiusPx)
    val inHorizontalRange = touch.x in (leftPx - hitRadiusPx)..(rightPx + hitRadiusPx)

    val edges = buildList {
        if (inVerticalRange) {
            add(CropDragHandle.LEFT to abs(touch.x - leftPx))
            add(CropDragHandle.RIGHT to abs(touch.x - rightPx))
        }
        if (inHorizontalRange) {
            add(CropDragHandle.TOP to abs(touch.y - topPx))
            add(CropDragHandle.BOTTOM to abs(touch.y - bottomPx))
        }
    }
    val closestEdge = edges
        .filter { (_, dist) -> dist <= hitRadiusPx }
        .minByOrNull { (_, dist) -> dist }
    if (closestEdge != null) return closestEdge.first

    if (touch.x in leftPx..rightPx && touch.y in topPx..bottomPx) {
        return CropDragHandle.MOVE
    }

    return CropDragHandle.NONE
}

private fun resizeWithAspectRatio(
    handle: CropDragHandle,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    dx: Float,
    dy: Float,
    dxPx: Float,
    dyPx: Float,
    normRatio: Float,
    minW: Float,
    minH: Float
): Rect {
    val minAllowedW = maxOf(minW, minH * normRatio)

    return when (handle) {
        CropDragHandle.LEFT, CropDragHandle.RIGHT -> {
            val anchorX = if (handle == CropDragHandle.LEFT) right else left
            val wMax = if (handle == CropDragHandle.LEFT) anchorX else 1f - anchorX
            val cy = (top + bottom) / 2f
            val hCenterMax = 2f * minOf(cy, 1f - cy)
            val maxAllowedW = minOf(wMax, hCenterMax * normRatio)

            val rawW = if (handle == CropDragHandle.LEFT) right - (left + dx) else (right + dx) - left
            val w = rawW.coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newLeft = if (handle == CropDragHandle.LEFT) anchorX - w else anchorX
            val newRight = if (handle == CropDragHandle.LEFT) anchorX else anchorX + w
            Rect(newLeft, cy - h / 2f, newRight, cy + h / 2f)
        }
        CropDragHandle.TOP, CropDragHandle.BOTTOM -> {
            val anchorY = if (handle == CropDragHandle.TOP) bottom else top
            val hMax = if (handle == CropDragHandle.TOP) anchorY else 1f - anchorY
            val cx = (left + right) / 2f
            val wCenterMax = 2f * minOf(cx, 1f - cx)
            val maxAllowedW = minOf(wCenterMax, hMax * normRatio)

            val rawH = if (handle == CropDragHandle.TOP) bottom - (top + dy) else (bottom + dy) - top
            val w = (rawH * normRatio).coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newTop = if (handle == CropDragHandle.TOP) anchorY - h else anchorY
            val newBottom = if (handle == CropDragHandle.TOP) anchorY else anchorY + h
            Rect(cx - w / 2f, newTop, cx + w / 2f, newBottom)
        }
        CropDragHandle.TOP_LEFT,
        CropDragHandle.TOP_RIGHT,
        CropDragHandle.BOTTOM_LEFT,
        CropDragHandle.BOTTOM_RIGHT -> {
            val isLeft = handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.BOTTOM_LEFT
            val isTop = handle == CropDragHandle.TOP_LEFT || handle == CropDragHandle.TOP_RIGHT

            val anchorX = if (isLeft) right else left
            val anchorY = if (isTop) bottom else top
            val wMax = if (isLeft) anchorX else 1f - anchorX
            val hMax = if (isTop) anchorY else 1f - anchorY
            val maxAllowedW = minOf(wMax, hMax * normRatio)

            val wFromX = if (isLeft) right - (left + dx) else (right + dx) - left
            val hFromY = if (isTop) bottom - (top + dy) else (bottom + dy) - top
            val desiredW = if (abs(dxPx) >= abs(dyPx)) wFromX else hFromY * normRatio

            val w = desiredW.coerceIn(minAllowedW.coerceAtMost(maxAllowedW), maxAllowedW)
            val h = w / normRatio

            val newLeft = if (isLeft) anchorX - w else anchorX
            val newRight = if (isLeft) anchorX else anchorX + w
            val newTop = if (isTop) anchorY - h else anchorY
            val newBottom = if (isTop) anchorY else anchorY + h
            Rect(newLeft, newTop, newRight, newBottom)
        }
        else -> Rect(left, top, right, bottom)
    }
}
