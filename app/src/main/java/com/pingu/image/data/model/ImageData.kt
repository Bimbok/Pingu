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
