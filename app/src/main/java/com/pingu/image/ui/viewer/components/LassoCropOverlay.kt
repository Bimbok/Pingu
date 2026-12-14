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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.launch

@Composable
fun LassoCropOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onCropApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val touchPoints = remember { mutableStateListOf<Offset>() }
    var drawWidth by remember { mutableFloatStateOf(0f) }
    var drawHeight by remember { mutableFloatStateOf(0f) }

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
                        onDrag = { change, _ ->
                            change.consume()
                            touchPoints.add(change.position)
                        }
                    )
                }
        ) {
            val bounds = calculateImageFitBounds(
                containerWidth = size.width,
                containerHeight = size.height,
                imageWidth = imageBitmap.width.toFloat(),
                imageHeight = imageBitmap.height.toFloat()
            )
            drawWidth = bounds.drawWidth
            drawHeight = bounds.drawHeight

            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(bounds.offsetX.toInt(), bounds.offsetY.toInt()),
                dstSize = IntSize(bounds.drawWidth.toInt(), bounds.drawHeight.toInt())
            )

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

        OverlayBannerPill(
            text = "Draw a freehand lasso outline around the area to crop",
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        )

        ViewerOverlaySurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .fillMaxWidth()
                .padding(16.dp),
            alpha = 0.80f
        ) {
            OverlayActionBar(
                confirmText = "Crop Lasso",
                confirmEnabled = touchPoints.size >= 3,
                onCancel = onCancel,
                onConfirm = {
                    if (touchPoints.size >= 3) {
                        scope.launch {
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
                middleContent = {
                    OutlinedButton(
                        onClick = { touchPoints.clear() },
                        enabled = touchPoints.isNotEmpty()
                    ) {
                        Text("Reset")
                    }
                },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
