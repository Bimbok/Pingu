package com.pingu.image.ui.viewer.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pingu.image.data.model.ImageMetadata
import java.text.DecimalFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageDetailsSheet(
    metadata: ImageMetadata?,
    sheetState: SheetState,
    onDismissRequest: () -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = sheetState
    ) {
        if (metadata == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No Metadata Available",
                    style = MaterialTheme.typography.titleMedium
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header Title
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = metadata.fileName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatFileSize(metadata.fileSizeBytes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            copyMetadataToClipboard(context, metadata)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Metadata",
                            modifier = Modifier.padding(end = 6.dp)
                        )
                        Text("Copy Info")
                    }
                }

                // Card 1: File & Resolution Details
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SectionHeader(icon = Icons.Default.Description, title = "File Specifications")

                        DetailRow("Resolution", "${metadata.width} × ${metadata.height} px")
                        DetailRow("Megapixels", "${DecimalFormat("#.##").format(metadata.megapixels)} MP")
                        DetailRow("Format / MIME", metadata.mimeType)
                        if (metadata.orientation != null) {
                            DetailRow("EXIF Orientation", metadata.orientation)
                        }
                    }
                }

                // Card 2: Camera EXIF Specs (If available)
                if (metadata.cameraMake != null || metadata.cameraModel != null || metadata.aperture != null) {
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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SectionHeader(icon = Icons.Default.CameraAlt, title = "Camera & Exposure")

                            if (metadata.cameraMake != null || metadata.cameraModel != null) {
                                DetailRow("Camera", "${metadata.cameraMake ?: ""} ${metadata.cameraModel ?: ""}".trim())
                            }
                            if (metadata.aperture != null) {
                                DetailRow("Aperture", metadata.aperture)
                            }
                            if (metadata.exposureTime != null) {
                                DetailRow("Shutter Speed", metadata.exposureTime)
                            }
                            if (metadata.iso != null) {
                                DetailRow("ISO Speed", metadata.iso)
                            }
                            if (metadata.focalLength != null) {
                                DetailRow("Focal Length", metadata.focalLength)
                            }
                            if (metadata.flash != null) {
                                DetailRow("Flash", metadata.flash)
                            }
                        }
                    }
                }

                // Card 3: Date & Location Info
                if (metadata.dateTaken.isNotEmpty() || (metadata.latitude != null && metadata.longitude != null)) {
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
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (metadata.dateTaken.isNotEmpty()) {
                                SectionHeader(icon = Icons.Default.Schedule, title = "Timestamp")
                                DetailRow("Date Taken", metadata.dateTaken)
                            }

                            if (metadata.latitude != null && metadata.longitude != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                SectionHeader(icon = Icons.Default.LocationOn, title = "GPS Location")
                                DetailRow("Coordinates", "${metadata.latitude}, ${metadata.longitude}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "Unknown size"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    val dec = DecimalFormat("#.##")
    return when {
        gb >= 1.0 -> "${dec.format(gb)} GB"
        mb >= 1.0 -> "${dec.format(mb)} MB"
        else -> "${dec.format(kb)} KB"
    }
}

private fun copyMetadataToClipboard(context: Context, meta: ImageMetadata) {
    val text = buildString {
        appendLine("--- Image Details ---")
        appendLine("File: ${meta.fileName}")
        appendLine("Size: ${formatFileSize(meta.fileSizeBytes)}")
        appendLine("Resolution: ${meta.width} x ${meta.height} (${DecimalFormat("#.##").format(meta.megapixels)} MP)")
        appendLine("Format: ${meta.mimeType}")
        if (!meta.dateTaken.isNullOrEmpty()) appendLine("Date: ${meta.dateTaken}")
        if (!meta.cameraMake.isNullOrEmpty() || !meta.cameraModel.isNullOrEmpty()) {
            appendLine("Camera: ${meta.cameraMake ?: ""} ${meta.cameraModel ?: ""}".trim())
        }
        if (!meta.aperture.isNullOrEmpty()) appendLine("Aperture: ${meta.aperture}")
        if (!meta.exposureTime.isNullOrEmpty()) appendLine("Shutter: ${meta.exposureTime}")
        if (!meta.iso.isNullOrEmpty()) appendLine("ISO: ${meta.iso}")
        if (meta.latitude != null && meta.longitude != null) {
            appendLine("Location: ${meta.latitude}, ${meta.longitude}")
        }
    }

    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Image Info", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Copied image details to clipboard", Toast.LENGTH_SHORT).show()
}
