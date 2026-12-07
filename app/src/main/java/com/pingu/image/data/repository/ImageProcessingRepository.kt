package com.pingu.image.data.repository

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream

enum class CompressionLevel {
    LOW, MEDIUM, HIGH, CUSTOM
}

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
     * Crops image along a freehand lasso path drawn on screen.
     */
    suspend fun cropLasso(
        bitmap: Bitmap,
        touchPoints: List<Offset>,
        containerWidth: Float,
        containerHeight: Float
    ): Bitmap = withContext(Dispatchers.IO) {
        if (touchPoints.size < 3 || containerWidth <= 0 || containerHeight <= 0) {
            return@withContext bitmap
        }

        val scaleX = bitmap.width / containerWidth
        val scaleY = bitmap.height / containerHeight

        val path = Path().apply {
            val first = touchPoints.first()
            moveTo(first.x * scaleX, first.y * scaleY)
            for (i in 1 until touchPoints.size) {
                val pt = touchPoints[i]
                lineTo(pt.x * scaleX, pt.y * scaleY)
            }
            close()
        }

        // Compute path bounds
        val bounds = RectF()
        path.computeBounds(bounds, true)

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
            resolver.openOutputStream(uri)?.use { os: OutputStream ->
                bitmap.compress(format, quality, os)
            }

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
}
