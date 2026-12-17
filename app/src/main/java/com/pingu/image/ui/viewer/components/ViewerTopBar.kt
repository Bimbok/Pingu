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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Stop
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
    isFavorite: Boolean,
    canFavorite: Boolean,
    onFavoriteToggle: () -> Unit,
    showFavoritesOnly: Boolean,
    onFavoritesOnlyToggle: () -> Unit,
    isAlbumFiltered: Boolean,
    onAlbumsClick: () -> Unit,
    onSortClick: () -> Unit,
    onThemeClick: () -> Unit,
    onSlideshowToggle: () -> Unit,
    isSlideshowActive: Boolean,
    onDetailsClick: () -> Unit,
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
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title.ifEmpty { "Pingu Viewer" },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp)
                )

                ViewerIconButton(
                    icon = Icons.Default.FolderOpen,
                    contentDescription = "Albums",
                    onClick = onAlbumsClick,
                    tint = if (isAlbumFiltered) MaterialTheme.colorScheme.primary else Color.White
                )

                ViewerIconButton(
                    icon = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove from Favorites" else "Add to Favorites",
                    onClick = onFavoriteToggle,
                    enabled = canFavorite,
                    tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White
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
                    showFavoritesOnly = showFavoritesOnly,
                    onFavoritesOnlyToggle = onFavoritesOnlyToggle,
                    onAlbumsClick = onAlbumsClick,
                    onSortClick = onSortClick,
                    onSlideshowToggle = onSlideshowToggle,
                    isSlideshowActive = isSlideshowActive,
                    onDetailsClick = onDetailsClick,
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
    showFavoritesOnly: Boolean,
    onFavoritesOnlyToggle: () -> Unit,
    onAlbumsClick: () -> Unit,
    onSortClick: () -> Unit,
    onSlideshowToggle: () -> Unit,
    isSlideshowActive: Boolean,
    onDetailsClick: () -> Unit,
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
                text = { Text("Albums") },
                leadingIcon = {
                    Icon(Icons.Default.FolderOpen, contentDescription = null)
                },
                onClick = {
                    onDismiss()
                    onAlbumsClick()
                }
            )

            DropdownMenuItem(
                text = { Text("Favorites Only") },
                leadingIcon = {
                    Icon(
                        imageVector = if (showFavoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null
                    )
                },
                trailingIcon = if (showFavoritesOnly) {
                    { Icon(Icons.Default.Check, contentDescription = null) }
                } else {
                    null
                },
                onClick = {
                    onDismiss()
                    onFavoritesOnlyToggle()
                }
            )

            DropdownMenuItem(
                text = { Text("Sort Gallery") },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = null)
                },
                onClick = {
                    onDismiss()
                    onSortClick()
                }
            )

            DropdownMenuItem(
                text = {
                    Text(if (isSlideshowActive) "Stop Slideshow" else "Slideshow")
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isSlideshowActive) Icons.Default.Stop else Icons.Default.Slideshow,
                        contentDescription = null
                    )
                },
                onClick = {
                    onDismiss()
                    onSlideshowToggle()
                }
            )

            DropdownMenuItem(
                text = { Text("Details") },
                leadingIcon = {
                    Icon(Icons.Default.Info, contentDescription = null)
                },
                enabled = canDelete,
                onClick = {
                    onDismiss()
                    onDetailsClick()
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
