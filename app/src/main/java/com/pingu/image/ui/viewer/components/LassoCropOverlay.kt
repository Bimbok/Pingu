package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun LassoCropOverlay(
    bitmap: Bitmap,
    onCropApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember(context) { ImageProcessingRepository(context) }

    val touchPoints = remember { mutableStateListOf<Offset>() }
    var drawWidth by remember { mutableStateOf(0f) }
    var drawHeight by remember { mutableStateOf(0f) }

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
                    detectDragGestures(
                        onDragStart = { offset ->
                            touchPoints.clear()
                            touchPoints.add(offset)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            touchPoints.add(change.position)
                        }
                    )
                }
        ) {
            val imgW = imageBitmap.width.toFloat()
            val imgH = imageBitmap.height.toFloat()

            val scale = minOf(size.width / imgW, size.height / imgH)
            drawWidth = imgW * scale
            drawHeight = imgH * scale

            val offsetX = (size.width - drawWidth) / 2f
            val offsetY = (size.height - drawHeight) / 2f

            // Draw image centered
            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(offsetX.toInt(), offsetY.toInt()),
                dstSize = IntSize(drawWidth.toInt(), drawHeight.toInt())
            )

            // Draw Freehand Lasso Path
            if (touchPoints.size > 1) {
                val lassoPath = Path().apply {
                    moveTo(touchPoints.first().x, touchPoints.first().y)
                    for (i in 1 until touchPoints.size) {
                        lineTo(touchPoints[i].x, touchPoints[i].y)
                    }
                    close()
                }

                drawPath(
                    path = lassoPath,
                    color = Color.Yellow,
                    style = Stroke(
                        width = 3.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))
                    )
                )
            }
        }

        // Instruction Banner
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 40.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.Black.copy(alpha = 0.75f)
        ) {
            Text(
                text = "Draw a freehand lasso outline around the area to crop",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Bottom Action Controls
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = Color.Black.copy(alpha = 0.8f),
            contentColor = Color.White
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onCancel) {
                    Text("Cancel")
                }

                OutlinedButton(
                    onClick = { touchPoints.clear() },
                    enabled = touchPoints.isNotEmpty()
                ) {
                    Text("Reset Lasso")
                }

                Button(
                    onClick = {
                        if (touchPoints.size >= 3) {
                            CoroutineScope(Dispatchers.Main).launch {
                                val cropped = repository.cropLasso(
                                    bitmap = bitmap,
                                    touchPoints = touchPoints.toList(),
                                    containerWidth = drawWidth,
                                    containerHeight = drawHeight
                                )
                                onCropApplied(cropped)
                            }
                        }
                    },
                    enabled = touchPoints.size >= 3
                ) {
                    Text("Crop Lasso")
                }
            }
        }
    }
}
