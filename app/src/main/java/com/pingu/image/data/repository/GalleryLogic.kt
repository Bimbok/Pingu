package com.pingu.image.data.repository

import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.ImageData
import com.pingu.image.data.model.ImageFilter
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Sorts generic gallery items by [sortOrder] deterministically using [keySelector] as tie-breaker.
 */
fun <T> sortGalleryItems(
    items: List<T>,
    sortOrder: GallerySortOrder,
    dateSelector: (T) -> Long,
    nameSelector: (T) -> String,
    keySelector: (T) -> String
): List<T> {
    val comparator = when (sortOrder) {
        GallerySortOrder.NEWEST_FIRST -> compareByDescending(dateSelector).thenByDescending(keySelector)
        GallerySortOrder.OLDEST_FIRST -> compareBy(dateSelector).thenBy(keySelector)
        GallerySortOrder.FILENAME -> Comparator<T> { a, b ->
            val nameCmp = String.CASE_INSENSITIVE_ORDER.compare(nameSelector(a), nameSelector(b))
            if (nameCmp != 0) nameCmp else keySelector(a).compareTo(keySelector(b))
        }
    }
    return items.sortedWith(comparator)
}

fun sortGalleryImages(
    images: List<ImageData>,
    sortOrder: GallerySortOrder
): List<ImageData> = sortGalleryItems(
    items = images,
    sortOrder = sortOrder,
    dateSelector = { it.dateTakenEpoch },
    nameSelector = { it.displayName },
    keySelector = { it.uri.toString() }
)

data class SlideshowStepResult<T>(
    val nextItem: T?,
    val updatedVisited: Set<T>,
    val shouldStop: Boolean
)

/**
 * Computes the next item to display for a slideshow step given [shuffle], [repeat],
 * and the set of already [visitedItems] in the current cycle.
 */
fun <T> selectNextSlideshowItem(
    items: List<T>,
    currentItem: T?,
    visitedItems: Set<T>,
    shuffle: Boolean,
    repeat: Boolean,
    random: Random = Random.Default
): SlideshowStepResult<T> {
    if (items.isEmpty()) {
        return SlideshowStepResult(nextItem = null, updatedVisited = emptySet(), shouldStop = true)
    }

    if (items.size == 1) {
        val onlyItem = items.first()
        return if (repeat) {
            SlideshowStepResult(nextItem = onlyItem, updatedVisited = setOf(onlyItem), shouldStop = false)
        } else {
            SlideshowStepResult(nextItem = null, updatedVisited = setOf(onlyItem), shouldStop = true)
        }
    }

    if (!shuffle) {
        val currentIndex = items.indexOf(currentItem)
        val nextIndex = if (currentIndex == -1) 0 else currentIndex + 1
        return if (nextIndex < items.size) {
            SlideshowStepResult(
                nextItem = items[nextIndex],
                updatedVisited = visitedItems,
                shouldStop = false
            )
        } else if (repeat) {
            SlideshowStepResult(
                nextItem = items.first(),
                updatedVisited = visitedItems,
                shouldStop = false
            )
        } else {
            SlideshowStepResult(
                nextItem = null,
                updatedVisited = visitedItems,
                shouldStop = true
            )
        }
    }

    val updatedVisited = if (currentItem != null && currentItem in items) {
        visitedItems + currentItem
    } else {
        visitedItems
    }
    val unvisited = items.filter { it !in updatedVisited && it != currentItem }

    if (unvisited.isNotEmpty()) {
        val next = unvisited[random.nextInt(unvisited.size)]
        return SlideshowStepResult(
            nextItem = next,
            updatedVisited = updatedVisited,
            shouldStop = false
        )
    }

    if (!repeat) {
        return SlideshowStepResult(
            nextItem = null,
            updatedVisited = updatedVisited,
            shouldStop = true
        )
    }

    val resetCandidates = items.filter { it != currentItem }
    val next = resetCandidates[random.nextInt(resetCandidates.size)]
    val nextVisited = if (currentItem != null && currentItem in items) setOf(currentItem) else emptySet()
    return SlideshowStepResult(
        nextItem = next,
        updatedVisited = nextVisited,
        shouldStop = false
    )
}

/**
 * Builds a 4x5 Android ColorMatrix array applying [saturation], then [contrast] and [brightness].
 * - [brightness]: -1f..1f (0f = neutral, maps to -100..100 offset in 0..255 channel space)
 * - [contrast]: 0.2f..2f (1f = neutral, pivoted around 128)
 * - [saturation]: 0f..2f (1f = neutral)
 */
fun buildColorAdjustMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float
): FloatArray {
    val invSat = 1f - saturation
    val rWeight = 0.213f * invSat
    val gWeight = 0.715f * invSat
    val bWeight = 0.072f * invSat

    val translate = 128f * (1f - contrast) + (brightness * 100f)

    return floatArrayOf(
        contrast * (rWeight + saturation), contrast * gWeight, contrast * bWeight, 0f, translate,
        contrast * rWeight, contrast * (gWeight + saturation), contrast * bWeight, 0f, translate,
        contrast * rWeight, contrast * gWeight, contrast * (bWeight + saturation), 0f, translate,
        0f, 0f, 0f, 1f, 0f
    )
}

/**
 * Computes clamped exact export dimensions, preserving aspect ratio when [lockAspect] is enabled.
 */
