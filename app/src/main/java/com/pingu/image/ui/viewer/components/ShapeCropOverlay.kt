package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.launch

@Composable
fun ShapeCropOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onCropApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var selectedRatio by remember { mutableStateOf("free") } // "free", "1:1", "circle"

    var cropLeft by remember { mutableFloatStateOf(0.15f) }
    var cropTop by remember { mutableFloatStateOf(0.15f) }
    var cropRight by remember { mutableFloatStateOf(0.85f) }
    var cropBottom by remember { mutableFloatStateOf(0.85f) }

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        if (w <= 0f || h <= 0f) return@detectDragGestures

                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h

                        cropLeft = (cropLeft + dx).coerceIn(0.05f, cropRight - 0.1f)
                        cropRight = (cropRight + dx).coerceIn(cropLeft + 0.1f, 0.95f)
                        cropTop = (cropTop + dy).coerceIn(0.05f, cropBottom - 0.1f)
                        cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.1f, 0.95f)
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
            val rectWidth = (cropRight - cropLeft) * bounds.drawWidth
            val rectHeight = (cropBottom - cropTop) * bounds.drawHeight
            val stroke = Stroke(
                width = 3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
            )

            if (selectedRatio == "circle") {
                drawCircle(
                    color = Color.Yellow,
                    radius = minOf(rectWidth, rectHeight) / 2f,
                    center = Offset(leftPx + rectWidth / 2f, topPx + rectHeight / 2f),
                    style = stroke
                )
            } else {
                drawRect(
                    color = Color.Yellow,
                    topLeft = Offset(leftPx, topPx),
                    size = Size(rectWidth, rectHeight),
                    style = stroke
                )
            }
        }

        ViewerOverlaySurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(16.dp),
            alpha = 0.80f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    FilterChip(
                        selected = selectedRatio == "free",
                        onClick = { selectedRatio = "free" },
                        label = { Text("Freeform") }
                    )
                    FilterChip(
                        selected = selectedRatio == "1:1",
                        onClick = {
                            selectedRatio = "1:1"
                            cropLeft = 0.2f; cropTop = 0.2f; cropRight = 0.8f; cropBottom = 0.8f
                        },
                        label = { Text("1:1 Square") }
                    )
                    FilterChip(
                        selected = selectedRatio == "circle",
                        onClick = { selectedRatio = "circle" },
                        label = { Text("Circle") }
                    )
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
                                isCircle = (selectedRatio == "circle")
                            )
                            onCropApplied(cropped)
                        }
                    }
                )
            }
        }
    }
}
