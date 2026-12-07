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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun ShapeCropOverlay(
    bitmap: Bitmap,
    onCropApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember(context) { ImageProcessingRepository(context) }

    var selectedRatio by remember { mutableStateOf("free") } // "free", "1:1", "16:9", "circle"

    // Crop box coordinates normalized (0.0 .. 1.0)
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
                        if (w <= 0 || h <= 0) return@detectDragGestures

                        val dx = dragAmount.x / w
                        val dy = dragAmount.y / h

                        cropLeft = (cropLeft + dx).coerceIn(0.05f, cropRight - 0.1f)
                        cropRight = (cropRight + dx).coerceIn(cropLeft + 0.1f, 0.95f)
                        cropTop = (cropTop + dy).coerceIn(0.05f, cropBottom - 0.1f)
                        cropBottom = (cropBottom + dy).coerceIn(cropTop + 0.1f, 0.95f)
                    }
                }
        ) {
            val imgW = imageBitmap.width.toFloat()
            val imgH = imageBitmap.height.toFloat()

            val scale = minOf(size.width / imgW, size.height / imgH)
            val drawW = imgW * scale
            val drawH = imgH * scale

            val offsetX = (size.width - drawW) / 2f
            val offsetY = (size.height - drawH) / 2f

            // Draw image centered
            drawImage(
                image = imageBitmap,
                dstOffset = androidx.compose.ui.unit.IntOffset(offsetX.toInt(), offsetY.toInt()),
                dstSize = IntSize(drawW.toInt(), drawH.toInt())
            )

            // Draw crop box overlay
            val leftPx = offsetX + (cropLeft * drawW)
            val topPx = offsetY + (cropTop * drawH)
            val rectWidth = (cropRight - cropLeft) * drawW
            val rectHeight = (cropBottom - cropTop) * drawH

            if (selectedRatio == "circle") {
                drawCircle(
                    color = Color.Yellow,
                    radius = minOf(rectWidth, rectHeight) / 2f,
                    center = Offset(leftPx + rectWidth / 2f, topPx + rectHeight / 2f),
                    style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                )
            } else {
                drawRect(
                    color = Color.Yellow,
                    topLeft = Offset(leftPx, topPx),
                    size = Size(rectWidth, rectHeight),
                    style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)))
                )
            }
        }

        // Bottom Ratio Selection & Apply Controls
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.8f),
            contentColor = Color.White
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OutlinedButton(onClick = onCancel) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {
                            CoroutineScope(Dispatchers.Main).launch {
                                val rectF = RectF(cropLeft, cropTop, cropRight, cropBottom)
                                val cropped = repository.cropShape(bitmap, rectF, isCircle = (selectedRatio == "circle"))
                                onCropApplied(cropped)
                            }
                        }
                    ) {
                        Text("Apply Crop")
                    }
                }
            }
        }
    }
}