fun calculateResizedDimensions(
    srcWidth: Int,
    srcHeight: Int,
    desiredWidth: Int,
    desiredHeight: Int,
    lockAspect: Boolean,
    widthChanged: Boolean,
    maxDimension: Int = 8192
): Pair<Int, Int> {
    if (srcWidth <= 0 || srcHeight <= 0) return 1 to 1
    if (!lockAspect) {
        return desiredWidth.coerceIn(1, maxDimension) to desiredHeight.coerceIn(1, maxDimension)
    }
    val aspect = srcWidth.toFloat() / srcHeight.toFloat()
    return if (widthChanged) {
        val w = desiredWidth.coerceIn(1, maxDimension)
        val h = (w / aspect).toInt().coerceIn(1, maxDimension)
        w to h
    } else {
        val h = desiredHeight.coerceIn(1, maxDimension)
        val w = (h * aspect).toInt().coerceIn(1, maxDimension)
        w to h
    }
}

/**
 * Returns a 4x5 Android ColorMatrix for matrix-based [ImageFilter] presets, or null for pixel-based filters.
 */
fun buildFilterColorMatrix(filter: ImageFilter): FloatArray? = when (filter) {
    ImageFilter.AUTO_VIVID -> buildColorAdjustMatrix(brightness = 0.04f, contrast = 1.18f, saturation = 1.28f)
    ImageFilter.HIGH_CONTRAST -> buildColorAdjustMatrix(brightness = 0.02f, contrast = 1.45f, saturation = 1.05f)
    ImageFilter.WARM -> floatArrayOf(
        1.10f, 0f, 0f, 0f, 10f,
        0f, 1.03f, 0f, 0f, 4f,
        0f, 0f, 0.88f, 0f, -8f,
        0f, 0f, 0f, 1f, 0f
    )
    ImageFilter.COOL -> floatArrayOf(
        0.90f, 0f, 0f, 0f, -6f,
        0f, 1.00f, 0f, 0f, 2f,
        0f, 0f, 1.12f, 0f, 12f,
        0f, 0f, 0f, 1f, 0f
    )
    ImageFilter.SEPIA -> floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
    ImageFilter.INVERT -> floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f
    )
    else -> null
}

/**
 * Normalizes a single 0..255 channel value against local estimated paper background [bgValue],
 * removing shadows and boosting readability on paper tones.
 */
fun normalizeDocumentChannel(pixelValue: Int, bgValue: Int): Int {
    val safeBg = bgValue.coerceAtLeast(24)
    val normalized = ((pixelValue * 255f) / safeBg).coerceIn(0f, 255f)
    return when {
        normalized >= 205f -> 255
        normalized <= 60f -> (normalized * 0.70f).toInt().coerceIn(0, 255)
        else -> (((normalized - 60f) / 145f) * 213f + 42f).toInt().coerceIn(0, 255)
    }
}

/**
 * Converts normalized luminance (0..255) into crisp anti-aliased black-and-white document tone.
 */
fun thresholdDocumentBw(luminance: Int): Int = when {
    luminance >= 182 -> 255
    luminance <= 122 -> 0
    else -> (((luminance - 122) * 255f) / 60f).toInt().coerceIn(0, 255)
}

/**
 * Returns true if any pixel in [pixels] has non-opaque alpha (< 255), checking corners first.
 */
fun hasTransparentAlpha(pixels: IntArray, width: Int, height: Int): Boolean {
    if (pixels.isEmpty() || width <= 0 || height <= 0) return false
    val corners = intArrayOf(
        0,
        (width - 1).coerceAtLeast(0),
        ((height - 1) * width).coerceAtLeast(0),
        (height * width - 1).coerceAtLeast(0)
    )
    for (idx in corners) {
        if (idx in pixels.indices && ((pixels[idx] ushr 24) and 0xFF) < 255) {
            return true
        }
    }
    val step = maxOf(1, pixels.size / 4096)
    var i = 0
    while (i < pixels.size) {
        if (((pixels[i] ushr 24) and 0xFF) < 255) {
            return true
        }
        i += step
    }
    return false
}

/**
 * Computes corner radius in pixels from [radiusFraction] (0f..1f) relative to half of the shorter side.
 */
fun computeRoundedCornerRadius(width: Float, height: Float, radiusFraction: Float): Float {
    if (width <= 0f || height <= 0f) return 0f
    return (minOf(width, height) / 2f) * radiusFraction.coerceIn(0f, 1f)
}

data class ArrowHeadPoints(
    val leftX: Float,
    val leftY: Float,
    val rightX: Float,
    val rightY: Float
)

/**
 * Computes the two arrowhead wing endpoints for a vector from (startX, startY) to (endX, endY).
 */
fun computeArrowHeadPoints(
    startX: Float,
    startY: Float,
    endX: Float,
    endY: Float,
    strokePx: Float
): ArrowHeadPoints? {
    val dx = endX - startX
    val dy = endY - startY
    val length = hypot(dx, dy)
    if (length < 2f) return null

    val ux = dx / length
    val uy = dy / length
    val headLength = minOf(length * 0.45f, maxOf(14f, strokePx * 3.4f))
    val backX = ux * headLength * 0.866f
    val backY = uy * headLength * 0.866f
    val perpX = -uy * headLength * 0.5f
    val perpY = ux * headLength * 0.5f

    return ArrowHeadPoints(
        leftX = endX - backX + perpX,
        leftY = endY - backY + perpY,
        rightX = endX - backX - perpX,
        rightY = endY - backY - perpY
    )
}

/**
 * Computes horizontal and vertical spacing in pixels for tiled watermarks.
 */
fun computeWatermarkTileStep(
    textWidth: Float,
    textSizePx: Float,
    minImageDim: Float
): Pair<Float, Float> {
    val stepX = maxOf(textWidth * 1.45f, textSizePx * 4f, 48f)
    val stepY = maxOf(textSizePx * 3.2f, minImageDim * 0.16f, 48f)
    return stepX to stepY
}



