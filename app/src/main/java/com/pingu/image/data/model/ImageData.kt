package com.pingu.image.data.model

import android.net.Uri

/**
 * Represents an image item in the app.
 */
data class ImageData(
    val uri: Uri,
    val displayName: String,
    val sizeBytes: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String? = null,
    val dateTakenEpoch: Long = 0L
)

data class ExportedImage(
    val uri: Uri,
    val mimeType: String
)

enum class GallerySortOrder(val label: String) {
    NEWEST_FIRST("Newest first"),
    OLDEST_FIRST("Oldest first"),
    FILENAME("Filename")
}

data class SlideshowConfig(
    val intervalSeconds: Int = 3,
    val shuffle: Boolean = false,
    val repeat: Boolean = true
) {
    companion object {
        val INTERVAL_CHOICES = listOf(2, 3, 5, 10)
    }
}

data class ImageAlbum(
    val bucketId: String?,
    val name: String,
    val imageCount: Int,
    val coverUri: Uri?
)

enum class ExportImageFormat(
    val label: String,
    val extension: String,
    val mimeType: String
) {
    JPEG("JPEG", "jpg", "image/jpeg"),
    PNG("PNG", "png", "image/png"),
    WEBP("WebP", "webp", "image/webp")
}

enum class FilterCategory {
    DOCUMENT,
    PHOTO
}

enum class ImageFilter(
    val label: String,
    val category: FilterCategory?
) {
    ORIGINAL("Original", null),
    DOC_CLEAN("Doc Clean", FilterCategory.DOCUMENT),
    MAGIC_COLOR("Magic Color", FilterCategory.DOCUMENT),
    DOC_BW("Doc B&W", FilterCategory.DOCUMENT),
    DOC_GRAYSCALE("Grayscale", FilterCategory.DOCUMENT),
    SHARPEN("Sharpen", FilterCategory.DOCUMENT),
    AUTO_VIVID("Vivid", FilterCategory.PHOTO),
    HIGH_CONTRAST("Contrast", FilterCategory.PHOTO),
    WARM("Warm", FilterCategory.PHOTO),
    COOL("Cool", FilterCategory.PHOTO),
    SEPIA("Sepia", FilterCategory.PHOTO),
    INVERT("Invert", FilterCategory.PHOTO)
}

/**
 * Comprehensive EXIF and File Metadata extracted from an image.
 */
data class ImageMetadata(
    val fileName: String = "",
    val fileSizeBytes: Long = 0L,
    val mimeType: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val megapixels: Double = 0.0,
    val dateTaken: String = "",
    val cameraMake: String? = null,
    val cameraModel: String? = null,
    val aperture: String? = null,
    val exposureTime: String? = null,
    val iso: String? = null,
    val focalLength: String? = null,
    val flash: String? = null,
    val orientation: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null
)
