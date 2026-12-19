package com.pingu.image.ui.viewer.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BrandingWatermark
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

data class ToolItem(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsMenuSheet(
    sheetState: SheetState,
    canUndo: Boolean,
    canRedo: Boolean,
    onCompressClick: () -> Unit,
    onShapeCropClick: () -> Unit,
    onLassoCropClick: () -> Unit,
    onMarkupClick: () -> Unit,
    onAdjustClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onWatermarkClick: () -> Unit,
    onUndoClick: () -> Unit,
    onRedoClick: () -> Unit,
    onCompareClick: () -> Unit,
    onRotateLeftClick: () -> Unit,
    onRotateRightClick: () -> Unit,
    onMirrorClick: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val tools = listOf(
        ToolItem("markup", "Mark & Write", Icons.Default.Edit, true, onMarkupClick),
        ToolItem("filters", "Filters", Icons.Default.AutoFixHigh, true, onFiltersClick),
        ToolItem("adjust", "Adjust", Icons.Default.Tune, true, onAdjustClick),
        ToolItem("watermark", "Watermark", Icons.AutoMirrored.Filled.BrandingWatermark, true, onWatermarkClick),
        ToolItem("shape_crop", "Shape Crop", Icons.Default.Crop, true, onShapeCropClick),
        ToolItem("lasso_crop", "Lasso Crop", Icons.Default.Draw, true, onLassoCropClick),
        ToolItem("compress", "Compress", Icons.Default.Compress, true, onCompressClick),
        ToolItem("undo", "Undo", Icons.AutoMirrored.Filled.Undo, canUndo, onUndoClick),
        ToolItem("redo", "Redo", Icons.AutoMirrored.Filled.Redo, canRedo, onRedoClick),
        ToolItem("compare", "Compare", Icons.Default.Compare, canUndo, onCompareClick),
        ToolItem("rotate_left", "Rotate Left", Icons.AutoMirrored.Filled.RotateLeft, true, onRotateLeftClick),
        ToolItem("rotate_right", "Rotate Right", Icons.AutoMirrored.Filled.RotateRight, true, onRotateRightClick),
        ToolItem("mirror", "Mirror", Icons.Default.Flip, true, onMirrorClick)
    )

    ViewerModalSheet(
        title = "IMAGE UTILITY TOOLS",
        sheetState = sheetState,
        onDismissRequest = onDismissRequest,
        centerTitle = true
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            items(tools, key = { it.id }) { tool ->
                ToolGridCell(tool = tool, onDismiss = onDismissRequest)
            }
        }
    }
}

@Composable
private fun ToolGridCell(tool: ToolItem, onDismiss: () -> Unit) {
    val contentAlpha = if (tool.enabled) 1f else 0.35f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = tool.enabled) {
                onDismiss()
                tool.onClick()
            }
            .padding(vertical = 6.dp)
    ) {
        Icon(
            imageVector = tool.icon,
            contentDescription = tool.title,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            modifier = Modifier.size(28.dp)
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = tool.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
