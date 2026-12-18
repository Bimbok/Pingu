package com.pingu.image.data.repository

import com.pingu.image.data.model.ExportImageFormat
import com.pingu.image.data.model.FilterCategory
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.ImageFilter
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

    @Test
    fun `buildColorAdjustMatrix returns identity when neutral`() {
        val m = buildColorAdjustMatrix(brightness = 0f, contrast = 1f, saturation = 1f)
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        assertEquals(20, m.size)
        for (i in m.indices) {
            assertEquals(identity[i], m[i], 0.0001f)
        }
    }

    @Test
    fun `buildColorAdjustMatrix applies brightness offset and grayscale at zero saturation`() {
        val m = buildColorAdjustMatrix(brightness = 0.5f, contrast = 1f, saturation = 0f)
        assertEquals(0.213f, m[0], 0.0001f)
        assertEquals(0.715f, m[1], 0.0001f)
        assertEquals(0.072f, m[2], 0.0001f)
        assertEquals(50f, m[4], 0.0001f)
        assertEquals(50f, m[9], 0.0001f)
        assertEquals(50f, m[14], 0.0001f)
    }

    @Test
    fun `calculateResizedDimensions preserves aspect when locked`() {
        val (w1, h1) = calculateResizedDimensions(
            srcWidth = 2000,
            srcHeight = 1000,
            desiredWidth = 800,
            desiredHeight = 999,
            lockAspect = true,
            widthChanged = true
        )
        assertEquals(800, w1)
        assertEquals(400, h1)

        val (w2, h2) = calculateResizedDimensions(
            srcWidth = 2000,
            srcHeight = 1000,
            desiredWidth = 999,
            desiredHeight = 600,
            lockAspect = true,
            widthChanged = false
        )
        assertEquals(1200, w2)
        assertEquals(600, h2)
    }

    @Test
    fun `calculateResizedDimensions allows exact free dimensions when unlocked`() {
        val (w, h) = calculateResizedDimensions(
            srcWidth = 2000,
            srcHeight = 1000,
            desiredWidth = 512,
            desiredHeight = 512,
            lockAspect = false,
            widthChanged = true
        )
        assertEquals(512, w)
        assertEquals(512, h)
    }

    @Test
    fun `export formats cover jpeg png and webp`() {
        assertEquals(
            listOf(ExportImageFormat.JPEG, ExportImageFormat.PNG, ExportImageFormat.WEBP),
            ExportImageFormat.entries
        )
    }

    @Test
    fun `formatFromMimeType maps png webp and defaults to jpeg`() {
        assertEquals(ExportImageFormat.PNG, formatFromMimeType("image/png"))
        assertEquals(ExportImageFormat.WEBP, formatFromMimeType("image/webp"))
        assertEquals(ExportImageFormat.JPEG, formatFromMimeType("image/jpeg"))
        assertEquals(ExportImageFormat.JPEG, formatFromMimeType(null))
        assertEquals(ExportImageFormat.JPEG, formatFromMimeType("image/*"))
    }

    @Test
    fun `normalizeDocumentChannel whitens shadowed paper and keeps dark ink dark`() {
        assertEquals(255, normalizeDocumentChannel(pixelValue = 110, bgValue = 110))
        val ink = normalizeDocumentChannel(pixelValue = 25, bgValue = 110)
        assertTrue(ink < 50)
    }

    @Test
    fun `thresholdDocumentBw produces crisp black and white with smooth edge ramp`() {
        assertEquals(255, thresholdDocumentBw(200))
        assertEquals(0, thresholdDocumentBw(100))
        val mid = thresholdDocumentBw(152)
        assertTrue(mid in 1..254)
    }

    @Test
    fun `buildFilterColorMatrix returns 4x5 matrix for matrix filters and null for pixel filters`() {
        assertNull(buildFilterColorMatrix(ImageFilter.ORIGINAL))
        assertNull(buildFilterColorMatrix(ImageFilter.DOC_CLEAN))
        assertNull(buildFilterColorMatrix(ImageFilter.DOC_BW))
        assertNull(buildFilterColorMatrix(ImageFilter.SHARPEN))

        val invert = buildFilterColorMatrix(ImageFilter.INVERT)!!
        assertEquals(20, invert.size)
        assertEquals(-1f, invert[0], 0.0001f)
        assertEquals(255f, invert[4], 0.0001f)

        val sepia = buildFilterColorMatrix(ImageFilter.SEPIA)!!
        assertEquals(20, sepia.size)
        assertEquals(0.393f, sepia[0], 0.0001f)
    }

    @Test
    fun `image filters include document and photo presets`() {
        assertTrue(ImageFilter.entries.any { it.category == FilterCategory.DOCUMENT })
        assertTrue(ImageFilter.entries.any { it.category == FilterCategory.PHOTO })
    }

    @Test
    fun `hasTransparentAlpha detects transparent corners and ignores opaque pixels`() {
        val opaque = IntArray(16) { 0xFF112233.toInt() }
        assertFalse(hasTransparentAlpha(opaque, 4, 4))

        val transparentCorner = IntArray(16) { 0xFF112233.toInt() }.apply {
            this[0] = 0x00000000
        }
        assertTrue(hasTransparentAlpha(transparentCorner, 4, 4))

        val semiTransparentCenter = IntArray(16) { 0xFF112233.toInt() }.apply {
            this[5] = 0x80112233.toInt()
        }
        assertTrue(hasTransparentAlpha(semiTransparentCenter, 4, 4))
    }

    @Test
    fun `computeRoundedCornerRadius scales half of shorter side and clamps bounds`() {
        assertEquals(0f, computeRoundedCornerRadius(400f, 200f, 0f), 0.0001f)
        assertEquals(25f, computeRoundedCornerRadius(400f, 200f, 0.25f), 0.0001f)
        assertEquals(100f, computeRoundedCornerRadius(400f, 200f, 1.5f), 0.0001f)
        assertEquals(0f, computeRoundedCornerRadius(0f, 200f, 0.5f), 0.0001f)
    }

    @Test
    fun `computeArrowHeadPoints returns symmetric wings behind endpoint`() {
        val head = computeArrowHeadPoints(0f, 0f, 100f, 0f, strokePx = 10f)!!
        assertTrue(head.leftX < 100f && head.rightX < 100f)
        assertEquals(head.leftX, head.rightX, 0.001f)
        assertEquals(-head.rightY, head.leftY, 0.001f)

        val shortHead = computeArrowHeadPoints(0f, 0f, 5f, 0f, strokePx = 10f)!!
        assertTrue(shortHead.leftX in 0f..5f && shortHead.rightX in 0f..5f)
        assertNull(computeArrowHeadPoints(10f, 10f, 10.5f, 10.5f, strokePx = 10f))
    }

    @Test
    fun `computeWatermarkTileStep enforces minimum tile spacing`() {
        val (wideX, wideY) = computeWatermarkTileStep(textWidth = 200f, textSizePx = 30f, minImageDim = 1000f)
        assertEquals(290f, wideX, 0.01f)
        assertEquals(160f, wideY, 0.01f)

        val (tinyX, tinyY) = computeWatermarkTileStep(textWidth = 5f, textSizePx = 4f, minImageDim = 100f)
        assertEquals(48f, tinyX, 0.01f)
        assertEquals(48f, tinyY, 0.01f)
    }
}
