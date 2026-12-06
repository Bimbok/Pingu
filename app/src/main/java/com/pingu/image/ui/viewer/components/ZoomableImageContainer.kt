package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch
import kotlin.math.max

/**
 * Interactive canvas supporting pinch-to-zoom, pan, double-tap zoom, rotation, and flip.
 */
@Composable
fun ZoomableImageContainer(
    bitmap: Bitmap?,
    isLoading: Boolean,
    rotationDegrees: Float,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        } else if (bitmap == null) {
            Text(
                text = "No image selected",
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.7f)
            )
        } else {
            val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
            val scope = rememberCoroutineScope()

            var containerSize by remember { mutableStateOf(IntSize.Zero) }

            // Animated Zoom & Offset
            val scaleAnim = remember { Animatable(1f) }
            val offsetXAnim = remember { Animatable(0f) }
            val offsetYAnim = remember { Animatable(0f) }

            // Reset zoom when bitmap changes
            LaunchedEffect(bitmap) {
                scaleAnim.snapTo(1f)
                offsetXAnim.snapTo(0f)
                offsetYAnim.snapTo(0f)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(bitmap, rotationDegrees) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onDoubleTap = { tapOffset ->
                                scope.launch {
                                    val currentScale = scaleAnim.value
                                    if (currentScale > 1.2f) {
                                        // Zoom out to 1x
                                        launch { scaleAnim.animateTo(1f, spring()) }
                                        launch { offsetXAnim.animateTo(0f, spring()) }
                                        launch { offsetYAnim.animateTo(0f, spring()) }
                                    } else {
                                        // Zoom in to 2.5x focused on tap position
                                        val targetScale = 2.5f
                                        val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
                                        val targetOffsetX = (center.x - tapOffset.x) * (targetScale - 1f)
                                        val targetOffsetY = (center.y - tapOffset.y) * (targetScale - 1f)

                                        launch { scaleAnim.animateTo(targetScale, spring()) }
                                        launch { offsetXAnim.animateTo(targetOffsetX, spring()) }
                                        launch { offsetYAnim.animateTo(targetOffsetY, spring()) }
                                    }
                                }
                            }
                        )
                    }
                    .pointerInput(bitmap, rotationDegrees) {
                        detectTransformGestures { centroid, pan, zoom, _ ->
                            scope.launch {
                                val newScale = (scaleAnim.value * zoom).coerceIn(0.8f, 10f)
                                scaleAnim.snapTo(newScale)

                                if (newScale > 1f) {
                                    val newOffsetX = offsetXAnim.value + pan.x
                                    val newOffsetY = offsetYAnim.value + pan.y

                                    // Simple boundary clamping based on container dimensions
                                    val maxPanX = (containerSize.width * (newScale - 1f)) / 2f
                                    val maxPanY = (containerSize.height * (newScale - 1f)) / 2f

                                    offsetXAnim.snapTo(newOffsetX.coerceIn(-maxPanX, maxPanX))
                                    offsetYAnim.snapTo(newOffsetY.coerceIn(-maxPanY, maxPanY))
                                } else {
                                    offsetXAnim.snapTo(0f)
                                    offsetYAnim.snapTo(0f)
                                }
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (containerSize.width == 0 || containerSize.height == 0) return@Canvas

                    val imgWidth = imageBitmap.width.toFloat()
                    val imgHeight = imageBitmap.height.toFloat()

                    // Calculate scale to fit container
                    val scaleFit = minOf(
                        size.width / imgWidth,
                        size.height / imgHeight
                    )

                    val drawWidth = imgWidth * scaleFit
                    val drawHeight = imgHeight * scaleFit

                    val center = Offset(size.width / 2f, size.height / 2f)

                    withTransform({
                        // Apply Pan & Pinch Scale
                        translate(offsetXAnim.value, offsetYAnim.value)
                        scale(scaleAnim.value, scaleAnim.value, center)

                        // Apply Rotation around center
                        rotate(rotationDegrees, center)

                        // Apply Flip Horizontally / Vertically
                        scale(
                            scaleX = if (flipHorizontal) -1f else 1f,
                            scaleY = if (flipVertical) -1f else 1f,
                            pivot = center
                        )
                    }) {
                        drawImage(
                            image = imageBitmap,
                            dstOffset = androidx.compose.ui.unit.IntOffset(
                                x = ((size.width - drawWidth) / 2f).toInt(),
                                y = ((size.height - drawHeight) / 2f).toInt()
                            ),
                            dstSize = IntSize(
                                width = drawWidth.toInt(),
                                height = drawHeight.toInt()
                            )
                        )
                    }
                }
            }
        }
    }
}
