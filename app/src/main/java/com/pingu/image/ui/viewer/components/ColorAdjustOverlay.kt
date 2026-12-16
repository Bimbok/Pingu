package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.buildColorAdjustMatrix
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun ColorAdjustOverlay(
    bitmap: Bitmap,
    repository: ImageProcessingRepository,
    onAdjustApplied: (Bitmap) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

    var brightness by remember(bitmap) { mutableFloatStateOf(0f) }
    var contrast by remember(bitmap) { mutableFloatStateOf(1f) }
    var saturation by remember(bitmap) { mutableFloatStateOf(1f) }
    var isApplying by remember { mutableStateOf(false) }

    val isModified = brightness != 0f || contrast != 1f || saturation != 1f
    val colorFilter = remember(brightness, contrast, saturation) {
        if (!isModified) {
            null
        } else {
            ColorFilter.colorMatrix(
                ColorMatrix(buildColorAdjustMatrix(brightness, contrast, saturation))
            )
        }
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
            Canvas(modifier = Modifier.fillMaxSize()) {
                val bounds = calculateImageFitBounds(
                    containerWidth = size.width,
                    containerHeight = size.height,
                    imageWidth = imageBitmap.width.toFloat(),
                    imageHeight = imageBitmap.height.toFloat()
                )
                drawFittedImage(imageBitmap, bounds, colorFilter = colorFilter)
            }
        }

        ViewerOverlaySurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            alpha = 0.82f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AdjustSliderRow(
                    label = "Brightness",
                    valueText = "${(brightness * 100f).roundToInt().let { if (it > 0) "+$it" else "$it" }}",
                    value = brightness,
                    valueRange = -1f..1f,
                    onValueChange = { brightness = it }
                )

                AdjustSliderRow(
                    label = "Contrast",
                    valueText = "${formatTwoDecimals(contrast.toDouble())}x",
                    value = contrast,
                    valueRange = 0.2f..2.0f,
                    onValueChange = { contrast = it }
                )

                AdjustSliderRow(
                    label = "Saturation",
                    valueText = "${(saturation * 100f).roundToInt()}%",
                    value = saturation,
                    valueRange = 0f..2.0f,
                    onValueChange = { saturation = it }
                )

                OverlayActionBar(
                    confirmText = if (isApplying) "Applying..." else "Apply",
                    cancelEnabled = !isApplying,
                    confirmEnabled = isModified && !isApplying,
                    onCancel = onCancel,
                    onConfirm = {
                        if (!isModified || isApplying) return@OverlayActionBar
                        isApplying = true
                        scope.launch {
                            val updated = repository.applyColorAdjustments(
                                bitmap = bitmap,
                                brightness = brightness,
                                contrast = contrast,
                                saturation = saturation
                            )
                            isApplying = false
                            onAdjustApplied(updated)
                        }
                    },
                    middleContent = {
                        OutlinedButton(
                            onClick = {
                                brightness = 0f
                                contrast = 1f
                                saturation = 1f
                            },
                            enabled = isModified && !isApplying
                        ) {
                            Text("Reset")
                        }
                    },
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun AdjustSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange
        )
    }
}
