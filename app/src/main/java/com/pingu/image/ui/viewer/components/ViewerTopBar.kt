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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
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
            onDismissRequest = onDismiss,
            offset = DpOffset(0.dp, 8.dp),
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 8.dp
        ) {
            ViewerDropdownItem(
                label = "Pick Image",
                icon = Icons.Default.AddPhotoAlternate,
                onClick = {
                    onDismiss()
                    onPickImageClick()
                }
            )

            ViewerDropdownItem(
                label = "Albums",
                icon = Icons.Default.FolderOpen,
                onClick = {
                    onDismiss()
                    onAlbumsClick()
                }
            )

            ViewerDropdownItem(
                label = "Favorites Only",
                icon = if (showFavoritesOnly) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                trailingIcon = if (showFavoritesOnly) Icons.Default.Check else null,
                onClick = {
                    onDismiss()
                    onFavoritesOnlyToggle()
                }
            )

            ViewerDropdownItem(
                label = "Sort Gallery",
                icon = Icons.AutoMirrored.Filled.Sort,
                onClick = {
                    onDismiss()
                    onSortClick()
                }
            )

            ViewerDropdownItem(
                label = if (isSlideshowActive) "Stop Slideshow" else "Slideshow",
                icon = if (isSlideshowActive) Icons.Default.Stop else Icons.Default.Slideshow,
                onClick = {
                    onDismiss()
                    onSlideshowToggle()
                }
            )

            ViewerDropdownItem(
                label = "Details",
                icon = Icons.Default.Info,
                enabled = canDelete,
                onClick = {
                    onDismiss()
                    onDetailsClick()
                }
            )

            ViewerDropdownItem(
                label = "Use as Wallpaper",
                icon = Icons.Default.Wallpaper,
                onClick = {
                    onDismiss()
                    onSetAsWallpaper()
                }
            )

            ViewerDropdownItem(
                label = "Delete",
                icon = Icons.Default.DeleteOutline,
                enabled = canDelete,
                onClick = {
                    onDismiss()
                    onDeleteClick()
                }
            )
        }
    }
}

@Composable
private fun ViewerDropdownItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    trailingIcon: ImageVector? = null
) {
    DropdownMenuItem(
        text = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        trailingIcon = trailingIcon?.let {
            { Icon(it, contentDescription = null) }
        },
        enabled = enabled,
        onClick = onClick,
        modifier = Modifier
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(14.dp))
    )
}
