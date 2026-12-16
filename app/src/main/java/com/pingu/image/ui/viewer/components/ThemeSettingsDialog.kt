package com.pingu.image.ui.viewer.components

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

enum class ThemeMode(val label: String) {
    SYSTEM("Follow System Default"),
    LIGHT("Light Theme"),
    DARK("Dark Theme")
}

@Composable
fun ThemeSettingsDialog(
    currentThemeMode: ThemeMode,
    isDynamicColorEnabled: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onDismissRequest: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = {
            Text(
                text = "Material You Themeing",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    SwitchOptionRow(
                        title = "Dynamic Colors (Material You)",
                        subtitle = "Use colors extracted from device wallpaper",
                        checked = isDynamicColorEnabled,
                        onCheckedChange = onDynamicColorToggle
                    )
                }

                Text(
                    text = "App Theme Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        RadioOptionRow(
                            label = mode.label,
                            selected = currentThemeMode == mode,
                            onClick = { onThemeModeChange(mode) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text("Done")
            }
        }
    )
}
