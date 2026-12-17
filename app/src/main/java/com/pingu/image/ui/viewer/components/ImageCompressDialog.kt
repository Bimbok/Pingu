package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pingu.image.data.model.ExportImageFormat
import com.pingu.image.data.repository.ImageProcessingRepository
import com.pingu.image.data.repository.calculateResizedDimensions
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun ImageCompressDialog(
    bitmap: Bitmap?,
    repository: ImageProcessingRepository,
    originalSizeBytes: Long,
    onApplyCompressed: (Bitmap) -> Unit,
    onSaveToGallery: (Bitmap, ExportImageFormat, Int, Boolean) -> Unit,
    onDismissRequest: () -> Unit
) {
    if (bitmap == null) return

    var selectedPreset by remember { mutableStateOf("medium") }
    var qualityPercent by remember { mutableIntStateOf(60) }
    var scaleRatio by remember { mutableFloatStateOf(0.85f) }
    var selectedFormat by remember(bitmap) { mutableStateOf(ExportImageFormat.JPEG) }
    var lockAspect by remember { mutableStateOf(true) }
    var stripExif by remember { mutableStateOf(true) }

    LaunchedEffect(bitmap) {
        if (repository.hasTransparentPixels(bitmap)) {
            selectedFormat = ExportImageFormat.PNG
        }
    }

    var widthText by remember(bitmap) {
        mutableStateOf((bitmap.width * 0.85f).roundToInt().coerceAtLeast(1).toString())
    }
    var heightText by remember(bitmap) {
        mutableStateOf((bitmap.height * 0.85f).roundToInt().coerceAtLeast(1).toString())
    }

    val targetWidth = widthText.toIntOrNull()?.coerceIn(1, MAX_EXPORT_DIMENSION)
    val targetHeight = heightText.toIntOrNull()?.coerceIn(1, MAX_EXPORT_DIMENSION)

    var isProcessing by remember { mutableStateOf(false) }
    var compressedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var compressedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    fun applyScaleRatio(ratio: Float) {
        scaleRatio = ratio
        widthText = (bitmap.width * ratio).roundToInt().coerceIn(1, MAX_EXPORT_DIMENSION).toString()
        heightText = (bitmap.height * ratio).roundToInt().coerceIn(1, MAX_EXPORT_DIMENSION).toString()
    }

    fun updatePreset(preset: String) {
        selectedPreset = preset
        when (preset) {
            "high" -> {
                qualityPercent = 35
                applyScaleRatio(0.70f)
            }
            "medium" -> {
                qualityPercent = 60
                applyScaleRatio(0.85f)
            }
            "low" -> {
                qualityPercent = 85
                applyScaleRatio(1.0f)
            }
        }
    }

    LaunchedEffect(qualityPercent, targetWidth, targetHeight, selectedFormat, bitmap) {
        val w = targetWidth ?: return@LaunchedEffect
        val h = targetHeight ?: return@LaunchedEffect
        isProcessing = true
        delay(100)
        val result = repository.compressImage(
            bitmap = bitmap,
            qualityPercent = qualityPercent,
            targetWidth = w,
            targetHeight = h,
            format = selectedFormat
        )
        compressedBytes = result.first
        compressedBitmap = result.second
        isProcessing = false
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Export & Compress",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                InfoCard(spacing = 6.dp) {
                    Text(
                        text = "Estimated Output",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )

                    val compSize = compressedBytes?.size?.toLong() ?: 0L
                    val savingsPercent = if (originalSizeBytes > 0 && compSize > 0) {
                        ((originalSizeBytes - compSize).toDouble() / originalSizeBytes.toDouble() * 100).toInt()
                    } else 0

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Original: ${formatByteSize(originalSizeBytes)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = formatByteSize(compSize),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (savingsPercent > 0) {
                        Text(
                            text = "Saved ~$savingsPercent% file size",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }

                // Output Format
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Format",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportImageFormat.entries.forEach { format ->
                            FilterChip(
                                selected = selectedFormat == format,
                                onClick = { selectedFormat = format },
                                label = { Text(format.label) }
                            )
                        }
                    }
                }

                // Compression Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Compression Preset",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FilterChip(
                            selected = selectedPreset == "high",
                            onClick = { updatePreset("high") },
                            label = { Text("High") }
                        )
                        FilterChip(
                            selected = selectedPreset == "medium",
                            onClick = { updatePreset("medium") },
                            label = { Text("Medium") }
                        )
                        FilterChip(
                            selected = selectedPreset == "low",
                            onClick = { updatePreset("low") },
                            label = { Text("Low") }
                        )
                    }
                }

                // Quality Slider (disabled for lossless PNG)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (selectedFormat == ExportImageFormat.PNG) {
                            "Quality: Lossless (PNG)"
                        } else {
                            "${selectedFormat.label} Quality: $qualityPercent%"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = qualityPercent.toFloat(),
                        onValueChange = {
                            selectedPreset = "custom"
                            qualityPercent = it.toInt()
                        },
                        valueRange = 10f..100f,
                        enabled = selectedFormat != ExportImageFormat.PNG
                    )
                }

                // Exact Resize Dimensions + Scale Slider
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Dimensions (${bitmap.width} × ${bitmap.height} original)",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = widthText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(5)
                                selectedPreset = "custom"
                                widthText = digits
                                val parsedW = digits.toIntOrNull()
                                if (lockAspect && parsedW != null && parsedW > 0) {
                                    val (_, syncedH) = calculateResizedDimensions(
                                        srcWidth = bitmap.width,
                                        srcHeight = bitmap.height,
                                        desiredWidth = parsedW,
                                        desiredHeight = targetHeight ?: bitmap.height,
                                        lockAspect = true,
                                        widthChanged = true
                                    )
                                    heightText = syncedH.toString()
                                }
                            },
                            label = { Text("Width") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(onClick = { lockAspect = !lockAspect }) {
                            Icon(
                                imageVector = if (lockAspect) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (lockAspect) "Unlock aspect ratio" else "Lock aspect ratio",
                                tint = if (lockAspect) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        OutlinedTextField(
                            value = heightText,
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(5)
                                selectedPreset = "custom"
                                heightText = digits
                                val parsedH = digits.toIntOrNull()
                                if (lockAspect && parsedH != null && parsedH > 0) {
                                    val (syncedW, _) = calculateResizedDimensions(
                                        srcWidth = bitmap.width,
                                        srcHeight = bitmap.height,
                                        desiredWidth = targetWidth ?: bitmap.width,
                                        desiredHeight = parsedH,
                                        lockAspect = true,
                                        widthChanged = false
                                    )
                                    widthText = syncedW.toString()
                                }
                            },
                            label = { Text("Height") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Slider(
                        value = scaleRatio,
                        onValueChange = {
                            selectedPreset = "custom"
                            applyScaleRatio(it)
                        },
                        valueRange = 0.25f..1.0f
                    )
                }

                // Privacy EXIF/GPS Strip Toggle
                SwitchOptionRow(
                    title = "Remove EXIF & GPS metadata",
                    subtitle = "Strip camera info and location tags when saving",
                    checked = stripExif,
                    onCheckedChange = { stripExif = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bmp = compressedBitmap ?: return@Button
                    onSaveToGallery(bmp, selectedFormat, qualityPercent, stripExif)
                    onDismissRequest()
                },
                enabled = !isProcessing && compressedBitmap != null
            ) {
                Text("Save ${selectedFormat.label}")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    val bmp = compressedBitmap ?: return@OutlinedButton
                    onApplyCompressed(bmp)
                    onDismissRequest()
                },
                enabled = !isProcessing && compressedBitmap != null
            ) {
                Text("Apply to View")
            }
        }
    )
}

private const val MAX_EXPORT_DIMENSION = 8192
