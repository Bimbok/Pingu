package com.pingu.image.data.repository

import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.ImageData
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

