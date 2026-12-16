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
