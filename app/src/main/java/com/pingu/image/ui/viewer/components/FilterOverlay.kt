package com.pingu.image.ui.viewer.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.pingu.image.data.model.FilterCategory
import com.pingu.image.data.model.ImageFilter
import com.pingu.image.data.repository.ImageFilterEngine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class FilterTab(val label: String, val category: FilterCategory?) {
    ALL("All", null),
    DOCUMENT("Document", FilterCategory.DOCUMENT),
    PHOTO("Photo", FilterCategory.PHOTO)
}

@Composable
fun FilterOverlay(
    bitmap: Bitmap,
    onFilterApplied: (Bitmap, ImageFilter) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(FilterTab.ALL) }
    var selectedFilter by remember(bitmap) { mutableStateOf(ImageFilter.ORIGINAL) }
    var intensity by remember(bitmap) { mutableFloatStateOf(1f) }
    var isHoldingCompare by remember { mutableStateOf(false) }
    var isRenderingPreview by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }

    var basePreviewBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }
    var baseThumbBitmap by remember(bitmap) { mutableStateOf<Bitmap?>(null) }
    val previewCache = remember(bitmap) { mutableStateMapOf<ImageFilter, Bitmap>() }
    val thumbCache = remember(bitmap) { mutableStateMapOf<ImageFilter, ImageBitmap>() }
    val rawThumbBitmaps = remember(bitmap) { mutableListOf<Bitmap>() }

    LaunchedEffect(bitmap) {
        val preview = ImageFilterEngine.createScaledPreview(bitmap, maxDimension = 1080)
        val thumb = ImageFilterEngine.createScaledPreview(bitmap, maxDimension = 144)
        basePreviewBitmap = preview
        baseThumbBitmap = thumb
        previewCache[ImageFilter.ORIGINAL] = preview
        thumbCache[ImageFilter.ORIGINAL] = thumb.asImageBitmap()
    }

    LaunchedEffect(selectedFilter, basePreviewBitmap) {
        val base = basePreviewBitmap ?: return@LaunchedEffect
        if (selectedFilter != ImageFilter.ORIGINAL && previewCache[selectedFilter] == null) {
            isRenderingPreview = true
            val filtered = ImageFilterEngine.applyFilter(base, selectedFilter, intensity = 1f)
            previewCache[selectedFilter] = filtered
            isRenderingPreview = false
        }
    }

    DisposableEffect(bitmap) {
        onDispose {
            previewCache.values.forEach { cached ->
                if (cached !== bitmap && cached !== basePreviewBitmap && !cached.isRecycled) {
                    cached.recycle()
                }
            }
            previewCache.clear()
            rawThumbBitmaps.forEach { thumb ->
                if (thumb !== bitmap && thumb !== baseThumbBitmap && !thumb.isRecycled) {
                    thumb.recycle()
                }
            }
            rawThumbBitmaps.clear()
            basePreviewBitmap?.let { if (it !== bitmap && !it.isRecycled) it.recycle() }
            baseThumbBitmap?.let { if (it !== bitmap && !it.isRecycled) it.recycle() }
        }
    }

    val visibleFilters = remember(selectedTab) {
        val cat = selectedTab.category
        if (cat == null) {
            ImageFilter.entries
        } else {
            listOf(ImageFilter.ORIGINAL) + ImageFilter.entries.filter { it.category == cat }
        }
    }

    val baseImageBitmap = remember(basePreviewBitmap) { basePreviewBitmap?.asImageBitmap() }
    val activeEffectBitmap = previewCache[selectedFilter]
    val activeEffectImageBitmap = remember(activeEffectBitmap) { activeEffectBitmap?.asImageBitmap() }
    val isModified = selectedFilter != ImageFilter.ORIGINAL && intensity > 0.005f

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            if (baseImageBitmap != null) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(selectedFilter) {
                            detectTapGestures(
                                onPress = {
                                    if (selectedFilter != ImageFilter.ORIGINAL) {
                                        isHoldingCompare = true
                                        try {
                                            awaitRelease()
                                        } finally {
                                            isHoldingCompare = false
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    val bounds = calculateImageFitBounds(
                        containerWidth = size.width,
                        containerHeight = size.height,
                        imageWidth = baseImageBitmap.width.toFloat(),
                        imageHeight = baseImageBitmap.height.toFloat()
                    )
                    drawFittedImage(baseImageBitmap, bounds)

                    if (!isHoldingCompare &&
                        selectedFilter != ImageFilter.ORIGINAL &&
                        activeEffectImageBitmap != null &&
                        intensity > 0.005f
                    ) {
                        drawImage(
                            image = activeEffectImageBitmap,
                            dstOffset = IntOffset(bounds.offsetX.toInt(), bounds.offsetY.toInt()),
                            dstSize = IntSize(bounds.drawWidth.toInt(), bounds.drawHeight.toInt()),
                            alpha = intensity.coerceIn(0f, 1f)
                        )
                    }
                }
            }

            if (isHoldingCompare) {
                OverlayBannerPill(
                    text = "ORIGINAL",
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                )
            } else if (isRenderingPreview || baseImageBitmap == null) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }

        ViewerOverlaySurface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            alpha = 0.84f
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterTab.entries.forEach { tab ->
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = { Text(tab.label) }
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(visibleFilters, key = { it.name }) { filter ->
                        val thumb = thumbCache[filter]
                        LaunchedEffect(filter, baseThumbBitmap) {
                            val baseThumb = baseThumbBitmap ?: return@LaunchedEffect
                            if (thumbCache[filter] == null) {
                                val rendered = ImageFilterEngine.applyFilter(baseThumb, filter, intensity = 1f)
                                if (rendered !== baseThumb) {
                                    rawThumbBitmaps.add(rendered)
                                }
                                thumbCache[filter] = rendered.asImageBitmap()
                            }
                        }

                        FilterPresetCard(
                            label = filter.label,
                            thumbnail = thumb,
                            selected = selectedFilter == filter,
                            onClick = {
                                selectedFilter = filter
                                if (filter != ImageFilter.ORIGINAL && intensity <= 0.05f) {
                                    intensity = 1f
                                }
                            }
                        )
                    }
                }

                if (selectedFilter != ImageFilter.ORIGINAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Intensity ${(intensity * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                        Slider(
                            value = intensity,
                            onValueChange = { intensity = it },
                            valueRange = 0f..1f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                OverlayActionBar(
                    confirmText = if (isApplying) "Applying..." else "Apply",
                    cancelEnabled = !isApplying,
                    confirmEnabled = isModified && !isApplying,
                    onCancel = onCancel,
                    onConfirm = {
                        if (!isModified || isApplying) return@OverlayActionBar
                        isApplying = true
                        scope.launch {
                            val updated = ImageFilterEngine.applyFilter(
                                source = bitmap,
                                filter = selectedFilter,
                                intensity = intensity
                            )
                            isApplying = false
                            onFilterApplied(updated, selectedFilter)
                        }
                    },
                    middleContent = {
                        OutlinedButton(
                            onClick = {
                                selectedFilter = ImageFilter.ORIGINAL
                                intensity = 1f
                            },
                            enabled = isModified && !isApplying
                        ) {
                            Text("Reset")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun FilterPresetCard(
    label: String,
    thumbnail: ImageBitmap?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(shape)
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.1f))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}
