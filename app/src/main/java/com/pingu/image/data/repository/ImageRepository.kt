package com.pingu.image.data.repository

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.pingu.image.data.model.ImageData
import com.pingu.image.data.model.ImageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ImageRepository(private val context: Context) {

    private val thumbnailCache = object : LruCache<String, Bitmap>(
        minOf(
            16 * 1024 * 1024,
            (Runtime.getRuntime().maxMemory() / 16L).toInt().coerceAtLeast(4 * 1024 * 1024)
        )
    ) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /**
     * Loads a downsampled bitmap efficiently from Uri to prevent OOM errors.
     */
    suspend fun loadBitmap(uri: Uri, reqWidth: Int = 2048, reqHeight: Int = 2048): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val contentResolver = context.contentResolver
                
                // First decode dimensions to compute inSampleSize
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }

                if (options.outWidth <= 0 || options.outHeight <= 0) {
                    return@withContext null
                }

                // Calculate sample size
                options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
                options.inJustDecodeBounds = false
                options.inPreferredConfig = Bitmap.Config.ARGB_8888

                // Decode bitmap with calculated sample size
                val rawBitmap = contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                } ?: return@withContext null

                // Check EXIF orientation and auto-rotate
                val orientation = getExifOrientation(uri)
                rotateBitmapIfNeeded(rawBitmap, orientation)
            } catch (e: Throwable) {
                e.printStackTrace()
                null
            }
        }

    /**
     * Efficiently loads and caches a small thumbnail for gallery preview strip.
     */
    suspend fun loadThumbnail(uri: Uri, targetSize: Int = 160): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = uri.toString()
        thumbnailCache.get(cacheKey)?.takeIf { !it.isRecycled }?.let { return@withContext it }

        val bitmap = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val size = android.util.Size(targetSize, targetSize)
                context.contentResolver.loadThumbnail(uri, size, null)
            } else {
                loadBitmap(uri, reqWidth = targetSize, reqHeight = targetSize)
            }
        } catch (_: Throwable) {
            // Fallback to manual downsampled decoding if system thumbnail fails
            loadBitmap(uri, reqWidth = targetSize, reqHeight = targetSize)
        }

        if (bitmap != null && !bitmap.isRecycled) {
            thumbnailCache.put(cacheKey, bitmap)
        }
        bitmap
    }

    fun evictThumbnail(uri: Uri) {
        thumbnailCache.remove(uri.toString())
    }

    /**
     * Extracts EXIF and file metadata for the given Uri.
     */
    suspend fun extractMetadata(uri: Uri): ImageMetadata = withContext(Dispatchers.IO) {
        var fileName = "Unknown"
        var fileSizeBytes = 0L
        var mimeType = "image/*"
        var width = 0
        var height = 0
        var dateTakenFormatted = ""

        // Query ContentResolver for basic file info
        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    val mimeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)

                    if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: "Unknown"
                    if (sizeIdx >= 0) fileSizeBytes = cursor.getLong(sizeIdx)
                    if (mimeIdx >= 0) mimeType = cursor.getString(mimeIdx) ?: "image/*"
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        if (fileName == "Unknown") {
            fileName = uri.lastPathSegment ?: "Unknown"
        }

        // Read EXIF metadata
        var cameraMake: String? = null
        var cameraModel: String? = null
        var aperture: String? = null
        var exposureTime: String? = null
        var iso: String? = null
        var focalLength: String? = null
        var flash: String? = null
        var orientationDesc: String? = null
        var lat: Double? = null
        var lon: Double? = null

        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)

                width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)

                cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)
                cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)
                aperture = exif.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" }
                exposureTime = exif.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { "$it s" }
                @Suppress("DEPRECATION")
                iso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)?.let { "ISO $it" }
                focalLength = exif.getAttribute(ExifInterface.TAG_FOCAL_LENGTH)?.let { "$it mm" }
                
                val flashVal = exif.getAttributeInt(ExifInterface.TAG_FLASH, -1)
                if (flashVal != -1) {
                    flash = if (flashVal and 1 != 0) "Fired" else "Did not fire"
                }

                val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME)
                if (dateStr != null) {
                    dateTakenFormatted = dateStr
                }

                val orientationInt = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                orientationDesc = when (orientationInt) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> "Rotated 90°"
                    ExifInterface.ORIENTATION_ROTATE_180 -> "Rotated 180°"
                    ExifInterface.ORIENTATION_ROTATE_270 -> "Rotated 270°"
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> "Flipped Horizontal"
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> "Flipped Vertical"
                    else -> "Normal"
                }

                @Suppress("DEPRECATION")
                val latLong = FloatArray(2)
                @Suppress("DEPRECATION")
                if (exif.getLatLong(latLong)) {
                    lat = latLong[0].toDouble()
                    lon = latLong[1].toDouble()
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        // Fallback dimensions if EXIF dimensions were 0
        if (width <= 0 || height <= 0) {
            try {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                }
                width = options.outWidth
                height = options.outHeight
            } catch (_: Throwable) {}
        }

        val megapixels = if (width > 0 && height > 0) {
            (width.toDouble() * height.toDouble()) / 1_000_000.0
        } else 0.0

        ImageMetadata(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            mimeType = mimeType,
            width = width,
            height = height,
            megapixels = megapixels,
            dateTaken = dateTakenFormatted,
            cameraMake = cameraMake,
            cameraModel = cameraModel,
            aperture = aperture,
            exposureTime = exposureTime,
            iso = iso,
            focalLength = focalLength,
            flash = flash,
            orientation = orientationDesc,
            latitude = lat,
            longitude = lon
        )
    }

    /**
     * Loads a page of images from device MediaStore ordered newest-first.
     */
    suspend fun getImagesPage(limit: Int = 40, offset: Int = 0): List<ImageData> = withContext(Dispatchers.IO) {
        if (limit <= 0 || offset < 0) return@withContext emptyList()

        val list = mutableListOf<ImageData>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED
        )

        val queryUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putStringArray(
                        ContentResolver.QUERY_ARG_SORT_COLUMNS,
                        arrayOf(MediaStore.Images.Media.DATE_ADDED)
                    )
                    putInt(
                        ContentResolver.QUERY_ARG_SORT_DIRECTION,
                        ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    )
                    putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                    putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
                }
                context.contentResolver.query(queryUri, projection, queryArgs, null)
            } else {
                val sortOrder =
                    "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
                context.contentResolver.query(queryUri, projection, null, null, sortOrder)
            }

            cursor?.use { c ->
                val idColumn = c.getColumnIndex(MediaStore.Images.Media._ID)
                val nameColumn = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeColumn = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthColumn = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightColumn = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val mimeColumn = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
                val dateColumn = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)

                if (idColumn < 0) return@use

                val canRead = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    true
                } else {
                    offset == 0 || c.moveToPosition(offset - 1)
                }

                if (canRead) {
                    while (c.moveToNext() && list.size < limit) {
                        val id = c.getLong(idColumn)
                        val name = if (nameColumn >= 0) c.getString(nameColumn) ?: "Image $id" else "Image $id"
                        val size = if (sizeColumn >= 0) c.getLong(sizeColumn) else 0L
                        val width = if (widthColumn >= 0) c.getInt(widthColumn) else 0
                        val height = if (heightColumn >= 0) c.getInt(heightColumn) else 0
                        val mime = if (mimeColumn >= 0) c.getString(mimeColumn) else null
                        val date = if (dateColumn >= 0) c.getLong(dateColumn) else 0L

                        val contentUri = Uri.withAppendedPath(queryUri, id.toString())
                        list.add(
                            ImageData(
                                uri = contentUri,
                                displayName = name,
                                sizeBytes = size,
                                width = width,
                                height = height,
                                mimeType = mime,
                                dateTakenEpoch = date
                            )
                        )
                    }
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        list
    }

    private fun getExifOrientation(uri: Uri): Int {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return try {
            val rotated = Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true
            )
            if (rotated != bitmap) {
                bitmap.recycle()
            }
            rotated
        } catch (e: Throwable) {
            bitmap
        }
    }

    private fun calculateInSampleSize(
        options: BitmapFactory.Options,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        val (height: Int, width: Int) = options.outHeight to options.outWidth
        var inSampleSize = 1

        if (height > reqHeight || width > reqWidth) {
            val halfHeight: Int = height / 2
            val halfWidth: Int = width / 2

            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }
}
