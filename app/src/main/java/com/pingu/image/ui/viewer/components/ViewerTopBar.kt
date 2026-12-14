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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
    onInfoClick: () -> Unit,
    onShareClick: () -> Unit,
    onThemeClick: () -> Unit,
    onSlideshowToggle: () -> Unit,
    isSlideshowActive: Boolean,
    onSetAsWallpaper: () -> Unit,
    onPickImageClick: () -> Unit,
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

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.70f),
            contentColor = Color.White,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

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

                IconButton(onClick = onThemeClick) {
                    Icon(
                        imageVector = Icons.Default.Palette,
                        contentDescription = "Theme Settings",
                        tint = Color.White
                    )
                }

                IconButton(onClick = onInfoClick) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Image Details",
                        tint = Color.White
                    )
                }

                IconButton(onClick = onShareClick) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share",
                        tint = Color.White
                    )
                }

                BoxMenu(
                    expanded = menuExpanded,
                    onDismiss = { menuExpanded = false },
                    onMenuClick = { menuExpanded = true },
                    onSlideshowToggle = onSlideshowToggle,
                    isSlideshowActive = isSlideshowActive,
                    onSetAsWallpaper = onSetAsWallpaper,
                    onPickImageClick = onPickImageClick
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
    onPickImageClick: () -> Unit
) {
    Box {
        IconButton(onClick = onMenuClick) {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "More Options",
                tint = Color.White
            )
        }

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
        }
    }
}
