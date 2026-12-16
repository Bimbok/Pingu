package com.pingu.image.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream

enum class CompressionLevel {
    LOW, MEDIUM, HIGH, CUSTOM
}

enum class MarkupTool {
    BLUR, PIXELATE, PEN, HIGHLIGHTER
}

data class MarkupStroke(
    val tool: MarkupTool,
    val points: List<Offset>, // Normalized 0f..1f relative to bitmap dimensions
    val colorArgb: Int,
    val strokeWidthRatio: Float // Relative to min(bitmap.width, bitmap.height)
)

class ImageProcessingRepository(private val context: Context) {

    /**
     * Compresses bitmap according to specified quality percentage (10..100) and scale ratio (0.25..1.0).
     * Returns Pair<CompressedByteArray, PreviewBitmap>
     */
    suspend fun compressImage(
        bitmap: Bitmap,
        qualityPercent: Int,
        scaleRatio: Float = 1.0f
    ): Pair<ByteArray, Bitmap> = withContext(Dispatchers.IO) {
        val targetWidth = (bitmap.width * scaleRatio).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scaleRatio).toInt().coerceAtLeast(1)

        val scaledBitmap = if (targetWidth != bitmap.width || targetHeight != bitmap.height) {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        val format = Bitmap.CompressFormat.JPEG
        scaledBitmap.compress(format, qualityPercent.coerceIn(5, 100), outputStream)
        val bytes = outputStream.toByteArray()

        val previewBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            ?: scaledBitmap

        if (scaledBitmap != bitmap && scaledBitmap != previewBitmap) {
            scaledBitmap.recycle()
        }

        Pair(bytes, previewBitmap)
    }

    /**
     * Crops a rectangular or circular shape from bitmap using normalized crop coordinates (0..1).
     */
    suspend fun cropShape(
        bitmap: Bitmap,
        rectFNorm: RectF,
        isCircle: Boolean = false
    ): Bitmap = withContext(Dispatchers.IO) {
        val left = (rectFNorm.left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val top = (rectFNorm.top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val right = (rectFNorm.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
        val bottom = (rectFNorm.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)

        val width = right - left
        val height = bottom - top

        val cropped = Bitmap.createBitmap(bitmap, left, top, width, height)

        if (!isCircle) return@withContext cropped

        // Apply Circle Mask
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val radius = minOf(width, height) / 2f
        canvas.drawCircle(width / 2f, height / 2f, radius, paint)

        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(cropped, 0f, 0f, paint)

        cropped.recycle()
        output
    }

    /**
     * Crops image along a freehand lasso path whose points are normalized to 0..1.
     */
    suspend fun cropLasso(
        bitmap: Bitmap,
        normalizedPoints: List<Offset>
    ): Bitmap = withContext(Dispatchers.IO) {
        if (normalizedPoints.size < 3) {
            return@withContext bitmap
        }

        val path = Path().apply {
            val first = normalizedPoints.first()
            moveTo(
                first.x.coerceIn(0f, 1f) * bitmap.width,
                first.y.coerceIn(0f, 1f) * bitmap.height
            )
            for (i in 1 until normalizedPoints.size) {
                val point = normalizedPoints[i]
                lineTo(
                    point.x.coerceIn(0f, 1f) * bitmap.width,
                    point.y.coerceIn(0f, 1f) * bitmap.height
                )
            }
            close()
        }

        // Compute path bounds
        val bounds = RectF()
        path.computeBounds(bounds, true)
        if (bounds.width() < 1f || bounds.height() < 1f) {
            return@withContext bitmap
        }

        val cropLeft = bounds.left.toInt().coerceIn(0, bitmap.width - 1)
        val cropTop = bounds.top.toInt().coerceIn(0, bitmap.height - 1)
        val cropRight = bounds.right.toInt().coerceIn(cropLeft + 1, bitmap.width)
        val cropBottom = bounds.bottom.toInt().coerceIn(cropTop + 1, bitmap.height)

        val cropWidth = cropRight - cropLeft
        val cropHeight = cropBottom - cropTop

        val resultBitmap = Bitmap.createBitmap(cropWidth, cropHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(resultBitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        // Offset path to result canvas top-left
        val offsetPath = Path(path)
        offsetPath.offset(-cropLeft.toFloat(), -cropTop.toFloat())

        canvas.drawPath(offsetPath, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)

        val srcRect = Rect(cropLeft, cropTop, cropRight, cropBottom)
        val dstRect = Rect(0, 0, cropWidth, cropHeight)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)

        resultBitmap
    }

    /**
     * Applies viewer transformations only when exporting, avoiding bitmap copies while browsing.
     */
    suspend fun applyExportTransformations(
        bitmap: Bitmap,
        rotationDegrees: Float,
        flipHorizontal: Boolean,
        flipVertical: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        val normalizedRotation = ((rotationDegrees % 360f) + 360f) % 360f
        if (normalizedRotation == 0f && !flipHorizontal && !flipVertical) {
            return@withContext bitmap
        }

        val matrix = Matrix()
        if (flipHorizontal || flipVertical) {
            matrix.postScale(
                if (flipHorizontal) -1f else 1f,
                if (flipVertical) -1f else 1f
            )
        }
        if (normalizedRotation != 0f) {
            matrix.postRotate(normalizedRotation)
        }
        Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Writes an edited bitmap to a private cache file that can be shared through FileProvider.
     */
    suspend fun cacheBitmapForSharing(bitmap: Bitmap): Uri? = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, SHARED_IMAGE_DIRECTORY)
        if ((!directory.exists() && !directory.mkdirs()) || !directory.isDirectory) {
            return@withContext null
        }

        val now = System.currentTimeMillis()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && now - file.lastModified() > SHARED_IMAGE_MAX_AGE_MS) {
                file.delete()
            }
        }

        val outputFile = File(directory, "Pingu_$now.jpg")
        try {
            FileOutputStream(outputFile).use { output ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                    throw IOException("Could not encode image")
                }
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outputFile
            )
        } catch (e: Throwable) {
            e.printStackTrace()
            outputFile.delete()
            null
        }
    }

