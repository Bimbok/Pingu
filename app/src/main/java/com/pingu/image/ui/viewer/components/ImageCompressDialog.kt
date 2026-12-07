package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pingu.image.data.repository.ImageProcessingRepository
import java.text.DecimalFormat

@Composable
fun ImageCompressDialog(
    bitmap: Bitmap?,
    originalSizeBytes: Long,
    onApplyCompressed: (Bitmap, ByteArray) -> Unit,
    onSaveToGallery: (Bitmap, ByteArray) -> Unit,
    onDismissRequest: () -> Unit
) {
    if (bitmap == null) return

    val context = LocalContext.current
    val repository = remember(context) { ImageProcessingRepository(context) }

    var selectedPreset by remember { mutableStateOf("medium") } // "high", "medium", "low", "custom"
    var qualityPercent by remember { mutableIntStateOf(60) }
    var scaleRatio by remember { mutableFloatStateOf(0.85f) }

    var isProcessing by remember { mutableStateOf(false) }
    var compressedBytes by remember { mutableStateOf<ByteArray?>(null) }
    var compressedBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Update preset values
    fun updatePreset(preset: String) {
        selectedPreset = preset
        when (preset) {
            "high" -> { qualityPercent = 35; scaleRatio = 0.70f }
            "medium" -> { qualityPercent = 60; scaleRatio = 0.85f }
            "low" -> { qualityPercent = 85; scaleRatio = 1.0f }
        }
    }

    // Recompress image whenever quality or scale changes
    LaunchedEffect(qualityPercent, scaleRatio, bitmap) {
        isProcessing = true
        val result = repository.compressImage(bitmap, qualityPercent, scaleRatio)
        compressedBytes = result.first
        compressedBitmap = result.second
        isProcessing = false
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Compress Image",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Size Reduction Summary Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Estimated File Size",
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
                                text = "Original: ${formatBytes(originalSizeBytes)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.padding(end = 8.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = formatBytes(compSize),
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
                }

                // Compression Level Presets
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
                        label = { Text("High (-80%)") }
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

                // Fine Tuning Sliders
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "JPEG Quality: $qualityPercent%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = qualityPercent.toFloat(),
                        onValueChange = {
                            selectedPreset = "custom"
                            qualityPercent = it.toInt()
                        },
                        valueRange = 10f..100f
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Resolution Scale: ${(scaleRatio * 100).toInt()}%",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = scaleRatio,
                        onValueChange = {
                            selectedPreset = "custom"
                            scaleRatio = it
                        },
                        valueRange = 0.25f..1.0f
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val bmp = compressedBitmap ?: bitmap
                    val bytes = compressedBytes ?: ByteArray(0)
                    onSaveToGallery(bmp, bytes)
                    onDismissRequest()
                },
                enabled = !isProcessing && compressedBitmap != null
            ) {
                Text("Save to Gallery")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    val bmp = compressedBitmap ?: bitmap
                    val bytes = compressedBytes ?: ByteArray(0)
                    onApplyCompressed(bmp, bytes)
                    onDismissRequest()
                },
                enabled = !isProcessing && compressedBitmap != null
            ) {
                Text("Apply to View")
            }
        }
    )
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 KB"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val dec = DecimalFormat("#.##")
    return if (mb >= 1.0) "${dec.format(mb)} MB" else "${dec.format(kb)} KB"
}
