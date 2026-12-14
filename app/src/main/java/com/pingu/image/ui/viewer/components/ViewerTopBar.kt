package com.pingu.image.ui.viewer.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun ViewerTopBar(
    visible: Boolean,
    title: String,
    onBackClick: () -> Unit,
    onThemeClick: () -> Unit,
    onSlideshowToggle: () -> Unit,
    isSlideshowActive: Boolean,
    onSetAsWallpaper: () -> Unit,
    onPickImageClick: () -> Unit,
    canDelete: Boolean,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        var menuExpanded by remember { mutableStateOf(false) }

        ViewerOverlaySurface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            alpha = 0.70f
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ViewerIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBackClick
                )

                Text(
                    text = title.ifEmpty { "Pingu Viewer" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )

                ViewerIconButton(
                    icon = Icons.Default.Palette,
                    contentDescription = "Theme Settings",
                    onClick = onThemeClick
                )

                BoxMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onMenuClick = { menuExpanded = true },
                    onSlideshowToggle = onSlideshowToggle,
                    isSlideshowActive = isSlideshowActive,
                    onSetAsWallpaper = onSetAsWallpaper,
                    onPickImageClick = onPickImageClick,
                    canDelete = canDelete,
                    onDeleteClick = onDeleteClick
                )
            }
        }
    }
}

@Composable
private fun BoxMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onMenuClick: () -> Unit,
    onSlideshowToggle: () -> Unit,
    isSlideshowActive: Boolean,
    onSetAsWallpaper: () -> Unit,
    onPickImageClick: () -> Unit,
    canDelete: Boolean,
    onDeleteClick: () -> Unit
) {
    Box {
        ViewerIconButton(
            icon = Icons.Default.MoreVert,
            contentDescription = "More Options",
            onClick = onMenuClick
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = onDismiss
        ) {
            DropdownMenuItem(
                text = { Text("Pick Image") },
                leadingIcon = {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                },
                onClick = {
                    onDismiss()
                    onPickImageClick()
                }
            )

            DropdownMenuItem(
                text = {
                    Text(if (isSlideshowActive) "Stop Slideshow" else "Start Slideshow")
                },
                leadingIcon = {
                    Icon(Icons.Default.Slideshow, contentDescription = null)
                },
                onClick = {
                    onDismiss()
                    onSlideshowToggle()
                }
            )

            DropdownMenuItem(
                text = { Text("Use as Wallpaper") },
                leadingIcon = {
                    Icon(Icons.Default.Wallpaper, contentDescription = null)
                },
                onClick = {
                    onDismiss()
                    onSetAsWallpaper()
                }
            )

            DropdownMenuItem(
                text = { Text("Delete") },
                leadingIcon = {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                },
                enabled = canDelete,
                onClick = {
                    onDismiss()
                    onDeleteClick()
                }
            )
        }
    }
}
