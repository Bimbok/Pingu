package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.WatermarkConfig
import com.pingu.image.data.repository.WatermarkMode
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun WatermarkOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onWatermarkApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }

    var config by remember(bitmap) { mutableStateOf(WatermarkConfig()) }
    var isApplying by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val latestConfig by rememberUpdatedState(config)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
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
                    .onSizeChanged { canvasSize = it }
                    .pointerInput(bitmap) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (latestConfig.mode != WatermarkMode.SINGLE) return@awaitEachGesture
                            val w = canvasSize.width.toFloat()
                            val h = canvasSize.height.toFloat()
                            if (w <= 0f || h <= 0f) return@awaitEachGesture

                            val bounds = calculateImageFitBounds(
                                containerWidth = w,
                                containerHeight = h,
                                imageWidth = bitmap.width.toFloat(),
                                imageHeight = bitmap.height.toFloat()
                            )
                            if (!bounds.contains(down.position)) return@awaitEachGesture

                            down.consume()
                            val startPt = bounds.toNormalizedImagePoint(down.position)
                            config = latestConfig.copy(
                                anchorX = startPt.x.coerceIn(0.05f, 0.95f),
                                anchorY = startPt.y.coerceIn(0.05f, 0.95f)
                            )

                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) break
                                change.consume()
                                val norm = bounds.toNormalizedImagePoint(change.position)
                                config = latestConfig.copy(
                                    anchorX = norm.x.coerceIn(0.05f, 0.95f),
                                    anchorY = norm.y.coerceIn(0.05f, 0.95f)
                                )
                            }
                        }
                    }
            ) {
                val imgW = bitmap.width.toFloat()
                val imgH = bitmap.height.toFloat()
                val bounds = calculateImageFitBounds(size.width, size.height, imgW, imgH)

                val nativeCanvas = drawContext.canvas.nativeCanvas
                nativeCanvas.save()
                nativeCanvas.translate(bounds.offsetX, bounds.offsetY)
                nativeCanvas.scale(bounds.scale, bounds.scale)
                nativeCanvas.clipRect(0f, 0f, imgW, imgH)
                nativeCanvas.drawBitmap(bitmap, 0f, 0f, bitmapPaint)
                ImageProcessingRepository.drawWatermark(
                    canvas = nativeCanvas,
                    width = imgW,
                    height = imgH,
                    config = config
                )
                nativeCanvas.restore()
            }

            if (config.mode == WatermarkMode.SINGLE) {
                OverlayBannerPill(
                    text = "Tap or drag on image to position",
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 4.dp)
                )
            }
        }

        ViewerOverlaySurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            alpha = 0.84f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = config.text,
                    onValueChange = { if (it.length <= 64) config = config.copy(text = it) },
                    placeholder = { Text("Enter watermark text") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedPlaceholderColor = Color.White.copy(alpha = 0.5f),
                        unfocusedPlaceholderColor = Color.White.copy(alpha = 0.5f)
                    ),
                    trailingIcon = {
                        if (config.text.isNotEmpty()) {
                            IconButton(onClick = { config = config.copy(text = "") }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear watermark text",
                                    tint = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WatermarkMode.entries.forEach { mode ->
                        FilterChip(
                            selected = config.mode == mode,
                            onClick = {
                                val nextRotation = if (mode == WatermarkMode.TILE) -30f else 0f
                                config = config.copy(mode = mode, rotationDegrees = nextRotation)
                            },
                            label = { Text(mode.label) }
                        )
                    }
                    if (config.mode == WatermarkMode.SINGLE) {
                        Spacer(modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { config = config.copy(anchorX = 0.5f, anchorY = 0.5f) }
                        ) {
                            Text("Center")
                        }
                    }
                }

                ColorSwatchRow(
                    selectedColorArgb = config.colorArgb,
                    onColorSelected = { config = config.copy(colorArgb = it) }
                )

                CompactSliderRow(
                    label = "Size",
                    valueText = "${(config.sizeFraction * 100f).roundToInt()}%",
                    value = config.sizeFraction,
                    valueRange = 0.02f..0.14f,
                    onValueChange = { config = config.copy(sizeFraction = it) }
                )

                CompactSliderRow(
                    label = "Opacity",
                    valueText = "${(config.opacity * 100f).roundToInt()}%",
                    value = config.opacity,
                    valueRange = 0.10f..1.0f,
                    onValueChange = { config = config.copy(opacity = it) }
                )

                CompactSliderRow(
                    label = "Angle",
                    valueText = "${config.rotationDegrees.roundToInt()}°",
                    value = config.rotationDegrees,
                    valueRange = -60f..60f,
                    onValueChange = { config = config.copy(rotationDegrees = it) }
                )

                OverlayActionBar(
                    confirmText = if (isApplying) "Applying..." else "Apply",
                    cancelEnabled = !isApplying,
                    confirmEnabled = config.text.isNotBlank() && !isApplying,
                    onCancel = onCancel,
                    onConfirm = {
                        if (config.text.isBlank() || isApplying) return@OverlayActionBar
                        isApplying = true
                        scope.launch {
                            val updated = repository.applyWatermark(bitmap, config)
                            isApplying = false
                            onWatermarkApplied(updated)
                        }
                    }
                )
            }
        }
    }
}
