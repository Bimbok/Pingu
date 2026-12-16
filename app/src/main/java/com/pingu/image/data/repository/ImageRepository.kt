package com.pingu.image.data.repository

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.pingu.image.data.model.GallerySortOrder
import com.pingu.image.data.model.ImageAlbum
import com.pingu.image.data.model.ImageData
import com.pingu.image.data.model.ImageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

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
     * Loads a page of images from device MediaStore ordered by [sortOrder], optionally filtered by [bucketId].
     */
    suspend fun getImagesPage(
        limit: Int = 40,
        offset: Int = 0,
        sortOrder: GallerySortOrder = GallerySortOrder.NEWEST_FIRST,
        bucketId: String? = null
    ): List<ImageData> = withContext(Dispatchers.IO) {
        if (limit <= 0 || offset < 0) return@withContext emptyList()

        val list = mutableListOf<ImageData>()
        val queryUri = mediaStoreCollectionUri()
        val selection = bucketId?.let { "${MediaStore.Images.Media.BUCKET_ID} = ?" }
        val selectionArgs = bucketId?.let { arrayOf(it) }

        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val (sortColumn, sortDirection) = when (sortOrder) {
                    GallerySortOrder.NEWEST_FIRST ->
                        MediaStore.Images.Media.DATE_ADDED to ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
                    GallerySortOrder.OLDEST_FIRST ->
                        MediaStore.Images.Media.DATE_ADDED to ContentResolver.QUERY_SORT_DIRECTION_ASCENDING
                    GallerySortOrder.FILENAME ->
                        MediaStore.Images.Media.DISPLAY_NAME to ContentResolver.QUERY_SORT_DIRECTION_ASCENDING
                }
                val queryArgs = Bundle().apply {
                    putStringArray(ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf(sortColumn))
                    putInt(ContentResolver.QUERY_ARG_SORT_DIRECTION, sortDirection)
                    if (sortOrder == GallerySortOrder.FILENAME) {
                        putInt(ContentResolver.QUERY_ARG_SORT_COLLATION, Collator.PRIMARY)
                    }
                    if (selection != null && selectionArgs != null) {
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                    }
                    putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                    putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
                }
                try {
                    context.contentResolver.query(queryUri, IMAGE_PROJECTION, queryArgs, null)
                } catch (_: IllegalArgumentException) {
                    queryArgs.remove(ContentResolver.QUERY_ARG_SORT_COLLATION)
                    context.contentResolver.query(queryUri, IMAGE_PROJECTION, queryArgs, null)
                }
            } else {
                val legacySortOrder = when (sortOrder) {
                    GallerySortOrder.NEWEST_FIRST ->
                        "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
                    GallerySortOrder.OLDEST_FIRST ->
                        "${MediaStore.Images.Media.DATE_ADDED} ASC, ${MediaStore.Images.Media._ID} ASC"
                    GallerySortOrder.FILENAME ->
                        "${MediaStore.Images.Media.DISPLAY_NAME} COLLATE NOCASE ASC, ${MediaStore.Images.Media._ID} ASC"
                }
                context.contentResolver.query(queryUri, IMAGE_PROJECTION, selection, selectionArgs, legacySortOrder)
            }

            cursor?.use { c ->
                val indices = CursorImageIndices.from(c)
                if (indices.idColumn < 0) return@use

                val canRead = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    true
                } else {
                    offset == 0 || c.moveToPosition(offset - 1)
                }

                if (canRead) {
                    while (c.moveToNext() && list.size < limit) {
                        val id = c.getLong(indices.idColumn)
                        val contentUri = Uri.withAppendedPath(queryUri, id.toString())
                        list.add(readImageDataFromCursor(c, indices, contentUri, fallbackName = "Image $id"))
                    }
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        list
    }

    /**
     * Queries MediaStore buckets to build album folders (Camera, Screenshots, Downloads, etc.).
     */
    suspend fun getAlbums(): List<ImageAlbum> = withContext(Dispatchers.IO) {
        val queryUri = mediaStoreCollectionUri()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED
        )
        val albumsByBucket = linkedMapOf<String, MutableAlbumEntry>()
        var totalCount = 0
        var newestCoverUri: Uri? = null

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
                }
                context.contentResolver.query(queryUri, projection, queryArgs, null)
            } else {
                context.contentResolver.query(
                    queryUri,
                    projection,
                    null,
                    null,
                    "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
                )
            }

            cursor?.use { c ->
                val idCol = c.getColumnIndex(MediaStore.Images.Media._ID)
                val bucketIdCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                val bucketNameCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                if (idCol < 0 || bucketIdCol < 0) return@use

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val contentUri = Uri.withAppendedPath(queryUri, id.toString())
                    val bucketId = c.getString(bucketIdCol) ?: continue
                    val bucketName = if (bucketNameCol >= 0) {
                        c.getString(bucketNameCol)?.takeIf { it.isNotBlank() } ?: "Folder"
                    } else {
                        "Folder"
                    }

                    totalCount++
                    if (newestCoverUri == null) newestCoverUri = contentUri

                    val existing = albumsByBucket[bucketId]
                    if (existing == null) {
                        albumsByBucket[bucketId] = MutableAlbumEntry(
                            bucketId = bucketId,
                            name = bucketName,
                            count = 1,
                            coverUri = contentUri
                        )
                    } else {
                        existing.count++
                    }
                }
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        val sortedBuckets = albumsByBucket.values
            .map { ImageAlbum(it.bucketId, it.name, it.count, it.coverUri) }
            .sortedWith(
                compareByDescending<ImageAlbum> { it.imageCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name }
            )

        if (totalCount == 0) {
            emptyList()
        } else {
            listOf(
                ImageAlbum(
                    bucketId = null,
                    name = "All Photos",
                    imageCount = totalCount,
                    coverUri = newestCoverUri
                )
            ) + sortedBuckets
        }
    }

    private class MutableAlbumEntry(
        val bucketId: String,
        val name: String,
        var count: Int,
        val coverUri: Uri
    )

    /**
     * Resolves a set of favorite URIs into [ImageData] entries sorted by [sortOrder].
     */
    suspend fun getImagesByUris(
        uriStrings: Set<String>,
        sortOrder: GallerySortOrder = GallerySortOrder.NEWEST_FIRST
    ): List<ImageData> = withContext(Dispatchers.IO) {
        if (uriStrings.isEmpty()) return@withContext emptyList()

        val resolved = mutableListOf<ImageData>()
        for (uriString in uriStrings) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: continue
            val item = resolveSingleImage(uri)
            if (item != null) {
                resolved.add(item)
            }
        }
        sortGalleryImages(resolved, sortOrder)
    }

    private fun resolveSingleImage(uri: Uri): ImageData? {
        try {
            val projection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.Images.Media.DATE_ADDED
            )
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val indices = CursorImageIndices.from(c)
                    val fallbackName = uri.lastPathSegment ?: "Image"
                    return readImageDataFromCursor(c, indices, uri, fallbackName)
                }
            }
        } catch (_: Throwable) {
            // Fall back to lightweight query or stream check below
        }

        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                ImageData(
                    uri = uri,
                    displayName = uri.lastPathSegment ?: "Image"
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun mediaStoreCollectionUri(): Uri =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

    private fun readImageDataFromCursor(
        cursor: Cursor,
        indices: CursorImageIndices,
        uri: Uri,
        fallbackName: String
    ): ImageData = ImageData(
        uri = uri,
        displayName = if (indices.nameColumn >= 0) cursor.getString(indices.nameColumn) ?: fallbackName else fallbackName,
        sizeBytes = if (indices.sizeColumn >= 0) cursor.getLong(indices.sizeColumn) else 0L,
        width = if (indices.widthColumn >= 0) cursor.getInt(indices.widthColumn) else 0,
        height = if (indices.heightColumn >= 0) cursor.getInt(indices.heightColumn) else 0,
        mimeType = if (indices.mimeColumn >= 0) cursor.getString(indices.mimeColumn) else null,
        dateTakenEpoch = if (indices.dateColumn >= 0) cursor.getLong(indices.dateColumn) else 0L
    )

    private data class CursorImageIndices(
        val idColumn: Int,
        val nameColumn: Int,
        val sizeColumn: Int,
        val widthColumn: Int,
        val heightColumn: Int,
        val mimeColumn: Int,
        val dateColumn: Int
    ) {
        companion object {
            fun from(cursor: Cursor) = CursorImageIndices(
                idColumn = cursor.getColumnIndex(MediaStore.Images.Media._ID),
                nameColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME),
                sizeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE),
                widthColumn = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH),
                heightColumn = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT),
                mimeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE),
                dateColumn = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
            )
        }
    }

    private companion object {
        val IMAGE_PROJECTION = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.DATE_ADDED
        )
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
