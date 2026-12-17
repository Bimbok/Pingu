package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntSize
import com.pingu.image.data.repository.ImageProcessingRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Interactive canvas supporting pinch-to-zoom, pan, double-tap zoom, rotation, flip,
 * and long-press hold-to-compare against [compareBitmap].
 */
@Composable
fun ZoomableImageContainer(
    bitmap: Bitmap?,
    isLoading: Boolean,
    rotationDegrees: Float,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    compareBitmap: Bitmap? = null,
    forceShowOriginal: Boolean = false,
    onComparingChange: (Boolean) -> Unit = {},
    onZoomChange: (Boolean) -> Unit = {}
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
            val compareImageBitmap = remember(compareBitmap) { compareBitmap?.asImageBitmap() }
            val scope = rememberCoroutineScope()
            val haptic = LocalHapticFeedback.current

            var containerSize by remember { mutableStateOf(IntSize.Zero) }
            var isLongPressComparing by remember(bitmap, compareBitmap) { mutableStateOf(false) }

            LaunchedEffect(isLongPressComparing) {
                onComparingChange(isLongPressComparing)
            }

            // Animated Zoom & Offset
            val scaleAnim = remember { Animatable(1f) }
            val offsetXAnim = remember { Animatable(0f) }
            val offsetYAnim = remember { Animatable(0f) }

            val isZoomed = scaleAnim.value > 1.02f
            LaunchedEffect(isZoomed) {
                onZoomChange(isZoomed)
            }

            // Reset zoom when primary bitmap changes
            LaunchedEffect(bitmap) {
                scaleAnim.snapTo(1f)
                offsetXAnim.snapTo(0f)
                offsetYAnim.snapTo(0f)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(bitmap, compareBitmap) {
                        if (compareBitmap == null) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val startPos = down.position
                            val slop = viewConfiguration.touchSlop
                            val timeoutMs = viewConfiguration.longPressTimeoutMillis

                            val deadline = System.currentTimeMillis() + timeoutMs
                            var cancelled = false
                            while (System.currentTimeMillis() < deadline) {
                                val remaining = deadline - System.currentTimeMillis()
                                val event = withTimeoutOrNull(remaining.coerceAtLeast(1L)) {
                                    awaitPointerEvent()
                                } ?: break

                                if (event.changes.size > 1 || event.changes.none { it.pressed }) {
                                    cancelled = true
                                    break
                                }
                                val curr = event.changes.first().position
                                if (hypot(curr.x - startPos.x, curr.y - startPos.y) > slop) {
                                    cancelled = true
                                    break
                                }
                            }

                            if (!cancelled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                isLongPressComparing = true
                                try {
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        if (event.changes.none { it.pressed }) break
                                    }
                                } finally {
                                    isLongPressComparing = false
                                }
                            }
                        }
                    }
                    .pointerInput(bitmap, rotationDegrees, compareBitmap) {
                        detectTapGestures(
                            onTap = { onTap() },
                            onLongPress = if (compareBitmap != null) {
                                { /* Handled by compare pointerInput; prevents onTap on release */ }
                            } else {
                                null
                            },
                            onDoubleTap = { tapOffset ->
                                scope.launch {
                                    val currentScale = scaleAnim.value
                                    if (currentScale > 1.2f) {
                                        launch { scaleAnim.animateTo(1f, spring()) }
                                        launch { offsetXAnim.animateTo(0f, spring()) }
                                        launch { offsetYAnim.animateTo(0f, spring()) }
                                    } else {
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
                        awaitEachGesture {
                            var zoom = 1f
                            var pan = Offset.Zero
                            var pastTouchSlop = false
                            val touchSlop = viewConfiguration.touchSlop

                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val canceled = event.changes.any { it.isConsumed }
                                if (!canceled) {
                                    val pressedCount = event.changes.count { it.pressed }
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()

                                    // Leave single-finger drags at 1x zoom unconsumed so HorizontalPager can swipe
                                    if (pressedCount >= 2 || scaleAnim.value > 1.02f) {
                                        if (!pastTouchSlop) {
                                            zoom *= zoomChange
                                            pan += panChange

                                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                                            val zoomMotion = abs(1f - zoom) * centroidSize
                                            val panMotion = pan.getDistance()

                                            if (pressedCount >= 2 || zoomMotion > touchSlop || panMotion > touchSlop) {
                                                pastTouchSlop = true
                                            }
                                        }

                                        if (pastTouchSlop) {
                                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                                scope.launch {
                                                    val newScale = (scaleAnim.value * zoomChange).coerceIn(1f, 10f)
                                                    scaleAnim.snapTo(newScale)

                                                    if (newScale > 1.01f) {
                                                        val newOffsetX = offsetXAnim.value + panChange.x
                                                        val newOffsetY = offsetYAnim.value + panChange.y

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
                                            event.changes.forEach {
                                                if (it.positionChanged()) {
                                                    it.consume()
                                                }
                                            }
                                        }
                                    }
                                }
                            } while (!canceled && event.changes.any { it.pressed })
                        }
                    }
            ) {
                val isShowingCompare = (isLongPressComparing || forceShowOriginal) && compareImageBitmap != null
                val activeImageBitmap = if (isShowingCompare) compareImageBitmap!! else imageBitmap
                val activeRawBitmap = if (isShowingCompare && compareBitmap != null) compareBitmap else bitmap
                val isTransparent by produceState(initialValue = false, key1 = activeRawBitmap) {
                    value = withContext(Dispatchers.Default) {
                        ImageProcessingRepository.hasTransparentAlphaPixels(activeRawBitmap)
                    }
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (containerSize.width == 0 || containerSize.height == 0) return@Canvas

                    val bounds = calculateImageFitBounds(
                        containerWidth = size.width,
                        containerHeight = size.height,
                        imageWidth = activeImageBitmap.width.toFloat(),
                        imageHeight = activeImageBitmap.height.toFloat()
                    )

                    val center = Offset(size.width / 2f, size.height / 2f)

                    withTransform({
                        translate(offsetXAnim.value, offsetYAnim.value)
                        scale(scaleAnim.value, scaleAnim.value, center)
                        if (!isShowingCompare) {
                            rotate(rotationDegrees, center)
                            scale(
                                scaleX = if (flipHorizontal) -1f else 1f,
                                scaleY = if (flipVertical) -1f else 1f,
                                pivot = center
                            )
                        }
                    }) {
                        if (isTransparent) {
                            drawTransparencyCheckerboard(bounds)
                        }
                        drawFittedImage(activeImageBitmap, bounds)
                    }
                }
            }
        }
    }
}
