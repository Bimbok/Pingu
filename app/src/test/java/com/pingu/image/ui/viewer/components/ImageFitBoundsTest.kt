package com.pingu.image.ui.viewer.components

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageFitBoundsTest {

    @Test
    fun `landscape image center excludes vertical letterbox offset`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 2000f,
            imageHeight = 1000f
        )

        assertEquals(750f, bounds.offsetY, TOLERANCE)
        val normalized = bounds.toNormalizedImagePoint(Offset(500f, 1000f))

        assertEquals(0.5f, normalized.x, TOLERANCE)
        assertEquals(0.5f, normalized.y, TOLERANCE)
    }

    @Test
    fun `portrait image center excludes horizontal letterbox offset`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 2000f,
            containerHeight = 1000f,
            imageWidth = 1000f,
            imageHeight = 2000f
        )

        assertEquals(750f, bounds.offsetX, TOLERANCE)
        val normalized = bounds.toNormalizedImagePoint(Offset(1000f, 500f))

        assertEquals(0.5f, normalized.x, TOLERANCE)
        assertEquals(0.5f, normalized.y, TOLERANCE)
    }

    @Test
    fun `image edges map to normalized crop edges`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 2000f,
            imageHeight = 1000f
        )

        val topLeft = bounds.toNormalizedImagePoint(Offset(0f, 750f))
        val bottomRight = bounds.toNormalizedImagePoint(Offset(1000f, 1250f))

        assertEquals(Offset.Zero, topLeft)
        assertEquals(1f, bottomRight.x, TOLERANCE)
        assertEquals(1f, bottomRight.y, TOLERANCE)
    }

    @Test
    fun `points dragged outside image are clamped to its edges`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 2000f,
            imageHeight = 1000f
        )

        val normalized = bounds.toNormalizedImagePoint(Offset(-100f, 2000f))

        assertEquals(Offset.Zero.x, normalized.x, TOLERANCE)
        assertEquals(1f, normalized.y, TOLERANCE)
    }

    @Test
    fun `black letterbox areas are not valid drag starts`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 1000f,
            containerHeight = 2000f,
            imageWidth = 2000f,
            imageHeight = 1000f
        )

        assertFalse(bounds.contains(Offset(500f, 100f)))
        assertFalse(bounds.contains(Offset(500f, 1900f)))
        assertTrue(bounds.contains(Offset(500f, 1000f)))
    }

    @Test
    fun `normalized point converts back to same canvas position`() {
        val bounds = calculateImageFitBounds(
            containerWidth = 1080f,
            containerHeight = 2400f,
            imageWidth = 3000f,
            imageHeight = 2000f
        )
        val original = Offset(270f, 1200f)

        val restored = bounds.toCanvasPoint(bounds.toNormalizedImagePoint(original))

        assertEquals(original.x, restored.x, TOLERANCE)
        assertEquals(original.y, restored.y, TOLERANCE)
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
