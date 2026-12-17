package com.pingu.image.ui.viewer.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.SlideshowConfig

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveOptionsSheet(
    sheetState: SheetState,
    canOverwrite: Boolean,
    onSaveCopyClick: () -> Unit,
    onOverwriteClick: () -> Unit,
    onDismissRequest: () -> Unit
) {
    ViewerModalSheet(
        title = "SAVE OPTIONS",
        sheetState = sheetState,
        onDismissRequest = onDismissRequest
    ) {
        SheetActionItem(
            icon = Icons.Default.ContentCopy,
            title = "Save a copy",
            subtitle = "Save modified image to Pictures/Pingu",
            onClick = {
                onDismissRequest()
                onSaveCopyClick()
            }
        )
        SheetActionItem(
            icon = Icons.Default.Save,
            title = "Override current image",
            subtitle = if (canOverwrite) {
                "Replace the existing image file on device"
            } else {
                "Original file URI is unavailable for overwrite"
            },
            enabled = canOverwrite,
            onClick = {
                onDismissRequest()
                onOverwriteClick()
            }
        )
    }
}

@Composable
fun SlideshowSettingsDialog(
    initialConfig: SlideshowConfig,
    onStartSlideshow: (intervalSeconds: Int, shuffle: Boolean, repeat: Boolean) -> Unit,
    onDismissRequest: () -> Unit
) {
    var intervalSeconds by remember(initialConfig) { mutableIntStateOf(initialConfig.intervalSeconds) }
    var shuffle by remember(initialConfig) { mutableStateOf(initialConfig.shuffle) }
    var repeat by remember(initialConfig) { mutableStateOf(initialConfig.repeat) }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Slideshow",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Interval",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SlideshowConfig.INTERVAL_CHOICES.forEach { seconds ->
                            FilterChip(
                                selected = intervalSeconds == seconds,
                                onClick = { intervalSeconds = seconds },
                                label = { Text("${seconds}s") }
                            )
                        }
                    }
                }

                SwitchOptionRow(
                    title = "Shuffle",
                    subtitle = "Play images in random order",
                    checked = shuffle,
                    onCheckedChange = { shuffle = it }
                )

                SwitchOptionRow(
                    title = "Repeat",
                    subtitle = "Loop back after the last image",
                    checked = repeat,
                    onCheckedChange = { repeat = it }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onStartSlideshow(intervalSeconds, shuffle, repeat) }) {
                Text("Start")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun GallerySortDialog(
    currentSortOrder: GallerySortOrder,
    onSortOrderSelected: (GallerySortOrder) -> Unit,
    onDismissRequest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Sort Gallery",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GallerySortOrder.entries.forEach { order ->
                    RadioOptionRow(
                        label = order.label,
                        selected = currentSortOrder == order,
                        onClick = { onSortOrderSelected(order) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Close")
            }
        }
    )
}
