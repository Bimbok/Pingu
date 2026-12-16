package com.pingu.image.ui.viewer.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.SlideshowConfig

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

                ToggleOptionRow(
                    title = "Shuffle",
                    subtitle = "Play images in random order",
                    checked = shuffle,
                    onCheckedChange = { shuffle = it }
                )

                ToggleOptionRow(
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSortOrderSelected(order) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentSortOrder == order,
                            onClick = { onSortOrderSelected(order) }
                        )
                        Text(
                            text = order.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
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

@Composable
private fun ToggleOptionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
