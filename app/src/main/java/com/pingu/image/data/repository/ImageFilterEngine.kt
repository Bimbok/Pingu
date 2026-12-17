package com.pingu.image.data.repository

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import com.pingu.image.data.model.ImageFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight, zero-dependency filter processor supporting document cleanup and photo tone filters.
 */
object ImageFilterEngine {

    suspend fun createScaledPreview(source: Bitmap, maxDimension: Int = 1080): Bitmap =
        withContext(Dispatchers.Default) {
            val w = source.width
            val h = source.height
            if (w <= maxDimension && h <= maxDimension) {
                return@withContext source
            }
            val scale = minOf(maxDimension.toFloat() / w, maxDimension.toFloat() / h)
            val targetW = (w * scale).toInt().coerceAtLeast(1)
            val targetH = (h * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }

    /**
     * Applies [filter] at [intensity] (0f..1f) onto a fresh bitmap (or returns [source] if neutral).
     */
    suspend fun applyFilter(
        source: Bitmap,
        filter: ImageFilter,
        intensity: Float = 1f
    ): Bitmap = withContext(Dispatchers.Default) {
        val clampedIntensity = intensity.coerceIn(0f, 1f)
        if (filter == ImageFilter.ORIGINAL || clampedIntensity <= 0.005f) {
            return@withContext source
        }

        val matrix = buildFilterColorMatrix(filter)
        val fullEffect = when {
            matrix != null -> applyMatrix(source, matrix)
            filter == ImageFilter.SHARPEN -> applySharpen(source)
            else -> applyDocumentFilter(source, filter)
        }

        if (clampedIntensity >= 0.995f) {
            return@withContext fullEffect
        }

        val blended = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(blended)
        val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = (clampedIntensity * 255f).toInt().coerceIn(0, 255)
        }
        canvas.drawBitmap(fullEffect, 0f, 0f, alphaPaint)
        if (fullEffect !== source) {
            fullEffect.recycle()
        }
        blended
    }