    /**
     * Saves bitmap directly to device Pictures/Pingu gallery.
     */
    suspend fun saveBitmapToGallery(
        bitmap: Bitmap,
        fileName: String,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.JPEG,
        quality: Int = 95
    ): Uri? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Pingu")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val uri = resolver.insert(collectionUri, contentValues) ?: return@withContext null

        try {
            val saved = resolver.openOutputStream(uri)?.use { os: OutputStream ->
                bitmap.compress(format, quality, os)
            } == true
            if (!saved) throw IOException("Could not encode image")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                contentValues.clear()
                contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, contentValues, null, null)
            }
            uri
        } catch (e: Throwable) {
            e.printStackTrace()
            resolver.delete(uri, null, null)
            null
        }
    }

    /**
     * Generates a smooth blurred copy of [source] using fast downscale + tiny box-blur + upscale.
     */
    suspend fun createBlurredBitmap(source: Bitmap, downscaleFactor: Int = 14): Bitmap =
        withContext(Dispatchers.Default) {
            val safeW = (source.width / downscaleFactor).coerceAtLeast(8)
            val safeH = (source.height / downscaleFactor).coerceAtLeast(8)
            val small = Bitmap.createScaledBitmap(source, safeW, safeH, true)
            val mutableSmall = if (small.isMutable && small.config == Bitmap.Config.ARGB_8888) {
                small
            } else {
                small.copy(Bitmap.Config.ARGB_8888, true).also {
                    if (small != source) small.recycle()
                }
            }
            boxBlurInPlace(mutableSmall, radius = 2)
            val upscaled = Bitmap.createScaledBitmap(mutableSmall, source.width, source.height, true)
            if (mutableSmall != upscaled) {
                mutableSmall.recycle()
            }
            upscaled
        }

    /**
     * Generates a crisp mosaic/pixelated copy of [source] using nearest-neighbor upscaling.
     */
    suspend fun createPixelatedBitmap(source: Bitmap, blockDivisor: Int = 28): Bitmap =
        withContext(Dispatchers.Default) {
            val safeW = (source.width / blockDivisor).coerceAtLeast(10)
            val safeH = (source.height / blockDivisor).coerceAtLeast(10)
            val small = Bitmap.createScaledBitmap(source, safeW, safeH, true)
            val pixelated = Bitmap.createScaledBitmap(small, source.width, source.height, false)
            if (small != pixelated) {
                small.recycle()
            }
            pixelated
        }

    /**
     * Bakes all [strokes] onto a fresh copy of [source].
     */
    suspend fun applyMarkup(
        source: Bitmap,
        strokes: List<MarkupStroke>,
        cachedBlurred: Bitmap? = null,
        cachedPixelated: Bitmap? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        if (strokes.isEmpty()) return@withContext source

        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(result)

        val needsBlur = strokes.any { it.tool == MarkupTool.BLUR }
        val needsPixel = strokes.any { it.tool == MarkupTool.PIXELATE }

        val blurBmp = if (needsBlur) cachedBlurred ?: createBlurredBitmap(source) else null
        val pixelBmp = if (needsPixel) cachedPixelated ?: createPixelatedBitmap(source) else null

        val blurShader = blurBmp?.let {
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val pixelShader = pixelBmp?.let {
            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }

        drawMarkupStrokes(
            canvas = canvas,
            width = result.width.toFloat(),
            height = result.height.toFloat(),
            strokes = strokes,
            blurShader = blurShader,
            pixelShader = pixelShader
        )

        if (blurBmp != null && blurBmp != cachedBlurred) blurBmp.recycle()
        if (pixelBmp != null && pixelBmp != cachedPixelated) pixelBmp.recycle()

        result
    }

    private fun boxBlurInPlace(bitmap: Bitmap, radius: Int) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 3 || h < 3 || radius < 1) return

        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val windowSize = radius * 2 + 1
        // Horizontal pass
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (dx in -radius..radius) {
                    val sx = (x + dx).coerceIn(0, w - 1)
                    val p = pixels[rowOffset + sx]
                    a += (p ushr 24) and 0xFF
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                }
                temp[rowOffset + x] =
                    ((a / windowSize) shl 24) or
                        ((r / windowSize) shl 16) or
                        ((g / windowSize) shl 8) or
                        (b / windowSize)
            }
        }

        // Vertical pass
        for (x in 0 until w) {
            for (y in 0 until h) {
                var a = 0; var r = 0; var g = 0; var b = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val p = temp[sy * w + x]
                    a += (p ushr 24) and 0xFF
                    r += (p ushr 16) and 0xFF
                    g += (p ushr 8) and 0xFF
                    b += p and 0xFF
                }
                pixels[y * w + x] =
                    ((a / windowSize) shl 24) or
                        ((r / windowSize) shl 16) or
                        ((g / windowSize) shl 8) or
                        (b / windowSize)
            }
        }

        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    companion object {
        private const val SHARED_IMAGE_DIRECTORY = "shared_images"
        private const val SHARED_IMAGE_MAX_AGE_MS = 24L * 60L * 60L * 1000L

        fun drawMarkupStrokes(
            canvas: Canvas,
            width: Float,
            height: Float,
            strokes: List<MarkupStroke>,
            blurShader: BitmapShader?,
            pixelShader: BitmapShader?
        ) {
            if (strokes.isEmpty() || width <= 0f || height <= 0f) return
            val minDim = minOf(width, height)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            val path = Path()

            for (stroke in strokes) {
                val pts = stroke.points
                if (pts.isEmpty()) continue

                val strokePx = (stroke.strokeWidthRatio * minDim).coerceAtLeast(4f)
                val activeShader = when (stroke.tool) {
                    MarkupTool.BLUR -> blurShader
                    MarkupTool.PIXELATE -> pixelShader
                    MarkupTool.PEN, MarkupTool.HIGHLIGHTER -> null
                }

                val alpha = if (stroke.tool == MarkupTool.HIGHLIGHTER) 110 else 255

                if (pts.size == 1) {
                    dotPaint.shader = activeShader
                    dotPaint.color = if (activeShader == null) stroke.colorArgb else android.graphics.Color.WHITE
                    dotPaint.alpha = alpha
                    canvas.drawCircle(
                        pts[0].x * width,
                        pts[0].y * height,
                        strokePx / 2f,
                        dotPaint
                    )
                } else {
                    strokePaint.shader = activeShader
                    strokePaint.color = if (activeShader == null) stroke.colorArgb else android.graphics.Color.WHITE
                    strokePaint.alpha = alpha
                    strokePaint.strokeWidth = strokePx

                    path.reset()
                    var prevX = pts[0].x * width
                    var prevY = pts[0].y * height
                    path.moveTo(prevX, prevY)

                    for (i in 1 until pts.size) {
                        val currX = pts[i].x * width
                        val currY = pts[i].y * height
                        val midX = (prevX + currX) / 2f
                        val midY = (prevY + currY) / 2f
                        path.quadTo(prevX, prevY, midX, midY)
                        prevX = currX
                        prevY = currY
                    }
                    path.lineTo(prevX, prevY)
                    canvas.drawPath(path, strokePaint)
                }
            }
        }
    }
}
