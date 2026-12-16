package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
    val normalizedPoints = remember(bitmap) { mutableStateListOf<Offset>() }

    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(bitmap) {
                    var dragBounds: ImageFitBounds? = null
                    detectDragGestures(
                        onDragStart = { start ->
                            normalizedPoints.clear()
                            val bounds = calculateImageFitBounds(
                                containerWidth = size.width.toFloat(),
                                containerHeight = size.height.toFloat(),
                                imageWidth = bitmap.width.toFloat(),
                                imageHeight = bitmap.height.toFloat()
                            )
                            dragBounds = bounds.takeIf { it.contains(start) }
                            if (dragBounds != null) {
                                normalizedPoints.add(bounds.toNormalizedImagePoint(start))
                            }
                        },
                        onDrag = { change, _ ->
                            val bounds = dragBounds
                            if (bounds != null) {
                                change.consume()
                                normalizedPoints.add(bounds.toNormalizedImagePoint(change.position))
                            }
                        },
                        onDragEnd = { dragBounds = null },
                        onDragCancel = { dragBounds = null }
                    )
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

            if (normalizedPoints.size > 1) {
                val lassoPath = Path().apply {
                    val first = bounds.toCanvasPoint(normalizedPoints.first())
                    moveTo(first.x, first.y)
                    for (i in 1 until normalizedPoints.size) {
                        val point = bounds.toCanvasPoint(normalizedPoints[i])
                        lineTo(point.x, point.y)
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
                confirmEnabled = normalizedPoints.size >= 3,
                onCancel = onCancel,
                onConfirm = {
                    if (normalizedPoints.size >= 3) {
                        scope.launch {
                            val cropped = repository.cropLasso(
                                bitmap = bitmap,
                                normalizedPoints = normalizedPoints.toList()
                            )
                            onCropApplied(cropped)
                        }
                    }
                },
                middleContent = {
                    OutlinedButton(
                        onClick = { normalizedPoints.clear() },
                        enabled = normalizedPoints.isNotEmpty()
                    ) {
                        Text("Reset")
                    }
                },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
