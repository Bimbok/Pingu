package com.pingu.image.data.repository

import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.SlideshowConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GalleryLogicTest {

    private data class TestItem(
        val id: String,
        val name: String,
        val dateEpoch: Long
    )

    private val sampleItems = listOf(
        TestItem(id = "1", name = "zebra.jpg", dateEpoch = 100L),
        TestItem(id = "2", name = "Alpha.png", dateEpoch = 300L),
        TestItem(id = "3", name = "beta.jpg", dateEpoch = 200L)
    )

    @Test
    fun `sortGalleryItems orders newest first`() {
        val sorted = sortGalleryItems(
            items = sampleItems,
            sortOrder = GallerySortOrder.NEWEST_FIRST,
            dateSelector = { it.dateEpoch },
            nameSelector = { it.name },
            keySelector = { it.id }
        )
        assertEquals(listOf("2", "3", "1"), sorted.map { it.id })
    }

    @Test
    fun `sortGalleryItems orders oldest first`() {
        val sorted = sortGalleryItems(
            items = sampleItems,
            sortOrder = GallerySortOrder.OLDEST_FIRST,
            dateSelector = { it.dateEpoch },
            nameSelector = { it.name },
            keySelector = { it.id }
        )
        assertEquals(listOf("1", "3", "2"), sorted.map { it.id })
    }

    @Test
    fun `sortGalleryItems orders by filename case-insensitively`() {
        val sorted = sortGalleryItems(
            items = sampleItems,
            sortOrder = GallerySortOrder.FILENAME,
            dateSelector = { it.dateEpoch },
            nameSelector = { it.name },
            keySelector = { it.id }
        )
        assertEquals(listOf("Alpha.png", "beta.jpg", "zebra.jpg"), sorted.map { it.name })
    }

    @Test
    fun `sequential slideshow with repeat wraps to start`() {
        val items = listOf("a", "b", "c")
        val step1 = selectNextSlideshowItem(items, "a", emptySet(), shuffle = false, repeat = true)
        assertEquals("b", step1.nextItem)
        assertFalse(step1.shouldStop)

        val step2 = selectNextSlideshowItem(items, "c", emptySet(), shuffle = false, repeat = true)
        assertEquals("a", step2.nextItem)
        assertFalse(step2.shouldStop)
    }

    @Test
    fun `sequential slideshow without repeat stops after last item`() {
        val items = listOf("a", "b", "c")
        val step = selectNextSlideshowItem(items, "c", emptySet(), shuffle = false, repeat = false)
        assertNull(step.nextItem)
        assertTrue(step.shouldStop)
    }

    @Test
    fun `shuffle slideshow without repeat visits all items once then stops`() {
        val items = listOf("a", "b", "c", "d")
        val random = Random(42)
        val seen = mutableListOf("a")
        var current: String? = "a"
        var visited = emptySet<String>()

        while (true) {
            val step = selectNextSlideshowItem(
                items = items,
                currentItem = current,
                visitedItems = visited,
                shuffle = true,
                repeat = false,
                random = random
            )
            if (step.shouldStop) break
            current = step.nextItem!!
            visited = step.updatedVisited
            seen.add(current)
        }

        assertEquals(items.toSet(), seen.toSet())
        assertEquals(items.size, seen.size)
    }

    @Test
    fun `shuffle slideshow with repeat continues without immediate duplicate`() {
        val items = listOf("a", "b", "c")
        val random = Random(7)
        var current = "a"
        var visited = emptySet<String>()

        repeat(10) {
            val step = selectNextSlideshowItem(
                items = items,
                currentItem = current,
                visitedItems = visited,
                shuffle = true,
                repeat = true,
                random = random
            )
            assertFalse(step.shouldStop)
            assertNotEquals(current, step.nextItem)
            current = step.nextItem!!
            visited = step.updatedVisited
        }
    }

    @Test
    fun `single item slideshow respects repeat flag`() {
        val repeatStep = selectNextSlideshowItem(listOf("only"), "only", emptySet(), shuffle = true, repeat = true)
        assertEquals("only", repeatStep.nextItem)
        assertFalse(repeatStep.shouldStop)

        val stopStep = selectNextSlideshowItem(listOf("only"), "only", emptySet(), shuffle = false, repeat = false)
        assertNull(stopStep.nextItem)
        assertTrue(stopStep.shouldStop)
    }

    @Test
    fun `empty list stops slideshow`() {
        val step = selectNextSlideshowItem(emptyList<String>(), null, emptySet(), shuffle = false, repeat = true)
        assertNull(step.nextItem)
        assertTrue(step.shouldStop)
    }

    @Test
    fun `slideshow intervals match required choices`() {
        assertEquals(listOf(2, 3, 5, 10), SlideshowConfig.INTERVAL_CHOICES)
    }
}
