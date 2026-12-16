package com.pingu.image.ui.viewer.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.DecimalFormat

data class ImageFitBounds(
    val scale: Float,
    val drawWidth: Float,
    val drawHeight: Float,
    val offsetX: Float,
    val offsetY: Float
)

fun calculateImageFitBounds(
    containerWidth: Float,
    containerHeight: Float,
    imageWidth: Float,
    imageHeight: Float
): ImageFitBounds {
    if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
        return ImageFitBounds(1f, 0f, 0f, 0f, 0f)
    }
    val scale = minOf(containerWidth / imageWidth, containerHeight / imageHeight)
    val drawWidth = imageWidth * scale
    val drawHeight = imageHeight * scale
    return ImageFitBounds(
        scale = scale,
        drawWidth = drawWidth,
        drawHeight = drawHeight,
        offsetX = (containerWidth - drawWidth) / 2f,
        offsetY = (containerHeight - drawHeight) / 2f
    )
}

fun ImageFitBounds.contains(point: Offset): Boolean =
    drawWidth > 0f && drawHeight > 0f &&
        point.x in offsetX..(offsetX + drawWidth) &&
        point.y in offsetY..(offsetY + drawHeight)

fun ImageFitBounds.toNormalizedImagePoint(point: Offset): Offset {
    if (drawWidth <= 0f || drawHeight <= 0f) return Offset.Zero
    return Offset(
        x = ((point.x - offsetX) / drawWidth).coerceIn(0f, 1f),
        y = ((point.y - offsetY) / drawHeight).coerceIn(0f, 1f)
    )
}

fun ImageFitBounds.toCanvasPoint(point: Offset): Offset = Offset(
    x = offsetX + point.x * drawWidth,
    y = offsetY + point.y * drawHeight
)

fun formatByteSize(bytes: Long, zeroLabel: String = "0 KB"): String {
    if (bytes <= 0L) return zeroLabel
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

@Composable
fun ViewerOverlaySurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    alpha: Float = 0.78f,
    shadowElevation: Dp = 6.dp,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = Color.Black.copy(alpha = alpha),
        contentColor = Color.White,
        shadowElevation = shadowElevation,
        content = content
    )
}

@Composable
fun ViewerIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = Color.White
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f)
        )
    }
}

@Composable
fun OverlayBannerPill(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = Color.Black.copy(alpha = 0.75f),
    contentColor: Color = Color.White
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        contentColor = contentColor,
        shadowElevation = 4.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
fun OverlayActionBar(
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    cancelEnabled: Boolean = true,
    confirmEnabled: Boolean = true,
    middleContent: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(
            onClick = onCancel,
            enabled = cancelEnabled
        ) {
            Text("Cancel")
        }

        if (middleContent != null) {
            middleContent()
        }

        Button(
            onClick = onConfirm,
            enabled = confirmEnabled
        ) {
            Text(confirmText)
        }
    }
}

@Composable
fun InfoCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 16.dp,
    spacing: Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content
        )
    }
}