    private fun applyMatrix(source: Bitmap, matrixValues: FloatArray): Bitmap {
        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
        }
        canvas.drawBitmap(source, 0f, 0f, paint)
        return output
    }

    /**
     * Estimates local paper illumination via downscale + 3x3 max filter + blur,
     * then normalizes each pixel to remove shadows and boost document readability.
     */
    private fun applyDocumentFilter(source: Bitmap, filter: ImageFilter): Bitmap {
        val w = source.width
        val h = source.height
        val bgW = (w / 18).coerceIn(16, 128)
        val bgH = (h / 18).coerceIn(16, 128)

        val small = Bitmap.createScaledBitmap(source, bgW, bgH, true)
        val mutableBg = if (small.isMutable && small.config == Bitmap.Config.ARGB_8888) {
            small
        } else {
            small.copy(Bitmap.Config.ARGB_8888, true).also {
                if (small !== source) small.recycle()
            }
        }

        dilateBrightInPlace(mutableBg)
        ImageProcessingRepository.boxBlurInPlace(mutableBg, radius = 2)
        val upscaledBg = Bitmap.createScaledBitmap(mutableBg, w, h, true)
        if (mutableBg !== upscaledBg) mutableBg.recycle()

        val srcPixels = IntArray(w * h)
        val bgPixels = IntArray(w * h)
        source.getPixels(srcPixels, 0, w, 0, 0, w, h)
        upscaledBg.getPixels(bgPixels, 0, w, 0, 0, w, h)
        if (upscaledBg !== source) upscaledBg.recycle()

        for (i in srcPixels.indices) {
            val sp = srcPixels[i]
            val bp = bgPixels[i]
            val a = sp and 0xFF000000.toInt()
            val nr = normalizeDocumentChannel((sp ushr 16) and 0xFF, (bp ushr 16) and 0xFF)
            val ng = normalizeDocumentChannel((sp ushr 8) and 0xFF, (bp ushr 8) and 0xFF)
            val nb = normalizeDocumentChannel(sp and 0xFF, bp and 0xFF)

            srcPixels[i] = when (filter) {
                ImageFilter.DOC_CLEAN -> {
                    a or (nr shl 16) or (ng shl 8) or nb
                }
                ImageFilter.DOC_GRAYSCALE -> {
                    val lum = ((299 * nr + 587 * ng + 114 * nb) / 1000).coerceIn(0, 255)
                    a or (lum shl 16) or (lum shl 8) or lum
                }
                ImageFilter.DOC_BW -> {
                    val lum = ((299 * nr + 587 * ng + 114 * nb) / 1000).coerceIn(0, 255)
                    val bw = thresholdDocumentBw(lum)
                    a or (bw shl 16) or (bw shl 8) or bw
                }
                ImageFilter.MAGIC_COLOR -> {
                    val lum = (299f * nr + 587f * ng + 114f * nb) / 1000f
                    val mr = boostColorChannel(nr, lum)
                    val mg = boostColorChannel(ng, lum)
                    val mb = boostColorChannel(nb, lum)
                    a or (mr shl 16) or (mg shl 8) or mb
                }
                else -> sp
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(srcPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun boostColorChannel(channel: Int, lum: Float): Int {
        val saturated = lum + (channel - lum) * 1.40f
        val contrasted = 128f + (saturated - 128f) * 1.18f
        return contrasted.toInt().coerceIn(0, 255)
    }

    /**
     * 3x3 max filter on the small background bitmap so dark ink strokes don't pull down paper brightness.
     */
    private fun dilateBrightInPlace(bitmap: Bitmap) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        val out = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                var maxR = 0
                var maxG = 0
                var maxB = 0
                for (dy in -1..1) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val row = sy * w
                    for (dx in -1..1) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val p = pixels[row + sx]
                        val r = (p ushr 16) and 0xFF
                        val g = (p ushr 8) and 0xFF
                        val b = p and 0xFF
                        if (r > maxR) maxR = r
                        if (g > maxG) maxG = g
                        if (b > maxB) maxB = b
                    }
                }
                val centerA = pixels[y * w + x] and 0xFF000000.toInt()
                out[y * w + x] = centerA or (maxR shl 16) or (maxG shl 8) or maxB
            }
        }
        bitmap.setPixels(out, 0, w, 0, 0, w, h)
    }

    /**
     * Fast 3x3 unsharp detail enhancement to make text and fine edges crisper.
     */
    private fun applySharpen(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        if (w < 3 || h < 3) return source.copy(Bitmap.Config.ARGB_8888, false)

        val src = IntArray(w * h)
        val out = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)

        val amount = 0.85f
        for (y in 0 until h) {
            val yUp = (y - 1).coerceAtLeast(0) * w
            val yMid = y * w
            val yDown = (y + 1).coerceAtMost(h - 1) * w
            for (x in 0 until w) {
                val xLeft = (x - 1).coerceAtLeast(0)
                val xRight = (x + 1).coerceAtMost(w - 1)

                val c = src[yMid + x]
                val n = src[yUp + x]
                val s = src[yDown + x]
                val wPx = src[yMid + xLeft]
                val ePx = src[yMid + xRight]

                val a = c and 0xFF000000.toInt()
                val r = sharpenChannel(c, n, s, wPx, ePx, shift = 16, amount = amount)
                val g = sharpenChannel(c, n, s, wPx, ePx, shift = 8, amount = amount)
                val b = sharpenChannel(c, n, s, wPx, ePx, shift = 0, amount = amount)
                out[yMid + x] = a or (r shl 16) or (g shl 8) or b
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun sharpenChannel(
        c: Int,
        n: Int,
        s: Int,
        w: Int,
        e: Int,
        shift: Int,
        amount: Float
    ): Int {
        val center = (c ushr shift) and 0xFF
        val avg = (
            ((n ushr shift) and 0xFF) +
                ((s ushr shift) and 0xFF) +
                ((w ushr shift) and 0xFF) +
                ((e ushr shift) and 0xFF)
            ) / 4f
        return (center + amount * (center - avg)).toInt().coerceIn(0, 255)
    }
}
